#!/usr/bin/env bash
set -euo pipefail
: "${GITHUB_ACTIONS:?Dedicated CI emulator only}"
out="${1:?evidence directory}"
mkdir -p "$out"
adb="$ANDROID_HOME/platform-tools/adb"
pkg=br.com.cajuz.tv
dev() { timeout --kill-after=3 25 "$adb" -s emulator-5554 "$@"; }
key() { dev shell input keyevent "KEYCODE_$1"; }
put() { dev shell -T "run-as $pkg tee $1 >/dev/null"; }
capture() {
  dev shell uiautomator dump /data/local/tmp/live-player.xml >/dev/null
  dev exec-out cat /data/local/tmp/live-player.xml > "$out/$1.xml"
  dev exec-out screencap -p > "$out/$1.png"
}
expect() {
  local stage="$1" phrase="$2"
  for attempts in {1..9}; do
    capture "$stage"
    if grep -Fq "$phrase" "$out/$stage.xml"; then return; fi
    sleep .8
  done
  echo "Could not find $phrase at $stage"
  return 1
}
frame() {
  local stage="$1" rgb="$2"
  for attempts in {1..24}; do
    dev exec-out screencap -p > "$out/$stage.png"
    if /usr/bin/python3 - "$out/$stage.png" "$rgb" <<'PY'
from PIL import Image
import sys
im=Image.open(sys.argv[1]).convert('RGB')
channel=0 if sys.argv[2]=='red' else 2
points=[im.getpixel((im.width*x//20,im.height*y//20)) for x in range(5,16) for y in range(3,6)]
assert sum(p[channel]>125 and p[channel]-max(p[i] for i in range(3) if i!=channel)>75 for p in points)>=28
PY
    then return; fi
    sleep .6
  done
  echo "No $rgb video frame at $stage"; return 1
}
last() {
  local want="$1"
  for attempts in {1..18}; do
    dev exec-out run-as "$pkg" cat shared_prefs/cajuz_playback.xml > "$out/tuned-$want.xml"
    if grep -Fq "channel:BR:fixture-$want.br" "$out/tuned-$want.xml"; then return; fi
    sleep .7
  done
  return 1
}
dev shell pm list features | grep -qx 'feature:android.software.leanback'
[[ "$(dev shell getprop ro.build.version.sdk | tr -d '\r')" == 36 ]]
dev install --no-streaming app/build/outputs/apk/debug/app-debug.apk | tee "$out/install"
grep -qx Success "$out/install"
dev shell wm density 240
key WAKEUP
dev shell run-as "$pkg" mkdir -p files shared_prefs
cat <<'JSON' | put files/library.json
{"sources":[{"id":"fixture","name":"Lista sintética","url":"","epg":"","enabled":true,"channels":[{"id":"fixture-a.br","name":"Cajuz Fixture A","group":"Fixtures","logo":"","url":"http://10.0.2.2:18947/a/index.m3u8","country":"BR"},{"id":"fixture-b.br","name":"Cajuz Fixture B","group":"Fixtures","logo":"","url":"http://10.0.2.2:18947/b/index.m3u8","country":"BR"}]}],"hidden":[],"favorites":["channel:BR:fixture-a.br"],"hiddenGroups":[],"hiddenCountries":[],"shownChannels":[]}
JSON
printf '%s\n' '<map><boolean name="seeded" value="true"/><boolean name="ramysSeeded" value="true"/></map>' | put shared_prefs/cajuz_defaults.xml
printf '%s\n' '<map><string name="startup">idle</string></map>' | put shared_prefs/cajuz_options.xml
printf '%s\n' '<map><string name="last_channel">fixture|fixture-b.br</string><string name="last_identity">channel:BR:fixture-b.br</string></map>' | put shared_prefs/cajuz_playback.xml
python3 - <<'PY' | put files/epg-fixture
import datetime as d
now=d.datetime.now(d.timezone.utc)
fmt=lambda t:t.strftime('%Y%m%d%H%M%S +0000')
print('<tv>')
for ch in 'ab':
 print(f'<channel id="fixture-{ch}.br"><display-name>Fixture {ch}</display-name></channel>')
 for i in range(5):
  start=now+d.timedelta(minutes=i*30-5); end=start+d.timedelta(minutes=30)
  title=f'Grade sintética {ch.upper()} '+('agora' if i==0 else f'horário {i}')
  print(f'<programme start="{fmt(start)}" stop="{fmt(end)}" channel="fixture-{ch}.br"><title>{title}</title></programme>')
print('</tv>')
PY

media="$RUNNER_TEMP/remote-media"
for ch in a b; do
  mkdir -p "$media/$ch"
  color=red; [[ "$ch" != b ]] || color=blue
  ffmpeg -nostdin -hide_banner -loglevel error -f lavfi -i "color=c=$color:s=640x360:r=25" -t 180 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -g 50 -sc_threshold 0 -f hls -hls_time 2 -hls_list_size 0 -hls_playlist_type vod -hls_segment_filename "$media/$ch/frame-%03d.ts" "$media/$ch/index.m3u8"
done
python3 -u -m http.server 18947 --bind 127.0.0.1 --directory "$media" > "$out/media.log" 2>&1 &
server=$!
trap 'kill "$server" 2>/dev/null || true' EXIT
for i in {1..20}; do if curl -fsS http://127.0.0.1:18947/b/index.m3u8 >/dev/null; then break; fi; sleep .25; done
: > "$out/media.log"
dev shell am start -W -n "$pkg/.HomeActivity" | tee "$out/launch.txt"
expect home 'Apps fixados'
key DPAD_CENTER
frame manual-blue blue
last b
key DPAD_CENTER
expect guide-b 'Grade sintética B agora'
grep -Fq 'Programação' "$out/guide-b.xml"
frame guide-with-video blue
key DPAD_UP
expect guide-a 'Grade sintética A agora'
! grep -Eq 'GET /a/' "$out/media.log"
key BACK
frame after-guide blue
last b
key DPAD_RIGHT
expect options Legendas
grep -Fq 'Áudio' "$out/options.xml"
key BACK
key DPAD_UP
frame up-red red
last a
key DPAD_DOWN
frame down-blue blue
last b
key DPAD_LEFT
expect favorites 'Cajuz Fixture A'
grep -Fq 'Favoritos' "$out/favorites.xml"
! grep -Fq 'Cajuz Fixture B' "$out/favorites.xml"
key DPAD_CENTER
frame selected-favorite-red red
last a
key BACK
expect returned-home 'Apps fixados'
dev logcat -d -b crash > "$out/crash.txt"
! grep -Fq 'Process: br.com.cajuz.tv' "$out/crash.txt"
echo 'PASS fullscreen arrows, options/subtitles, video under EPG, cross-channel guide without tuning, favorites selection, and Back to Home.'
