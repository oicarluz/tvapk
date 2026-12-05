package br.com.cajuz.tv;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import java.util.function.Function;

/** Rank by logical channel identity, retaining ranks of hidden/temporarily unavailable favorites. */
final class FavoriteOrder {
    static final String PREFS="cajuz_favorite_order";
    static int rank(String value){try{int n=Integer.parseInt(value);return n>=0&&n<1000000?n:-1;}catch(Exception e){return -1;}}
    static <T> List<T> ordered(List<T> input,Map<String,String> ranks,Function<T,String> key){
        List<T> out=new ArrayList<>(input);
        // Stable sort keeps source order for newly added favorites.
        out.sort(Comparator.comparingInt(c->{int n=rank(ranks.get(key.apply(c)));return n<0?Integer.MAX_VALUE:n;}));
        return out;
    }
    static List<String> move(List<String> visible,String key,int direction){
        List<String> out=new ArrayList<>(visible);int i=out.indexOf(key);
        if(i<0)return out;int j=Math.max(0,Math.min(out.size()-1,i+direction));Collections.swap(out,i,j);return out;
    }
    static Map<String,String> ranksAfterMove(Map<String,String> previous,List<String> visible,List<String> ordered){
        // Merge visible order into the existing sequence; hidden items retain their relative slots.
        List<String> known=ordered(new ArrayList<>(previous.keySet()),previous,k->k);
        Set<String> subset=new HashSet<>(visible);
        for(String k:visible)if(!known.contains(k))known.add(k);
        Iterator<String> replacement=ordered.iterator();
        List<String> merged=new ArrayList<>();for(String k:known){if(subset.contains(k)){if(replacement.hasNext())merged.add(replacement.next());}else merged.add(k);}
        while(replacement.hasNext())merged.add(replacement.next());
        Map<String,String> result=new LinkedHashMap<>();for(int i=0;i<merged.size();i++)result.put(merged.get(i),Integer.toString(i));return result;
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    private static Map<String,String> snapshot(Context c){Map<String,String> out=new LinkedHashMap<>();for(Map.Entry<String,?> e:prefs(c).getAll().entrySet())if(e.getValue() instanceof String)out.put(e.getKey(),(String)e.getValue());return out;}
    static List<MainActivity.Channel> sort(Context c,List<MainActivity.Channel> channels){return ordered(channels,snapshot(c),ChannelIdentity::key);}
    static synchronized boolean move(Context c,List<MainActivity.Channel> visible,String key,int direction){
        List<String> ids=new ArrayList<>();for(MainActivity.Channel ch:visible)ids.add(ChannelIdentity.key(ch));
        List<String> next=move(ids,key,direction);if(next.equals(ids))return true;
        SharedPreferences.Editor e=prefs(c).edit().clear();for(Map.Entry<String,String> v:ranksAfterMove(snapshot(c),ids,next).entrySet())e.putString(v.getKey(),v.getValue());return e.commit();
    }
}