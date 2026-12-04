# Kintsugi

Read-only, per-JVM coverage assessment for Shirudo Java shields.
**v0.1.0-alpha** is an experimental Java 21 CLI. A complete fresh-guest
qualification passed; production readiness has not been established.

## Start here

[Concise Linux quickstart](docs/QUICKSTART.md): install without sudo, run
doctor, inventory, report and watch, then follow the operator workflow for
authorized assessment. Observation needs neither Shirudo nor a trust profile.

    sh install.sh --check
    sh install.sh
    export PATH="$HOME/.local/bin:$PATH"
    kintsugi doctor
    kintsugi report

Run the installer commands inside the verified extracted distribution bundle.
Doctor is local and read-only: it never contacts the guest or executes a
verifier. Local readiness is not verified protection. A safe, deliberately
invalid [profile template](examples/operator-profile.example.json) contains
no credentials or trusted measurement values.

Host-only onboarding verification passed **123 tests**, distribution smoke and
clean HOME/environment lifecycle checks. [Results and limitations](docs/validation/onboarding-20261205.md).

## The R24 coverage problem

Shirudo can authenticate a signed Java shield installed on a host while a JVM
started earlier still runs without that guard. Startup environment changes,
service launch routes and per-process options can also leave JVMs with different
coverage under the same measured host state. This is the upstream **R24**
residual: an installed artifact and its TPM measurement do not prove that every
JVM is executing the intended transformation.

Kintsugi correlates independently verified host evidence with a particular JVM's
OS identity, startup configuration and a fresh, nonce-bound cooperative test.
It reports the evidence dimensions separately. A startup option alone is
insufficient to establish guard behaviour.
[Upstream analysis](docs/UPSTREAM-ANALYSIS.md) ·
[Trust boundaries](docs/THREAT-MODEL.md)

## Validated alpha results

The actual engine at `847f01c` assessed both JVMs in one fresh protected Linux
run using the unchanged upstream `java-sql-inj` shield:

| JVM | Launch | Coverage / exit | Behaviour | Opening / closing attestations |
| --- | --- | --- | --- | --- |
| A | Before shield deployment | COVERAGE_GAP / 1 | BASELINE_OBSERVED | VERIFIED / VERIFIED |
| B | After deployment, explicit sealed agent | BEHAVIOR_CORROBORATED / 0 | GUARD_OBSERVED | VERIFIED / VERIFIED |

Both identities remained stable, healthy controls passed and both reason lists
were empty. The missing-closing test returned `UNKNOWN` / exit 3 after 10.085
seconds. **Full Maven verification passed 62 tests**, with no failures, errors
or skips. The framing fix accepts one exact upstream premain banner only for
the independently inspected SQL startup agent; other protocol checks remain strict.

After end-user acceptance fixes, local Maven verification passes **68 tests**,
including six new configuration/help regressions. Distribution tests cover
in-place and replaced launchers and missing/malformed/symlink integrity references.
The protected qualification above remains the recorded `847f01c` run; it was
not repeated for these installer and diagnostic changes.

[Sanitized results and artifact digests](docs/validation/sql-shield-847f01c.json) ·
[Procedure and limitations](LINUX-VALIDATION.md)

## Java shield support (v0.2 development)

| Shield | Implemented behavioural support | Qualification |
| --- | --- | --- |
| `java-sql-inj` | Existing fixed H2 controls and SQL guard discriminator; legacy protocol preserved | Historical protected run above; same-run post-Base64 regression also passed |
| `java-base64` | Fixed Base64 controls, exact guard-vs-JDK rejection, identity/nonce/digest binding; target JDK 24+ and AVX <= 2 safety gate | **Protected A/B qualification passed** on JDK 25 with AVX=2; fixed decoder fixture scope |

The validator is selected from operator intent, and the existing native
signature/attestation and opening/closing checks remain mandatory. Unsupported
shield names are rejected. Missing or conflicting evidence stays UNKNOWN;
a fixture response or startup option cannot establish verified protection.
The observer build baseline remains Java 21. The protected Base64 run used JDK 25
for fixture and CLI; SQL regressions retained Java 21. See [contracts, safe fixture
usage and protected results](docs/JAVA-SHIELDS.md). The original standalone driver
remains SQL-specific; the reviewed operator supervisor reuses its assessment helper.

The preserved Shirudo guest was recovered on 2026-12-02 using its existing disk,
TPM and enrollment. A new TPM reset epoch, authenticated configuration, restored
SQL shield, pinned AK continuity and the existing JDK 25 with effective AVX=2 were
checked. One controlled boot ended in a verified orderly shutdown and a preserved
clean checkpoint.

**Recovery is not protected Base64 qualification.** The native verifier confirmed
signature, nonce, PCR/config and initrd-binding checks, but in that recovery run its overall verdict
was **fail**: the unchanged historical policy expected SQL loaded after boot,
whereas recovery restores SQL in the init boot set. No reference was refreshed
or route activated in that run. No Base64 shield was signed/deployed or two-JVM
assessment performed during that recovery. [Recovery results and remaining gates](docs/SHIRUDO-RECOVERY.md) ·
[Sanitized recovery summary](docs/validation/shirudo-recovery-20261202.json).

A 2026-12-04 operator preflight confirmed the signed Base64 artifact and its
independent predicted history; full host Maven verification passed 97 tests.
At that preflight the artifact was undeployed and protected qualification remained gated by
authenticated operator preflight and fresh protected verification.
[Sanitized preflight results](docs/validation/shirudo-policy-preflight-20261204.json).

A later Gate C root check passed and the exact approved SQL-at-boot policy was
installed with its historical rollback backup preserved. The same-state startup
then **stopped before QEMU**: swtpm's control socket was 0770 rather than the
reviewed 0600. No retry or permission relaxation occurred; the verifier stayed
inactive. No fresh SQL/Base64 assessment or opening/closing attestation exists
for that stopped attempt. The later protected result is recorded below.
[Sanitized stopped-attempt results](docs/validation/shirudo-gate-c-stop-20261204.json).

After explicit approval, one corrected startup succeeded with control socket
0600, exact process identities and a foreground WSL anchor. Fresh native SQL
host verification passed under the accepted policy: 32 checks passed, with one
informational note about trusted runtime guards; the existing AK, signed epoch
3/0 and BOOT sequence 3 verified. Guest JDK 25 ran with AVX=2 and dynamic loading
disabled. Fresh full Maven verification passed **97 tests** with no failures.
The later root post-activation audit passed, and the actual Java engine verified
the restricted route. A fresh same-run SQL regression then produced A
**COVERAGE_GAP / exit 1** and B **BEHAVIOR_CORROBORATED / exit 0**, both with
verified opening/closing attestations and stable identities. Missing closing
evidence stayed **UNKNOWN / exit 3** after 10.139 seconds. This used the preserved
SQL-at-boot state. The subsequent reviewed Base64 run also **passed**: A returned
COVERAGE_GAP/1, B BEHAVIOR_CORROBORATED/0, both with fresh verified opening/closing
attestations and stable identities. Missing/conflicting evidence stayed UNKNOWN/3;
a tampered signature returned FAILED/1. Post-load SQL A/B regression passed.
The exact already approved post-load policy is installed, with backups preserved.
[Protected Base64 results, scope and remaining restart gate](docs/BASE64-QUALIFICATION.md).
[Fresh SQL regression results](docs/validation/sql-preloaded-regression-20261204.json).
[Sanitized corrected-start results](docs/validation/shirudo-corrected-start-20261204.json).

## Architecture

| Maven module | Responsibility |
| --- | --- |
| `assurance-core` | Pure Java evidence records, fixture challenge/session binding and coverage reduction; no Spring dependency. |
| `shirudo-cli` | Bounded native Shirudo calls, strict JSON parsing and operator-supplied verification policy. Shirudo performs the cryptography. |
| `linux-jvm` | Read-only procfs inventory, process lifetime/namespace/executable identity and startup-option inspection. |
| `orchestrator` | Direct CLI entry, optional Spring Boot orchestration, profiles, observation windows and reports; no web server or embedded agent. |
| `assurance-fixtures` | Cooperative H2 and Base64 test JVMs and protocol tests. The signed upstream shield is an external input. |

Operator policy and native verification establish host-state evidence. Procfs
and private fixture pipes establish observer-scoped process and behaviour evidence.
The core combines these into a per-process conclusion. The administrator deploys
the shield separately; Kintsugi does not sign shields, enroll trust or remediate JVMs.

[Architecture details](docs/ARCHITECTURE.md) ·
[Coverage semantics](assurance-core/COVERAGE.md) ·
[Native adapter](shirudo-cli/README.md)

## Install on Linux

Requirements: Java **21**, a POSIX shell and GNU/Linux utilities used by the
scripts: tar, sha256sum, sed, head, cp, cmp, mkdir, mktemp, mv, rm, rmdir, ln,
stat, id and chmod. Select Java with `JAVA_HOME` or PATH.

Download these manual release assets together:

- `kintsugi-0.1.0-alpha-linux.tar.gz`: launcher, installer, uninstaller, JAR and notices/licenses.
- `kintsugi-0.1.0-alpha.jar`: standalone executable JAR.
- `RELEASE-NOTES.md`.
- `SHA256SUMS`.

Obtain the checksums from the trusted release publication. They detect byte
changes; they are not signatures or an independent source of publisher identity.

```sh
sha256sum -c SHA256SUMS
tar -xzf kintsugi-0.1.0-alpha-linux.tar.gz
cd kintsugi-0.1.0-alpha
export JAVA_HOME=/absolute/path/to/jdk-21
sh install.sh --check
sh install.sh
export PATH="$HOME/.local/bin:$PATH"
kintsugi --help
kintsugi doctor
kintsugi inventory --json
```

The default prefix is `$HOME/.local`; no root access is required.
For another user-owned absolute prefix:

```sh
sh install.sh --prefix /absolute/user-owned/prefix
/absolute/user-owned/prefix/bin/kintsugi --help
```

The installer refuses existing installations, dot components or symlinks in prefix paths
and directories writable by other users. Java and Shirudo are installed separately.
The installer does not deploy the shield, configure a verifier or create profiles.

## Developer and operator usage

Use Java 21 and the Maven Wrapper. The local distribution smoke test also needs
`jq` and GNU `find`. No GitHub Actions run is needed:

```sh
export JAVA_HOME=/absolute/path/to/jdk-21
sh ./mvnw --batch-mode --no-transfer-progress verify
jar=orchestrator/target/orchestrator-0.1.0-alpha.jar
java -jar "$jar" --help
java -jar "$jar" inventory --json
sh distribution/package.sh
sh testing/distribution_smoke.sh
sh testing/onboarding_smoke.sh
```

Release assets appear in `target/dist`. See [release notes](RELEASE-NOTES.md)
for manual publication. On Windows, `mvnw.cmd verify` builds the Java project;
Linux procfs is required for inventory and process assessment.

Run native verification in the trusted operator domain using an operator-owned
profile with absolute verifier/evidence paths, a fresh nonce, a UTC observation
window and independently enrolled AK/PCR/config/chain expectations:

```sh
kintsugi verify-host --profile=/secure/operator/run.json --json
kintsugi assess --pid="$pid" --shield="$name" --digest="$payload_sha256" --json
```

The passive assessment command can report incomplete evidence. Qualified fixture
assessment additionally needs opening/closing profiles, the authorized workload's
procfs and dedicated inherited pipes. Use the existing
[protected qualification supervisor](LINUX-VALIDATION.md) and
[fixture guide](assurance-fixtures/LINUX.md). `--fixture-pipes` is for that
explicitly authorized cooperative test process, not a probe of an arbitrary JVM.

Profiles carry `policy`, `nonce`, `evidence`, `window` and, for coverage,
an approved shield/boot mapping. The operator owns nonce uniqueness. Opening and
closing evidence must satisfy the same approved policy and TPM epoch; missing,
expired, contradictory or unverifiable evidence cannot yield positive coverage.
Keep profiles immutable during verification and privately retain raw evidence.

Profiles and evidence imports must be regular, non-symlink files in protected,
immutable operator-owned directories. Named pipes and devices are rejected;
ordinary filesystem operations still do not have a hard real-time deadline.

Invalid configuration returns `error`, `field` and fixed `guidance` fields (or their
text equivalents). Diagnostics identify corrections without echoing supplied
paths, unknown options, policy values or parser exceptions. Missing and unreadable
profiles are distinguished; malformed profiles require checking the documented
schema. Evidence failures retain their existing fail-closed reason codes.

Exit codes are command-specific: 0 for a completed/verified result, 1 for failed
verification or a qualified `COVERAGE_GAP`/`RESIDUAL_EFFECT`, 2 for invalid input,
and 3 for unknown/incomplete evidence. Successful inventory is not a coverage verdict.

## Watch JVM startup evidence (v0.2 development)

Build from source using Java 21 and the Maven Wrapper. This command is under
development for v0.2; the existing v0.1.0-alpha release assets are unchanged.
It reuses the inventory and startup inspector and needs no additional dependency,
database, daemon, root access, or attachment to a JVM.

```sh
export JAVA_HOME=/absolute/path/to/jdk-21
sh ./mvnw --batch-mode --no-transfer-progress verify
jar=orchestrator/target/orchestrator-0.1.0-alpha.jar
# Terminal events; expected startup agent is /run/shirudo-java/java-sql-inj.jar
java -jar "$jar" watch --shield=java-sql-inj
# One JSON object per line, polling after each 1-second pause
java -jar "$jar" watch --shield=java-sql-inj --interval-ms=1000 --json
# Ctrl-C stops monitoring; SIGTERM is also handled.
```

The default pause is 2000ms; integer values from 250 to 3600000ms are accepted.
Processing time is additional to this pause. A shutdown hook interrupts sleeping
polls and waits at most two seconds for the polling thread. Ordinary thread
interruption returns 0; OS signal exits may retain their usual shell status
(for example, 143 for SIGTERM). Output failures return 3. Procfs failures produce
a deduplicated `WATCH_STATUS` event and are retried.

The first scan reports already-visible JVMs (including the observer JVM).
Later events report new discovery, confirmed absence, PID reuse (different
start ticks), identity changes, startup changes, and lost visibility.
A `JVM_DISCOVERED` or `STARTUP_CHANGED` event with
`startup=OPTION_ABSENT` means the expected agent option was not observed.
For example, JSON events carry:

```json
{"event":"JVM_DISCOVERED","startup":"OPTION_ABSENT","startupObservationOnly":true,"hostVerification":"UNKNOWN","behaviour":"INCONCLUSIVE","coverage":"UNKNOWN"}
```

This is an excerpt; actual events also contain schema/version, observation time,
PID/start ticks, expected agent path and a fixed detail code. Reuse events carry
the previous start ticks. Raw arguments, environment contents, exception text,
and attestation profiles are never emitted. Identical state produces no repeated
events; there is no periodic heartbeat or stored event history.

`EXPECTED_OPTION` remains a startup clue: procfs can contain ambiguous launcher
arguments or environment settings. It proves neither agent transformation nor
behavioural protection. `watch` accepts no `--profile`, performs no TPM collection
or behavioural probing, and never caches or reuses attestation evidence.
**Every event has UNKNOWN coverage and INCONCLUSIVE behaviour**, including events
with an expected agent option. Use a separate fresh, authorized `assess` workflow
for stronger evidence.

Tracking is capped at 1024 processes, discovery at 1024 candidates and a one-second
scan budget, with existing per-file bounded startup reads. `SCAN_TRUNCATED`,
`TRACKING_LIMIT` and `VISIBILITY_LIMITED` status details expose incomplete views.
An incomplete scan alone never establishes termination; an absent proc entry
is required. Unreadable identities are reported conservatively and
retained only within the cap. Full process identity remains part of change
detection; an executable/namespace/UID change within the same lifetime is not
labelled PID reuse.

This bounds retained application state, not JVM RSS or external log growth.
Short-lived JVMs between polls can be missed; reuse is detected only while the
previous PID remains tracked. Zombies may remain visible until reaped. Permissions
and namespaces limit discovery, and this is not a fleet-wide or hostile-guest
monitor. Polling does not make the earlier protected qualification continuous.
The current v0.2 development suite passes **129 tests** after the pre-release
security audit; earlier qualification and acceptance counts above remain historical.
See the [security audit and remaining limits](docs/SECURITY-AUDIT-20261205.md).

Earlier, pre-optimization WSL2 measurements on 2026-12-01 (12 CPU threads, approximately 7.4 GiB RAM)
used two 30-second samples after the first poll. CPU is process CPU time divided
by elapsed time, as a percentage of one core; it includes background JVM work.
RSS is the entire Java/Spring CLI process, not incremental polling allocations.

| Pause | CPU time / one-core usage | Final RSS | Peak RSS |
| --- | --- | --- | --- |
| 2000ms | 0.21s / 0.70% | 142.9 MiB | 190.2 MiB |
| 250ms | 0.77s / 2.56% | 163.8 MiB | 181.3 MiB |

The default-interval sample included a controlled fixture starting and stopping;
the fast sample observed the watcher itself. Both remained quiet without changes
and retained UNKNOWN coverage. SIGTERM flushed WATCH_STOPPED in about 0.032s;
terminal output and SIGINT also passed. These small local samples are not a
large-fleet benchmark or a hard memory bound. PID reuse, identity/permission
changes and truncation were tested with deterministic sources; no production
PID reuse was forced and no protected Shirudo qualification was repeated.

## CLI runtime profiles

The default entry calls the existing Java CLI directly; it does not initialize a
Spring context. Help and terminal-only commands defer JSON mapper initialization. Watch JSON events use
the existing streaming JSON generator instead of the data-binding mapper.
Watch JSON events use the existing streaming JSON generator.
The executable JAR still supports the existing Spring orchestration path:

```sh
java -jar "$jar" inventory --json
java -Dkintsugi.spring=true -jar "$jar" inventory --json
```

For a small observer, an optional Serial GC / low initial heap / C1 profile can
reduce RSS without imposing a small maximum heap:

```sh
java -XX:+UseSerialGC -Xms8m -XX:TieredStopAtLevel=1 -jar "$jar" watch --shield=java-sql-inj --interval-ms=2000 --json
```

These flags are opt-in; the launcher preserves the JVM's default GC and heap
policy. Serial GC and C1-only compilation can trade throughput and pause latency
for lower overhead. The standard Boot extraction tool plus this profile reached
sub-50 MiB steady RSS in the controlled samples; the default JAR did not.
No maximum heap, code-cache or thread-stack restriction is forced to reach a
memory target. Larger procfs views and workloads need separate measurement.
See [controlled before/after measurements](docs/CLI-PERFORMANCE.md).

## Remove

Run the uninstaller for the installation's prefix:

```sh
sh "$HOME/.local/lib/kintsugi/uninstall.sh"
# Custom prefix:
sh /absolute/user-owned/prefix/lib/kintsugi/uninstall.sh --prefix /absolute/user-owned/prefix
```

Removal deletes only named installation files. Operator profiles, evidence and
unrelated files are retained. The installer stores a separate, read-only SHA-256
launcher reference. Removal
checks both launcher paths against it, detecting in-place edits and replacements;
a missing, malformed or symlink reference is refused before deleting files.
Restore changed launchers from the checksum-verified bundle, and restore a damaged
reference from a trusted installation record. Do not regenerate a reference from
a modified launcher. The reference is an accidental-change check in the same
user-owned installation, not protection against its owner or root rewriting both
the files and the reference. An unrecognized installation is refused. Additional
files inside the application directory are preserved and
reported; inspect them manually before removing that directory. Remove an existing
installation before installing a replacement.

The standalone asset needs no installation:
`java -jar kintsugi-0.1.0-alpha.jar --help`.

## Multi-JVM report

Use a passive snapshot to compare startup observations for both supported shields:

    kintsugi report
    kintsugi report --json
    kintsugi report --shield=java-base64 --max-jvms=64 --json

Rows are ordered by numeric PID, then shield name. Terminal tables include PID,
start ticks, identity details, startup status and actionable reason codes. JSON
also includes complete namespace/executable/UID identity, observation time,
selection, partial-discovery flags and a code-to-guidance map. Raw command lines
and environment values are never emitted.

Every report row has coverage UNKNOWN, host verification UNKNOWN, behaviour
INCONCLUSIVE and freshBehaviouralProtection=false. EXPECTED_OPTION is a startup
clue, not evidence that an agent ran or that its behaviour is protected.
OPTION_ABSENT alone is not a qualified COVERAGE_GAP. Run assess on an authorized
fixture with independent policy, fresh opening/closing attestations and dedicated
pipes for a verified per-process result. Report accepts no profile or saved-result
input and never reuses archived qualification evidence.

The default is 256 JVMs; --max-jvms accepts 1–1024. Discovery gets a one-second
budget within a five-second best-effort total budget. Incomplete visibility,
truncation or inaccessible identities are explicit and return exit 3; exit 0
means a complete observational snapshot, not verified protection. Exit 2 denotes
invalid options. The reporting JVM itself can be included.

[Report contract, reason codes and measurements](docs/MULTI-JVM-REPORT.md).

## Security and qualification limits

Validated cases cover one fixed H2 Statement path and one fixed Base64
standard-decoder fixture on JDK 25 with AVX=2, explicit startup-agent loading
and bounded intervals in cooperative JVMs. AVX512 exploit efficacy and arbitrary
decoder/workload protection remain unqualified. The lab used a host-controlled
software TPM and explicitly trusted guest observer, with native verification in
the operator domain. It establishes no hardware-rooted or hostile-guest assurance,
generic JVM protection or production readiness. The direct-boot CI kernel is a
lab kernel; compatible protected validation also needs real PID namespace identity.

Systemd environment propagation, general live attach and retirement/in-place
reversal remain separate, unqualified cases. Kintsugi does not attest Java
bytecode. Do not refresh trusted measurements from target output or relax failed
checks to obtain a positive report.

Required validation tooling is retained under `testing/`. Raw lab records,
keys and environment-specific enrollment policy are excluded from release assets.

Kintsugi is [BSD-2-Clause](LICENSE).
[Third-party notices](THIRD-PARTY-NOTICES.md) · [Roadmap](docs/ROADMAP.md)
