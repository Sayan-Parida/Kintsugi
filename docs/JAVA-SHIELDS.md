# Java shield behavioural validation

The reviewed upstream checkout is pinned at
`39923c519f601c687a6c95aff40a3733172d5673`. Its Java packages are
`java-sql-inj` and `java-base64`; `upatches/test/BadDecoder.java` is a
test program, not another shield. Upstream source and agent implementations
were not modified.

| Shield | Behaviour contract | Status |
| --- | --- | --- |
| java-sql-inj | Fixed H2 scalar controls; discriminator is scalar or exact SQL guard exception | Existing SQL protocol preserved; historical fresh-cohort qualification and current post-Base64 A/B regression passed. |
| java-base64 | Fixed standard decoder controls; 66-byte malformed tail is rejected by stock JDK or the exact upstream guard | Protected A/B qualification passed with unchanged agent on JDK 25, AVX=2; fixed standard-decoder fixture scope. |

## Contract and trust boundaries

`ShieldBehaviorValidator` in assurance-core defines readiness checks, challenge
format and shield-specific outcome validation. `ShieldValidators` is a fixed
allowlist selected from operator intent. Fixture-provided names cannot select
a strategy. CLI assess/watch and CoverageService reject unknown names; there
are no aliases, discovery plugins, downloaded validators or new runtime libraries.
Each assessment still selects one intended shield. Co-loaded agents, even two
registered shields, retain CONFLICTING_OPTIONS and UNKNOWN until a separately
reviewed multi-agent policy exists; registration does not approve other agents.

`FixtureAssessmentSession` retains common authorization, TTL, one-use nonce,
record bounds/duplicate detection, timestamps and full before/after OS identity
checks. The intended shield name and payload digest must match the independently
approved host mapping. The native verifier remains responsible for signatures,
pinned AK/PCR/config/chain policy and genuine evidence. The application still
requires passing opening/closing verification, compatible TPM epoch and stable
process identity before a positive coverage result.

A strategy returns a candidate behavioural observation. It cannot enroll policy,
declare host verification, qualify a response by itself or override missing
evidence. The core combines independently bound evidence as before; incomplete,
contradictory, stale, cross-shield or mismatched-digest records remain UNKNOWN.
Inventory and verify-host remain generic observations/native host verification;
they do not register additional behavioural shields.

The SQL challenge remains exactly `CHECK <canonical UUID>`, preserving the
qualified fixture format. Optional contradictory shield/fixture/digest tags are
rejected. The one exact SQL premain stdout banner remains permitted only for an
independently inspected SQL agent and matching identity. No Base64 banner
exception was added; the upstream Base64 agent writes diagnostics to stderr.

Base64 uses:

```text
CHECK <canonical UUID> java-base64 <approved payload SHA-256>
```

The fixture echoes that digest only to bind its response to the challenge.
It is not a measurement or trust source. Never replace a signed upatch payload
digest with a raw agent-JAR checksum or derive approved references from a response.
The session uses the operator's existing intended digest and verified mapping.

Base64 ready/check records require shield=java-base64, fixture=base64-tail-v1,
java_feature >= 24, architecture=x86_64 and safety=avx_le_2. Runtime feature must
remain equal between ready and response. Responses additionally require the exact
nonce/digest/identity, fresh timestamps, healthy decoded controls before/after,
and consistent discriminator/behaviour fields. Known stock-JDK rejection messages
produce jdk_rejection; only the upstream literal guard message produces
guard_exception. Other exceptions, successful candidate decoding, missing
controls or unsupported runtime/safety metadata are inconclusive.

## Controlled Base64 fixture

The upstream agent needs release 24+ for its Class-File API. The Kintsugi
build targets Java 21 bytecode. The protected Base64 run used JDK 25 for fixture
and CLI; SQL regressions retained Java 21.
A Java 21 baseline fixture is useful for development but cannot qualify a Base64
session. The local agent check used a privately extracted Ubuntu JDK 25 toolchain;
system Java and the VM were unchanged.

The fixed candidate matches upstream BadDecoder: 64 A characters followed by A=.
To avoid the potentially unsafe AVX-512 path, the fixture checks the effective
HotSpot UseAVX option and refuses the candidate unless it is 0, 1 or 2 on x86-64.
This check runs again immediately before decoding. Unknown/missing flags,
unsupported architectures or an unsafe value produce safety_blocked. The fixture
accepts no caller-supplied Base64 data. Input framing and remembered nonces are
bounded. This tests the guard's Java-level shape rejection with AVX-512 disabled;
it is not an exploit or AVX-512 hardware efficacy test.

Build with the existing Maven wrapper. SQL's default fixture-JAR main class is
unchanged. Launch the new fixture explicitly in an operator-owned test process:

```sh
export JAVA_HOME=/absolute/path/to/jdk-21
sh ./mvnw -B --no-transfer-progress verify
fixture=assurance-fixtures/target/assurance-fixtures-0.2.0-alpha.jar
java24=/absolute/path/to/jdk-24-or-newer/bin/java
"$java24" -XX:UseAVX=2 -XX:-EnableDynamicAgentLoading -cp "$fixture" dev.kintsugi.fixtures.Base64ShieldFixture baseline
# With an already built, unchanged upstream agent: local unprotected test only
"$java24" -XX:UseAVX=2 -XX:-EnableDynamicAgentLoading -javaagent:/absolute/test/java-base64.jar -cp "$fixture" dev.kintsugi.fixtures.Base64ShieldFixture guarded
```

For local agent tests, build an isolated copy of the pinned package with its
official `build.sh --jar-only` using JDK 24+. This creates an unsigned local
agent, not a trusted Shirudo artifact. Do not change upstream source or use
local success as signature/attestation evidence.

The engine accepts Base64 through the existing authorized fixture-pipe route:

```sh
java -jar "$cli" assess --pid="$pid" --shield=java-base64 --digest="$approved_payload" --profile="$opening" --closing-profile="$closing" --fixture-pipes --json
```

This command requires the same supervisor-owned private inherited FDs and fresh,
independently trusted profiles described in the existing fixture guide. It is
not a shell probe of an arbitrary JVM. The standalone LINUX-VALIDATION.md driver remains
SQL-specific. The protected Base64 operator supervisor described below reuses its
shared assessment helper and retains all existing identity/evidence checks.

## Historical local validation before protected qualification

Full Java 21 Maven verification passed 97 tests with no failures/errors/skips.
Tests cover preserved SQL framing/session semantics, cross-shield confusion,
digest mismatch/missing fields, runtime/safety gates, nonce reuse, incomplete
evidence and safe live unshielded fixture behaviour.

On JDK 25, the unchanged upstream agent was actually loaded with -javaagent.
Three controlled challenges without it produced BASELINE_OBSERVED and three
with it produced GUARD_OBSERVED through the registered Java validator, with
healthy controls. The full Java assessment CLI returned UNKNOWN / exit 3 for
both processes because no trusted host evidence was provided. Local challenges
used an explicit synthetic zero digest token, never an enrolled measurement.
No synthetic verified Host was used in the live check. Unit protocol tests use
clearly labelled synthetic host mappings.

[Sanitized local results](validation/base64-local-20261202.json) contain public
artifact provenance and allowlisted outcomes. Raw identities/records remain in
private operator logs. No private signing keys or enrollment data were accessed.

At that stage, protected Base64 qualification remained open. A compatible guest JDK was later
confirmed during recovery (below); qualification still needs an operator-signed
upatch and independently reviewed digest/chain/PCR mapping,
fresh opening/closing attestations and controlled protected fixture supervision.
Do not refresh measurements from target output, bypass sealed-file restrictions,
or reprovision/reset the preserved guest to make that pass. The existing SQL
qualification and software-TPM limitations remain historical and unchanged.
No live attach, retirement, MIME/URL decoder, generic JVM protection, production
or hardware-rooted assurance is established by these local checks.

## Protected attempt stopped at preflight (2026-12-02)

This historical preflight preceded the successful guest recovery below; the
protected Base64 execution itself did not start.
[Sanitized preflight record](validation/base64-protected-preflight-20261202.json).

- No QEMU/swtpm guest was running. Preserved guest disk, TPM and enrollment
  state are present, but its previous transient user units report not-found.
  The pinned upstream creation path refuses the existing state directory and
  has no resume option. It was not invoked to replace or recreate the guest.
- The restricted verifier service is inactive. Its root-owned, non-writable
  policy still matches the approved SQL template and the AK-only acceptance
  record. The receiver correctly requires exact policy arguments and initrd
  verification. That policy is not an approved Base64 post-load chain.
- The preserved guest's last documented JDK is 21; no live JDK 24+ or AVX safety
  check was possible. The private host JDK 25 and earlier local guard results
  do not establish target compatibility.

Lab actions stopped at these gates. No signing, deployment, verifier activation,
policy update, enrollment reset, guest boot/reprovisioning or fresh quote
collection was performed. Base64-specific protected supervision was not
implemented or executed after the stop. There are no new opening/closing
attestation verdicts, protected coverage results, protected negative cases or
protected SQL regression results to publish.

Independent host checks were completed: full Maven verification passed 97 tests,
zero failures/errors/skips, including the existing SQL fixture, SQL session and
stdout-framing regressions. Incomplete/conflicting evidence remained UNKNOWN
in those host regression tests; this is not a protected-guest negative test.

## Preserved guest recovery (2026-12-02)

A later approved preservation-only recovery completed one guest boot, then normal
poweroff with a recorded successful TPM Shutdown(CLEAR). Disk/TPM snapshots and
existing enrollment were preserved. Native init established a new reset epoch,
advanced the authenticated configuration BOOT history and restored the unchanged
signed SQL shield. Guest JDK 25.0.5.1 ran on x86_64 with effective UseAVX=2 and
dynamic agent loading disabled; Java 21 was retained.

Fresh diagnostic evidence confirmed the existing pinned AK, quote/register
signatures, nonce, PCR/config consistency and initrd binding. **The unchanged
host-policy verdict still failed** its expected-register check: the historical
policy models a SQL load after boot, while this boot includes SQL in its init set.
No failed verdict was converted to verified evidence and no candidate chain was
accepted or installed. The restricted verifier route remains inactive.

This removes the guest-recovery and target-JDK preflight blockers, not the
measurement-policy or protected-supervision gates. The recovery quote is not an
opening/closing pair for Kintsugi. No protected Base64 fixture, negative case or
SQL behavioural regression was run. The historical SQL qualification and local
unprotected Base64 results remain separate records.

Next: independently review the SQL-at-boot policy/session mapping, then the
signed Base64 artifact and complete post-load history before authorizing the
minimal supervisor and genuine two-JVM qualification. Never derive trusted
references from guest output or refresh policy automatically.

[Recovery details and limitations](SHIRUDO-RECOVERY.md) ·
[Sanitized summary](validation/shirudo-recovery-20261202.json).

## Gate C SQL regression and reviewed Base64 supervision (2026-12-04)

The restricted route's read-only root audit and actual Java verify-host passed.
In the preserved SQL-at-boot state, real same-run Java assessments distinguished
the unguarded JVM (COVERAGE_GAP/1) from the SQL-agent JVM
(BEHAVIOR_CORROBORATED/0). Both opening/closing pairs were VERIFIED with stable
identities and empty reasons. Missing closing evidence remained UNKNOWN/3.
[Sanitized SQL regression](validation/sql-preloaded-regression-20261204.json).

The existing lab helper supports an explicit allowlisted shield argument without
changing the standalone SQL driver's fresh-guest rule or the Java application:

    assessment(args, baseline, "A", "consistent", workspace, "COVERAGE_GAP",
               shield="java-base64")

It also has a conflicting-intent negative case that requires actual UNKNOWN/3,
host_shield_conflict and verified opening/closing evidence. Eight harness tests
exercise selection, preserved SQL behaviour and fail-closed negatives; their
synthetic subprocess reports are not attestation or protected lab evidence.

The private reviewed Base64 supervisor/controller is prepared with 15 offline
protocol/order checks. It retains all existing identity and freshness checks,
requires JDK 25/effective AVX 2/dynamic loading disabled, starts A before the exact
signed load, and waits for independently verified installation of the already
accepted post-policy OUTSIDE assessment windows before starting B and collecting
fresh evidence. It uses one intended agent per JVM and retains Java 21 for SQL
regressions. No new Python application service, dependency or crypto mechanism.

That review preceded the completed protected run below. A future reboot after
the persistent Base64 load restores a different boot set and still needs
separately reviewed independent expectations; do not refresh references from
the target.


## Genuine protected Base64 qualification completed (2026-12-04)

The actual Java engine produced A=COVERAGE_GAP/1 and
B=BEHAVIOR_CORROBORATED/0 in the SAME controlled run, with fresh VERIFIED
opening/closing pairs, empty reasons and stable identities. A started before
the guarded signed load; B used only the unchanged sealed Base64 agent. The
accepted post-policy was independently verified and installed outside assessment
windows. No signature/attestation/identity/safety check was relaxed.

Missing closing and independently conflicting intent both remained UNKNOWN/3;
the conflict case had VERIFIED opening/closing evidence. A one-bit signature
mutation in a separate copy returned FAILED/1 through actual Java verify-host.
The genuine original quote was preserved. SQL A/B also passed afterward with
the same fixed post-policy, fresh evidence and one intended agent per JVM.

The completed run used JDK 25.0.5.1, effective UseAVX=2 and dynamic loading off
for Base64. It validates healthy fixed controls and the exact guard-vs-JDK
rejection distinction with AVX512 disabled. It is not an AVX512 exploit test or
general Base64/JVM protection claim.

[Architecture, commands, complete outcomes and limits](BASE64-QUALIFICATION.md) ·
[Sanitized machine-readable results](validation/base64-protected-20261204.json).
