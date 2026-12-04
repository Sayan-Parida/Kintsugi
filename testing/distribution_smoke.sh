#!/bin/sh
# Local release lifecycle checks. No VM, profile, enrollment or key is accessed.
set -eu
umask 077
[ "$(uname -s)" = Linux ] || { echo "Linux is required." >&2; exit 1; }
cd "$(dirname "$0")/.."
command -v jq >/dev/null || { echo "Install jq to run this developer test." >&2; exit 1; }
if [ -n "${JAVA_HOME:-}" ]; then java=$JAVA_HOME/bin/java; else java=$(command -v java); fi
dist=$PWD/target/dist
(cd "$dist" && sha256sum -c SHA256SUMS)
work=$(mktemp -d)
# Only this test's fresh, private temporary directory is removed.
trap 'rm -rf -- "$work"' EXIT HUP INT TERM
tar -xzf "$dist/kintsugi-0.2.0-alpha-linux.tar.gz" -C "$work"
bundle=$work/kintsugi-0.2.0-alpha
find "$bundle" -type f -printf '%P\n' | sort > "$work/actual"
printf '%s\n' LICENSE NOTICE THIRD-PARTY-NOTICES.md QUICKSTART.md RELEASE-NOTES.md CHANGELOG.md examples/operator-profile.example.json install.sh kintsugi kintsugi.jar licenses/Apache-2.0.txt uninstall.sh | sort > "$work/expected"
cmp "$work/expected" "$work/actual"
[ "$(find "$bundle" -type l | wc -l)" -eq 0 ]
"$java" -jar "$dist/kintsugi-0.2.0-alpha.jar" --help > "$work/standalone-help"
grep -q 'inventory' "$work/standalone-help"
# Default help must skip both Spring context and JSON mapper initialization.
"$java" "-Xlog:class+load=info:file=$work/direct-classes" -jar "$dist/kintsugi-0.2.0-alpha.jar" --help > "$work/direct-help"
if grep -E 'org[.]springframework[.]context[.]|com[.]fasterxml[.]jackson[.]databind[.]ObjectMapper' "$work/direct-classes" >/dev/null; then
    echo "Default help initialized an unnecessary framework." >&2
    exit 1
fi
"$java" -Dkintsugi.spring=true -jar "$dist/kintsugi-0.2.0-alpha.jar" --help > "$work/spring-help"
cmp "$work/direct-help" "$work/spring-help"
echo "PASS: direct entry skips Spring/Jackson for help; optional Spring entry retains CLI parity"
set +e
"$java" "-Xlog:class+load=info:file=$work/report-classes" -jar "$dist/kintsugi-0.2.0-alpha.jar" report --max-jvms=16 --json > "$work/direct-report"
result=$?
set -e
[ "$result" -eq 0 ] || [ "$result" -eq 3 ]
if grep -E 'org[.]springframework[.]context[.]|com[.]fasterxml[.]jackson[.]databind[.]ObjectMapper' "$work/report-classes" >/dev/null; then
    echo "Report initialized an unnecessary framework or data-binding mapper." >&2
    exit 1
fi
echo "PASS: report uses streaming JSON without Spring context or ObjectMapper"

# The already bundled Boot tools can build a flat runtime without new dependencies.
"$java" -Djarmode=tools -jar "$dist/kintsugi-0.2.0-alpha.jar" extract --destination "$work/flat with spaces"
"$java" -XX:+UseSerialGC -Xms8m -XX:TieredStopAtLevel=1 -jar "$work/flat with spaces/kintsugi-0.2.0-alpha.jar" --help > "$work/flat-help"
cmp "$work/direct-help" "$work/flat-help"
"$java" -Dkintsugi.spring=true -jar "$work/flat with spaces/kintsugi-0.2.0-alpha.jar" --help > "$work/flat-spring-help"
cmp "$work/direct-help" "$work/flat-spring-help"
echo "PASS: flat extracted runtime supports tuned direct and Spring entries with spaces in its path"
export HOME="$work/home with spaces"
mkdir "$HOME"
printf 'private operator record\n' > "$HOME/operator-evidence"
expect_failure() {
    if "$@" > "$work/refusal" 2>&1; then
        echo "Expected refusal: $*" >&2
        exit 1
    fi
}
check_cli() {
    "$1/bin/kintsugi" doctor --json > "$work/doctor.json"
    jq -e '.command == "doctor" and .trustVerified == false
        and (.checks | length == 7)
        and any(.checks[]; .reason == "profile_not_supplied")' "$work/doctor.json" >/dev/null
    "$1/bin/kintsugi" doctor > "$work/doctor-text"
    grep -q 'trust and protection remain UNKNOWN' "$work/doctor-text"
    expect_failure "$1/bin/kintsugi" doctor --profile="$1/lib/kintsugi/examples/operator-profile.example.json" --json
    jq -e '.error == "invalid_configuration" and .field == "profile"' "$work/refusal" >/dev/null
    "$1/bin/kintsugi" --help > "$work/help"
    grep -q 'qualified COVERAGE_GAP/RESIDUAL_EFFECT' "$work/help"
    "$1/bin/kintsugi" inventory --json > "$work/inventory.json"
    jq -e '.command == "inventory" and (.jvms | type == "array")' "$work/inventory.json" >/dev/null
    set +e
    "$1/bin/kintsugi" unsupported-release-test-command --json > "$work/invalid" 2>&1
    result=$?
    set -e
    [ "$result" -eq 2 ]
    jq -e '.error == "invalid_configuration" and .field == "command" and (.guidance | length > 0)' "$work/invalid" >/dev/null
    if grep -q 'unsupported-release-test-command' "$work/invalid"; then
        echo "Unknown input leaked into configuration guidance." >&2
        exit 1
    fi
    # Passive report may be partial for this unprivileged procfs view, never verified coverage.
    set +e
    "$1/bin/kintsugi" report --max-jvms=16 --json > "$work/report.json"
    result=$?
    set -e
    [ "$result" -eq 0 ] || [ "$result" -eq 3 ]
    jq -e '.command == "report" and .schema == 1 and .startupObservationOnly == true
        and (.jvms | length <= 16)
        and all(.jvms[].shields[]; .coverage == "UNKNOWN"
            and .hostVerification == "UNKNOWN" and .behaviour == "INCONCLUSIVE"
            and .freshBehaviouralProtection == false)' "$work/report.json" >/dev/null
    [ "$(jq -r '.incomplete' "$work/report.json")" = false ] && [ "$result" -eq 0 ] ||
        { [ "$(jq -r '.incomplete' "$work/report.json")" = true ] && [ "$result" -eq 3 ]; }
    set +e
    "$1/bin/kintsugi" report --shield=java-base64 --max-jvms=16 > "$work/report-table"
    result=$?
    set -e
    [ "$result" -eq 0 ] || [ "$result" -eq 3 ]
    grep -q REASON_CODES "$work/report-table"
    grep -q 'Startup observations only' "$work/report-table"
    set +e
    timeout --signal=TERM 2 "$1/bin/kintsugi" watch --shield=java-sql-inj --interval-ms=250 --json > "$work/watch.jsonl"
    result=$?
    set -e
    [ "$result" -eq 124 ]
    [ -s "$work/watch.jsonl" ]
    cmp "$bundle/QUICKSTART.md" "$1/lib/kintsugi/QUICKSTART.md"
    cmp "$bundle/examples/operator-profile.example.json" "$1/lib/kintsugi/examples/operator-profile.example.json"
    cmp "$bundle/licenses/Apache-2.0.txt" "$1/lib/kintsugi/licenses/Apache-2.0.txt"
}
# Missing Java is diagnosed before any target directory exists.
JAVA_HOME="$work/no-jdk" expect_failure sh "$bundle/install.sh" --prefix "$work/no-java-prefix"
[ ! -e "$work/no-java-prefix" ]
grep -q JAVA_HOME "$work/refusal"
sh "$bundle/install.sh" --help > "$work/install-help"
sh "$bundle/install.sh" --check > "$work/prerequisites"
[ ! -e "$HOME/.local" ]
grep -q 'No installation performed' "$work/prerequisites"
sh "$bundle/install.sh"
prefix=$HOME/.local
check_cli "$prefix"
printf 'unrelated\n' > "$prefix/bin/unrelated"
cp "$prefix/bin/kintsugi" "$work/original-launcher"
expect_failure sh "$bundle/install.sh"
cmp "$work/original-launcher" "$prefix/bin/kintsugi"
sh "$prefix/lib/kintsugi/uninstall.sh"
[ ! -e "$prefix/bin/kintsugi" ] && [ ! -e "$prefix/lib/kintsugi" ]
[ "$(cat "$HOME/operator-evidence")" = 'private operator record' ]
[ "$(cat "$prefix/bin/unrelated")" = unrelated ]
echo "PASS: default installation, standalone/installed CLI, duplicate refusal and removal"
prefix="$work/custom prefix"
sh "$bundle/install.sh" --prefix "$prefix"
check_cli "$prefix"
# The digest must be a separate read-only reference, not the other launcher alias.
[ "$(stat -c %a "$prefix/lib/kintsugi/LAUNCHER.sha256")" = 400 ]
cp "$prefix/lib/kintsugi/LAUNCHER.sha256" "$work/original-reference"
printf '\n# in-place edit\n' >> "$prefix/bin/kintsugi"
expect_failure sh "$prefix/lib/kintsugi/uninstall.sh" --prefix "$prefix"
grep -q 'has changed' "$work/refusal"
[ -f "$prefix/bin/kintsugi" ] && [ -f "$prefix/lib/kintsugi/kintsugi.jar" ]
cmp "$work/original-reference" "$prefix/lib/kintsugi/LAUNCHER.sha256"
cp "$bundle/kintsugi" "$prefix/bin/kintsugi"
# A missing, malformed or symlink integrity reference must fail before deletion.
rm "$prefix/lib/kintsugi/LAUNCHER.sha256"
expect_failure sh "$prefix/lib/kintsugi/uninstall.sh" --prefix "$prefix"
[ -f "$prefix/bin/kintsugi" ] && [ -f "$prefix/lib/kintsugi/kintsugi.jar" ]
printf 'invalid reference\n' > "$prefix/lib/kintsugi/LAUNCHER.sha256"
expect_failure sh "$prefix/lib/kintsugi/uninstall.sh" --prefix "$prefix"
grep -q 'Invalid launcher integrity reference' "$work/refusal"
[ -f "$prefix/bin/kintsugi" ] && [ -f "$prefix/lib/kintsugi/kintsugi.jar" ]
rm "$prefix/lib/kintsugi/LAUNCHER.sha256"
ln -s "$work/original-reference" "$prefix/lib/kintsugi/LAUNCHER.sha256"
expect_failure sh "$prefix/lib/kintsugi/uninstall.sh" --prefix "$prefix"
[ -f "$prefix/bin/kintsugi" ] && [ -f "$prefix/lib/kintsugi/kintsugi.jar" ]
rm "$prefix/lib/kintsugi/LAUNCHER.sha256"
cp "$work/original-reference" "$prefix/lib/kintsugi/LAUNCHER.sha256"
chmod 400 "$prefix/lib/kintsugi/LAUNCHER.sha256"
echo "PASS: in-place launcher edits and missing/malformed/symlink references refused before deletion"
# Replacing the launcher inode must also be detected.
rm "$prefix/bin/kintsugi"
printf 'changed\n' > "$prefix/bin/kintsugi"
expect_failure sh "$prefix/lib/kintsugi/uninstall.sh" --prefix "$prefix"
[ -f "$prefix/lib/kintsugi/kintsugi.jar" ]
rm "$prefix/bin/kintsugi"
ln "$prefix/lib/kintsugi/kintsugi" "$prefix/bin/kintsugi"
sh "$prefix/lib/kintsugi/uninstall.sh" --prefix "$prefix"
[ ! -e "$prefix/bin/kintsugi" ] && [ ! -e "$prefix/lib/kintsugi" ]
echo "PASS: custom prefix with spaces, changed-launcher refusal and removal"
sh "$bundle/install.sh" --prefix "$prefix"
printf 'preserve\n' > "$prefix/lib/kintsugi/extra"
expect_failure sh "$prefix/lib/kintsugi/uninstall.sh" --prefix "$prefix"
[ "$(cat "$prefix/lib/kintsugi/extra")" = preserve ]
echo "PASS: additional application files preserved and reported"
# Linked content directories must be refused before *any* installation file is removed.
for subdir in licenses examples; do
    safe="$work/linked-$subdir"
    sh "$bundle/install.sh" --prefix "$safe" > "$work/install-linked"
    outside="$work/external-$subdir"
    mkdir "$outside"
    case "$subdir" in
        licenses) name=Apache-2.0.txt ;;
        examples) name=operator-profile.example.json ;;
    esac
    printf 'unrelated external file\n' > "$outside/$name"
    mv "$safe/lib/kintsugi/$subdir" "$safe/lib/kintsugi/$subdir-original"
    ln -s "$outside" "$safe/lib/kintsugi/$subdir"
    expect_failure sh "$safe/lib/kintsugi/uninstall.sh" --prefix "$safe"
    grep -q 'no files removed' "$work/refusal"
    [ "$(cat "$outside/$name")" = 'unrelated external file' ]
    [ -f "$safe/bin/kintsugi" ] && [ -f "$safe/lib/kintsugi/kintsugi.jar" ]
    rm "$safe/lib/kintsugi/$subdir"
    mv "$safe/lib/kintsugi/$subdir-original" "$safe/lib/kintsugi/$subdir"
    sh "$safe/lib/kintsugi/uninstall.sh" --prefix "$safe"
done
# Also refuse a prefix parent replaced by a link.
mkdir "$work/real-parent"
ln -s "$work/real-parent" "$work/linked-parent"
expect_failure sh "$bundle/install.sh" --prefix "$work/linked-parent/child"
[ ! -e "$work/real-parent/child" ]
sh "$bundle/install.sh" --prefix "$work/real-parent/child" > "$work/install-parent"
expect_failure sh "$work/real-parent/child/lib/kintsugi/uninstall.sh" --prefix "$work/linked-parent/child"
[ -f "$work/real-parent/child/bin/kintsugi" ]
sh "$work/real-parent/child/lib/kintsugi/uninstall.sh" --prefix "$work/real-parent/child"
expect_failure sh "$bundle/install.sh" --prefix ////
expect_failure sh "$bundle/install.sh" --prefix "$work/dot/../child"
echo "PASS: linked content/prefix parents and ambiguous root/dot paths refused without deleting external files"
mkdir "$work/unsafe"
chmod 777 "$work/unsafe"
expect_failure sh "$bundle/install.sh" --prefix "$work/unsafe"
[ ! -e "$work/unsafe/lib/kintsugi" ]
mkdir "$work/real"
ln -s "$work/real" "$work/symlink"
expect_failure sh "$bundle/install.sh" --prefix "$work/symlink"
[ ! -e "$work/real/lib/kintsugi" ]
expect_failure sh "$bundle/install.sh" --prefix relative
echo "PASS: unsafe, symlink and relative prefixes refused"
echo "Distribution smoke checks passed. This is not protected-VM qualification."
