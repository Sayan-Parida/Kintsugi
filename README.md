# Kintsugi

**v0.2.0-alpha — first public prerelease preparation.** Experimental Linux /
Java 21 CLI for read-only, per-JVM observations and authorized Shirudo Java
shield assessments. This is not production-ready software.

## Why per-JVM coverage matters

Shirudo can authenticate a signed shield installed on a host while a JVM started
earlier still runs without its guard. Different launchers and startup options
can leave JVMs with different behaviour under the same measured host state.
This is the upstream **R24** coverage problem.

Kintsugi keeps three evidence dimensions separate: independently verified host
attestation, local process identity/startup options, and a fresh cooperative
behavioural test. A startup option or installed JAR alone never proves protection.

## Install and start on Linux

Use the four assets from a trusted manual prerelease publication, or the locally
built files in target/dist. No public release is created by these instructions.
Obtain SHA256SUMS from a trusted publisher: matching downloaded checksums alone
do not authenticate the publisher.

    sha256sum -c SHA256SUMS
    tar -xzf kintsugi-0.2.0-alpha-linux.tar.gz
    cd kintsugi-0.2.0-alpha
    sh install.sh --check
    sh install.sh
    export PATH="$HOME/.local/bin:$PATH"
    kintsugi --help
    kintsugi doctor
    kintsugi inventory --json
    kintsugi report
    kintsugi report --shield=java-base64 --max-jvms=64 --json
    kintsugi watch --shield=java-sql-inj --interval-ms=2000

Stop watch with Ctrl+C. Java **21**, Linux procfs, a POSIX shell and standard GNU
utilities are required. Select Java with JAVA_HOME or PATH. Shirudo, Maven and
jq are **not** required for observation with the installed bundle.
The installer performs no privileged operations, package installation or shell
configuration edits. A custom installation uses
sh install.sh --prefix /absolute/user-owned/prefix. Prefixes cannot contain dot
components or symlinked parents; installation directories must be owned by the
current user and not writable by other users.

Remove a default installation:

    sh "$HOME/.local/lib/kintsugi/uninstall.sh"

For a custom prefix, invoke its uninstaller with --prefix and the same absolute
prefix. Integrity-reference failures, modified launchers or linked directories
stop removal. User configuration, evidence and unrelated files are preserved.
Existing development installs must be removed with their own version's uninstaller
before installing this bundle; no in-place upgrade is provided.

[Concise quickstart](docs/QUICKSTART.md) ·
[Release notes](RELEASE-NOTES.md) · [Changelog](CHANGELOG.md)

## Commands and interpretation

| Command | Purpose | Security interpretation |
| --- | --- | --- |
| inventory | Discover visible Java processes | Local PID/start-tick observations, not coverage |
| report | One snapshot across SQL and Base64 shields, terminal table or JSON | Always UNKNOWN without separate trusted assessment |
| watch | Bounded polling and change events, terminal or JSON | Startup observations only; no attestation cache |
| doctor | Local Java, procfs, artifact and optional profile diagnostics | Readiness only; never executes a verifier or contacts Shirudo |
| verify-host | Run an operator-selected trusted native verifier | Verifies host evidence against independently approved policy |
| assess | Correlate one JVM with fresh host and cooperative behavioural evidence | Only fully qualified evidence can corroborate a fixture path |

    kintsugi doctor --json
    kintsugi report --json
    kintsugi watch --shield=java-base64 --interval-ms=250 --json

Report defaults to both shields and at most 256 JVMs; --max-jvms accepts 1–1024.
Watch tracks at most 1024 JVMs; --interval-ms accepts 250–3600000 (default 2000).
PID reuse, process identity changes, missing/conflicting startup options and
visibility failures produce explicit observations. Unchanged watch state is not
repeated. Procfs scans are best effort, namespace-scoped and non-atomic; short-lived
or custom-launcher JVMs may be missed. Incomplete evidence remains UNKNOWN.

Exit codes: **0** command-specific completion, **1** failed verification or a
qualified COVERAGE_GAP / RESIDUAL_EFFECT, **2** invalid configuration, **3**
unknown/incomplete or output failure. A successful doctor/inventory/report command
does not mean verified protection. Report exit 3 exposes a partial snapshot.
[Report contract](docs/MULTI-JVM-REPORT.md) · [Startup measurements](docs/CLI-PERFORMANCE.md)

## Authorized assessment

The operator must independently approve enrollment, AK identity, boot/binding PCRs,
configuration and the predicted shield measurement history, plus the restricted
verifier route. Never derive trusted expectations from a guest quote, weaken a
failed check or refresh old timestamps/nonces. Raw records and keys remain private.

The [example profile](examples/operator-profile.example.json) is deliberately
invalid, contains no credentials or trusted values, and is rejected until an
operator supplies a complete legitimate profile. Input files must be regular,
non-symlinked and immutable in protected operator-owned directories.

    kintsugi verify-host --profile=/private/operator/opening.json --json

For an explicitly authorized cooperative fixture, use the existing supervisor
and dedicated inherited pipes:

    kintsugi assess --pid=PID --shield=java-sql-inj --digest=PAYLOAD_SHA256 \
      --profile=/private/operator/opening.json \
      --closing-profile=/private/operator/closing.json --fixture-pipes --json

PID and PAYLOAD_SHA256 are placeholders. Fixture stdout feeds stdin and fixture
stdin is inherited on FD 3. The supervisor obtains closing evidence after the
assessment_finished marker. Both fresh native attestations must verify within
the same policy/mapping and TPM epoch. This command is not an arbitrary-JVM probe.
Base64 uses java-base64, a JDK **24+ target** and the documented x86-64 AVX <= 2
safety lane; the installed observer launcher remains Java 21.
[Operator procedure](LINUX-VALIDATION.md) ·
[Fixtures](assurance-fixtures/LINUX.md) · [Java shield contracts](docs/JAVA-SHIELDS.md)

## Historical protected qualification

These are genuine archived runs of the unchanged upstream shields pinned at
39923c519f601c687a6c95aff40a3733172d5673, **not tests of this release binary**.

| Recorded engine/run | Baseline JVM A | Guarded JVM B | Attestations |
| --- | --- | --- | --- |
| SQL engine 847f01c, original same-run qualification | COVERAGE_GAP / exit 1 | BEHAVIOR_CORROBORATED / exit 0 | Fresh opening and closing VERIFIED for both |
| Engine source base 05846055917bf616120bd49c48ff4c5557a54289, 2026-12-04 Base64 plus post-load SQL regression | COVERAGE_GAP / exit 1 for both shields | BEHAVIOR_CORROBORATED / exit 0 for both shields | Fresh opening and closing VERIFIED for all four positive assessments |

The later run retained stable identities, healthy controls and empty positive
reason lists. Missing/conflicting evidence remained UNKNOWN; a tampered signature
returned FAILED / exit 1. Base64 used JDK 25 with AVX=2. Historical verification
counts (including the original 62-test milestone) remain in the immutable result
records. Release preparation does not reuse those quotes as current evidence.

[Original SQL provenance](docs/validation/sql-shield-847f01c.json) ·
[Base64 and SQL results](docs/validation/base64-protected-20261204.json) ·
[Qualification scope](docs/BASE64-QUALIFICATION.md) ·
[Recovery history](docs/SHIRUDO-RECOVERY.md)

## Architecture and developer build

| Module | Responsibility |
| --- | --- |
| assurance-core | Evidence contracts, one-use fixture sessions, shield validators and conservative reduction |
| shirudo-cli | Bounded native commands and strict verifier response parsing; no cryptography recreation |
| linux-jvm | Passive procfs discovery and stable process/startup observations |
| orchestrator | Direct Java CLI, optional Spring Boot entry, profiles, report/watch/doctor |
| assurance-fixtures | Controlled H2 SQL and Base64 test workloads; no agent installed in arbitrary JVMs |

Build with JDK 21 and the SHA-256-pinned Maven 3.10.2 wrapper. Fresh bootstrap
uses unzip or the existing JDK jar tool for the same verified ZIP. Cached Maven
installations remain part of the trusted developer environment. Developer smoke
tests additionally need Python 3, jq and GNU utilities.

    export JAVA_HOME=/absolute/path/to/jdk-21
    sh ./mvnw -B --no-transfer-progress verify
    sh distribution/package.sh
    sh testing/distribution_smoke.sh
    sh testing/onboarding_smoke.sh
    PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s testing -p 'test_*.py' -v

The standalone artifact supports:

    java -jar target/dist/kintsugi-0.2.0-alpha.jar --help
    java -Dkintsugi.spring=true -jar target/dist/kintsugi-0.2.0-alpha.jar --help

Normal CLI use avoids Spring initialization; optional orchestration remains
compatible. Local build/test commands are sufficient; GitHub Actions is not a
release prerequisite. [Architecture](docs/ARCHITECTURE.md) ·
[Manual publication instructions](docs/RELEASING.md)

## Security limitations

Experimental, cooperative fixture assurance only. A trusted operator, verifier,
observer OS and immutable inputs remain required. A hostile JVM can emulate a
probe response; no TPM-authenticated link proves Java method execution.
The software-TPM lab does not establish production hardware-backed security.
Generic workloads, co-loaded agents, arbitrary loaders, AVX512 exploit efficacy,
live attach and retirement/reversal remain unqualified.

Nonces must be unpredictable and unique per operator request; there is no persistent
cross-invocation replay database. Filesystem checks are not an atomic sandbox
against same-UID/root or concurrent hostile directory writers. Slow OS/filesystem
operations can exceed best-effort budgets. Local checksum references do not resist
their owner/root rewriting them. Checksums are not publisher signatures.

[Threat model](docs/THREAT-MODEL.md) ·
[Pre-release audit](docs/SECURITY-AUDIT-20261205.md) ·
[Release preparation checks](docs/validation/release-v0.2.0-alpha.md)

No protected lab was accessed during release preparation. No release or tag has
been published by the preparation workflow.
