# Multi-JVM coverage report

Command examples below use current v0.2.0-alpha artifact names. Recorded
measurements describe their original development builds and are not new
benchmarks or a reproducibility claim for the release binary.

Report is a one-shot read-only view of JVM startup evidence in the observer's
procfs namespace. It supports java-sql-inj and java-base64 without a new
dependency, database, daemon, JVM attach operation or application probe.

## Usage

    kintsugi report
    kintsugi report --json
    kintsugi report --shield=java-sql-inj --max-jvms=64
    kintsugi report --shield=java-base64 --max-jvms=64 --json

By default both supported names are selected. PID order is numeric and shield
order is lexical (Base64 before SQL). This ordering is deterministic for a given
snapshot; observation times and the live process set naturally change between
invocations. At a scan/time limit, membership is a best-effort subset, not a
promise to return the globally lowest PIDs. The observer JVM may appear in its own report.

Terminal tables show PID/start ticks, per-shield startup and coverage status,
reason codes and an action legend. Each JVM also has a sanitized identity line.
JSON schema 1 contains selectedShields, bootId, resource limits, discovered/
reported counts, unreadable counts, discoveryTruncated, inspectionTruncated,
incomplete, global reasons, jvms and guidance. Each JVM has PID/start ticks,
observedAt, a complete identity or null, and per-shield rows.

A complete identity includes boot ID, PID and mount namespaces, PID/start ticks,
executable path/device/inode and the UID tuple. Discovery start ticks remain
visible when identity stabilization fails; identity is null and the row cannot
be treated as an identified live process. IDs are observation metadata, not TPM
evidence. JSON preserves exact strings through escaping; terminal output bounds
and sanitizes control, formatting and line-separator characters.

## Trust contract

Every per-shield row has:

| Field | Value |
| --- | --- |
| coverage | UNKNOWN |
| hostVerification | UNKNOWN |
| behaviour | INCONCLUSIVE |
| freshBehaviouralProtection | false |

The top-level startupObservationOnly flag is true. An expected option can come
from command-line/environment clues, including tokens that do not prove agent
execution. Different/repeated agent options are CONFLICTING_OPTIONS; a single
SQL agent can therefore be an expected SQL observation and a conflicting Base64
observation. Neither row proves coverage.

No host policy, payload digest, quote, saved verdict or fixture response is
invented or imported. Report deliberately accepts no --profile or result-file
option. Native host verification alone cannot qualify every JVM. The existing
assess command remains the route for authorized shield-specific behavioural
sessions with fresh opening/closing verification, full identity binding and
one-use challenges. The completed protected lab qualification is archived
evidence for its recorded interval and is never consumed by report.

## Reason codes and actions

| Code | Meaning / next action |
| --- | --- |
| host_evidence_missing | Obtain independently approved policy and new opening/closing attestations through assess. |
| behavior_evidence_missing | Use an authorized shield-specific fixture and dedicated pipes. |
| startup_option_observed | Expected option was observed; establish behavioural coverage separately. |
| startup_option_absent | Review intended launcher; this alone is not a qualified coverage gap. |
| startup_conflicting_options | Review other or repeated agents; one intended agent per assessment. |
| startup_inaccessible | Check authorized procfs visibility or whether the process ended. |
| startup_unknown | Review ambiguous launcher options without exposing environment data. |
| startup_identity_unavailable_or_changed | Rediscover; do not reuse an earlier PID's evidence. |
| inventory_truncated | Snapshot is partial; rerun or adjust the bounded candidate limit. |
| inventory_unreadable_processes | Some processes are unavailable; omitted JVMs are not covered. |
| inspection_budget_exhausted | Inspection stopped between candidates at the time budget. |
| procfs_unavailable | Use a readable, authorized Linux procfs view. |

Missing trusted evidence never becomes a positive or a qualified gap. The
report does not cache observations or reuse evidence across PID lifetimes.

## Bounds and implementation

- Default 256 candidates; configurable 1–1024; at most two shield rows per candidate.
- Discovery budget 1 s, best-effort total budget 5 s, checked between process reads.
  A blocked/slow kernel filesystem operation can extend elapsed time; this is
  not a hard real-time timeout. Omitted rows and visibility limits are explicit.
- Existing bounded procfs reader: at most 1 MiB per field, with reused zeroed scratch
  bytes. Command/environment strings are transient, discarded and never emitted.
- One identity-bracketed command/environment read serves both shield observations.
  Original double identity sampling before/after is retained; a reused PID,
  inaccessible process or inconsistent identity cannot gain startup evidence.
- Candidate/output storage is bounded by the selected limit. No worker pool,
  history, attestation cache or background process is created.
- Streaming JSON uses existing Jackson core and avoids both Spring initialization
  and ObjectMapper on the normal report path. The optional Spring entry remains
  compatible.
- Discovery retains the existing inventory rule (executable basename java).
  Embedded/custom-launcher JVMs and JVMs outside this procfs namespace may not
  appear. A report is not an atomic global snapshot or an exhaustive VM inventory.

Exit 0 means a complete observation operation, including an empty visible set.
It never means verified protection. Exit 3 covers partial/unavailable discovery
or output failure. Exit 2 is invalid configuration. Standard CLI error envelopes
apply on unsupported platforms or invalid options.

## Verification and measurements

Regression tests cover both shields, exact agent-token rules, deterministic
ordering/serialization, unavailable/reused/mixed identities, resource limits,
partial/empty scans, no evidence promotion, no stale observation cache, output
errors and exclusion of private argument/environment data. Terminal control
sanitization and JSON round-trip escaping are tested separately.

Full Maven and distribution lifecycle checks were run in WSL/Linux. The smoke
tests exercise installed report tables/JSON, snapshot exit semantics, checksums,
direct/optional-Spring entry compatibility, streaming initialization, installation
with spaces, integrity refusals and clean removal.

Performance results for 1/8/24 host-only idle JVMs are recorded in the companion
measurement file and table below. They include the reporting JVM. These are
host procfs/CLI measurements, not protected behavioural qualification. The
running Shirudo guest, verifier, enrollment, policies and completed qualification
evidence were not accessed or modified.

### Measured results (2026-12-05)

Java 21 in Ubuntu WSL/Linux; three fresh-process samples per mode/count.
The same idle host JVM workloads were used for inventory and report. Reporting
saw 2/9/25 JVMs respectively because its own JVM is visible. No guest command,
TPM operation, policy access or qualification replay was performed.

| Idle fixture JVMs | Inventory JSON wall / peak RSS | Report JSON wall / peak RSS | Report table wall / peak RSS | Tuned flat JSON wall / peak RSS |
| --- | --- | --- | --- | --- |
| 1 | 520 ms / 80.3 MiB | 366 ms / 64.9 MiB | 315 ms / 62.9 MiB | 216 ms / 46.1 MiB |
| 8 | 516 ms / 78.6 MiB | 366 ms / 64.5 MiB | 366 ms / 62.5 MiB | 215 ms / 46.3 MiB |
| 24 | 617 ms / 78.7 MiB | 416 ms / 65.6 MiB | 366 ms / 63.7 MiB | 215 ms / 46.2 MiB |

Wall times are medians; RSS is the maximum observed peak among three samples.
CPU time at 24 fixture JVMs was 1040 ms for inventory JSON, 690 ms for report
JSON, 670 ms for the report table and 270 ms for tuned flat JSON. CPU is summed
over JVM threads and can exceed wall time.

The normal report path streams JSON without initializing Spring or ObjectMapper.
The inventory baseline still uses its existing data-binding path; these are
observed command costs, not an equal-work algorithm comparison. The tuned mode
uses the already supported extracted flat runtime and flags:

    java -Djarmode=tools -jar target/dist/kintsugi-0.2.0-alpha.jar extract --destination /private/flat
    java -XX:+UseSerialGC -Xms8m -XX:TieredStopAtLevel=1 -jar /private/flat/kintsugi-0.2.0-alpha.jar report --json

Defaults were not changed. Serial GC/C1 can trade throughput/latency in other
workloads; these measurements describe one-shot reporting only. There is no
steady-state monitoring RSS measurement for this command. More workloads,
slower/blocked procfs reads, visibility and filesystem caches can change results.

An actual report capped at eight candidates with 24 idle JVMs returned exit 3,
at most eight JVM entries and discoveryTruncated=true. Unprivileged visibility
warnings remained visible throughout; no process was silently classified covered.
All benchmark fixture JVMs were closed after measurement.

Full verification passed **115 Maven tests**, zero failures/errors/skips, and
distribution lifecycle tests passed with the report checks. No protected lab
qualification was repeated; the earlier SQL/Base64 evidence belongs to its
recorded engine/run and was preserved.

[Aggregate machine-readable measurements](validation/report-performance-20261205.json).
