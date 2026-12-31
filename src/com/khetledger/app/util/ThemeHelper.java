package com.khetledger.app.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import com.khetledger.app.R;

/**
 * Manages persisted in-app theme selection (System Default, Light, or Dark).
 */
public final class ThemeHelper {

    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";

    private static final String PREFS_NAME = "khetledger_prefs";
    private static final String KEY_THEME = "app_theme";

    private ThemeHelper() {}

    public static String getSavedTheme(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String theme = prefs.getString(KEY_THEME, THEME_SYSTEM);
        if (THEME_LIGHT.equals(theme)) return THEME_LIGHT;
        if (THEME_DARK.equals(theme)) return THEME_DARK;
        return THEME_SYSTEM;
    }

    public static void setSavedTheme(Context context, String theme) {
        String normalized = THEME_SYSTEM;
        if (THEME_LIGHT.equals(theme)) normalized = THEME_LIGHT;
        else if (THEME_DARK.equals(theme)) normalized = THEME_DARK;

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_THEME, normalized).apply();
    }

    public static void applyToConfiguration(Context context, Configuration config) {
        String theme = getSavedTheme(context);
        if (THEME_LIGHT.equals(theme)) {
            config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;
        } else if (THEME_DARK.equals(theme)) {
            config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_YES;
        }
    }

    public static void showThemeDialog(final Activity activity) {
        final String current = getSavedTheme(activity);
        final String[] labels = new String[]{
                activity.getString(R.string.theme_system),
                activity.getString(R.string.theme_light),
                activity.getString(R.string.theme_dark)
        };
        final String[] modes = new String[]{THEME_SYSTEM, THEME_LIGHT, THEME_DARK};
        int checked = 0;
        if (THEME_LIGHT.equals(current)) checked = 1;
        else if (THEME_DARK.equals(current)) checked = 2;

        new AlertDialog.Builder(activity)
                .setTitle(R.string.choose_theme)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    String chosen = modes[which];
                    dialog.dismiss();
                    if (!chosen.equals(current)) {
                        setSavedTheme(activity, chosen);
                        activity.recreate();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
