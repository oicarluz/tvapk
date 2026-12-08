package br.com.cajuz.tv;

import android.content.Context;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/** Replaces the stock Global playlist, not the user's other sources. */
final class PlaylistDefaults {
    static final String LEGACY_URL="https://iptv-org.github.io/iptv/index.m3u";
    static final String LABEL="CAJUZ · Português, Espanhol e EUA";
    static final String DEFAULT_ID="iptv-org-global"; // Retain existing references on upgrades.
    static final String ASSET="cajuz-tv-recorte.m3u.gz.b64";
    private static boolean legacy(JSONObject source) {
        try {
            java.net.URI u=java.net.URI.create(source.optString("url").trim());
            return "iptv-org.github.io".equalsIgnoreCase(u.getHost()) &&
                "/iptv/index.m3u".equalsIgnoreCase(u.getPath()) &&
                ("https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme()));
        } catch(IllegalArgumentException e){return false;}
    }
    static boolean needsMigration(JSONObject library, boolean fresh) {
        JSONArray all=library.optJSONArray("sources");
        if(all==null)return false;
        if(fresh&&all.length()==0)return true;
        for(int i=0;i<all.length();i++){JSONObject s=all.optJSONObject(i);if(s!=null&&legacy(s))return true;}
        return false;
    }
    static boolean migrate(Context c,JSONObject library,boolean fresh)throws Exception {
        if(!needsMigration(library,fresh))return false;
        MainActivity.Parsed parsed;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new GZIPInputStream(
                Base64.getMimeDecoder().wrap(c.getAssets().open(ASSET))),StandardCharsets.UTF_8),32768)){
            parsed=MainActivity.parseReader(r,DEFAULT_ID,"");
        }
        return replace(library,fresh,parsed);
    }
    static JSONObject source(String id,String name,String url,boolean enabled,JSONArray entries)throws Exception{
        return new JSONObject().put("id",id).put("name",name).put("url",url).put("epg","")
                .put("enabled",enabled).put("channels",entries);
    }
    // Same entries, in the same order, as an imported copy. Do not rely on a user-editable name.
    private static boolean sameEntries(JSONObject s, MainActivity.Parsed parsed) {
        JSONArray a=s.optJSONArray("channels");
        if(a==null||a.length()!=parsed.channels.size())return false;
        for(int i=0;i<a.length();i++){
            JSONObject x=a.optJSONObject(i);MainActivity.Channel p=parsed.channels.get(i);
            if(x==null || !p.url.equals(x.optString("url")) || !p.id.equals(x.optString("id"))
                    || !p.group.equals(x.optString("group")))return false;
        }
        return true;
    }
    static boolean replace(JSONObject library,boolean fresh,MainActivity.Parsed parsed)throws Exception {
        if(!needsMigration(library,fresh))return false;
        if(parsed.channels.isEmpty())throw new IOException("Lista Cajuz vazia");
        JSONArray old=library.getJSONArray("sources");
        JSONObject imported=null;
        boolean enabled=old.length()==0;
        String replacementId=DEFAULT_ID;
        Set<String> occupied=new HashSet<>();
        for(int i=0;i<old.length();i++){
            JSONObject s=old.getJSONObject(i);
            if(legacy(s)){
                enabled|=s.optBoolean("enabled",true);
                if(DEFAULT_ID.equals(s.optString("id"))) replacementId=DEFAULT_ID;
            }else{
                occupied.add(s.optString("id"));
                if(imported==null&&sameEntries(s,parsed)) imported=s;
            }
        }
        if(occupied.contains(replacementId))replacementId="cajuz-pt-es-us";
        JSONArray entries=new JSONArray();
        JSONObject replacement;
        if(imported!=null){
            replacement=imported;
        }else{
            for(MainActivity.Channel ch:parsed.channels){
                entries.put(new JSONObject().put("name",ch.name).put("id",ch.id)
                    .put("group",ch.group).put("logo",ch.logo).put("url",ch.url)
                    .put("country",ch.country).put("number",ch.number));
            }
            replacement=source(replacementId,LABEL,"",enabled,entries);
        }
        if(old.length()!=0)preserveMatchingChoices(library,old,replacement);
        JSONArray next=new JSONArray();
        boolean inserted=false;
        for(int i=0;i<old.length();i++){
            JSONObject s=old.getJSONObject(i);
            if(legacy(s)){
                if(!inserted&&imported==null){next.put(replacement);inserted=true;}
            }else next.put(s);
        }
        if(old.length()==0){
            next.put(replacement);
            next.put(source("iptv-org-br","IPTV-ORG Brasil","https://iptv-org.github.io/iptv/countries/br.m3u",false,new JSONArray()));
            next.put(source("ramys-Canais","Canais · IPTV Brasil 2026","https://raw.githubusercontent.com/Ramys/Iptv-Brasil-2026/master/Canais.m3u8",false,new JSONArray()));
        }
        library.put("sources",next);
        return true;
    }
    private static String match(MainActivity.Channel c){
        return c.id.isEmpty()?"url:"+c.url:"id:"+c.id.toLowerCase(java.util.Locale.ROOT);
    }
    private static void preserveMatchingChoices(JSONObject root,JSONArray old,JSONObject replacement)throws Exception{
        String[] fields={"favorites","hidden","shownChannels"};
        Map<String,Set<String>> choices=new HashMap<>();
        boolean any=false;
        for(String key:fields){Set<String> s=Visibility.readSet(root,key);choices.put(key,s);any|=!s.isEmpty();}
        if(!any)return;
        Map<String,String> byIdentity=new HashMap<>();
        JSONArray newChannels=replacement.getJSONArray("channels");
        for(int k=0;k<newChannels.length();k++){
            MainActivity.Channel dst=LivePreview.decode(replacement,newChannels.getJSONObject(k));
            byIdentity.putIfAbsent(match(dst),ChannelIdentity.key(dst));
        }
        for(int i=0;i<old.length();i++){
            JSONObject s=old.getJSONObject(i);
            if(!legacy(s))continue;
            JSONArray channels=s.optJSONArray("channels");
            if(channels==null)continue;
            for(int k=0;k<channels.length();k++){
                MainActivity.Channel src=LivePreview.decode(s,channels.getJSONObject(k));String target=byIdentity.get(match(src));
                if(target==null)continue;
                for(String key:fields){
                    Set<String> values=choices.get(key);
                    if(values.contains(src.key())||values.contains(src.stableKey())||values.contains(ChannelIdentity.key(src)))values.add(target);
                }
            }
        }
        for(String key:fields)root.put(key,new JSONArray(choices.get(key)));
    }
}
