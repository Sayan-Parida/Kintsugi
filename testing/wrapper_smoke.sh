#!/bin/sh
# Offline fresh-cache bootstrap using the exact vendor-checked ZIP, never the lab.
set -eu
umask 077
cd "$(dirname "$0")/.."
archive=${1:?Usage: sh testing/wrapper_smoke.sh /absolute/vendor-verified-maven.zip}
case "$archive" in /*) ;; *) echo "Archive path must be absolute." >&2; exit 1 ;; esac
expected=$(sed -n 's/^distributionSha256Sum=//p' .mvn/wrapper/maven-wrapper.properties)
[ "${#expected}" -eq 64 ]
printf '%s  %s\n' "$expected" "$archive" | sha256sum -c -
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT HUP INT TERM
mkdir "$work/tools" "$work/project"
# No unzip/curl is exposed, so the pinned-ZIP JDK fallback is actually exercised.
for utility in uname tr mktemp mkdir rm mv sha256sum dirname readlink expr find basename grep sed cut cat ls chmod; do
    ln -s "$(command -v "$utility")" "$work/tools/$utility"
done
cat > "$work/tools/wget" <<'MOCK'
#!/bin/sh
while [ "$#" -gt 0 ]; do
    case "$1" in
        -O) shift; target=$1 ;;
        http*) case "$1" in *.zip) ;; *) exit 98 ;; esac ;;
    esac
    shift
done
exec /bin/cp "$KINTSUGI_TEST_ARCHIVE" "$target"
MOCK
chmod 755 "$work/tools/wget"
cp mvnw "$work/project/"
mkdir -p "$work/project/.mvn/wrapper"
cp .mvn/wrapper/maven-wrapper.properties "$work/project/.mvn/wrapper/"
export KINTSUGI_TEST_ARCHIVE="$archive"
PATH="$work/tools" MAVEN_USER_HOME="$work/good-cache" /bin/sh "$work/project/mvnw" --version > "$work/good-output" 2>&1 || { cat "$work/good-output"; exit 1; }
grep -q 'Apache Maven 3.10.2' "$work/good-output"
[ "$(find "$work/good-cache" -name mvn -type f | wc -l)" -eq 1 ]
echo "PASS: exact pinned ZIP bootstraps a fresh private Maven cache via JDK jar; no network"
sed 's/^distributionSha256Sum=.*/distributionSha256Sum=0000000000000000000000000000000000000000000000000000000000000000/' \
    .mvn/wrapper/maven-wrapper.properties > "$work/project/.mvn/wrapper/maven-wrapper.properties"
if PATH="$work/tools" MAVEN_USER_HOME="$work/bad-hash-cache" /bin/sh "$work/project/mvnw" --version > "$work/bad-output" 2>&1; then
    echo "Incorrect checksum was accepted." >&2; exit 1
fi
grep -q 'Failed to validate Maven distribution SHA-256' "$work/bad-output"
[ -z "$(find "$work/bad-hash-cache" -name mvn -type f)" ]
cp .mvn/wrapper/maven-wrapper.properties "$work/project/.mvn/wrapper/"
printf 'tampered archive\n' > "$work/tampered.zip"
if KINTSUGI_TEST_ARCHIVE="$work/tampered.zip" PATH="$work/tools" MAVEN_USER_HOME="$work/tampered-cache" \
    /bin/sh "$work/project/mvnw" --version > "$work/tampered-output" 2>&1; then
    echo "Tampered ZIP was accepted." >&2; exit 1
fi
grep -q 'Failed to validate Maven distribution SHA-256' "$work/tampered-output"
[ -z "$(find "$work/tampered-cache" -name mvn -type f)" ]
echo "PASS: wrong pin and tampered bytes fail before extraction or Maven execution"
