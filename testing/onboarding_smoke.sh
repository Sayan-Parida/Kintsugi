#!/bin/sh
# Clean user-local onboarding. Uses host procfs only; never invokes lab/verifier.
set -eu
umask 077
cd "$(dirname "$0")/.."
dist=$PWD/target/dist
java_home=$JAVA_HOME
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT HUP INT TERM
(cd "$dist" && sha256sum -c SHA256SUMS)
tar -xzf "$dist/kintsugi-0.2.0-alpha-linux.tar.gz" -C "$work"
mkdir "$work/fresh home"
# Clear inherited tool options, profiles, credentials and runtime configuration.
env -i HOME="$work/fresh home" JAVA_HOME="$java_home" PATH=/usr/bin:/bin \
    BUNDLE="$work/kintsugi-0.2.0-alpha" sh -eu <<'CLEAN'
sh "$BUNDLE/install.sh" --check
[ ! -e "$HOME/.local" ]
sh "$BUNDLE/install.sh"
export PATH="$HOME/.local/bin:$PATH"
kintsugi --help > "$HOME/help"
kintsugi doctor --json > "$HOME/doctor"
jq -e '.trustVerified == false and any(.checks[]; .reason == "profile_not_supplied")' "$HOME/doctor" >/dev/null
kintsugi inventory --json > "$HOME/inventory"
set +e
kintsugi report --json > "$HOME/report"
code=$?
set -e
[ "$code" -eq 0 ] || [ "$code" -eq 3 ]
jq -e 'all(.jvms[].shields[]; .coverage == "UNKNOWN")' "$HOME/report" >/dev/null
set +e
timeout --signal=TERM 2 kintsugi watch --shield=java-base64 --interval-ms=250 --json > "$HOME/watch"
code=$?
set -e
[ "$code" -eq 124 ]
jq -se 'length > 0 and all(.[]; .coverage == "UNKNOWN" and .startupObservationOnly == true)' "$HOME/watch" >/dev/null
# Assess with absent trusted evidence must never produce a verified verdict.
set +e
kintsugi assess --pid=2147483647 --shield=java-sql-inj --digest=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa --json > "$HOME/assess"
code=$?
set -e
[ "$code" -eq 3 ]
jq -e '.coverage == "UNKNOWN" and .hostVerification == "UNKNOWN"' "$HOME/assess" >/dev/null
set +e
kintsugi verify-host --json > "$HOME/verify"
code=$?
set -e
[ "$code" -eq 2 ]
jq -e '.field == "profile" and (.guidance | length > 0)' "$HOME/verify" >/dev/null
set +e
kintsugi doctor --profile="$HOME/.local/lib/kintsugi/examples/operator-profile.example.json" --json > "$HOME/example"
code=$?
set -e
[ "$code" -eq 2 ]
# Packaged README/quickstart passive variants; never contact a verifier.
kintsugi doctor > "$HOME/doctor-terminal"
kintsugi doctor --shirudo-dir="$HOME/no-shields" --json > "$HOME/doctor-directory"
jq -e '.trustVerified == false' "$HOME/doctor-directory" >/dev/null
for options in '' '--json' '--shield=java-base64 --max-jvms=64 --json'; do
    set +e
    # Options are fixed test literals, intentionally split into separate CLI tokens.
    kintsugi report $options > "$HOME/report-variant"
    code=$?
    set -e
    [ "$code" -eq 0 ] || [ "$code" -eq 3 ]
done
for shield in java-sql-inj java-base64; do
    set +e
    timeout --signal=TERM 2 kintsugi watch --shield="$shield" --interval-ms=2000 > "$HOME/watch-terminal"
    code=$?
    set -e
    [ "$code" -eq 124 ]
    grep -q 'coverage=UNKNOWN' "$HOME/watch-terminal"
done
# Authorized examples: configuration/fail-closed syntax checks only, no approved
# profile/evidence route exists in this clean environment.
set +e
kintsugi verify-host --profile="$HOME/missing-opening.json" --json > "$HOME/verify-profile"
code=$?
set -e
[ "$code" -eq 2 ]
jq -e '.field == "profile"' "$HOME/verify-profile" >/dev/null
set +e
kintsugi assess --pid=2147483647 --shield=java-base64 --digest=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa \
    --profile="$HOME/.local/lib/kintsugi/examples/operator-profile.example.json" \
    --closing-profile="$HOME/missing-closing.json" --fixture-pipes --json > "$HOME/assess-fixture"
code=$?
set -e
[ "$code" -eq 2 ]
jq -e '.field == "profile"' "$HOME/assess-fixture" >/dev/null
printf 'retain private operator evidence\n' > "$HOME/evidence"
sh "$HOME/.local/lib/kintsugi/uninstall.sh"
[ ! -e "$HOME/.local/bin/kintsugi" ]
[ ! -e "$HOME/.local/lib/kintsugi" ]
[ "$(cat "$HOME/evidence")" = 'retain private operator evidence' ]
printf 'PASS: empty HOME + env -i installation/help/doctor/inventory/report/watch; missing evidence UNKNOWN; example refused; clean removal preserves user data.\n'
CLEAN
