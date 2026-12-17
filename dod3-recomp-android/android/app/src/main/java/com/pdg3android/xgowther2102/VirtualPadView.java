package com.pdg3android.xgowther2102;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import org.libsdl.app.SDLControllerManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.Locale;

/**
 * Translucent virtual gamepad overlay for Drakengard 3 with per-controller templates
 * (Action Icons [default], PS3, PS4, PS5, Xbox One/Series, Switch Pro),
 * automatic Ground <-> Dragon action icon switching, and interactive move/resize customization.
 * Registers a virtual Android joystick with SDLControllerManager so cellPad
 * sees it alongside Bluetooth/USB controllers.
 */
public class VirtualPadView extends View {

    private static final int VDEV_ID = 0x50444733; // "PDG3"
    private static final String LAYOUT_FILE_NAME = "pad_layout.cfg";
    public static final float MIN_SCALE = 0.60f;
    public static final float MAX_SCALE = 1.65f;

    public interface OnSelectionListener {
        void onControlSelected(String key, String label, float scale);
    }

    private boolean mRegistered = false;
    private boolean mVisible = true;
    private String mTemplate = "actions";
    private boolean mDragonMode = false;
    private boolean mEditorMode = false;
    private float mCamSens = 1.0f;
    private boolean mHapticsEnabled = true;
    private boolean mFreeCamEnabled = false;
    private int mFreeCamPtr = -1;
    private float mFreeCamLastX = 0f, mFreeCamLastY = 0f;
    private Runnable mOnEditRequested;
    private Runnable mOnPhotoModeRequested;
    private OnSelectionListener mSelectionListener;

    private final Paint mRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRingActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mFillActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSmallTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSelectPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mArrowPath = new Path();
    private final RectF mPillRect = new RectF();
    private final RectF mIconRect = new RectF();

    // Button / cluster kinds
    private static final int KIND_FACE_BOTTOM = 1;
    private static final int KIND_FACE_RIGHT  = 2;
    private static final int KIND_FACE_LEFT   = 3;
    private static final int KIND_FACE_TOP    = 4;
    private static final int KIND_PILL        = 5;
    private static final int KIND_DPAD_UP     = 6;
    private static final int KIND_DPAD_DOWN   = 7;
    private static final int KIND_DPAD_LEFT   = 8;
    private static final int KIND_DPAD_RIGHT  = 9;

    // Action bitmap indices (lazy loaded once when "actions" template is active)
    private static final int ACT_ATTACK_LIGHT   = 0;
    private static final int ACT_ATTACK_HEAVY   = 1;
    private static final int ACT_JUMP           = 2;
    private static final int ACT_GUARD          = 3;
    private static final int ACT_LOCKON         = 4;
    private static final int ACT_DODGE          = 5;
    private static final int ACT_WEAPON_PREV    = 6;
    private static final int ACT_WEAPON_NEXT    = 7;
    private static final int ACT_INTONER        = 8;
    private static final int ACT_MINIMAP        = 9;
    private static final int ACT_CAMERA         = 10;
    private static final int ACT_PAUSE          = 11;
    private static final int ACT_OPTIONS        = 12;
    private static final int ACT_COMBOS         = 13;
    private static final int ACT_INVENTORY      = 14;
    private static final int ACT_DRAGON_FIRE    = 15;
    private static final int ACT_DRAGON_SPECIAL = 16;
    private static final int ACT_DRAGON_ASCEND  = 17;
    private static final int ACT_DRAGON_SLAM    = 18;
    private static final int ACT_COUNT          = 19;

    private final Bitmap[] mActionBitmaps = new Bitmap[ACT_COUNT];
    private boolean mBitmapsLoaded = false;

    private static final int[] ACTION_RES_IDS = new int[] {
        R.drawable.ic_pad_act_attack_light,
        R.drawable.ic_pad_act_attack_heavy,
        R.drawable.ic_pad_act_jump,
        R.drawable.ic_pad_act_guard,
        R.drawable.ic_pad_act_lockon,
        R.drawable.ic_pad_act_dodge,
        R.drawable.ic_pad_act_weapon_prev,
        R.drawable.ic_pad_act_weapon_next,
        R.drawable.ic_pad_act_intoner,
        R.drawable.ic_pad_act_minimap,
        R.drawable.ic_pad_act_camera,
        R.drawable.ic_pad_act_pause,
        R.drawable.ic_pad_act_options,
        R.drawable.ic_pad_act_combos,
        R.drawable.ic_pad_act_inventory,
        R.drawable.ic_pad_act_dragon_fire,
        R.drawable.ic_pad_act_dragon_special,
        R.drawable.ic_pad_act_dragon_ascend,
        R.drawable.ic_pad_act_dragon_slam,
    };

    private static class Btn {
        String label;
        final int kind;
        final int keycode;
        final int keycode2; // optional second key (e.g. L3+R3 Intoner)
        int accentColor = Color.WHITE;
        int actionIconIdx = -1;
        int dragonIconIdx = -1;
        float cx, cy, r, hitHalfW, hitHalfH;
        int pointerId = -1;
        final int ctrlIdx;

        Btn(String l, int k, int kc, int kc2, int ctrlIdx) {
            label = l;
            kind = k;
            keycode = kc;
            keycode2 = kc2;
            this.ctrlIdx = ctrlIdx;
        }
    }

    // Draggable control groups (D-Pad arms 11..14 share group CTRL_DPAD)
    private static final int CTRL_LS         = 0;
    private static final int CTRL_RS         = 1;
    private static final int CTRL_DPAD       = 2;
    private static final int CTRL_CROSS      = 3;
    private static final int CTRL_CIRCLE     = 4;
    private static final int CTRL_SQUARE     = 5;
    private static final int CTRL_TRIANGLE   = 6;
    private static final int CTRL_L1         = 7;
    private static final int CTRL_R1         = 8;
    private static final int CTRL_L2         = 9;
    private static final int CTRL_R2         = 10;
    private static final int CTRL_SEL        = 11;
    private static final int CTRL_STA        = 12;
    private static final int CTRL_INT        = 13;
    private static final int CTRL_L3         = 14;
    private static final int CTRL_R3         = 15;
    private static final int CTRL_COUNT      = 16;

    private static class CtrlSpec {
        final String key;
        final int labelResId;
        boolean hasCustomPos = false;
        float nx = 0.5f;
        float ny = 0.5f;
        float scale = 1.0f;

        CtrlSpec(String key, int labelResId) {
            this.key = key;
            this.labelResId = labelResId;
        }
    }

    private final CtrlSpec[] mCtrls = new CtrlSpec[] {
        new CtrlSpec("ls",         R.string.pad_ctrl_ls),
        new CtrlSpec("rs",         R.string.pad_ctrl_rs),
        new CtrlSpec("dpad",       R.string.pad_ctrl_dpad),
        new CtrlSpec("b_cross",    R.string.pad_ctrl_cross),
        new CtrlSpec("b_circle",   R.string.pad_ctrl_circle),
        new CtrlSpec("b_square",   R.string.pad_ctrl_square),
        new CtrlSpec("b_triangle", R.string.pad_ctrl_triangle),
        new CtrlSpec("b_l1",       R.string.pad_ctrl_l1),
        new CtrlSpec("b_r1",       R.string.pad_ctrl_r1),
        new CtrlSpec("b_l2",       R.string.pad_ctrl_l2),
        new CtrlSpec("b_r2",       R.string.pad_ctrl_r2),
        new CtrlSpec("b_sel",      R.string.pad_ctrl_sel),
        new CtrlSpec("b_sta",      R.string.pad_ctrl_sta),
        new CtrlSpec("b_int",      R.string.pad_ctrl_int),
        new CtrlSpec("b_l3",       R.string.pad_ctrl_l3),
        new CtrlSpec("b_r3",       R.string.pad_ctrl_r3),
    };

    private final Btn[] mBtns = new Btn[] {
        new Btn("X",    KIND_FACE_BOTTOM, KeyEvent.KEYCODE_BUTTON_A, 0, CTRL_CROSS),
        new Btn("O",    KIND_FACE_RIGHT,  KeyEvent.KEYCODE_BUTTON_B, 0, CTRL_CIRCLE),
        new Btn("□",    KIND_FACE_LEFT,   KeyEvent.KEYCODE_BUTTON_X, 0, CTRL_SQUARE),
        new Btn("△",    KIND_FACE_TOP,    KeyEvent.KEYCODE_BUTTON_Y, 0, CTRL_TRIANGLE),
        new Btn("L1",   KIND_PILL,        KeyEvent.KEYCODE_BUTTON_L1, 0, CTRL_L1),
        new Btn("R1",   KIND_PILL,        KeyEvent.KEYCODE_BUTTON_R1, 0, CTRL_R1),
        new Btn("L2",   KIND_PILL,        KeyEvent.KEYCODE_BUTTON_L2, 0, CTRL_L2),
        new Btn("R2",   KIND_PILL,        KeyEvent.KEYCODE_BUTTON_R2, 0, CTRL_R2),
        new Btn("SEL",  KIND_PILL,        KeyEvent.KEYCODE_BUTTON_SELECT, 0, CTRL_SEL),
        new Btn("STA",  KIND_PILL,        KeyEvent.KEYCODE_BUTTON_START, 0, CTRL_STA),
        new Btn("INT",  KIND_PILL,        KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR, CTRL_INT),
        new Btn("UP",   KIND_DPAD_UP,     KeyEvent.KEYCODE_DPAD_UP, 0, CTRL_DPAD),
        new Btn("DN",   KIND_DPAD_DOWN,   KeyEvent.KEYCODE_DPAD_DOWN, 0, CTRL_DPAD),
        new Btn("LT",   KIND_DPAD_LEFT,   KeyEvent.KEYCODE_DPAD_LEFT, 0, CTRL_DPAD),
        new Btn("RT",   KIND_DPAD_RIGHT,  KeyEvent.KEYCODE_DPAD_RIGHT, 0, CTRL_DPAD),
        new Btn("L3",   KIND_PILL,        KeyEvent.KEYCODE_BUTTON_THUMBL, 0, CTRL_L3),
        new Btn("R3",   KIND_PILL,        KeyEvent.KEYCODE_BUTTON_THUMBR, 0, CTRL_R3),
    };

    private float mToggleCx, mToggleCy, mToggleR;
    private float mEditCx, mEditCy, mEditR;
    private float mCamCx, mCamCy, mCamR;
    private boolean mHudVisible = false;
    private int mHudPerfPos = Dod3Activity.PERF_POS_LEFT;
    private int mHudLeftPx = 0, mHudRightPx = 0, mHudBottomPx = 0;
    private float mLsCx, mLsCy, mLsR, mLsDx, mLsDy;
    private int mLsPtr = -1;
    private float mRsCx, mRsCy, mRsR, mRsDx, mRsDy;
    private int mRsPtr = -1;
    private final Runnable mFreeCamZeroRunnable = () -> {
        if (mFreeCamPtr != -1 && mRsPtr == -1 && mRegistered) {
            SDLControllerManager.onNativeJoy(VDEV_ID, 2, 0f);
            SDLControllerManager.onNativeJoy(VDEV_ID, 3, 0f);
        }
    };
    private float mDpadCx, mDpadCy, mDpadRadius;

    // Editor interaction state
    private int mSelectedCtrl = CTRL_SQUARE;
    private int mDragPtr = -1;
    private float mDragOffX = 0f, mDragOffY = 0f;

    public VirtualPadView(Context ctx) {
        super(ctx);
        mRingPaint.setStyle(Paint.Style.STROKE);
        mRingPaint.setStrokeWidth(3f);

        mRingActivePaint.setStyle(Paint.Style.STROKE);
        mRingActivePaint.setStrokeWidth(4f);

        mFillPaint.setStyle(Paint.Style.FILL);
        mFillActivePaint.setStyle(Paint.Style.FILL);

        mTextPaint.setTextAlign(Paint.Align.CENTER);
        mTextPaint.setFakeBoldText(true);

        mSmallTextPaint.setColor(Color.argb(230, 240, 242, 248));
        mSmallTextPaint.setTextAlign(Paint.Align.CENTER);
        mSmallTextPaint.setFakeBoldText(true);

        mGlyphPaint.setStyle(Paint.Style.STROKE);
        mGlyphPaint.setStrokeCap(Paint.Cap.ROUND);
        mGlyphPaint.setStrokeJoin(Paint.Join.ROUND);

        mGridPaint.setStyle(Paint.Style.STROKE);
        mGridPaint.setColor(Color.argb(42, 180, 200, 240));
        mGridPaint.setStrokeWidth(1.5f);

        mSelectPaint.setStyle(Paint.Style.STROKE);
        mSelectPaint.setColor(Color.rgb(255, 208, 92));
        mSelectPaint.setStrokeWidth(4f);

        // Assign semantic icon indices to buttons
        mBtns[0].actionIconIdx = ACT_JUMP;          mBtns[0].dragonIconIdx = ACT_DRAGON_ASCEND;
        mBtns[1].actionIconIdx = ACT_GUARD;         mBtns[1].dragonIconIdx = ACT_DRAGON_SLAM;
        mBtns[2].actionIconIdx = ACT_ATTACK_LIGHT;  mBtns[2].dragonIconIdx = ACT_DRAGON_FIRE;
        mBtns[3].actionIconIdx = ACT_ATTACK_HEAVY;  mBtns[3].dragonIconIdx = ACT_DRAGON_SPECIAL;
        mBtns[4].actionIconIdx = ACT_LOCKON;
        mBtns[5].actionIconIdx = ACT_DODGE;
        mBtns[6].actionIconIdx = ACT_WEAPON_PREV;
        mBtns[7].actionIconIdx = ACT_WEAPON_NEXT;
        mBtns[8].actionIconIdx = ACT_OPTIONS;
        mBtns[9].actionIconIdx = ACT_PAUSE;
        mBtns[10].actionIconIdx = ACT_INTONER;
        mBtns[11].actionIconIdx = ACT_COMBOS;
        mBtns[12].actionIconIdx = ACT_INVENTORY;
        mBtns[15].actionIconIdx = ACT_MINIMAP;
        mBtns[16].actionIconIdx = ACT_CAMERA;

        reloadCustomLayout();
        applyTemplateVisuals();
    }

    private void ensureBitmapsLoaded() {
        if (mBitmapsLoaded) return;
        mBitmapsLoaded = true;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inScaled = false;
        for (int i = 0; i < ACT_COUNT; i++) {
            try {
                mActionBitmaps[i] = BitmapFactory.decodeResource(getResources(), ACTION_RES_IDS[i], opts);
            } catch (Throwable ignored) {
                mActionBitmaps[i] = null;
            }
        }
    }

    public void setPadConfig(boolean visible, float opacity) {
        mVisible = visible;
        setAlpha(Math.max(0.25f, Math.min(1.0f, opacity)));
        invalidate();
    }

    public void setOnEditRequestedListener(Runnable listener) {
        mOnEditRequested = listener;
        invalidate();
    }

    public void setOnPhotoModeRequestedListener(Runnable listener) {
        mOnPhotoModeRequested = listener;
        invalidate();
    }

    public void setOnSelectionListener(OnSelectionListener listener) {
        mSelectionListener = listener;
        if (mEditorMode && listener != null) {
            CtrlSpec s = mCtrls[mSelectedCtrl];
            listener.onControlSelected(s.key, getContext().getString(s.labelResId), s.scale);
        }
    }

    public void setEditMode(boolean enabled) {
        if (mEditorMode == enabled) return;
        mEditorMode = enabled;
        mDragPtr = -1;
        resetTouches();
        if (enabled) {
            mVisible = true;
            if (mSelectionListener != null) {
                CtrlSpec s = mCtrls[mSelectedCtrl];
                mSelectionListener.onControlSelected(s.key, getContext().getString(s.labelResId), s.scale);
            }
        }
        invalidate();
    }

    public boolean isEditMode() {
        return mEditorMode;
    }

    public void setSelectedScale(float scale) {
        CtrlSpec s = mCtrls[mSelectedCtrl];
        s.scale = clamp(scale, MIN_SCALE, MAX_SCALE);
        if (getWidth() > 0 && getHeight() > 0) {
            applyTemplateLayout(getWidth(), getHeight());
        }
        invalidate();
    }

    public float getSelectedScale() {
        return mCtrls[mSelectedCtrl].scale;
    }

    public String getSelectedLabel() {
        return getContext().getString(mCtrls[mSelectedCtrl].labelResId);
    }

    public void resetCustomLayout() {
        for (CtrlSpec s : mCtrls) {
            s.hasCustomPos = false;
            s.nx = 0.5f;
            s.ny = 0.5f;
            s.scale = 1.0f;
        }
        if (getWidth() > 0 && getHeight() > 0) {
            applyTemplateLayout(getWidth(), getHeight());
        }
        if (mSelectionListener != null) {
            CtrlSpec s = mCtrls[mSelectedCtrl];
            mSelectionListener.onControlSelected(s.key, getContext().getString(s.labelResId), s.scale);
        }
        invalidate();
    }

    public void saveCustomLayout() {
        File f = new File(getContext().getFilesDir(), LAYOUT_FILE_NAME);
        StringBuilder sb = new StringBuilder();
        for (CtrlSpec s : mCtrls) {
            if (s.hasCustomPos || Math.abs(s.scale - 1.0f) > 0.005f) {
                if (s.hasCustomPos) {
                    sb.append(String.format(Locale.US, "%s=%.5f,%.5f,%.3f\n", s.key, s.nx, s.ny, s.scale));
                } else {
                    sb.append(String.format(Locale.US, "%s=auto,auto,%.3f\n", s.key, s.scale));
                }
            }
        }
        if (sb.length() == 0) {
            if (f.exists()) f.delete();
            return;
        }
        try (FileWriter fw = new FileWriter(f, false)) {
            fw.write(sb.toString());
        } catch (Throwable ignored) {}
    }

    public void reloadCustomLayout() {
        for (CtrlSpec s : mCtrls) {
            s.hasCustomPos = false;
            s.nx = 0.5f;
            s.ny = 0.5f;
            s.scale = 1.0f;
        }
        File f = new File(getContext().getFilesDir(), LAYOUT_FILE_NAME);
        if (f.isFile()) {
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    int eq = line.indexOf('=');
                    if (eq <= 0) continue;
                    String key = line.substring(0, eq).trim();
                    String[] parts = line.substring(eq + 1).trim().split(",");
                    if (parts.length < 3) continue;
                    for (CtrlSpec s : mCtrls) {
                        if (!s.key.equals(key)) continue;
                        if (!"auto".equals(parts[0]) && !"auto".equals(parts[1])) {
                            s.nx = clamp(Float.parseFloat(parts[0]), 0.03f, 0.97f);
                            s.ny = clamp(Float.parseFloat(parts[1]), 0.04f, 0.96f);
                            s.hasCustomPos = true;
                        }
                        s.scale = clamp(Float.parseFloat(parts[2]), MIN_SCALE, MAX_SCALE);
                        break;
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (getWidth() > 0 && getHeight() > 0) {
            applyTemplateLayout(getWidth(), getHeight());
            invalidate();
        }
    }

    public void setDragonMode(boolean dragon) {
        if (mDragonMode == dragon) return;
        mDragonMode = dragon;
        if (mTemplate.equals("actions")) {
            invalidate();
        }
    }

    public void resetTouches() {
        boolean changed = false;
        if (mLsPtr != -1 || mLsDx != 0f || mLsDy != 0f) {
            mLsPtr = -1;
            mLsDx = 0f;
            mLsDy = 0f;
            if (mRegistered) {
                SDLControllerManager.onNativeJoy(VDEV_ID, 0, 0f);
                SDLControllerManager.onNativeJoy(VDEV_ID, 1, 0f);
            }
            changed = true;
        }
        if (mRsPtr != -1 || mRsDx != 0f || mRsDy != 0f) {
            mRsPtr = -1;
            mRsDx = 0f;
            mRsDy = 0f;
            if (mRegistered) {
                SDLControllerManager.onNativeJoy(VDEV_ID, 2, 0f);
                SDLControllerManager.onNativeJoy(VDEV_ID, 3, 0f);
            }
            changed = true;
        }
        if (mFreeCamPtr != -1) {
            mFreeCamPtr = -1;
            removeCallbacks(mFreeCamZeroRunnable);
            if (mRegistered && mRsPtr == -1) {
                SDLControllerManager.onNativeJoy(VDEV_ID, 2, 0f);
                SDLControllerManager.onNativeJoy(VDEV_ID, 3, 0f);
            }
            changed = true;
        }
        for (Btn b : mBtns) {
            if (b.pointerId != -1) {
                b.pointerId = -1;
                sendBtn(b, false);
                changed = true;
            }
        }
        if (mRegistered) {
            SDLControllerManager.onNativeJoy(VDEV_ID, 4, -1.0f);
            SDLControllerManager.onNativeJoy(VDEV_ID, 5, -1.0f);
        }
        if (changed) invalidate();
    }

    public void setPadTemplate(String template) {
        String norm = (template == null) ? "actions" : template.trim().toLowerCase();
        if (!norm.equals("actions") && !norm.equals("ps3") && !norm.equals("ps4") && !norm.equals("ps5")
                && !norm.equals("xbox") && !norm.equals("switch")) {
            norm = "actions";
        }
        mTemplate = norm;
        if (mTemplate.equals("actions")) {
            ensureBitmapsLoaded();
        }
        applyTemplateVisuals();
        if (getWidth() > 0 && getHeight() > 0) {
            applyTemplateLayout(getWidth(), getHeight());
        }
        invalidate();
    }

    private void applyTemplateVisuals() {
        switch (mTemplate) {
            case "actions":
                ensureBitmapsLoaded();
                mFillPaint.setColor(Color.argb(84, 15, 18, 26));
                mFillActivePaint.setColor(Color.argb(160, 224, 52, 82));
                mRingPaint.setColor(Color.argb(160, 200, 210, 232));
                mRingActivePaint.setColor(Color.rgb(255, 118, 138));
                setPsFaceColors();
                mBtns[4].label = "LOCK"; mBtns[4].accentColor = Color.rgb(255, 208, 92);
                mBtns[5].label = "EVD";  mBtns[5].accentColor = Color.rgb(79, 206, 248);
                mBtns[6].label = "WPN-"; mBtns[6].accentColor = Color.rgb(255, 112, 130);
                mBtns[7].label = "WPN+"; mBtns[7].accentColor = Color.rgb(255, 112, 130);
                mBtns[8].label = "OPT";  mBtns[8].accentColor = Color.rgb(210, 216, 230);
                mBtns[9].label = "MENU"; mBtns[9].accentColor = Color.rgb(210, 216, 230);
                mBtns[10].label = "INT"; mBtns[10].accentColor = Color.rgb(255, 56, 92);
                mBtns[15].label = "MAP"; mBtns[15].accentColor = Color.rgb(138, 206, 255);
                mBtns[16].label = "CAM"; mBtns[16].accentColor = Color.rgb(138, 206, 255);
                break;

            case "xbox":
                mFillPaint.setColor(Color.argb(72, 18, 22, 20));
                mFillActivePaint.setColor(Color.argb(150, 38, 138, 66));
                mRingPaint.setColor(Color.argb(150, 185, 225, 195));
                mRingActivePaint.setColor(Color.rgb(102, 220, 128));
                mBtns[0].label = "A"; mBtns[0].accentColor = Color.rgb(76, 175, 80);
                mBtns[1].label = "B"; mBtns[1].accentColor = Color.rgb(229, 57, 53);
                mBtns[2].label = "X"; mBtns[2].accentColor = Color.rgb(33, 150, 243);
                mBtns[3].label = "Y"; mBtns[3].accentColor = Color.rgb(251, 192, 45);
                mBtns[4].label = "LB"; mBtns[5].label = "RB";
                mBtns[6].label = "LT"; mBtns[7].label = "RT";
                mBtns[8].label = "VIEW"; mBtns[9].label = "MENU"; mBtns[10].label = "LS+RS";
                mBtns[15].label = "LS"; mBtns[16].label = "RS";
                resetUtilityAccents();
                break;

            case "switch":
                mFillPaint.setColor(Color.argb(72, 22, 22, 28));
                mFillActivePaint.setColor(Color.argb(150, 210, 45, 55));
                mRingPaint.setColor(Color.argb(150, 225, 225, 232));
                mRingActivePaint.setColor(Color.rgb(255, 82, 82));
                // Positional layout: bottom = B, right = A, left = Y, top = X
                mBtns[0].label = "B"; mBtns[0].accentColor = Color.rgb(230, 230, 238);
                mBtns[1].label = "A"; mBtns[1].accentColor = Color.rgb(255, 92, 92);
                mBtns[2].label = "Y"; mBtns[2].accentColor = Color.rgb(230, 230, 238);
                mBtns[3].label = "X"; mBtns[3].accentColor = Color.rgb(79, 195, 247);
                mBtns[4].label = "L";  mBtns[5].label = "R";
                mBtns[6].label = "ZL"; mBtns[7].label = "ZR";
                mBtns[8].label = "－"; mBtns[9].label = "＋"; mBtns[10].label = "L3+R3";
                mBtns[15].label = "L3"; mBtns[16].label = "R3";
                resetUtilityAccents();
                break;

            case "ps4":
                mFillPaint.setColor(Color.argb(70, 16, 20, 34));
                mFillActivePaint.setColor(Color.argb(150, 54, 118, 230));
                mRingPaint.setColor(Color.argb(155, 118, 172, 255));
                mRingActivePaint.setColor(Color.rgb(110, 178, 255));
                setPsFaceColors();
                mBtns[4].label = "L1"; mBtns[5].label = "R1";
                mBtns[6].label = "L2"; mBtns[7].label = "R2";
                mBtns[8].label = "SHR"; mBtns[9].label = "OPT"; mBtns[10].label = "L3+R3";
                mBtns[15].label = "L3"; mBtns[16].label = "R3";
                resetUtilityAccents();
                break;

            case "ps5":
                mFillPaint.setColor(Color.argb(75, 26, 30, 40));
                mFillActivePaint.setColor(Color.argb(150, 88, 165, 245));
                mRingPaint.setColor(Color.argb(165, 210, 232, 255));
                mRingActivePaint.setColor(Color.rgb(160, 224, 255));
                setPsFaceColors();
                mBtns[4].label = "L1"; mBtns[5].label = "R1";
                mBtns[6].label = "L2"; mBtns[7].label = "R2";
                mBtns[8].label = "CRE"; mBtns[9].label = "OPT"; mBtns[10].label = "L3+R3";
                mBtns[15].label = "L3"; mBtns[16].label = "R3";
                resetUtilityAccents();
                break;

            default: // ps3
                mFillPaint.setColor(Color.argb(66, 20, 20, 28));
                mFillActivePaint.setColor(Color.argb(145, 210, 40, 60));
                mRingPaint.setColor(Color.argb(145, 255, 255, 255));
                mRingActivePaint.setColor(Color.rgb(245, 92, 108));
                setPsFaceColors();
                mBtns[4].label = "L1"; mBtns[5].label = "R1";
                mBtns[6].label = "L2"; mBtns[7].label = "R2";
                mBtns[8].label = "SEL"; mBtns[9].label = "STA"; mBtns[10].label = "L3+R3";
                mBtns[15].label = "L3"; mBtns[16].label = "R3";
                resetUtilityAccents();
                break;
        }
    }

    private void resetUtilityAccents() {
        for (int i = 4; i <= 10; i++) mBtns[i].accentColor = Color.WHITE;
        mBtns[15].accentColor = Color.WHITE;
        mBtns[16].accentColor = Color.WHITE;
    }

    private void setPsFaceColors() {
        mBtns[0].label = "✕"; mBtns[0].accentColor = Color.rgb(91, 155, 255);  // Cross / Jump
        mBtns[1].label = "○"; mBtns[1].accentColor = Color.rgb(255, 90, 95);   // Circle / Guard
        mBtns[2].label = "□"; mBtns[2].accentColor = Color.rgb(240, 114, 182); // Square / Light Atk
        mBtns[3].label = "△"; mBtns[3].accentColor = Color.rgb(76, 217, 100);  // Triangle / Heavy Atk
    }

    private void ensureRegistered() {
        if (mRegistered) return;
        try {
            SDLControllerManager.nativeAddJoystick(
                    VDEV_ID, "DOD3 Virtual Pad", "Virtual Pad",
                    0x054C, 0x05C4, false, 0xFFFFFFFF, 6, 0x3F, 0, 0);
            SDLControllerManager.onNativeJoy(VDEV_ID, 4, -1.0f);
            SDLControllerManager.onNativeJoy(VDEV_ID, 5, -1.0f);
            mRegistered = true;
        } catch (Throwable ignored) {
            // Native library may still be initializing; retry on next touch.
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        applyTemplateLayout(w, h);
    }

    private void applyTemplateLayout(int w, int h) {
        float u = Math.min(w, h) / 100f;
        mRingPaint.setStrokeWidth(Math.max(2f, u * 0.28f));
        mRingActivePaint.setStrokeWidth(Math.max(3f, u * 0.42f));
        mGlyphPaint.setStrokeWidth(Math.max(3f, u * 0.45f));
        mTextPaint.setTextSize(u * 4.0f);
        mSmallTextPaint.setTextSize(u * 2.9f);
        mSelectPaint.setStrokeWidth(Math.max(3f, u * 0.42f));

        updateTopUtilityButtons(w, h);

        boolean asymmetric = mTemplate.equals("xbox") || mTemplate.equals("switch");
        boolean isActions = mTemplate.equals("actions");

        // --- 1. Compute responsive defaults clear of Zero's HP bar, Minimap, & Enemy HP bar ---
        float lsDefCx, lsDefCy, lsDefR;
        float dpadDefCx, dpadDefCy, drDef, ddDef;
        float l3DefCx, l3DefCy;

        if (asymmetric) {
            lsDefR = u * 12.6f; lsDefCx = u * 18.0f; lsDefCy = u * 43.0f;
            dpadDefCx = u * 23.5f; dpadDefCy = h - u * 20.5f; drDef = u * 4.3f; ddDef = u * 8.4f;
            l3DefCx = u * 36.5f; l3DefCy = u * 44.0f;
        } else {
            // Left bezel kept clear of perf HUD (top) and HP flower (u*16..45 @ y=8..20u)
            lsDefR = u * 12.8f; lsDefCx = u * 18.5f; lsDefCy = h - u * 23.0f;
            dpadDefCx = u * 24.5f; dpadDefCy = u * 43.0f; drDef = u * 4.3f; ddDef = u * 8.4f;
            l3DefCx = u * 37.5f; l3DefCy = h - u * 13.0f;
        }

        // Right Stick raised cleanly above Enemy HP bar (bottom-right)
        float rsDefR = u * 10.4f;
        float rsDefCx = w - u * 54.0f;
        float rsDefCy = h - u * 34.5f;

        // Right-side face buttons cluster
        float fx = w - u * 22.0f, fy = h - u * 26.5f, fr = u * 6.4f, fd = u * 12.2f;

        // Apply custom center & scale overrides cleanly per control group
        mLsR = lsDefR * mCtrls[CTRL_LS].scale;
        mLsCx = mCtrls[CTRL_LS].hasCustomPos ? clamp(mCtrls[CTRL_LS].nx * w, mLsR, w - mLsR) : lsDefCx;
        mLsCy = mCtrls[CTRL_LS].hasCustomPos ? clamp(mCtrls[CTRL_LS].ny * h, mLsR, h - mLsR) : lsDefCy;

        mRsR = rsDefR * mCtrls[CTRL_RS].scale;
        mRsCx = mCtrls[CTRL_RS].hasCustomPos ? clamp(mCtrls[CTRL_RS].nx * w, mRsR, w - mRsR) : rsDefCx;
        mRsCy = mCtrls[CTRL_RS].hasCustomPos ? clamp(mCtrls[CTRL_RS].ny * h, mRsR, h - mRsR) : rsDefCy;

        float dpadScale = mCtrls[CTRL_DPAD].scale;
        float dr = drDef * dpadScale;
        float dd = ddDef * dpadScale;
        mDpadRadius = dd + dr;
        mDpadCx = mCtrls[CTRL_DPAD].hasCustomPos ? clamp(mCtrls[CTRL_DPAD].nx * w, mDpadRadius, w - mDpadRadius) : dpadDefCx;
        mDpadCy = mCtrls[CTRL_DPAD].hasCustomPos ? clamp(mCtrls[CTRL_DPAD].ny * h, mDpadRadius, h - mDpadRadius) : dpadDefCy;
        setBtn(11, mDpadCx, mDpadCy - dd, dr);
        setBtn(12, mDpadCx, mDpadCy + dd, dr);
        setBtn(13, mDpadCx - dd, mDpadCy, dr);
        setBtn(14, mDpadCx + dd, mDpadCy, dr);

        // Face buttons (Square slightly larger as primary Light Attack in Action mode)
        placeCircleBtn(0, w, h, fx, fy + fd, fr);                                     // Cross / Jump
        placeCircleBtn(1, w, h, fx + fd, fy, fr);                                     // Circle / Guard
        placeCircleBtn(2, w, h, fx - fd, fy + u * 0.8f, isActions ? fr * 1.10f : fr); // Square / Light Atk
        placeCircleBtn(3, w, h, fx, fy - fd, fr);                                     // Triangle / Heavy Atk

        // Left Shoulders (far left bezel below Perf HUD & left of HP flower)
        if (isActions) {
            placeCircleBtn(4, w, h, u * 8.5f, u * 18.0f, u * 5.2f);        // L1 Lock-On
            placeCircleBtn(6, w, h, u * 8.5f, u * 30.5f, u * 4.8f);        // L2 Prev Wpn
            placeCircleBtn(7, w, h, w - u * 9.5f, u * 18.5f, u * 5.0f);    // R2 Next Wpn
            placeCircleBtn(10, w, h, w - u * 9.5f, u * 32.0f, u * 5.4f);   // L3+R3 Intoner
            placeCircleBtn(5, w, h, w - u * 9.5f, h - u * 46.5f, u * 5.6f);// R1 Evade
            placeCircleBtn(8, w, h, w * 0.435f, h - u * 7.8f, u * 4.3f);   // SELECT Options
            placeCircleBtn(9, w, h, w * 0.565f, h - u * 7.8f, u * 4.3f);   // START Menu
            placeCircleBtn(15, w, h, l3DefCx, l3DefCy, u * 4.4f);          // L3 Minimap
            placeCircleBtn(16, w, h, w - u * 37.5f, h - u * 44.5f, u * 4.4f); // R3 Recenter Cam
        } else {
            placePillBtn(4, w, h, u * 10.0f, u * 20.0f, u * 7.6f, u * 4.4f);
            placePillBtn(6, w, h, u * 10.0f, u * 31.5f, u * 7.4f, u * 4.3f);
            placePillBtn(7, w, h, w - u * 10.0f, u * 18.0f, u * 7.4f, u * 4.3f);
            placePillBtn(10, w, h, w - u * 10.0f, u * 30.5f, u * 7.4f, u * 4.2f);
            placePillBtn(5, w, h, w - u * 10.0f, h - u * 46.0f, u * 7.8f, u * 4.5f);
            placePillBtn(8, w, h, w * 0.43f, h - u * 7.8f, u * 6.8f, u * 3.8f);
            placePillBtn(9, w, h, w * 0.57f, h - u * 7.8f, u * 6.8f, u * 3.8f);
            placePillBtn(15, w, h, l3DefCx, l3DefCy, u * 6.0f, u * 3.7f);
            placePillBtn(16, w, h, w - u * 37.5f, h - u * 44.5f, u * 6.0f, u * 3.7f);
        }
    }

    public void setPerfHudBounds(boolean visible, int perfPos, int leftPx, int rightPx, int bottomPx) {
        if (mHudVisible == visible && mHudPerfPos == perfPos
                && Math.abs(mHudLeftPx - leftPx) <= 3
                && Math.abs(mHudRightPx - rightPx) <= 3
                && Math.abs(mHudBottomPx - bottomPx) <= 3) {
            return;
        }
        mHudVisible = visible;
        mHudPerfPos = perfPos;
        mHudLeftPx = leftPx;
        mHudRightPx = rightPx;
        mHudBottomPx = bottomPx;
        if (getWidth() > 0 && getHeight() > 0) {
            updateTopUtilityButtons(getWidth(), getHeight());
            invalidate();
        }
    }

    private void updateTopUtilityButtons(int w, int h) {
        if (w <= 0 || h <= 0) return;
        float u = Math.min(w, h) / 100f;
        mToggleR = u * 3.8f;
        mEditR   = u * 3.5f;
        mCamR    = u * 3.5f;
        float spacing = u * 9.5f;
        float topY = u * 6.0f;
        float hudBottom = mHudBottomPx > 0 ? mHudBottomPx : (u * 8.5f);
        float belowHudY = Math.max(u * 13.0f, hudBottom + mToggleR + u * 1.6f);

        if (!mHudVisible) {
            mEditCx = w * 0.50f;
            mToggleCx = mEditCx - spacing;
            mCamCx = mEditCx + spacing;
            mToggleCy = mEditCy = mCamCy = topY;
            return;
        }

        if (mHudPerfPos == Dod3Activity.PERF_POS_CENTER) {
            mEditCx = w * 0.50f;
            mToggleCx = mEditCx - spacing;
            mCamCx = mEditCx + spacing;
            mToggleCy = mEditCy = mCamCy = belowHudY;
            return;
        }

        if (mHudPerfPos == Dod3Activity.PERF_POS_RIGHT) {
            float hudLeft = mHudLeftPx > 0 ? mHudLeftPx : (w * 0.50f);
            float endX = Math.min(w * 0.44f, hudLeft - mCamR - u * 2.4f);
            if (endX - 2f * spacing - mToggleR >= u * 18.0f) {
                mCamCx = endX;
                mEditCx = endX - spacing;
                mToggleCx = endX - 2f * spacing;
                mToggleCy = mEditCy = mCamCy = topY;
            } else {
                mEditCx = w * 0.50f;
                mToggleCx = mEditCx - spacing;
                mCamCx = mEditCx + spacing;
                mToggleCy = mEditCy = mCamCy = belowHudY;
            }
            return;
        }

        // Default: PERF_POS_LEFT
        float startX = Math.max(w * 0.56f, mHudRightPx + mToggleR + u * 2.4f);
        if (startX + 2f * spacing + mCamR <= w - u * 18.0f) {
            mToggleCx = startX;
            mEditCx = startX + spacing;
            mCamCx = startX + 2f * spacing;
            mToggleCy = mEditCy = mCamCy = topY;
        } else {
            mEditCx = w * 0.50f;
            mToggleCx = mEditCx - spacing;
            mCamCx = mEditCx + spacing;
            mToggleCy = mEditCy = mCamCy = belowHudY;
        }
    }

    private void placeCircleBtn(int btnIdx, int w, int h, float defCx, float defCy, float defR) {
        CtrlSpec spec = mCtrls[mBtns[btnIdx].ctrlIdx];
        float r = defR * spec.scale;
        float cx = spec.hasCustomPos ? clamp(spec.nx * w, r, w - r) : defCx;
        float cy = spec.hasCustomPos ? clamp(spec.ny * h, r, h - r) : defCy;
        setBtn(btnIdx, cx, cy, r);
    }

    private void placePillBtn(int btnIdx, int w, int h, float defCx, float defCy, float defHw, float defHh) {
        CtrlSpec spec = mCtrls[mBtns[btnIdx].ctrlIdx];
        float hw = defHw * spec.scale;
        float hh = defHh * spec.scale;
        float cx = spec.hasCustomPos ? clamp(spec.nx * w, hw, w - hw) : defCx;
        float cy = spec.hasCustomPos ? clamp(spec.ny * h, hh, h - hh) : defCy;
        setPill(btnIdx, cx, cy, hw, hh);
    }

    private void setBtn(int i, float cx, float cy, float r) {
        mBtns[i].cx = cx; mBtns[i].cy = cy; mBtns[i].r = r;
        mBtns[i].hitHalfW = r * 1.25f;
        mBtns[i].hitHalfH = r * 1.25f;
    }

    private void setPill(int i, float cx, float cy, float hw, float hh) {
        mBtns[i].cx = cx; mBtns[i].cy = cy;
        mBtns[i].r = hh;
        mBtns[i].hitHalfW = hw;
        mBtns[i].hitHalfH = hh;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (mEditorMode) {
            drawEditorGrid(c);
        } else {
            // Tiny PAD visibility toggle (and CAM + Edit shortcuts when visible)
            c.drawCircle(mToggleCx, mToggleCy, mToggleR, mFillPaint);
            c.drawCircle(mToggleCx, mToggleCy, mToggleR, mRingPaint);
            c.drawText(mVisible ? "PAD" : "+PAD",
                    mToggleCx, mToggleCy + mSmallTextPaint.getTextSize() * 0.35f, mSmallTextPaint);
            if (mVisible && mOnPhotoModeRequested != null) {
                c.drawCircle(mCamCx, mCamCy, mCamR, mFillPaint);
                c.drawCircle(mCamCx, mCamCy, mCamR, mRingPaint);
                c.drawText("CAM", mCamCx, mCamCy + mSmallTextPaint.getTextSize() * 0.35f, mSmallTextPaint);
            }
            if (mVisible && mOnEditRequested != null) {
                c.drawCircle(mEditCx, mEditCy, mEditR, mFillPaint);
                c.drawCircle(mEditCx, mEditCy, mEditR, mRingPaint);
                c.drawText("✎", mEditCx, mEditCy + mSmallTextPaint.getTextSize() * 0.38f, mSmallTextPaint);
            }
        }
        if (!mVisible && !mEditorMode) return;

        // Sticks
        drawStick(c, mLsCx, mLsCy, mLsR, mLsDx, mLsDy, mLsPtr != -1);
        drawStick(c, mRsCx, mRsCy, mRsR, mRsDx, mRsDy, mRsPtr != -1);

        boolean isActions = mTemplate.equals("actions");
        boolean psSymbols = mTemplate.equals("ps3") || mTemplate.equals("ps4") || mTemplate.equals("ps5");

        for (int idx = 0; idx < mBtns.length; idx++) {
            Btn b = mBtns[idx];
            boolean pressed = !mEditorMode && b.pointerId != -1;
            Paint fill = pressed ? mFillActivePaint : mFillPaint;
            Paint ring = pressed ? mRingActivePaint : mRingPaint;

            if (isActions) {
                drawActionButton(c, b, fill, ring, pressed);
            } else if (b.kind == KIND_PILL) {
                float hw = b.hitHalfW;
                float hh = b.hitHalfH;
                mPillRect.set(b.cx - hw, b.cy - hh, b.cx + hw, b.cy + hh);
                c.drawRoundRect(mPillRect, hh, hh, fill);
                c.drawRoundRect(mPillRect, hh, hh, ring);
                float oldSize = mSmallTextPaint.getTextSize();
                mSmallTextPaint.setTextSize(Math.min(oldSize * 1.15f, hh * 0.72f));
                c.drawText(b.label, b.cx, b.cy + mSmallTextPaint.getTextSize() * 0.35f, mSmallTextPaint);
                mSmallTextPaint.setTextSize(oldSize);
            } else if (b.kind >= KIND_DPAD_UP && b.kind <= KIND_DPAD_RIGHT) {
                c.drawCircle(b.cx, b.cy, b.r, fill);
                c.drawCircle(b.cx, b.cy, b.r, ring);
                drawDpadArrow(c, b);
            } else {
                c.drawCircle(b.cx, b.cy, b.r, fill);
                int savedStrokeColor = ring.getColor();
                ring.setColor(pressed ? Color.WHITE : Color.argb(175, Color.red(b.accentColor),
                        Color.green(b.accentColor), Color.blue(b.accentColor)));
                c.drawCircle(b.cx, b.cy, b.r, ring);
                ring.setColor(savedStrokeColor);

                if (psSymbols) {
                    drawPsGlyph(c, b);
                } else {
                    float oldFace = mTextPaint.getTextSize();
                    mTextPaint.setColor(b.accentColor);
                    mTextPaint.setTextSize(b.r * 0.92f);
                    c.drawText(b.label, b.cx, b.cy + mTextPaint.getTextSize() * 0.35f, mTextPaint);
                    mTextPaint.setTextSize(oldFace);
                }
            }
        }

        if (mEditorMode) {
            drawSelectionHighlight(c);
        }
    }

    private void drawActionButton(Canvas c, Btn b, Paint fill, Paint ring, boolean pressed) {
        c.drawCircle(b.cx, b.cy, b.r, fill);
        int savedColor = ring.getColor();
        ring.setColor(pressed ? Color.WHITE : Color.argb(185, Color.red(b.accentColor),
                Color.green(b.accentColor), Color.blue(b.accentColor)));
        c.drawCircle(b.cx, b.cy, b.r, ring);
        ring.setColor(savedColor);

        int iconIdx = (mDragonMode && b.dragonIconIdx >= 0) ? b.dragonIconIdx : b.actionIconIdx;
        Bitmap bmp = (iconIdx >= 0 && iconIdx < ACT_COUNT) ? mActionBitmaps[iconIdx] : null;
        if (bmp != null) {
            float iconHalf = b.r * 0.72f;
            mIconRect.set(b.cx - iconHalf, b.cy - iconHalf, b.cx + iconHalf, b.cy + iconHalf);
            c.drawBitmap(bmp, null, mIconRect, mBmpPaint);
        } else if (b.kind >= KIND_DPAD_UP && b.kind <= KIND_DPAD_RIGHT) {
            drawDpadArrow(c, b);
        } else {
            c.drawText(b.label, b.cx, b.cy + mSmallTextPaint.getTextSize() * 0.35f, mSmallTextPaint);
        }
    }

    private void drawEditorGrid(Canvas c) {
        int w = getWidth(), h = getHeight();
        int step = Math.max(48, Math.min(w, h) / 10);
        for (int x = step; x < w; x += step) {
            c.drawLine(x, 0, x, h, mGridPaint);
        }
        for (int y = step; y < h; y += step) {
            c.drawLine(0, y, w, y, mGridPaint);
        }
    }

    private void drawSelectionHighlight(Canvas c) {
        float cx, cy, rx, ry;
        if (mSelectedCtrl == CTRL_LS) {
            cx = mLsCx; cy = mLsCy; rx = mLsR + 8f; ry = mLsR + 8f;
        } else if (mSelectedCtrl == CTRL_RS) {
            cx = mRsCx; cy = mRsCy; rx = mRsR + 8f; ry = mRsR + 8f;
        } else if (mSelectedCtrl == CTRL_DPAD) {
            cx = mDpadCx; cy = mDpadCy; rx = mDpadRadius + 8f; ry = mDpadRadius + 8f;
        } else {
            Btn sel = findBtnByCtrl(mSelectedCtrl);
            if (sel == null) return;
            cx = sel.cx; cy = sel.cy;
            if (sel.kind == KIND_PILL && !mTemplate.equals("actions")) {
                rx = sel.hitHalfW + 8f;
                ry = sel.hitHalfH + 8f;
                mPillRect.set(cx - rx, cy - ry, cx + rx, cy + ry);
                c.drawRoundRect(mPillRect, ry, ry, mSelectPaint);
                return;
            }
            rx = sel.r + 8f;
            ry = sel.r + 8f;
        }
        c.drawCircle(cx, cy, Math.max(rx, ry), mSelectPaint);
    }

    private Btn findBtnByCtrl(int ctrlIdx) {
        for (Btn b : mBtns) {
            if (b.ctrlIdx == ctrlIdx) return b;
        }
        return null;
    }

    private void drawPsGlyph(Canvas c, Btn b) {
        mGlyphPaint.setColor(b.accentColor);
        float s = b.r * 0.44f;
        switch (b.kind) {
            case KIND_FACE_BOTTOM: // Cross X
                c.drawLine(b.cx - s, b.cy - s, b.cx + s, b.cy + s, mGlyphPaint);
                c.drawLine(b.cx + s, b.cy - s, b.cx - s, b.cy + s, mGlyphPaint);
                break;
            case KIND_FACE_RIGHT:  // Circle O
                c.drawCircle(b.cx, b.cy, s, mGlyphPaint);
                break;
            case KIND_FACE_LEFT:   // Square
                c.drawRect(b.cx - s, b.cy - s, b.cx + s, b.cy + s, mGlyphPaint);
                break;
            case KIND_FACE_TOP:    // Triangle
                mArrowPath.reset();
                mArrowPath.moveTo(b.cx, b.cy - s * 1.05f);
                mArrowPath.lineTo(b.cx - s * 1.02f, b.cy + s * 0.88f);
                mArrowPath.lineTo(b.cx + s * 1.02f, b.cy + s * 0.88f);
                mArrowPath.close();
                c.drawPath(mArrowPath, mGlyphPaint);
                break;
        }
    }

    private void drawDpadArrow(Canvas c, Btn b) {
        mArrowPath.reset();
        float s = b.r * 0.42f;
        switch (b.kind) {
            case KIND_DPAD_UP:
                mArrowPath.moveTo(b.cx, b.cy - s);
                mArrowPath.lineTo(b.cx - s, b.cy + s * 0.65f);
                mArrowPath.lineTo(b.cx + s, b.cy + s * 0.65f);
                break;
            case KIND_DPAD_DOWN:
                mArrowPath.moveTo(b.cx, b.cy + s);
                mArrowPath.lineTo(b.cx - s, b.cy - s * 0.65f);
                mArrowPath.lineTo(b.cx + s, b.cy - s * 0.65f);
                break;
            case KIND_DPAD_LEFT:
                mArrowPath.moveTo(b.cx - s, b.cy);
                mArrowPath.lineTo(b.cx + s * 0.65f, b.cy - s);
                mArrowPath.lineTo(b.cx + s * 0.65f, b.cy + s);
                break;
            case KIND_DPAD_RIGHT:
                mArrowPath.moveTo(b.cx + s, b.cy);
                mArrowPath.lineTo(b.cx - s * 0.65f, b.cy - s);
                mArrowPath.lineTo(b.cx - s * 0.65f, b.cy + s);
                break;
        }
        mArrowPath.close();
        Paint.Style oldStyle = mGlyphPaint.getStyle();
        int oldColor = mGlyphPaint.getColor();
        mGlyphPaint.setStyle(Paint.Style.FILL_AND_STROKE);
        mGlyphPaint.setColor(Color.argb(220, 240, 240, 245));
        c.drawPath(mArrowPath, mGlyphPaint);
        mGlyphPaint.setStyle(oldStyle);
        mGlyphPaint.setColor(oldColor);
    }

    @SuppressWarnings("deprecation")
    private void invalidateStickRect(float cx, float cy, float r) {
        float pad = r * 1.35f + 4f;
        invalidate(
                Math.max(0, (int) Math.floor(cx - pad)),
                Math.max(0, (int) Math.floor(cy - pad)),
                Math.min(getWidth(), (int) Math.ceil(cx + pad)),
                Math.min(getHeight(), (int) Math.ceil(cy + pad)));
    }

    private void drawStick(Canvas c, float cx, float cy, float r, float dx, float dy, boolean active) {
        c.drawCircle(cx, cy, r, mFillPaint);
        c.drawCircle(cx, cy, r, mRingPaint);
        c.drawCircle(cx + dx * r * 0.65f, cy + dy * r * 0.65f, r * 0.42f,
                active ? mFillActivePaint : mFillPaint);
        c.drawCircle(cx + dx * r * 0.65f, cy + dy * r * 0.65f, r * 0.42f, active ? mRingActivePaint : mRingPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (mEditorMode) {
            return handleEditorTouch(e);
        }

        int action = e.getActionMasked();
        int idx = e.getActionIndex();
        int pid = e.getPointerId(idx);

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            float x = e.getX(idx), y = e.getY(idx);
            if (dist(x, y, mToggleCx, mToggleCy) <= mToggleR * 1.4f) {
                mVisible = !mVisible;
                invalidate();
                return true;
            }
            if (mVisible && mOnPhotoModeRequested != null && dist(x, y, mCamCx, mCamCy) <= mCamR * 1.45f) {
                resetTouches();
                mOnPhotoModeRequested.run();
                return true;
            }
            if (mVisible && mOnEditRequested != null && dist(x, y, mEditCx, mEditCy) <= mEditR * 1.45f) {
                resetTouches();
                mOnEditRequested.run();
                return true;
            }
            if (!mVisible) return false;

            ensureRegistered();
            if (mLsPtr == -1 && dist(x, y, mLsCx, mLsCy) <= mLsR * 1.35f) {
                mLsPtr = pid; updateStick(true, x, y); invalidate(); return true;
            }
            if (mRsPtr == -1 && dist(x, y, mRsCx, mRsCy) <= mRsR * 1.35f) {
                mRsPtr = pid; updateStick(false, x, y); invalidate(); return true;
            }
            boolean isActions = mTemplate.equals("actions");
            for (Btn b : mBtns) {
                if (b.pointerId == -1) {
                    boolean hit = (!isActions && b.kind == KIND_PILL)
                            ? (Math.abs(x - b.cx) <= b.hitHalfW * 1.15f && Math.abs(y - b.cy) <= b.hitHalfH * 1.35f)
                            : (dist(x, y, b.cx, b.cy) <= b.r * 1.25f);
                    if (hit) {
                        b.pointerId = pid;
                        sendBtn(b, true);
                        invalidate();
                        return true;
                    }
                }
            }
            if (mFreeCamEnabled && mRsPtr == -1 && mFreeCamPtr == -1 && x >= getWidth() * 0.45f) {
                mFreeCamPtr = pid;
                mFreeCamLastX = x;
                mFreeCamLastY = y;
                removeCallbacks(mFreeCamZeroRunnable);
                return true;
            }
            return false;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (!mVisible) return false;
            boolean lsMoved = false, rsMoved = false, fcMoved = false;
            for (int i = 0; i < e.getPointerCount(); i++) {
                int p = e.getPointerId(i);
                if (p == mLsPtr) { updateStick(true, e.getX(i), e.getY(i)); lsMoved = true; }
                else if (p == mRsPtr) { updateStick(false, e.getX(i), e.getY(i)); rsMoved = true; }
                else if (p == mFreeCamPtr && mFreeCamEnabled && mRsPtr == -1) {
                    float nx = e.getX(i), ny = e.getY(i);
                    float dx = nx - mFreeCamLastX;
                    float dy = ny - mFreeCamLastY;
                    mFreeCamLastX = nx;
                    mFreeCamLastY = ny;
                    float denom = Math.max(12f, Math.min(getWidth(), getHeight()) * 0.032f);
                    float outX = clamp((dx / denom) * mCamSens, -1f, 1f);
                    float outY = clamp((dy / denom) * mCamSens, -1f, 1f);
                    if (mRegistered) {
                        SDLControllerManager.onNativeJoy(VDEV_ID, 2, outX);
                        SDLControllerManager.onNativeJoy(VDEV_ID, 3, outY);
                    }
                    removeCallbacks(mFreeCamZeroRunnable);
                    postDelayed(mFreeCamZeroRunnable, 45L);
                    fcMoved = true;
                }
            }
            if (lsMoved) invalidateStickRect(mLsCx, mLsCy, mLsR);
            if (rsMoved) invalidateStickRect(mRsCx, mRsCy, mRsR);
            return lsMoved || rsMoved || fcMoved;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                || action == MotionEvent.ACTION_CANCEL) {
            boolean handled = false;
            if (pid == mLsPtr) {
                mLsPtr = -1; mLsDx = 0; mLsDy = 0;
                if (mRegistered) {
                    SDLControllerManager.onNativeJoy(VDEV_ID, 0, 0f);
                    SDLControllerManager.onNativeJoy(VDEV_ID, 1, 0f);
                }
                handled = true;
            }
            if (pid == mRsPtr) {
                mRsPtr = -1; mRsDx = 0; mRsDy = 0;
                if (mRegistered) {
                    SDLControllerManager.onNativeJoy(VDEV_ID, 2, 0f);
                    SDLControllerManager.onNativeJoy(VDEV_ID, 3, 0f);
                }
                handled = true;
            }
            if (pid == mFreeCamPtr) {
                mFreeCamPtr = -1;
                removeCallbacks(mFreeCamZeroRunnable);
                if (mRegistered && mRsPtr == -1) {
                    SDLControllerManager.onNativeJoy(VDEV_ID, 2, 0f);
                    SDLControllerManager.onNativeJoy(VDEV_ID, 3, 0f);
                }
                handled = true;
            }
            for (Btn b : mBtns) {
                if (b.pointerId == pid) {
                    b.pointerId = -1;
                    sendBtn(b, false);
                    handled = true;
                }
            }
            if (handled) invalidate();
            return handled;
        }
        return false;
    }

    private boolean handleEditorTouch(MotionEvent e) {
        int action = e.getActionMasked();
        int idx = e.getActionIndex();
        int pid = e.getPointerId(idx);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return true;

        if (action == MotionEvent.ACTION_DOWN) {
            float x = e.getX(idx), y = e.getY(idx);
            int hit = findControlAt(x, y);
            if (hit >= 0) {
                mSelectedCtrl = hit;
                mDragPtr = pid;
                float cx = getCtrlCenterX(hit);
                float cy = getCtrlCenterY(hit);
                mDragOffX = cx - x;
                mDragOffY = cy - y;
                if (mSelectionListener != null) {
                    CtrlSpec s = mCtrls[hit];
                    mSelectionListener.onControlSelected(s.key, getContext().getString(s.labelResId), s.scale);
                }
                invalidate();
            }
            return true;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (mDragPtr != -1) {
                int pIdx = e.findPointerIndex(mDragPtr);
                if (pIdx >= 0) {
                    float newCx = e.getX(pIdx) + mDragOffX;
                    float newCy = e.getY(pIdx) + mDragOffY;
                    CtrlSpec s = mCtrls[mSelectedCtrl];
                    s.hasCustomPos = true;
                    s.nx = clamp(newCx / w, 0.03f, 0.97f);
                    s.ny = clamp(newCy / h, 0.04f, 0.96f);
                    applyTemplateLayout(w, h);
                    invalidate();
                }
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                || action == MotionEvent.ACTION_CANCEL) {
            if (pid == mDragPtr) mDragPtr = -1;
            return true;
        }
        return true;
    }

    private int findControlAt(float x, float y) {
        if (dist(x, y, mLsCx, mLsCy) <= mLsR * 1.2f) return CTRL_LS;
        if (dist(x, y, mRsCx, mRsCy) <= mRsR * 1.2f) return CTRL_RS;
        boolean isActions = mTemplate.equals("actions");
        for (Btn b : mBtns) {
            boolean hit = (!isActions && b.kind == KIND_PILL)
                    ? (Math.abs(x - b.cx) <= b.hitHalfW * 1.25f && Math.abs(y - b.cy) <= b.hitHalfH * 1.4f)
                    : (dist(x, y, b.cx, b.cy) <= b.r * 1.3f);
            if (hit) return b.ctrlIdx;
        }
        if (dist(x, y, mDpadCx, mDpadCy) <= mDpadRadius * 1.1f) return CTRL_DPAD;
        return -1;
    }

    private float getCtrlCenterX(int ctrl) {
        if (ctrl == CTRL_LS) return mLsCx;
        if (ctrl == CTRL_RS) return mRsCx;
        if (ctrl == CTRL_DPAD) return mDpadCx;
        Btn b = findBtnByCtrl(ctrl);
        return b != null ? b.cx : getWidth() * 0.5f;
    }

    private float getCtrlCenterY(int ctrl) {
        if (ctrl == CTRL_LS) return mLsCy;
        if (ctrl == CTRL_RS) return mRsCy;
        if (ctrl == CTRL_DPAD) return mDpadCy;
        Btn b = findBtnByCtrl(ctrl);
        return b != null ? b.cy : getHeight() * 0.5f;
    }

    private void updateStick(boolean left, float x, float y) {
        float cx = left ? mLsCx : mRsCx;
        float cy = left ? mLsCy : mRsCy;
        float r  = left ? mLsR  : mRsR;
        float dx = (x - cx) / r;
        float dy = (y - cy) / r;
        float len = (float) Math.hypot(dx, dy);
        if (len > 1f) { dx /= len; dy /= len; }
        if (left) { mLsDx = dx; mLsDy = dy; } else { mRsDx = dx; mRsDy = dy; }
        if (mRegistered) {
            float outDx = left ? dx : clamp(dx * mCamSens, -1f, 1f);
            float outDy = left ? dy : clamp(dy * mCamSens, -1f, 1f);
            SDLControllerManager.onNativeJoy(VDEV_ID, left ? 0 : 2, outDx);
            SDLControllerManager.onNativeJoy(VDEV_ID, left ? 1 : 3, outDy);
        }
    }

    public void setCameraSensitivity(float sens) {
        mCamSens = clamp(sens, 0.4f, 2.5f);
    }

    public void setFreeTouchCameraEnabled(boolean enabled) {
        if (mFreeCamEnabled == enabled) return;
        mFreeCamEnabled = enabled;
        if (!enabled && mFreeCamPtr != -1) {
            mFreeCamPtr = -1;
            removeCallbacks(mFreeCamZeroRunnable);
            if (mRegistered && mRsPtr == -1) {
                SDLControllerManager.onNativeJoy(VDEV_ID, 2, 0f);
                SDLControllerManager.onNativeJoy(VDEV_ID, 3, 0f);
            }
        }
    }

    public void setHapticsEnabled(boolean enabled) {
        mHapticsEnabled = enabled;
    }

    private void sendKeycode(int keycode, boolean down) {
        if (keycode == KeyEvent.KEYCODE_BUTTON_L2) {
            SDLControllerManager.onNativeJoy(VDEV_ID, 4, down ? 1.0f : -1.0f);
        } else if (keycode == KeyEvent.KEYCODE_BUTTON_R2) {
            SDLControllerManager.onNativeJoy(VDEV_ID, 5, down ? 1.0f : -1.0f);
        }
        if (down) {
            SDLControllerManager.onNativePadDown(VDEV_ID, keycode);
        } else {
            SDLControllerManager.onNativePadUp(VDEV_ID, keycode);
        }
    }

    private void sendBtn(Btn b, boolean down) {
        if (!mRegistered) return;
        if (down && mHapticsEnabled) {
            try {
                performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            } catch (Throwable ignored) {}
        }
        sendKeycode(b.keycode, down);
        if (b.keycode2 != 0) sendKeycode(b.keycode2, down);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        return (float) Math.hypot(x1 - x2, y1 - y2);
    }
}
