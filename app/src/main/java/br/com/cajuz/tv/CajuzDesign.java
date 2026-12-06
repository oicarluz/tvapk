package br.com.cajuz.tv;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.ContextThemeWrapper;
import android.widget.EditText;
import android.widget.TextView;

/** Adapter for IPTV Views: shares HomeView colors and Ui fonts without changing playback or routes.
 * Native Android dialogs remain temporary until their TV-specific interaction is migrated. */
final class CajuzDesign {
    private CajuzDesign() {}
    static CajuzVisualTokens.Palette palette(Context c) {
        return CajuzVisualTokens.of(CajuzTheme.isLight(c));
    }
    static int dp(Context c, int n) {
        return Math.round(n * c.getResources().getDisplayMetrics().density);
    }
    static GradientDrawable shape(Context c, int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        if (stroke != 0) d.setStroke(dp(c, CajuzVisualTokens.FOCUS_STROKE_DP), stroke);
        return d;
    }
    static StateListDrawable cardStates(Context c, CajuzVisualTokens.Palette p, boolean selected) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused}, shape(c,p.raised,CajuzVisualTokens.RADIUS_DP,p.focusBorder));
        d.addState(new int[]{}, shape(c,selected?p.selectedPanel:p.panel,CajuzVisualTokens.RADIUS_DP,0));
        return d;
    }
    static void button(TextView v, CajuzVisualTokens.Palette p) {
        Context c=v.getContext();
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},shape(c,p.focusFill,CajuzVisualTokens.RADIUS_DP,p.focusBorder));
        d.addState(new int[]{},shape(c,p.panel,CajuzVisualTokens.RADIUS_DP,0));
        v.setBackground(d);
        v.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused},{}},new int[]{p.focusInk,p.text}));
        Ui.init(c);
        v.setTypeface(Ui.medium);
        v.setFocusable(true);
        v.setClickable(true);
    }
    static int dialogTheme(Context c) {
        return palette(c).light ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Dialog_Alert;
    }
    static AlertDialog.Builder dialog(Context c) {
        return new AlertDialog.Builder(c,dialogTheme(c));
    }
    static EditText editText(Context c) {
        EditText e=new EditText(new ContextThemeWrapper(c,dialogTheme(c)));
        CajuzVisualTokens.Palette p=palette(c);
        Ui.init(c);
        e.setTypeface(Ui.regular);
        e.setTextColor(p.text);
        e.setHintTextColor(p.secondary);
        e.setBackgroundTintList(ColorStateList.valueOf(p.secondary));
        return e;
    }
}
