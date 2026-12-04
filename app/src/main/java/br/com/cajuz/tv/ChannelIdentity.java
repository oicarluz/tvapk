package br.com.cajuz.tv;
import android.content.Context;
import java.util.*;
import java.util.regex.*;
final class ChannelIdentity {
  private static final Pattern UHD=Pattern.compile("(^|[^A-Z0-9])(4K|UHD|2160P)([^A-Z0-9]|$)"), FHD=Pattern.compile("(^|[^A-Z0-9])(FHD|1080P|1080I)([^A-Z0-9]|$)"), HD=Pattern.compile("(^|[^A-Z0-9])(HD|720P)([^A-Z0-9]|$)"), SD=Pattern.compile("(^|[^A-Z0-9])(SD|480P|576P)([^A-Z0-9]|$)");
  static String key(MainActivity.Channel c){
    String id=c.id.trim().toLowerCase(Locale.ROOT);
    if(id.isEmpty())return c.stableKey();
    // Only identifiers with a country suffix or explicit country are trusted across providers.
    // Never merge channels by display name alone (regional feeds may share names).
    String country=Visibility.country(c.country,id);
    return country.isEmpty()?c.stableKey():"channel:"+country+":"+id;
  }
  static int quality(MainActivity.Channel c){
    String n=c.name.toUpperCase(Locale.ROOT);
    if(UHD.matcher(n).find())return 4;
    if(FHD.matcher(n).find())return 3;
    if(HD.matcher(n).find())return 2;
    if(SD.matcher(n).find())return 1;
    return 0;
  }
  static String qualityLabel(MainActivity.Channel c){switch(quality(c)){case 4:return "4K declarado";case 3:return "Full HD declarado";case 2:return "HD declarado";case 1:return "SD declarado";default:return "Qualidade não informada";}}
  static String sourceKey(MainActivity.Channel c){return c.source+"|"+quality(c);}
  static void prefer(Context ctx,MainActivity.Channel c,MainActivity.Channel choice){android.content.SharedPreferences.Editor e=ctx.getSharedPreferences("cajuz_sources",Context.MODE_PRIVATE).edit();if(choice==null)e.remove(key(c));else e.putString(key(c),sourceKey(choice));e.apply();}
  static ArrayList<MainActivity.Channel> order(Context ctx,List<MainActivity.Channel> input){
    ArrayList<MainActivity.Channel> out=new ArrayList<>(input);
    if(out.isEmpty())return out;String preferred=ctx.getSharedPreferences("cajuz_sources",Context.MODE_PRIVATE).getString(key(out.get(0)),"");
    out.sort((a,b)->{int p=Boolean.compare(sourceKey(b).equals(preferred),sourceKey(a).equals(preferred));return p!=0?p:Integer.compare(quality(b),quality(a));});HashSet<String> seen=new HashSet<>();out.removeIf(c->!seen.add(c.url));return out;
  }
  static List<MainActivity.Channel> collapse(Context ctx,List<MainActivity.Channel> input){LinkedHashMap<String,ArrayList<MainActivity.Channel>> groups=new LinkedHashMap<>();for(MainActivity.Channel c:input)groups.computeIfAbsent(key(c),k->new ArrayList<>()).add(c);ArrayList<MainActivity.Channel> result=new ArrayList<>();for(ArrayList<MainActivity.Channel> v:groups.values()){ArrayList<MainActivity.Channel> ordered=order(ctx,v);if(!ordered.isEmpty())result.add(ordered.get(0));}return result;}
}