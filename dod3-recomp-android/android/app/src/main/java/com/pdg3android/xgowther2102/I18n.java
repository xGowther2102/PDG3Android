package com.pdg3android.xgowther2102;

import java.util.Locale;

/**
 * Launcher language: Spanish on a device set to Spanish, English everywhere else.
 *
 * Usage: tr("Texto en español", "English text"). Both versions sit side by side in
 * the code, so a new or changed string only needs its English twin next to it.
 * The in-game menu keeps its own translations (src/ui/settings_menu.cpp).
 */
public final class I18n {
    private I18n() {}

    /** True when the device language is Spanish. Read on every call, so a language change applies on the next screen. */
    public static boolean isSpanish() {
        return "es".equals(Locale.getDefault().getLanguage());
    }

    /** The Spanish text on a Spanish device, the English text otherwise. */
    public static String tr(String es, String en) {
        return isSpanish() ? es : en;
    }
}
