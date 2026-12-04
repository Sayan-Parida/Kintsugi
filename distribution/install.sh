#!/bin/sh
set -eu
umask 077
fail() { printf 'install: %s\n' "$*" >&2; exit 1; }
[ "$(uname -s)" = Linux ] || fail "Linux is required."
prefix=${HOME:?HOME must be set}/.local
check_only=false
case "$#" in
    1) case "$1" in
        --help) printf 'Usage: sh install.sh [--prefix ABSOLUTE_DIRECTORY | --check]\nInstalls into HOME/.local without sudo; --check validates prerequisites and bundle only.\n'; exit 0 ;;
        --check) check_only=true ;;
        *) fail "Usage: sh install.sh [--prefix ABSOLUTE_DIRECTORY | --check]" ;;
       esac ;;
    0) ;;
    2) [ "$1" = --prefix ] || fail "Usage: sh install.sh [--prefix ABSOLUTE_DIRECTORY | --check]"; prefix=$2 ;;
    *) fail "Usage: sh install.sh [--prefix ABSOLUTE_DIRECTORY | --check]" ;;
esac
case "$prefix" in /*) ;; *) fail "Prefix must be absolute." ;; esac
[ "$prefix" != / ] || fail "The filesystem root cannot be an installation prefix."
# Check each lexical prefix component before creating directories.
remaining=$prefix
walk=
while [ -n "$remaining" ]; do
    component=${remaining%%/*}
    if [ "$remaining" = "$component" ]; then remaining=; else remaining=${remaining#*/}; fi
    [ -n "$component" ] || continue
    case "$component" in .|..) fail "Prefix cannot contain dot path components." ;; esac
    walk=$walk/$component
    [ ! -L "$walk" ] || fail "Installation prefix and its parents cannot be symlinks."
done
[ -n "$walk" ] || fail "The filesystem root cannot be an installation prefix."
for tool in cp mkdir chmod mv mktemp rm rmdir ln stat id sha256sum dirname uname sed head cat; do
    command -v "$tool" >/dev/null || fail "Required utility is unavailable: $tool"
done
if [ -n "${JAVA_HOME:-}" ]; then java=$JAVA_HOME/bin/java; else java=$(command -v java) || fail "Java 21 is required. Install a JDK 21 separately and set JAVA_HOME to its directory."; fi
[ -x "$java" ] || fail "Cannot execute Java. Set JAVA_HOME to a readable JDK 21 directory."
version=$("$java" -version 2>&1) || fail "Cannot execute Java."
case "$version" in *'version "21.'*|*'version "21"'*) ;; *) fail "Java 21 is required. Install a JDK 21 separately and set JAVA_HOME to its directory." ;; esac
src=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
for file in kintsugi kintsugi.jar uninstall.sh LICENSE NOTICE THIRD-PARTY-NOTICES.md licenses/Apache-2.0.txt QUICKSTART.md RELEASE-NOTES.md CHANGELOG.md examples/operator-profile.example.json; do
    [ -f "$src/$file" ] || fail "Incomplete bundle: missing $file"
done
if [ "$check_only" = true ]; then
    printf 'PASS: Linux, Java 21, required utilities and bundle files available. No installation performed.\n'
    exit 0
fi
[ ! -e "$prefix/bin/kintsugi" ] && [ ! -L "$prefix/bin/kintsugi" ] ||
    fail "Launcher already exists. Uninstall the existing copy first."
[ ! -e "$prefix/lib/kintsugi" ] && [ ! -L "$prefix/lib/kintsugi" ] ||
    fail "Application directory already exists. Uninstall the existing copy first."
mkdir -p -- "$prefix/bin" "$prefix/lib" || fail "Cannot create user-local directories."
for dir in "$prefix" "$prefix/bin" "$prefix/lib"; do
    [ ! -L "$dir" ] && [ "$(stat -c %u "$dir")" = "$(id -u)" ] ||
        fail "Installation directories must be owned by the current user and cannot be symlinks."
    mode=$(stat -c %a "$dir")
    [ $((0$mode & 022)) -eq 0 ] || fail "Installation directories cannot be writable by other users."
done
stage=$(mktemp -d "$prefix/lib/.kintsugi-install.XXXXXX")
cleanup() {
    rm -f -- "$stage/kintsugi" "$stage/kintsugi.jar" "$stage/uninstall.sh" "$stage/LICENSE" "$stage/NOTICE" "$stage/THIRD-PARTY-NOTICES.md" "$stage/INSTALLATION" "$stage/LAUNCHER.sha256"
    rm -f -- "$stage/RELEASE-NOTES.md" "$stage/CHANGELOG.md"
    rm -f -- "$stage/QUICKSTART.md" "$stage/examples/operator-profile.example.json"
    rmdir -- "$stage/examples" 2>/dev/null || :
    rm -f -- "$stage/licenses/Apache-2.0.txt"
    rmdir -- "$stage/licenses" 2>/dev/null || :
    rmdir -- "$stage" 2>/dev/null || :
}
trap cleanup EXIT HUP INT TERM
cp -- "$src/kintsugi" "$src/kintsugi.jar" "$src/uninstall.sh" "$src/LICENSE" "$src/NOTICE" "$src/THIRD-PARTY-NOTICES.md" "$stage/"
cp -- "$src/QUICKSTART.md" "$src/RELEASE-NOTES.md" "$src/CHANGELOG.md" "$stage/"
mkdir "$stage/examples"
cp -- "$src/examples/operator-profile.example.json" "$stage/examples/"
mkdir "$stage/licenses"
cp -- "$src/licenses/Apache-2.0.txt" "$stage/licenses/"
printf '%s\n' 'kintsugi-0.2.0-alpha' > "$stage/INSTALLATION"
chmod 755 "$stage/kintsugi" "$stage/uninstall.sh"
# Store the original digest separately from both hard-linked launcher paths.
launcher_hash=$(sha256sum < "$stage/kintsugi")
printf '%s\n' "${launcher_hash%% *}" > "$stage/LAUNCHER.sha256"
chmod 400 "$stage/LAUNCHER.sha256"
# GNU mv -T refuses a concurrently created nonempty target instead of nesting the stage inside it.
mv -T -- "$stage" "$prefix/lib/kintsugi"
trap - EXIT HUP INT TERM
# A hard link atomically fails if another process creates the launcher first.
ln -- "$prefix/lib/kintsugi/kintsugi" "$prefix/bin/kintsugi"
chmod 755 "$prefix/bin/kintsugi"
printf 'Installed 0.2.0-alpha in %s\nAdd %s/bin to PATH.\n' "$prefix" "$prefix"
printf 'First use (no profile required):\n  "%s/bin/kintsugi" doctor\n  "%s/bin/kintsugi" report\nNo shell files or privileged settings were changed.\n' "$prefix" "$prefix"
printf 'Quickstart: %s/lib/kintsugi/QUICKSTART.md\nRemoval: sh "%s/lib/kintsugi/uninstall.sh" --prefix "%s"\n' "$prefix" "$prefix" "$prefix"
