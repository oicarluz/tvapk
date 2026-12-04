package br.com.cajuz.tv;
import android.content.*;
import androidx.media3.ui.AspectRatioFrameLayout;
final class CajuzPrefs {
  static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("cajuz_options",Context.MODE_PRIVATE);}
  static String get(Context c,String key,String def){return prefs(c).getString(key,def);}
  static boolean yes(Context c,String key,boolean def){return prefs(c).getBoolean(key,def);}
  static void set(Context c,String key,String value){prefs(c).edit().putString(key,value).apply();}
  static void set(Context c,String key,boolean value){prefs(c).edit().putBoolean(key,value).apply();}
  static String startup(Context c){return get(c,"startup","preview");}
  static String menu(Context c){return get(c,"menu","auto");}
  static int accent(Context c){switch(get(c,"accent","red")){case "blue":return 0xff477fe0;case "green":return 0xff329b69;case "purple":return 0xff985ad7;default:return 0xfff34c29;}}
  static int resize(Context c){switch(get(c,"resize","fit")){case "zoom":return AspectRatioFrameLayout.RESIZE_MODE_ZOOM;case "fill":return AspectRatioFrameLayout.RESIZE_MODE_FILL;default:return AspectRatioFrameLayout.RESIZE_MODE_FIT;}}
  static long epgInterval(Context c){try{return Math.max(1,Math.min(24,Integer.parseInt(get(c,"epgHours","6"))))*3600000L;}catch(Exception e){return 21600000L;}}
  static boolean failover(Context c){return yes(c,"failover",true);}
}