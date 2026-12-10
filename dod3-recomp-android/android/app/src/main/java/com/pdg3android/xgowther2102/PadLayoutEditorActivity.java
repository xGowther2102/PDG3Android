package com.pdg3android.xgowther2102;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

/**
 * Dedicated fullscreen touch layout customizer launched from Launcher Tab 2.
 * Shows Drakengard 3 HUD safe-zone guides behind VirtualPadView so the player
 * can freely drag controls and resize each control between 60% and 165%.
 */
public class PadLayoutEditorActivity extends Activity {

    private VirtualPadView mPadView;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams wlp = getWindow().getAttributes();
            wlp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(wlp);
        }

        Intent src = getIntent();
        String tpl = (src != null && src.hasExtra("pad_template"))
                ? src.getStringExtra("pad_template") : "actions";
        if ("auto".equals(tpl)) {
            IniStore ini = new IniStore(new java.io.File("/sdcard/Drakengard3/dod3.ini"));
            String prompts = ini.get("DOD3_PROMPTS", "").trim().toLowerCase();
            if (prompts.equals("actions") || prompts.equals("ps3") || prompts.equals("ps4")
                    || prompts.equals("ps5") || prompts.equals("xbox") || prompts.equals("switch")) {
                tpl = prompts;
            } else {
                tpl = GamepadUtils.detectConnectedPadFamily();
            }
        }
        int op = (src != null && src.hasExtra("pad_opacity"))
                ? src.getIntExtra("pad_opacity", 85) : 85;

        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(pal.bg);

        root.addView(new HudGuideBackdrop(this), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        mPadView = new VirtualPadView(this);
        mPadView.setPadTemplate(tpl);
        mPadView.setPadConfig(true, Math.max(0.75f, op / 100f));
        mPadView.setEditMode(true);
        root.addView(mPadView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        PadEditorToolbar toolbar = new PadEditorToolbar(
                this, mPadView, getString(R.string.pad_edit_hint), false,
                saved -> {
                    if (saved) {
                        mPadView.saveCustomLayout();
                        Toast.makeText(this, R.string.pad_edit_saved, Toast.LENGTH_SHORT).show();
                    }
                    finish();
                });
        root.addView(toolbar.getView());
        setContentView(root);
        hideSystemUI();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUI();
    }

    private void hideSystemUI() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController ic = getWindow().getInsetsController();
            if (ic != null) {
                ic.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }

    /**
     * Renders faint visual reference regions showing where Drakengard 3 places its
     * in-game HUD elements (HP/Intoner bar, Minimap, Enemy HP) so controls avoid them.
     */
    private static final class HudGuideBackdrop extends View {
        private final Paint mZoneFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mZoneStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mZoneText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();

        HudGuideBackdrop(Context ctx) {
            super(ctx);
            ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(ctx);
            mZoneFill.setStyle(Paint.Style.FILL);
            mZoneFill.setColor(0x28BE123C);

            mZoneStroke.setStyle(Paint.Style.STROKE);
            mZoneStroke.setColor(pal.accentBright);
            mZoneStroke.setStrokeWidth(2.2f);
            mZoneStroke.setPathEffect(new DashPathEffect(new float[] { 12f, 8f }, 0f));

            mZoneText.setTextAlign(Paint.Align.CENTER);
            mZoneText.setColor(pal.ivory);
            mZoneText.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD));
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float u = Math.min(w, h) / 100f;
            mZoneText.setTextSize(u * 2.5f);

            mRect.set(w * 0.14f, h * 0.08f, w * 0.48f, h * 0.21f);
            c.drawRect(mRect, mZoneFill);
            c.drawRect(mRect, mZoneStroke);
            c.drawText(getContext().getString(R.string.pad_edit_hud_hp),
                    mRect.centerX(), mRect.centerY() + mZoneText.getTextSize() * 0.35f, mZoneText);

            float mapCx = w * 0.79f, mapCy = h * 0.20f, mapR = u * 11.5f;
            c.drawCircle(mapCx, mapCy, mapR, mZoneFill);
            c.drawCircle(mapCx, mapCy, mapR, mZoneStroke);
            c.drawText(getContext().getString(R.string.pad_edit_hud_map),
                    mapCx, mapCy + mZoneText.getTextSize() * 0.35f, mZoneText);

            mRect.set(w * 0.62f, h * 0.80f, w * 0.80f, h * 0.91f);
            c.drawRect(mRect, mZoneFill);
            c.drawRect(mRect, mZoneStroke);
            c.drawText(getContext().getString(R.string.pad_edit_hud_enemy),
                    mRect.centerX(), mRect.centerY() + mZoneText.getTextSize() * 0.35f, mZoneText);
        }
    }
}
