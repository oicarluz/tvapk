#!/usr/bin/env python3
"""Reproducible overlay of the pinned MIT-licensed Free My TV Android sources."""
import pathlib, shutil, subprocess, sys, xml.etree.ElementTree as ET

def replace_method(text, signature, body):
    # Pinned upstream uses four-space indentation for top-level method endings.
    start=text.index(signature)
    end=text.index('\n    }',start)+len('\n    }')
    assert text[start:end].startswith(signature)
    return text[:start]+signature+'\n'+body+'\n    }'+text[end:]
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
        t=replace_method(t,"@Override protected void onNewIntent(Intent intent) {",'''        super.onNewIntent(intent);
        setIntent(intent);
        if (home == null) return;
        if (wantsAllApps(intent)) { home.showAllApps(); return; }
        if (intent != null && intent.getBooleanExtra(EXTRA_INPUTS,false)) { home.showInputs(); return; }
        home.reset(true);''')
        t=t.replace("    @Override protected void onDestroy() {",'''    @Override public void onBackPressed() {
        if (home != null) home.reset(true);
        else SafeLauncher.openHomeSettings(this);
    }

    @Override protected void onDestroy() {''',1)
        t=t.replace("HomeMode.noteHomeShown(this);\n        if (false) {","if (false) {",1)
    if p.name=="HomeMode.java":
        # Explicit selection is allowed; background debloating and launcher takeover are not.
        t=replace_method(t,"private static void applyFree(Context c) {",'''        if (AMAZON || BRICKS || phone(c)) {
            done(c, "Use a seleção de aplicativo inicial do Android, quando disponível.");
            return;
        }
        JSONObject s=state(c);
        try (Adb adb=connect(c,s)) {
            if (bootStalls(adb)) throw new IOException(bricksText());
            // Never activate when an earlier release has disabled packages. Recovery is explicit.
            Set<String> disabled=new HashSet<>(stringList(s,"disabled"));
            disabled.addAll(recorded(adb));
            disabled.retainAll(packages(adb,"-d"));
            disabled.removeAll(stringList(s,"keptOff"));
            if (!disabled.isEmpty()) throw new IOException("Restaure primeiro os aplicativos desativados pela versão anterior.");
            String prior=currentHome(adb);
            if (prior==null || prior.startsWith(PKG+"/")) prior=originalHome(s);
            if (prior==null || prior.isEmpty() || prior.startsWith(PKG+"/")) prior=stockHome(adb);
            if (prior==null || prior.isEmpty() || prior.startsWith(PKG+"/")) throw new IOException("Launcher original não identificado. Nada foi alterado.");
            String priorPkg=packageOf(prior);
            if (priorPkg==null || packages(adb,"-d").contains(priorPkg)) throw new IOException("Ative o launcher original antes de continuar.");
            String enabledHomes=adb.shell("cmd package query-activities --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME");
            if (!enabledHomes.contains(prior)) throw new IOException("Launcher de retorno não está disponível. Nada foi alterado.");
            JSONObject latest=state(c);
            latest.put("originalHome",prior).put("homeReverted",false);
            save(c,latest);
            check(adb.shell("cmd package set-home-activity "+HOME_ACTIVITY),"Success","Android recusou o Cajuz como aplicativo inicial");
            latest=state(c);
            latest.put("mode",FREE).put("since",System.currentTimeMillis()).put("homeReverted",false);
            save(c,latest);
            Watchdog.clear(c);
            done(c,null);
            notice(c,"Cajuz TV selecionado. O launcher original continua ativado.");
            homeAfter(adb);
        } catch(Exception e) { done(c,"Não foi possível selecionar o Cajuz TV: "+e.getMessage()); }''')
        # A new installation only changes HOME back. The explicit legacy recovery path retains
        # its existing restoration logic if older builds have recorded changes.
        t=t.replace("private static void applyOriginal(Context c) {",'''private static void applyOriginal(Context c) {
        JSONObject s=state(c);
        try (Adb adb=connect(c,s)) {
            Set<String> old=new HashSet<>(stringList(s,"disabled"));
            old.addAll(recorded(adb));
            old.retainAll(packages(adb,"-d"));
            old.removeAll(stringList(s,"keptOff"));
            if (!old.isEmpty() || !originalDream(s).isEmpty() || s.has("originalScreensaver")) {
                // Previous build made broader changes: recover only on explicit Original request.
            } else {
                String prior=originalHome(s);
                if (prior.isEmpty() || prior.startsWith(PKG+"/")) prior=stockHome(adb);
                if (prior==null || prior.isEmpty() || prior.startsWith(PKG+"/")) throw new IOException("Use a seleção de launcher do Android; original não identificado.");
                String enabledHomes=adb.shell("cmd package query-activities --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME");
                if (!enabledHomes.contains(prior)) throw new IOException("O launcher original não está ativado. Ative-o nas configurações do Android.");
                check(adb.shell("cmd package set-home-activity "+prior),"Success","Android recusou restaurar o launcher original");
                s=state(c);
                s.put("mode",ORIGINAL).put("homeReverted",false);
                save(c,s);
                done(c,null);
                notice(c,"Launcher original restaurado.");
                homeAfter(adb);
                return;
            }
        } catch(Exception e) { done(c,"Não foi possível restaurar: "+e.getMessage()); return; }
        applyOriginalLegacy(c);
    }

    private static void applyOriginalLegacy(Context c) {''',1)
        t=replace_method(t,"static void verifyNow(Context app) {",'''        // No boot-time package changes or forced takeover. Android retains the user's HOME choice.
        JSONObject s=state(app);
        s.remove("busy");
        save(app,s);''')
        t=replace_method(t,"static void bootCheck(Context c) {",'''        // Android starts its selected HOME activity. Never override another app or input at boot.''')
        t=replace_method(t,"static void powerOnNow(Context app) {",'''        // No forced HOME launch from a background job.''')
        # Ensure a future upstream change cannot silently reintroduce package-disabling shell calls.
        assert 'adb.shell("pm disable-user' not in t, "Destructive package toggle remains"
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
        act.set(a("launchMode"),"singleTask")
        act.set(a("exported"),"true")
        act.set(a("enableOnBackInvokedCallback"),"false")
        assert any({ "android.intent.category.HOME", "android.intent.category.DEFAULT" }.issubset({c.get(a("name")) for c in f.findall("category")}) for f in act.findall("intent-filter")), "HOME/DEFAULT missing"
        filt=ET.SubElement(act,"intent-filter")
        ET.SubElement(filt,"action",{a("name"):"android.intent.action.MAIN"})
        ET.SubElement(filt,"category",{a("name"):"android.intent.category.LEANBACK_LAUNCHER"})
        ET.SubElement(filt,"category",{a("name"):"android.intent.category.LAUNCHER"})
ET.SubElement(app,"activity",{a("name"):".MainActivity",a("exported"):"false",a("process"):":home",a("screenOrientation"):"landscape",a("theme"):"@style/AppTheme"})
(src/"AndroidManifest.xml").write_text(ET.tostring(m,encoding="unicode"))
print("Cajuz launcher sources prepared.")
