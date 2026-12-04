# v0.2.0-alpha release preparation — 2026-12-05

Status: **prepared, not published**. No release or tag was created. All checks
were host-only in Ubuntu WSL/Linux with Java 21. The protected guest, verifier,
enrollment, trust policies, keys and private evidence were not accessed.

## Prepared assets

Files are in target/dist; upload only these four as one verified set.

| File | Bytes | SHA-256 |
| --- | --- | --- |
| RELEASE-NOTES.md | 3043 | 8a12f5cbd24c9f0091bca631583c9872ab3e6abfa7ea648a3aa5614a57856d55 |
| SHA256SUMS | 274 | 1b180444ff8e48d63adb9ba05ad1418434952ae8e0761ccaa7d9e953be48ced8 |
| kintsugi-0.2.0-alpha-linux.tar.gz | 10580557 | 8d95561b115fe4404d6277221ffac1ac2a27efaeb71ff327b1134472646a04c6 |
| kintsugi-0.2.0-alpha.jar | 11753696 | 96438857fe93787a76afd898f9060f42e3db1e5dc4f34ad269b33be3cc4aeda4 |

These hashes describe this local preparation. Rebuilding can change build/archive
bytes; never combine new bytes with an earlier checksum manifest. No bit-for-bit
reproducibility or publisher-signature claim is made.

## Checks actually executed

- Full Maven reactor: **129 tests, zero failures/errors/skips**, v0.2.0-alpha
  in the root and all five module parent coordinates.
- Existing Python qualification-harness contracts: **8 synthetic tests passed**.
  No real provider/deploy hook or protected qualification driver was invoked.
- Distribution smoke: default/custom prefix, spaces in paths, duplicate refusal,
  launcher/reference tampering, linked directories/parents, safe removal,
  terminal/JSON reporting, direct/optional-Spring help and flat extraction passed.
- Empty HOME + env -i acceptance: install --check, install, help, doctor,
  inventory, both report variants, SQL/Base64 watch and clean removal passed.
  This is a clean user-local environment under the existing unprivileged UID,
  not a newly provisioned OS account or container.
- README/quickstart passive command variants ran against the installed bundle.
  Authorized verify-host/assess syntax was checked with missing/invalid inputs,
  preserving UNKNOWN or configuration refusal. **No successful fresh host or
  behavioural assessment of the release binary is claimed.**
- Exact four-asset publication allowlist and 12-file tar allowlist passed.
  No links/special entries or fixture/H2 artifacts in the CLI. Bundled JAR equals
  standalone JAR; embedded version and internal modules are v0.2.0-alpha.
- All 26 nested runtime JARs were inspected recursively for high-confidence
  private-key/token patterns; no candidates. Source/asset allowlist review
  found no private profiles, enrollment, trust measurements or lab logs.
  Pattern scanning does not prove secret absence.
- Trusted SHA256SUMS checked successfully after final packaging.

## Maven wrapper integrity

Maven 3.10.2 ZIP, vendor SHA-512 verified, then pinned with SHA-256:

    7d69999d218e025cf1c14691ba748a09706e47999bd505009403cef9d757c2df

The POSIX wrapper no longer substitutes tar.gz when a ZIP checksum is present:
it uses the already-required JDK jar tool if unzip is unavailable and restores
the known Maven launchers' execute bit. The native Windows wrapper already uses
the same SHA-256 property and ZIP; its bootstrap was reviewed but not executed.

The wrapper smoke test supplied the exact vendor-checked archive through a
test-only copy downloader to fresh private caches. Real checksum/extraction and
Maven --version ran. Correct bytes passed via the JDK jar fallback; wrong pin and
tampered ZIP bytes failed **before extraction/execution**, with no network or lab
access. Existing caches remain trusted local state and are not continuously
rehash-verified. Vendor checksum sources are HTTPS-authenticated, not a detached
publisher-signature verification.

## Provenance and remaining gates

Original SQL engine 847f01c and the Base64/post-load SQL engine source base
05846055917bf616120bd49c48ff4c5557a54289 remain attributed to their recorded
binaries and observation windows. All three relevant sanitized result files
were compared with the pre-preparation source and remain byte-identical.
Archived quotes are never used as current evidence.

No packaging or clean-Linux acceptance blocker remains. Publication still needs
explicit operator approval and the manual review/tag/upload procedure in
[RELEASING.md](../RELEASING.md). Protected requalification of this new binary
was intentionally not performed under the no-lab-access constraint; this remains
a limitation, not a fabricated success.

Production/hardware-rooted assurance, hostile JVM/observer resistance, generic
workloads, multiple agents, live attach, retirement and AVX512 exploit efficacy
remain unqualified. All existing fresh attestation, signature, process binding
and independent policy requirements remain in force.

[Machine-readable record](release-v0.2.0-alpha.json) ·
[Security audit](../SECURITY-AUDIT-20261205.md)
