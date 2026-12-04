# Preserved Shirudo guest recovery

On 2026-12-02, one controlled recovery boot reused the existing protected lab's
disk, TPM state, AK and enrollment. The guest completed Shirudo initialization
and was then powered off normally. The TPM transcript confirmed successful
Shutdown(CLEAR); both daemons exited and a new paired clean checkpoint was
verified. Earlier snapshots remain preserved.

**This is successful guest recovery, not protected Base64 qualification or a
passing overall host-policy verdict.** No Java assessment or two-JVM qualification
was performed during recovery.

[Sanitized recovery summary](validation/shirudo-recovery-20261202.json) ·
[Historical preflight](validation/base64-protected-preflight-20261202.json) ·
[Java shield contracts](JAVA-SHIELDS.md) ·
[Historical SQL qualification](../LINUX-VALIDATION.md)

## Failure mechanism and TPM epoch transition

The pinned upstream commit remains
39923c519f601c687a6c95aff40a3733172d5673, with the previously approved PID namespace
kernel configuration. No upstream runtime source was modified.

The earlier preserved-guest start failed while loading authenticated boot settings.
Its TPM restart retained the old reset epoch but cleared the configuration PCR,
while the durable configuration history still required its prior measurement.
Upstream config_update_boot therefore reused the existing epoch and
check_record rejected the live PCR mismatch with EUCLEAN (reported as
"Structure needs cleaning"). This was an intentional consistency refusal, also
covered by the pinned upstream restart test, rather than a reason to repair
filesystems or delete authenticated records.

After snapshot verification, the approved existing-state maintenance sequence
performed an orderly TPM Shutdown(CLEAR). The next guest Startup(CLEAR) established
a new reset epoch, with the restart counter returning to zero. Native init
advanced the configuration BOOT history for the same signed root. There was no
TPM2_Clear, replacement key/enrollment, manual PCR extension or configuration edit.
Exact counters, PCR values and enrollment identifiers remain private.

Transient service readiness was corrected with Type=exec and bounded checks of
the executable, exact argument bytes, PID/start time, unit invocation, cgroup and
unlimited locked-memory limits. Short private Unix socket paths and permissions
were checked before starting the daemon. A foreground WSL session remained active
through shutdown; transient systemd units alone were not treated as a lifetime
guarantee. Earlier failed attempts and their evidence were retained.

## Actual recovery observations

| Area | Observed result |
| --- | --- |
| Preservation | Paired snapshots and retained boot artifact checks passed; original enrollment and verifier policy were unchanged. |
| Shirudo | Native status ok; LSM attached, keyrings sealed, register bound in the initrd and measurement-chain replay intact. |
| Configuration | New BOOT event, same signed root, no pending activation; configuration history matched the quoted PCR. |
| SQL shield | Previously signed, unchanged java-sql-inj restored during boot with the expected payload identity. No new behavioural assessment. |
| AK continuity | Existing pinned AK name, fresh nonce and valid quote/register signatures confirmed by the existing native verifier. |
| PCR/binding checks | Quote digest, unchanged PCR expectations and initrd-binding checks passed. |
| Target Java | Existing Ubuntu JDK 25.0.5.1 on x86_64 executed with effective UseAVX=2 and EnableDynamicAgentLoading=false. Java 21 remained installed. |
| Shutdown | Normal guest poweroff and successful TPM Shutdown(CLEAR), no host force-kill, empty QEMU error log, verified stopped checkpoint. |

The JDK observation establishes compatibility for subsequent controlled testing.
It does not show that the Base64 agent ran inside this protected guest or that
its fixture's repeated runtime safety check passed there.

## Host-policy verification remains blocked

Fresh diagnostic evidence was checked offline using the existing trusted native
Shirudo verifier, the unchanged policy and required initrd binding. Its overall
verdict was **fail**, solely at the expected-register state check.

The historical policy describes SQL loaded after boot. Recovery restores the
archived SQL shield as part of the init boot set; these are different measured
histories. Successful signatures, AK continuity and PCR/config subchecks cannot
override that failed policy check. The independently predicted restored-at-boot
chain was compared diagnostically but was not accepted, installed or used to
refresh trusted references. The restricted verifier route remained inactive.

An auxiliary quote tool failed while interpreting its PCR input and did not
produce a valid verdict. That failure was retained, not counted as successful
verification. The same immutable evidence was diagnosed with the existing native
verifier as described above; its overall failure remains enforced.

Before further qualification, the operator must separately review the independently
derived SQL-at-boot expectation and new authenticated boot/session mapping.
Expectations must come from trusted build/enrollment artifacts, never from
guest-reported values or automatic policy refresh.

## Lifecycle and remaining qualification

For a future authorized restart, verify the retained clean disk/TPM pair and
immutable boot inputs, use the reviewed existing-state launch and exact identity
checks, and require a new legitimate epoch and authenticated BOOT history.
Do not invoke the fresh-creation/enrollment path over preserved state.

For shutdown, keep WSL active, request normal guest poweroff, wait for the verified
QEMU process to exit and confirm successful TPM Shutdown(CLEAR) before treating
the stopped disk/TPM as a restartable pair. Never simultaneously terminate QEMU
and swtpm as routine cleanup. Unexpected identity, epoch or integrity results
must stop recovery. Detailed environment-specific commands stay in private
operator records. A subsequent restart was not executed in this recovery run.

Protected Base64 qualification still requires:

1. Explicit approval of the independently derived boot policy/session mapping.
2. An authorized signed Base64 artifact, native identity/digest confirmation and
   independently reviewed complete post-load history.
3. Reviewed Base64 fixture supervision with compatible target JDK and repeated
   effective AVX safety checks.
4. A genuine controlled baseline/guarded JVM run with fresh verified opening and
   closing attestations, incomplete/conflicting-evidence negative cases and SQL
   behavioural regression checks.

No Base64 signing/deployment, protected Base64 supervision, opening/closing
assessment pair or protected coverage result was produced by recovery. Historical
SQL qualification and unprotected Base64 results retain their original scope.
No Maven verification was rerun for this documentation-only update; the earlier
97-test host run is historical.

## Security and publication limits

This remains a host-controlled software TPM and explicitly trusted lab observer.
Recovery does not establish hardware-rooted, hostile-guest or production security.
The public JSON is an allowlisted observation summary, not replayable attestation
evidence, enrollment or a replacement for native verification.

Private keys, AK/EK identifiers, nonces, PCR/config/chain values, boot/process
identities, policy files, deployment paths and raw logs/evidence are excluded.
No runtime code, trust policy or release artifact was changed for this update.

## Operator policy/signing preflight (2026-12-04)

An independent recheck reproduced both host-artifact-derived histories and
confirmed that only the expected-chain field differs from the historical SQL
policy. The operator accepted the exact private SQL-at-boot candidate; it has
not been installed. The historical policy and rollback record remain preserved.

The existing authorized signer produced the Base64 artifact from the frozen,
unchanged upstream JAR. Native artifact information matched the independently
derived Java LOAD/name/payload identity, its CMS signature verified under the
existing pinned signer, and a new native prediction using the signed artifact
identity reproduced the frozen post-load candidate. No replacement keys or new
enrollment were created. This confirms a signed artifact, not a kernel load or
protected Base64 behaviour.

Full host Java 21 Maven verification passed **97 tests**, with zero failures,
errors or skips, using cached dependencies. No runtime code changed.
The operator also accepted the exact Base64 post-load policy and conditionally
authorized the existing restricted route and same-state start. Neither policy
was installed. The required authenticated root-preflight report was unavailable;
its actual outcome, fresh verification/boot mapping and supervisor review remain
gates. No guest start, Base64 deployment or protected opening/closing assessment
was performed in this preflight.

[Sanitized preflight results](validation/shirudo-policy-preflight-20261204.json).

## Gate C resume stopped before QEMU (2026-12-04)

A subsequent operator root preflight passed after retiring only the explicitly
approved legacy transport authorization. The legacy guest and its key files were
preserved. The operator then installed the exact accepted SQL-at-boot policy,
with a verified exclusive historical backup; the restricted verifier stayed
inactive. Both accepted phase-policy hashes and the retained signed Base64
artifact were rechecked independently. This supersedes the installation and
authentication status in the earlier preflight section above.

Before startup, all 56 clean checkpoint files matched the preserved guest.
The other 51 immutable inputs, 11 frozen build entries and host executable pins
passed. A WSL keepalive was established. The same-state swtpm launch passed the
bounded exact executable/argv/invocation/process identity checks, but its Unix
control socket appeared as **0770**, contrary to the reviewed **0600** requirement,
despite the transient unit's UMask=0077. The frozen control-channel arguments
omit an explicit socket mode. The installed swtpm documents an explicit Unix
control-channel mode option; a reviewed mode=0600 launch is a candidate
correction, not an operation performed here.

The attempt stopped at that check. QEMU never launched; the console and guest
disk remained unchanged. No permission was widened or rewritten, no launch was
retried, and the verifier remained inactive. At the stop, swtpm remained running
inside its operator-owned 0700 state directory; its private diagnostic log was
empty. Preserve that state and the WSL keepalive until an operator reviews its
controlled shutdown and any corrected launch. Do not rerun the startup/removal
scripts or force-kill processes as a workaround.

No new boot epoch, fresh SQL verification, authenticated boot mapping, Base64
supervisor approval, protected baseline/guarded outcome or opening/closing
attestation was produced. Protected negative cases and a fresh full Maven run
were not executed after the stop; the earlier 97-test host result remains
historical. No Java/runtime code, upstream source, enrollment, TPM/signing key
or additional trust reference changed. The SQL policy staging was the exact
previously authorized phase change; Base64 was not deployed.

Next requires review of the socket-mode correction and safe lifecycle procedure,
then the remaining original Gate C checks and Base64 supervisor gate. Software
TPM/trusted-observer and production-readiness limitations are unchanged.

[Sanitized stopped-attempt summary](validation/shirudo-gate-c-stop-20261204.json).

## Approved corrected startup and fresh native SQL verification (2026-12-04)

A later read-only review found both transient units stopped and the prior swtpm
control socket absent. The journal recorded systemd stopping that swtpm; the
initiator was not established. All 56 checkpoint files still matched the retained
disk/TPM/enrollment state. No additional shutdown/reset command was issued.

The operator approved one corrected same-state startup. Installed swtpm 0.10.1
documented explicit Unix control mode support. Sixteen offline procedure tests
and installed systemd static unit verification passed before execution. The
corrected start used explicit control mode=0600, fresh private logs,
SendSIGKILL=no and a direct foreground WSL anchor retained on success or failure.
The original QEMU NUL arguments, including the trailing kernel-command-line
space, were preserved. Both swtpm and QEMU passed exact stable identity, cwd,
unlimited memlock and lifecycle checks. The new control socket actually passed
the 0600 admission check before QEMU launched. There was no automatic retry,
permission relaxation, kernel/shield rebuild or enrollment/key change.

The current-boot journal records successful initrd completion. A first
observation query incorrectly required the initrd-only service to remain loaded
in the root system manager after switch-root; that query was corrected using
the current-boot journal and authenticated native binding checks. No runtime
change or failed cryptographic verdict was used to correct the observation.
Native status is ok, all seven conditions are OK, and the one restored SQL
payload matches the independently retained signed artifact.

A NEW nonce-bound quote was verified in the operator domain by the existing
root-owned native Shirudo verifier using the exact previously accepted
SQL-at-boot policy and require-initrd. The actual result was **exit 0 / verdict
ok**, with **32 ok checks and one informational note**: operation completion
depends on trusted runtime guards. The existing pinned AK verified; signed TPM
epoch is **3/0**, clock safe, and authenticated BOOT sequence is **3** with the
same approved configuration root. No expected PCR/config/chain reference was
taken from guest output or refreshed. The explicit guest JDK 25 execution
confirmed effective UseAVX=2 and EnableDynamicAgentLoading=false.

Full Java 21 Maven Wrapper offline verification was run freshly after startup:

    sh ./mvnw -o -B --no-transfer-progress verify

It passed **97 tests**, with zero failures, errors or skips. This is a fresh
host test result, separate from the native quote and any protected JVM assessment.

The guest and foreground anchor remain running. The restricted verifier is still
inactive because its authorized activation requires interactive sudo. A private
operator command is prepared to repeat root/process checks, collect NEW evidence
with a NEW nonce, require a new approved-policy native verdict, establish the
observer boot mapping, and activate only the existing loopback-restricted route.
It does not reuse the saved verdict as current attestation or install a policy.

No Java SQL behavioural assessment, Base64 supervisor approval/load,
baseline/guarded coverage outcome, assessment opening/closing attestation pair
or protected negative case has run in this corrected-start attempt. Those remain
gated by route activation and the existing supervisor review. Native host
verification alone does not establish Kintsugi behavioural qualification.
Private operator logs, identity records, policy values and raw quotes stay outside
the repository. No application/runtime code or release was changed.

[Sanitized corrected-start results](validation/shirudo-corrected-start-20261204.json).

## Restricted route audit and genuine SQL regression (2026-12-04)

The activation command did start the existing restricted verifier. Its final
readiness check sampled an empty socket list **37.753 ms before** sshd logged its
loopback listener ready. A separate read-only root post-activation audit passed
for the SAME service instance: exact loopback listener ownership, current-only
restricted key set, ownership, account isolation, resources and unchanged exact
approved SQL policy. The old activation quote remained historical; it was not
replayed as fresh assessment evidence. No activation/startup retry, service
restart, trust refresh or permission relaxation was used.

The current CLI and fixture JARs were transferred into a new private guest lab
directory and compared against independent host SHA-256 values. Existing guest
tools and key files were preserved. New operator profiles used the accepted
policy and signed SQL identity, with the native-verified observer boot mapping.
The actual Java verify-host engine returned VERIFIED through the unchanged
restricted route using NEW nonce-bound evidence.

Two controlled Java 21 SQL JVMs stayed alive during one same-policy run:

| JVM | Actual coverage / exit | Startup / behaviour | Opening / closing |
| --- | --- | --- | --- |
| A | COVERAGE_GAP / 1 | OPTION_ABSENT / BASELINE_OBSERVED | VERIFIED / VERIFIED |
| B | BEHAVIOR_CORROBORATED / 0 | EXPECTED_OPTION / GUARD_OBSERVED | VERIFIED / VERIFIED |

Both had empty reasons and stable full process identities. Closing collection
and verification took 3.813 s and 3.966 s respectively. A separate fresh process
without closing evidence returned UNKNOWN/exit 3 after 10.139 s, with
closing_host_attestation_missing and closing_profile_invalid_or_missing.
All four positive opening/closing raw records were preserved and independently
checked for distinct nonces, consistent approved mapping/policy/AK, quote and
register signatures, and the same signed epoch 3/0.

This is a genuine preloaded-SQL regression in the recovered guest. It does not
claim another fresh-cohort deploy experiment: SQL was restored at boot, and only
B used its startup agent. The sealed JAR was neither read/copied nor replaced.
The original standalone fresh-guest driver admission remains unchanged.

The shared laboratory assessment helper now accepts only an operator-selected
SQL or Base64 shield, preserving SQL as default, and explicitly asserts UNKNOWN
for a conflicting-intent negative case even with verified opening/closing quotes.
Eight repository harness regressions passed. A private one-shot Base64 supervisor
was prepared and reviewed with 15 offline protocol/safety tests. It keeps A alive
before load, uses the exact signed artifact and approved chain/version guards,
requires NEW independent native verification against the exact accepted post
policy before atomic installation, then opens NEW assessment windows. It also
checks missing/conflicting evidence, tampered-signature rejection and post-load
SQL regressions; those protected Base64 steps have NOT executed.

Fresh full Maven verification after the helper change passed 97 tests with no
failures/errors/skips. Unit subprocess reports are labelled synthetic tests,
not lab evidence. No Java application or cryptographic mechanism changed.
The next operator command requires sudo for the already approved post-policy
transition and executes the reviewed Base64 run. No new policy reference, key,
enrollment or VM is proposed. The foreground WSL anchor must remain open.

[Sanitized genuine SQL results](validation/sql-preloaded-regression-20261204.json).

## Protected Base64 and post-load SQL qualification completed (2026-12-04)

The reviewed one-shot operator run completed without a VM or restricted-service
restart. A started before the exact signed Base64 load and retained its identity.
Fresh native verification passed the accepted post-load expectation BEFORE its
exact policy bytes replaced the SQL phase atomically; only expect-chain changed.
Historical and SQL-phase backups, enrollment, TPM identity and original inputs
were preserved. No assessment window crossed the policy transition.

The actual Java Base64 results were A=COVERAGE_GAP/1 and
B=BEHAVIOR_CORROBORATED/0, with fresh VERIFIED opening/closing pairs, empty
reasons and stable identities. Missing closing stayed UNKNOWN/3 after 10.073 s;
conflicting intent stayed UNKNOWN/3 despite verified opening/closing evidence.
A separate signature-only mutation returned FAILED/1 through Java verify-host,
with the genuine original preserved. Post-load SQL A/B also produced the
expected gap/guarded outcomes and fresh verified pairs.

Independent recorded-evidence checks confirmed ten distinct positive/conflict
nonces, approved mapping/AK/window bindings and signed epoch 3/0. Native
before-load, post-load and final verdicts were ok. Existing enrollment/name/EK,
boot/SSH inputs and VM/TPM/verifier process invocations remained unchanged.
The configured policy is the exact previously accepted post-load candidate;
no trust reference was derived or refreshed from a guest report.

The VM and verifier remain active; test fixture JVMs closed. Before any FUTURE
reboot, independently derive and review policy for BOTH persisted shields at
boot. That history differs from this SQL-boot-plus-runtime-Base64 policy.
No unload, reset, rollback, new key/enrollment or release was performed.
Software-TPM/trusted-observer, fixed-fixture and AVX safety limitations remain.

[Complete protected result and restart limitation](BASE64-QUALIFICATION.md) ·
[Allowlisted result](validation/base64-protected-20261204.json).
