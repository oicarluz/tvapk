package br.com.cajuz.tv;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.IOException;
import java.util.*;
import javax.crypto.SecretKey;

/** Debug instrumentation: two equal real NSD and socket peers on isolated Android TV. */
public final class FavoriteSyncLanProof extends Instrumentation {
    private static final String A=FavoriteSyncState.id("channel:BR:fixture-a.br");
    private static final String B=FavoriteSyncState.id("channel:BR:fixture-b.br");
    private static final UUID DA=new UUID(1,1), DB=new UUID(1,2);
    private static final class Store implements FavoriteSyncWire.Store {
        final FavoriteSyncState state=new FavoriteSyncState();
        public FavoriteSyncState snapshot()throws IOException{return FavoriteSyncState.decode(state.encode());}
        public void accept(FavoriteSyncState incoming){state.merge(incoming);}
    }
    private boolean catalogOnly;
    @Override public void onCreate(Bundle opts){
        super.onCreate(opts);catalogOnly=opts!=null&&"true".equals(opts.getString("catalogOnly"));start();
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            if(!catalogOnly)runProof();
            runPlaylistProof();
            result.putString("stream",(catalogOnly?"":"\nCAJUZ_NSD_SYNC_PASS: favorites exchanged and offline change converged.")
                +"\nCAJUZ_COMMERCIAL_CATALOG_PASS: fresh install, legacy migration and owner choices.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable e){
            result.putString("stream","\nCAJUZ_NSD_SYNC_FAIL: "+e.getMessage()+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private void runProof()throws Exception{
        Store one=new Store(),two=new Store();
        one.state.seed(Collections.singleton(A),DA);two.state.seed(Collections.singleton(B),DB);
        SecretKey key=FavoriteSyncState.key(FavoriteSyncState.newCode());
        String group="cajuz-fixture-"+UUID.randomUUID().toString().substring(0,8);
        try(FavoriteSyncLan left=new FavoriteSyncLan(getTargetContext(),group,key,one)){
            try(FavoriteSyncLan right=new FavoriteSyncLan(getTargetContext(),group,key,two)){
                await(()->one.state.chosen(B,false)&&two.state.chosen(A,false),"no LAN exchange within 42 seconds");
            }
            if(!one.state.edit(A,false,DA))throw new AssertionError("fixture edit");
            if(!two.state.chosen(A,false))throw new AssertionError("unexpected removal while disconnected");
            try(FavoriteSyncLan returnPeer=new FavoriteSyncLan(getTargetContext(),group,key,two)){
                await(()->!two.state.chosen(A,true),"offline removal did not arrive after reconnect");
                if(!one.state.chosen(B,false)||!two.state.chosen(B,false))throw new AssertionError("unrelated favorite lost");
            }
        }
    }
    private void runPlaylistProof() throws Exception {
        android.content.Context ctx=getTargetContext();
        org.json.JSONObject fresh=BackupStore.getLibrary(ctx);
        org.json.JSONArray installed=fresh.getJSONArray("sources");
        require(installed.length()==1,"expected one bundled source");
        org.json.JSONObject filtered=installed.getJSONObject(0);
        require(filtered.getString("name").equals(PlaylistDefaults.LABEL),"bundled source name");
        org.json.JSONArray bundled=filtered.getJSONArray("channels");
        Map<String,Integer> counts=new HashMap<>();
        Set<String> ids=new HashSet<>(),urls=new HashSet<>();
        for(int i=0;i<bundled.length();i++){
            org.json.JSONObject ch=bundled.getJSONObject(i);
            String country=ch.getString("country");
            counts.merge(country,1,Integer::sum);
            String url=ch.getString("url");
            require(url.startsWith("https://")&&urls.add(url)&&ids.add(ch.getString("id")),"invalid or duplicate channel");
        }
        require(counts.keySet().equals(new HashSet<>(Arrays.asList("AR","BR","MX"))),"wrong countries");
        require(counts.get("AR")<=5&&counts.get("MX")<=5&&counts.get("BR")>=10,"wrong country sizes");
        org.json.JSONObject keep=PlaylistDefaults.source("personal","Minha lista","https://example.org/private.m3u8",true,new org.json.JSONArray());
        org.json.JSONObject old=PlaylistDefaults.source("iptv-org-global","Renomeada","",true,new org.json.JSONArray());
        org.json.JSONObject br=PlaylistDefaults.source("iptv-org-br","Brasil","https://iptv-org.github.io/iptv/countries/br.m3u",false,new org.json.JSONArray());
        org.json.JSONObject ramys=PlaylistDefaults.source("ramys-CanaisBR02","Brasil 2026","https://raw.githubusercontent.com/Ramys/Iptv-Brasil-2026/master/CanaisBR02.m3u8",false,new org.json.JSONArray());
        org.json.JSONObject appended=bundled.getJSONObject(0);
        old.getJSONArray("channels").put(appended);
        String legacy="iptv-org-global|"+appended.getString("id");
        String identity=ChannelIdentity.key(LivePreview.decode(filtered,appended));
        org.json.JSONObject upgrade=new org.json.JSONObject()
            .put("sources",new org.json.JSONArray().put(old).put(br).put(keep).put(ramys))
            .put("favorites",new org.json.JSONArray().put(legacy))
            .put("hidden",new org.json.JSONArray().put(legacy))
            .put("shownChannels",new org.json.JSONArray().put(legacy));
        BackupStore.writeLibrary(ctx,upgrade);
        org.json.JSONObject live=BackupStore.getLibrary(ctx);
        org.json.JSONArray sources=live.getJSONArray("sources");
        require(sources.length()==2,"obsolete sources were not removed");
        require(sources.getJSONObject(0).optBoolean("enabled",false),"catalog must replace active source");
        require(sources.getJSONObject(0).getJSONArray("channels").toString().equals(bundled.toString()),"bundled channels not installed");
        require(sources.getJSONObject(1).toString().equals(keep.toString()),"user list changed");
        for(String key:Arrays.asList("favorites","hidden","shownChannels"))
            require(Visibility.readSet(live,key).contains(identity),key+" did not transfer");
        require(!PlaylistDefaults.needsMigration(live,false),"migration repeats");
        old.put("enabled",false);
        org.json.JSONObject disabled=new org.json.JSONObject().put("sources",new org.json.JSONArray().put(old).put(br).put(ramys));
        require(PlaylistDefaults.migrate(ctx,disabled,false),"disabled migration missing");
        require(!disabled.getJSONArray("sources").getJSONObject(0).optBoolean("enabled",true),"remember disabled setting");
        org.json.JSONObject empty=new org.json.JSONObject().put("sources",new org.json.JSONArray());
        require(!PlaylistDefaults.migrate(ctx,empty,false),"re-created removed default");
        org.json.JSONObject mixed=new org.json.JSONObject().put("sources",new org.json.JSONArray().put(old).put(filtered));
        require(PlaylistDefaults.migrate(ctx,mixed,false)&&mixed.getJSONArray("sources").length()==1,"existing curated list duplicated");
        BackupStore.writeLibrary(ctx,fresh);
    }
    private static void require(boolean condition,String why){if(!condition)throw new AssertionError(why);}
    private static void await(java.util.function.BooleanSupplier condition,String failure){
        long end=SystemClock.elapsedRealtime()+42000;
        while(SystemClock.elapsedRealtime()<end){
            if(condition.getAsBoolean())return;
            SystemClock.sleep(200);
        }
        throw new AssertionError(failure);
    }
}
