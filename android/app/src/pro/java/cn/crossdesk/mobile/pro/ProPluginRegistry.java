package cn.crossdesk.mobile.pro;

import android.content.Context;
import android.content.SharedPreferences;

/** Central registry and persistent feature toggles for external Pro plugins. */
public final class ProPluginRegistry {
    public static final String STATS_HUD = "stats_hud";
    public static final String SIDE_BAR = "side_bar";
    public static final String BACK_GESTURE = "back_gesture";
    public static final String FORCE_LANDSCAPE = "force_landscape";
    public static final String SCROLL_INERTIA = "scroll_inertia";
    public static final String CLASSIC_MOUSE = "classic_mouse";
    public static final String THUMB_MOUSE = "thumb_mouse";
    public static final String LONG_PRESS_RIGHT_CLICK = "long_press_right_click";
    public static final String POINTER_ACCEL = "pointer_accel";
    public static final String SHOW_LOCAL_CURSOR = "show_local_cursor";
    public static final String LEGACY_FILE_BROWSER = "legacy_file_browser";
    public static final String BIOMETRIC_UNLOCK = "biometric_unlock";

    private static final String PREF_PREFIX = "pro_plugin_";
    private static final String KEY_DUAL_MODE_MIGRATED = "pro_mouse_dual_v3";
    private final SharedPreferences preferences;

    public ProPluginRegistry(Context context) {
        this.preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        migrateDefaults();
    }

    private void migrateDefaults() {
        if (preferences.getBoolean(KEY_DUAL_MODE_MIGRATED, false)) return;
        preferences.edit()
                .putBoolean(KEY_DUAL_MODE_MIGRATED, true)
                .putBoolean(PREF_PREFIX + CLASSIC_MOUSE, true)
                .putBoolean(PREF_PREFIX + THUMB_MOUSE, true)
                .putBoolean(PREF_PREFIX + SHOW_LOCAL_CURSOR, true)
                .apply();
    }

    public boolean isEnabled(String key) {
        boolean defaultEnabled = !FORCE_LANDSCAPE.equals(key);
        return preferences.getBoolean(PREF_PREFIX + key, defaultEnabled);
    }

    public void setEnabled(String key, boolean enabled) {
        preferences.edit().putBoolean(PREF_PREFIX + key, enabled).apply();
    }
}
