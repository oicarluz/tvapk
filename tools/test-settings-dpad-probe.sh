#!/usr/bin/env bash
set -euo pipefail
: "${GITHUB_ACTIONS:?Hosted disposable emulator only}"
out="${1:?evidence directory}"
mkdir -p "$out"
adb="$ANDROID_HOME/platform-tools/adb"
pkg=br.com.cajuz.tv
dev(){ timeout --kill-after=3 20 "$adb" -s emulator-5554 "$@"; }
key(){ dev shell input keyevent "KEYCODE_$1"; }
open_settings(){ dev shell am start -W -n "$pkg/.SettingsActivity" --ez br.com.cajuz.tv.SETTINGS true; }
state(){
  local stage="$1"
  dev shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' > "$out/$stage.window" || true
  dev shell uiautomator dump /data/local/tmp/cajuz-dpad-probe.xml >/dev/null
  dev exec-out cat /data/local/tmp/cajuz-dpad-probe.xml > "$out/$stage.xml"
  dev exec-out screencap -p > "$out/$stage.png"
}
is_screen(){ grep -Fq "$2" "$out/$1.xml"; }
await_settings(){
  local stage="$1" i
  for i in {1..7}; do
    state "$stage"
    if grep -F mCurrentFocus "$out/$stage.window" | grep -Eq 'br[.]com[.]cajuz[.]tv/.*SettingsActivity' &&
       is_screen "$stage" 'Início, Original';then return 0;fi
  done
  return 1
}
probe(){
  local scenario="$1" button="$2" baseline="${1}-${2}-before" after="${1}-${2}-after"
  if [[ "$scenario" == cold ]];then
    dev shell am force-stop "$pkg"
  else
    key HOME
    for i in {1..10}; do
      dev shell dumpsys window | grep -F mCurrentFocus > "$out/$baseline.stock" || true
      if grep -Fq "${stock%%/*}/" "$out/$baseline.stock";then break;fi
      sleep .4
    done
    grep -Fq "${stock%%/*}/" "$out/$baseline.stock"
  fi
  open_settings > "$out/$baseline.launch"
  await_settings "$baseline"
  dev shell dumpsys input | grep -E 'FocusedWindow|FocusedApplication|TouchMode' > "$out/$baseline.input" || true
  key "$button"
  state "$after"
  dev shell dumpsys input | grep -E 'FocusedWindow|FocusedApplication|TouchMode' > "$out/$after.input" || true
  if is_screen "$after" 'Restaurar launcher original / recuperação anterior';then
    printf '%s %s OPENED\n' "$scenario" "$button" | tee -a "$out/results.txt"
    key BACK
    await_settings "${after}-closed"
  elif is_screen "$after" 'Início, Original';then
    printf '%s %s DID_NOT_OPEN\n' "$scenario" "$button" | tee -a "$out/results.txt"
  else
    printf '%s %s UNKNOWN_SCREEN\n' "$scenario" "$button" | tee -a "$out/results.txt"
    return 1
  fi
}
[[ "$(dev shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
[[ "$(dev shell getprop ro.build.version.sdk | tr -d '\r')" == 31 ]]
dev shell pm list features | grep -qx 'feature:android.software.leanback'
stock="$(dev shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r' | tail -1)"
[[ "$stock" =~ ^com\.google\.android\..*/.*$ ]]
dev install --no-streaming app/build/outputs/apk/debug/app-debug.apk
key WAKEUP
for button in DPAD_CENTER ENTER;do probe cold "$button"; probe warm "$button";done
test "$(wc -l < "$out/results.txt")" -eq 4
