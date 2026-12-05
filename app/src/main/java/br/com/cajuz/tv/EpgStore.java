package br.com.cajuz.tv;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;

final class EpgStore {
  static final String SHARED="shared-guide";
  static final String BR="brazil-guide";
  static final String BR_URL="https://epg.pw/xmltv/epg_BR.xml.gz";
  private static final Map<String,Cached> index=new LinkedHashMap<>(4,.75f,true);
  private static final Map<String,Long> attempts=new HashMap<>();
  private static final class Cached{final long stamp;final Map<String,ArrayList<MainActivity.Programme>> data;Cached(long s,Map<String,ArrayList<MainActivity.Programme>> d){stamp=s;data=d;}}
  static final long TTL=6*3600000L;
  static String url(Context c,String id){return c.getSharedPreferences("cajuz_epg",Context.MODE_PRIVATE).getString("url:"+id,"");}
  static void setUrl(Context c,String id,String url){c.getSharedPreferences("cajuz_epg",Context.MODE_PRIVATE).edit().putString("url:"+id,url).apply();}
  static String mapped(Context c,MainActivity.Channel ch){return c.getSharedPreferences("cajuz_epg",Context.MODE_PRIVATE).getString("map:"+ChannelIdentity.key(ch),ch.id);}
  static void map(Context c,MainActivity.Channel ch,String id){android.content.SharedPreferences.Editor e=c.getSharedPreferences("cajuz_epg",Context.MODE_PRIVATE).edit();if(id.isEmpty())e.remove("map:"+ChannelIdentity.key(ch));else e.putString("map:"+ChannelIdentity.key(ch),id);e.apply();}
  static File file(Context c,String id){return new File(c.getFilesDir(),"epg-"+id);}
  static boolean stale(Context c,String id){File f=file(c,id);return !f.isFile()||System.currentTimeMillis()-f.lastModified()>CajuzPrefs.epgInterval(c);}
  static synchronized Map<String,ArrayList<MainActivity.Programme>> read(Context c,String id){
    File f=file(c,id);long stamp=f.lastModified();String key=f.getAbsolutePath();Cached hit=index.get(key);
    if(hit!=null&&hit.stamp==stamp&&stamp>0)return hit.data;
    try(InputStream in=new AtomicFile(f).openRead()){Map<String,ArrayList<MainActivity.Programme>> data=MainActivity.parseEpg(in,id);cache(f,data);return data;}catch(Exception e){index.remove(key);return Collections.emptyMap();}
  }
  private static void cache(File f,Map<String,ArrayList<MainActivity.Programme>> data){index.put(f.getAbsolutePath(),new Cached(f.lastModified(),data));while(index.size()>3)index.remove(index.keySet().iterator().next());}
  static synchronized void invalidate(){index.clear();attempts.clear();}
  private static boolean useful(List<MainActivity.Programme> ps){if(ps==null)return false;long now=System.currentTimeMillis();for(MainActivity.Programme p:ps)if(p.end>now&&p.start<now+86400000L)return true;return false;}
  private static void refresh(Context c,String id,String address){
    if(!MainActivity.http(address)||!stale(c,id))return;
    synchronized(EpgStore.class){long now=System.currentTimeMillis(),last=attempts.getOrDefault(id,0L);if(now-last<15*60000L)return;attempts.put(id,now);}
    try{
      java.net.URLConnection conn=new java.net.URL(address).openConnection();conn.setConnectTimeout(7000);conn.setReadTimeout(12000);
      try(InputStream in=conn.getInputStream()){replace(c,id,in);}
    }catch(Exception ignored){}
  }
  static void refreshForChannel(Context c,MainActivity.Channel ch){
    String sourceUrl="";
    try{org.json.JSONArray arr=new org.json.JSONObject(new String(new AtomicFile(new File(c.getFilesDir(),"library.json")).readFully(),java.nio.charset.StandardCharsets.UTF_8)).getJSONArray("sources");for(int i=0;i<arr.length();i++){org.json.JSONObject s=arr.getJSONObject(i);if(ch.source.equals(s.optString("id"))&&s.optBoolean("enabled",true)){sourceUrl=s.optString("epg");break;}}}catch(Exception ignored){}
    refresh(c,ch.source,sourceUrl);
    String id=mapped(c,ch);if(useful(read(c,ch.source).get(ch.source+"|"+id)))return;
    refresh(c,SHARED,url(c,SHARED));if(useful(read(c,SHARED).get(SHARED+"|"+id)))return;
    if("br".equalsIgnoreCase(ch.country)||id.toLowerCase(Locale.ROOT).endsWith(".br"))refresh(c,BR,BR_URL);
  }
  static synchronized Map<String,ArrayList<MainActivity.Programme>> replace(Context c,String id,InputStream raw)throws Exception{
    if(raw==null)throw new IOException("Sem arquivo");
    File temp=File.createTempFile("xmltv-",".tmp",c.getCacheDir());
    try{
      try(InputStream in=MainActivity.gzip(raw);OutputStream out=new BufferedOutputStream(new FileOutputStream(temp))){byte[] b=new byte[32768];long total=0;int n;while((n=in.read(b))!=-1){total+=n;if(total>100L*1024*1024)throw new IOException("Guia excede o limite");out.write(b,0,n);}}
      Map<String,ArrayList<MainActivity.Programme>> parsed;try(InputStream in=new BufferedInputStream(new FileInputStream(temp))){parsed=MainActivity.parseEpg(in,id);}
      if(parsed.isEmpty())throw new IOException("Guia sem programação válida");
      AtomicFile atomic=new AtomicFile(file(c,id));FileOutputStream out=atomic.startWrite();try(InputStream in=new FileInputStream(temp)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);atomic.finishWrite(out);}catch(Exception e){atomic.failWrite(out);throw e;}
      cache(file(c,id),parsed);return parsed;
    }finally{temp.delete();}
  }
  static List<MainActivity.Programme> schedule(Context c,MainActivity.Channel ch){
    String id=mapped(c,ch);if(id==null||id.isEmpty())return Collections.emptyList();
    List<MainActivity.Programme> local=read(c,ch.source).get(ch.source+"|"+id);if(useful(local))return local;
    List<MainActivity.Programme> shared=read(c,SHARED).get(SHARED+"|"+id);if(useful(shared))return shared;
    if("br".equalsIgnoreCase(ch.country)||id.toLowerCase(Locale.ROOT).endsWith(".br")){List<MainActivity.Programme> br=read(c,BR).get(BR+"|"+id);if(useful(br))return br;}
    return Collections.emptyList();
  }
}