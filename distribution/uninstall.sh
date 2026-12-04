#!/bin/sh
set -eu
fail() { printf 'uninstall: %s\n' "$*" >&2; exit 1; }
prefix=${HOME:?HOME must be set}/.local
case "$#" in
    0) ;;
    2) [ "$1" = --prefix ] || fail "Usage: sh uninstall.sh [--prefix ABSOLUTE_DIRECTORY]"; prefix=$2 ;;
    *) fail "Usage: sh uninstall.sh [--prefix ABSOLUTE_DIRECTORY]" ;;
esac
case "$prefix" in /*) ;; *) fail "Prefix must be absolute." ;; esac
[ "$prefix" != / ] || fail "Invalid installation prefix."
# Refuse a linked prefix or parent before any deletion.
remaining=$prefix
walk=
while [ -n "$remaining" ]; do
    component=${remaining%%/*}
    if [ "$remaining" = "$component" ]; then remaining=; else remaining=${remaining#*/}; fi
    [ -n "$component" ] || continue
    case "$component" in .|..) fail "Prefix cannot contain dot path components." ;; esac
    walk=$walk/$component
    [ ! -L "$walk" ] || fail "Linked installation directories are refused; no files removed."
done
[ -n "$walk" ] || fail "The filesystem root cannot be an installation prefix."
for directory in "$prefix/bin" "$prefix/lib" "$prefix/lib/kintsugi" "$prefix/lib/kintsugi/licenses" "$prefix/lib/kintsugi/examples"; do
    [ ! -L "$directory" ] || fail "Linked installation directories are refused; no files removed."
done
app=$prefix/lib/kintsugi
[ ! -L "$app" ] && [ -f "$app/INSTALLATION" ] || fail "No recognized installation at this prefix."
[ "$(cat "$app/INSTALLATION")" = kintsugi-0.2.0-alpha ] || fail "Unknown installation marker."
command -v sha256sum >/dev/null || fail "Required utility is unavailable: sha256sum"
reference=$app/LAUNCHER.sha256
[ ! -L "$reference" ] && [ -f "$reference" ] && [ -r "$reference" ] ||
    fail "Integrity reference is missing or unreadable. Restore it from a trusted installation record before removal."
expected=$(cat "$reference")
[ "${#expected}" -eq 64 ] || fail "Invalid launcher integrity reference. Restore the trusted installation record."
case "$expected" in *[!0-9a-f]*) fail "Invalid launcher integrity reference. Restore the trusted installation record." ;; esac
matches_launcher() {
    [ ! -L "$1" ] && [ -f "$1" ] && [ -r "$1" ] || return 1
    actual=$(sha256sum < "$1") || return 1
    [ "${actual%% *}" = "$expected" ]
}
matches_launcher "$app/kintsugi" ||
    fail "Installed launcher has changed. Restore the launcher from the trusted bundle before uninstalling."
if [ -e "$prefix/bin/kintsugi" ] || [ -L "$prefix/bin/kintsugi" ]; then
    matches_launcher "$prefix/bin/kintsugi" ||
        fail "Launcher has changed. Restore the launcher from the trusted bundle before uninstalling."
    rm -- "$prefix/bin/kintsugi"
fi
# Only named installation files are removed. User configuration and evidence are retained.
rm -f -- "$app/kintsugi.jar" "$app/kintsugi" "$app/LICENSE" "$app/NOTICE" "$app/THIRD-PARTY-NOTICES.md" "$app/INSTALLATION" "$app/uninstall.sh" "$app/LAUNCHER.sha256"
rm -f -- "$app/RELEASE-NOTES.md" "$app/CHANGELOG.md"
rm -f -- "$app/QUICKSTART.md" "$app/examples/operator-profile.example.json"
rmdir -- "$app/examples" 2>/dev/null || :
rm -f -- "$app/licenses/Apache-2.0.txt"
rmdir -- "$app/licenses" 2>/dev/null || :
rmdir -- "$app" || fail "Additional files remain in $app. They were preserved."
printf 'Removed Kintsugi from %s. Configuration and evidence files were retained.\n' "$prefix"
