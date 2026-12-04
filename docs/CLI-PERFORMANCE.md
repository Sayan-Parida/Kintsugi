# CLI startup and monitoring performance

Command examples below use current v0.2.0-alpha artifact names. Recorded
measurements describe their original development builds and are not new
benchmarks or a reproducibility claim for the release binary.

Measured locally on 2026-12-01 in Ubuntu WSL2 on x86-64, 12 logical CPUs and approximately 7.4 GiB RAM, using Ubuntu OpenJDK 21.0.13.1+2-1-26.04.1-Ubuntu. No Shirudo VM, enrollment, key, source, or trust reference was changed. These are application performance checks, not protected qualification.

## Comparison method

- Baseline: saved JAR from source commit 6a196589a29398cb8761764afae7eeaeda374ac3.
- Code-only comparison: identical java -jar commands, JVM default flags, environment, saved fixture JAR, startup commands and polling workload. Benchmark environment omitted JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS and _JAVA_OPTIONS.
- Startup: one unmeasured warm invocation, then three complete help/inventory runs with /usr/bin/time; table shows medians. These are warm-cache process launches, not cache-flushed or cold-host guarantees.
- Monitoring: two identical prebuilt long-lived unshielded H2 fixtures plus the observer; no probes or attestation. For each interval, wait for first scan, warm for 5 seconds, then measure 30 seconds. No concurrent Maven, profiling, or other benchmark JVMs.
- CPU: delta of process utime+stime from /proc/<pid>/stat divided by elapsed time, as a percentage of one core. Steady RSS: median of VmRSS samples every 250ms. Peak RSS: VmHWM, including startup. RSS excludes the two fixture JVMs.
- Each measured monitor discovered both fixed fixture identities, stayed quiet without changes, and emitted only UNKNOWN coverage. SIGTERM ended the observer cleanly; OS signal exit status remained 143.
- One monitoring sample per interval; local scheduler/JIT/GC variation remains. These are not scaling, long-duration leak, or production capacity tests.

## Default JVM: code-only before/after

| Command | Elapsed seconds before → after | Peak RSS MiB before → after |
| --- | --- | --- |
| help | 1.81 → 0.16 | 170.45 → 49.75 |
| inventory | 1.86 → 0.49 | 177.21 → 81.52 |

The installed launcher was also measured with the same current installer/launcher,
substituting the saved before/after application JAR in clean homes containing
spaces. This includes the Java-version preflight. Three runs per command after
a warm invocation; medians:

| Installed command | Seconds before → after | Peak RSS MiB before → after |
| --- | --- | --- |
| help | 1.82 → 0.22 | 173.94 → 50.35 |
| inventory | 1.93 → 0.54 | 177.86 → 80.55 |

Watch startup is time to first completed scan, not merely opening stdout. All first scans after optimization were below one second in these samples.

| Pause | First scan seconds before → after | Steady RSS MiB before → after | Peak RSS MiB before → after | CPU % of one core before → after |
| --- | --- | --- | --- | --- |
| 250ms | 1.91 → 0.40 | 153.27 → 80.94 | 166.07 → 81.68 | 2.93 → 2.40 |
| 2000ms | 1.88 → 0.33 | 136.99 → 67.22 | 183.95 → 68.98 | 0.96 → 0.70 |
| 5000ms | 1.99 → 0.33 | 128.17 → 66.49 | 176.51 → 67.74 | 0.63 → 0.43 |

Default watch RSS still exceeds the 50 MiB goal. The default launcher retains JVM ergonomics rather than forcing a collector, small maximum heap or artificial collection. Native signature/TPM verification latency was not shortened or benchmarked here.

## Explicit low-memory profiles

This additional deployment/configuration experiment is separate from the code-only improvements. It uses -XX:+UseSerialGC -Xms8m -XX:TieredStopAtLevel=1. No small maximum heap, reduced stack, reduced code cache or GraalVM is used. The flat variant uses the tools already included in the Boot JAR to extract a normal Java classpath. No libraries were removed or added.

| Layout | Pause | First scan seconds | Steady RSS MiB | Peak RSS MiB | CPU % of one core |
| --- | --- | --- | --- | --- | --- |
| Flat runtime | 250ms | 0.176 | 47.49 | 47.87 | 1.40 |
| Flat runtime | 2000ms | 0.186 | 47.06 | 47.39 | 0.50 |
| Flat runtime | 5000ms | 0.186 | 46.83 | 47.20 | 0.47 |

The flat/tuned profile met the sub-50 MiB steady RSS target at all three intervals in this workload. This is not a hard RSS bound, and larger or allocation-heavy views can grow the heap. Serial GC may increase pauses; C1-only compilation can reduce CPU-bound throughput. Keep JVM defaults when those trade-offs are unsuitable. Packaging still retains Spring Boot compatibility.

Build and run using a fresh extraction destination; keep its lib directory beside the application JAR:

~~~sh
export JAVA_HOME=/absolute/path/to/jdk-21
sh ./mvnw -B --no-transfer-progress verify
jar=orchestrator/target/orchestrator-0.2.0-alpha.jar
# Normal direct CLI; no Spring context initialization
java -jar "$jar" watch --shield=java-sql-inj --interval-ms=2000 --json
# Existing Spring orchestration entry remains available
java -Dkintsugi.spring=true -jar "$jar" inventory --json
# Optional flat runtime and low-memory profile; use a new destination
java -Djarmode=tools -jar "$jar" extract --destination target/cli-image
runtime=target/cli-image/orchestrator-0.2.0-alpha.jar
java -XX:+UseSerialGC -Xms8m -XX:TieredStopAtLevel=1 -jar "$runtime" watch --shield=java-sql-inj --interval-ms=2000 --json
~~~

Extraction creates separate build output; do not alter installer-owned files or integrity references in place. Extract only a trusted/verified application artifact. The standard installed single-JAR distribution remains supported.

## Profiling evidence and preserved checks

JFR, class-load tracing and jcmd GC.heap_info / VM.native_memory were used in separate diagnostic runs. Each JFR run lasted about 12 seconds including startup, with native memory tracking and procfs file-read events enabled. These runs include instrumentation and attach overhead and were not used for the timed tables above.

| JFR diagnostic | Before | After |
| --- | --- | --- |
| Loaded classes during recording | 4582 | 762 |
| Spring framework classes excluding JAR loader | 1987 | 0 |
| Used heap MiB at diagnostic snapshot | 13.74 | 18.23 |
| Committed heap MiB at diagnostic snapshot | 44.00 | 122.00 |
| Used metaspace MiB at diagnostic snapshot | 22.87 | 6.22 |

The default G1 heap snapshot did not shrink: removing framework work also changes collection timing, and the instrumented snapshots include transient allocations. No forced GC was used to produce favorable numbers. The unprofiled RSS tables are the observed resource result. Sampled allocation weights highlighted byte arrays/buffers and framework/loader structures; these are statistical samples, not exact retained-byte accounting.

The implementation retains both full identity reads before startup inspection and both full identity reads afterward. JFR status:environ FileRead event ratios stayed 4:1 in both diagnostic recordings. Raw event counts differ because the faster startup allows more polling; no raw-count reduction is claimed. Device/inode now share one Unix attribute read per snapshot instead of two. Boot ID, UID, namespaces, executable identity and process lifetime are still reread; there is no cross-poll evidence cache.

Other changes: lazy strict data-binding mapper for commands that actually parse profiles or serialize arbitrary reports; existing streaming JSON generator for fixed watch events; token-range parsing instead of arrays/streams; field-22 selection without splitting stat; a synchronized 4 KiB read buffer cleared after each read; unchanged 1 MiB file limits and UTF-8 decoding; no replacement state record after an equal, freshly inspected observation.

## Validation and provenance

- Full Maven verification: 89 tests, zero failures/errors/skips, with default JVM settings and again with the explicit Serial GC/C1 profile.
- Regression cases include old parser edge contracts, linear relevant-value quote scans with repeated environment variables, UTF-8/chunk and exact/over-limit reads, live data changes, cleared scratch bytes, JSON escaping/numeric fields/output ownership, and direct/Spring parser parity.
- Distribution smoke checks passed installation, CLI, removal and refusal cases, verified help bypasses Spring/Jackson initialization, and verified extracted runtime direct/Spring compatibility with spaces in its path.
- Newly built distribution was checksum-checked in private test output. Original target/dist alpha artifacts were restored and reverified. No release/tag was published.
- No Shirudo source/VM/enrollment change or protected qualification rerun. Watch retains UNKNOWN coverage and INCONCLUSIVE behaviour; startup clues never become verified protection.

Benchmarked artifact SHA-256 values (local provenance; no reproducible-build claim):

- before.jar: e638d3c0d9f124caa3ae8b7dc837429b56b27b6fba97b8587ce534f98077f7f0
- after.jar: db7bd1a75cd5539215f694d649b268282e6023c9f11cd0f248ce9b5e10889157
- fixture.jar: ecd5fb1ba8a02d916902ced23b4eeb58dc14260e95f13142368131d09b8797db

Raw JFR, procfs identities and native-memory logs remain private operator diagnostics. This page contains only aggregate numbers and public artifact digests.
