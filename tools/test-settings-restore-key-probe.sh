#!/usr/bin/env bash
set -euo pipefail
: "${GITHUB_ACTIONS:?Disposable hosted emulator only}"
out="${1:?evidence dir}"
mkdir -p "$out"
adb="$ANDROID_HOME/platform-tools/adb"
pkg=br.com.cajuz.tv
dev(){ timeout --kill-after=3 22 "$adb" -s emulator-5554 "$@"; }
key(){ dev shell input keyevent "KEYCODE_$1"; }
get(){ dev exec-out run-as "$pkg" cat "$1"; }
put(){ dev shell -T "run-as $pkg tee $1 >/dev/null"; }
resolve(){ dev shell cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r'; }
setting(){ dev shell am start -W -n "$pkg/.SettingsActivity" --ez br.com.cajuz.tv.SETTINGS true; }
screen(){
  local tag="$1"
  dev shell uiautomator dump /data/local/tmp/cajuz-home-ui.xml >/dev/null || return
  dev exec-out cat /data/local/tmp/cajuz-home-ui.xml > "$out/$tag.xml"
  dev exec-out screencap -p > "$out/$tag.png"
}
tap_matching(){
  local tag="$1" phrase="$2" pos
  for i in {1..8};do
    if screen "$tag" && pos="$(python3 - "$out/$tag.xml" "$phrase" <<'PY'
from xml.etree import ElementTree as E
import re,sys
for n in E.parse(sys.argv[1]).iter('node'):
 text=(n.get('text','')+' '+n.get('content-desc','')).strip()
 if text.casefold()==sys.argv[2].casefold():
  left,top,right,bottom=map(int,re.findall(r'\d+',n.get('bounds','')))
  if top<bottom and left<right:
   print((left+right)//2,(top+bottom)//2);break
else:raise SystemExit(1)
PY
)"; then
      read -r x y <<< "$pos"
      dev shell input tap "$x" "$y"
      return
    fi
    sleep .6
  done
  echo "Could not find $phrase at $tag"
  return 1
}
capture_state(){
  local tag="$1"
  # exec-out can return success for a remote missing-file error; check presence with shell-v2.
  if dev shell run-as "$pkg" test -f files/home-state.json; then
    echo present > "$out/$tag.state-origin"
    get files/home-state.json > "$out/$tag.state"
  else
    echo absent-default-original > "$out/$tag.state-origin"
    echo '{"mode":"original"}' > "$out/$tag.state"
  fi
  python3 -m json.tool "$out/$tag.state" >/dev/null
  resolve > "$out/$tag.resolve"
  dev shell dumpsys role | grep -F -A5 android.app.role.HOME > "$out/$tag.role" || true
  dev shell pm list packages -d > "$out/$tag.disabled"
}
wait_notice(){
  local tag="$1" phrase="$2" error="$3" auth=0
  for i in {1..26};do
    if get files/home-state.json > "$out/$tag.state" 2>/dev/null &&
       python3 - "$out/$tag.state" "$phrase" "$error" <<'PY'
import json,sys
try:s=json.load(open(sys.argv[1]))
except ValueError:raise SystemExit(1)
note=s.get('notices',[{}])[0].get('text','') if s.get('notices') else ''
assert sys.argv[2] in note and bool(s.get('error'))==(sys.argv[3]=='yes') and not s.get('busy')
PY
    then
      capture_state "$tag"; screen "$tag";return
    fi
    if [[ "$auth" == 0 ]] && screen authorize && grep -qiE 'Allow USB debugging|Permitir depuração USB' "$out/authorize.xml";then
      tap_matching authorize-ok "Allow" || tap_matching authorize-ok "OK"
      auth=1
    fi
    sleep 1
  done
  screen "$tag-final" || true
  echo "Notice not observed: $phrase"
  return 1
}

dev shell pm list features | grep -qx 'feature:android.software.leanback'
[[ "$(dev shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
[[ "$(dev shell getprop ro.build.version.sdk | tr -d '\r')" == 31 ]]
apk=app/build/outputs/apk/debug/app-debug.apk
test -s "$apk"
echo "Installing Cajuz fixture ($(wc -c < "$apk") bytes)" | tee "$out/install"
for attempt in 1 2; do
  printf 'Install attempt %s\n' "$attempt" | tee -a "$out/install"
  if timeout --kill-after=5 120 "$adb" -s emulator-5554 install --no-streaming "$apk" 2>&1 | tee -a "$out/install"; then
    break
  else
    rc=$?
    echo "Install exit: $rc" | tee -a "$out/install"
    dev shell pm path "$pkg" > "$out/install-package-path" 2>&1 || true
    if grep -Fq 'package:' "$out/install-package-path"; then break; fi
    if [[ "$rc" != 124 || "$attempt" == 2 ]]; then exit "$rc"; fi
    timeout 60 "$adb" -s emulator-5554 wait-for-device
  fi
done
dev shell pm path "$pkg" | tee "$out/install-package-path"
grep -Fq 'package:' "$out/install-package-path"
dev shell wm density 240
key WAKEUP
# The product uses the TV's own local debugging service; enable the documented transport
# only inside this disposable emulator. Any authorization prompt is accepted through the UI.
dev tcpip 5555 | tee "$out/test-emulator-transport"
for i in {1..25};do
  if [[ "$(dev get-state 2>/dev/null || true)" == device ]] && [[ "$(dev shell getprop service.adb.tcp.port 2>/dev/null | tr -d '\r')" == 5555 ]];then break;fi
  sleep 1
done
[[ "$(dev shell getprop service.adb.tcp.port | tr -d '\r')" == 5555 ]]
dev shell run-as "$pkg" mkdir -p files shared_prefs
printf '%s\n' '<map><boolean name="seeded" value="true"/><boolean name="ramysSeeded" value="true"/></map>' | put shared_prefs/cajuz_defaults.xml
printf '%s\n' '<map><string name="startup">idle</string></map>' | put shared_prefs/cajuz_options.xml
printf '%s\n' '<map><string name="last_channel">fixture|safe</string><string name="last_identity">channel:BR:safe</string></map>' | put shared_prefs/cajuz_playback.xml
printf '%s\n' '{"sources":[],"hidden":[],"favorites":[],"hiddenGroups":[],"hiddenCountries":[],"shownChannels":[]}' | put files/library.json
for f in library.json cajuz_options.xml cajuz_playback.xml;do path="shared_prefs/$f";[[ "$f" != library.json ]] || path="files/$f";get "$path" > "$out/before-$f";done

setting | tee "$out/settings-launch"
grep -Fq 'Status: ok' "$out/settings-launch"
capture_state before
stock="$(tail -1 "$out/before.resolve")"
[[ "$stock" =~ ^com\.google\.android\..*/.*$ ]]
key DPAD_CENTER
tap_matching activate-menu "Selecionar Cajuz via ADB"
tap_matching activate-confirm "Continuar"
wait_notice activation "não confirmou o Cajuz TV como destino da Home" yes

# Genuine divergence: successful role registration could leave the actual destination at stock.
cmp "$out/before.resolve" "$out/activation.resolve"
grep -Fq br.com.cajuz.tv "$out/activation.role"
! grep -Fxq "package:${stock%%/*}" "$out/activation.disabled"
python3 - "$out/before.state" "$out/activation.state" "$stock" <<'PY'
import json,sys
a,b=[json.load(open(p)) for p in sys.argv[1:3]]
assert b['originalHome']==sys.argv[3], b
for k in ('mode','since','homeReverted','disabled','keptOff','originalDream','originalScreensaver'):
 assert a.get(k)==b.get(k), k
assert not any('aponta a Home para o Cajuz TV' in n.get('text','') for n in b.get('notices',[]))
PY
key HOME
for i in {1..10};do
  dev shell dumpsys window | grep -F mCurrentFocus > "$out/after-home-focus" || true
  if grep -Fq "${stock%%/*}/" "$out/after-home-focus";then break;fi
  sleep 1
done
grep -Fq "${stock%%/*}/" "$out/after-home-focus"
echo 'PASS rejected misleading activation, preserved stock HOME and recovery fields.'

setting > "$out/restore-launch"
# HOT task launches can return before the new window accepts keys. Gate on both the
# active window and the real top settings row, then verify the chooser opened.
for i in {1..12};do
  dev shell dumpsys window > "$out/restore-settings.window"
  if grep -F mCurrentFocus "$out/restore-settings.window" | grep -E 'br[.]com[.]cajuz[.]tv/([.]|br[.]com[.]cajuz[.]tv[.])SettingsActivity' >/dev/null &&
     screen restore-settings-ready && grep -Fq 'Início, Original' "$out/restore-settings-ready.xml";then break;fi
  sleep .75
done
grep -F mCurrentFocus "$out/restore-settings.window" | grep -E 'br[.]com[.]cajuz[.]tv/([.]|br[.]com[.]cajuz[.]tv[.])SettingsActivity' >/dev/null
grep -Fq 'Início, Original' "$out/restore-settings-ready.xml"
# Capture the first key before any fallback overwrites the evidence. Both controls
# run in separate fresh emulators, after the same misleading activation warning.
screen restore-key-before
dev shell dumpsys input | grep -E 'FocusedWindow|FocusedApplication|TouchMode' > "$out/restore-key-before.input" || true
button="${CAJUZ_RESTORE_KEY:?control key}"
case "$button" in DPAD_CENTER|ENTER) ;; *) exit 2;; esac
key "$button"
screen restore-key-after
dev shell dumpsys input | grep -E 'FocusedWindow|FocusedApplication|TouchMode' > "$out/restore-key-after.input" || true
if grep -Fq 'Restaurar launcher original / recuperação anterior' "$out/restore-key-after.xml"; then
  printf '%s OPENED_AFTER_FAILED_ACTIVATION\n' "$button" | tee "$out/restore-key.result"
  tap_matching restore-menu "Restaurar launcher original / recuperação anterior"
elif grep -Fq 'Início, Original' "$out/restore-key-after.xml"; then
  printf '%s STILL_ON_SETTINGS_AFTER_FAILED_ACTIVATION\n' "$button" | tee "$out/restore-key.result"
  # Before sending any additional touch, check whether this is a one-time
  # navigation DOWN consumed while leaving touch mode.
  key "$button"
  screen restore-key-second
  if grep -Fq 'Restaurar launcher original / recuperação anterior' "$out/restore-key-second.xml"; then
    echo "SECOND_KEY_OPENED_WITHOUT_TOUCH" | tee "$out/restore-second.result"
  else
    echo "SECOND_KEY_STILL_ON_SETTINGS" | tee "$out/restore-second.result"
    tap_matching restore-top-row "Início, Original"
  fi
  tap_matching restore-menu "Restaurar launcher original / recuperação anterior"
else
  printf '%s UNEXPECTED_SCREEN_AFTER_FAILED_ACTIVATION\n' "$button" | tee "$out/restore-key.result"
  exit 1
fi
tap_matching restore-path "Restaurar via ADB"
tap_matching restore-confirm "Restaurar"
wait_notice restored "O Android aponta a Home para o launcher original" no
setting > "$out/restored-settings-launch"
screen restored-settings
cmp "$out/before.resolve" "$out/restored.resolve"
! grep -Fxq "package:${stock%%/*}" "$out/restored.disabled"
for f in library.json cajuz_options.xml cajuz_playback.xml;do path="shared_prefs/$f";[[ "$f" != library.json ]] || path="files/$f";get "$path" > "$out/after-$f";cmp "$out/before-$f" "$out/after-$f";done
echo 'PASS positive control: exact stock restoration confirmed, playback data unchanged.'

# Sham: introduce a real pointer tap without attempting to replace HOME.
# Dismiss the menu with BACK (not a directional/confirm key), round-trip
# through stock HOME, then see whether the first and second confirms differ.
tap_matching sham-top-row "Início, Original"
screen sham-menu
grep -Fq 'Restaurar launcher original / recuperação anterior' "$out/sham-menu.xml"
key BACK
screen sham-closed
grep -Fq 'Início, Original' "$out/sham-closed.xml"
key HOME
setting > "$out/sham-launch"
for i in {1..12}; do
  dev shell dumpsys window > "$out/sham.window"
  if grep -F mCurrentFocus "$out/sham.window" | grep -E 'br[.]com[.]cajuz[.]tv/([.]|br[.]com[.]cajuz[.]tv[.])SettingsActivity' >/dev/null &&
     screen sham-before && grep -Fq 'Início, Original' "$out/sham-before.xml"; then break; fi
  sleep .75
done
grep -F mCurrentFocus "$out/sham.window" | grep -E 'br[.]com[.]cajuz[.]tv/([.]|br[.]com[.]cajuz[.]tv[.])SettingsActivity' >/dev/null
grep -Fq 'Início, Original' "$out/sham-before.xml"
for shot in 1 2; do
  key "$button"
  screen "sham-key-$shot"
  if grep -Fq 'Restaurar launcher original / recuperação anterior' "$out/sham-key-$shot.xml"; then
    printf 'SHAM_OPENED_ON_KEY_%s\n' "$shot" | tee "$out/sham.result"
    key BACK
    break
  else
    grep -Fq 'Início, Original' "$out/sham-key-$shot.xml"
  fi
  if [[ "$shot" == 2 ]]; then echo SHAM_STILL_ON_SETTINGS | tee "$out/sham.result"; fi
done
capture_state sham-after
cmp "$out/restored.resolve" "$out/sham-after.resolve"
cmp "$out/restored.state" "$out/sham-after.state"
for f in library.json cajuz_options.xml cajuz_playback.xml; do
  path="shared_prefs/$f"; [[ "$f" != library.json ]] || path="files/$f"
  get "$path" > "$out/sham-after-$f"
  cmp "$out/before-$f" "$out/sham-after-$f"
done
