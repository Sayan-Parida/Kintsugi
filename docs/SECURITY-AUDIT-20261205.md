# Pre-release security audit — 2026-12-05

Reviewed baseline: 61abd8c8c9bbc7b17c3903817d8047e4f3577394. This is a source/dependency and host-only regression
audit, not a penetration-test certification or a new protected qualification.
All five Java modules, CLI commands, installer/launcher/remover, build setup,
existing Python qualification harness, tests and public security claims were
reviewed. No protected guest, verifier, enrollment, private lab record or trust
policy was accessed or modified. No release was published.

Subsequent v0.2.0-alpha release preparation pins and tests the Maven ZIP download
checksum, addressing the bootstrap-checksum limitation recorded below.
The existing-cache and other trust limitations remain.
See [release preparation](validation/release-v0.2.0-alpha.md).

## Confirmed findings and resolutions

Severity reflects the implemented cooperative/local CLI threat model. No
critical/high application exploit or signature-verification bypass was established.
Upstream component severities are separate from Kintsugi reachability.

| ID | Severity | Confirmed problem | Resolution / regression |
| --- | --- | --- | --- |
| KSA-01 | Medium, local integrity | Uninstaller followed a linked content-directory parent and deleted an unrelated named file outside the installation before reporting failure. | Refuse linked licenses/examples and prefix parents before the first delete. Mirror prefix validation in installation; refuse dot components and alternate all-slash root spellings. Distribution regressions preserve external files and the still-installed launcher/JAR. |
| KSA-02 | Low, local availability | Profile/quote byte limits applied only after opening the input. A FIFO blocked doctor/profile loading indefinitely; the quote loader had the same opening pattern. | Require regular non-symlink inputs and open with NOFOLLOW_LINKS; retain 64 KiB profile / 8 MiB evidence caps. FIFO, directory, symlink and oversized-input tests reject before verification. |
| KSA-03 | Low, fixture availability | SQL fixture used unbounded readLine before validating command length, allowing an arbitrarily long malformed input allocation. | Share the existing Base64 256-character framing rule with SQL. Regression rejects after 257 characters without reading an unending line; valid SQL/Base64 protocol tests remain unchanged. |
| KSA-04 | Low, public adapter misuse | Public Shirudo adapter admitted one-byte challenges, inconsistent with the CLI profile's existing 16-byte minimum. A caller has at most 256 distinct one-byte values. | Require 16–64 hexadecimal bytes before collect/attest/verify execution. Regression rejects short, odd and oversized challenges. Entropy and cross-request uniqueness remain operator responsibilities. |

Concrete original source locations:

- KSA-01: [uninstaller nested removal](https://github.com/Sayan-Parida/Kintsugi/blob/61abd8c8c9bbc7b17c3903817d8047e4f3577394/distribution/uninstall.sh#L38); examples-directory
  removal had the same issue. Reproduction installed a normal temporary bundle,
  replaced licenses with a link to an audit-owned directory and invoked removal.
  **Actual result:** exit 1, external Apache-2.0.txt deleted. This is local data
  loss, not a demonstrated privilege escalation.
- KSA-02: [profile open](https://github.com/Sayan-Parida/Kintsugi/blob/61abd8c8c9bbc7b17c3903817d8047e4f3577394/orchestrator/src/main/java/dev/kintsugi/orchestrator/OperatorProfile.java#L20) and [quote open](https://github.com/Sayan-Parida/Kintsugi/blob/61abd8c8c9bbc7b17c3903817d8047e4f3577394/orchestrator/src/main/java/dev/kintsugi/orchestrator/OperatorProfile.java#L86).
  **Actual reproduction:** doctor with an audit-owned FIFO still blocked after
  two seconds; only that audit-owned subprocess was terminated. New tests reject
  those types within one second and never invoke a verifier.
- KSA-03: [SQL fixture command read](https://github.com/Sayan-Parida/Kintsugi/blob/61abd8c8c9bbc7b17c3903817d8047e4f3577394/assurance-fixtures/src/main/java/dev/kintsugi/fixtures/SqlShieldFixture.java#L50). Length checking after readLine
  cannot bound allocation. The common reader stops before consuming oversized
  input; neither SQL strings nor upstream shields changed.
- KSA-04: [native adapter nonce admission](https://github.com/Sayan-Parida/Kintsugi/blob/61abd8c8c9bbc7b17c3903817d8047e4f3577394/shirudo-cli/src/main/java/dev/kintsugi/shirudo/ShirudoCli.java#L180). The CLI profile path already
  enforced 16 bytes and was not shown to suffer a short-nonce replay.

Fixes are in distribution/install.sh, distribution/uninstall.sh,
OperatorProfile.java, FixtureInput.java, both fixture entry points and
ShirudoCli.java. Regressions are in EvidenceSnapshotTest, FixtureInputTest,
ShirudoCliTest and testing/distribution_smoke.sh.

## Dependency review and remediation

The baseline [standalone adapter override](https://github.com/Sayan-Parida/Kintsugi/blob/61abd8c8c9bbc7b17c3903817d8047e4f3577394/shirudo-cli/pom.xml#L16) resolved Databind 2.20.1
in shirudo-cli while the packaged orchestrator already used 2.21.8. Exact-version
OSV matching returned 12 advisories for 2.20.1. Kintsugi uses fixed records/tree
parsing, no default polymorphic typing, JSON views, identity references or
InetAddress/Path deserialization; the review did not establish the conditions
needed to exploit those advisories. Removing the stale override makes all
modules inherit the existing managed 2.21.8.

Build plugin realms independently carried vulnerable Plexus Utils 3.5.1/3.6.0
and Commons Lang 3.14.0/3.16.0. Root plugin-management overrides select the
compatible Plexus **3.6.1 backport** and Lang **3.18.0** for resources/shade/Boot
plugin realms. The existing Maven 3.9.9 distribution included Plexus 3.5.1 and
Guava 33.2.1-jre. The wrapper now selects vendor-recommended Maven **3.10.2**,
whose checked libraries include patched Plexus 3.6.4 and Guava 33.8.0-jre.
These are dependency-risk remediations, not assertions of an exploitable
application route or 14 separate Kintsugi vulnerabilities.

Sources used:

- [Jackson maintainer advisories](https://github.com/FasterXML/jackson-databind/security/advisories);
  examples: [record ignore bypass](https://github.com/FasterXML/jackson-databind/security/advisories/GHSA-3pjw-73gf-8qr5)
  and [socket-address deserialization](https://github.com/FasterXML/jackson-databind/security/advisories/GHSA-hgj6-7826-r7m5).
- [Plexus upstream Zip Slip fix](https://github.com/codehaus-plexus/plexus-utils/commit/6d780b3378829318ba5c2d29547e0012d5b29642),
  CVE-2025-67030; [3.6.1 release](https://github.com/codehaus-plexus/plexus-utils/releases/tag/plexus-utils-3.6.1).
- [Apache Commons Lang release notes](https://commons.apache.org/proper/commons-lang/changes.html),
  CVE-2025-48924.
- [Guava maintainer advisory](https://github.com/google/guava/security/advisories/GHSA-xxph-c9ww-hj94).
- [Apache Maven download guidance](https://maven.apache.org/download.cgi) and
  [vendor archive SHA-512](https://downloads.apache.org/maven/maven-3/3.10.2/binaries/apache-maven-3.10.2-bin.tar.gz.sha512).
- [OSV exact-version query API](https://google.github.io/osv.dev/post-v1-querybatch/).

**Final result:** 143 distinct package/version pairs queried across resolved
module/test classpaths, executed plugin realms, packaged Boot tools and Maven
distribution libraries; **zero advisory matches returned**, no pagination left
unread. The Maven archive matched vendor SHA-512 and all 90 installed
distribution files matched the archive. This was HTTPS-sourced checksum
verification, not detached-signature verification. Public coordinates, versions,
archive digests and scope are retained in
[dependency results](validation/security-dependencies-20261205.json).
No new runtime dependency or security service was introduced.

## Security boundaries reviewed

| Area | Review conclusion / practical boundary |
| --- | --- |
| Native attestation | ShirudoCli uses absolute operator-selected executables and argument arrays, clears the child environment and preserves strict schema/verdict/exit/check consistency. Only the independently trusted native verifier performs cryptography; target status/collection remains UNKNOWN. |
| Quote binding | OperatorProfile snapshots original evidence once into a private temporary file; native verification and TPM epoch parsing consume those same bytes. Cleanup is retained. Expected AK/chain/PCR/config values originate in operator policy, not the quote. |
| Freshness/replay | Profiles require 16–64-byte nonce fields and at most 60-second windows. CLI checks current windows before/after verification. Opening/closing require distinct nonces, matching policy/mapping, ordering around the behavioural window and consistent reset/restart/firmware/monotonic TPM clock. Fixture challenges are random, single-use and process/session-bound; malformed attempts consume them. |
| Process identity | Discovery and inspection recheck PID/start ticks, boot, namespaces, executable device/inode/path and UIDs. Startup reads are identity-bracketed; fixture responses require identity continuity and dedicated pipe inodes. Final identity is rechecked after closing verification. Ambiguity cannot corroborate coverage. |
| Invocation/input | No shell interpolation of quote, shield, nonce or policy values; the harness shell uses positional arguments only. Shield intent is allowlisted and sealed agent paths are fixed. Strict JSON rejects duplicate keys, trailing tokens and scalar coercion in profiles. No arbitrary JVM attach or new remote listener. |
| Integrity/removal | Independent read-only launcher digest reference remains required before removal. Unsafe prefixes, changed launchers, invalid references and now linked content/parents refuse deletion. Only named app files are removed; additional/user files survive. Bundle SHA-256 checks require trusted publication. |
| Leakage | Public CLI errors use fixed guidance. Report/watch discard arguments/environment and never emit them. Doctor emits fixed status/reason/guidance without paths or policy values. Native API stdout/stderr/arguments remain sensitive and must be kept private. Current tracked-source pattern review found no key/token candidates; this is not forensic history or a secret-absence guarantee. |
| Resources/malformed inputs | Native output capped at 8 MiB per stream with process deadlines; profile/quote and fixture frames capped. Fixture nonce sets capped at 10,000. Report defaults to 256 JVMs, maximum 1024; watch tracks at most 1024 with no event history. Filesystem/OS reads are best effort, not hard deadlines. |
| report/watch | Every row/event remains UNKNOWN with no fresh behavioural protection claim. Startup options establish neither executed guard code nor a qualified coverage gap. No profiles or archived attestations are consumed. |
| doctor | Local Java/procfs and file/schema/window readiness only. Never contacts Shirudo or runs a verifier, reads no quote contents and cannot approve transport restrictions or enrollment provenance. |
| README/design claims | Historical 62/68/97/115/123-test or recovery/preflight results stay attributed to their own stages. Current suite is 129. Corrected stale undeployed/pending wording and marked service-intent, cgroup/JDK allowlists and jcmd ideas as proposals rather than implemented guarantees. |

## Verification executed

With Java 21, Linux/WSL, existing build artifacts and no lab interaction:

    sh ./mvnw -o -B -X --no-transfer-progress verify
    sh distribution/package.sh
    sh testing/distribution_smoke.sh
    sh testing/onboarding_smoke.sh
    PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s testing -p 'test_*.py' -v
    (cd target/dist && sha256sum -c SHA256SUMS)

- **129 Maven tests, 0 failures/errors/skips.**
- **8 synthetic Python harness contract tests passed.** Actual protected
  qualification driver/provider/deploy hooks were never invoked.
- Distribution tests passed, including linked licenses/examples/prefix parents,
  malformed integrity references, in-place/replaced launcher, unsafe paths,
  direct/optional Spring entries, terminal/JSON observations and clean removal.
- Clean empty HOME plus env -i acceptance passed: install/help/doctor/inventory/
  report/watch, missing-evidence UNKNOWN, invalid template refusal and uninstall
  preserving user evidence. Uses the existing unprivileged UID, not a newly
  provisioned OS account/container.
- Rebuilt local bundle/JAR/release-notes SHA-256 checks passed.
- One initial run caught a test tied to old error wording. Its assertion now
  checks regular/non-symlink guidance while preserving private-value
  non-disclosure assertions; the complete suite passed afterward.

## Remaining limitations

1. No production-ready or hostile-observer/guest claim. Trusted operator,
   verifier/transport and observer OS remain prerequisites; swtpm is controlled
   lab evidence, not independently hardware-backed security.
2. Nonce byte length does not prove entropy. Operators must issue unpredictable,
   unique challenges and enforce request ownership/expiry. No persistent
   cross-invocation replay database; reusing a still-current profile is not
   detected globally. Never relabel old evidence with fresh timestamps.
3. A profile still names a trusted executable. Doctor's executable bit and file
   checks do not establish verifier provenance or SSH forced-command restrictions;
   deployment review must do that independently.
4. File-type/link checks reject supplied special files and links, but are not an
   atomic filesystem sandbox. Trusted input/install directories and parents must
   be protected from concurrent hostile writers. Same-UID/root attackers or
   actors able to replace directory entries during checks are outside this
   boundary. Slow network/kernel filesystem operations can still block.
5. Procfs visibility is namespace-scoped, discovery is not atomic, custom/
   embedded launchers may not appear, and short-lived JVMs can be missed.
   No observation proves all JVMs are protected.
6. Cooperative fixture behaviour is one path in one window, not attested method
   identity or arbitrary code/loader protection. Base64 AVX safety and JDK target
   requirements remain unchanged. Fixture changes were tested locally, not
   requalified under a shield in the preserved guest.
7. Dependency matching is point-in-time and excludes unknown advisories, all
   system/native packages, arbitrary Maven extensions and unexecuted future goals.
   Wrapper bootstrap still relies on HTTPS and a trusted build environment,
   without a repository-pinned distribution checksum or detached-signature gate.
   The present installed Maven was separately checked as recorded above.
8. Same-user/root can rewrite local artifacts and integrity references. Checksums
   are not signatures; obtain them from trusted publication. No release or tag
   was created during this audit.
