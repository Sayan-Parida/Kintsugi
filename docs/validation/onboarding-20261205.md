# Onboarding verification — 2026-12-05

These are new host-only Ubuntu WSL tests. No protected guest, verifier,
enrollment, trust policy or qualification evidence was accessed or modified.
Protected SQL/Base64 qualification was not repeated.

## Changes reviewed

- Installer --check and --help; all required utility/Java checks run before
  installation writes. Missing Java prints JAVA_HOME guidance. No package
  manager, shell startup edits, sudo or new infrastructure.
- Read-only doctor checks local readiness and optional profile metadata without
  executing a verifier or reading quote contents. It never asserts trust.
- Bundled quickstart and deliberately invalid credential-free profile template.
- Named-file removal extended for the two new bundled files; existing digest
  references, unsafe-prefix refusals and user-data preservation remain enforced.
- Fixed CLI guidance and detection of output failures.

## Commands and actual results

Run with JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64:

    sh ./mvnw -o -B --no-transfer-progress verify
    sh distribution/package.sh
    sh testing/distribution_smoke.sh
    sh testing/onboarding_smoke.sh
    (cd target/dist && sha256sum -c SHA256SUMS)

| Check | Result |
| --- | --- |
| Full Maven reactor | PASS: 123 tests, 0 failures/errors/skips |
| Distribution smoke | PASS: direct/Spring help parity, installed CLI, reports, watch, default/custom prefix with spaces, unsafe prefixes and integrity refusals |
| --check | PASS: prerequisites and bundle checked without creating installation |
| Missing JAVA_HOME target | PASS: refused before target directory creation |
| Clean HOME + env -i | PASS: only HOME, JAVA_HOME, PATH and temporary bundle path supplied; no inherited profile or credentials |
| First-use commands | PASS: help, doctor JSON, inventory JSON, report JSON and Base64 watch JSON |
| Missing evidence | PASS: assess with nonexistent PID and no trusted profile returned UNKNOWN / 3; verify-host without profile returned invalid configuration / 2 |
| Example profile | PASS: rejected / 2; placeholders cannot be accepted as policy |
| Doctor regressions | PASS: missing/denied procfs, unavailable/nonexecutable verifier, expired window, absent evidence, unsupported platform, invalid options, output failure; no verifier execution, quote reading or private-value echo |
| Removal | PASS: application removed; unrelated files and user evidence retained |
| Artifact checksums | PASS: rebuilt JAR, Linux bundle and release-notes checksums |

## Scope and limitations

The clean environment uses an empty temporary HOME under the existing
unprivileged Linux UID, **not a newly provisioned OS account or container**.
No privileged operations or guest access were needed. The watch smoke test
runs for two seconds with TERM; its timeout exit 124 is expected and its events
retain UNKNOWN. User-facing Ctrl+C shutdown support is unchanged.

Doctor does not test signatures, native-verifier correctness, SSH restrictions,
AK provenance, PCR agreement, shield load state or behavioural protection. An
OK local file check is not a verified artifact. Missing optional Shirudo/profile
configuration permits passive observation; inaccessible required procfs yields
exit 3. Local self visibility cannot prove visibility of other JVMs.
Authorized fresh opening/closing evidence and the existing fixture supervisor
remain required to corroborate protection. No security requirement was relaxed,
and no release was published.
