package br.com.cajuz.tv;
import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Small atomic library mutations performed on the Home channel reader, not the UI thread. */
final class HomeLibraryActions {
    private HomeLibraryActions(){}
    static boolean addFavorite(Context c,String key)throws Exception{return mutate(c,key,false,true);}
    static boolean change(Context c,String key,boolean hide)throws Exception{return mutate(c,key,hide,false);}
    private static boolean mutate(Context c,String key,boolean hide,boolean add)throws Exception{
        AtomicFile file=new AtomicFile(new File(c.getFilesDir(),"library.json"));
        JSONObject root=new JSONObject(new String(file.readFully(),StandardCharsets.UTF_8));
        JSONArray sources=root.getJSONArray("sources");
        Set<String> aliases=new HashSet<>();aliases.add(key);Set<String> syncedIds=new HashSet<>();
        boolean found=false;
        for(int i=0;i<sources.length();i++){JSONObject s=sources.getJSONObject(i);JSONArray cs=s.getJSONArray("channels");for(int j=0;j<cs.length();j++){MainActivity.Channel ch=LivePreview.decode(s,cs.getJSONObject(j));if(ChannelIdentity.key(ch).equals(key)){found=true;aliases.add(ch.key());aliases.add(ch.stableKey());if(!hide)syncedIds.add(FavoriteSync.syncId(ch));}}}
        if(!found)return false;
        if(hide){
            Set<String> hidden=Visibility.readSet(root,"hidden");hidden.add(key);root.put("hidden",new JSONArray(hidden));Set<String> shown=Visibility.readSet(root,"shownChannels");shown.remove(key);root.put("shownChannels",new JSONArray(shown));
        }else{
            Set<String> favorites=Visibility.readSet(root,"favorites");favorites.removeAll(aliases);if(add)favorites.add(key);root.put("favorites",new JSONArray(favorites));
        }
        BackupStore.writeLibrary(c,root);return hide||FavoriteSync.get(c).record(syncedIds,add);
    }
}
