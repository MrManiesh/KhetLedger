package com.khetledger.app.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import com.khetledger.app.R;

import java.util.Locale;

/**
 * Manages persisted in-app language selection (English default, Hindi supported).
 */
public final class LocaleHelper {

    public static final String LANG_EN = "en";
    public static final String LANG_HI = "hi";

    private static final String PREFS_NAME = "khetledger_prefs";
    private static final String KEY_LANGUAGE = "app_language";

    private LocaleHelper() {}

    public static String getSavedLanguage(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String lang = prefs.getString(KEY_LANGUAGE, LANG_EN);
        return LANG_HI.equals(lang) ? LANG_HI : LANG_EN;
    }

    public static void setSavedLanguage(Context context, String lang) {
        String normalized = LANG_HI.equals(lang) ? LANG_HI : LANG_EN;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_LANGUAGE, normalized).apply();
    }

    public static Context wrapContext(Context base) {
        String lang = getSavedLanguage(base);
        Locale locale = new Locale(lang);
        Locale.setDefault(locale);

        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        ThemeHelper.applyToConfiguration(base, config);
        return base.createConfigurationContext(config);
    }

    public static void showLanguageDialog(final Activity activity) {
        final String current = getSavedLanguage(activity);
        final String[] labels = new String[]{
                activity.getString(R.string.lang_english),
                activity.getString(R.string.lang_hindi)
        };
        final String[] codes = new String[]{LANG_EN, LANG_HI};
        int checked = LANG_HI.equals(current) ? 1 : 0;

        new AlertDialog.Builder(activity)
                .setTitle(R.string.choose_language)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    String chosen = codes[which];
                    dialog.dismiss();
                    if (!chosen.equals(current)) {
                        setSavedLanguage(activity, chosen);
                        activity.recreate();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
