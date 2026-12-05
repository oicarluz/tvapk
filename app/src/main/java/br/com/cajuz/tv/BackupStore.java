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
    static final class Data {JSONObject library,preferences;int countSources,countChannels;}
    static AtomicFile library(Context c){return new AtomicFile(new File(c.getFilesDir(),"library.json"));}
    static JSONObject getLibrary(Context c)throws Exception{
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
        JSONObject body=new JSONObject().put("format","cajuz-tv-backup").put("version",1).put("library",getLibrary(c)).put("preferences",preferences(c));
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
        if(!"cajuz-tv-backup".equals(root.getString("format"))||root.getInt("version")!=1)throw new IOException("Formato não suportado");
        Data data=new Data();JSONObject lib=root.getJSONObject("library");JSONArray sources=lib.getJSONArray("sources");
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
    static void writeLibrary(Context c,JSONObject lib)throws Exception{AtomicFile f=library(c);FileOutputStream out=f.startWrite();try{out.write(lib.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(out);}catch(Exception e){f.failWrite(out);throw e;}}
    static void writePrefs(Context c,JSONObject all)throws Exception{
        for(String name:PREFS){SharedPreferences p=c.getSharedPreferences(name,Context.MODE_PRIVATE);SharedPreferences.Editor e=p.edit().clear();JSONObject values=all.getJSONObject(name);Iterator<String> it=values.keys();while(it.hasNext()){String k=it.next();Object v=values.get(k);if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);else e.putString(k,(String)v);}if(!e.commit())throw new IOException("Falha ao salvar preferências");}
    }
    static synchronized void restore(Context c,Data data)throws Exception{
        JSONObject previous=getLibrary(c), oldPrefs=preferences(c);boolean seeded=c.getSharedPreferences("cajuz_defaults",Context.MODE_PRIVATE).getBoolean("seeded",false);
        try{writeLibrary(c,data.library);writePrefs(c,data.preferences);if(!c.getSharedPreferences("cajuz_defaults",Context.MODE_PRIVATE).edit().putBoolean("seeded",true).putBoolean("ramysSeeded",true).commit())throw new IOException("Falha ao salvar estado");}
        catch(Exception e){try{writeLibrary(c,previous);writePrefs(c,oldPrefs);c.getSharedPreferences("cajuz_defaults",Context.MODE_PRIVATE).edit().putBoolean("seeded",seeded).commit();}catch(Exception rollback){e.addSuppressed(rollback);}throw e;}
        EpgStore.invalidate();
        // Old guide caches may belong to different sources with reused IDs.
        File[] cached=c.getFilesDir().listFiles();if(cached!=null)for(File f:cached)if(f.isFile()&&f.getName().startsWith("epg-"))f.delete();
    }
}