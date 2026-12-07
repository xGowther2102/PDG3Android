package com.pdg3android.xgowther2102;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.libsdl.app.SDLActivity;
import org.libsdl.app.SDLControllerManager;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Dod3Activity extends SDLActivity {

    public static final int PERF_STYLE_FPS_ONLY = 0;
    public static final int PERF_STYLE_BAR      = 1;
    public static final int PERF_STYLE_DETAILED = 2;

    public static final int PERF_POS_LEFT   = 0;
    public static final int PERF_POS_CENTER = 1;
    public static final int PERF_POS_RIGHT  = 2;

    private VirtualPadView mPadView;
    private TextView mFpsView;
    private FrameLayout mExitOverlay;
    private LinearLayout mExitConfirmCard;
    private LinearLayout mQuickMenuCard;
    private LinearLayout mTrophyToastView;
    private LinearLayout mPhotoBarView;
    private TextView mPhotoLegendView;
    private TextView mPhotoFreezeBtn;
    private TextView mPhotoHudBtn;
    private TextView mPhotoSlomoBtn;
    private TextView mPhotoFovTv;
    private TextView mComboToastView;
    private View mScreenshotCatcher;
    private PadEditorToolbar mPadEditToolbar;
    private Object mBackCallback;
    private Object mPerfHintSession;
    private long mLastBackToggleMs = 0L;
    private boolean mExitingToLauncher = false;
    private Handler mHudHandler;
    private ExecutorService mPerfExec;
    private volatile boolean mPerfBusy;
    private boolean mResumed;
    private boolean mHudEnabled;
    private boolean mPhotoLegendEnabled = true;
    private boolean mPhotoLegendManualHidden = false;
    private boolean mCleanScreenshotHidden = false;
    private int mPreHidePadVis = View.VISIBLE;
    private boolean mLastFreeCamPoll = false;
    private int mLastLegendSeq = 0;
    private boolean mQmPaused;
    private boolean mQmFreezeAll;
    private boolean mQmStatUnit;
    private boolean mQmStatFps;
    private boolean mQmWireframe;
    private int mPerfStyle = PERF_STYLE_BAR;
    private int mPerfPos = PERF_POS_LEFT;
    private int mPerfSize = 1;
    private int mPerfBgOpacity = 65;
    private boolean mShowFrametime = true;
    private boolean mShowCpu = true;
    private boolean mShowGpu = true;
    private boolean mShowRam = true;
    private boolean mShowTemp = true;
    private long mPrevProcTicks = -1L;
    private long mPrevSampleNs = -1L;
    private final Handler mUiHandler = new Handler(Looper.getMainLooper());
    private final Runnable mRehideRunnable = () -> {
        hideSystemUI();
        bringOverlaysToFront();
    };
    private final Runnable mGameplayStateRunnable = () -> {
        if (!mResumed || isFinishing() || isDestroyed()) return;
        if (Build.VERSION.SDK_INT >= 33) {
            setAndroidGameState(false, android.app.GameState.MODE_GAMEPLAY_UNINTERRUPTIBLE);
        }
    };

    private static native long nativeGetPerfStats();
    private static native boolean nativeIsDragonMode();
    private static native void nativeSetBackground(boolean bg);
    private static native Object[] nativePollTrophyToast();
    private static native boolean nativeIsSaveBusy();
    private static native void nativeSetRuntimeOption(String key, String value);
    private static native void nativeRunConsoleCommand(String cmd);
    private static native String nativeGetConsoleOutput();
    private static native boolean nativeIsFreeCamActive();
    private static native String nativePollComboToast();
    private static native int nativeGetPhotoModeState();
    private static native void nativeRunPhotoAction(int action);
    private static native void nativeConfigureVulkanDriver(
            String hookLibDir, String tmpLibDir,
            String driverDir, String driverLib,
            String driverId, String driverLabel,
            String probeLockPath, boolean turbo, boolean turnipSysmem);
    private static native String nativeGetVulkanDriverInfo();

    private final Runnable mDragonModeTick = new Runnable() {
        @Override
        public void run() {
            if (!mResumed || isFinishing() || isDestroyed()) return;
            try {
                if (mPadView != null) mPadView.setDragonMode(nativeIsDragonMode());
                pollTrophyToast();
                pollPhotoAndComboUi();
            } catch (UnsatisfiedLinkError ignored) {}
            mUiHandler.postDelayed(this, 200);
        }
    };

    private final Runnable mHideComboToast = () -> {
        if (mComboToastView != null) {
            mComboToastView.animate().alpha(0f).setDuration(200L)
                    .withEndAction(() -> {
                        if (mComboToastView != null) mComboToastView.setVisibility(View.GONE);
                    }).start();
        }
    };

    private final Runnable mHideTrophyToast = () -> {
        if (mTrophyToastView != null) {
            mTrophyToastView.animate().alpha(0f).setDuration(250L)
                    .withEndAction(() -> {
                        if (mTrophyToastView != null) mTrophyToastView.setVisibility(View.GONE);
                    }).start();
        }
    };

    private static final class PerfSample {
        int cpuMaxMhz = -1;
        int cpuLoadPct = -1;
        int gpuMhz = -1;
        int gpuLoadPct = -1;
        int appRamMb = -1;
        long sysUsedMb = -1L;
        long sysTotalMb = -1L;
        float tempC = -1f;
    }

    private final Runnable mHudTick = new Runnable() {
        @Override
        public void run() {
            if (!mResumed || !mHudEnabled || mFpsView == null || isFinishing() || isDestroyed()) return;
            updatePerfHud();
            if (mHudHandler != null) mHudHandler.postDelayed(this, 500);
        }
    };

    @Override
    protected String[] getLibraries() {
        return new String[] { "SDL2", "dod3" };
    }

    @Override
    protected String getMainSharedObject() {
        return "libdod3.so";
    }

    @Override
    protected String getMainFunction() {
        return "SDL_main";
    }

    @Override
    protected boolean isAlwaysFullscreen() {
        return true;
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        hideSystemUI();
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    private void ensureShaderOverridesExtracted() {
        try {
            File outFile = new File("/sdcard/Drakengard3/shaders/override/a3e8d0b0476b7c09.hlsl");
            byte[] data;
            try (InputStream in = getAssets().open("shaders/override/a3e8d0b0476b7c09.hlsl");
                 ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    baos.write(buf, 0, n);
                }
                data = baos.toByteArray();
            }
            if (data.length == 0) return;
            if (!outFile.exists() || outFile.length() != data.length) {
                File parent = outFile.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (FileOutputStream out = new FileOutputStream(outFile)) {
                    out.write(data);
                }
            }
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ensureShaderOverridesExtracted();
        super.onCreate(savedInstanceState);
        configureVulkanDriverFromPrefs();
        CrashReporter.install(this);
        CrashReporter.markGameSessionStart(this);
        SDLActivity.mFullscreenModeActive = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams wlp = getWindow().getAttributes();
            wlp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(wlp);
        }
        installInsetsRehideListener();
        hideSystemUI();
        mUiHandler.postDelayed(mRehideRunnable, 150L);
        mUiHandler.postDelayed(mRehideRunnable, 600L);

        mPadView = new VirtualPadView(this);
        mPadView.setOnEditRequestedListener(this::enterInGamePadEditor);
        mPadView.setOnPhotoModeRequestedListener(() -> nativeRunPhotoAction(0));
        mPhotoLegendEnabled = getSharedPreferences("dod3_android", MODE_PRIVATE)
                .getBoolean("photo_legend_enabled", true);
        applyPadPrefsFromIntent(getIntent());
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.MATCH_PARENT);
        mLayout.addView(mPadView, lp);

        reloadPerfPrefs();
        if (mHudEnabled) {
            ensurePerfHudCreated();
            applyPerfHudStyle();
        }
        if (Build.VERSION.SDK_INT >= 33) {
            android.window.OnBackInvokedCallback cb = this::toggleExitOverlay;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
            mBackCallback = cb;
        }
        bringOverlaysToFront();
        initPerformanceHintSession();
        if (Build.VERSION.SDK_INT >= 33) {
            setAndroidGameState(true, android.app.GameState.MODE_GAMEPLAY_INTERRUPTIBLE);
            mUiHandler.postDelayed(mGameplayStateRunnable, 8000L);
        }
    }

    private void configureVulkanDriverFromPrefs() {
        try {
            Intent in = getIntent();
            SharedPreferences prefs = getSharedPreferences("dod3_android", MODE_PRIVATE);
            String driverId = (in != null && in.hasExtra("custom_driver_id"))
                    ? in.getStringExtra("custom_driver_id")
                    : DriverManager.getSelectedDriverId(prefs);
            if (driverId == null || driverId.isEmpty()) driverId = DriverManager.ID_SYSTEM;

            String driverDir = (in != null && in.hasExtra("custom_driver_dir"))
                    ? in.getStringExtra("custom_driver_dir") : "";
            String driverLib = (in != null && in.hasExtra("custom_driver_lib"))
                    ? in.getStringExtra("custom_driver_lib") : "";
            String driverLabel = (in != null && in.hasExtra("custom_driver_label"))
                    ? in.getStringExtra("custom_driver_label") : "System";

            if ((driverDir == null || driverDir.isEmpty()) && !DriverManager.ID_SYSTEM.equals(driverId)) {
                DriverManager.DriverInfo info = DriverManager.findDriverById(this, driverId);
                if (info != null && info.dir != null) {
                    driverDir = info.dir.getAbsolutePath();
                    driverLib = info.libraryName;
                    driverLabel = info.name;
                } else {
                    driverId = DriverManager.ID_SYSTEM;
                    driverDir = "";
                    driverLib = "";
                    driverLabel = "System";
                }
            }

            boolean turbo = (in != null && in.hasExtra("adreno_turbo"))
                    ? in.getBooleanExtra("adreno_turbo", false)
                    : prefs.getBoolean(DriverManager.PREF_ADRENO_TURBO, false);
            boolean turnipSysmem = (in != null && in.hasExtra("turnip_sysmem"))
                    ? in.getBooleanExtra("turnip_sysmem", false)
                    : prefs.getBoolean(DriverManager.PREF_TURNIP_SYSMEM, false);

            String hookLibDir = getApplicationInfo().nativeLibraryDir;
            File tmpDir = DriverManager.getTmpLibDir(this);
            if (Build.VERSION.SDK_INT < 29 && !tmpDir.exists()) tmpDir.mkdirs();
            String probeLock = DriverManager.getProbeLockFile(this).getAbsolutePath();

            nativeConfigureVulkanDriver(
                    hookLibDir != null ? hookLibDir : "",
                    tmpDir.getAbsolutePath(),
                    driverDir != null ? driverDir : "",
                    driverLib != null ? driverLib : "",
                    driverId,
                    driverLabel != null ? driverLabel : driverId,
                    probeLock,
                    turbo,
                    turnipSysmem);
        } catch (Throwable ignored) {}
    }

    private void applyPadPrefsFromIntent(Intent src) {
        if (mPadView == null) return;
        SharedPreferences prefs = getSharedPreferences("dod3_android", MODE_PRIVATE);
        String tpl = (src != null && src.hasExtra("pad_template"))
                ? src.getStringExtra("pad_template")
                : prefs.getString("pad_template", "actions");
        if (tpl == null) tpl = "actions";
        if ("auto".equals(tpl)) {
            IniStore ini = new IniStore(new File("/sdcard/Drakengard3/dod3.ini"));
            String prompts = ini.get("DOD3_PROMPTS", "").trim().toLowerCase();
            if (prompts.equals("actions") || prompts.equals("ps3") || prompts.equals("ps4")
                    || prompts.equals("ps5") || prompts.equals("xbox") || prompts.equals("switch")) {
                tpl = prompts;
            } else {
                tpl = detectConnectedPadStyle();
            }
        }
        boolean padVis = (src != null && src.hasExtra("pad_visible"))
                ? src.getBooleanExtra("pad_visible", true)
                : prefs.getBoolean("pad_visible", true);
        int padOp = (src != null && src.hasExtra("pad_opacity"))
                ? src.getIntExtra("pad_opacity", 75)
                : prefs.getInt("pad_opacity", 75);
        mPadView.reloadCustomLayout();
        mPadView.setPadTemplate(tpl);
        applyPadVisibility(padVis, padOp);
    }

    private void applyPadVisibility(boolean visible, int opacity) {
        if (mPadView == null) return;
        if (!visible) mPadView.resetTouches();
        mPadView.setPadConfig(visible, opacity / 100f);
        mPadView.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void reloadPerfPrefs() {
        Intent in = getIntent();
        SharedPreferences prefs = getSharedPreferences("dod3_android", MODE_PRIVATE);
        mHudEnabled = (in != null && in.hasExtra("fps_hud"))
                ? in.getBooleanExtra("fps_hud", true) : prefs.getBoolean("fps_hud", true);
        mPerfStyle = clampInt((in != null && in.hasExtra("perf_style"))
                ? in.getIntExtra("perf_style", PERF_STYLE_BAR) : prefs.getInt("perf_style", PERF_STYLE_BAR), 0, 2);
        mPerfPos = clampInt((in != null && in.hasExtra("perf_pos"))
                ? in.getIntExtra("perf_pos", PERF_POS_LEFT) : prefs.getInt("perf_pos", PERF_POS_LEFT), 0, 2);
        mPerfSize = clampInt((in != null && in.hasExtra("perf_size"))
                ? in.getIntExtra("perf_size", 1) : prefs.getInt("perf_size", 1), 0, 2);
        mPerfBgOpacity = clampInt((in != null && in.hasExtra("perf_bg_opacity"))
                ? in.getIntExtra("perf_bg_opacity", 65) : prefs.getInt("perf_bg_opacity", 65), 0, 100);
        mShowFrametime = (in != null && in.hasExtra("perf_show_frametime"))
                ? in.getBooleanExtra("perf_show_frametime", true) : prefs.getBoolean("perf_show_frametime", true);
        mShowCpu = (in != null && in.hasExtra("perf_show_cpu"))
                ? in.getBooleanExtra("perf_show_cpu", true) : prefs.getBoolean("perf_show_cpu", true);
        mShowGpu = (in != null && in.hasExtra("perf_show_gpu"))
                ? in.getBooleanExtra("perf_show_gpu", true) : prefs.getBoolean("perf_show_gpu", true);
        mShowRam = (in != null && in.hasExtra("perf_show_ram"))
                ? in.getBooleanExtra("perf_show_ram", true) : prefs.getBoolean("perf_show_ram", true);
        mShowTemp = (in != null && in.hasExtra("perf_show_temp"))
                ? in.getBooleanExtra("perf_show_temp", true) : prefs.getBoolean("perf_show_temp", true);
    }

    private void ensurePerfHudCreated() {
        if (mFpsView == null) {
            float d = getResources().getDisplayMetrics().density;
            mFpsView = new TextView(this);
            mFpsView.setText("-- FPS");
            mFpsView.setTextColor(0xFF5CE68C);
            mFpsView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            mFpsView.setSingleLine(true);
            mFpsView.setClickable(false);
            mFpsView.setFocusable(false);
            mFpsView.setPadding((int)(8 * d), (int)(3 * d), (int)(8 * d), (int)(3 * d));
            mLayout.addView(mFpsView);
        }
        if (mHudHandler == null) {
            mHudHandler = new Handler(Looper.getMainLooper());
        }
        if (mPerfExec == null || mPerfExec.isShutdown()) {
            mPerfExec = Executors.newSingleThreadExecutor();
        }
    }

    private void applyPerfHudStyle() {
        if (mFpsView == null) return;
        float d = getResources().getDisplayMetrics().density;
        float spSize = mPerfSize == 0 ? 8.5f : (mPerfSize == 2 ? 11.5f : 9.8f);
        mFpsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, spSize);

        int bgAlpha = Math.round(255f * clampInt(mPerfBgOpacity, 0, 100) / 100f);
        int strokeAlpha = Math.round(bgAlpha * 0.45f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(bgAlpha, 12, 12, 18));
        bg.setCornerRadius(8 * d);
        bg.setStroke((int)Math.max(1, d), Color.argb(strokeAlpha, 255, 255, 255));
        mFpsView.setBackground(bg);
        mFpsView.setShadowLayer(bgAlpha < 60 ? 3f : 0f, 0f, 1f, 0xCC000000);

        RelativeLayout.LayoutParams flp = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT);
        flp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        flp.topMargin = (int)(6 * d);
        if (mPerfPos == PERF_POS_CENTER) {
            flp.addRule(RelativeLayout.CENTER_HORIZONTAL);
        } else if (mPerfPos == PERF_POS_RIGHT) {
            flp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
            flp.rightMargin = (int)(12 * d);
        } else {
            flp.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
            flp.leftMargin = (int)(12 * d);
        }
        mFpsView.setLayoutParams(flp);
        mFpsView.setVisibility(mHudEnabled ? View.VISIBLE : View.GONE);
    }

    private void updatePerfHud() {
        if (mPerfBusy || mPerfExec == null || mPerfExec.isShutdown()) return;
        final int style = mPerfStyle;
        mPerfBusy = true;
        try {
            mPerfExec.execute(() -> {
                long packed = 0L;
                try {
                    packed = nativeGetPerfStats();
                } catch (UnsatisfiedLinkError ignored) {}
                final PerfSample perf = (style != PERF_STYLE_FPS_ONLY) ? sampleHardwarePerf() : null;
                final long finalPacked = packed;
                mUiHandler.post(() -> {
                    mPerfBusy = false;
                    renderPerfHud(finalPacked, perf);
                });
            });
        } catch (Throwable t) {
            mPerfBusy = false;
        }
    }

    private void renderPerfHud(long packed, PerfSample perf) {
        if (!mResumed || !mHudEnabled || mCleanScreenshotHidden || mFpsView == null || isFinishing() || isDestroyed()) return;
        long fpsX10 = (packed >>> 32) & 0xFFFFFFFFL;
        long msX10  = packed & 0xFFFFFFFFL;
        double fps = fpsX10 / 10.0;
        double ms  = msX10 / 10.0;

        SpannableStringBuilder bar = new SpannableStringBuilder();
        if (fpsX10 > 0) {
            int fpsColor = fps >= 45.0 ? 0xFF5CE68C : (fps >= 25.0 ? 0xFFFFC857 : 0xFFFF6B6B);
            appendColored(bar, String.format(Locale.US, "%.1f FPS", fps), fpsColor);
        } else {
            appendColored(bar, "-- FPS", 0xFF5CE68C);
        }

        if (mPerfStyle != PERF_STYLE_FPS_ONLY) {
            if ((mShowFrametime || mPerfStyle == PERF_STYLE_DETAILED) && msX10 > 0) {
                appendColored(bar, String.format(Locale.US, " · %.1fms", ms), 0xFFBFD4F2);
            }
            if (perf != null) {
                if (mShowCpu && (perf.cpuMaxMhz > 0 || perf.cpuLoadPct >= 0)) {
                    appendColored(bar, " · CPU ", 0xFF8FB4FF);
                    StringBuilder cpuVal = new StringBuilder();
                    if (perf.cpuMaxMhz >= 1000) {
                        cpuVal.append(String.format(Locale.US, "%.2fG", perf.cpuMaxMhz / 1000.0));
                    } else if (perf.cpuMaxMhz > 0) {
                        cpuVal.append(perf.cpuMaxMhz).append("M");
                    }
                    if (perf.cpuLoadPct >= 0) {
                        if (cpuVal.length() > 0) cpuVal.append(' ');
                        cpuVal.append(perf.cpuLoadPct).append('%');
                    }
                    appendColored(bar, cpuVal.toString(), 0xFFE6EDF7);
                }
                if (mShowGpu && (perf.gpuMhz > 0 || perf.gpuLoadPct >= 0)) {
                    appendColored(bar, " · GPU ", 0xFFC59BFF);
                    StringBuilder gpuVal = new StringBuilder();
                    if (perf.gpuMhz > 0) {
                        gpuVal.append(perf.gpuMhz).append("M");
                    }
                    if (perf.gpuLoadPct >= 0) {
                        if (gpuVal.length() > 0) gpuVal.append(' ');
                        gpuVal.append(perf.gpuLoadPct).append('%');
                    }
                    appendColored(bar, gpuVal.toString(), 0xFFE6EDF7);
                }
                if (mShowRam && (perf.appRamMb > 0 || perf.sysTotalMb > 0)) {
                    appendColored(bar, " · RAM ", 0xFF7CE8D8);
                    String ramStr;
                    if (mPerfStyle == PERF_STYLE_DETAILED && perf.appRamMb > 0 && perf.sysTotalMb > 0) {
                        ramStr = perf.appRamMb + "M ("
                                + String.format(Locale.US, "%.1f/%.1fG",
                                        perf.sysUsedMb / 1024.0, perf.sysTotalMb / 1024.0)
                                + ")";
                    } else if (perf.appRamMb > 0 && perf.sysTotalMb > 0) {
                        ramStr = perf.appRamMb + "M/"
                                + String.format(Locale.US, "%.1fG", perf.sysTotalMb / 1024.0);
                    } else if (perf.appRamMb > 0) {
                        ramStr = perf.appRamMb + "M";
                    } else {
                        ramStr = String.format(Locale.US, "%.1f/%.1fG",
                                perf.sysUsedMb / 1024.0, perf.sysTotalMb / 1024.0);
                    }
                    appendColored(bar, ramStr, 0xFFE6EDF7);
                }
                if ((mShowTemp || mPerfStyle == PERF_STYLE_DETAILED) && perf.tempC > 0f) {
                    int tCol = perf.tempC >= 43f ? 0xFFFF6B6B : (perf.tempC >= 38f ? 0xFFFFC857 : 0xFF9BE7FF);
                    appendColored(bar, String.format(Locale.US, " · %.0f°C", perf.tempC), tCol);
                }
            }
        }
        mFpsView.setText(bar);
        mFpsView.setVisibility(View.VISIBLE);
    }

    private static void appendColored(SpannableStringBuilder sb, String text, int color) {
        int start = sb.length();
        sb.append(text);
        sb.setSpan(new ForegroundColorSpan(color), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private PerfSample sampleHardwarePerf() {
        PerfSample p = new PerfSample();
        int peakKhz = -1;
        for (int i = 0; i < 16; i++) {
            long khz = readSysLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            if (khz > peakKhz) peakKhz = (int) khz;
        }
        if (peakKhz > 0) p.cpuMaxMhz = peakKhz / 1000;

        long nowNs = System.nanoTime();
        long procTicks = readSelfCpuTicks();
        if (procTicks >= 0 && mPrevProcTicks >= 0 && mPrevSampleNs > 0) {
            double dtSec = (nowNs - mPrevSampleNs) / 1_000_000_000.0;
            if (dtSec > 0.05) {
                int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
                double pct = ((procTicks - mPrevProcTicks) / 100.0) / (dtSec * cores) * 100.0;
                p.cpuLoadPct = Math.max(0, Math.min(100, (int) Math.round(pct)));
            }
        }
        if (procTicks >= 0) {
            mPrevProcTicks = procTicks;
            mPrevSampleNs = nowNs;
        }

        long gpuClkMhz = readSysLong("/sys/class/kgsl/kgsl-3d0/clock_mhz");
        if (gpuClkMhz > 0) {
            p.gpuMhz = (int) gpuClkMhz;
        } else {
            long hz = readSysLong("/sys/class/kgsl/kgsl-3d0/gpuclk");
            if (hz <= 0) hz = readSysLong("/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq");
            if (hz <= 0) hz = readSysLong("/sys/kernel/gpu/gpu_clock");
            if (hz <= 0) hz = readSysLong("/sys/class/misc/mali0/device/clock");
            if (hz <= 0) hz = readSysLong("/sys/class/misc/mali0/device/devfreq/devfreq0/cur_freq");
            if (hz <= 0) hz = readSysLong("/sys/module/ged/parameters/gpu_cur_freq");
            if (hz <= 0) hz = readDevfreqGpuFreqHz();
            if (hz > 1_000_000L) p.gpuMhz = (int) (hz / 1_000_000L);
            else if (hz > 10_000L) p.gpuMhz = (int) (hz / 1_000L);
            else if (hz > 0L) p.gpuMhz = (int) hz;
        }
        p.gpuLoadPct = readGpuBusyPct();

        long rssPages = readSelfRssPages();
        if (rssPages > 0) p.appRamMb = (int) ((rssPages * 4096L) / (1024L * 1024L));
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            p.sysTotalMb = mi.totalMem / (1024L * 1024L);
            p.sysUsedMb = Math.max(0L, (mi.totalMem - mi.availMem) / (1024L * 1024L));
        }
        Intent bat = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bat != null) {
            int tTenths = bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
            if (tTenths > 0) p.tempC = tTenths / 10f;
        }
        return p;
    }

    private static long readDevfreqGpuFreqHz() {
        try {
            File devfreq = new File("/sys/class/devfreq");
            File[] dirs = devfreq.listFiles();
            if (dirs == null) return -1L;
            for (File d : dirs) {
                String n = d.getName().toLowerCase(Locale.ROOT);
                if (n.contains("mali") || n.contains("gpu") || n.contains("kgsl")) {
                    long v = readSysLong(new File(d, "cur_freq").getAbsolutePath());
                    if (v > 0L) return v;
                }
            }
        } catch (Throwable ignored) {}
        return -1L;
    }

    private static int readGpuBusyPct() {
        int pct = readFirstInt("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage");
        if (pct >= 0) return clampInt(pct, 0, 100);
        try (BufferedReader br = new BufferedReader(new FileReader("/sys/class/kgsl/kgsl-3d0/gpubusy"))) {
            String line = br.readLine();
            if (line != null) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length >= 2) {
                    long busy = Long.parseLong(parts[0]);
                    long total = Long.parseLong(parts[1]);
                    if (total > 0) return clampInt((int) Math.round((busy * 100.0) / total), 0, 100);
                }
            }
        } catch (Throwable ignored) {}
        String[] maliPaths = {
            "/sys/module/ged/parameters/gpu_loading",
            "/sys/kernel/gpu/gpu_busy",
            "/sys/class/misc/mali0/device/utilization",
            "/proc/mali/utilization"
        };
        for (String path : maliPaths) {
            int val = readFirstInt(path);
            if (val >= 0) return clampInt(val, 0, 100);
        }
        return -1;
    }

    private static long readSysLong(String path) {
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            String line = br.readLine();
            if (line == null) return -1L;
            return Long.parseLong(line.trim());
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    private static int readFirstInt(String path) {
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            String line = br.readLine();
            if (line == null) return -1;
            String cleaned = line.replace("%", "").trim();
            return Integer.parseInt(cleaned);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static long readSelfCpuTicks() {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/stat"))) {
            String line = br.readLine();
            if (line == null) return -1L;
            int rp = line.lastIndexOf(')');
            if (rp < 0 || rp + 2 >= line.length()) return -1L;
            String[] parts = line.substring(rp + 2).trim().split("\\s+");
            if (parts.length <= 12) return -1L;
            return Long.parseLong(parts[11]) + Long.parseLong(parts[12]);
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    private static long readSelfRssPages() {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/statm"))) {
            String line = br.readLine();
            if (line == null) return -1L;
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 2) return -1L;
            return Long.parseLong(parts[1]);
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyPadPrefsFromIntent(intent);
        reloadPerfPrefs();
        if (mHudEnabled) {
            ensurePerfHudCreated();
            applyPerfHudStyle();
        } else if (mFpsView != null) {
            mFpsView.setVisibility(View.GONE);
        }
        bringOverlaysToFront();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mResumed = true;
        CrashReporter.markGameBackground(this, false);
        try {
            nativeSetBackground(false);
        } catch (UnsatisfiedLinkError ignored) {}
        mPerfBusy = false;
        reloadPerfPrefs();
        if (mHudEnabled) {
            ensurePerfHudCreated();
            applyPerfHudStyle();
        } else if (mFpsView != null) {
            mFpsView.setVisibility(View.GONE);
        }
        bringOverlaysToFront();
        if (mPadView != null) {
            if (!mPadView.isEditMode()) mPadView.reloadCustomLayout();
            mPadView.resetTouches();
        }
        hideSystemUI();
        mUiHandler.removeCallbacks(mRehideRunnable);
        mUiHandler.postDelayed(mRehideRunnable, 250);
        if (mHudEnabled && mHudHandler != null) {
            mHudHandler.removeCallbacks(mHudTick);
            mHudHandler.postDelayed(mHudTick, 500);
        }
        mUiHandler.removeCallbacks(mDragonModeTick);
        mUiHandler.postDelayed(mDragonModeTick, 200);
    }

    @Override
    protected void onPause() {
        mResumed = false;
        CrashReporter.markGameBackground(this, true);
        try {
            nativeSetBackground(true);
        } catch (UnsatisfiedLinkError ignored) {}
        mUiHandler.removeCallbacks(mRehideRunnable);
        mUiHandler.removeCallbacks(mDragonModeTick);
        if (mPadView != null && mPadView.isEditMode()) {
            exitInGamePadEditor(false);
        } else if (mPadView != null) {
            mPadView.resetTouches();
        }
        if (mHudHandler != null) mHudHandler.removeCallbacks(mHudTick);
        super.onPause();
    }

    @Override
    protected void onStop() {
        CrashReporter.markGameBackground(this, true);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        mResumed = false;
        if (isFinishing()) {
            CrashReporter.markCleanExit(this);
        }
        mUiHandler.removeCallbacks(mRehideRunnable);
        mUiHandler.removeCallbacks(mDragonModeTick);
        mUiHandler.removeCallbacks(mGameplayStateRunnable);
        if (mHudHandler != null) mHudHandler.removeCallbacks(mHudTick);
        if (mPerfExec != null) mPerfExec.shutdownNow();
        if (Build.VERSION.SDK_INT >= 33 && mBackCallback != null) {
            try {
                getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                        (android.window.OnBackInvokedCallback) mBackCallback);
            } catch (Throwable ignored) {}
            mBackCallback = null;
        }
        closePerformanceHintSession();
        if (Build.VERSION.SDK_INT >= 33) {
            setAndroidGameState(false, android.app.GameState.MODE_NONE);
        }
        super.onDestroy();
    }

    private void setAndroidGameState(boolean isLoading, int mode) {
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            android.app.GameManager gm = getSystemService(android.app.GameManager.class);
            if (gm != null) {
                gm.setGameState(new android.app.GameState(isLoading, mode));
            }
        } catch (Throwable ignored) {}
    }

    private void initPerformanceHintSession() {
        if (Build.VERSION.SDK_INT < 31 || mPerfHintSession != null) return;
        try {
            android.os.PerformanceHintManager phm = getSystemService(android.os.PerformanceHintManager.class);
            if (phm != null) {
                mPerfHintSession = phm.createHintSession(
                        new int[]{ android.os.Process.myTid() },
                        16_666_666L);
            }
        } catch (Throwable ignored) {}
    }

    private void closePerformanceHintSession() {
        if (Build.VERSION.SDK_INT >= 31 && mPerfHintSession != null) {
            try {
                ((android.os.PerformanceHintManager.Session) mPerfHintSession).close();
            } catch (Throwable ignored) {}
            mPerfHintSession = null;
        }
    }

    @Override
    public void onBackPressed() {
        toggleExitOverlay();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (mPadView != null) mPadView.resetTouches();
        if (hasFocus) {
            hideSystemUI();
            bringOverlaysToFront();
            mUiHandler.removeCallbacks(mRehideRunnable);
            mUiHandler.postDelayed(mRehideRunnable, 250);
        }
    }

    @Override
    public void onSystemUiVisibilityChange(int visibility) {
        super.onSystemUiVisibilityChange(visibility);
        if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0
                || (visibility & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0) {
            mUiHandler.removeCallbacks(mRehideRunnable);
            mUiHandler.postDelayed(mRehideRunnable, 550);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            boolean fromPad = GamepadUtils.isRealGamepadEvent(event);
            if (fromPad) {
                // Xbox One/Series BT View button arrives as KEYCODE_BACK on Android;
                // translate it to SELECT so pressing View does not exit the game.
                int devId = event.getDeviceId();
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    SDLControllerManager.onNativePadDown(devId, KeyEvent.KEYCODE_BUTTON_SELECT);
                    return true;
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    SDLControllerManager.onNativePadUp(devId, KeyEvent.KEYCODE_BUTTON_SELECT);
                    return true;
                }
            } else {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    toggleExitOverlay();
                }
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void toggleExitOverlay() {
        if (isFinishing() || isDestroyed() || mExitingToLauncher) return;
        if (mPadView != null && mPadView.isEditMode()) {
            exitInGamePadEditor(false);
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - mLastBackToggleMs < 200L) return;
        mLastBackToggleMs = now;

        ensureExitOverlayCreated();
        if (mExitOverlay == null) return;
        if (mExitOverlay.getVisibility() == View.VISIBLE) {
            hideExitOverlay();
        } else {
            if (mPadView != null) mPadView.resetTouches();
            mExitOverlay.setVisibility(View.VISIBLE);
            mExitOverlay.bringToFront();
        }
    }

    private void hideExitOverlay() {
        if (mExitOverlay != null) mExitOverlay.setVisibility(View.GONE);
        if (mExitConfirmCard != null) mExitConfirmCard.setVisibility(View.VISIBLE);
        if (mQuickMenuCard != null) mQuickMenuCard.setVisibility(View.GONE);
        if (mPadView != null) mPadView.resetTouches();
        hideSystemUI();
        bringOverlaysToFront();
    }

    private void ensureExitOverlayCreated() {
        if (mExitOverlay != null || mLayout == null) return;
        float d = getResources().getDisplayMetrics().density;
        int dp = (int) d;

        mExitOverlay = new FrameLayout(this);
        mExitOverlay.setBackgroundColor(Color.argb(195, 8, 8, 14));
        mExitOverlay.setClickable(true);
        mExitOverlay.setFocusable(true);
        mExitOverlay.setOnTouchListener((v, ev) -> true);
        mExitOverlay.setVisibility(View.GONE);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Math.round(20 * d), Math.round(16 * d), Math.round(20 * d), Math.round(16 * d));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.argb(245, 20, 18, 26));
        cardBg.setCornerRadius(14 * d);
        cardBg.setStroke(Math.max(1, dp), Color.argb(170, 229, 57, 65));
        card.setBackground(cardBg);
        card.setElevation(12 * d);
        mExitConfirmCard = card;

        TextView title = new TextView(this);
        title.setText(R.string.exit_overlay_title);
        title.setTextColor(Color.rgb(245, 243, 240));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        card.addView(title);

        TextView msg = new TextView(this);
        msg.setText(R.string.exit_overlay_message);
        msg.setTextColor(Color.rgb(200, 198, 208));
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        msg.setPadding(0, Math.round(8 * d), 0, Math.round(16 * d));
        card.addView(msg);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);

        TextView btnQuick = new TextView(this);
        btnQuick.setText(R.string.qm_btn_open);
        btnQuick.setTextColor(Color.WHITE);
        btnQuick.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btnQuick.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        btnQuick.setPadding(Math.round(12 * d), Math.round(9 * d), Math.round(12 * d), Math.round(9 * d));
        GradientDrawable qBg = new GradientDrawable();
        qBg.setColor(Color.argb(220, 44, 52, 82));
        qBg.setCornerRadius(8 * d);
        qBg.setStroke(Math.max(1, dp), Color.argb(120, 130, 165, 255));
        btnQuick.setBackground(qBg);
        btnQuick.setOnClickListener(v -> showQuickMenuPanel());
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qLp.rightMargin = Math.round(8 * d);
        btnRow.addView(btnQuick, qLp);

        TextView btnResume = new TextView(this);
        btnResume.setText(R.string.exit_overlay_resume);
        btnResume.setTextColor(Color.WHITE);
        btnResume.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btnResume.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        btnResume.setPadding(Math.round(12 * d), Math.round(9 * d), Math.round(12 * d), Math.round(9 * d));
        GradientDrawable resumeBg = new GradientDrawable();
        resumeBg.setColor(Color.argb(200, 56, 56, 74));
        resumeBg.setCornerRadius(8 * d);
        resumeBg.setStroke(Math.max(1, dp), Color.argb(80, 255, 255, 255));
        btnResume.setBackground(resumeBg);
        btnResume.setOnClickListener(v -> hideExitOverlay());
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.rightMargin = Math.round(8 * d);
        btnRow.addView(btnResume, rLp);

        TextView btnExit = new TextView(this);
        btnExit.setText(R.string.exit_overlay_exit);
        btnExit.setTextColor(Color.WHITE);
        btnExit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btnExit.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        btnExit.setPadding(Math.round(12 * d), Math.round(9 * d), Math.round(12 * d), Math.round(9 * d));
        GradientDrawable exitBg = new GradientDrawable();
        exitBg.setColor(Color.rgb(198, 40, 48));
        exitBg.setCornerRadius(8 * d);
        exitBg.setStroke(Math.max(1, dp), Color.rgb(229, 57, 65));
        btnExit.setBackground(exitBg);
        btnExit.setOnClickListener(v -> exitToLauncher());
        btnRow.addView(btnExit);

        card.addView(btnRow);
        int cW = Math.min(Math.round(390 * d), Math.round(getResources().getDisplayMetrics().widthPixels * 0.88f));
        FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(
                cW, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        mExitOverlay.addView(card, cLp);

        mQuickMenuCard = new LinearLayout(this);
        mQuickMenuCard.setOrientation(LinearLayout.VERTICAL);
        mQuickMenuCard.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(14 * d));
        GradientDrawable qCardBg = new GradientDrawable();
        qCardBg.setColor(Color.argb(245, 20, 18, 26));
        qCardBg.setCornerRadius(14 * d);
        qCardBg.setStroke(Math.max(1, dp), Color.argb(170, 229, 57, 65));
        mQuickMenuCard.setBackground(qCardBg);
        mQuickMenuCard.setElevation(12 * d);
        mQuickMenuCard.setVisibility(View.GONE);
        int qW = Math.min(Math.round(520 * d), Math.round(getResources().getDisplayMetrics().widthPixels * 0.88f));
        int qH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.86f);
        FrameLayout.LayoutParams qCardLp = new FrameLayout.LayoutParams(qW, qH, Gravity.CENTER);
        mExitOverlay.addView(mQuickMenuCard, qCardLp);

        RelativeLayout.LayoutParams oLp = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT);
        mLayout.addView(mExitOverlay, oLp);
    }

    private void showQuickMenuPanel() {
        if (mQuickMenuCard == null || mExitConfirmCard == null) return;
        float d = getResources().getDisplayMetrics().density;
        IniStore ini = new IniStore(new File("/sdcard/Drakengard3/dod3.ini"));
        mQuickMenuCard.removeAllViews();

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(0, 0, 0, Math.round(8 * d));

        TextView qt = new TextView(this);
        qt.setText(R.string.qm_title);
        qt.setTextColor(Color.rgb(245, 243, 240));
        qt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        qt.setTypeface(Typeface.SERIF, Typeface.BOLD);
        hdr.addView(qt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnDone = new TextView(this);
        btnDone.setText(R.string.exit_overlay_resume);
        btnDone.setTextColor(Color.WHITE);
        btnDone.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btnDone.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        btnDone.setPadding(Math.round(12 * d), Math.round(6 * d), Math.round(12 * d), Math.round(6 * d));
        GradientDrawable dBg = new GradientDrawable();
        dBg.setColor(Color.rgb(198, 40, 48));
        dBg.setCornerRadius(7 * d);
        btnDone.setBackground(dBg);
        btnDone.setOnClickListener(v -> hideExitOverlay());
        hdr.addView(btnDone);
        mQuickMenuCard.addView(hdr);

        try {
            String drvInfo = nativeGetVulkanDriverInfo();
            if (drvInfo != null && !drvInfo.isEmpty()) {
                TextView drvTv = new TextView(this);
                drvTv.setText(drvInfo);
                drvTv.setTextColor(Color.rgb(160, 160, 180));
                drvTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                drvTv.setPadding(0, 0, 0, Math.round(6 * d));
                mQuickMenuCard.addView(drvTv);
            }
        } catch (Throwable ignored) {}

        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        String rawScale = ini.get("RSX_SCALE", "1").trim();
        if (rawScale.isEmpty() || "1.0".equals(rawScale)) rawScale = "1";
        addQmChoice(body, d, getString(R.string.gfx_res_title),
                new String[]{ "0.5x", "0.67x", "0.75x", "1.0x", "1.25x", "1.5x" },
                new String[]{ "0.5", "0.67", "0.75", "1", "1.25", "1.5" },
                rawScale, v -> applyLiveIni(ini, "RSX_SCALE", v));

        addQmChoice(body, d, getString(R.string.gfx_fps_title),
                new String[]{ "30", "40", "45", "60", "90", "120", getString(R.string.home_fps_adaptive), getString(R.string.home_fps_uncapped) },
                new String[]{ "", "40", "45", "60", "90", "120", "adaptive", "uncapped" },
                ini.get("DOD3_FPS", ""), v -> applyLiveIni(ini, "DOD3_FPS", v));

        addQmChoice(body, d, getString(R.string.gfx_aspect_title),
                new String[]{ "16:9", "16:10", getString(R.string.opt_auto), "20:9", "21:9" },
                new String[]{ "", "16:10", "auto", "20:9", "21:9" },
                ini.get("DOD3_ASPECT", ""), v -> applyLiveIni(ini, "DOD3_ASPECT", v));

        addQmChoice(body, d, getString(R.string.gfx_fov_title),
                new String[]{ getString(R.string.opt_original), "+5°", "+10°", "+15°", "+20°", "+25°", "+30°" },
                new String[]{ "", "5", "10", "15", "20", "25", "30" },
                ini.get("DOD3_FOV", ""), v -> applyLiveIni(ini, "DOD3_FOV", v));

        addQmChoice(body, d, getString(R.string.gfx_fsr_title),
                new String[]{ getString(R.string.opt_off), "FSR 1.0", "RCAS" },
                new String[]{ "", "1", "2" },
                ini.get("RSX_FSR", "").toLowerCase(), v -> applyLiveIni(ini, "RSX_FSR", v));

        addQmChoice(body, d, getString(R.string.gfx_fsr_sharp_title),
                new String[]{ "0.3", "0.5", "0.7", "0.9" },
                new String[]{ "0.3", "0.5", "0.7", "0.9" },
                ini.get("RSX_FSR_SHARP", "0.7"), v -> applyLiveIni(ini, "RSX_FSR_SHARP", v));

        addQmChoice(body, d, getString(R.string.gfx_af_title),
                new String[]{ "1x", "4x", "8x", "16x" },
                new String[]{ "1", "4", "8", "16" },
                ini.get("RSX_ANISO", "4"), v -> applyLiveIni(ini, "RSX_ANISO", v));

        addQmChoice(body, d, getString(R.string.gfx_blood_title),
                new String[]{ getString(R.string.opt_original), getString(R.string.gfx_blood_border), getString(R.string.opt_off) },
                new String[]{ "", "border", "0" },
                ini.get("DOD3_SCREEN_BLOOD", ""), v -> applyLiveIni(ini, "DOD3_SCREEN_BLOOD", v));

        addQmSwitch(body, d, getString(R.string.gfx_aa_title), "fxaa".equalsIgnoreCase(ini.get("RSX_AA", "")),
                on -> applyLiveIni(ini, "RSX_AA", on ? "fxaa" : ""));
        addQmSwitch(body, d, getString(R.string.gfx_postfx_title), ini.getBool("DOD3_POSTFX", true),
                on -> applyLiveIni(ini, "DOD3_POSTFX", on ? "" : "0"));
        addQmSwitch(body, d, getString(R.string.gfx_dof_title), ini.getBool("DOD3_DOF", true),
                on -> applyLiveIni(ini, "DOD3_DOF", on ? "" : "0"));
        addQmSwitch(body, d, getString(R.string.gfx_mblur_title), ini.getBool("DOD3_MOTION_BLUR", true),
                on -> applyLiveIni(ini, "DOD3_MOTION_BLUR", on ? "" : "0"));
        addQmSwitch(body, d, getString(R.string.gfx_low_latency_title), ini.getBool("DOD3_LOW_LATENCY", false),
                on -> applyLiveIni(ini, "DOD3_LOW_LATENCY", on ? "1" : ""));

        SharedPreferences prefs = getSharedPreferences("dod3_android", MODE_PRIVATE);
        addQmSwitch(body, d, getString(R.string.perf_show_title), mHudEnabled, on -> {
            mHudEnabled = on;
            prefs.edit().putBoolean("fps_hud", on).apply();
            if (on) {
                ensurePerfHudCreated();
                applyPerfHudStyle();
                if (mHudHandler != null) {
                    mHudHandler.removeCallbacks(mHudTick);
                    mHudHandler.postDelayed(mHudTick, 200);
                }
            } else if (mFpsView != null) {
                mFpsView.setVisibility(View.GONE);
            }
        });
        addQmSwitch(body, d, getString(R.string.sys_pad_vis_title), prefs.getBoolean("pad_visible", true), on -> {
            prefs.edit().putBoolean("pad_visible", on).apply();
            applyPadVisibility(on, prefs.getInt("pad_opacity", 75));
        });

        addQmLabel(body, d, getString(R.string.cheats_sec_title));
        addQmSwitch(body, d, getString(R.string.cheat_health_title), ini.getBool("DOD3_CHEAT_HEALTH", false),
                on -> applyLiveIni(ini, "DOD3_CHEAT_HEALTH", on ? "1" : ""));
        addQmSwitch(body, d, getString(R.string.cheat_intoner_title), ini.getBool("DOD3_CHEAT_INTONER", false),
                on -> applyLiveIni(ini, "DOD3_CHEAT_INTONER", on ? "1" : ""));
        addQmSwitch(body, d, getString(R.string.cheat_items_title), ini.getBool("DOD3_CHEAT_ITEMS", false),
                on -> applyLiveIni(ini, "DOD3_CHEAT_ITEMS", on ? "1" : ""));
        addQmSwitch(body, d, getString(R.string.cheat_time_title), ini.getBool("DOD3_CHEAT_TIME", false),
                on -> applyLiveIni(ini, "DOD3_CHEAT_TIME", on ? "1" : ""));
        addQmSwitch(body, d, getString(R.string.cheat_song_title), ini.getBool("DOD3_SONG_AUTOPLAY", false),
                on -> applyLiveIni(ini, "DOD3_SONG_AUTOPLAY", on ? "1" : ""));

        addQmLabel(body, d, getString(R.string.cheats_exp_title));
        addQmSwitch(body, d, getString(R.string.cheat_stamina_title), ini.getBool("DOD3_CHEAT_STAMINA", false),
                on -> applyLiveIni(ini, "DOD3_CHEAT_STAMINA", on ? "1" : ""));
        addQmSwitch(body, d, getString(R.string.cheat_air_title), ini.getBool("DOD3_CHEAT_AIR_STEP", false),
                on -> applyLiveIni(ini, "DOD3_CHEAT_AIR_STEP", on ? "1" : ""));
        addQmSwitch(body, d, getString(R.string.cheat_ohk_title), ini.getBool("DOD3_CHEAT_OHK", false),
                on -> applyLiveIni(ini, "DOD3_CHEAT_OHK", on ? "1" : ""));
        addQmSwitch(body, d, getString(R.string.cheat_allies_title), ini.getBool("DOD3_CHEAT_ALLIES", false),
                on -> applyLiveIni(ini, "DOD3_CHEAT_ALLIES", on ? "1" : ""));
        addQmChoice(body, d, getString(R.string.cheat_exp_title),
                new String[]{ "1x", "2x", "5x" }, new String[]{ "", "2", "5" },
                ini.get("DOD3_CHEAT_EXP", ""), v -> applyLiveIni(ini, "DOD3_CHEAT_EXP", v));
        addQmSwitch(body, d, getString(R.string.cheat_materials_title), ini.getBool("DOD3_CHEAT_MATERIALS", false),
                on -> applyLiveIni(ini, "DOD3_CHEAT_MATERIALS", on ? "1" : ""));
        addQmSwitch(body, d, getString(R.string.cheat_gold_title), ini.getBool("DOD3_CHEAT_GOLD", false),
                on -> applyLiveIni(ini, "DOD3_CHEAT_GOLD", on ? "1" : ""));

        addEbootToolsSection(body, d);

        sv.addView(body);
        mQuickMenuCard.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        mExitConfirmCard.setVisibility(View.GONE);
        mQuickMenuCard.setVisibility(View.VISIBLE);
    }

    private void applyLiveIni(IniStore ini, String key, String val) {
        ini.set(key, val);
        try {
            nativeSetRuntimeOption(key, val != null ? val : "");
        } catch (UnsatisfiedLinkError ignored) {}
    }

    private boolean safeIsFreeCamActive() {
        try {
            return nativeIsFreeCamActive();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void addEbootToolsSection(LinearLayout parent, float d) {
        addQmLabel(parent, d, getString(R.string.qm_eboot_tools_title));

        TextView statusTv = new TextView(this);
        statusTv.setTextColor(Color.rgb(175, 175, 195));
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        statusTv.setPadding(0, Math.round(2 * d), 0, Math.round(6 * d));
        statusTv.setVisibility(View.GONE);

        final TextView[] freeCamBtnRef = { null };
        final Runnable syncFreeCamBtn = () -> {
            if (freeCamBtnRef[0] == null) return;
            boolean active = safeIsFreeCamActive();
            freeCamBtnRef[0].setText(active ? getString(R.string.qm_eboot_exit_freecam) : "FreeCam");
            styleQmPill(freeCamBtnRef[0], d, active);
        };

        QmStrCb runCmd = rawCmd -> {
            String cmd = rawCmd != null ? rawCmd.trim() : "";
            if (cmd.isEmpty()) return;
            statusTv.setVisibility(View.VISIBLE);
            statusTv.setText(getString(R.string.qm_eboot_cmd_sent, cmd));
            try {
                nativeRunConsoleCommand(cmd);
                mUiHandler.postDelayed(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    syncFreeCamBtn.run();
                    try {
                        String out = nativeGetConsoleOutput();
                        if (out != null && !out.isEmpty()) {
                            statusTv.setText(cmd + " -> " + out);
                        }
                    } catch (Throwable ignored) {}
                }, 320L);
            } catch (Throwable ignored) {}
        };

        HorizontalScrollView hs1 = new HorizontalScrollView(this);
        hs1.setHorizontalScrollBarEnabled(false);
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);

        final int st0 = safeGetPhotoModeState();
        final boolean freeCamNow = (st0 & 1) != 0;
        final boolean frozenNow = (st0 & 2) != 0;
        final boolean hudHiddenNow = (st0 & 4) != 0;
        final int slomoNow = (st0 >>> 3) & 0xF;

        TextView btnFreeCam = makeQmToolPill(d,
                freeCamNow ? getString(R.string.qm_eboot_exit_freecam) : "FreeCam", freeCamNow);
        freeCamBtnRef[0] = btnFreeCam;
        btnFreeCam.setOnClickListener(v -> {
            nativeRunPhotoAction(0);
            syncFreeCamBtn.run();
        });

        TextView btnPhotoCombo = makeQmToolPill(d, "Photo Mode", freeCamNow && frozenNow && hudHiddenNow);
        btnPhotoCombo.setOnClickListener(v -> {
            nativeRunPhotoAction(8);
            hideExitOverlay();
        });

        TextView btnHud = makeQmToolPill(d, "HUD", hudHiddenNow);
        btnHud.setOnClickListener(v -> {
            nativeRunPhotoAction(2);
            styleQmPill(btnHud, d, (safeGetPhotoModeState() & 4) != 0);
        });

        TextView btnFreeze = makeQmToolPill(d, getString(R.string.photo_btn_freeze), frozenNow);
        btnFreeze.setOnClickListener(v -> {
            nativeRunPhotoAction(1);
            styleQmPill(btnFreeze, d, (safeGetPhotoModeState() & 2) != 0);
        });

        TextView btnPause = makeQmToolPill(d, "Pause", mQmPaused);
        btnPause.setOnClickListener(v -> {
            mQmPaused = !mQmPaused;
            styleQmPill(btnPause, d, mQmPaused);
            runCmd.onPick("Pause");
        });

        TextView btnStatUnit = makeQmToolPill(d, "Stat Unit", mQmStatUnit);
        btnStatUnit.setOnClickListener(v -> {
            mQmStatUnit = !mQmStatUnit;
            styleQmPill(btnStatUnit, d, mQmStatUnit);
            runCmd.onPick("Stat Unit");
        });

        TextView btnStatFps = makeQmToolPill(d, "Stat FPS", mQmStatFps);
        btnStatFps.setOnClickListener(v -> {
            mQmStatFps = !mQmStatFps;
            styleQmPill(btnStatFps, d, mQmStatFps);
            runCmd.onPick("Stat FPS");
        });

        for (TextView p : new TextView[]{ btnFreeCam, btnPhotoCombo, btnHud, btnFreeze, btnPause, btnStatUnit, btnStatFps }) {
            addQmToolPillToRow(row1, p, d);
        }
        hs1.addView(row1);
        parent.addView(hs1);

        HorizontalScrollView hs2 = new HorizontalScrollView(this);
        hs2.setHorizontalScrollBarEnabled(false);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);

        final String[] slomoLabels = { "Slomo 1.0x", "Slomo 0.5x", "Slomo 0.25x" };
        TextView btnSlomo = makeQmToolPill(d, slomoLabels[slomoNow % 3], slomoNow != 0);
        TextView btnFovMinus = makeQmToolPill(d, "FOV -", false);
        TextView btnFovReset = makeQmToolPill(d, "FOV 0", false);
        TextView btnFovPlus = makeQmToolPill(d, "FOV +", false);
        TextView btnTeleport = makeQmToolPill(d, getString(R.string.photo_btn_tp), false);
        TextView btnWire = makeQmToolPill(d, "Wireframe", mQmWireframe);
        TextView btnReset = makeQmToolPill(d, getString(R.string.qm_eboot_reset_all), false);
        TextView btnHelp = makeQmToolPill(d, getString(R.string.qm_eboot_help_btn), false);

        btnSlomo.setOnClickListener(v -> {
            nativeRunPhotoAction(3);
            int idx = (safeGetPhotoModeState() >>> 3) & 0xF;
            btnSlomo.setText(slomoLabels[idx % 3]);
            styleQmPill(btnSlomo, d, idx != 0);
        });
        btnFovMinus.setOnClickListener(v -> nativeRunPhotoAction(4));
        btnFovReset.setOnClickListener(v -> nativeRunPhotoAction(6));
        btnFovPlus.setOnClickListener(v -> nativeRunPhotoAction(5));
        btnTeleport.setOnClickListener(v -> nativeRunPhotoAction(7));
        btnWire.setOnClickListener(v -> {
            mQmWireframe = !mQmWireframe;
            styleQmPill(btnWire, d, mQmWireframe);
            runCmd.onPick(mQmWireframe ? "Viewmode Wireframe" : "Viewmode Lit");
        });
        btnReset.setOnClickListener(v -> {
            nativeRunPhotoAction(9);
            styleQmPill(btnFreeCam, d, false);
            styleQmPill(btnPhotoCombo, d, false);
            styleQmPill(btnHud, d, false);
            styleQmPill(btnFreeze, d, false);
            btnSlomo.setText(slomoLabels[0]);
            styleQmPill(btnSlomo, d, false);
            if (mQmPaused) { mQmPaused = false; styleQmPill(btnPause, d, false); runCmd.onPick("Pause"); }
            if (mQmFreezeAll) { mQmFreezeAll = false; runCmd.onPick("FreezeAll"); }
            if (mQmStatUnit) { mQmStatUnit = false; styleQmPill(btnStatUnit, d, false); runCmd.onPick("Stat Unit"); }
            if (mQmStatFps) { mQmStatFps = false; styleQmPill(btnStatFps, d, false); runCmd.onPick("Stat FPS"); }
            mQmWireframe = false; styleQmPill(btnWire, d, false); runCmd.onPick("Viewmode Lit");
        });
        btnHelp.setOnClickListener(v -> {
            new AlertDialog.Builder(this, R.style.PDG3DialogTheme)
                    .setTitle(R.string.qm_eboot_help_title)
                    .setMessage(R.string.qm_eboot_help_body)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        });

        for (TextView p : new TextView[]{ btnSlomo, btnFovMinus, btnFovReset, btnFovPlus, btnTeleport, btnWire, btnReset, btnHelp }) {
            addQmToolPillToRow(row2, p, d);
        }
        hs2.addView(row2);
        parent.addView(hs2);

        addQmSwitch(parent, d, getString(R.string.photo_legend_switch), mPhotoLegendEnabled, on -> {
            mPhotoLegendEnabled = on;
            mPhotoLegendManualHidden = false;
            getSharedPreferences("dod3_android", MODE_PRIVATE)
                    .edit().putBoolean("photo_legend_enabled", on).apply();
            updatePhotoBarVisibility(safeGetPhotoModeState());
        });

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(0, Math.round(2 * d), 0, Math.round(4 * d));

        EditText cmdInput = new EditText(this);
        cmdInput.setHint(R.string.qm_eboot_cmd_hint);
        cmdInput.setHintTextColor(Color.rgb(130, 130, 150));
        cmdInput.setTextColor(Color.rgb(245, 243, 240));
        cmdInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        cmdInput.setSingleLine(true);
        cmdInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        cmdInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        cmdInput.setPadding(Math.round(9 * d), Math.round(6 * d), Math.round(9 * d), Math.round(6 * d));
        GradientDrawable inBg = new GradientDrawable();
        inBg.setColor(Color.rgb(30, 30, 42));
        inBg.setCornerRadius(6 * d);
        inBg.setStroke(Math.max(1, (int) d), Color.argb(90, 255, 255, 255));
        cmdInput.setBackground(inBg);
        cmdInput.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                runCmd.onPick(cmdInput.getText().toString());
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        inLp.rightMargin = Math.round(6 * d);
        inputRow.addView(cmdInput, inLp);

        TextView btnRun = new TextView(this);
        btnRun.setText(R.string.qm_eboot_cmd_run);
        btnRun.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        btnRun.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        btnRun.setPadding(Math.round(12 * d), Math.round(6 * d), Math.round(12 * d), Math.round(6 * d));
        styleQmPill(btnRun, d, true);
        btnRun.setOnClickListener(v -> runCmd.onPick(cmdInput.getText().toString()));
        inputRow.addView(btnRun);
        parent.addView(inputRow);
        parent.addView(statusTv);
    }

    private TextView makeQmToolPill(float d, String label, boolean active) {
        TextView pill = new TextView(this);
        pill.setText(label);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        pill.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        pill.setPadding(Math.round(9 * d), Math.round(5 * d), Math.round(9 * d), Math.round(5 * d));
        styleQmPill(pill, d, active);
        return pill;
    }

    private void addQmToolPillToRow(LinearLayout row, TextView pill, float d) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Math.round(5 * d);
        lp.bottomMargin = Math.round(5 * d);
        row.addView(pill, lp);
    }

    private void addQmLabel(LinearLayout parent, float d, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.rgb(229, 90, 96));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.SERIF, Typeface.BOLD);
        tv.setPadding(0, Math.round(10 * d), 0, Math.round(4 * d));
        parent.addView(tv);
    }

    private interface QmStrCb { void onPick(String v); }
    private interface QmBoolCb { void onToggle(boolean b); }

    private void addQmChoice(LinearLayout parent, float d, String label, String[] names, String[] vals, String cur, QmStrCb cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, Math.round(4 * d), 0, Math.round(4 * d));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Color.rgb(225, 224, 232));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        t.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        row.addView(t);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] btns = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView b = new TextView(this);
            b.setText(names[i]);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            b.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            b.setPadding(Math.round(9 * d), Math.round(4 * d), Math.round(9 * d), Math.round(4 * d));
            styleQmPill(b, d, vals[i].equalsIgnoreCase(cur));
            b.setOnClickListener(v -> {
                for (int k = 0; k < btns.length; k++) styleQmPill(btns[k], d, k == idx);
                cb.onPick(vals[idx]);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Math.round(5 * d);
            lp.topMargin = Math.round(3 * d);
            pills.addView(b, lp);
            btns[i] = b;
        }
        hs.addView(pills);
        row.addView(hs);
        parent.addView(row);
    }

    private void addQmSwitch(LinearLayout parent, float d, String label, boolean init, QmBoolCb cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(5 * d), 0, Math.round(5 * d));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Color.rgb(225, 224, 232));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final boolean[] st = { init };
        TextView pill = new TextView(this);
        pill.setText(init ? R.string.opt_on : R.string.opt_off);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        pill.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        pill.setPadding(Math.round(11 * d), Math.round(4 * d), Math.round(11 * d), Math.round(4 * d));
        styleQmPill(pill, d, init);
        row.setOnClickListener(v -> {
            st[0] = !st[0];
            pill.setText(st[0] ? R.string.opt_on : R.string.opt_off);
            styleQmPill(pill, d, st[0]);
            cb.onToggle(st[0]);
        });
        row.addView(pill);
        parent.addView(row);
    }

    private void styleQmPill(TextView b, float d, boolean active) {
        b.setTextColor(active ? Color.WHITE : Color.rgb(175, 175, 190));
        GradientDrawable g = new GradientDrawable();
        g.setColor(active ? Color.rgb(198, 40, 48) : Color.argb(180, 46, 46, 62));
        g.setCornerRadius(6 * d);
        g.setStroke(Math.max(1, (int) d), active ? Color.rgb(229, 90, 96) : Color.argb(90, 255, 255, 255));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(64, 255, 255, 255)), g, null));
    }

    private void pollTrophyToast() {
        Object[] arr;
        try {
            arr = nativePollTrophyToast();
        } catch (Throwable ignored) {
            return;
        }
        if (arr == null || arr.length < 3) return;
        String grade = arr[0] instanceof String ? (String) arr[0] : "B";
        String name = arr[1] instanceof String ? (String) arr[1] : "";
        String detail = arr[2] instanceof String ? (String) arr[2] : "";
        byte[] png = arr.length > 3 && arr[3] instanceof byte[] ? (byte[]) arr[3] : null;
        showTrophyToast(grade, name, detail, png);
    }

    private void showTrophyToast(String grade, String name, String detail, byte[] png) {
        if (mLayout == null || isFinishing() || isDestroyed()) return;
        float d = getResources().getDisplayMetrics().density;
        if (mTrophyToastView == null) {
            mTrophyToastView = new LinearLayout(this);
            mTrophyToastView.setOrientation(LinearLayout.HORIZONTAL);
            mTrophyToastView.setGravity(Gravity.CENTER_VERTICAL);
            mTrophyToastView.setPadding(Math.round(12 * d), Math.round(8 * d), Math.round(14 * d), Math.round(8 * d));
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                    RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
            lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            lp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
            lp.topMargin = Math.round(36 * d);
            lp.rightMargin = Math.round(14 * d);
            mLayout.addView(mTrophyToastView, lp);
        }
        mTrophyToastView.removeAllViews();

        int strokeCol = Color.rgb(205, 127, 50); // Bronze
        String gradeText = getString(R.string.trophy_grade_bronze);
        if ("P".equalsIgnoreCase(grade)) {
            strokeCol = Color.rgb(160, 220, 255);
            gradeText = getString(R.string.trophy_grade_platinum);
        } else if ("G".equalsIgnoreCase(grade)) {
            strokeCol = Color.rgb(245, 200, 75);
            gradeText = getString(R.string.trophy_grade_gold);
        } else if ("S".equalsIgnoreCase(grade)) {
            strokeCol = Color.rgb(210, 218, 230);
            gradeText = getString(R.string.trophy_grade_silver);
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(235, 18, 18, 28));
        bg.setCornerRadius(10 * d);
        bg.setStroke(Math.max(1, (int) (1.5f * d)), strokeCol);
        mTrophyToastView.setBackground(bg);

        if (png != null && png.length > 0) {
            Bitmap bmp = BitmapFactory.decodeByteArray(png, 0, png.length);
            if (bmp != null) {
                ImageView iv = new ImageView(this);
                iv.setImageBitmap(bmp);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(40 * d), Math.round(40 * d));
                ilp.rightMargin = Math.round(10 * d);
                mTrophyToastView.addView(iv, ilp);
            }
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView top = new TextView(this);
        top.setText(getString(R.string.trophy_toast_hdr, gradeText));
        top.setTextColor(strokeCol);
        top.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        top.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        col.addView(top);

        TextView titleTv = new TextView(this);
        titleTv.setText(name);
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        titleTv.setTypeface(Typeface.SERIF, Typeface.BOLD);
        titleTv.setMaxWidth(Math.round(240 * d));
        col.addView(titleTv);

        if (detail != null && !detail.isEmpty()) {
            TextView detTv = new TextView(this);
            detTv.setText(detail);
            detTv.setTextColor(Color.rgb(195, 195, 210));
            detTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            detTv.setMaxWidth(Math.round(240 * d));
            detTv.setMaxLines(2);
            col.addView(detTv);
        }
        mTrophyToastView.addView(col);
        mTrophyToastView.setAlpha(0f);
        mTrophyToastView.setVisibility(View.VISIBLE);
        mTrophyToastView.bringToFront();
        mTrophyToastView.animate().alpha(1f).setDuration(220L).start();
        mUiHandler.removeCallbacks(mHideTrophyToast);
        mUiHandler.postDelayed(mHideTrophyToast, 4200L);
    }

    private int safeGetPhotoModeState() {
        try {
            return nativeGetPhotoModeState();
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private void pollPhotoAndComboUi() {
        String toast = null;
        try {
            toast = nativePollComboToast();
        } catch (Throwable ignored) {}
        if (toast != null && !toast.isEmpty() && !mCleanScreenshotHidden) {
            showComboToast(toast);
        }
        int st = safeGetPhotoModeState();
        boolean fc = (st & 1) != 0;
        int seq = (st >>> 16) & 0xFF;
        if (fc != mLastFreeCamPoll) {
            mLastFreeCamPoll = fc;
            mPhotoLegendManualHidden = false;
            if (!fc && mCleanScreenshotHidden) restoreFromCleanScreenshot();
        }
        if (seq != mLastLegendSeq) {
            mLastLegendSeq = seq;
            if (fc) {
                if (mCleanScreenshotHidden) {
                    restoreFromCleanScreenshot();
                } else {
                    mPhotoLegendManualHidden = !mPhotoLegendManualHidden;
                    showComboToast(mPhotoLegendManualHidden ? "Legend Hidden (R1)" : "Legend Shown (R1)");
                }
            }
        }
        updatePhotoBarVisibility(st);
    }

    private void showComboToast(String msg) {
        if (mLayout == null || isFinishing() || isDestroyed() || msg == null || msg.isEmpty()) return;
        float d = getResources().getDisplayMetrics().density;
        if (mComboToastView == null) {
            mComboToastView = new TextView(this);
            mComboToastView.setTextColor(Color.WHITE);
            mComboToastView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            mComboToastView.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            mComboToastView.setPadding(Math.round(14 * d), Math.round(6 * d), Math.round(14 * d), Math.round(6 * d));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.argb(225, 22, 22, 34));
            bg.setCornerRadius(16 * d);
            bg.setStroke(Math.max(1, (int) d), Color.argb(190, 229, 57, 65));
            mComboToastView.setBackground(bg);
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                    RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
            lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            lp.addRule(RelativeLayout.CENTER_HORIZONTAL);
            lp.topMargin = Math.round(52 * d);
            mLayout.addView(mComboToastView, lp);
        }
        RelativeLayout.LayoutParams clp = (RelativeLayout.LayoutParams) mComboToastView.getLayoutParams();
        if (clp != null) {
            boolean barUp = !mCleanScreenshotHidden && mPhotoBarView != null && mPhotoBarView.getVisibility() == View.VISIBLE;
            clp.topMargin = Math.round((barUp ? 118 : mCleanScreenshotHidden ? 16 : 52) * d);
            mComboToastView.setLayoutParams(clp);
        }
        mComboToastView.setText(msg);
        mComboToastView.setAlpha(0f);
        mComboToastView.setVisibility(View.VISIBLE);
        mComboToastView.bringToFront();
        mComboToastView.animate().alpha(1f).setDuration(140L).start();
        mUiHandler.removeCallbacks(mHideComboToast);
        mUiHandler.postDelayed(mHideComboToast, 1500L);
    }

    private void ensurePhotoBarCreated() {
        if (mPhotoBarView != null || mLayout == null) return;
        float d = getResources().getDisplayMetrics().density;
        mPhotoBarView = new LinearLayout(this);
        mPhotoBarView.setOrientation(LinearLayout.VERTICAL);
        mPhotoBarView.setGravity(Gravity.CENTER_HORIZONTAL);
        mPhotoBarView.setPadding(Math.round(8 * d), Math.round(5 * d), Math.round(8 * d), Math.round(5 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(215, 16, 16, 24));
        bg.setCornerRadius(10 * d);
        bg.setStroke(Math.max(1, (int) d), Color.argb(135, 229, 57, 65));
        mPhotoBarView.setBackground(bg);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        mPhotoFreezeBtn = makeQmToolPill(d, getString(R.string.photo_btn_freeze), false);
        mPhotoFreezeBtn.setOnClickListener(v -> nativeRunPhotoAction(1));

        mPhotoHudBtn = makeQmToolPill(d, getString(R.string.photo_btn_hud), false);
        mPhotoHudBtn.setOnClickListener(v -> nativeRunPhotoAction(2));

        mPhotoSlomoBtn = makeQmToolPill(d, "1.0x", false);
        mPhotoSlomoBtn.setOnClickListener(v -> nativeRunPhotoAction(3));

        TextView btnFovM = makeQmToolPill(d, "FOV-", false);
        btnFovM.setOnClickListener(v -> nativeRunPhotoAction(4));

        mPhotoFovTv = new TextView(this);
        mPhotoFovTv.setText("70");
        mPhotoFovTv.setTextColor(Color.rgb(225, 225, 238));
        mPhotoFovTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        mPhotoFovTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        mPhotoFovTv.setPadding(Math.round(4 * d), 0, Math.round(6 * d), 0);

        TextView btnFovP = makeQmToolPill(d, "FOV+", false);
        btnFovP.setOnClickListener(v -> nativeRunPhotoAction(5));

        TextView btnTp = makeQmToolPill(d, getString(R.string.photo_btn_tp), false);
        btnTp.setOnClickListener(v -> nativeRunPhotoAction(7));

        TextView btnHideUi = makeQmToolPill(d, getString(R.string.photo_btn_hide_ui), false);
        btnHideUi.setOnClickListener(v -> enterCleanScreenshotMode());

        TextView btnExit = makeQmToolPill(d, getString(R.string.photo_btn_exit), true);
        btnExit.setOnClickListener(v -> nativeRunPhotoAction(0));

        addQmToolPillToRow(btnRow, mPhotoFreezeBtn, d);
        addQmToolPillToRow(btnRow, mPhotoHudBtn, d);
        addQmToolPillToRow(btnRow, mPhotoSlomoBtn, d);
        addQmToolPillToRow(btnRow, btnFovM, d);
        btnRow.addView(mPhotoFovTv);
        addQmToolPillToRow(btnRow, btnFovP, d);
        addQmToolPillToRow(btnRow, btnTp, d);
        addQmToolPillToRow(btnRow, btnHideUi, d);
        btnRow.addView(btnExit);

        mPhotoLegendView = new TextView(this);
        mPhotoLegendView.setText(R.string.photo_legend_controls);
        mPhotoLegendView.setTextColor(Color.rgb(190, 195, 212));
        mPhotoLegendView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        mPhotoLegendView.setPadding(Math.round(2 * d), Math.round(4 * d), Math.round(2 * d), 0);

        mPhotoBarView.addView(btnRow);
        mPhotoBarView.addView(mPhotoLegendView);
        mPhotoBarView.setVisibility(View.GONE);

        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
        lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        lp.addRule(RelativeLayout.CENTER_HORIZONTAL);
        lp.topMargin = Math.round(48 * d);
        mLayout.addView(mPhotoBarView, lp);
    }

    private void updatePhotoBarVisibility(int st) {
        boolean fc = (st & 1) != 0;
        boolean shouldShow = fc && mPhotoLegendEnabled && !mPhotoLegendManualHidden && !mCleanScreenshotHidden
                && (mExitOverlay == null || mExitOverlay.getVisibility() != View.VISIBLE);
        if (!shouldShow) {
            if (mPhotoBarView != null) mPhotoBarView.setVisibility(View.GONE);
            return;
        }
        ensurePhotoBarCreated();
        if (mPhotoBarView == null) return;
        float d = getResources().getDisplayMetrics().density;
        boolean frozen = (st & 2) != 0;
        boolean hudHidden = (st & 4) != 0;
        int slomoIdx = (st >>> 3) & 0xF;
        int fov = (st >>> 8) & 0xFF;
        styleQmPill(mPhotoFreezeBtn, d, frozen);
        styleQmPill(mPhotoHudBtn, d, hudHidden);
        final String[] slabels = { "1.0x", "0.5x", "0.25x" };
        mPhotoSlomoBtn.setText(slabels[slomoIdx % 3]);
        styleQmPill(mPhotoSlomoBtn, d, slomoIdx != 0);
        if (mPhotoFovTv != null) mPhotoFovTv.setText(fov > 0 ? (fov + "°") : "70°");
        if (mPhotoBarView.getVisibility() != View.VISIBLE) {
            mPhotoBarView.setVisibility(View.VISIBLE);
            bringOverlaysToFront();
        }
    }

    private void enterCleanScreenshotMode() {
        if (mLayout == null || mCleanScreenshotHidden) return;
        mCleanScreenshotHidden = true;
        if (mPadView != null) {
            mPreHidePadVis = mPadView.getVisibility();
            mPadView.resetTouches();
            mPadView.setVisibility(View.GONE);
        }
        if (mFpsView != null) mFpsView.setVisibility(View.GONE);
        if (mPhotoBarView != null) mPhotoBarView.setVisibility(View.GONE);
        if (mScreenshotCatcher == null) {
            mScreenshotCatcher = new View(this);
            mScreenshotCatcher.setBackgroundColor(Color.TRANSPARENT);
            mScreenshotCatcher.setOnClickListener(v -> restoreFromCleanScreenshot());
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                    RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT);
            mLayout.addView(mScreenshotCatcher, lp);
        }
        mScreenshotCatcher.setVisibility(View.VISIBLE);
        mScreenshotCatcher.bringToFront();
        showComboToast(getString(R.string.photo_tap_restore));
    }

    private void restoreFromCleanScreenshot() {
        if (!mCleanScreenshotHidden) return;
        mCleanScreenshotHidden = false;
        if (mScreenshotCatcher != null) mScreenshotCatcher.setVisibility(View.GONE);
        if (mPadView != null) mPadView.setVisibility(mPreHidePadVis);
        if (mFpsView != null && mHudEnabled) mFpsView.setVisibility(View.VISIBLE);
        updatePhotoBarVisibility(safeGetPhotoModeState());
        bringOverlaysToFront();
    }

    private void exitToLauncher() {
        if (mExitingToLauncher) return;
        mExitingToLauncher = true;
        CrashReporter.markCleanExit(this);
        try { DriverManager.getProbeLockFile(this).delete(); } catch (Throwable ignored) {}

        boolean busy = false;
        try { busy = nativeIsSaveBusy(); } catch (UnsatisfiedLinkError ignored) {}
        if (busy) {
            Toast.makeText(this, R.string.exit_saving_wait, Toast.LENGTH_SHORT).show();
            waitSaveAndFinish(0);
            return;
        }
        finishExitProcess();
    }

    private void waitSaveAndFinish(int attempt) {
        boolean busy = false;
        try { busy = nativeIsSaveBusy(); } catch (UnsatisfiedLinkError ignored) {}
        if (busy && attempt < 25) {
            mUiHandler.postDelayed(() -> waitSaveAndFinish(attempt + 1), 150L);
            return;
        }
        finishExitProcess();
    }

    private void finishExitProcess() {
        Intent back = new Intent(this, LauncherActivity.class);
        back.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(back);
        finish();
        mUiHandler.postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 180);
    }

    private String detectConnectedPadStyle() {
        return GamepadUtils.detectConnectedPadFamily();
    }

    private void installInsetsRehideListener() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().getDecorView().setOnApplyWindowInsetsListener((v, insets) -> {
                boolean barsVisible = insets.isVisible(WindowInsets.Type.statusBars())
                        || insets.isVisible(WindowInsets.Type.navigationBars());
                if (barsVisible) {
                    mUiHandler.removeCallbacks(mRehideRunnable);
                    mUiHandler.postDelayed(mRehideRunnable, 550);
                }
                return v.onApplyWindowInsets(insets);
            });
        }
    }

    private void enterInGamePadEditor() {
        if (mPadView == null || mLayout == null) return;
        if (mPadEditToolbar == null) {
            mPadEditToolbar = new PadEditorToolbar(
                    this, mPadView, getString(R.string.pad_edit_hint), true,
                    this::exitInGamePadEditor);
            mLayout.addView(mPadEditToolbar.getView());
        }
        mPadView.setEditMode(true);
        mPadEditToolbar.bindSelection();
        mPadEditToolbar.getView().setVisibility(View.VISIBLE);
        bringOverlaysToFront();
    }

    private void exitInGamePadEditor(boolean save) {
        if (mPadView != null) {
            if (save) {
                mPadView.saveCustomLayout();
                Toast.makeText(this, R.string.pad_edit_saved, Toast.LENGTH_SHORT).show();
            } else {
                mPadView.reloadCustomLayout();
            }
            mPadView.setEditMode(false);
        }
        if (mPadEditToolbar != null) {
            mPadEditToolbar.getView().setVisibility(View.GONE);
        }
        hideSystemUI();
        bringOverlaysToFront();
    }

    private void bringOverlaysToFront() {
        if (mPadView != null) mPadView.bringToFront();
        if (mFpsView != null) mFpsView.bringToFront();
        if (mPhotoBarView != null && mPhotoBarView.getVisibility() == View.VISIBLE) {
            mPhotoBarView.bringToFront();
        }
        if (mComboToastView != null && mComboToastView.getVisibility() == View.VISIBLE) {
            mComboToastView.bringToFront();
        }
        if (mTrophyToastView != null && mTrophyToastView.getVisibility() == View.VISIBLE) {
            mTrophyToastView.bringToFront();
        }
        if (mScreenshotCatcher != null && mScreenshotCatcher.getVisibility() == View.VISIBLE) {
            mScreenshotCatcher.bringToFront();
        }
        if (mPadEditToolbar != null && mPadEditToolbar.getView().getVisibility() == View.VISIBLE) {
            mPadEditToolbar.getView().bringToFront();
        }
        if (mExitOverlay != null && mExitOverlay.getVisibility() == View.VISIBLE) {
            mExitOverlay.bringToFront();
        }
    }

    private void hideSystemUI() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController ic = getWindow().getInsetsController();
            if (ic != null) {
                ic.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                ic.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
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
}
