#!/system/bin/sh
# NEMESIS postinstall: puts the curves and settings kept by preun.sh back, then starts the app's service.
export PATH=${DIMWIT_PATH:-/data/nemesis/bin:/sbin:/vendor/bin:/system/sbin:/system/bin:/system/xbin}:$PATH
PKG=com.nemesis.dimwit
DATA=${DIMWIT_DATA:-/data/data/$PKG}
STATE=${DIMWIT_STATE:-/data/nemesis/state/dimwit}
KEEP=$STATE/keep
mkdir -p "$STATE" 2>/dev/null
log() { echo "$(date 2>/dev/null) postinstall: $*" >> "$STATE/install.log" 2>/dev/null; }

restore() {
    [ -d "$KEEP" ] && [ -d "$DATA" ] || return 0
    # the app's own user, from its data folder; the unit's ls has no link count before the owner, others do
    set -- $(ls -ld "$DATA" 2>/dev/null)
    case "$2" in ''|*[!0-9]*) owner=$2; group=$3 ;; *) owner=$3; group=$4 ;; esac
    [ -n "$owner" ] || { log "couldn't read the app's owner"; return 0; }
    am force-stop "$PKG" >/dev/null 2>&1   # it would write its own over ours
    mkdir -p "$DATA/shared_prefs"; chown "$owner:$group" "$DATA/shared_prefs"; chmod 771 "$DATA/shared_prefs"
    for f in "$KEEP"/*.xml; do
        [ -f "$f" ] || continue
        t=$DATA/shared_prefs/${f##*/}
        cat "$f" > "$t" && chown "$owner:$group" "$t" && chmod 660 "$t" || { log "couldn't put ${f##*/} back: kept in $KEEP"; return 0; }
    done
    rm -rf "$KEEP"; log "put the settings back"
}
restore
[ -n "$DIMWIT_TEST" ] || ( sleep 5; am startservice -n $PKG/.Keeper >/dev/null 2>&1 ) &
echo "Dimwit is installed: open it from NEMESIS Manager and switch it on"
exit 0
