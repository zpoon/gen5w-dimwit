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
# The star keys (Keys). The head unit's is changed through the car's mode service (call 37, setCustomKey), the wheel's is a
# property. The service also keeps a copy per driver in $OEM and goes back to that at every start.
ACTION=com.nemesis.dimwit.action.DARK_ROAD
HEAD=com.mobis.intent.action.CUSTOM_SHORTCUT
WHEEL=com.mobis.intent.action.SWRC_CUSTOM_SHORTCUT
set_head() { service call com.hkmc.micom.mode 37 s16 "$1" >/dev/null 2>&1 || setprop persist.sys.key.custom "$1"; }
# the star keys as they were before an update, where nothing else was chosen since
if [ -f "$STATE/star.head" ]; then [ "$(getprop persist.sys.key.custom)" = "$HEAD" ] && set_head "$ACTION"; rm -f "$STATE/star.head"; fi
if [ -f "$STATE/star.wheel" ]; then [ "$(getprop persist.sys.key.swrccustom)" = "$WHEEL" ] && setprop persist.sys.key.swrccustom "$ACTION"; rm -f "$STATE/star.wheel"; fi
if [ -f "$STATE/star.files" ]; then
    while read -r f; do case "$(cat "$f" 2>/dev/null)" in "$HEAD"|"$WHEEL") echo "$ACTION" > "$f" ;; esac; done < "$STATE/star.files"
    rm -f "$STATE/star.files"
fi
[ -n "$DIMWIT_TEST" ] || ( sleep 5; am startservice -n $PKG/.Keeper >/dev/null 2>&1 ) &
echo "Dimwit is installed: open it from NEMESIS Manager and switch it on"
exit 0
