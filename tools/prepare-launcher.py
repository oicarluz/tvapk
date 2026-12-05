#!/usr/bin/env python3
"""Reproducible overlay of the pinned MIT-licensed Free My TV Android sources."""
import pathlib, shutil, subprocess, sys, xml.etree.ElementTree as ET
root=pathlib.Path(__file__).resolve().parents[1]
up=pathlib.Path(sys.argv[1]).resolve()
old="io.freemytv"
new="br.com.cajuz.tv"
src=root/"app/src/main"
java=src/"java/br/com/cajuz/tv"
res=src/"res"
script=(up/"build.sh").read_text()
assert "# --- Build\n" in script
p=up/"prepare-config.sh"
p.write_text(script.split("# --- Build\n",1)[0])
subprocess.run(["bash",str(p),"--generic"],check=True,cwd=up)
for p in (up/"app/src/io/freemytv").glob("*.java"):
    t=p.read_text().replace(old,new)
    if p.name=="HomeActivity.java":
        t=t.replace("extends Activity {", "extends androidx.activity.ComponentActivity {", 1)
        t=t.replace("private HomeView home;", "private CajuzHome home;").replace("new HomeView(this)", "new CajuzHome(this)").replace("HomeView h = home;", "CajuzHome h = home;")
        # Route D-pad to the Home controller before upstream remote remapping / Android focus.
        anchor = "public boolean dispatchKeyEvent(KeyEvent event) {"
        assert anchor in t, "Upstream dispatchKeyEvent anchor changed"
        t=t.replace(anchor,anchor+"\n        if (home != null && home.homeRemote(event)) return true;",1)
        # The Cajuz startup policy is the only automatic playback entry point.
        t=t.replace('if (HomeMode.noteHomeShown(this) && SystemClock.elapsedRealtime() < 240_000 && "live".equals(Prefs.powerOn())) {', 'HomeMode.noteHomeShown(this);\n        if (false) {')
    if p.name=="HomeApps.java":
        a='''case LIVE_TV:
                if (cvteSwitch(a, it)) return true;
                intent = liveTv(a);
                // Yandex's live app refused: the plain channels request, which lets Android ask
                if (intent != null && YANDEX_CHANNELS.equals(intent.getComponent())) plain = new Intent(intent).setComponent(null);
                break;'''
        b='''case LIVE_TV:
                intent = new Intent(a, MainActivity.class);
                break;'''
        assert a in t,"Upstream LIVE_TV anchor changed"
        t=t.replace(a,b,1)
    (java/p.name).write_text(t)
config=(up/"out/gen/io/freemytv/Config.java").read_text().replace(old,new)
config=config.replace('TMDB_REGION = "";','TMDB_REGION = "BR";').replace('LANGUAGE = "auto";','LANGUAGE = "pt";').replace('GENERIC = true;','GENERIC = false;')
(java/"Config.java").write_text(config)
# Preserve IPTV theme while bringing over upstream resources, fonts, translations and assets.
own_style=(res/"values/styles.xml").read_text()
own_banner=(res/"drawable/banner.xml").read_text()
shutil.copytree(up/"app/res",res,dirs_exist_ok=True)
(res/"values/cajuz_iptv.xml").write_text(own_style)
# Android disallows two resources named banner; use the upstream launcher banner initially.
(res/"drawable/banner.xml").unlink(missing_ok=True)
(res/"drawable/cajuz_banner.xml").write_text(own_banner)
shutil.copytree(up/"app/assets",src/"assets",dirs_exist_ok=True)
shutil.copytree(up/"out/res",res,dirs_exist_ok=True)
# User-supplied IPTV URLs may use HTTP. Never put credentials in the APK.
security=res/"xml/network_security_config.xml"
security.write_text(security.read_text().replace('cleartextTrafficPermitted="false"','cleartextTrafficPermitted="true"'))
for x in res.rglob("*.xml"):
    t=x.read_text().replace(old,new)
    x.write_text(t)
# Keep the upstream copyright notice in the APK.
(src/"assets/FreeMyTV-LICENSE.txt").write_text((up/"LICENSE").read_text())
ns="http://schemas.android.com/apk/res/android"
ET.register_namespace("android",ns)
a=lambda x:"{"+ns+"}"+x
m=ET.fromstring((up/"app/AndroidManifest.xml").read_text().replace(old,new))
m.attrib.pop("package",None)
m.attrib.pop(a("versionCode"),None)
m.attrib.pop(a("versionName"),None)
app=m.find("application")
app.set(a("label"),"Cajuz TV")
app.set(a("icon"),"@drawable/logo")
app.set(a("banner"),"@drawable/cajuz_banner")
for act in app.findall("activity"):
    if act.get(a("label"))=="Free My TV":act.set(a("label"),"Cajuz TV")
    if act.get(a("name"))==".SettingsActivity":
        for filt in list(act.findall("intent-filter")):
            if any(c.get(a("name"))=="android.intent.category.LEANBACK_LAUNCHER" for c in filt.findall("category")):act.remove(filt)
    if act.get(a("name"))==".HomeActivity":
        filt=ET.SubElement(act,"intent-filter")
        ET.SubElement(filt,"action",{a("name"):"android.intent.action.MAIN"})
        ET.SubElement(filt,"category",{a("name"):"android.intent.category.LEANBACK_LAUNCHER"})
        ET.SubElement(filt,"category",{a("name"):"android.intent.category.LAUNCHER"})
ET.SubElement(app,"activity",{a("name"):".MainActivity",a("exported"):"false",a("process"):":home",a("screenOrientation"):"landscape",a("theme"):"@style/AppTheme"})
(src/"AndroidManifest.xml").write_text(ET.tostring(m,encoding="unicode"))
print("Cajuz launcher sources prepared.")
