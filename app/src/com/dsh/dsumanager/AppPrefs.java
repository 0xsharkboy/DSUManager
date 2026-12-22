package com.dsh.dsumanager;

import android.content.Context;
import android.content.SharedPreferences;

/** App settings (unified SharedPreferences entry point). */
public final class AppPrefs {

    private static final String NAME = "dsu_prefs";

    public static SharedPreferences p(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    // Install details
    public static boolean showInstallDetails(Context c) {
        return p(c).getBoolean("install_details", true);
    }

    public static void setShowInstallDetails(Context c, boolean v) {
        p(c).edit().putBoolean("install_details", v).apply();
    }

    // Install domain: software / native
    public static String installDomain(Context c) {
        return p(c).getString("install_domain", "software");
    }

    public static void setInstallDomain(Context c, String v) {
        p(c).edit().putString("install_domain", v).apply();
    }

    // File picker mode: saf (System File Picker) / mt (MT Manager)
    public static String pickerSource(Context c) {
        return p(c).getString("picker_source", "saf");
    }

    public static void setPickerSource(Context c, String v) {
        p(c).edit().putString("picker_source", v).apply();
    }

    // Primary OS name mode: disabled / device
    public static String mainNameMode(Context c) {
        return p(c).getString("main_name_mode", "disabled");
    }

    public static void setMainNameMode(Context c, String v) {
        p(c).edit().putString("main_name_mode", v).apply();
    }

    // Theme: monet follows system; seed is custom color (0 = default)
    public static boolean monet(Context c) {
        return p(c).getBoolean("monet", true);
    }

    public static void setMonet(Context c, boolean v) {
        p(c).edit().putBoolean("monet", v).apply();
    }

    public static int seedColor(Context c) {
        return p(c).getInt("seed_color", 0);
    }

    public static void setSeedColor(Context c, int color) {
        p(c).edit().putInt("seed_color", color).apply();
    }

    // Slot ordering
    public static String slotOrder(Context c) {
        return p(c).getString("slot_order", "");
    }

    public static void setSlotOrder(Context c, String order) {
        p(c).edit().putString("slot_order", order).apply();
    }

    // Cached primary OS name (primary OS props are unreadable inside DSU, so reuse the last recorded name)
    public static String mainName(Context c) {
        return p(c).getString("main_name_cache", "");
    }

    public static void setMainName(Context c, String v) {
        if (v == null || v.isEmpty()) return;
        p(c).edit().putString("main_name_cache", v).apply();
    }

    private AppPrefs() {}
}
