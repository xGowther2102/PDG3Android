package com.pdg3android.xgowther2102;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * Interactive visual controller silhouette and button mapping preview for the Launcher.
 * Supports Zero (Action Icons), PS3, PS4, PS5, Xbox One/Series, and Switch Pro styles.
 */
public class ControllerPreviewView extends View {

    private String mStyle = "actions";

    private final Paint mBodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBodyStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mShoulderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mPadPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStickRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLegendPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF mRect = new RectF();
    private final Path mPath = new Path();

    private static final int BMP_JUMP       = 0;
    private static final int BMP_GUARD      = 1;
    private static final int BMP_ATK_LIGHT  = 2;
    private static final int BMP_ATK_HEAVY  = 3;
    private static final int BMP_LOCKON     = 4;
    private static final int BMP_DODGE      = 5;
    private static final int BMP_WPN_PREV   = 6;
    private static final int BMP_WPN_NEXT   = 7;
    private static final int BMP_INTONER    = 8;
    private static final int BMP_MINIMAP    = 9;
    private static final int BMP_CAMERA     = 10;
    private static final int BMP_PAUSE      = 11;
    private static final int BMP_OPTIONS    = 12;
    private static final int BMP_COMBOS     = 13;
    private static final int BMP_INVENTORY  = 14;
    private static final int BMP_COUNT      = 15;

    private static final int[] ACTION_RES = new int[] {
        R.drawable.ic_pad_act_jump,
        R.drawable.ic_pad_act_guard,
        R.drawable.ic_pad_act_attack_light,
        R.drawable.ic_pad_act_attack_heavy,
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
    };

    private Bitmap[] mActionBitmaps;

    public ControllerPreviewView(Context ctx) {
        super(ctx);
        mBodyPaint.setStyle(Paint.Style.FILL);
        mBodyStroke.setStyle(Paint.Style.STROKE);
        mBodyStroke.setStrokeWidth(2.5f);

        mShoulderPaint.setStyle(Paint.Style.FILL);
        mPadPaint.setStyle(Paint.Style.FILL);
        mStickRing.setStyle(Paint.Style.STROKE);

        mLabelPaint.setTextAlign(Paint.Align.CENTER);
        mLabelPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        mLabelPaint.setColor(Color.rgb(235, 236, 242));

        mLegendPaint.setTextAlign(Paint.Align.CENTER);
        mLegendPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.NORMAL));
        mLegendPaint.setColor(Color.rgb(185, 186, 198));

        mGlyphPaint.setStrokeCap(Paint.Cap.ROUND);
        mGlyphPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    private void ensureActionBitmapsLoaded() {
        if (mActionBitmaps != null) return;
        mActionBitmaps = new Bitmap[BMP_COUNT];
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inScaled = false;
        for (int i = 0; i < BMP_COUNT; i++) {
            try {
                mActionBitmaps[i] = BitmapFactory.decodeResource(getResources(), ACTION_RES[i], opts);
            } catch (Throwable ignored) {
                mActionBitmaps[i] = null;
            }
        }
    }

    public void setStyle(String style) {
        String s = (style == null) ? "actions" : style.trim().toLowerCase();
        if (!s.equals("actions") && !s.equals("ps3") && !s.equals("ps4") && !s.equals("ps5")
                && !s.equals("xbox") && !s.equals("switch")) {
            s = "actions";
        }
        mStyle = s;
        if (s.equals("actions")) ensureActionBitmapsLoaded();
        invalidate();
    }

    public String getStyle() {
        return mStyle;
    }

    public static String friendlyStyleName(String style) {
        return friendlyStyleName(null, style);
    }

    public static String friendlyStyleName(Context ctx, String style) {
        if (style == null) return ctx != null ? ctx.getString(R.string.ctrl_preview_actions_name) : "Zero";
        switch (style.toLowerCase()) {
            case "actions": return ctx != null ? ctx.getString(R.string.ctrl_preview_actions_name) : "Zero";
            case "xbox":    return "Xbox One / Series";
            case "ps4":     return "PlayStation 4 (DualShock 4)";
            case "ps5":     return "PlayStation 5 (DualSense)";
            case "switch":  return "Nintendo Switch Pro";
            default:        return "PlayStation 3 (DualShock 3)";
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        int accentColor;
        String l1, l2, r1, r2, selLbl, staLbl;
        boolean asymmetric = false;
        boolean psSymbols = true;
        boolean actionIcons = false;

        switch (mStyle) {
            case "actions":
                ensureActionBitmapsLoaded();
                mBodyPaint.setColor(Color.rgb(21, 24, 34));
                mBodyStroke.setColor(Color.argb(180, 232, 78, 108));
                accentColor = Color.rgb(240, 88, 118);
                l1 = "LOCK"; l2 = "WPN-"; r1 = "EVD"; r2 = "WPN+";
                selLbl = "OPT"; staLbl = "MENU";
                psSymbols = false;
                actionIcons = true;
                break;
            case "xbox":
                mBodyPaint.setColor(Color.rgb(24, 28, 26));
                mBodyStroke.setColor(Color.argb(170, 92, 200, 112));
                accentColor = Color.rgb(76, 175, 80);
                l1 = "LB"; l2 = "LT"; r1 = "RB"; r2 = "RT";
                selLbl = "VIEW"; staLbl = "MENU";
                asymmetric = true;
                psSymbols = false;
                break;
            case "switch":
                mBodyPaint.setColor(Color.rgb(26, 27, 32));
                mBodyStroke.setColor(Color.argb(170, 229, 72, 82));
                accentColor = Color.rgb(229, 72, 82);
                l1 = "L"; l2 = "ZL"; r1 = "R"; r2 = "ZR";
                selLbl = "－"; staLbl = "＋";
                asymmetric = true;
                psSymbols = false;
                break;
            case "ps4":
                mBodyPaint.setColor(Color.rgb(22, 25, 36));
                mBodyStroke.setColor(Color.argb(175, 92, 152, 255));
                accentColor = Color.rgb(92, 152, 255);
                l1 = "L1"; l2 = "L2"; r1 = "R1"; r2 = "R2";
                selLbl = "SHR"; staLbl = "OPT";
                break;
            case "ps5":
                mBodyPaint.setColor(Color.rgb(36, 40, 50));
                mBodyStroke.setColor(Color.argb(190, 178, 220, 255));
                accentColor = Color.rgb(152, 212, 255);
                l1 = "L1"; l2 = "L2"; r1 = "R1"; r2 = "R2";
                selLbl = "CRE"; staLbl = "OPT";
                break;
            default: // ps3
                mBodyPaint.setColor(Color.rgb(24, 24, 30));
                mBodyStroke.setColor(Color.argb(145, 220, 220, 232));
                accentColor = Color.rgb(214, 58, 68);
                l1 = "L1"; l2 = "L2"; r1 = "R1"; r2 = "R2";
                selLbl = "SEL"; staLbl = "STA";
                break;
        }

        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(getContext());
        if (!actionIcons && !mStyle.equals("xbox") && !mStyle.equals("switch")
                && !mStyle.equals("ps4") && !mStyle.equals("ps5")) {
            accentColor = pal.accentBright;
        }
        if ("ps3".equals(mStyle)) {
            mBodyPaint.setColor(0xFF14141A);
            mBodyStroke.setColor(pal.accentBright);
        } else if ("actions".equals(mStyle)) {
            mBodyStroke.setColor(pal.accentBright);
        }

        float cx = w * 0.5f;
        float topY = h * 0.04f;
        float bodyH = h * 0.56f;
        float bodyW = Math.min(w * 0.54f, bodyH * 1.92f);
        float bodyTop = topY + h * 0.14f;
        float left = cx - bodyW * 0.5f;
        float right = cx + bodyW * 0.5f;
        float u = bodyH / 100f;

        mLabelPaint.setTextSize(u * 10.2f);
        mLegendPaint.setTextSize(Math.max(18f, h * 0.068f));

        // 1. Triggers & Bumpers above silhouette
        float shW = bodyW * 0.145f;
        float shH = u * 16f;
        float bY = bodyTop - shH * 0.68f;
        drawShoulderPill(c, left + bodyW * 0.10f, bY - shH * 0.72f, shW * 0.88f, shH * 0.80f,
                l2, actionIcons ? BMP_WPN_PREV : -1, actionIcons ? Color.rgb(255, 112, 130) : accentColor);
        drawShoulderPill(c, left + bodyW * 0.24f, bY, shW, shH * 0.86f,
                l1, actionIcons ? BMP_LOCKON : -1, actionIcons ? Color.rgb(255, 208, 92) : accentColor);
        drawShoulderPill(c, right - bodyW * 0.24f, bY, shW, shH * 0.86f,
                r1, actionIcons ? BMP_DODGE : -1, actionIcons ? Color.rgb(79, 206, 248) : accentColor);
        drawShoulderPill(c, right - bodyW * 0.10f, bY - shH * 0.72f, shW * 0.88f, shH * 0.80f,
                r2, actionIcons ? BMP_WPN_NEXT : -1, actionIcons ? Color.rgb(255, 112, 130) : accentColor);

        // 2. Grips + Central Body silhouette
        float gripW = bodyW * 0.24f;
        float gripH = bodyH * 0.72f;
        drawGrip(c, left + gripW * 0.42f, bodyTop + bodyH * 0.62f, gripW, gripH, -15f);
        drawGrip(c, right - gripW * 0.42f, bodyTop + bodyH * 0.62f, gripW, gripH, 15f);

        mRect.set(left, bodyTop, right, bodyTop + bodyH * 0.84f);
        c.drawRoundRect(mRect, bodyH * 0.36f, bodyH * 0.36f, mBodyPaint);
        c.drawRoundRect(mRect, bodyH * 0.36f, bodyH * 0.36f, mBodyStroke);

        if (mStyle.equals("ps4") || mStyle.equals("ps5")) {
            mPadPaint.setColor(Color.rgb(14, 16, 24));
            float tpW = bodyW * 0.27f, tpH = bodyH * 0.30f;
            mRect.set(cx - tpW * 0.5f, bodyTop + u * 6f, cx + tpW * 0.5f, bodyTop + u * 6f + tpH);
            c.drawRoundRect(mRect, u * 5f, u * 5f, mPadPaint);
            mStickRing.setColor(accentColor);
            mStickRing.setStrokeWidth(2f);
            c.drawLine(mRect.left + u * 4f, mRect.top + u * 3f, mRect.right - u * 4f, mRect.top + u * 3f, mStickRing);
        } else if (mStyle.equals("xbox")) {
            mPadPaint.setColor(Color.argb(45, 76, 175, 80));
            c.drawCircle(cx, bodyTop + u * 18f, u * 9.5f, mPadPaint);
            mStickRing.setColor(accentColor);
            mStickRing.setStrokeWidth(2.4f);
            c.drawCircle(cx, bodyTop + u * 18f, u * 8.5f, mStickRing);
        } else if (actionIcons) {
            float orbY = bodyTop + u * 17f;
            float orbR = u * 10.5f;
            mPadPaint.setColor(Color.argb(60, 255, 56, 92));
            c.drawCircle(cx, orbY, orbR, mPadPaint);
            mStickRing.setColor(Color.rgb(255, 56, 92));
            mStickRing.setStrokeWidth(2.2f);
            c.drawCircle(cx, orbY, orbR, mStickRing);
            drawBitmapCentered(c, BMP_INTONER, cx, orbY, orbR * 0.80f);
        }

        // Center Start / Select pills
        float midY = bodyTop + bodyH * 0.43f;
        if (actionIcons) {
            drawCenterCircleIcon(c, cx - bodyW * 0.088f, midY, u * 6.0f, BMP_OPTIONS);
            drawCenterCircleIcon(c, cx + bodyW * 0.088f, midY, u * 6.0f, BMP_PAUSE);
        } else {
            drawCenterBtn(c, cx - bodyW * 0.085f, midY, u * 14f, u * 7f, selLbl);
            drawCenterBtn(c, cx + bodyW * 0.085f, midY, u * 14f, u * 7f, staLbl);
        }

        // 3. Left controls
        float dpadCx, dpadCy, lsCx, lsCy;
        if (asymmetric) {
            lsCx = left + bodyW * 0.22f; lsCy = bodyTop + bodyH * 0.34f;
            dpadCx = cx - bodyW * 0.145f; dpadCy = bodyTop + bodyH * 0.62f;
        } else {
            dpadCx = left + bodyW * 0.21f; dpadCy = bodyTop + bodyH * 0.35f;
            lsCx = cx - bodyW * 0.145f; lsCy = bodyTop + bodyH * 0.63f;
        }
        float rsCx = cx + bodyW * 0.145f;
        float rsCy = bodyTop + bodyH * 0.63f;

        drawDpad(c, dpadCx, dpadCy, u * 14.2f, actionIcons);
        drawStick(c, lsCx, lsCy, u * 12.2f, actionIcons ? Color.rgb(138, 206, 255) : accentColor,
                mStyle.equals("xbox") ? "LS" : "L3", actionIcons ? BMP_MINIMAP : -1);
        drawStick(c, rsCx, rsCy, u * 12.2f,
                actionIcons ? Color.rgb(138, 206, 255) : (mStyle.equals("switch") ? Color.rgb(79, 195, 247) : accentColor),
                mStyle.equals("xbox") ? "RS" : "R3", actionIcons ? BMP_CAMERA : -1);

        // 4. Face buttons cluster
        float fx = right - bodyW * 0.21f;
        float fy = bodyTop + bodyH * 0.35f;
        float fd = u * 14.5f;
        float fr = u * 7.2f;

        if (actionIcons) {
            drawActionFaceBtn(c, fx, fy + fd, fr, Color.rgb(91, 155, 255), BMP_JUMP);
            drawActionFaceBtn(c, fx + fd, fy, fr, Color.rgb(255, 90, 95), BMP_GUARD);
            drawActionFaceBtn(c, fx - fd, fy, fr, Color.rgb(240, 114, 182), BMP_ATK_LIGHT);
            drawActionFaceBtn(c, fx, fy - fd, fr, Color.rgb(76, 217, 100), BMP_ATK_HEAVY);
        } else if (psSymbols) {
            drawFaceBtn(c, fx, fy + fd, fr, Color.rgb(91, 155, 255), null, 1);
            drawFaceBtn(c, fx + fd, fy, fr, Color.rgb(255, 90, 95), null, 2);
            drawFaceBtn(c, fx - fd, fy, fr, Color.rgb(240, 114, 182), null, 3);
            drawFaceBtn(c, fx, fy - fd, fr, Color.rgb(76, 217, 100), null, 4);
        } else if (mStyle.equals("xbox")) {
            drawFaceBtn(c, fx, fy + fd, fr, Color.rgb(76, 175, 80), "A", 0);
            drawFaceBtn(c, fx + fd, fy, fr, Color.rgb(229, 57, 53), "B", 0);
            drawFaceBtn(c, fx - fd, fy, fr, Color.rgb(33, 150, 243), "X", 0);
            drawFaceBtn(c, fx, fy - fd, fr, Color.rgb(251, 192, 45), "Y", 0);
        } else {
            drawFaceBtn(c, fx, fy + fd, fr, Color.rgb(225, 225, 234), "B", 0);
            drawFaceBtn(c, fx + fd, fy, fr, Color.rgb(255, 92, 92), "A", 0);
            drawFaceBtn(c, fx - fd, fy, fr, Color.rgb(225, 225, 234), "Y", 0);
            drawFaceBtn(c, fx, fy - fd, fr, Color.rgb(79, 195, 247), "X", 0);
        }

        // 5. Bottom action legend for Drakengard 3
        String line1, line2;
        if (actionIcons) {
            line1 = getContext().getString(R.string.ctrl_legend_actions_1);
            line2 = getContext().getString(R.string.ctrl_legend_actions_2);
        } else if (mStyle.equals("xbox")) {
            line1 = getContext().getString(R.string.ctrl_legend_xbox_1);
            line2 = getContext().getString(R.string.ctrl_legend_xbox_2);
        } else if (mStyle.equals("switch")) {
            line1 = getContext().getString(R.string.ctrl_legend_switch_1);
            line2 = getContext().getString(R.string.ctrl_legend_switch_2);
        } else {
            line1 = getContext().getString(R.string.ctrl_legend_ps_1);
            line2 = getContext().getString(R.string.ctrl_legend_ps_2);
        }
        if (GamepadRemapper.hasCustomBindings(getContext())) {
            line2 = line2 + "  [MAP CUSTOM]";
        }
        c.drawText(line1, cx, h * 0.86f, mLegendPaint);
        c.drawText(line2, cx, h * 0.96f, mLegendPaint);
    }

    private void drawBitmapCentered(Canvas c, int bmpIdx, float cx, float cy, float halfSize) {
        if (mActionBitmaps == null || bmpIdx < 0 || bmpIdx >= BMP_COUNT) return;
        Bitmap bmp = mActionBitmaps[bmpIdx];
        if (bmp == null) return;
        mRect.set(cx - halfSize, cy - halfSize, cx + halfSize, cy + halfSize);
        c.drawBitmap(bmp, null, mRect, mBmpPaint);
    }

    private void drawActionFaceBtn(Canvas c, float cx, float cy, float r, int color, int bmpIdx) {
        mPadPaint.setColor(Color.rgb(16, 18, 24));
        c.drawCircle(cx, cy, r, mPadPaint);
        mStickRing.setColor(color);
        mStickRing.setStrokeWidth(2.2f);
        c.drawCircle(cx, cy, r, mStickRing);
        drawBitmapCentered(c, bmpIdx, cx, cy, r * 0.74f);
    }

    private void drawShoulderPill(Canvas c, float cx, float cy, float pw, float ph, String label, int bmpIdx, int accent) {
        mShoulderPaint.setColor(Color.rgb(34, 36, 46));
        mRect.set(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f);
        c.drawRoundRect(mRect, ph * 0.42f, ph * 0.42f, mShoulderPaint);
        mStickRing.setColor(Color.argb(165, Color.red(accent), Color.green(accent), Color.blue(accent)));
        mStickRing.setStrokeWidth(1.9f);
        c.drawRoundRect(mRect, ph * 0.42f, ph * 0.42f, mStickRing);
        if (bmpIdx >= 0) {
            drawBitmapCentered(c, bmpIdx, cx, cy, Math.min(pw, ph) * 0.42f);
        } else {
            float ts = mLabelPaint.getTextSize();
            mLabelPaint.setTextSize(ph * 0.54f);
            c.drawText(label, cx, cy + mLabelPaint.getTextSize() * 0.35f, mLabelPaint);
            mLabelPaint.setTextSize(ts);
        }
    }

    private void drawCenterCircleIcon(Canvas c, float cx, float cy, float r, int bmpIdx) {
        mPadPaint.setColor(Color.rgb(26, 29, 40));
        c.drawCircle(cx, cy, r, mPadPaint);
        mStickRing.setColor(Color.argb(150, 200, 208, 228));
        mStickRing.setStrokeWidth(1.6f);
        c.drawCircle(cx, cy, r, mStickRing);
        drawBitmapCentered(c, bmpIdx, cx, cy, r * 0.72f);
    }

    private void drawGrip(Canvas c, float cx, float cy, float gw, float gh, float angle) {
        c.save();
        c.rotate(angle, cx, cy);
        mRect.set(cx - gw * 0.5f, cy - gh * 0.5f, cx + gw * 0.5f, cy + gh * 0.5f);
        c.drawRoundRect(mRect, gw * 0.48f, gw * 0.48f, mBodyPaint);
        c.drawRoundRect(mRect, gw * 0.48f, gw * 0.48f, mBodyStroke);
        c.restore();
    }

    private void drawCenterBtn(Canvas c, float cx, float cy, float bw, float bh, String label) {
        mPadPaint.setColor(Color.rgb(42, 44, 56));
        mRect.set(cx - bw * 0.5f, cy - bh * 0.5f, cx + bw * 0.5f, cy + bh * 0.5f);
        c.drawRoundRect(mRect, bh * 0.5f, bh * 0.5f, mPadPaint);
        float ts = mLabelPaint.getTextSize();
        mLabelPaint.setTextSize(bh * 0.68f);
        c.drawText(label, cx, cy + mLabelPaint.getTextSize() * 0.35f, mLabelPaint);
        mLabelPaint.setTextSize(ts);
    }

    private void drawDpad(Canvas c, float cx, float cy, float size, boolean actionIcons) {
        float arm = size * 0.36f;
        mPadPaint.setColor(Color.rgb(16, 17, 22));
        c.drawCircle(cx, cy, size * 1.08f, mPadPaint);
        mPadPaint.setColor(Color.rgb(44, 46, 56));
        mRect.set(cx - arm, cy - size * 0.90f, cx + arm, cy + size * 0.90f);
        c.drawRoundRect(mRect, arm * 0.4f, arm * 0.4f, mPadPaint);
        mRect.set(cx - size * 0.90f, cy - arm, cx + size * 0.90f, cy + arm);
        c.drawRoundRect(mRect, arm * 0.4f, arm * 0.4f, mPadPaint);

        if (actionIcons) {
            float offset = size * 0.58f;
            float iconHalf = arm * 0.72f;
            drawBitmapCentered(c, BMP_COMBOS, cx, cy - offset, iconHalf);
            drawBitmapCentered(c, BMP_INVENTORY, cx, cy + offset, iconHalf);

            // Subtle Left/Right directional triangles on horizontal arms
            mGlyphPaint.setStyle(Paint.Style.FILL);
            mGlyphPaint.setColor(Color.argb(190, 210, 216, 230));
            float triR = arm * 0.44f;
            drawMiniTriangle(c, cx - offset, cy, -triR);
            drawMiniTriangle(c, cx + offset, cy, triR);
        }
    }

    private void drawMiniTriangle(Canvas c, float cx, float cy, float dirX) {
        mPath.reset();
        float abs = Math.abs(dirX);
        mPath.moveTo(cx + dirX, cy);
        mPath.lineTo(cx - dirX * 0.55f, cy - abs * 0.8f);
        mPath.lineTo(cx - dirX * 0.55f, cy + abs * 0.8f);
        mPath.close();
        c.drawPath(mPath, mGlyphPaint);
    }

    private void drawStick(Canvas c, float cx, float cy, float r, int accent, String lbl, int bmpIdx) {
        mPadPaint.setColor(Color.rgb(14, 15, 20));
        c.drawCircle(cx, cy, r, mPadPaint);
        mStickRing.setColor(Color.argb(155, Color.red(accent), Color.green(accent), Color.blue(accent)));
        mStickRing.setStrokeWidth(2.0f);
        c.drawCircle(cx, cy, r, mStickRing);
        mPadPaint.setColor(Color.rgb(34, 37, 48));
        c.drawCircle(cx, cy, r * 0.68f, mPadPaint);
        if (bmpIdx >= 0) {
            drawBitmapCentered(c, bmpIdx, cx, cy, r * 0.48f);
        } else {
            float ts = mLabelPaint.getTextSize();
            mLabelPaint.setTextSize(r * 0.54f);
            c.drawText(lbl, cx, cy + mLabelPaint.getTextSize() * 0.35f, mLabelPaint);
            mLabelPaint.setTextSize(ts);
        }
    }

    private void drawFaceBtn(Canvas c, float cx, float cy, float r, int color, String letter, int psKind) {
        mPadPaint.setColor(Color.rgb(16, 18, 24));
        c.drawCircle(cx, cy, r, mPadPaint);
        mStickRing.setColor(color);
        mStickRing.setStrokeWidth(2.0f);
        c.drawCircle(cx, cy, r, mStickRing);

        if (psKind == 0) {
            int old = mLabelPaint.getColor();
            float ts = mLabelPaint.getTextSize();
            mLabelPaint.setColor(color);
            mLabelPaint.setTextSize(r * 1.15f);
            c.drawText(letter, cx, cy + mLabelPaint.getTextSize() * 0.35f, mLabelPaint);
            mLabelPaint.setColor(old);
            mLabelPaint.setTextSize(ts);
        } else {
            mGlyphPaint.setStyle(Paint.Style.STROKE);
            mGlyphPaint.setStrokeWidth(Math.max(2f, r * 0.22f));
            mGlyphPaint.setColor(color);
            float s = r * 0.44f;
            if (psKind == 1) {
                c.drawLine(cx - s, cy - s, cx + s, cy + s, mGlyphPaint);
                c.drawLine(cx + s, cy - s, cx - s, cy + s, mGlyphPaint);
            } else if (psKind == 2) {
                c.drawCircle(cx, cy, s, mGlyphPaint);
            } else if (psKind == 3) {
                c.drawRect(cx - s, cy - s, cx + s, cy + s, mGlyphPaint);
            } else {
                mPath.reset();
                mPath.moveTo(cx, cy - s * 1.05f);
                mPath.lineTo(cx - s * 1.0f, cy + s * 0.85f);
                mPath.lineTo(cx + s * 1.0f, cy + s * 0.85f);
                mPath.close();
                c.drawPath(mPath, mGlyphPaint);
            }
        }
    }
}
