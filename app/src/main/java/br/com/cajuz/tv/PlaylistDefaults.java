package br.com.cajuz.tv;

import android.content.Context;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Updates bundled lists without replacing sources the owner imported separately. */
final class PlaylistDefaults {
    static final String LABEL="CAJUZ · Brasil, Argentina e México";
    static final String DEFAULT_ID="cajuz-commercial-ar-br-mx-v1";
    static final String ASSET="cajuz-tv-comercial.m3u";

    private static boolean obsolete(JSONObject source) {
        String id=source.optString("id");
        String url=source.optString("url").trim();
        if(url.isEmpty())return "iptv-org-global".equals(id)||"cajuz-pt-es-us".equals(id);
        try{
            java.net.URI u=java.net.URI.create(url);
            String host=u.getHost(), path=u.getPath();
            if("iptv-org.github.io".equalsIgnoreCase(host)){
                if("/iptv/index.m3u".equalsIgnoreCase(path))return true;
                return "iptv-org-br".equals(id)&&"/iptv/countries/br.m3u".equalsIgnoreCase(path);
            }
            return id.matches("ramys-Canais(?:BR0[1-4])?")
                && "raw.githubusercontent.com".equalsIgnoreCase(host)
                && path!=null && path.equalsIgnoreCase("/Ramys/Iptv-Brasil-2026/master/"+id.substring(6)+".m3u8");
        }catch(IllegalArgumentException e){return false;}
    }
    static boolean needsMigration(JSONObject library,boolean fresh) {
        JSONArray all=library.optJSONArray("sources");
        if(all==null)return false;
        if(fresh&&all.length()==0)return true;
        for(int i=0;i<all.length();i++){
            JSONObject s=all.optJSONObject(i);
            if(s!=null&&obsolete(s))return true;
        }
        return false;
    }
    static boolean migrate(Context c,JSONObject library,boolean fresh)throws Exception {
        if(!needsMigration(library,fresh))return false;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(
                c.getAssets().open(ASSET),StandardCharsets.UTF_8),32768)){
            return replace(library,fresh,MainActivity.parseReader(r,DEFAULT_ID,""));
        }
    }
    static JSONObject source(String id,String name,String url,boolean enabled,JSONArray entries)throws Exception {
        return new JSONObject().put("id",id).put("name",name).put("url",url).put("epg","")
                .put("enabled",enabled).put("channels",entries);
    }
    private static boolean sameEntries(JSONObject source,MainActivity.Parsed parsed) {
        JSONArray entries=source.optJSONArray("channels");
        if(entries==null||entries.length()!=parsed.channels.size())return false;
        for(int i=0;i<entries.length();i++){
            JSONObject entry=entries.optJSONObject(i);
            MainActivity.Channel expected=parsed.channels.get(i);
            if(entry==null||!expected.id.equals(entry.optString("id"))
                    ||!expected.url.equals(entry.optString("url")))return false;
        }
        return true;
    }
    static boolean replace(JSONObject library,boolean fresh,MainActivity.Parsed parsed)throws Exception {
        if(!needsMigration(library,fresh))return false;
        if(parsed.channels.isEmpty())throw new IOException("Lista Cajuz vazia");
        JSONArray old=library.getJSONArray("sources");
        boolean enabled=old.length()==0;
        Set<String> occupied=new HashSet<>();
        JSONObject replacement=null;
        for(int i=0;i<old.length();i++){
            JSONObject s=old.getJSONObject(i);
            if(obsolete(s))enabled|=s.optBoolean("enabled",true);
            else {
                String id=s.optString("id");
                occupied.add(id);
                if(replacement==null&&id.startsWith(DEFAULT_ID)&&sameEntries(s,parsed))replacement=s;
            }
        }
        boolean inserted=replacement!=null;
        if(!inserted){
            String id=DEFAULT_ID;
            for(int n=2;occupied.contains(id);n++)id=DEFAULT_ID+"-"+n;
            JSONArray entries=new JSONArray();
            for(MainActivity.Channel ch:parsed.channels){
                entries.put(new JSONObject().put("name",ch.name).put("id",ch.id)
                    .put("group",ch.group).put("logo",ch.logo).put("url",ch.url)
                    .put("country",ch.country).put("number",ch.number));
            }
            replacement=source(id,LABEL,"",enabled,entries);
        }
        preserveMatchingChoices(library,old,replacement);
        JSONArray next=new JSONArray();
        for(int i=0;i<old.length();i++){
            JSONObject s=old.getJSONObject(i);
            if(!obsolete(s))next.put(s);
            else if(!inserted){next.put(replacement);inserted=true;}
        }
        if(!inserted)next.put(replacement);
        library.put("sources",next);
        return true;
    }
    private static String normalizedId(MainActivity.Channel c){return c.id.trim().toLowerCase(Locale.ROOT);}
    private static void preserveMatchingChoices(JSONObject root,JSONArray old,JSONObject replacement)throws Exception {
        String[] fields={"favorites","hidden","shownChannels"};
        Map<String,Set<String>> choices=new HashMap<>();
        boolean any=false;
        for(String key:fields){Set<String> set=Visibility.readSet(root,key);choices.put(key,set);any|=!set.isEmpty();}
        if(!any)return;
        Map<String,String> byId=new HashMap<>(),byUrl=new HashMap<>();
        JSONArray channels=replacement.getJSONArray("channels");
        for(int i=0;i<channels.length();i++){
            MainActivity.Channel dst=LivePreview.decode(replacement,channels.getJSONObject(i));
            String identity=ChannelIdentity.key(dst);
            if(!dst.id.isEmpty())byId.putIfAbsent(normalizedId(dst),identity);
            byUrl.putIfAbsent(dst.url,identity);
        }
        for(int i=0;i<old.length();i++){
            JSONObject s=old.getJSONObject(i);
            if(!obsolete(s))continue;
            JSONArray entries=s.optJSONArray("channels");
            if(entries==null)continue;
            for(int k=0;k<entries.length();k++){
                MainActivity.Channel src=LivePreview.decode(s,entries.getJSONObject(k));
                String target=byId.get(normalizedId(src));
                if(target==null)target=byUrl.get(src.url);
                if(target==null)continue;
                String key=src.key(), stable=src.stableKey(), identity=ChannelIdentity.key(src);
                for(String field:fields){
                    Set<String> values=choices.get(field);
                    if(values.contains(key)||values.contains(stable)||values.contains(identity))values.add(target);
                }
            }
        }
        for(String key:fields)root.put(key,new JSONArray(choices.get(key)));
    }
}
