package cn.crossdesk.mobile.pro;

import android.content.Context;
import android.content.SharedPreferences;

/** Central registry and persistent feature toggles for external Pro plugins. */
public final class ProPluginRegistry {
    public static final String STATS_HUD = "stats_hud";
    public static final String SIDE_BAR = "side_bar";
    public static final String BACK_GESTURE = "back_gesture";
    public static final String SCROLL_INERTIA = "scroll_inertia";
    public static final String CLASSIC_MOUSE = "classic_mouse";
    public static final String THUMB_MOUSE = "thumb_mouse";
    public static final String LONG_PRESS_RIGHT_CLICK = "long_press_right_click";
    public static final String POINTER_ACCEL = "pointer_accel";
    public static final String SHOW_LOCAL_CURSOR = "show_local_cursor";
    public static final String LEGACY_FILE_BROWSER = "legacy_file_browser";
    public static final String BIOMETRIC_UNLOCK = "biometric_unlock";

    private static final String PREF_PREFIX = "pro_plugin_";
    private static final String KEY_MOUSE_MIGRATED = "pro_mouse_migrated_v1";
    private final SharedPreferences preferences;

    public ProPluginRegistry(Context context) {
        this.preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        migrateMouseDefaults();
    }

    private void migrateMouseDefaults() {
        if (preferences.getBoolean(KEY_MOUSE_MIGRATED, false)) return;
        SharedPreferences.Editor editor = preferences.edit().putBoolean(KEY_MOUSE_MIGRATED, true);
        if (preferences.getBoolean(PREF_PREFIX + CLASSIC_MOUSE, true)) {
            editor.putBoolean(PREF_PREFIX + THUMB_MOUSE, false);
        }
        editor.apply();
    }

    public boolean isEnabled(String key) {
        return preferences.getBoolean(PREF_PREFIX + key, !THUMB_MOUSE.equals(key));
    }

    public void setEnabled(String key, boolean enabled) {
        SharedPreferences.Editor editor = preferences.edit().putBoolean(PREF_PREFIX + key, enabled);
        if (enabled && CLASSIC_MOUSE.equals(key)) {
            editor.putBoolean(PREF_PREFIX + THUMB_MOUSE, false);
        } else if (enabled && THUMB_MOUSE.equals(key)) {
            editor.putBoolean(PREF_PREFIX + CLASSIC_MOUSE, false);
        }
        editor.apply();
    }
}
