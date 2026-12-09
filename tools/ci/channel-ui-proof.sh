set -euo pipefail
pkg=br.com.cajuz.tv
export evidence="$RUNNER_TEMP/cajuz-channels-evidence"
mkdir -p "$evidence" "$RUNNER_TEMP/media"
dev() { timeout --kill-after=5 35 "$adb" -s emulator-5554 "$@"; }
key() { dev shell input keyevent "$@"; }
cap() {
  dev shell rm -f /data/local/tmp/cajuz-channel-ui.xml
  dev shell uiautomator dump /data/local/tmp/cajuz-channel-ui.xml >/dev/null
  dev exec-out cat /data/local/tmp/cajuz-channel-ui.xml > "$evidence/$1.xml"
}
node(){
  python3 - "$evidence/$1.xml" "$2" "${3:-exists}" <<'PY'
import re,sys,xml.etree.ElementTree as E
doc, word, how=sys.argv[1:]
hits=[n for n in E.parse(doc).iter('node') if word in (n.get('text'), n.get('content-desc'))]
if how=='missing':
    raise SystemExit(bool(hits))
if not hits:
    raise SystemExit(1)
if how in ('point','box'):
    boxes=[tuple(map(int,re.findall(r'-?\d+',n.get('bounds','')))) for n in hits]
    best=max(boxes,key=lambda a:(a[2]-a[0])*(a[3]-a[1]))
    x1,y1,x2,y2=best
    print(' '.join(map(str,best if how=='box' else ((x1+x2)//2,(y1+y2)//2))))
PY
}
expect() {
  for _ in {1..9}; do
    if cap "$1" && node "$1" "$2"; then return 0; fi
    sleep .35
  done
  echo "Missing expected $2 in $1"
  dev exec-out screencap -p > "$evidence/$1.png"
  return 1
}
tap_label(){
  local px py
  read -r px py <<< "$(node "$1" "$2" point)"
  dev shell input tap "$px" "$py"
}
export PLUS='Adicionar'
export SEARCH='Biblioteca de canais'
export ARROW='Seta direita: abrir busca de canais'
out="$evidence"
for anim in window_animation_scale transition_animation_scale animator_duration_scale; do dev shell settings put global "$anim" 0; done
dev push new/app/build/outputs/apk/debug/app-debug.apk /data/local/tmp/cajuz-alpha30.apk
timeout 150 "$adb" -s emulator-5554 shell pm install /data/local/tmp/cajuz-alpha30.apk | tee "$out/install.txt"
grep -qx 'Success' <(tr -d '\r' < "$out/install.txt")
dev shell dumpsys package "$pkg" | tr -d '\r' | grep -E 'versionCode=61([[:space:]]|$)'
dev push new/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk /data/local/tmp/cajuz-catalog-test.apk
timeout 150 "$adb" -s emulator-5554 shell pm install -t /data/local/tmp/cajuz-catalog-test.apk | tee "$out/catalog-install.txt"
grep -qx 'Success' <(tr -d '\r' < "$out/catalog-install.txt")
dev shell am instrument -w -e catalogOnly true "$pkg.test/br.com.cajuz.tv.FavoriteSyncLanProof" | tee "$out/catalog-proof.txt"
grep -q '^CAJUZ_COMMERCIAL_CATALOG_PASS:' "$out/catalog-proof.txt"
dev shell pm clear "$pkg" | tee "$out/fixture-reset.txt"
grep -qx 'Success' <(tr -d '\r' < "$out/fixture-reset.txt")
dev shell run-as "$pkg" mkdir -p files shared_prefs
python3 - <<'PY' | dev shell -T "run-as $pkg tee files/library.json >/dev/null"
import json
cc=[{'id':f'Test{i:03}.br','name':f'Canal teste {i:03}','group':'Teste','logo':'','url':f'http://10.0.2.2:18948/synthetic-home.mp4?channel={i:03}','country':'BR','number':i} for i in range(1,181)]
print(json.dumps({'sources':[{'id':'fixture','name':'Lista de teste','url':'','epg':'','enabled':True,'channels':cc}],'hidden':['channel:BR:test180.br'],'favorites':[f'channel:BR:test{i:03}.br' for i in range(1,6)],'hiddenGroups':[],'hiddenCountries':[],'shownChannels':[]}))
PY
printf '%s' '<?xml version="1.0" encoding="utf-8"?><map><string name="last_channel">fixture|Test001.br</string><string name="last_identity">channel:BR:test001.br</string></map>' | dev shell -T "run-as $pkg tee shared_prefs/cajuz_playback.xml >/dev/null"
printf '%s' '<?xml version="1.0" encoding="utf-8"?><map><boolean name="seeded" value="true"/><boolean name="ramysSeeded" value="true"/></map>' | dev shell -T "run-as $pkg tee shared_prefs/cajuz_defaults.xml >/dev/null"
python3 -m http.server 18948 --bind 127.0.0.1 --directory "$RUNNER_TEMP/media" > "$out/media.log" 2>&1 &
media_pid=$!
trap 'kill "$media_pid" 2>/dev/null || true' EXIT
cp new/tools/ci/synthetic-home.mp4 "$RUNNER_TEMP/media/synthetic-home.mp4"
curl -fsSI --retry 4 --retry-connrefused 'http://127.0.0.1:18948/synthetic-home.mp4' > "$out/media-head.txt"
dev logcat -c
dev shell am start -W -n "$pkg/.HomeActivity" | tee "$out/home-launch.txt"
grep -F 'Status: ok' "$out/home-launch.txt"
expect top 'Canal teste 006'
node top 'Canal teste 005'
node top '+ Favorito' || node top "$PLUS"
node top 'Continuar assistindo' box > "$out/player-top.txt"
node top 'Todos os apps' box > "$out/apps-top.txt"
key KEYCODE_DPAD_RIGHT
for _ in {1..16}; do key KEYCODE_DPAD_UP; done
key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT
expect favorite-edge "$ARROW"
dev exec-out screencap -p > "$out/favorite-edge.png"
key --longpress KEYCODE_DPAD_RIGHT
expect held-right "$ARROW"
node held-right "$SEARCH" missing
key KEYCODE_DPAD_RIGHT
expect search "$SEARCH"
node search 'Buscar por nome ou número'
key KEYCODE_BACK
expect restore-favorite "$ARROW"
node restore-favorite 'Canal teste 003'
echo 'CAJUZ_HOME_RIGHT_EDGE_PASS'
# Two rows of favorites, then 3 nonfavorites per row.
for _ in {1..10}; do key KEYCODE_DPAD_DOWN; done
expect scrolled 'Canal teste 032'
node scrolled "$ARROW"
node scrolled 'Canal teste 001' missing
node scrolled 'Continuar assistindo' box > "$out/player-scrolled.txt"
node scrolled 'Todos os apps' box > "$out/apps-scrolled.txt"
cmp "$out/player-top.txt" "$out/player-scrolled.txt"
cmp "$out/apps-top.txt" "$out/apps-scrolled.txt"
dev exec-out screencap -p > "$out/scrolled.png"
echo 'CAJUZ_HOME_FIXED_LEFT_PASS'
key KEYCODE_DPAD_RIGHT
expect deep-search "$SEARCH"
key KEYCODE_BACK
expect deep-return 'Canal teste 032'
node deep-return "$ARROW"
cmp <(node scrolled 'Canal teste 032' box) <(node deep-return 'Canal teste 032' box)
echo 'CAJUZ_HOME_SCROLL_RETURN_PASS'
key --longpress KEYCODE_DPAD_CENTER
expect channel-menu 'Ocultar canal'
tap_label channel-menu 'Ocultar canal'
expect hide-confirm 'Ocultar'
tap_label hide-confirm 'Ocultar'
for _ in {1..14}; do
  if cap successor && node successor 'Canal teste 032' missing && node successor 'Canal teste 033' && node successor "$ARROW"; then break; fi
  sleep .35
done
node successor 'Canal teste 032' missing
node successor 'Canal teste 033'
node successor "$ARROW"
dev exec-out run-as "$pkg" cat files/library.json > "$out/after-hide.json"
python3 - "$out/after-hide.json" <<'PY'
import json,sys
p=json.load(open(sys.argv[1]))
assert 'channel:BR:test032.br' in p['hidden'] and 'channel:BR:test180.br' in p['hidden']
assert set(p['favorites'])=={f'channel:BR:test{i:03}.br' for i in range(1,6)}
PY
echo 'CAJUZ_HOME_HIDE_FOCUS_PASS'
key KEYCODE_DPAD_CENTER
played=0
for _ in {1..18}; do
  dev exec-out screencap -p > "$out/playing.png"
  if "$RUNNER_TEMP/visual/bin/python" - "$out/playing.png" <<'PY'
import sys
from PIL import Image
im=Image.open(sys.argv[1]).convert('RGB')
w,h=im.size
r,g,b=im.getpixel((w//2,h//2))
raise SystemExit(not (b>125 and b>max(r,g)+80))
PY
  then played=1;break;fi
  sleep .5
done
test "$played" -eq 1
grep -F 'GET /synthetic-home.mp4?channel=033' "$out/media.log"
echo 'CAJUZ_HOME_PLAY_SELECTED_PASS'
key KEYCODE_BACK
expect post-player 'Canal teste 033'
node post-player "$ARROW"
dev logcat -b crash -d > "$out/crash.txt"
! grep -F "Process: $pkg" "$out/crash.txt"
