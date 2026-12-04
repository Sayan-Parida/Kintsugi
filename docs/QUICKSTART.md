# Linux quickstart

Kintsugi is an experimental, read-only Java 21 CLI. Start with local observations;
Shirudo and an operator profile are **not prerequisites** for inventory, report
or watch. No command installs Java, changes privileges, enrolls trust or repairs
your system automatically.

## Install without sudo

Use the locally built bundle in target/dist, or assets from a trusted manual
release publication. Downloading a checksum beside a file does not independently
authenticate its publisher. Verify the trusted SHA256SUMS before extracting:

    sha256sum -c SHA256SUMS
    tar -xzf kintsugi-0.1.0-alpha-linux.tar.gz
    cd kintsugi-0.1.0-alpha
    sh install.sh --check
    sh install.sh
    export PATH="$HOME/.local/bin:$PATH"
    kintsugi doctor

Requirements: Linux/WSL, Java **21**, a POSIX shell and standard GNU core utilities
(including tar and sha256sum). No Maven, jq or Shirudo installation is needed
to use the bundle. If Java is missing or another version is selected, install
JDK 21 through your normal approved package source, then set
JAVA_HOME=/absolute/path/to/jdk-21. Kintsugi never runs a package manager.
The installer checks dependencies before creating installation directories.
Prefix paths must have no dot components or symlinked parents.
Use sh install.sh --prefix /absolute/user-owned/prefix for a custom location.
Shell startup files are never edited; export PATH again in a new shell or
add the printed path through your normal shell configuration process.

## Observe JVMs

    kintsugi --help
    kintsugi inventory --json
    kintsugi report
    kintsugi report --shield=java-base64 --max-jvms=64 --json
    kintsugi watch --shield=java-sql-inj --interval-ms=2000

Stop watch with Ctrl+C. It emits state changes rather than repeating a snapshot.
Run these in the PID/mount namespace of the JVMs you are authorized to observe.
No visible JVMs can be a valid empty result. Other-user permissions, hidepid and
namespace boundaries can limit visibility; do not relax them to obtain a pass.

Startup options are observations, **not verified protection**. Report/watch
coverage remains UNKNOWN. Report exit 3 means a partial or unavailable snapshot.

## Diagnose local readiness

    kintsugi doctor --json
    kintsugi doctor --shirudo-dir=/absolute/local/shield-directory
    kintsugi doctor --profile=/private/operator/fresh-profile.json

Doctor checks the running Java version, local procfs self-readability, local
SQL/Base64 artifact availability and (if supplied) profile schema, challenge
window and verifier/evidence file metadata. It never invokes the verifier,
contacts Shirudo/SSH, reads quote contents, scans other JVMs, or tests a shield.
It cannot validate enrollment provenance, transport restrictions, signature
authenticity or other-process visibility. Paths, profile values and credentials
are not echoed. Resource use is fixed: seven checks without a profile or nine
with one, at most five one-byte procfs reads plus the existing 64 KiB profile cap.
Ordinary local filesystem operations can still block; this is not a hard timeout.

OK means a **local prerequisite**, never trust. WARNING and NOT_CONFIGURED are
nonfatal: optional verification components are not required for observation.
Exit 0 means no local ERROR, 3 means an unavailable prerequisite, and 2 means
invalid CLI/profile configuration. Java must already start for doctor to run;
the packaged launcher diagnoses missing/incompatible Java first.

## Authorized verification and assessment

Obtain independently reviewed AK/PCR/configuration/measurement expectations
and a restricted verifier route from the responsible operator. Never copy values
from a guest quote or automatically refresh a policy after a mismatch.
The bundled examples/operator-profile.example.json is a **deliberately invalid
schema template**, with no credentials or trusted measurements. Do not use it as
a live profile. In the source tree it is under examples/; after installation it
is under $HOME/.local/lib/kintsugi/examples/.

The operator must supply fresh nonce-bound opening and closing profiles, a
current approved boot/shield mapping and dedicated cooperative fixture pipes.
Windows must be at most 60 seconds. Never edit an old nonce or timestamp to make
stale evidence appear current. Keep input files regular, non-symlinked, immutable and in protected operator-owned
directories. Named pipes/devices are rejected; same-user hostile writers are
outside this boundary. Keep raw records private; a profile contains
policy and evidence references, not private signing keys.

    kintsugi verify-host --profile=/private/operator/opening.json --json

For a specifically authorized test JVM, use the existing supervisor workflow
in LINUX-VALIDATION.md with:

    kintsugi assess --pid=PID --shield=java-sql-inj --digest=PAYLOAD_SHA256 \
      --profile=/private/operator/opening.json \
      --closing-profile=/private/operator/closing.json --fixture-pipes --json

PID and PAYLOAD_SHA256 above are placeholders. Fixture stdout must be connected
to CLI stdin and fixture stdin inherited on FD 3; this is not an arbitrary-JVM
attachment command. The supervisor must collect closing evidence *after*
assessment_finished and supply it within the bounded closing wait. Do not run
this against production workloads. Base64 uses java-base64 and requires a
JDK 24+ target with the documented AVX safety lane. The observer launcher remains
Java 21. Missing, expired, conflicting or unverifiable evidence stays UNKNOWN;
failed native verification fails closed.

Exit 1 indicates failed verification or a qualified COVERAGE_GAP/RESIDUAL_EFFECT,
2 invalid input, 3 unknown/incomplete and 0 the command-specific completed result.
Only a fully verified authorized assessment can corroborate behaviour.
The swtpm lab does not establish production hardware-backed security.
In the source repository see LINUX-VALIDATION.md, docs/JAVA-SHIELDS.md and
assurance-fixtures/LINUX.md. These operator procedures are not bundled lab setup.

## Remove cleanly

    sh "$HOME/.local/lib/kintsugi/uninstall.sh"

For a custom prefix, invoke its uninstaller with --prefix and the same absolute
prefix used to install. Modified launcher or missing/changed integrity reference
causes removal to stop. Linked content directories or prefix parents also stop
removal before deletion. Restore from a trusted bundle/installation record;
do not bypass the checks. User configuration, evidence and unrelated files
are preserved. Additional application files are preserved and reported.
