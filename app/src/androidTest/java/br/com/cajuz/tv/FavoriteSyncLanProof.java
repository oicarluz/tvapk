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
    @Override public void onCreate(Bundle opts){super.onCreate(opts);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            runProof();
            runPlaylistProof();
            result.putString("stream","\nCAJUZ_NSD_SYNC_PASS: both favorites exchanged; offline removal converged after peer rejoined.\nCAJUZ_PLAYLIST_TRIM_PASS: asset, fresh install, source migration and favorite preservation.\n");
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
        require(installed.length()==3,"fresh source count");
        org.json.JSONObject filtered=installed.getJSONObject(0);
        require(filtered.getString("name").equals(PlaylistDefaults.LABEL),"bundled source name");
        require(filtered.getJSONArray("channels").length()==4477,"bundled signal count");
        org.json.JSONObject retired=PlaylistDefaults.source("iptv-org-global","Global",PlaylistDefaults.LEGACY_URL,true,
            new org.json.JSONArray().put(new org.json.JSONObject().put("id","").put("name","Fixture").put("group","Old")
                .put("url","https://example.org/fixture.m3u8")));
        org.json.JSONObject br1=PlaylistDefaults.source("keep-1","Brasil 1","https://example.org/br1.m3u8",true,new org.json.JSONArray());
        org.json.JSONObject br2=PlaylistDefaults.source("keep-2","Brasil 2","https://example.net/br2.m3u8",false,new org.json.JSONArray());
        String selected="iptv-org-global|name:fixture|old";
        MainActivity.Parsed sample=MainActivity.parse("#EXTM3U\n#EXTINF:-1 group-title=\"Brasil\",Fixture\nhttps://example.org/fixture.m3u8\n","iptv-org-global","");
        org.json.JSONObject copy=new org.json.JSONObject().put("sources",new org.json.JSONArray().put(retired).put(br1).put(br2))
          .put("favorites",new org.json.JSONArray().put(selected)).put("hidden",new org.json.JSONArray().put(selected));
        require(PlaylistDefaults.replace(copy,false,sample),"legacy to curated");
        org.json.JSONArray converted=copy.getJSONArray("sources");
        require(converted.length()==3&&converted.getJSONObject(1)==br1&&converted.getJSONObject(2)==br2,"Brazilian choices/order changed");
        require(Visibility.readSet(copy,"favorites").contains("iptv-org-global|name:fixture|brasil"),"favorite did not transfer");
        require(Visibility.readSet(copy,"hidden").contains("iptv-org-global|name:fixture|brasil"),"hidden did not transfer");
        require(!PlaylistDefaults.replace(copy,false,sample),"not idempotent");
        org.json.JSONObject priorImport=converted.getJSONObject(0);
        priorImport.put("id","already-imported").put("name","Minha lista");
        org.json.JSONObject duplicate=new org.json.JSONObject().put("sources",new org.json.JSONArray().put(retired).put(br1).put(br2).put(priorImport));
        require(PlaylistDefaults.replace(duplicate,false,sample),"no cleanup for preimport");
        require(duplicate.getJSONArray("sources").length()==3&&duplicate.getJSONArray("sources").getJSONObject(2)==priorImport,
          "a preimported playlist was duplicated or silently replaced");
        org.json.JSONObject upgrade=new org.json.JSONObject().put("sources",new org.json.JSONArray().put(retired).put(br1).put(br2))
          .put("favorites",new org.json.JSONArray().put(selected));
        BackupStore.writeLibrary(ctx,upgrade);
        org.json.JSONObject live=BackupStore.getLibrary(ctx);
        require(live.getJSONArray("sources").getJSONObject(0).getJSONArray("channels").length()==4477,"asset was not installed for upgrade");
        require(BackupStore.getLibrary(ctx).getJSONArray("sources").length()==3,"migration was not persisted");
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
