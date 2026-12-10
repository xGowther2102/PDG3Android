package com.pdg3android.xgowther2102;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.SparseIntArray;
import android.view.KeyEvent;

import java.util.Locale;

/**
 * Mapeo personalizable de botones fisicos de gamepad Android -> botones internos de Drakengard 3.
 * Permite reasignar los 12 botones digitales y traduce en tiempo real dentro de Dod3Activity.
 */
final class GamepadRemapper {

    private static final String PREF_PREFIX = "gp_remap_v1_";

    static final class ActionSlot {
        final int gameKeyCode;
        final String labelEs;
        final String labelEn;

        ActionSlot(int gameKeyCode, String labelEs, String labelEn) {
            this.gameKeyCode = gameKeyCode;
            this.labelEs = labelEs;
            this.labelEn = labelEn;
        }
    }

    static final ActionSlot[] SLOTS = new ActionSlot[] {
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_A,      "Saltar / Confirmar",   "Jump / Confirm"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_B,      "Bloquear / Atr\u00e1s", "Guard / Back"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_X,      "Ataque D\u00e9bil",    "Light Attack"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_Y,      "Ataque Fuerte",        "Heavy Attack"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_L1,     "Fijar Blanco",         "Lock-On"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_R1,     "Esquivar",             "Dodge"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_L2,     "Arma Anterior",        "Prev Weapon"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_R2,     "Arma Siguiente",       "Next Weapon"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_THUMBL, "Modo Intonadora (L3)", "Intoner Mode (L3)"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_THUMBR, "Centrar C\u00e1mara (R3)", "Reset Camera (R3)"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_START,  "Pausa / Men\u00fa",    "Pause Menu"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_SELECT, "Opciones / Select",    "Options / Select")
    };

    static final int[] ASSIGNABLE_KEYS = new int[] {
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BUTTON_X,
        KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_L1,
        KeyEvent.KEYCODE_BUTTON_R1,
        KeyEvent.KEYCODE_BUTTON_L2,
        KeyEvent.KEYCODE_BUTTON_R2,
        KeyEvent.KEYCODE_BUTTON_THUMBL,
        KeyEvent.KEYCODE_BUTTON_THUMBR,
        KeyEvent.KEYCODE_BUTTON_START,
        KeyEvent.KEYCODE_BUTTON_SELECT
    };

    static final class RuntimeTable {
        private final SparseIntArray physToGame = new SparseIntArray(16);

        int translate(int physicalKeyCode) {
            return physToGame.get(physicalKeyCode, physicalKeyCode);
        }

        boolean isRemapped(int physicalKeyCode) {
            return physToGame.indexOfKey(physicalKeyCode) >= 0
                    && physToGame.get(physicalKeyCode) != physicalKeyCode;
        }
    }

    private GamepadRemapper() {}

    static boolean isSupportedButtonKey(int keyCode) {
        for (int k : ASSIGNABLE_KEYS) {
            if (k == keyCode) return true;
        }
        return false;
    }

    static int getPhysicalForAction(Context ctx, int gameKeyCode) {
        SharedPreferences p = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        return p.getInt(PREF_PREFIX + gameKeyCode, gameKeyCode);
    }

    static void assignPhysicalToAction(Context ctx, int gameKeyCode, int newPhysKeyCode) {
        if (!isSupportedButtonKey(gameKeyCode) || !isSupportedButtonKey(newPhysKeyCode)) return;
        SharedPreferences p = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        int oldPhysOfTarget = p.getInt(PREF_PREFIX + gameKeyCode, gameKeyCode);

        SharedPreferences.Editor ed = p.edit();
        for (ActionSlot slot : SLOTS) {
            if (slot.gameKeyCode == gameKeyCode) continue;
            int curPhys = p.getInt(PREF_PREFIX + slot.gameKeyCode, slot.gameKeyCode);
            if (curPhys == newPhysKeyCode) {
                if (oldPhysOfTarget == slot.gameKeyCode) {
                    ed.remove(PREF_PREFIX + slot.gameKeyCode);
                } else {
                    ed.putInt(PREF_PREFIX + slot.gameKeyCode, oldPhysOfTarget);
                }
            }
        }
        if (newPhysKeyCode == gameKeyCode) {
            ed.remove(PREF_PREFIX + gameKeyCode);
        } else {
            ed.putInt(PREF_PREFIX + gameKeyCode, newPhysKeyCode);
        }
        ed.apply();
    }

    static void resetAll(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = p.edit();
        for (ActionSlot slot : SLOTS) {
            ed.remove(PREF_PREFIX + slot.gameKeyCode);
        }
        ed.apply();
    }

    static boolean hasCustomBindings(Context ctx) {
        if (ctx == null) return false;
        SharedPreferences p = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        for (ActionSlot slot : SLOTS) {
            if (p.getInt(PREF_PREFIX + slot.gameKeyCode, slot.gameKeyCode) != slot.gameKeyCode) {
                return true;
            }
        }
        return false;
    }

    static RuntimeTable loadRuntimeTable(Context ctx) {
        RuntimeTable t = new RuntimeTable();
        if (ctx == null) return t;
        SharedPreferences p = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        for (ActionSlot slot : SLOTS) {
            int phys = p.getInt(PREF_PREFIX + slot.gameKeyCode, slot.gameKeyCode);
            t.physToGame.put(phys, slot.gameKeyCode);
        }
        return t;
    }

    static String keyLabel(int keyCode, String style) {
        String s = style != null ? style.toLowerCase(Locale.ROOT) : "xbox";
        boolean isPs = "ps3".equals(s) || "ps4".equals(s) || "ps5".equals(s);
        boolean isSwitch = "switch".equals(s);

        switch (keyCode) {
            case KeyEvent.KEYCODE_BUTTON_A:
                return isPs ? "\u2715" : (isSwitch ? "B" : "A");
            case KeyEvent.KEYCODE_BUTTON_B:
                return isPs ? "\u25cb" : (isSwitch ? "A" : "B");
            case KeyEvent.KEYCODE_BUTTON_X:
                return isPs ? "\u25a1" : (isSwitch ? "Y" : "X");
            case KeyEvent.KEYCODE_BUTTON_Y:
                return isPs ? "\u25b3" : (isSwitch ? "X" : "Y");
            case KeyEvent.KEYCODE_BUTTON_L1:
                return isPs ? "L1" : (isSwitch ? "L" : "LB");
            case KeyEvent.KEYCODE_BUTTON_R1:
                return isPs ? "R1" : (isSwitch ? "R" : "RB");
            case KeyEvent.KEYCODE_BUTTON_L2:
                return isPs ? "L2" : (isSwitch ? "ZL" : "LT");
            case KeyEvent.KEYCODE_BUTTON_R2:
                return isPs ? "R2" : (isSwitch ? "ZR" : "RT");
            case KeyEvent.KEYCODE_BUTTON_THUMBL:
                return isPs || isSwitch ? "L3" : "LS";
            case KeyEvent.KEYCODE_BUTTON_THUMBR:
                return isPs || isSwitch ? "R3" : "RS";
            case KeyEvent.KEYCODE_BUTTON_START:
                return isPs ? "Options" : (isSwitch ? "+" : "Menu");
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                return isPs ? "Select" : (isSwitch ? "-" : "View");
            default:
                return KeyEvent.keyCodeToString(keyCode);
        }
    }
}
