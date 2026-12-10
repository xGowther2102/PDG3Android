package com.pdg3android.xgowther2102;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/**
 * Paletas, primitivas arquitectonicas (bordes rectos, barras marfil y franja superior de acento)
 * y leyendas adaptables de mando para la interfaz horizontal estilo consola de PDG3Android.
 */
final class ConsoleTheme {

    static final String PREF_PALETTE    = "ui_palette";
    static final String PREF_FONT_STYLE = "ui_font_style";
    static final String PREF_APP_ICON   = "ui_app_icon";
    static final String PREF_SFX        = "ui_sfx_enabled";
    static final String PREF_BGM_MODE   = "ui_bgm_mode";
    static final String PREF_BGM_VOL    = "ui_bgm_volume";

    static final String ICON_LOGO       = "logo";
    static final String ICON_STORY      = "story";

    static final String FONT_SERIF  = "serif";
    static final String FONT_MIXED  = "mixed";
    static final String FONT_SANS   = "sans";
    static final String FONT_SYSTEM = "system";

    static final String BGM_MODE_LOOP = "loop";
    static final String BGM_MODE_FADE = "fade";
    static final String BGM_MODE_OFF  = "off";

    static final String PALETTE_CRIMSON = "crimson";
    static final String PALETTE_SEPIA   = "sepia";
    static final String PALETTE_MONO    = "mono";

    static final class Palette {
        final String id;
        final int bg;
        final int panel;
        final int panelSolid;
        final int rowBg;
        final int ivory;
        final int ink;
        final int accent;
        final int accentBright;
        final int text;
        final int muted;
        final int border;
        final int borderStrong;
        final int ok;
        final int warn;

        Palette(String id, int bg, int panel, int panelSolid, int rowBg,
                int ivory, int ink, int accent, int accentBright,
                int text, int muted, int border, int borderStrong, int ok, int warn) {
            this.id = id;
            this.bg = bg;
            this.panel = panel;
            this.panelSolid = panelSolid;
            this.rowBg = rowBg;
            this.ivory = ivory;
            this.ink = ink;
            this.accent = accent;
            this.accentBright = accentBright;
            this.text = text;
            this.muted = muted;
            this.border = border;
            this.borderStrong = borderStrong;
            this.ok = ok;
            this.warn = warn;
        }
    }

    static final class PadPromptSet {
        final String family;   // ps | xbox | switch | touch
        final String lb;       // L1 / LB / L / ANT
        final String rb;       // R1 / RB / R / SIG
        final String accept;   // X / A / TOCAR
        final String back;     // O / B / ATRAS
        final String aux;      // Triangulo / Y / X / MODO

        PadPromptSet(String family, String lb, String rb, String accept, String back, String aux) {
            this.family = family;
            this.lb = lb;
            this.rb = rb;
            this.accept = accept;
            this.back = back;
            this.aux = aux;
        }
    }

    private static final Typeface SYS_SERIF_NORMAL = Typeface.SERIF;
    private static final Typeface SYS_SERIF_BOLD   = Typeface.create(Typeface.SERIF, Typeface.BOLD);
    private static final Typeface SYS_SERIF_ITALIC = Typeface.create(Typeface.SERIF, Typeface.ITALIC);
    private static final Typeface SYS_SERIF_BI     = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC);

    private static final Typeface SYS_MONO_NORMAL  = Typeface.MONOSPACE;
    private static final Typeface SYS_MONO_BOLD    = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
    private static final Typeface SYS_MONO_ITALIC  = Typeface.create(Typeface.MONOSPACE, Typeface.ITALIC);
    private static final Typeface SYS_MONO_BI      = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD_ITALIC);

    private static volatile Typeface sSansRegular;
    private static volatile Typeface sSansBold;
    private static volatile Typeface sSerifRegular;
    private static volatile Typeface sSerifBold;
    private static volatile Typeface sMonoRegular;
    private static volatile Typeface sMonoBold;

    private ConsoleTheme() {}

    private static File findFirstFontFile(String[] paths) {
        for (String path : paths) {
            try {
                File f = new File(path);
                if (f.isFile() && f.canRead()) return f;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static Typeface loadFirstFontFile(String[] paths, Typeface fallback, String tagName) {
        File f = findFirstFontFile(paths);
        if (f != null) {
            try {
                Typeface tf = Typeface.createFromFile(f);
                if (tf != null) {
                    android.util.Log.i("PDG3Fonts", "Loaded " + tagName + " -> " + f.getAbsolutePath());
                    return tf;
                }
            } catch (Throwable ignored) {}
        }
        android.util.Log.i("PDG3Fonts", "Fallback " + tagName + " -> system default");
        return fallback;
    }

    private static Typeface buildBoldFromVariableFile(File regFile, Typeface regFallback, String tagName) {
        if (regFile != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            try {
                Typeface tf = new Typeface.Builder(regFile)
                        .setFontVariationSettings("'wght' 700")
                        .build();
                if (tf != null) {
                    android.util.Log.i("PDG3Fonts", "Built var-bold " + tagName + " (wght=700) -> " + regFile.getAbsolutePath());
                    return tf;
                }
            } catch (Throwable ignored) {}
        }
        return Typeface.create(regFallback, 700, false);
    }

    private static void ensureFontsLoaded() {
        if (sSansRegular != null && sSerifRegular != null && sMonoRegular != null) return;
        synchronized (ConsoleTheme.class) {
            if (sSansRegular == null) {
                String[] sansPaths = new String[] {
                        "/system/fonts/Roboto-Regular.ttf",
                        "/system/fonts/RobotoStatic-Regular.ttf",
                        "/system/fonts/RobotoFlex-Regular.ttf"
                };
                File sansRegFile = findFirstFontFile(sansPaths);
                Typeface sansBase = loadFirstFontFile(sansPaths, Typeface.SANS_SERIF, "sans-reg");
                sSansRegular = sansBase;
                Typeface sansBoldFile = loadFirstFontFile(new String[] {
                        "/system/fonts/Roboto-Bold.ttf",
                        "/system/fonts/Roboto-Medium.ttf"
                }, null, "sans-bold-file");
                sSansBold = (sansBoldFile != null)
                        ? sansBoldFile
                        : buildBoldFromVariableFile(sansRegFile, sansBase, "sans-bold");
            }
            if (sSerifRegular == null) {
                Typeface serifBase = loadFirstFontFile(new String[] {
                        "/system/fonts/NotoSerif-Regular.ttf",
                        "/system/fonts/DroidSerif-Regular.ttf"
                }, Typeface.SERIF, "serif-reg");
                sSerifRegular = serifBase;
                Typeface serifBoldFile = loadFirstFontFile(new String[] {
                        "/system/fonts/NotoSerif-Bold.ttf",
                        "/system/fonts/DroidSerif-Bold.ttf"
                }, null, "serif-bold");
                sSerifBold = (serifBoldFile != null)
                        ? serifBoldFile
                        : Typeface.create(serifBase, 700, false);
            }
            if (sMonoRegular == null) {
                String[] monoPaths = new String[] {
                        "/system/fonts/DroidSansMono.ttf",
                        "/system/fonts/RobotoMono-Regular.ttf"
                };
                File monoRegFile = findFirstFontFile(monoPaths);
                Typeface monoBase = loadFirstFontFile(monoPaths, Typeface.MONOSPACE, "mono-reg");
                sMonoRegular = monoBase;
                Typeface monoBoldFile = loadFirstFontFile(new String[] {
                        "/system/fonts/RobotoMono-Bold.ttf"
                }, null, "mono-bold-file");
                sMonoBold = (monoBoldFile != null)
                        ? monoBoldFile
                        : buildBoldFromVariableFile(monoRegFile, monoBase, "mono-bold");
            }
        }
    }

    static String getSavedFontStyle(Context ctx) {
        if (ctx == null) return FONT_SERIF;
        SharedPreferences p = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        String s = p.getString(PREF_FONT_STYLE, FONT_SERIF);
        if (!FONT_MIXED.equals(s) && !FONT_SANS.equals(s) && !FONT_SYSTEM.equals(s)) {
            return FONT_SERIF;
        }
        return s;
    }

    static void setSavedFontStyle(Context ctx, String style) {
        if (ctx == null) return;
        String clean = FONT_MIXED.equals(style) ? FONT_MIXED
                : FONT_SANS.equals(style) ? FONT_SANS
                : FONT_SYSTEM.equals(style) ? FONT_SYSTEM
                : FONT_SERIF;
        ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE)
                .edit().putString(PREF_FONT_STYLE, clean).apply();
    }

    static Typeface uiSans(boolean bold) {
        ensureFontsLoaded();
        return bold ? sSansBold : sSansRegular;
    }

    static Typeface editorialSerif(boolean bold) {
        ensureFontsLoaded();
        return bold ? sSerifBold : sSerifRegular;
    }

    static Typeface mono(boolean bold) {
        ensureFontsLoaded();
        return bold ? sMonoBold : sMonoRegular;
    }

    private static boolean isSameTypeface(Typeface a, Typeface b) {
        return a != null && b != null && (a == b || a.equals(b));
    }

    static void applyConsoleTypography(View root) {
        if (root == null) return;
        applyConsoleTypography(root.getContext(), root);
    }

    static void applyConsoleTypography(Context ctx, View root) {
        if (root == null) return;
        ensureFontsLoaded();
        String mode = getSavedFontStyle(ctx);
        applyTypographyWalk(root, mode);
    }

    private static void applyTypographyWalk(View v, String mode) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            Typeface cur = tv.getTypeface();
            boolean bold = cur != null && cur.isBold();
            boolean isMono = isSameTypeface(cur, sMonoRegular) || isSameTypeface(cur, sMonoBold)
                    || isSameTypeface(cur, SYS_MONO_NORMAL) || isSameTypeface(cur, SYS_MONO_BOLD)
                    || isSameTypeface(cur, SYS_MONO_ITALIC) || isSameTypeface(cur, SYS_MONO_BI);
            boolean isSerif = !isMono && (isSameTypeface(cur, sSerifRegular) || isSameTypeface(cur, sSerifBold)
                    || isSameTypeface(cur, SYS_SERIF_NORMAL) || isSameTypeface(cur, SYS_SERIF_BOLD)
                    || isSameTypeface(cur, SYS_SERIF_ITALIC) || isSameTypeface(cur, SYS_SERIF_BI));
            if (isMono) {
                if (FONT_SYSTEM.equals(mode)) {
                    tv.setTypeface(Typeface.create(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL));
                } else {
                    tv.setTypeface(bold ? sMonoBold : sMonoRegular);
                }
            } else if (FONT_SYSTEM.equals(mode)) {
                tv.setTypeface(Typeface.create(isSerif ? Typeface.SERIF : Typeface.SANS_SERIF,
                        bold ? Typeface.BOLD : Typeface.NORMAL));
            } else if (FONT_SANS.equals(mode)) {
                tv.setTypeface(bold ? sSansBold : sSansRegular);
            } else if (FONT_MIXED.equals(mode)) {
                if (isSerif) {
                    tv.setTypeface(bold ? sSerifBold : sSerifRegular);
                } else {
                    tv.setTypeface(bold ? sSansBold : sSansRegular);
                }
            } else {
                // FONT_SERIF (default Drakengard Serif across all launcher & menu UI)
                tv.setTypeface(bold ? sSerifBold : sSerifRegular);
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyTypographyWalk(vg.getChildAt(i), mode);
            }
        }
    }

    static String getSavedPaletteId(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        String id = p.getString(PREF_PALETTE, PALETTE_CRIMSON);
        if (!PALETTE_SEPIA.equals(id) && !PALETTE_MONO.equals(id)) {
            return PALETTE_CRIMSON;
        }
        return id;
    }

    static void setSavedPaletteId(Context ctx, String id) {
        String clean = PALETTE_SEPIA.equals(id) ? PALETTE_SEPIA
                : PALETTE_MONO.equals(id) ? PALETTE_MONO : PALETTE_CRIMSON;
        ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE)
                .edit().putString(PREF_PALETTE, clean).apply();
    }

    static Palette palette(String id) {
        if (PALETTE_SEPIA.equals(id)) {
            return new Palette(
                    PALETTE_SEPIA,
                    0xFF0E0C0A,
                    0xEB171411,
                    0xF5171411,
                    0xD21F1A15,
                    0xFFEAE0CC,
                    0xFF14100C,
                    0xFF9A3412,
                    0xFFC2410C,
                    0xFFF4EFE6,
                    0xFFA89F91,
                    0x30FFFFFF,
                    0x52FFFFFF,
                    0xFF4ADE80,
                    0xFFFBBF24
            );
        }
        if (PALETTE_MONO.equals(id)) {
            return new Palette(
                    PALETTE_MONO,
                    0xFF09090B,
                    0xEB121215,
                    0xF5121215,
                    0xD218181C,
                    0xFFF0F0F2,
                    0xFF09090B,
                    0xFFA1A1AA,
                    0xFFF4F4F5,
                    0xFFF4F4F6,
                    0xFF9CA3AF,
                    0x2FFFFFFF,
                    0x55FFFFFF,
                    0xFF4ADE80,
                    0xFFFBBF24
            );
        }
        return new Palette(
                PALETTE_CRIMSON,
                0xFF0A0A0C,
                0xEB111116,
                0xF5111116,
                0xD217171F,
                0xFFF2ECE1,
                0xFF0E0E12,
                0xFFBE123C,
                0xFFE11D48,
                0xFFF4EFE6,
                0xFF9CA3AF,
                0x2EFFFFFF,
                0x52FFFFFF,
                0xFF4ADE80,
                0xFFFBBF24
        );
    }

    static Palette currentPalette(Context ctx) {
        return palette(getSavedPaletteId(ctx));
    }

    static int dp(Context ctx, float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }

    static GradientDrawable sharpRect(int fill, int stroke, int strokePx, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (radiusPx > 0) d.setCornerRadius(radiusPx);
        if (stroke != Color.TRANSPARENT && strokePx > 0) {
            d.setStroke(strokePx, stroke);
        }
        return d;
    }

    static Drawable rippleSharp(int fill, int stroke, int strokePx, int radiusPx) {
        GradientDrawable base = sharpRect(fill, stroke, strokePx, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(0x38FFFFFF), base, null);
    }

    static Drawable topAccentRect(int fill, int accentTop, int stroke, int topHeightPx, int strokePx) {
        GradientDrawable bg = sharpRect(fill, stroke, strokePx, 0);
        GradientDrawable bar = new GradientDrawable();
        bar.setColor(accentTop);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{ bg, bar });
        ld.setLayerInset(1, 0, 0, 0, 0);
        ld.setLayerGravity(1, Gravity.TOP | Gravity.FILL_HORIZONTAL);
        ld.setLayerHeight(1, Math.max(2, topHeightPx));
        return ld;
    }

    static Drawable rippleTopAccentRect(int fill, int accentTop, int stroke, int topHeightPx, int strokePx) {
        Drawable inner = topAccentRect(fill, accentTop, stroke, topHeightPx, strokePx);
        return new RippleDrawable(ColorStateList.valueOf(0x38FFFFFF), inner, null);
    }

    static View hairline(Context ctx, int color) {
        View v = new View(ctx);
        v.setBackgroundColor(color);
        return v;
    }

    static LinearLayout buildIvoryHeader(Context ctx, Palette p, String title, String rightMeta) {
        LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 7));
        bar.setBackground(topAccentRect(p.ivory, p.accent, 0x33000000, dp(ctx, 3), dp(ctx, 1)));

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(title != null ? title : "");
        tvTitle.setTextColor(p.ink);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        tvTitle.setLetterSpacing(0.08f);
        bar.addView(tvTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (rightMeta != null && !rightMeta.isEmpty()) {
            TextView tvRight = new TextView(ctx);
            tvRight.setText(rightMeta);
            tvRight.setTextColor(Color.argb(180, 14, 14, 18));
            tvRight.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            tvRight.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            bar.addView(tvRight);
        }
        applyConsoleTypography(ctx, bar);
        return bar;
    }

    static String resolveEffectiveStyle(Context ctx, IniStore ini, boolean hasHardwarePad) {
        SharedPreferences prefs = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        String tpl = prefs.getString("pad_template", "actions").trim().toLowerCase(java.util.Locale.ROOT);
        String iniPrompts = ini != null ? ini.get("DOD3_PROMPTS", "").trim().toLowerCase(java.util.Locale.ROOT) : "";

        if ("ps3".equals(iniPrompts) || "ps4".equals(iniPrompts) || "ps5".equals(iniPrompts)
                || "xbox".equals(iniPrompts) || "switch".equals(iniPrompts)) {
            return iniPrompts;
        }
        if ("ps3".equals(tpl) || "ps4".equals(tpl) || "ps5".equals(tpl)
                || "xbox".equals(tpl) || "switch".equals(tpl)) {
            return tpl;
        }
        if (hasHardwarePad || "auto".equals(tpl)) {
            return GamepadUtils.detectConnectedPadFamily();
        }
        return "actions";
    }

    static PadPromptSet promptsForStyle(String style, boolean spanish) {
        String s = style != null ? style.toLowerCase(java.util.Locale.ROOT) : "actions";
        if ("xbox".equals(s)) {
            return new PadPromptSet("xbox", "LB", "RB", "A", "B", "Y");
        }
        if ("switch".equals(s)) {
            return new PadPromptSet("switch", "L", "R", "A", "B", "X");
        }
        if ("ps3".equals(s) || "ps4".equals(s) || "ps5".equals(s)) {
            return new PadPromptSet("ps", "L1", "R1", "\u2715", "\u25CB", "\u25B3");
        }
        return new PadPromptSet("touch",
                spanish ? "ANT" : "PREV",
                spanish ? "SIG" : "NEXT",
                spanish ? "TOCAR" : "TAP",
                spanish ? "ATR\u00C1S" : "BACK",
                spanish ? "MODO" : "MODE");
    }

    static String[][] formatFreeCamLegendPairs(String style, boolean spanish) {
        PadPromptSet set = promptsForStyle(style, spanish);
        if ("ps".equals(set.family)) {
            return new String[][] {
                { "L", spanish ? "Mover" : "Move" },
                { "R", spanish ? "Mirar" : "Look" },
                { "L2/R2", spanish ? "Altura" : "Altitude" },
                { "L1/R1", spanish ? "Velocidad" : "Speed" },
                { "\u25B3", spanish ? "TP Zero" : "TP Zero" },
                { "\u25A1", "HUD" },
                { "\u25CB", spanish ? "Congelar" : "Freeze" }
            };
        }
        if ("switch".equals(set.family)) {
            return new String[][] {
                { "L", spanish ? "Mover" : "Move" },
                { "R", spanish ? "Mirar" : "Look" },
                { "ZL/ZR", spanish ? "Altura" : "Altitude" },
                { "L/R", spanish ? "Velocidad" : "Speed" },
                { "X", spanish ? "TP Zero" : "TP Zero" },
                { "Y", "HUD" },
                { "B", spanish ? "Congelar" : "Freeze" }
            };
        }
        if ("touch".equals(set.family)) {
            return new String[][] {
                { "IZQ", spanish ? "Mover" : "Move" },
                { "DER", spanish ? "Mirar" : "Look" },
                { "WPN-/+", spanish ? "Altura" : "Altitude" },
                { "LOCK/EVD", spanish ? "Velocidad" : "Speed" },
                { "HEAVY", spanish ? "TP Zero" : "TP Zero" },
                { "LIGHT", "HUD" },
                { "GUARD", spanish ? "Congelar" : "Freeze" }
            };
        }
        return new String[][] {
            { "LS", spanish ? "Mover" : "Move" },
            { "RS", spanish ? "Mirar" : "Look" },
            { "LT/RT", spanish ? "Altura" : "Altitude" },
            { "LB/RB", spanish ? "Velocidad" : "Speed" },
            { "Y", spanish ? "TP Zero" : "TP Zero" },
            { "X", "HUD" },
            { "B", spanish ? "Congelar" : "Freeze" }
        };
    }

    static String formatFreeCamLegend(String style, boolean spanish) {
        String[][] pairs = formatFreeCamLegendPairs(style, spanish);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pairs.length; i++) {
            if (i > 0) sb.append("  |  ");
            sb.append(pairs[i][0]).append(": ").append(pairs[i][1]);
        }
        return sb.toString();
    }
}
