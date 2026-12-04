#!/usr/bin/env python3
"""Allowlist and integrity review for the prepared public assets. Never contacts the lab."""
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import re
import sys
import tarfile
import xml.etree.ElementTree as ET
import zipfile

VERSION = "0.2.0-alpha"
ROOT = Path(__file__).resolve().parents[1]
DIST = ROOT / "target/dist"
ASSETS = {f"kintsugi-{VERSION}.jar", f"kintsugi-{VERSION}-linux.tar.gz", "RELEASE-NOTES.md", "SHA256SUMS"}
BUNDLE = {"LICENSE", "NOTICE", "THIRD-PARTY-NOTICES.md", "QUICKSTART.md", "RELEASE-NOTES.md",
          "CHANGELOG.md", "examples/operator-profile.example.json", "install.sh", "kintsugi",
          "kintsugi.jar", "licenses/Apache-2.0.txt", "uninstall.sh"}
PATTERNS = [rb"-----BEGIN (?:RSA |EC |OPENSSH |DSA )?PRIVATE KEY-----[\r\n]+[A-Za-z0-9+/=\r\n]{80,}-----END ",
            rb"\bgh[pousr]_[A-Za-z0-9]{30,}\b", rb"\bgithub_pat_[A-Za-z0-9_]{40,}\b", rb"\bAKIA[0-9A-Z]{16}\b"]
NS = {"p": "http://maven.apache.org/POM/4.0.0"}

def require(ok, message):
    if not ok:
        raise ValueError(message)

def scan(name, data):
    require(not any(re.search(p, data) for p in PATTERNS), "Secret-pattern candidate; review locally: " + name)

def review():
    for pom in [ROOT / "pom.xml", *ROOT.glob("*/pom.xml")]:
        tree = ET.parse(pom).getroot()
        value = tree.find("p:version", NS)
        if value is None:
            value = tree.find("p:parent/p:version", NS)
        require(value is not None and value.text == VERSION, "Inconsistent project version: " + pom.name)
    require({p.name for p in DIST.iterdir()} == ASSETS, "Unexpected/missing publication assets")
    for p in DIST.iterdir():
        require(p.is_file() and not p.is_symlink(), "Asset must be a regular non-symlink file")
    manifest = {}
    for line in (DIST / "SHA256SUMS").read_text().splitlines():
        digest, name = line.split("  ", 1)
        require(name not in manifest and re.fullmatch("[0-9a-f]{64}", digest), "Invalid checksum manifest")
        manifest[name] = digest
    require(set(manifest) == ASSETS - {"SHA256SUMS"}, "Unexpected checksum entries")
    assets = []
    for name in sorted(ASSETS):
        data = (DIST / name).read_bytes()
        digest = hashlib.sha256(data).hexdigest()
        if name in manifest:
            require(digest == manifest[name], "Asset checksum mismatch")
        scan(name, data)
        assets.append(dict(file=name, bytes=len(data), sha256=digest))
    with tarfile.open(DIST / f"kintsugi-{VERSION}-linux.tar.gz", "r:gz") as archive:
        files = {}
        members = archive.getmembers()
        require(len(members) == len({m.name for m in members}), "Duplicate archive paths")
        for member in members:
            parts = PurePosixPath(member.name).parts
            require(parts and parts[0] == f"kintsugi-{VERSION}" and ".." not in parts, "Archive escapes root")
            require(member.isdir() or member.isfile(), "Unexpected link/special archive entry")
            if member.isfile():
                name = "/".join(parts[1:])
                require(name in BUNDLE and member.size < 32 * 1024 * 1024, "Unexpected bundle file")
                data = archive.extractfile(member).read()
                scan(name, data)
                files[name] = data
        require(set(files) == BUNDLE, "Bundle content mismatch")
        require(files["kintsugi.jar"] == (DIST / f"kintsugi-{VERSION}.jar").read_bytes(), "Bundled JAR differs")
        for name, source in [("QUICKSTART.md", "docs/QUICKSTART.md"),
                             ("CHANGELOG.md", "CHANGELOG.md"), ("RELEASE-NOTES.md", "RELEASE-NOTES.md"),
                             ("examples/operator-profile.example.json", "examples/operator-profile.example.json")]:
            require(files[name] == (ROOT / source).read_bytes(), "Stale bundled documentation")
        example = json.loads(files["examples/operator-profile.example.json"])
        require(example["nonce"].startswith("REPLACE_") and example["policy"]["akName"].startswith("REPLACE_"),
                "Example contains a populated trust reference")
    jars = 0
    with zipfile.ZipFile(DIST / f"kintsugi-{VERSION}.jar") as jar:
        manifest = jar.read("META-INF/MANIFEST.MF").decode()
        require(f"Implementation-Version: {VERSION}" in manifest, "Wrong embedded release version")
        require("Start-Class: dev.kintsugi.orchestrator.KintsugiCli" in manifest, "Wrong CLI entry")
        names = jar.namelist()
        for artifact in ("assurance-core", "linux-jvm", "shirudo-cli"):
            require(f"BOOT-INF/lib/{artifact}-{VERSION}.jar" in names, "Stale internal dependency")
        require(not any("assurance-fixtures-" in n or n.startswith("BOOT-INF/lib/h2-") for n in names),
                "Test fixture/database leaked into CLI")
        for name in names:
            require(".." not in PurePosixPath(name).parts, "Unexpected JAR path")
            if name.endswith("/"):
                continue
            data = jar.read(name)
            scan(name, data)
            if name.startswith("BOOT-INF/classes/"):
                require(not name.endswith((".pem", ".key", ".p12", ".pfx", ".jks", ".keystore"))
                        and not name.endswith("Test.class"), "Unexpected application resource")
            if name.startswith("BOOT-INF/lib/") and name.endswith(".jar"):
                jars += 1
                with zipfile.ZipFile(io.BytesIO(data)) as dependency:
                    for entry in dependency.infolist():
                        require(entry.file_size < 32 * 1024 * 1024, "Oversized dependency entry")
                        if not entry.is_dir():
                            scan(name + ":" + entry.filename, dependency.read(entry))
    pin = next(line.split("=", 1)[1] for line in
               (ROOT / ".mvn/wrapper/maven-wrapper.properties").read_text().splitlines()
               if line.startswith("distributionSha256Sum="))
    require(re.fullmatch("[0-9a-f]{64}", pin), "Missing/invalid wrapper SHA-256")
    return dict(version=VERSION, assets=assets, bundleFiles=sorted(BUNDLE), nestedRuntimeJarsReviewed=jars,
                wrapperZipSha256=pin, result="PASS",
                scope="Allowlisted public assets and recursive byte-pattern review; no lab/private evidence accessed",
                limitations=["Pattern review is not proof of secret absence; allowlisted sources were reviewed separately",
                             "No fresh protected qualification of this release binary"])

if __name__ == "__main__":
    try:
        print(json.dumps(review(), indent=2))
    except (ValueError, OSError, KeyError, zipfile.BadZipFile, tarfile.TarError) as error:
        print("Release content review failed: " + str(error), file=sys.stderr)
        sys.exit(1)
