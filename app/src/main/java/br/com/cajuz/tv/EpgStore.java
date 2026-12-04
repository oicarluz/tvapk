package br.com.cajuz.tv;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;

final class EpgStore {
  static final String SHARED="shared-guide";
  static final long TTL=6*3600000L;
  static String url(Context c,String id){return c.getSharedPreferences("cajuz_epg",Context.MODE_PRIVATE).getString("url:"+id,"");}
  static void setUrl(Context c,String id,String url){c.getSharedPreferences("cajuz_epg",Context.MODE_PRIVATE).edit().putString("url:"+id,url).apply();}
  static String mapped(Context c,MainActivity.Channel ch){return c.getSharedPreferences("cajuz_epg",Context.MODE_PRIVATE).getString("map:"+ChannelIdentity.key(ch),ch.id);}
  static void map(Context c,MainActivity.Channel ch,String id){android.content.SharedPreferences.Editor e=c.getSharedPreferences("cajuz_epg",Context.MODE_PRIVATE).edit();if(id.isEmpty())e.remove("map:"+ChannelIdentity.key(ch));else e.putString("map:"+ChannelIdentity.key(ch),id);e.apply();}
  static File file(Context c,String id){return new File(c.getFilesDir(),"epg-"+id);}
  static boolean stale(Context c,String id){File f=file(c,id);return !f.isFile()||System.currentTimeMillis()-f.lastModified()>CajuzPrefs.epgInterval(c);}
  static Map<String,ArrayList<MainActivity.Programme>> read(Context c,String id){try(InputStream in=new AtomicFile(file(c,id)).openRead()){return MainActivity.parseEpg(in,id);}catch(Exception e){return Collections.emptyMap();}}
  static synchronized Map<String,ArrayList<MainActivity.Programme>> replace(Context c,String id,InputStream raw)throws Exception{
    if(raw==null)throw new IOException("Sem arquivo");
    File temp=File.createTempFile("xmltv-",".tmp",c.getCacheDir());
    try{
      try(InputStream in=MainActivity.gzip(raw);OutputStream out=new BufferedOutputStream(new FileOutputStream(temp))){byte[] b=new byte[32768];long total=0;int n;while((n=in.read(b))!=-1){total+=n;if(total>100L*1024*1024)throw new IOException("Guia excede o limite");out.write(b,0,n);}}
      Map<String,ArrayList<MainActivity.Programme>> parsed;try(InputStream in=new BufferedInputStream(new FileInputStream(temp))){parsed=MainActivity.parseEpg(in,id);}
      if(parsed.isEmpty())throw new IOException("Guia sem programação válida");
      AtomicFile atomic=new AtomicFile(file(c,id));FileOutputStream out=atomic.startWrite();try(InputStream in=new FileInputStream(temp)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);atomic.finishWrite(out);}catch(Exception e){atomic.failWrite(out);throw e;}
      return parsed;
    }finally{temp.delete();}
  }
  static List<MainActivity.Programme> schedule(Context c,MainActivity.Channel ch){
    String id=mapped(c,ch);List<MainActivity.Programme> local=read(c,ch.source).get(ch.source+"|"+id);if(local!=null&&!local.isEmpty())return local;
    List<MainActivity.Programme> shared=read(c,SHARED).get(SHARED+"|"+id);return shared==null?Collections.emptyList():shared;
  }
}