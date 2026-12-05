package br.com.cajuz.tv;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;

/** Stable logical channel numbers, independent of visibility, source order and quality. */
final class ChannelNumbers {
    static final String PREFS="cajuz_channel_numbers";
    static final int MAX=999999;
    static int parse(String s){try{if(s==null||!s.trim().matches("[0-9]{1,6}"))return 0;int n=Integer.parseInt(s.trim());return n>0&&n<=MAX?n:0;}catch(Exception e){return 0;}}
    static Map<String,String> assign(Map<String,String> existing,Map<String,Integer> requested){
        LinkedHashMap<String,String> out=new LinkedHashMap<>();
        HashSet<Integer> used=new HashSet<>();
        ArrayList<String> old=new ArrayList<>(existing.keySet());Collections.sort(old);
        for(String k:old){int n=parse(existing.get(k));if(n>0&&used.add(n))out.put(k,Integer.toString(n));}
        for(Map.Entry<String,Integer> e:requested.entrySet()){int n=e.getValue();if(!out.containsKey(e.getKey())&&n>0&&n<=MAX&&used.add(n))out.put(e.getKey(),Integer.toString(n));}
        int next=1;
        for(String k:requested.keySet()){if(out.containsKey(k))continue;while(used.contains(next)&&next<=MAX)next++;if(next>MAX)break;out.put(k,Integer.toString(next));used.add(next++);}
        return out;
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    private static Map<String,String> snapshot(Context c){Map<String,String> out=new HashMap<>();for(Map.Entry<String,?> e:prefs(c).getAll().entrySet())if(e.getValue() instanceof String)out.put(e.getKey(),(String)e.getValue());return out;}
    static synchronized void ensure(Context c,List<MainActivity.Channel> channels){
        Map<String,Integer> requested=new LinkedHashMap<>();for(MainActivity.Channel ch:channels){String k=ChannelIdentity.key(ch);requested.merge(k,ch.number,(a,b)->a>0?a:b);}
        Map<String,String> old=snapshot(c), next=assign(old,requested);
        if(next.equals(old))return;
        SharedPreferences.Editor e=prefs(c).edit();for(String key:old.keySet())if(!next.containsKey(key))e.remove(key);for(Map.Entry<String,String> v:next.entrySet())if(!v.getValue().equals(old.get(v.getKey())))e.putString(v.getKey(),v.getValue());e.apply();
    }
    static int number(Context c,MainActivity.Channel ch){return ch==null?0:parse(prefs(c).getString(ChannelIdentity.key(ch),""));}
    static synchronized boolean set(Context c,MainActivity.Channel ch,int n){
        if(n<=0||n>MAX)return false;String key=ChannelIdentity.key(ch);
        for(Map.Entry<String,String> e:snapshot(c).entrySet())if(!key.equals(e.getKey())&&parse(e.getValue())==n)return false;
        return prefs(c).edit().putString(key,Integer.toString(n)).commit();
    }
}