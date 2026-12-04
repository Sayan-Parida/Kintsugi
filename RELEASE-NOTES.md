# Kintsugi v0.2.0-alpha

First public prerelease of the experimental Linux / Java 21 CLI for per-JVM
Shirudo Java shield observations and authorized cooperative assessments.
**Not production-ready.**

- inventory, multi-JVM report, change-only watch and read-only doctor with
  terminal/JSON output, bounded retained state and actionable reason codes.
- SQL and Base64 fixture validation. Startup observations always remain UNKNOWN
  without independent fresh host and behavioural evidence.
- Direct Java startup with optional Spring Boot compatibility.
- User-local installation/removal, prerequisite checking, independent integrity
  references, safe invalid-by-design profile template and bundled quickstart.
- Audited input bounds, process/session identity, nonce admission, linked-path
  removal protection and updated build dependencies. Maven 3.10.2 ZIP checksum
  pinned; absence of unzip uses the existing JDK jar tool on those exact bytes.

## Evidence and limits

Genuine earlier protected runs are preserved: SQL engine 847f01c and the
2026-12-04 Base64/post-load SQL run at engine source base
05846055917bf616120bd49c48ff4c5557a54289. In each controlled same-run pair,
baseline A was COVERAGE_GAP / 1 and guarded B BEHAVIOR_CORROBORATED / 0, with
fresh opening/closing verification. Missing/conflicting evidence stayed UNKNOWN;
a tampered signature failed. These are historical engine results, **not a new
qualification of the v0.2.0-alpha binary**. Release tests are host-only.

The lab used a trusted observer and software TPM. Generic workloads, hostile
guests/JVMs, hardware-rooted production assurance, multiple co-loaded agents,
AVX512 exploit efficacy, live attach and retirement/reversal are not established.
Base64 targets require JDK 24+ and the reviewed AVX <= 2 lane. Operators still
own approved policy, transport provenance, nonce entropy/uniqueness and evidence
freshness. Private keys, enrollment, measurements and raw lab evidence are absent.

## Assets and installation

- kintsugi-0.2.0-alpha-linux.tar.gz — Linux installer, launcher, CLI JAR, quickstart,
  changelog, these notes, invalid profile template and licenses.
- kintsugi-0.2.0-alpha.jar — standalone executable JAR.
- RELEASE-NOTES.md.
- SHA256SUMS.

Verify the trusted SHA256SUMS, extract the Linux bundle, then run:

    sh install.sh --check
    sh install.sh
    export PATH="$HOME/.local/bin:$PATH"
    kintsugi doctor
    kintsugi report

Java 21 must be installed separately. No sudo is required. Existing development
installs must first be removed with their own uninstaller. Removal uses
sh "$HOME/.local/lib/kintsugi/uninstall.sh"; user evidence/configuration survives.
Checksums detect byte changes; they do not independently authenticate a publisher.

See README.md, CHANGELOG.md and docs/validation/release-v0.2.0-alpha.md in the
source repository for provenance, local verification results and limitations.
docs/RELEASING.md contains the exact manual publication procedure.
This preparation does not create a tag or GitHub release.
