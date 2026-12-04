# Protected Base64 qualification — 2026-12-04

The actual Java assessment engine passed the controlled Base64 A/B qualification
in the preserved Shirudo guest, followed by SQL A/B regression in the same
post-load state. This is scoped laboratory evidence, not production readiness.
[Sanitized machine-readable results](validation/base64-protected-20261204.json).

## Architecture and provenance

Shirudo supplied its unchanged signed-load enforcement, sealed agent, measurement
register, TPM quote/certification and native verification. Kintsugi supplied the
existing Java procfs identity/startup checks, shield-specific fixture session and
coverage reduction. The operator supervisor owned dedicated fixture pipes and
administrative phase ordering; it did not replace the Java classifier or native
cryptography. The existing restricted SSH route performed native verification in
the operator domain with fixed operator-owned policy and the same pinned AK.

The upstream shield pin remained 39923c519f601c687a6c95aff40a3733172d5673.
The engine source/build base was 05846055917bf616120bd49c48ff4c5557a54289.
Transferred CLI/fixture/helper/signed-artifact hashes were checked against trusted
host copies before execution. No upstream agent source or application crypto code
changed. Private artifact manifests, exact policy values and raw records remain
outside Git.

Base64 used the existing guest JDK 25.0.5.1 with effective UseAVX=2 and dynamic agent
loading disabled. The fixture checked its safety lane before each fixed candidate.
The SQL regressions retained Java 21. Guarded JVMs each had one intended agent;
the host held both signed shields. The original disk, TPM identity, enrollment and
keys were retained; no guest restart, reset, reenrollment or signer access occurred.

## Controlled phases and trust boundaries

1. Fresh native verification passed the previously accepted SQL-at-boot policy.
   The existing restricted service, exact transport inventory and original
   QEMU/swtpm process identities were checked.
2. A started without an agent and remained the same process across the Base64
   load. The exact existing signed artifact was loaded through the unchanged
   native loader with the approved pre-chain and independently pinned host-bundle
   version guard. Native signature verification and all prechecks remained active.
3. A NEW quote passed the independently derived, already accepted post-load
   policy BEFORE root atomically installed its exact bytes. Only expect-chain
   changed; historical and SQL-phase rollback records were preserved. The service
   instance and restrictions stayed unchanged.
4. No assessment window was open during that transition. Only afterward did the
   actual Java verify-host command pass through the restricted route, B start
   with its sealed Base64 agent, and new opening/closing collections begin.
5. Each assessment used new nonces, the same accepted post-policy, stable complete
   process identities and signed TPM epoch 3/0. No earlier activation quote was
   promoted into current evidence.
6. After the Base64 cases, SQL A/B ran with fresh SQL-specific operator mappings
   and the unchanged post-load policy. Final native verification and service/
   VM/TPM identity checks passed.

Baseline A's readiness record was a process observation, not attestation.
Challenge/session freshness began with new verified opening evidence; the
existing 60-second windows and 10-second closing collection limit were preserved.

## Actual Java outcomes

| Case | Coverage / exit | Startup / behaviour | Opening / closing | Closing latency |
| --- | --- | --- | --- | --- |
| Base64 A | COVERAGE_GAP / 1 | OPTION_ABSENT / BASELINE_OBSERVED | VERIFIED / VERIFIED | 3.316s |
| Base64 B | BEHAVIOR_CORROBORATED / 0 | EXPECTED_OPTION / GUARD_OBSERVED | VERIFIED / VERIFIED | 2.915s |
| SQL A after Base64 load | COVERAGE_GAP / 1 | OPTION_ABSENT / BASELINE_OBSERVED | VERIFIED / VERIFIED | 3.023s |
| SQL B after Base64 load | BEHAVIOR_CORROBORATED / 0 | EXPECTED_OPTION / GUARD_OBSERVED | VERIFIED / VERIFIED | 2.907s |

All four positives had empty reasons and stable identities. Base64's registered
validator accepted the fixed healthy controls and exact stock-JDK versus upstream
guard outcomes. The safe stock JDK already rejects this candidate in the chosen
AVX lane; this validates the Java-level guard distinction, not exploitation or
AVX512 hardware-path efficacy. A measured host shield alone did not qualify A.

## Actual negative cases and evidence audit

- Missing closing: actual assess returned UNKNOWN/3 after 10.073s. Opening was
  VERIFIED, closing UNKNOWN, with closing_host_attestation_missing and
  closing_profile_invalid_or_missing. The closing file was absent.
- Conflicting intended payload versus independently mapped shield: actual assess
  returned UNKNOWN/3 with host_shield_conflict and behavior_evidence_missing,
  despite BOTH new opening/closing attestations being VERIFIED. Identity stayed
  stable; no malformed response was accepted as protection.
- Tampered signature: the genuine newly collected quote was preserved. A separate
  copy changed exactly one signature bit and nothing else. Actual Java verify-host
  returned FAILED/1. It was a labelled negative case, not positive evidence.

Ten distinct nonces were independently checked across the four positive pairs
and the conflict pair, together with matching policy/AK/observer bindings,
signatures, signed epoch and issue/expiry ordering. Native before-load,
post-load and final verdicts were ok. The post-load/final native verdicts each
contained 32 ok checks and 2 informational notes, including dependence on trusted
runtime guards and the planned runtime event. None was a failed check bypassed.
Raw profiles, quotes, receipts, process records and diagnostics are private.

## Commands and verification

The operator used the reviewed one-shot laboratory controller with sudo.
Its environment-specific command and private sources are deliberately excluded
from public documentation. The underlying application commands were:

    java -jar orchestrator-0.2.0-alpha.jar verify-host --profile=/secure/operator/phase.json --json
    java -jar orchestrator-0.2.0-alpha.jar assess --pid="$pid" --shield=java-base64 --digest="$approved_payload" --profile="$opening" --closing-profile="$closing" --fixture-pipes --json

The second command requires the supervisor's dedicated fixture channels and FD3;
it is not a probe of an arbitrary JVM. Native load kept expect-chain and
expect-version-id guards, and native verification kept require-initrd and every
accepted AK/PCR/config expectation.

Full Maven verification for the tested code passed 97 tests, with no failures,
errors or skips. Eight repository harness regressions and 15 private offline
supervisor/protocol checks also passed; their synthetic reports are distinct from
the genuine lab outcomes above:

    sh ./mvnw -o -B --no-transfer-progress verify
    python3 -B -m unittest discover -s testing -p 'test_*.py' -v

No Java source changed after those checks; this result publication changes
documentation only. No release was published.

## Current state, remaining gate and limitations

The VM, swtpm and restricted verifier remain active under the exact accepted
post-load policy. Qualification fixture JVMs closed. No rollback or unload was
performed and no original snapshot/enrollment was replaced.

There is no blocker for this scoped completed qualification. Before a FUTURE
reboot, independently derive and review expectations for BOTH persisted shields
in the boot set. That differs from the current SQL-at-boot plus runtime-Base64
history. Do not restart with assumed references, learn them from guest PCRs,
reset TPM state or restore disk/TPM separately to force verification.

This remains a host-controlled software TPM and explicitly trusted observer.
It establishes no hardware-rooted, hostile-guest or production assurance.
MIME/URL decoders, arbitrary workloads, AVX512 exploit efficacy, co-loaded agents
in one JVM, live attach and retirement remain unqualified. These archived results
describe one bounded interval and never replace new nonce-bound evidence.
