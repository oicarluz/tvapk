package br.com.cajuz.tv;

import android.app.UiModeManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;

/** A touchscreen does not turn a TV into a phone: preserve the TV layout and D-pad. */
final class PhoneMode {
    private PhoneMode() {}
    static boolean isTouchDevice(Context c) {
        PackageManager packages = c.getPackageManager();
        UiModeManager mode = c.getSystemService(UiModeManager.class);
        return isTouchDevice(packages.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN),
                packages.hasSystemFeature(PackageManager.FEATURE_LEANBACK),
                mode != null && mode.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION);
    }
    static boolean isTouchDevice(boolean touch, boolean leanback, boolean tvMode) {
        return touch && !leanback && !tvMode;
    }
}
