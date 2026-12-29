#!/system/bin/sh
# Gives the screen back to the car when the mod is turned off, removed or updated. HMG-API then stops this script with
# SIGTERM (for good 5 s later) and in the same second starts removing the app, its data and the mod's folder: so what
# the car had is read at once, and put back with a copy of the app kept aside from the start. Does nothing else.
PKG=com.nemesis.evenlight
DATA=${EVL_DATA:-/data/data/$PKG}/files
OWN=${EVL_TMP:-/data/local/tmp}/evenlight-guard
umask 077

back() {
    trap '' TERM INT HUP
    if [ -f "$DATA/taken" ]; then
        was=$(cat "$DATA/taken")
        : > "$DATA/released"                 # the app, if it still runs, keeps its hands off
        mkdir -p "$OWN/files"; echo "$was" > "$OWN/files/taken"
        CLASSPATH=$OWN/restore.apk app_process /system/bin $PKG.Restore "$OWN/files"
        [ -f "$OWN/files/taken" ] || rm -f "$DATA/taken"
    fi
    [ -n "$nap" ] && kill "$nap" 2>/dev/null
    rm -rf "$OWN"
    exit 0
}
trap back TERM INT HUP

rm -rf "$OWN"; mkdir -p "$OWN"
cat "$HMGAPI_MOD_DIR/app/evenlight.apk" > "$OWN/restore.apk"
# a new start: the app may set the screen again
if [ -f "$DATA/released" ]; then rm -f "$DATA/released"; am startservice -n $PKG/.Keeper >/dev/null 2>&1; fi
while :; do sleep 3600 & nap=$!; wait $nap; done
