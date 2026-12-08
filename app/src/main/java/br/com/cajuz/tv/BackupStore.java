package br.com.cajuz.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

final class BackupStore {
    static final int LIMIT=32*1024*1024;
    static final String[] PREFS={"cajuz_options","cajuz_sources","cajuz_playback","cajuz_epg",ChannelNumbers.PREFS,FavoriteOrder.PREFS};
    static final Set<String> BOOLS=new HashSet<>(Arrays.asList("homeFavorites","homeWatching","homeMovies","homeSeries","previewSound","failover"));
    static final Map<String,Set<String>> CHOICES=new HashMap<>();
    static {
        CHOICES.put("glassTheme",new HashSet<>(Arrays.asList("dark","light")));
        CHOICES.put("seriesSource",new HashSet<>(Arrays.asList("apps","ramys","all")));
        CHOICES.put("movieSource",new HashSet<>(Arrays.asList("apps","ramys","all")));
        CHOICES.put("startup",new HashSet<>(Arrays.asList("preview","fullscreen","idle")));
        CHOICES.put("menu",new HashSet<>(Arrays.asList("auto","expanded","compact")));
        CHOICES.put("accent",new HashSet<>(Arrays.asList("red","blue","green","purple")));
        CHOICES.put("resize",new HashSet<>(Arrays.asList("fit","zoom","fill")));
        CHOICES.put("epgHours",new HashSet<>(Arrays.asList("3","6","12","24")));
    }
    static final class Data {JSONObject library,preferences,nativeSettings;int countSources,countChannels;boolean nativeOnly;}
    static AtomicFile library(Context c){return new AtomicFile(new File(c.getFilesDir(),"library.json"));}
    static synchronized JSONObject getLibrary(Context c)throws Exception{
        boolean fresh=!library(c).getBaseFile().exists()
                &&!c.getSharedPreferences("cajuz_defaults",Context.MODE_PRIVATE).getBoolean("seeded",false);
        JSONObject raw=readLibrary(c);
        if(PlaylistDefaults.migrate(c,raw,fresh))writeLibrary(c,raw);
        return raw;
    }
    private static JSONObject readLibrary(Context c)throws Exception{
        AtomicFile f=library(c);if(!f.getBaseFile().exists())return new JSONObject().put("sources",new JSONArray()).put("hidden",new JSONArray()).put("favorites",new JSONArray()).put("hiddenGroups",new JSONArray()).put("hiddenCountries",new JSONArray()).put("shownChannels",new JSONArray());
        try(InputStream in=f.openRead()){return new JSONObject(new String(MainActivity.readBytes(in,LIMIT),StandardCharsets.UTF_8));}
    }
    static JSONObject preferences(Context c)throws Exception{
        JSONObject all=new JSONObject();
        for(String name:PREFS){JSONObject p=new JSONObject();for(Map.Entry<String,?> e:c.getSharedPreferences(name,Context.MODE_PRIVATE).getAll().entrySet())if(allowed(name,e.getKey(),e.getValue()))p.put(e.getKey(),e.getValue());all.put(name,p);}
        return all;
    }
    static boolean allowed(String name,String key,Object v){
        if(key==null||key.length()>8192)return false;
        if(name.equals("cajuz_options"))return BOOLS.contains(key)?v instanceof Boolean:CHOICES.containsKey(key)&&v instanceof String&&CHOICES.get(key).contains(v);
        if(!(v instanceof String)||((String)v).length()>8192)return false;
        if(name.equals(ChannelNumbers.PREFS))return ChannelNumbers.parse((String)v)>0;
        if(name.equals(FavoriteOrder.PREFS))return FavoriteOrder.rank((String)v)>=0;
        if(name.equals("cajuz_playback"))return key.equals("last_channel")||key.equals("last_identity");
        if(name.equals("cajuz_epg"))return key.startsWith("map:")||key.equals("url:shared-guide")&&PhoneSetup.validUrl((String)v);
        return name.equals("cajuz_sources")&&(key.startsWith("channel:")||key.contains("|"));
    }
    static void exportTo(Context c,OutputStream raw)throws Exception{
        JSONObject body=new JSONObject().put("format","cajuz-tv-backup").put("version",2).put("library",getLibrary(c)).put("preferences",preferences(c)).put("launcher",Backup.snapshot(c));
        byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);if(bytes.length>LIMIT)throw new IOException("Backup excede o limite");
        try(GZIPOutputStream out=new GZIPOutputStream(raw)){out.write(bytes);}
    }
    static Data read(InputStream raw)throws Exception{
        if(raw==null)throw new IOException("Arquivo vazio");
        try(InputStream in=MainActivity.gzip(raw)){return validate(new JSONObject(new String(MainActivity.readBytes(in,LIMIT),StandardCharsets.UTF_8)));}
    }
    static String string(JSONObject o,String key,int limit)throws Exception{Object v=o.get(key);if(!(v instanceof String)||((String)v).length()>limit)throw new IOException("Campo inválido");return (String)v;}
    static boolean optionalUrl(String s){return s.isEmpty()||PhoneSetup.validUrl(s);}
    static Data validate(JSONObject root)throws Exception{
        Data data=new Data();
        if(root.optInt("freemytv",0)==1){data.nativeSettings=validateNative(root);data.nativeOnly=true;return data;}
        int version=root.optInt("version",0);if(!"cajuz-tv-backup".equals(root.optString("format"))||(version!=1&&version!=2))throw new IOException("Formato não suportado");
        if(version==2)data.nativeSettings=validateNative(root.getJSONObject("launcher"));
        JSONObject lib=root.getJSONObject("library");JSONArray sources=lib.getJSONArray("sources");
        if(sources.length()>100)throw new IOException("Listas demais");Set<String> ids=new HashSet<>();
        for(int i=0;i<sources.length();i++){
            JSONObject s=sources.getJSONObject(i);String id=string(s,"id",100);
            if(!id.matches("[A-Za-z0-9_-]+")||!ids.add(id))throw new IOException("Identificador inválido");
            string(s,"name",4096);if(!optionalUrl(string(s,"url",4096))||!optionalUrl(string(s,"epg",4096))||!(s.get("enabled") instanceof Boolean))throw new IOException("Lista inválida");
            JSONArray cs=s.getJSONArray("channels");if(cs.length()>30000||data.countChannels+cs.length()>100000)throw new IOException("Canais demais");
            for(int j=0;j<cs.length();j++){JSONObject ch=cs.getJSONObject(j);string(ch,"name",4096);string(ch,"id",4096);string(ch,"group",4096);string(ch,"logo",8192);if(!PhoneSetup.validUrl(string(ch,"url",4096)))throw new IOException("Canal inválido");if(ch.has("country"))string(ch,"country",16);if(ch.has("number")&&(ch.optInt("number",-1)<0||ch.optInt("number",-1)>ChannelNumbers.MAX))throw new IOException("Número de canal inválido");}
            data.countChannels+=cs.length();
        }
        if(!lib.has("shownChannels"))lib.put("shownChannels",new JSONArray());
        for(String field:new String[]{"hidden","favorites","hiddenGroups","hiddenCountries","shownChannels"}){JSONArray a=lib.getJSONArray(field);if(a.length()>100000)throw new IOException("Regras demais");for(int j=0;j<a.length();j++)if(!(a.get(j) instanceof String)||a.getString(j).length()>8192)throw new IOException("Regra inválida");}
        JSONObject prefs=root.getJSONObject("preferences");
        for(String name:PREFS){JSONObject p=prefs.optJSONObject(name);if(p==null&&(name.equals(ChannelNumbers.PREFS)||name.equals(FavoriteOrder.PREFS))){p=new JSONObject();prefs.put(name,p);}if(p==null)throw new IOException("Preferências ausentes");if(p.length()>100000)throw new IOException("Preferências demais");Set<Integer> uniqueNumbers=new HashSet<>();Iterator<String> it=p.keys();while(it.hasNext()){String k=it.next();if(!allowed(name,k,p.get(k)))throw new IOException("Preferência inválida");if(name.equals(ChannelNumbers.PREFS)&&!uniqueNumbers.add(ChannelNumbers.parse(p.getString(k))))throw new IOException("Números de canais duplicados");}}
        data.library=lib;data.preferences=prefs;data.countSources=sources.length();return data;
    }
    static JSONObject validateNative(JSONObject raw)throws Exception{
        if(raw.optInt("freemytv",0)!=1||raw.optJSONObject("settings")==null||raw.toString().getBytes(StandardCharsets.UTF_8).length>64*1024)throw new IOException("Preferências nativas inválidas");
        if(raw.has("remoteKeys")&&raw.optJSONObject("remoteKeys")==null)throw new IOException("Controle remoto inválido");
        // Backup.apply uses the upstream BackupRules allowlist and its same-remote check.
        return raw;
    }
    private static void applyNative(Context c,JSONObject raw)throws Exception{
        if(raw==null)return;
        java.util.concurrent.FutureTask<Integer> task=new java.util.concurrent.FutureTask<>(()->{
            int count=Backup.apply(c,raw);
            if(count>=0){HomeData.get(c).settingsChanged();SleepOverlay.update(c);}
            return count;
        });
        if(android.os.Looper.myLooper()==android.os.Looper.getMainLooper())task.run();
        else if(!new android.os.Handler(android.os.Looper.getMainLooper()).post(task))throw new IOException("Não foi possível aplicar preferências");
        if(task.get()<0)throw new IOException("Falha na restauração do launcher");
    }
    static void writeLibrary(Context c,JSONObject lib)throws Exception{AtomicFile f=library(c);FileOutputStream out=f.startWrite();try{out.write(lib.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(out);}catch(Exception e){f.failWrite(out);throw e;}}
    static void writePrefs(Context c,JSONObject all)throws Exception{
        for(String name:PREFS){SharedPreferences p=c.getSharedPreferences(name,Context.MODE_PRIVATE);SharedPreferences.Editor e=p.edit().clear();JSONObject values=all.getJSONObject(name);Iterator<String> it=values.keys();while(it.hasNext()){String k=it.next();Object v=values.get(k);if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);else e.putString(k,(String)v);}if(!e.commit())throw new IOException("Falha ao salvar preferências");}
    }
    static synchronized void restore(Context c,Data data)throws Exception{
        JSONObject oldNative=data.nativeSettings==null?null:Backup.snapshot(c);
        if(data.nativeOnly){try{applyNative(c,data.nativeSettings);}catch(Exception e){try{applyNative(c,oldNative);}catch(Exception rollback){e.addSuppressed(rollback);}throw e;}return;}
        JSONObject previous=getLibrary(c), oldPrefs=preferences(c);SharedPreferences defaults=c.getSharedPreferences("cajuz_defaults",Context.MODE_PRIVATE);boolean seeded=defaults.getBoolean("seeded",false),ramysSeeded=defaults.getBoolean("ramysSeeded",false);
        try{PlaylistDefaults.migrate(c,data.library,false);writeLibrary(c,data.library);writePrefs(c,data.preferences);applyNative(c,data.nativeSettings);if(!c.getSharedPreferences("cajuz_defaults",Context.MODE_PRIVATE).edit().putBoolean("seeded",true).putBoolean("ramysSeeded",true).commit())throw new IOException("Falha ao salvar estado");}
        catch(Exception e){try{writeLibrary(c,previous);writePrefs(c,oldPrefs);applyNative(c,oldNative);defaults.edit().putBoolean("seeded",seeded).putBoolean("ramysSeeded",ramysSeeded).commit();}catch(Exception rollback){e.addSuppressed(rollback);}throw e;}
        EpgStore.invalidate();
        // Old guide caches may belong to different sources with reused IDs.
        File[] cached=c.getFilesDir().listFiles();if(cached!=null)for(File f:cached)if(f.isFile()&&f.getName().startsWith("epg-"))f.delete();
    }
}