#!/system/bin/sh
# NEMESIS preuninstall: runs as root before NEMESIS removes the app, also on every update (an update is a removal and
# an install). Gives the screen back to the car first, with the app stopped so it can't take it again, then keeps the
# curves and settings for the next install (post.sh).
export PATH=${DIMWIT_PATH:-/data/nemesis/bin:/sbin:/vendor/bin:/system/sbin:/system/bin:/system/xbin}:$PATH
umask 077
PKG=com.nemesis.dimwit
DATA=${DIMWIT_DATA:-/data/data/$PKG}
STATE=${DIMWIT_STATE:-/data/nemesis/state/dimwit}
KEEP=$STATE/keep
mkdir -p "$STATE" 2>/dev/null
log() { echo "$(date 2>/dev/null) preuninstall: $*" >> "$STATE/install.log" 2>/dev/null; }

# app_process needs these; whoever runs this script may have left them out
[ -n "$ANDROID_ROOT" ] || export ANDROID_ROOT=/system
[ -n "$ANDROID_DATA" ] || export ANDROID_DATA=/data
if [ -z "$BOOTCLASSPATH" ] && [ -f /init.environ.rc ]; then
    while read -r a b c; do [ "$a $b" = "export BOOTCLASSPATH" ] && export BOOTCLASSPATH="$c"; done < /init.environ.rc
fi

am force-stop "$PKG" >/dev/null 2>&1
if [ -f "$DATA/files/taken" ]; then
    apk=$(pm path "$PKG" 2>/dev/null); apk=${apk#*package:}
    case "$apk" in *.apk*) apk=${apk%%.apk*}.apk ;; *) apk= ;; esac
    [ -f "$apk" ] || for f in /data/app/$PKG-*.apk; do [ -f "$f" ] && apk=$f; done
    if [ -f "$apk" ]; then log "$(CLASSPATH=$apk app_process /system/bin $PKG.Restore "$DATA/files" 2>&1)"
    else log "no apk found: turn \"Brightness Auto-Adjusts\" on in the car's display settings"; fi
fi

# The star keys (Keys). The head unit's is changed through the car's mode service (call 37, setCustomKey), the wheel's is a
# property. The service also keeps a copy per driver in $OEM and goes back to that at every start.
ACTION=com.nemesis.dimwit.action.DARK_ROAD
HEAD=com.mobis.intent.action.CUSTOM_SHORTCUT
WHEEL=com.mobis.intent.action.SWRC_CUSTOM_SHORTCUT
set_head() { service call com.hkmc.micom.mode 37 s16 "$1" >/dev/null 2>&1 || setprop persist.sys.key.custom "$1"; }
OEM=${DIMWIT_OEM:-/oem_data/mode}
# a key that pointed here would do nothing now: back to None, noted for an update (post.sh)
rm -f "$STATE/star.head" "$STATE/star.wheel" "$STATE/star.files"
if [ "$(getprop persist.sys.key.custom)" = "$ACTION" ]; then set_head "$HEAD"; : > "$STATE/star.head"; log "head unit star key: None"; fi
if [ "$(getprop persist.sys.key.swrccustom)" = "$ACTION" ]; then setprop persist.sys.key.swrccustom "$WHEEL"; : > "$STATE/star.wheel"; log "wheel star key: None"; fi
for f in "$OEM"/*persist.sys.key.custom "$OEM"/*persist.sys.key.swrccustom; do
    [ -f "$f" ] && [ "$(cat "$f")" = "$ACTION" ] || continue
    case "$f" in *swrccustom) echo "$WHEEL" > "$f" ;; *) echo "$HEAD" > "$f" ;; esac
    echo "$f" >> "$STATE/star.files"
done

[ -d "$DATA/shared_prefs" ] || exit 0
rm -rf "$KEEP.new"; mkdir -p "$KEEP.new"
n=0; bad=0
for f in "$DATA"/shared_prefs/*.xml; do
    [ -f "$f" ] || continue
    if cat "$f" > "$KEEP.new/${f##*/}"; then n=$((n + 1)); else bad=1; fi
done
if [ "$bad" = 0 ] && [ "$n" -gt 0 ]; then rm -rf "$KEEP"; mv "$KEEP.new" "$KEEP"; log "kept the settings"
else rm -rf "$KEEP.new"; log "couldn't keep the settings"; fi
exit 0   # never stops the removal
