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
