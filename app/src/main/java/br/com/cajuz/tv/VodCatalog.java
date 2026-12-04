package br.com.cajuz.tv;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

final class VodCatalog extends SQLiteOpenHelper {
    static final String URL="https://raw.githubusercontent.com/Ramys/Iptv-Brasil-2026/master/Filmes-Series.m3u8";
    static final Pattern EP=Pattern.compile("(?i)\\bS\\d{1,3}\\s*E\\d{1,4}\\b|\\bT\\d{1,3}\\s*E\\d{1,4}\\b|\\btemporada\\s*\\d+");
    static final class Item {final String name,logo,url,kind;Item(String n,String l,String u,String k){name=n;logo=l;url=u;kind=k;}}
    VodCatalog(Context c){super(c,"cajuz-vod.db",null,1);}
    @Override public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE catalog (id INTEGER PRIMARY KEY, kind TEXT NOT NULL, name TEXT NOT NULL, logo TEXT NOT NULL, url TEXT NOT NULL, UNIQUE(kind,url))");d.execSQL("CREATE INDEX by_kind ON catalog(kind,id)");}
    @Override public void onUpgrade(SQLiteDatabase d,int a,int b){}
    static String kind(String group,String title){String g=Normalizer.normalize(group,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT);if(g.contains("serie")||g.contains("temporada")||g.contains("episode")||EP.matcher(title).find())return "tv";if(g.contains("filme")||g.contains("movie")||g.contains("cinema"))return "movie";return "";}
    List<Item> list(String kind,int limit){ArrayList<Item> out=new ArrayList<>();try(Cursor c=getReadableDatabase().query("catalog",new String[]{"name","logo","url","kind"},"kind=?",new String[]{kind},null,null,"id ASC",String.valueOf(limit))){while(c.moveToNext())out.add(new Item(c.getString(0),c.getString(1),c.getString(2),c.getString(3)));}return out;}
    int refresh()throws Exception{
        URLConnection conn=new URL(URL).openConnection();conn.setConnectTimeout(15000);conn.setReadTimeout(30000);conn.setRequestProperty("User-Agent","CajuzTV/1.1");
        SQLiteDatabase db=getWritableDatabase();int count=0;long total=0;db.beginTransaction();try(InputStream raw=conn.getInputStream();InputStream in=MainActivity.gzip(raw);BufferedReader reader=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8),32768)){
            db.delete("catalog",null,null);String name="",logo="",group="",line;
            while((line=reader.readLine())!=null){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();total+=line.length()+1;if(total>120L*1024*1024||line.length()>65536)throw new IOException("Limite da lista");line=line.trim();
                if(line.startsWith("#EXTINF:")){int comma=MainActivity.comma(line);String attrs=comma<0?line:line.substring(0,comma);name=comma<0?MainActivity.attr(attrs,"tvg-name"):line.substring(comma+1).trim();logo=MainActivity.attr(attrs,"tvg-logo");group=MainActivity.attr(attrs,"group-title");}
                else if(line.startsWith("#EXTGRP:"))group=line.substring(8).trim();
                else if(!line.isEmpty()&&!line.startsWith("#")){String kind=kind(group,name);if(!name.isEmpty()&&!kind.isEmpty()&&MainActivity.http(line)){if(count>=300000)throw new IOException("Limite de itens");ContentValues v=new ContentValues();v.put("kind",kind);v.put("name",name);v.put("logo",logo);v.put("url",line);if(db.insertWithOnConflict("catalog",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1)count++;}name="";logo="";group="";}
            }
            if(count==0)throw new IOException("Nenhum item identificado");db.setTransactionSuccessful();return count;
        }finally{db.endTransaction();}
    }
}