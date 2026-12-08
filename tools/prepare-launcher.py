#!/usr/bin/env python3
"""Reproducible overlay of the pinned MIT-licensed Free My TV Android sources."""
import pathlib, shutil, subprocess, sys, xml.etree.ElementTree as ET

def replace_method(text, signature, body):
    # Match the method's own indentation, including nested SettingsView methods.
    start=text.index(signature)
    line_start=text.rfind('\n',0,start)+1
    indent=text[line_start:start]
    assert not indent.strip(), "Expected a method declaration"
    close='\n'+indent+'}'
    end=text.index(close,start)+len(close)
    return text[:start]+signature+'\n'+body+close+text[end:]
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
        anchor = '        setContentView(home);'
        assert t.count(anchor) == 1, "Upstream HomeActivity content-view anchor changed"
        assert "onCreate(Bundle savedInstanceState)" in t, "Upstream HomeActivity create signature changed"
        t=t.replace(anchor,anchor+"\n        handleCajuzTransientRequest(getIntent(), savedInstanceState != null);",1)
        created = "        super.onCreate(savedInstanceState);"
        assert t.count(created) == 1, "Upstream HomeActivity super.onCreate anchor changed"
        t=t.replace(created,created+"\n        if (PhoneMode.isTouchDevice(this)) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER);",1)
        # Route D-pad to the Home controller before upstream remote remapping / Android focus.
        anchor = "public boolean dispatchKeyEvent(KeyEvent event) {"
        assert anchor in t, "Upstream dispatchKeyEvent anchor changed"
        t=t.replace(anchor,anchor+"\n        if (home != null && home.homeRemote(event)) return true;",1)
        # The Cajuz startup policy is the only automatic playback entry point.
        t=t.replace('if (HomeMode.noteHomeShown(this) && SystemClock.elapsedRealtime() < 240_000 && "live".equals(Prefs.powerOn())) {', 'HomeMode.noteHomeShown(this);\n        if (false) {')
        t=replace_method(t,"@Override protected void onNewIntent(Intent intent) {",'''        super.onNewIntent(intent);
        setIntent(intent);
        if (home == null) return;
        if (handleCajuzTransientRequest(intent, false)) return;
        if (wantsAllApps(intent)) { home.showAllApps(); return; }
        if (intent != null && intent.getBooleanExtra(EXTRA_INPUTS,false)) { home.showInputs(); return; }
        home.reset(true);''')
        marker = "    @Override protected void onNewIntent(Intent intent) {"
        assert t.count(marker) == 1, "Upstream HomeActivity warm-start anchor changed"
        t=t.replace(marker,'''    /** Direct commands belong to a launch, never to a restored task. */
    private boolean handleCajuzTransientRequest(Intent intent, boolean recreating) {
        if (intent == null) return false;
        String channel = intent.getStringExtra("cajuz_play_channel");
        boolean search = intent.getBooleanExtra("cajuz_open_search", false);
        intent.removeExtra("cajuz_play_channel");
        intent.removeExtra("cajuz_open_search");
        boolean fromHistory = (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0;
        if (!ResumePolicy.acceptsTransientLaunch(recreating, fromHistory)) return false;
        if (channel != null) { home.openIptvChannel(channel); return true; }
        if (search) { home.openChannelSearch(); return true; }
        return false;
    }

'''+marker,1)
        t=t.replace("    @Override protected void onDestroy() {",'''    @Override public void onBackPressed() {
        if (PhoneMode.isTouchDevice(this)) {
            if (home == null || !home.phoneBack()) super.onBackPressed();
        } else if (home != null) home.reset(true);
        else SafeLauncher.openHomeSettings(this);
    }

    @Override protected void onDestroy() {''',1)
        t=t.replace("HomeMode.noteHomeShown(this);\n        if (false) {","if (false) {",1)
    if p.name=="HomeMode.java":
        anchor = "    private static String currentHome(Adb adb) throws IOException {"
        assert t.count(anchor) == 1, "Upstream HOME resolution anchor changed"
        t = t.replace(anchor, r'''
    // Android may accept a HOME role request yet continue launching a different component.
    // This check reads resolution only; it never retries the write or disables a launcher.
    private static String cajuzHomeComponent(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_]+(?:[.][A-Za-z0-9_]+)+/[.]?[A-Za-z0-9_$]+(?:[.][A-Za-z0-9_$]+)*")) return null;
        int slash = token.indexOf('/');
        String pkg = token.substring(0, slash);
        String cls = token.substring(slash + 1);
        if (cls.startsWith(".")) cls = pkg + cls;
        if (cls.endsWith(".ResolverActivity") || cls.endsWith(".ChooserActivity") || cls.endsWith(".FallbackHome")) return null;
        return pkg + "/" + cls;
    }

    private static String cajuzHomeResult(String output) {
        if (output == null) return null;
        String found = null;
        for (String row : output.split("\\R")) {
            String token = row.trim();
            if (cajuzHomeComponent(token) == null) continue;
            if (found != null) return null;
            found = token;
        }
        return found;
    }

    private static boolean cajuzHasHomeCandidate(String output, String expected) {
        String canonical = cajuzHomeComponent(expected);
        if (output == null || canonical == null) return false;
        for (String row : output.split("\\R")) {
            if (canonical.equals(cajuzHomeComponent(row.trim()))) return true;
        }
        return false;
    }

    private static String cajuzResolvedHome(Adb adb) throws IOException {
        return cajuzHomeResult(adb.shell("cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME"));
    }

    private static void cajuzConfirmResolvedHome(Adb adb, String expected, String error) throws IOException {
        String canonical = cajuzHomeComponent(expected);
        if (canonical == null) throw new IOException(error);
        for (int attempt=0; attempt<6; attempt++) {
            if (canonical.equals(cajuzHomeComponent(cajuzResolvedHome(adb)))) return;
            if (attempt<5) SystemClock.sleep(300);
        }
        throw new IOException(error);
    }

''' + anchor, 1)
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
            String prior=cajuzResolvedHome(adb);
            if (prior==null || prior.startsWith(PKG+"/")) prior=originalHome(s);
            if (prior==null || prior.isEmpty() || prior.startsWith(PKG+"/")) prior=stockHome(adb);
            if (prior==null || prior.isEmpty() || prior.startsWith(PKG+"/")) throw new IOException("Launcher original não identificado. Nada foi alterado.");
            String priorPkg=packageOf(prior);
            if (priorPkg==null || packages(adb,"-d").contains(priorPkg)) throw new IOException("Ative o launcher original antes de continuar.");
            String enabledHomes=adb.shell("cmd package query-activities --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME");
            if (!cajuzHasHomeCandidate(enabledHomes,prior)) throw new IOException("Launcher de retorno não está disponível. Nada foi alterado.");
            JSONObject latest=state(c);
            latest.put("originalHome",prior);
            save(c,latest);
            check(adb.shell("cmd package set-home-activity "+HOME_ACTIVITY),"Success","Android recusou o Cajuz como aplicativo inicial");
            cajuzConfirmResolvedHome(adb,HOME_ACTIVITY,"O Android aceitou a solicitação, mas não confirmou o Cajuz TV como destino da Home. O launcher original não foi desativado.");
            latest=state(c);
            latest.put("mode",FREE).put("since",System.currentTimeMillis()).put("homeReverted",false);
            save(c,latest);
            Watchdog.clear(c);
            done(c,null);
            notice(c,"O Android aponta a Home para o Cajuz TV. Teste o botão Home no controle.");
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
                if (!cajuzHasHomeCandidate(enabledHomes,prior)) throw new IOException("O launcher original não está ativado. Ative-o nas configurações do Android.");
                check(adb.shell("cmd package set-home-activity "+prior),"Success","Android recusou restaurar o launcher original");
                cajuzConfirmResolvedHome(adb,prior,"O Android aceitou a solicitação, mas a restauração do launcher original não foi confirmada.");
                s=state(c);
                s.put("mode",ORIGINAL).put("homeReverted",false);
                save(c,s);
                done(c,null);
                notice(c,"O Android aponta a Home para o launcher original. Teste o botão Home no controle.");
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
        # Expose the already-wired drawer action through the existing Top Buttons editor.
        # It stays opt-in: preserve TOP_DEFAULT and every saved key/order.
        for before, after in (
            ('TOP_BLUETOOTH = "bluetooth";',
             'TOP_BLUETOOTH = "bluetooth", TOP_ALL_APPS = "all";'),
            ('TOP_RECENTS, TOP_STORE,\n            TOP_BLUETOOTH));',
             'TOP_RECENTS, TOP_STORE,\n            TOP_BLUETOOTH, TOP_ALL_APPS));'),
            ('            case TOP_RECENTS: return action(RECENTS, TOP_RECENTS, Ui.tr("Recent Apps"), "recents");',
             '            case TOP_RECENTS: return action(RECENTS, TOP_RECENTS, Ui.tr("Recent Apps"), "recents");\n'
             '            case TOP_ALL_APPS: return shortcut(ALL_APPS, TOP_ALL_APPS, Ui.tr("All Apps"), "apps");'),
        ):
            assert t.count(before) == 1, "Upstream HomeApps top buttons anchor changed"
            t = t.replace(before, after, 1)
    if p.name=="HomeView.java":
        # Expose the existing native shelf brand treatments without copying a second table.
        anchor="    private static final Map<String, int[]> TILE_STYLE = new HashMap<>();"
        assert anchor in t
        t=t.replace(anchor,anchor+"\n    static int[] cajuzTileStyle(String key) { return TILE_STYLE.get(key); }",1)
    if p.name=="Recent.java":
        # Cajuz records recents independently of the shelf order: the shelf keeps
        # "My order" unless the user picks "Last opened first", but the Recents
        # folder in the drawer needs every app opened from Cajuz. The file, the
        # 40-entry cap, the move-to-top dedup and the whole-file rewrite stay
        # exactly as upstream; only the recording gate is lifted.
        anchor="    /** The app was just opened (saved in the background, only while the shelf follows it). */"
        assert anchor in t, "Recent.note doc anchor changed"
        t=t.replace(anchor,"    /** The app was just opened (saved in the background). Cajuz records every opening; the shelf still follows it only while shelfRecent is on. */",1)
        anchor='        if (pkg == null || pkg.isEmpty() || !Prefs.shelfRecent()) return;'
        assert anchor in t, "Recent.note anchor changed"
        t=t.replace(anchor,'        if (pkg == null || pkg.isEmpty()) return;',1)
        # Read path for the Recents folder: the recorded packages, newest first.
        anchor='    /** "My order" again: nothing is kept. */'
        assert anchor in t, "Recent.keys insertion anchor changed"
        t=t.replace(anchor,'''    /** Cajuz: the recorded packages, newest first (a copy; empty before the first opening). */
    static List<String> keys(Context c) {
        synchronized (Recent.class) {
            fresh(c.getApplicationContext());
            return new ArrayList<>(keys);
        }
    }

'''+anchor,1)
    if p.name=="Backup.java":
        # Share the original allowlisted snapshot builder with the complete Cajuz backup.
        start=t.index("            JSONObject settings = new JSONObject();")
        end=t.index("            File tmp = new File(f.getParentFile(), FILE + \".tmp\");",start)
        snapshot=t[start:end]
        t=t[:start]+"            JSONObject out = snapshot(c);\n"+t[end:]
        anchor="    private static void fromBuild(JSONObject settings) throws JSONException {"
        assert anchor in t
        t=t.replace(anchor,"    static JSONObject snapshot(Context c) throws JSONException {\n"+snapshot+"            return out;\n    }\n\n"+anchor,1)
        t=t.replace("return settings.length() + remote.length();","return out.getJSONObject(\"settings\").length()+ (out.optJSONObject(\"remoteKeys\")==null?0:out.getJSONObject(\"remoteKeys\").length());",1)
    if p.name=="SettingsActivity.java":
        # Unlink Recentes history from the display-only shelf ordering preference.
        anchor='if (recent && !Prefs.shelfRecent()) Recent.clear(c);'
        assert t.count(anchor)==1, "Shelf restore history hook changed"
        t=t.replace(anchor,'// Cajuz keeps Recentes when restoring shelf order.',1)
        anchor='if (!on) Recent.clear(getContext());'
        assert t.count(anchor)==1, "Shelf preference history hook changed"
        t=t.replace(anchor,'// Cajuz keeps Recentes when changing shelf order.',1)
        # Extend the original Canvas settings view, including keyboard and TalkBack paths.
        def native(a,b):
            global t
            assert a in t, "Native settings anchor changed: "+a[:90]
            t=t.replace(a,b,1)
        native("PICK_FROM = 9, WATCH_APPS = 10;", "PICK_FROM = 9, WATCH_APPS = 10, CAJUZ_IPTV = 11;")
        native("case MAIN: return 9;", "case MAIN: return 10;\n                case CAJUZ_IPTV: return 11;")
        native('Ui.tr("Sleep Timer"), Ui.tr("TV Settings")};','Ui.tr("Sleep Timer"), Ui.tr("TV Settings"), "Canais e listas"};')
        native('Ui.tr("Remote Buttons"), Ui.tr("Sleep Timer"), Ui.tr("TV Settings")};','Ui.tr("Remote Buttons"), Ui.tr("Sleep Timer"), Ui.tr("TV Settings"), "Canais e listas"};')
        native('String[] values = {working ? "" : mode, Ui.tr("Preview"), "", "", "", "", "", "", ""};','String[] values = {working ? "" : mode, Ui.tr("Preview"), "", "", "", "", "", "", "", ""};')
        native('if (screen == MAIN) {','if (screen == MAIN || screen == CAJUZ_IPTV) {')
        native('case HOME_CHOICE: {','case CAJUZ_IPTV: return iptvLabels()[row]+", "+iptvValues()[row];\n                case HOME_CHOICE: {')
        native('if (screen == MAIN) drawMain(c, seconds);','if (screen == CAJUZ_IPTV) drawIptv(c); else if (screen == MAIN) drawMain(c, seconds);')
        native('        private void drawMain(Canvas c, float seconds) {','''        private String[] iptvLabels() {
            return new String[]{"Listas","Visibilidade","Favoritos","Guia (EPG)","Som na Home","Trocar fonte ao falhar","Proporção da imagem","Atualização EPG","Configurar pelo celular","Backup IPTV","Sincronizar favoritos"};
        }

        private String[] iptvValues() {
            Context c=getContext();
            return new String[]{"","","","",CajuzPrefs.yes(c,"previewSound",false)?"Ligado":"Desligado",CajuzPrefs.failover(c)?"Ligado":"Desligado",CajuzPrefs.get(c,"resize","fit").equals("zoom")?"Zoom":CajuzPrefs.get(c,"resize","fit").equals("fill")?"Esticar":"Original",CajuzPrefs.get(c,"epgHours","6")+" h","","",""};
        }

        private void drawIptv(Canvas c) {
            String[] labels=iptvLabels(),values=iptvValues();
            c.drawText("Canais e listas",LIST_X*k+30*k,(MAIN_TOP-22)*k,header);
            for(int i=0;i<labels.length;i++){
                float y=(MAIN_TOP+i*(ROW_H+MAIN_GAP))*k;
                rowRect.set(LIST_X*k,y,LIST_R*k,y+ROW_H*k);
                float f=drawRowBackground(c,i);
                rowLabel.setColor(blend(0xF2FFFFFF,INK,f));
                float base=rowRect.centerY()+Ui.halfCap(rowLabel);
                c.drawText(labels[i],rowRect.left+30*k,base,rowLabel);
                float right=rowRect.right-30*k;
                if(values[i].isEmpty()){
                    float cw=Symbols.width(getContext(),"chevron_right",22*k);
                    Symbols.draw(getContext(),c,"chevron_right",right-cw/2,rowRect.centerY(),22*k,blend(0x66FFFFFF,0x991C1C1E,f));
                }else{
                    rowValue.setColor(blend(0xB3FFFFFF,0xB31C1C1E,f));
                    c.drawText(values[i],right,base,rowValue);
                }
            }
        }

        private void activateIptv(){
            Context c=getContext();
            if(focus==4)CajuzPrefs.set(c,"previewSound",!CajuzPrefs.yes(c,"previewSound",false));
            else if(focus==5)CajuzPrefs.set(c,"failover",!CajuzPrefs.failover(c));
            else if(focus==6){String v=CajuzPrefs.get(c,"resize","fit");CajuzPrefs.set(c,"resize",v.equals("fit")?"zoom":v.equals("zoom")?"fill":"fit");}
            else if(focus==7){String v=CajuzPrefs.get(c,"epgHours","6");CajuzPrefs.set(c,"epgHours",v.equals("3")?"6":v.equals("6")?"12":v.equals("12")?"24":"3");}
            else {
                if(focus==8){activity.openCajuzPhone();return;}
                if(focus==10){FavoriteSync.show(activity);return;}
                String[] tabs={"Listas","Visibilidade","Favoritos","GuiaConfig","","","","","","Backup"};
                activity.startActivity(new Intent(activity,MainActivity.class).putExtra("cajuz_tab",tabs[focus]).putExtra("from_settings",true));
            }
            invalidate();spoken.focusMoved();
        }

        private void drawMain(Canvas c, float seconds) {''')
        native('if (tellWhy()) return;\n            if (screen == HOME_CHOICE)', 'if (tellWhy()) return;\n            if (screen == CAJUZ_IPTV) {activateIptv();return;}\n            if (screen == HOME_CHOICE)')
        native('            } else if (focus == 7) {\n                pickScroll = 0;\n                screen = POWER;\n                focus = 0;\n            } else {','            } else if (focus == 7) {\n                pickScroll = 0;\n                screen = POWER;\n                focus = 0;\n            } else if (focus == 9) {\n                screen = CAJUZ_IPTV;focus = 0;pickScroll = 0;\n            } else {')
        native('screen == REMOTE_KEYS ? 6 : screen == POWER ? 7 : 0;', 'screen == REMOTE_KEYS ? 6 : screen == POWER ? 7 : screen == CAJUZ_IPTV ? 10 : 0;')
        native("    private SettingsView view;","    private SettingsView view;\n    private PhoneSetup cajuzPhone;\n    private void openCajuzPhone(){if(cajuzPhone!=null)cajuzPhone.close();cajuzPhone=new PhoneSetup(this);cajuzPhone.show();}")
        native("    @Override protected void onPause() {","    @Override protected void onPause() {\n        if(cajuzPhone!=null){cajuzPhone.close();cajuzPhone=null;}")
        # Open the existing shelf editor directly from the IPTV home.
        native("        setContentView(view);\n    }","        setContentView(view);\n        if (getIntent().getBooleanExtra(\"cajuz_shelf\",false)) view.openShelfEditor(false);\n    }")
        native("return i == 0 ? Capabilities.NEED_SWITCH : i == 1 ? Capabilities.NEED_SCREENSAVER","return i == 0 ? null : i == 1 ? Capabilities.NEED_SCREENSAVER")
        # The original comparison and recommendation status are not relevant to this fork.
        native('            y = drawComparison(c, y);\n            y = drawRecs(c, y + 26 * k);\n            drawNotices(c, y + 40 * k);','            drawNotices(c, y + 24 * k);')
        native('            } else if (focus == 0) {\n                if (busy()) return;\n                screen = HOME_CHOICE;\n                focus = freeActive() ? 0 : 1;\n                homeTaken = freeActive() && HomeMode.homeIsTheirs(getContext());','            } else if (focus == 0) {\n                if (busy()) return;\n                SafeLauncher.choose(activity);')
        native('return HomeMode.FREE.equals(state.optString("mode")) && !state.optBoolean("homeReverted");','return SafeLauncher.isDefault(activity);')
        # Keep the native settings engine, but hide rows for the content removed from Cajuz.
        # A common logical-index mapping must serve labels, values, focus, TalkBack and actions.
        native("private String[] settingLabels() {","private String[] rawSettingLabels() {")
        start=t.index("        private static int full(int shown) {")
        end=t.index("        /** \"7:00 PM\"",start)
        t=t[:start]+'''        private int rawCount(){return rawSettingLabels().length+(schedule()?0:2);}

        private boolean cajuzSettingVisible(int row){
            if(!schedule()&&(row==DARK_FROM_ROW||row==DARK_UNTIL_ROW))return false;
            if(row==0||row==2||row==DARK_FROM_ROW||row==DARK_UNTIL_ROW||row==CLOCK_ROW||
                row==SOUNDS_ROW||row==ANDROID_APPS_ROW||row==FOLDERS_ROW||row==BLUETOOTH_ROW||
                row==RECENTS_ROW||row==LIVE_BUTTON_ROW||row==BURN_IN_ROW)return true;
            return row==rawCount()-5||row==rawCount()-1;
        }

        private int full(int shown){
            if(shown<0)return -1;
            for(int row=0;row<rawCount();row++)if(cajuzSettingVisible(row)&&shown--==0)return row;
            return -1;
        }
        private int shownRow(int logical){
            if(logical<0||!cajuzSettingVisible(logical))return -1;
            int shown=0;for(int row=0;row<logical;row++)if(cajuzSettingVisible(row))shown++;
            return shown;
        }
        private String[] shown(String[] all){
            List<String> out=new ArrayList<>();
            for(int row=0;row<all.length;row++)if(cajuzSettingVisible(row))out.add(all[row]);
            return out.toArray(new String[0]);
        }
        private String[] settingLabels(){
            String[] raw=rawSettingLabels();
            String[] logical=new String[rawCount()];
            for(int i=0;i<raw.length;i++)logical[schedule()||i<DARK_FROM_ROW?i:i+2]=raw[i];
            logical[logical.length-5]="Backup e restauração";
            return shown(logical);
        }

'''+t[end:]
        native("String[] v = new String[settingLabels().length + (schedule() ? 0 : 2)];","String[] v = new String[rawCount()];")
        native("for (int i = COIN_ROWS; i < full(smallClockRow()); i++)","for (int i = COIN_ROWS; i < v.length-6; i++)")
        native("v[full(smallClockRow())] = onOff(Prefs.cornerClock());","v[v.length-6] = onOff(Prefs.cornerClock());")
        native('v[full(exportRow())] = "›";','v[v.length-5] = "›";')
        native('v[full(importRow())] = "›";','v[v.length-4] = "›";')
        native("return updatesRow() - 2;","return -1;")
        native("return updatesRow() - 4;","return shownRow(rawCount()-5);")
        native("return updatesRow() - 3;","return -1;")
        native("return updatesRow() - 1;","return -1;")
        native("return exportRow() - 1;","return -1;")
        t=replace_method(t,"private void exportSettings() {",'''            activity.startActivity(new Intent(activity,MainActivity.class).putExtra("cajuz_tab","Backup").putExtra("from_settings",true));''')
        t=replace_method(t,"private void askImport() {",'''            exportSettings();''')
        t=t.replace("Backup IPTV","Backup e restauração")
        t=t.replace('Ui.tr("OK saves your choices to a file. No keys go in it.")','"Exportar ou restaurar o launcher e o IPTV."')
        # Never offer an upstream APK under this fork's update action.
        t=replace_method(t,"private void updateNow() {",'''            say("Atualize apenas com um APK assinado do Cajuz TV.");''')
        t=replace_method(t,"private String updatesValue() {",'''            return "APK Cajuz TV";''')
        t=t.replace('        Updates.schedule(this);','        // Cajuz release channel only; upstream automatic updater is not used. // Updates.schedule(this);',1)
        t=t.replace('"Free My TV"','"Cajuz TV"').replace('"Free My TV " +','"Cajuz TV " +')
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
# Android 14 requires a type even for the optional, user-visible sleep countdown overlay.
sleep=next(iter(s for s in app.findall("service") if s.get(a("name"))==".SleepOverlay"))
sleep.set(a("foregroundServiceType"),"specialUse")
ET.SubElement(sleep,"property",{
    a("name"):"android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE",
    a("value"):"Shows the user-enabled TV sleep countdown over the current app until the timer ends"
})
permission="android.permission.FOREGROUND_SERVICE_SPECIAL_USE"
assert not any(p.get(a("name"))==permission for p in m.findall("uses-permission")), "Upstream now declares the overlay permission"
m.insert(list(m).index(app),ET.Element("uses-permission",{a("name"):permission}))
# Allows invoking the system confirmation for a user-selected, non-system app; never silent deletion.
permission="android.permission.REQUEST_DELETE_PACKAGES"
if not any(p.get(a("name"))==permission for p in m.findall("uses-permission")):
    m.insert(list(m).index(app),ET.Element("uses-permission",{a("name"):permission}))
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
