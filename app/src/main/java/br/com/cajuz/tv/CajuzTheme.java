package br.com.cajuz.tv;

import android.content.Context;
import android.content.SharedPreferences;

/** Transition bridge: a single native theme setting; no separate Cajuz theme toggle state. */
final class CajuzTheme {
    private CajuzTheme(){}
    static void migrate(Context c){
        SharedPreferences nativePrefs=c.getSharedPreferences("settings",Context.MODE_PRIVATE);
        SharedPreferences legacy=CajuzPrefs.prefs(c);
        if(!nativePrefs.contains("theme")&&legacy.contains("glassTheme")){
            String v=legacy.getString("glassTheme","dark");
            Prefs.setTheme("light".equals(v)?"light":"dark");
        }
    }
    static boolean isLight(Context c){
        migrate(c);
        return !HomeData.get(c).isNight(System.currentTimeMillis());
    }
    static void toggle(Context c){Prefs.setTheme(isLight(c)?"dark":"light");}
}