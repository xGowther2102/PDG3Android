package com.pdg3android.xgowther2102;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.util.Locale;

/**
 * Manages persisted in-app language overrides ("auto", "en", "es")
 * and wraps Activity/Application contexts cleanly across processes.
 */
public final class LocaleHelper {

    public static final String PREFS_NAME = "dod3_android";
    public static final String PREF_APP_LANG = "app_lang";

    public static final String LANG_AUTO = "auto";
    public static final String LANG_EN   = "en";
    public static final String LANG_ES   = "es";

    private static final Locale SYSTEM_DEFAULT_LOCALE = Locale.getDefault();

    private LocaleHelper() {}

    public static String getSavedLanguage(Context ctx) {
        if (ctx == null) return LANG_AUTO;
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String val = prefs.getString(PREF_APP_LANG, LANG_AUTO);
        if (val == null) return LANG_AUTO;
        String norm = val.trim().toLowerCase(Locale.ROOT);
        if (LANG_EN.equals(norm) || LANG_ES.equals(norm)) {
            return norm;
        }
        return LANG_AUTO;
    }

    public static void setSavedLanguage(Context ctx, String lang) {
        if (ctx == null) return;
        String norm = (lang == null) ? LANG_AUTO : lang.trim().toLowerCase(Locale.ROOT);
        if (!LANG_EN.equals(norm) && !LANG_ES.equals(norm)) {
            norm = LANG_AUTO;
        }
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        // commit() ensures immediate flush to disk before :game process launches.
        prefs.edit().putString(PREF_APP_LANG, norm).commit();
    }

    public static Context wrap(Context base) {
        if (base == null) return null;
        String lang = getSavedLanguage(base);
        if (LANG_EN.equals(lang) || LANG_ES.equals(lang)) {
            Locale locale = new Locale(lang);
            Locale.setDefault(locale);
            Configuration config = new Configuration(base.getResources().getConfiguration());
            config.setLocale(locale);
            return base.createConfigurationContext(config);
        }
        Locale.setDefault(SYSTEM_DEFAULT_LOCALE);
        return base;
    }
}
