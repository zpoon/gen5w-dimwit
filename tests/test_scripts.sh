#!/bin/sh
# The package's and the mod's scripts, with stand-ins for the unit's commands: the screen goes back to the car on
# every way out, and an update keeps the curves. DIMWIT_SH=mksh runs them in the unit's shell.
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); SH=${DIMWIT_SH:-sh}
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
fail() { echo "FAIL $*"; cat "$T"/log "$T"/state/install.log 2>/dev/null; exit 1; }
D=$T/data; mkdir -p "$T/bin" "$D/files" "$D/shared_prefs" "$T/mod/app" "$T/tmp"
echo apk > "$T/mod/app/dimwit.apk"; echo apk > "$T/base.apk"
printf '#!/bin/sh\necho "am $*" >> "%s/log"\n' "$T" > "$T/bin/am"
printf '#!/bin/sh\necho "package:%s/base.apk"\n' "$T" > "$T/bin/pm"
printf '#!/bin/sh\nexit 0\n' > "$T/bin/chown"
# app_process: what Restore does with its folder
cat > "$T/bin/app_process" <<X
#!/bin/sh
[ -f "\$CLASSPATH" ] || { echo "no apk at \$CLASSPATH" >> "$T/log"; exit 1; }
[ "\$1 \$2" = "/system/bin com.nemesis.dimwit.Restore" ] || exit 1
echo "restored \$(cat "\$3/taken")" >> "$T/log"; rm -f "\$3/taken"; : > "\$3/released"
X
mkdir -p "$T/props" "$T/oem"
printf '#!/bin/sh\ncat "%s/props/$1" 2>/dev/null\n' "$T" > "$T/bin/getprop"
printf '#!/bin/sh\nprintf "%%s" "$2" > "%s/props/$1"\n' "$T" > "$T/bin/setprop"
printf '#!/bin/sh\n[ "$3" = 37 ] && printf "%%s" "$5" > "%s/props/persist.sys.key.custom"\n' "$T" > "$T/bin/service"
chmod +x "$T"/bin/*
export DIMWIT_OEM="$T/oem" DIMWIT_PATH="$T/bin" DIMWIT_DATA="$D" DIMWIT_STATE="$T/state" DIMWIT_TMP="$T/tmp" DIMWIT_TEST=1 HMGAPI_MOD_DIR="$T/mod" PATH="$T/bin:$PATH"

echo 1,60 > "$D/files/taken"; echo mine > "$D/shared_prefs/settings.xml"
$SH "$ROOT/package/scripts/preun.sh"
grep -q "restored 1,60" "$T/log" && [ "$(head -n 1 "$T/log")" = "am force-stop com.nemesis.dimwit" ] || fail "NEMESIS removal: app stopped, then the screen given back"
echo "ok   NEMESIS removal: app stopped, then the screen given back"
rm -rf "$D"; mkdir -p "$D"; $SH "$ROOT/package/scripts/post.sh" >/dev/null
[ "$(cat "$D/shared_prefs/settings.xml")" = mine ] && [ ! -d "$T/state/keep" ] || fail "update: curves back"
echo "ok   NEMESIS update: the curves are back"
: > "$T/log"; mkdir -p "$D/files"; $SH "$ROOT/package/scripts/preun.sh"; ! grep -q restored "$T/log" || fail "nothing taken, nothing restored"
echo "ok   screen never taken: left alone"

KEY=com.nemesis.dimwit.action.DARK_ROAD; W=persist.sys.key.swrccustom; H=persist.sys.key.custom
printf %s $KEY > "$T/props/$W"; printf %s $KEY > "$T/props/$H"; echo $KEY > "$T/oem/1_$W"; echo com.example.x > "$T/oem/2_$W"
$SH "$ROOT/package/scripts/preun.sh"
[ "$(cat "$T/props/$W")" = com.mobis.intent.action.SWRC_CUSTOM_SHORTCUT ] && [ "$(cat "$T/props/$H")" = com.mobis.intent.action.CUSTOM_SHORTCUT ] \
    && [ "$(cat "$T/oem/1_$W")" = com.mobis.intent.action.SWRC_CUSTOM_SHORTCUT ] && [ "$(cat "$T/oem/2_$W")" = com.example.x ] || fail "star keys back to None, others' left alone"
$SH "$ROOT/package/scripts/post.sh" >/dev/null
[ "$(cat "$T/props/$W")" = $KEY ] && [ "$(cat "$T/props/$H")" = $KEY ] && [ "$(cat "$T/oem/1_$W")" = $KEY ] && [ "$(cat "$T/oem/2_$W")" = com.example.x ] || fail "an update sets them again"
printf %s com.example.y > "$T/props/$W"; $SH "$ROOT/package/scripts/preun.sh"; $SH "$ROOT/package/scripts/post.sh" >/dev/null
[ "$(cat "$T/props/$W")" = com.example.y ] || fail "a key set to something else is left alone"
echo "ok   star keys: None on removal, ours again after an update"

guard() { setsid $SH "$ROOT/dimwit/svc/guard.sh" & G=$!; sleep 1; }
: > "$T/log"; echo 2,45 > "$D/files/taken"; guard
rm -rf "$T/mod/app"                       # the mod's folder goes at the same moment
/bin/kill -TERM -- "-$G"; wait $G || true
grep -q "restored 2,45" "$T/log" && [ ! -f "$D/files/taken" ] && [ -f "$D/files/released" ] && [ ! -e "$T/tmp/dimwit-guard" ] || fail "mod removed: screen given back"
echo "ok   HMG-API removal: the screen given back, though the mod's folder is gone"
mkdir -p "$T/mod/app"; echo apk > "$T/mod/app/dimwit.apk"; : > "$T/log"; guard
[ ! -f "$D/files/released" ] && grep -q "startservice" "$T/log" || fail "mod on again: the app may go on"
/bin/kill -TERM -- "-$G"; wait $G || true
! grep -q restored "$T/log" || fail "nothing taken, nothing restored (mod)"
echo "ok   on again: the app may go on"
echo "all passed"
