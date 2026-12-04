package br.com.cajuz.tv;
import java.util.*;
import org.json.*;
final class Visibility {
  private static final Set<String> ISO=new HashSet<>(Arrays.asList(Locale.getISOCountries()));
  static String country(String explicit,String id){
    String v=explicit==null?"":explicit.trim().toUpperCase(Locale.ROOT);
    if(ISO.contains(v))return v;
    if(id!=null){int p=id.lastIndexOf('.');if(p>=0&&p+3==id.length()){v=id.substring(p+1).toUpperCase(Locale.ROOT);if(ISO.contains(v))return v;}}
    return "";
  }
  static String group(MainActivity.Channel c){return c.group.trim().isEmpty()?"Outros canais":c.group.trim();}
  static boolean rule(MainActivity.Channel c,Set<String> groups,Set<String> countries){return groups.contains(group(c))||(!c.country.isEmpty()&&countries.contains(c.country));}
  static boolean hidden(MainActivity.Channel c,Set<String> individual,Set<String> groups,Set<String> countries){return individual.contains(ChannelIdentity.key(c))||individual.contains(c.key())||individual.contains(c.stableKey())||rule(c,groups,countries);}
  static Set<String> readSet(JSONObject root,String key){Set<String> out=new HashSet<>();JSONArray a=root.optJSONArray(key);if(a!=null)for(int i=0;i<a.length();i++){String s=a.optString(i);if(!s.isEmpty())out.add(s);}return out;}
}