package com.pdg3android.xgowther2102;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ContentValues;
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
import android.hardware.input.InputManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Display;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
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
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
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

    public static final String EXTRA_RESTART_GAME = "com.pdg3android.EXTRA_RESTART_GAME";

    private VirtualPadView mPadView;
    private TextView mFpsView;
    private FrameLayout mExitOverlay;
    private LinearLayout mBackBarCard;
    private TextView mBackRestartBtn;
    private LinearLayout mExitConfirmCard;
    private LinearLayout mQuickMenuCard;
    private TextView mQmRestartHdrBtn;
    private LinearLayout mQmRestartBanner;
    private int mQmActiveTab = 0;
    private boolean mPendingRestartNotice = false;
    private boolean mRestartAfterExit = false;
    private LinearLayout mTrophyToastView;
    private LinearLayout mPhotoBarView;
    private LinearLayout mPhotoLegendRow;
    private TextView mPhotoFreezeBtn;
    private GamepadRemapper.RuntimeTable mGpRemap = new GamepadRemapper.RuntimeTable();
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
    private InputManager mInputMgr;
    private InputManager.InputDeviceListener mInputListener;
    private boolean mPhysicalGamepadConnected = false;
    private boolean mThermalGuardActive = false;
    private String mThermalSavedScale = "";
    private String mThermalSavedFps = "";
    private String mThermalSavedDynRes = "";
    private int mThermalCoolCount = 0;
    private final Handler mUiHandler = new Handler(Looper.getMainLooper());
    private final Runnable mThermalRunnable = new Runnable() {
        @Override
        public void run() {
            checkThermalGuardTick();
            if (mResumed && !isFinishing() && !isDestroyed()) {
                mUiHandler.postDelayed(this, 6000L);
            }
        }
    };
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
            String probeLockPath, boolean turbo, boolean turnipSysmem, boolean turnipNoUbwc);
    private static native String nativeGetVulkanDriverInfo();
    private static native void nativeSetAdrenoTurbo(boolean enabled);
    private static native void nativeOnVsync(long frameTimeNs, long periodNs);
    private static native int nativeGetBootStage();
    private static native String nativeGetBootDetail();

    private FrameLayout mBootOverlay;
    private TextView mBootStageView;
    private TextView mBootDetailView;
    private TextView mBootPctView;
    private View mBootBarFill;
    private int mBootBarWidthPx = 0;
    private boolean mBootDismissed = false;
    private long mBootCreatedMs = 0L;
    private int mBootDisplayPct = 5;

    private final Runnable mBootPollRunnable = new Runnable() {
        @Override
        public void run() {
            if (mBootDismissed || mBootOverlay == null || isFinishing() || isDestroyed()) return;
            int stage = mBootDisplayPct;
            String detail = "";
            try {
                stage = nativeGetBootStage();
                String d = nativeGetBootDetail();
                if (d != null) detail = d;
            } catch (UnsatisfiedLinkError ignored) {}

            long elapsed = android.os.SystemClock.uptimeMillis() - mBootCreatedMs;
            int target = Math.max(5, Math.min(100, stage));
            if (target >= 90 && target < 100 && mBootDisplayPct >= 90 && mBootDisplayPct < 96) {
                if ((elapsed / 450L) > ((elapsed - 80L) / 450L)) {
                    mBootDisplayPct++;
                }
            }
            if (target > mBootDisplayPct) {
                int step = Math.max(1, (target - mBootDisplayPct + 2) / 3);
                mBootDisplayPct = Math.min(target, mBootDisplayPct + step);
            }

            if (mBootStageView != null) {
                mBootStageView.setText(bootStageLabel(stage, isSpanishUi()));
            }
            if (mBootDetailView != null) {
                if (!detail.isEmpty()) {
                    mBootDetailView.setText(detail);
                    mBootDetailView.setVisibility(View.VISIBLE);
                }
            }
            if (mBootPctView != null) {
                mBootPctView.setText(mBootDisplayPct + "%");
            }
            if (mBootBarFill != null && mBootBarWidthPx > 0) {
                android.view.ViewGroup.LayoutParams lp = mBootBarFill.getLayoutParams();
                int w = Math.max(1, Math.round(mBootBarWidthPx * (mBootDisplayPct / 100f)));
                if (lp.width != w) {
                    lp.width = w;
                    mBootBarFill.setLayoutParams(lp);
                }
            }

            if (stage >= 100 || (elapsed > 25000L && stage >= 90)) {
                mBootDisplayPct = 100;
                if (mBootPctView != null) mBootPctView.setText("100%");
                if (mBootStageView != null) mBootStageView.setText(bootStageLabel(100, isSpanishUi()));
                if (mBootBarFill != null && mBootBarWidthPx > 0) {
                    android.view.ViewGroup.LayoutParams lp = mBootBarFill.getLayoutParams();
                    lp.width = mBootBarWidthPx;
                    mBootBarFill.setLayoutParams(lp);
                }
                dismissBootOverlay();
                return;
            }
            mUiHandler.postDelayed(this, 80L);
        }
    };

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
        UiSfxPlayer.init(this);
        configureVulkanDriverFromPrefs();
        try {
            android.system.Os.setenv("DOD3_DEVICE_INFO",
                    CrashReporter.buildDeviceSummary()
                            + " | Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")",
                    true);
        } catch (Throwable ignored) {}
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
        mGpRemap = GamepadRemapper.loadRuntimeTable(this);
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
        createBootOverlay();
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
        mPhysicalGamepadConnected = hasPhysicalGamepad();
        mInputMgr = (InputManager) getSystemService(Context.INPUT_SERVICE);
        if (mInputMgr != null) {
            mInputListener = new InputManager.InputDeviceListener() {
                @Override public void onInputDeviceAdded(int deviceId) { syncPadGamepadAutoHide(true); }
                @Override public void onInputDeviceRemoved(int deviceId) { syncPadGamepadAutoHide(true); }
                @Override public void onInputDeviceChanged(int deviceId) { syncPadGamepadAutoHide(false); }
            };
            mInputMgr.registerInputDeviceListener(mInputListener, mUiHandler);
        }
        syncPadGamepadAutoHide(false);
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
            boolean turnipNoUbwc = (in != null && in.hasExtra("turnip_noubwc"))
                    ? in.getBooleanExtra("turnip_noubwc", false)
                    : prefs.getBoolean(DriverManager.PREF_TURNIP_NOUBWC, false);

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
                    turnipSysmem,
                    turnipNoUbwc);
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
        int camSensPct = prefs.getInt("pad_cam_sens", 100);
        mPadView.setCameraSensitivity(camSensPct / 100f);
        mPadView.setFreeTouchCameraEnabled(prefs.getBoolean("pad_free_cam", false));
        mPadView.setHapticsEnabled(prefs.getBoolean("pad_haptics", true));
        applyPadVisibility(padVis, padOp);
    }

    private boolean hasPhysicalGamepad() {
        for (int id : InputDevice.getDeviceIds()) {
            if (id < 0) continue;
            if (GamepadUtils.isRealPhysicalGamepad(InputDevice.getDevice(id))) {
                return true;
            }
        }
        return false;
    }

    private void syncPadGamepadAutoHide(boolean showToast) {
        if (mPadView == null) return;
        SharedPreferences prefs = getSharedPreferences("dod3_android", MODE_PRIVATE);
        boolean autoHide = prefs.getBoolean("pad_auto_hide_gamepad", true);
        boolean padVisPref = prefs.getBoolean("pad_visible", true);
        int padOp = prefs.getInt("pad_opacity", 75);
        boolean nowConnected = hasPhysicalGamepad();
        boolean changed = (nowConnected != mPhysicalGamepadConnected);
        mPhysicalGamepadConnected = nowConnected;
        boolean effectiveVis = padVisPref && !(autoHide && nowConnected);
        applyPadVisibility(effectiveVis, padOp);
        if (showToast && changed && autoHide) {
            boolean es = "es".equalsIgnoreCase(Locale.getDefault().getLanguage());
            Toast.makeText(this,
                    nowConnected
                            ? (es ? "Mando detectado: controles t\u00E1ctiles ocultos" : "Gamepad detected: touch controls hidden")
                            : (es ? "Mando desconectado: controles t\u00E1ctiles activos" : "Gamepad disconnected: touch controls shown"),
                    Toast.LENGTH_SHORT).show();
        }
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
            mFpsView.setPadding((int)(7 * d), (int)(3 * d), (int)(8 * d), (int)(3 * d));
            mFpsView.addOnLayoutChangeListener((v, left, top, right, bottom, oldL, oldT, oldR, oldB) -> {
                if (left != oldL || right != oldR || bottom != oldB) {
                    syncPadHudAvoidance();
                }
            });
            mLayout.addView(mFpsView);
        }
        if (mHudHandler == null) {
            mHudHandler = new Handler(Looper.getMainLooper());
        }
        if (mPerfExec == null || mPerfExec.isShutdown()) {
            mPerfExec = Executors.newSingleThreadExecutor();
        }
    }

    private void syncPadHudAvoidance() {
        if (mPadView == null) return;
        boolean vis = mHudEnabled && !mCleanScreenshotHidden
                && mFpsView != null && mFpsView.getVisibility() == View.VISIBLE;
        int l = mFpsView != null ? mFpsView.getLeft() : 0;
        int r = mFpsView != null ? mFpsView.getRight() : 0;
        int b = mFpsView != null ? mFpsView.getBottom() : 0;
        mPadView.setPerfHudBounds(vis, mPerfPos, l, r, b);
    }

    private void applyPerfHudStyle() {
        if (mFpsView == null) return;
        float d = getResources().getDisplayMetrics().density;
        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        float spSize = mPerfSize == 0 ? 8.2f : (mPerfSize == 2 ? 10.8f : 9.2f);
        mFpsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, spSize);
        mFpsView.setPadding((int)(7 * d), (int)(3 * d), (int)(8 * d), (int)(3 * d));

        int bgAlpha = Math.round(255f * clampInt(mPerfBgOpacity, 0, 100) / 100f);
        if (bgAlpha > 0) {
            int fill = Color.argb(bgAlpha, 10, 10, 14);
            int topCol = Color.argb(Math.max(bgAlpha, 210),
                    Color.red(pal.accentBright), Color.green(pal.accentBright), Color.blue(pal.accentBright));
            int borderCol = Color.argb(Math.round(bgAlpha * 0.35f), 255, 255, 255);
            mFpsView.setBackground(ConsoleTheme.topAccentRect(
                    fill, topCol, borderCol, Math.max(2, Math.round(2 * d)), Math.max(1, Math.round(1 * d))));
        } else {
            mFpsView.setBackground(null);
        }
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
        ConsoleTheme.applyConsoleTypography(mFpsView);
        mFpsView.post(this::syncPadHudAvoidance);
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
        double frameMs = (fps > 0.1) ? (1000.0 / fps) : (msX10 / 10.0);

        SpannableStringBuilder bar = new SpannableStringBuilder();
        if (fpsX10 > 0) {
            int fpsColor = fps >= 45.0 ? 0xFF5CE68C : (fps >= 25.0 ? 0xFFFFC857 : 0xFFFF6B6B);
            appendColored(bar, String.format(Locale.US, "%.1f FPS", fps), fpsColor);
        } else {
            appendColored(bar, "-- FPS", 0xFF5CE68C);
        }

        if (mPerfStyle != PERF_STYLE_FPS_ONLY) {
            if ((mShowFrametime || mPerfStyle == PERF_STYLE_DETAILED) && (fpsX10 > 0 || msX10 > 0)) {
                appendColored(bar, String.format(Locale.US, "  |  %.1fms", frameMs), 0xFFD6D1C9);
            }
            if (perf != null) {
                if (mShowCpu && (perf.cpuMaxMhz > 0 || perf.cpuLoadPct >= 0)) {
                    appendColored(bar, "  |  CPU ", 0xFFF2ECE1);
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
                    appendColored(bar, "  |  GPU ", 0xFFF2ECE1);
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
                    appendColored(bar, "  |  RAM ", 0xFFF2ECE1);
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
                    int tCol = perf.tempC >= 43f ? 0xFFFF6B6B : (perf.tempC >= 38f ? 0xFFFFC857 : 0xFFE6EDF7);
                    appendColored(bar, String.format(Locale.US, "  |  %.0f°C", perf.tempC), tCol);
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
        mGpRemap = GamepadRemapper.loadRuntimeTable(this);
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
        syncPadGamepadAutoHide(false);
        mUiHandler.removeCallbacks(mThermalRunnable);
        mUiHandler.postDelayed(mThermalRunnable, 6000L);
        syncVsyncCallbackFromIni();
    }

    private boolean mVsyncCbActive = false;
    private long mDisplayPeriodNs = 16666667L;
    private final Choreographer.FrameCallback mVsyncFrameCb = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!mVsyncCbActive || !mResumed || isFinishing() || isDestroyed()) {
                mVsyncCbActive = false;
                return;
            }
            try {
                nativeOnVsync(frameTimeNanos, mDisplayPeriodNs);
            } catch (Throwable ignored) {}
            try {
                Choreographer.getInstance().postFrameCallback(this);
            } catch (Throwable ignored) {
                mVsyncCbActive = false;
            }
        }
    };

    private void syncVsyncCallbackFromIni() {
        boolean want = false;
        try {
            IniStore ini = new IniStore(new File("/sdcard/Drakengard3/dod3.ini"));
            ini.load();
            String pv = ini.get("RSX_PRESENT_PACE", "").trim().toLowerCase(Locale.ROOT);
            want = "vsync".equals(pv) || "2".equals(pv);
        } catch (Throwable ignored) {}
        setVsyncCallbackEnabled(want);
    }

    private void setVsyncCallbackEnabled(boolean enable) {
        if (enable && mResumed && !isFinishing() && !isDestroyed()) {
            try {
                Display disp = (Build.VERSION.SDK_INT >= 30) ? getDisplay() : getWindowManager().getDefaultDisplay();
                float hz = disp != null ? disp.getRefreshRate() : 60f;
                if (hz >= 24f && hz <= 240f) mDisplayPeriodNs = Math.round(1_000_000_000.0 / hz);
            } catch (Throwable ignored) {}
            if (!mVsyncCbActive) {
                mVsyncCbActive = true;
                try {
                    Choreographer.getInstance().postFrameCallback(mVsyncFrameCb);
                } catch (Throwable ignored) {
                    mVsyncCbActive = false;
                }
            }
        } else {
            mVsyncCbActive = false;
            try {
                Choreographer.getInstance().removeFrameCallback(mVsyncFrameCb);
            } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void onPause() {
        mResumed = false;
        setVsyncCallbackEnabled(false);
        CrashReporter.markGameBackground(this, true);
        try {
            nativeSetBackground(true);
        } catch (UnsatisfiedLinkError ignored) {}
        mUiHandler.removeCallbacks(mRehideRunnable);
        mUiHandler.removeCallbacks(mDragonModeTick);
        mUiHandler.removeCallbacks(mThermalRunnable);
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
        mUiHandler.removeCallbacks(mBootPollRunnable);
        mUiHandler.removeCallbacks(mThermalRunnable);
        if (mInputMgr != null && mInputListener != null) {
            try { mInputMgr.unregisterInputDeviceListener(mInputListener); } catch (Throwable ignored) {}
            mInputListener = null;
        }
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
        int origCode = event.getKeyCode();
        boolean fromPad = GamepadUtils.isRealGamepadEvent(event);
        if (origCode == KeyEvent.KEYCODE_BACK) {
            if (fromPad) {
                int target = mGpRemap != null ? mGpRemap.translate(KeyEvent.KEYCODE_BUTTON_SELECT)
                        : KeyEvent.KEYCODE_BUTTON_SELECT;
                int devId = event.getDeviceId();
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (event.getRepeatCount() == 0) SDLControllerManager.onNativePadDown(devId, target);
                    return true;
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    SDLControllerManager.onNativePadUp(devId, target);
                    return true;
                }
            } else {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    toggleExitOverlay();
                }
                return true;
            }
        }
        if (fromPad && mGpRemap != null && mGpRemap.isRemapped(origCode)) {
            int mapped = mGpRemap.translate(origCode);
            int devId = event.getDeviceId();
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) SDLControllerManager.onNativePadDown(devId, mapped);
                return true;
            } else if (event.getAction() == KeyEvent.ACTION_UP) {
                SDLControllerManager.onNativePadUp(devId, mapped);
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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            hideExitOverlay();
        } else {
            if (mPadView != null) mPadView.resetTouches();
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            if (mBackBarCard != null) {
                refreshBackRestartStyle(ConsoleTheme.currentPalette(this), getResources().getDisplayMetrics().density);
                mBackBarCard.setVisibility(View.VISIBLE);
                float d = getResources().getDisplayMetrics().density;
                mBackBarCard.setAlpha(0f);
                mBackBarCard.setTranslationY(36 * d);
                mBackBarCard.animate().alpha(1f).translationY(0f)
                        .setDuration(175L).setInterpolator(new DecelerateInterpolator()).start();
            }
            if (mExitConfirmCard != null) mExitConfirmCard.setVisibility(View.GONE);
            if (mQuickMenuCard != null) mQuickMenuCard.setVisibility(View.GONE);
            mExitOverlay.setBackgroundColor(0xB8060609);
            mExitOverlay.setVisibility(View.VISIBLE);
            mExitOverlay.bringToFront();
        }
    }

    private void hideExitOverlay() {
        if (mExitOverlay != null) {
            mExitOverlay.setBackgroundColor(0xB8060609);
            mExitOverlay.setVisibility(View.GONE);
        }
        if (mBackBarCard != null) mBackBarCard.setVisibility(View.VISIBLE);
        if (mExitConfirmCard != null) mExitConfirmCard.setVisibility(View.GONE);
        if (mQuickMenuCard != null) mQuickMenuCard.setVisibility(View.GONE);
        if (mPadView != null) mPadView.resetTouches();
        hideSystemUI();
        bringOverlaysToFront();
    }

    private boolean isSpanishUi() {
        try {
            Locale loc = getResources().getConfiguration().getLocales().get(0);
            return loc != null && "es".equalsIgnoreCase(loc.getLanguage());
        } catch (Throwable ignored) {
            return true;
        }
    }

    private TextView makeBarBtn(ConsoleTheme.Palette pal, float d, String label, boolean primary) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(primary ? pal.ink : pal.text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        b.setTypeface(Typeface.SERIF, Typeface.BOLD);
        b.setPadding(Math.round(13 * d), Math.round(8 * d), Math.round(13 * d), Math.round(8 * d));
        b.setBackground(primary
                ? ConsoleTheme.rippleTopAccentRect(pal.ivory, pal.accentBright, 0x33000000, Math.round(3 * d), Math.round(1 * d))
                : ConsoleTheme.rippleSharp(0xCC1E1E28, pal.border, Math.round(1 * d), 0));
        return b;
    }

    private void ensureExitOverlayCreated() {
        if (mExitOverlay != null || mLayout == null) return;
        final float d = getResources().getDisplayMetrics().density;
        final ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        final boolean es = isSpanishUi();

        mExitOverlay = new FrameLayout(this);
        mExitOverlay.setBackgroundColor(0xB8060609);
        mExitOverlay.setClickable(true);
        mExitOverlay.setFocusable(true);
        mExitOverlay.setOnTouchListener((v, ev) -> true);
        mExitOverlay.setVisibility(View.GONE);

        // 1. Bottom Horizontal "Barra de Atras"
        mBackBarCard = new LinearLayout(this);
        mBackBarCard.setOrientation(LinearLayout.HORIZONTAL);
        mBackBarCard.setGravity(Gravity.CENTER_VERTICAL);
        mBackBarCard.setPadding(Math.round(18 * d), Math.round(11 * d), Math.round(18 * d), Math.round(11 * d));
        mBackBarCard.setBackground(ConsoleTheme.topAccentRect(
                0xF40A0A0E, pal.accentBright, Color.TRANSPARENT, Math.round(2 * d), 0));
        mBackBarCard.setElevation(12 * d);

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        TextView barTitle = new TextView(this);
        barTitle.setText(es ? "PAUSA · DRAKENGARD 3" : "PAUSED · DRAKENGARD 3");
        barTitle.setTextColor(pal.text);
        barTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        barTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        barTitle.setLetterSpacing(0.08f);
        infoCol.addView(barTitle);

        TextView barSub = new TextView(this);
        barSub.setText(es ? "Menú rápido, modo foto CAM o regreso al launcher"
                          : "Quick menu, CAM photo mode, or return to launcher");
        barSub.setTextColor(pal.muted);
        barSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        infoCol.addView(barSub);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        icLp.rightMargin = Math.round(12 * d);
        mBackBarCard.addView(infoCol, icLp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView btnQuick = makeBarBtn(pal, d, getString(R.string.qm_btn_open), false);
        btnQuick.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TAB);
            showQuickMenuPanel(true);
        });
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qLp.rightMargin = Math.round(7 * d);
        btnRow.addView(btnQuick, qLp);

        TextView btnCam = makeBarBtn(pal, d, es ? "Modo Foto CAM" : "Photo CAM", false);
        btnCam.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.SHUTTER);
            try { nativeRunPhotoAction(0); } catch (Throwable ignored) {}
            hideExitOverlay();
        });
        LinearLayout.LayoutParams cLp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp2.rightMargin = Math.round(7 * d);
        btnRow.addView(btnCam, cLp2);

        mBackRestartBtn = makeBarBtn(pal, d, "\u21BB", false);
        mBackRestartBtn.setContentDescription(es ? "Reiniciar juego" : "Restart game");
        mBackRestartBtn.setPadding(Math.round(11 * d), Math.round(8 * d), Math.round(11 * d), Math.round(8 * d));
        refreshBackRestartStyle(pal, d);
        mBackRestartBtn.setOnClickListener(v -> confirmAndRestartGame());
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rsLp.rightMargin = Math.round(7 * d);
        btnRow.addView(mBackRestartBtn, rsLp);

        TextView btnResume = makeBarBtn(pal, d, getString(R.string.exit_overlay_resume), true);
        btnResume.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            hideExitOverlay();
        });
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.rightMargin = Math.round(7 * d);
        btnRow.addView(btnResume, rLp);

        TextView btnExitBar = new TextView(this);
        btnExitBar.setText(getString(R.string.exit_overlay_exit));
        btnExitBar.setTextColor(Color.WHITE);
        btnExitBar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        btnExitBar.setTypeface(Typeface.SERIF, Typeface.BOLD);
        btnExitBar.setPadding(Math.round(13 * d), Math.round(8 * d), Math.round(13 * d), Math.round(8 * d));
        btnExitBar.setBackground(ConsoleTheme.rippleSharp(pal.accent, pal.accentBright, Math.round(1 * d), 0));
        btnExitBar.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
            if (mBackBarCard != null) mBackBarCard.setVisibility(View.GONE);
            if (mQuickMenuCard != null) mQuickMenuCard.setVisibility(View.GONE);
            if (mExitConfirmCard != null) {
                mExitConfirmCard.setVisibility(View.VISIBLE);
                mExitConfirmCard.setAlpha(0f);
                mExitConfirmCard.animate().alpha(1f).setDuration(180L).start();
            }
        });
        btnRow.addView(btnExitBar);
        mBackBarCard.addView(btnRow);

        mExitOverlay.addView(mBackBarCard, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        // 2. Minimalist Full-Screen "ATENCION" Exit Screen
        mExitConfirmCard = new LinearLayout(this);
        mExitConfirmCard.setOrientation(LinearLayout.VERTICAL);
        mExitConfirmCard.setGravity(Gravity.CENTER);
        mExitConfirmCard.setBackgroundColor(0xF5050507);
        mExitConfirmCard.setPadding(Math.round(48 * d), Math.round(28 * d), Math.round(48 * d), Math.round(28 * d));
        mExitConfirmCard.setVisibility(View.GONE);

        TextView alertHdr = new TextView(this);
        alertHdr.setText(es ? "ATENCIÓN" : "ALERT");
        alertHdr.setTextColor(0xFFFACC15);
        alertHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        alertHdr.setTypeface(Typeface.SERIF, Typeface.BOLD);
        alertHdr.setLetterSpacing(0.14f);
        alertHdr.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ahLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ahLp.bottomMargin = Math.round(12 * d);
        mExitConfirmCard.addView(alertHdr, ahLp);

        int ruleW = Math.min(Math.round(520 * d), Math.round(getResources().getDisplayMetrics().widthPixels * 0.72f));
        mExitConfirmCard.addView(ConsoleTheme.hairline(this, pal.borderStrong),
                new LinearLayout.LayoutParams(ruleW, Math.round(1 * d)));

        TextView alertMsg = new TextView(this);
        alertMsg.setText(R.string.exit_overlay_message);
        alertMsg.setTextColor(pal.text);
        alertMsg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        alertMsg.setGravity(Gravity.CENTER);
        alertMsg.setLineSpacing(Math.round(3 * d), 1.15f);
        alertMsg.setPadding(Math.round(12 * d), Math.round(16 * d), Math.round(12 * d), Math.round(16 * d));
        mExitConfirmCard.addView(alertMsg, new LinearLayout.LayoutParams(
                ruleW, LinearLayout.LayoutParams.WRAP_CONTENT));

        mExitConfirmCard.addView(ConsoleTheme.hairline(this, pal.borderStrong),
                new LinearLayout.LayoutParams(ruleW, Math.round(1 * d)));

        LinearLayout confirmBtns = new LinearLayout(this);
        confirmBtns.setOrientation(LinearLayout.HORIZONTAL);
        confirmBtns.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                ruleW, LinearLayout.LayoutParams.WRAP_CONTENT);
        cbLp.topMargin = Math.round(18 * d);

        TextView btnCancelExit = makeBarBtn(pal, d, getString(R.string.btn_cancel), false);
        btnCancelExit.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            mExitConfirmCard.setVisibility(View.GONE);
            mBackBarCard.setVisibility(View.VISIBLE);
        });
        LinearLayout.LayoutParams ceLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ceLp.rightMargin = Math.round(12 * d);
        confirmBtns.addView(btnCancelExit, ceLp);

        TextView btnConfirmExit = new TextView(this);
        btnConfirmExit.setText(R.string.exit_overlay_exit);
        btnConfirmExit.setTextColor(pal.ink);
        btnConfirmExit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btnConfirmExit.setTypeface(Typeface.SERIF, Typeface.BOLD);
        btnConfirmExit.setPadding(Math.round(16 * d), Math.round(9 * d), Math.round(16 * d), Math.round(9 * d));
        btnConfirmExit.setBackground(ConsoleTheme.rippleTopAccentRect(
                pal.ivory, pal.accentBright, 0x33000000, Math.round(3 * d), Math.round(1 * d)));
        btnConfirmExit.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            exitToLauncher();
        });
        confirmBtns.addView(btnConfirmExit);
        mExitConfirmCard.addView(confirmBtns, cbLp);

        mExitOverlay.addView(mExitConfirmCard, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 3. Left-Anchored Architectural SideMenu
        mQuickMenuCard = new LinearLayout(this);
        mQuickMenuCard.setOrientation(LinearLayout.VERTICAL);
        mQuickMenuCard.setBackground(ConsoleTheme.sharpRect(pal.panelSolid, pal.border, Math.round(1 * d), 0));
        mQuickMenuCard.setElevation(14 * d);
        mQuickMenuCard.setVisibility(View.GONE);
        int qW = Math.min(Math.round(368 * d), Math.round(getResources().getDisplayMetrics().widthPixels * 0.56f));
        FrameLayout.LayoutParams qCardLp = new FrameLayout.LayoutParams(
                qW, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START);
        mExitOverlay.addView(mQuickMenuCard, qCardLp);

        RelativeLayout.LayoutParams oLp = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT);
        ConsoleTheme.applyConsoleTypography(mExitOverlay);
        mLayout.addView(mExitOverlay, oLp);
    }

    private void applyQuickMenuStyle(ConsoleTheme.Palette pal, float d) {
        if (mQuickMenuCard == null) return;
        SharedPreferences prefs = getSharedPreferences("dod3_android", MODE_PRIVATE);
        boolean rightSide = "right".equals(prefs.getString("qm_side", "left"));
        int opPct = clampInt(prefs.getInt("qm_opacity", 95), 45, 100);
        android.view.ViewGroup.LayoutParams rawLp = mQuickMenuCard.getLayoutParams();
        if (rawLp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams qlp = (FrameLayout.LayoutParams) rawLp;
            int wantGrav = rightSide ? Gravity.END : Gravity.START;
            if (qlp.gravity != wantGrav) {
                qlp.gravity = wantGrav;
                mQuickMenuCard.setLayoutParams(qlp);
            }
        }
        int alpha = Math.max(100, Math.min(255, Math.round(255f * opPct / 100f)));
        int bgCol = Color.argb(alpha, Color.red(pal.panelSolid), Color.green(pal.panelSolid), Color.blue(pal.panelSolid));
        mQuickMenuCard.setBackground(ConsoleTheme.sharpRect(bgCol, pal.border, Math.round(1 * d), 0));
        if (mExitOverlay != null) {
            int scrimAlpha = Math.max(24, Math.min(184, Math.round(135f * opPct / 100f)));
            mExitOverlay.setBackgroundColor(Color.argb(scrimAlpha, 6, 6, 10));
        }
    }

    private void showQuickMenuPanel() {
        showQuickMenuPanel(false);
    }

    private void showQuickMenuPanel(boolean animateSlide) {
        if (mQuickMenuCard == null || mExitConfirmCard == null) return;
        final float d = getResources().getDisplayMetrics().density;
        final ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        final boolean es = isSpanishUi();
        final SharedPreferences prefs = getSharedPreferences("dod3_android", MODE_PRIVATE);
        IniStore ini = new IniStore(new File("/sdcard/Drakengard3/dod3.ini"));
        mQuickMenuCard.removeAllViews();
        applyQuickMenuStyle(pal, d);

        LinearLayout hdrBar = ConsoleTheme.buildIvoryHeader(
                this, pal, getString(R.string.qm_title).toUpperCase(Locale.ROOT), null);

        mQmRestartHdrBtn = new TextView(this);
        mQmRestartHdrBtn.setText("\u21BB");
        mQmRestartHdrBtn.setContentDescription(es ? "Reiniciar juego" : "Restart game");
        mQmRestartHdrBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        mQmRestartHdrBtn.setTypeface(Typeface.SERIF, Typeface.BOLD);
        mQmRestartHdrBtn.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));
        refreshQmRestartHeaderStyle(pal, d);
        LinearLayout.LayoutParams qmRsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qmRsLp.rightMargin = Math.round(6 * d);
        mQmRestartHdrBtn.setOnClickListener(v -> confirmAndRestartGame());
        hdrBar.addView(mQmRestartHdrBtn, qmRsLp);

        final TextView btnSide = new TextView(this);
        boolean curRight = "right".equals(prefs.getString("qm_side", "left"));
        btnSide.setText(curRight ? (es ? "⇄ Izq" : "⇄ L") : (es ? "⇄ Der" : "⇄ R"));
        btnSide.setTextColor(pal.ink);
        btnSide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        btnSide.setTypeface(Typeface.SERIF, Typeface.BOLD);
        btnSide.setPadding(Math.round(8 * d), Math.round(4 * d), Math.round(8 * d), Math.round(4 * d));
        btnSide.setBackground(ConsoleTheme.rippleSharp(0x22000000, pal.borderStrong, Math.round(1 * d), 0));
        LinearLayout.LayoutParams sideLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sideLp.rightMargin = Math.round(6 * d);
        btnSide.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
            boolean wasRight = "right".equals(prefs.getString("qm_side", "left"));
            String nextSide = wasRight ? "left" : "right";
            prefs.edit().putString("qm_side", nextSide).apply();
            btnSide.setText("right".equals(nextSide) ? (es ? "⇄ Izq" : "⇄ L") : (es ? "⇄ Der" : "⇄ R"));
            applyQuickMenuStyle(pal, d);
            if (mQmActiveTab == 1) showQuickMenuPanel(false);
        });
        hdrBar.addView(btnSide, sideLp);

        TextView btnClose = new TextView(this);
        btnClose.setText(getString(R.string.exit_overlay_resume));
        btnClose.setTextColor(Color.WHITE);
        btnClose.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        btnClose.setTypeface(Typeface.SERIF, Typeface.BOLD);
        btnClose.setPadding(Math.round(10 * d), Math.round(4 * d), Math.round(10 * d), Math.round(4 * d));
        btnClose.setBackground(ConsoleTheme.rippleSharp(pal.accent, pal.accentBright, Math.round(1 * d), 0));
        btnClose.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            hideExitOverlay();
        });
        hdrBar.addView(btnClose);
        mQuickMenuCard.addView(hdrBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        try {
            String drvInfo = nativeGetVulkanDriverInfo();
            if (drvInfo != null && !drvInfo.isEmpty()) {
                TextView drvTv = new TextView(this);
                drvTv.setText(drvInfo);
                drvTv.setTextColor(pal.muted);
                drvTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
                drvTv.setPadding(Math.round(12 * d), Math.round(5 * d), Math.round(12 * d), Math.round(4 * d));
                mQuickMenuCard.addView(drvTv);
            }
        } catch (Throwable ignored) {}

        // 4 sharp sub-tabs: GRÁFICOS | AJUSTES | TRUCOS | EBOOT 1.01
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setBackgroundColor(0xE80A0A0E);
        String[] tabNames = {
            es ? "GR\u00C1FICOS" : "GRAPHICS",
            es ? "AJUSTES" : "SETTINGS",
            es ? "TRUCOS" : "CHEATS",
            "EBOOT 1.01"
        };
        if (mQmActiveTab < 0 || mQmActiveTab > 3) mQmActiveTab = 0;
        for (int i = 0; i < 4; i++) {
            final int ti = i;
            boolean sel = (i == mQmActiveTab);
            TextView tb = new TextView(this);
            tb.setText(tabNames[i]);
            tb.setGravity(Gravity.CENTER);
            tb.setSingleLine(true);
            tb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            tb.setTypeface(Typeface.SERIF, Typeface.BOLD);
            tb.setPadding(Math.round(4 * d), Math.round(8 * d), Math.round(4 * d), Math.round(8 * d));
            tb.setTextColor(sel ? pal.ink : pal.muted);
            tb.setBackground(sel
                    ? ConsoleTheme.topAccentRect(pal.ivory, pal.accentBright, Color.TRANSPARENT, Math.round(2 * d), 0)
                    : ConsoleTheme.rippleSharp(Color.TRANSPARENT, Color.TRANSPARENT, 0, 0));
            tb.setOnClickListener(v -> {
                if (mQmActiveTab != ti) {
                    mQmActiveTab = ti;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    showQuickMenuPanel(false);
                }
            });
            tabRow.addView(tb, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        mQuickMenuCard.addView(tabRow);
        mQuickMenuCard.addView(ConsoleTheme.hairline(this, pal.border), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.round(1 * d)));

        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Math.round(12 * d), Math.round(8 * d), Math.round(12 * d), Math.round(14 * d));

        final boolean qmEs = "es".equalsIgnoreCase(Locale.getDefault().getLanguage());
        mQmRestartBanner = new LinearLayout(this);
        mQmRestartBanner.setOrientation(LinearLayout.HORIZONTAL);
        mQmRestartBanner.setGravity(Gravity.CENTER_VERTICAL);
        mQmRestartBanner.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
        mQmRestartBanner.setBackground(ConsoleTheme.topAccentRect(
                pal.rowBg, pal.accentBright, pal.borderStrong, Math.round(2 * d), Math.max(1, Math.round(d))));
        TextView rbTxt = new TextView(this);
        rbTxt.setText(qmEs
                ? "\u21BB Reinicio necesario para aplicar los cambios"
                : "\u21BB Restart required to apply pending changes");
        rbTxt.setTextColor(pal.text);
        rbTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        rbTxt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        LinearLayout.LayoutParams rbTxtLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rbTxtLp.rightMargin = Math.round(8 * d);
        mQmRestartBanner.addView(rbTxt, rbTxtLp);
        TextView rbBtn = makeQmToolPill(d, qmEs ? "\u21BB Reiniciar" : "\u21BB Restart", true);
        rbBtn.setOnClickListener(v -> confirmAndRestartGame());
        mQmRestartBanner.addView(rbBtn);
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rbLp.bottomMargin = Math.round(8 * d);
        mQmRestartBanner.setVisibility((mPendingRestartNotice && (mQmActiveTab == 0 || mQmActiveTab == 1))
                ? View.VISIBLE : View.GONE);
        body.addView(mQmRestartBanner, rbLp);

        if (mQmActiveTab == 0) {
            final SocProfileDb.Profile sp = SocProfileDb.resolve(this, new File("/sdcard/Drakengard3"));
            String rawScale = ini.get("RSX_SCALE", "1").trim();
            if (rawScale.isEmpty() || "1.0".equals(rawScale) || "1.00".equals(rawScale)) rawScale = "1";
            String spScale = ("1.0".equals(sp.scale) || "1.00".equals(sp.scale) || sp.scale.isEmpty()) ? "1" : sp.scale;

            List<String> diffs = new ArrayList<>();
            if (!rawScale.equals(spScale)) diffs.add((es ? "Mover Escala: " : "Move Scale: ") + rawScale + "x → " + spScale + "x");
            if (!ini.getBool("RSX_DYN_RES", false)) diffs.add(es ? "Activar Res. Dinámica" : "Enable Dynamic Res");
            if (!ini.get("DOD3_FPS", "").equalsIgnoreCase(sp.fps)) diffs.add((es ? "Mover FPS → " : "Move FPS → ") + (sp.fps.isEmpty() ? "30" : sp.fps));
            if (!ini.get("RSX_FSR", "").toLowerCase(Locale.ROOT).equals(sp.fsr)) diffs.add(es ? "Activar SGSR2" : "Enable SGSR2");
            if (!ini.get("DOD3_SHADER_WAIT", "").isEmpty()) diffs.add(es ? "Mover Shaders → Async" : "Move Shaders → Async");
            if (!ini.get("RSX_ANISO", "4").equals(sp.aniso)) diffs.add("AF → " + sp.aniso + "x");
            if (!ini.get("DOD3_SHADOWS", "").equalsIgnoreCase(sp.shadows)) diffs.add(es ? "Ajustar Sombras" : "Adjust Shadows");

            LinearLayout recBox = new LinearLayout(this);
            recBox.setOrientation(LinearLayout.VERTICAL);
            recBox.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
            recBox.setBackground(ConsoleTheme.topAccentRect(
                    0xCC15151E, diffs.isEmpty() ? 0xFF4ADE80 : pal.accentBright, pal.border,
                    Math.round(2 * d), Math.max(1, Math.round(d))));
            LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rblp.bottomMargin = Math.round(10 * d);

            LinearLayout recHdr = new LinearLayout(this);
            recHdr.setOrientation(LinearLayout.HORIZONTAL);
            recHdr.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout recLeft = new LinearLayout(this);
            recLeft.setOrientation(LinearLayout.VERTICAL);
            TextView recTitle = new TextView(this);
            recTitle.setText(sp.hw.gpuName + " · " + sp.hw.formatRam(es));
            recTitle.setTextColor(pal.text);
            recTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            recTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            recLeft.addView(recTitle);

            TextView recSub = new TextView(this);
            if (diffs.isEmpty()) {
                recSub.setText("✓ " + (es ? "Perfil Recomendado activo" : "Recommended profile active"));
                recSub.setTextColor(0xFF4ADE80);
            } else {
                StringBuilder sb = new StringBuilder();
                for (int di = 0; di < Math.min(3, diffs.size()); di++) {
                    if (di > 0) sb.append(" · ");
                    sb.append(diffs.get(di));
                }
                if (diffs.size() > 3) sb.append(" (+").append(diffs.size() - 3).append(")");
                recSub.setText(sb.toString());
                recSub.setTextColor(0xFFFBBF24);
            }
            recSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            recLeft.addView(recSub);
            LinearLayout.LayoutParams rllp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            rllp.rightMargin = Math.round(8 * d);
            recHdr.addView(recLeft, rllp);

            if (!diffs.isEmpty()) {
                TextView btnApplyRec = makeQmToolPill(d, es ? "Aplicar Recomendado" : "Apply Recommended", true);
                btnApplyRec.setOnClickListener(v -> {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                    boolean lowRamChanged = ini.getBool("DOD3_LOW_RAM", false) != sp.lowRam;
                    applyLiveIni(ini, "RSX_SCALE", sp.scale);
                    applyLiveIni(ini, "RSX_DYN_RES", "1");
                    applyLiveIni(ini, "RSX_DYN_RES_MIN", sp.dynMin);
                    applyLiveIni(ini, "DOD3_FPS", sp.fps);
                    applyLiveIni(ini, "RSX_FSR", sp.fsr);
                    applyLiveIni(ini, "RSX_FSR_SHARP", sp.fsrSharp);
                    applyLiveIni(ini, "DOD3_SHADER_WAIT", "");
                    applyLiveIni(ini, "RSX_ANISO", sp.aniso);
                    applyLiveIni(ini, "DOD3_SHADOWS", sp.shadows);
                    applyLiveIni(ini, "DOD3_TEX_QUALITY", sp.texQuality);
                    applyLiveIni(ini, "DOD3_LOW_RAM", sp.lowRam ? "1" : "");
                    if (lowRamChanged) markRestartRequired();
                    showQuickMenuPanel(false);
                });
                recHdr.addView(btnApplyRec);
            }
            recBox.addView(recHdr);
            body.addView(recBox, rblp);

            final boolean qmAdreno = (sp.hw.vendorId == 0x5143)
                    || (sp.hw.gpuName != null && sp.hw.gpuName.toLowerCase(Locale.ROOT).contains("adreno"));
            boolean qmEsTop = "es".equalsIgnoreCase(Locale.getDefault().getLanguage());
            LinearLayout presetBar = new LinearLayout(this);
            presetBar.setOrientation(LinearLayout.HORIZONTAL);
            presetBar.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pbLp.bottomMargin = Math.round(8 * d);

            LinearLayout.LayoutParams pillLp1 = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            pillLp1.rightMargin = Math.round(6 * d);
            LinearLayout.LayoutParams pillLp2 = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            pillLp2.rightMargin = Math.round(6 * d);
            LinearLayout.LayoutParams pillLp3 = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);

            TextView pillBat = makeQmToolPill(d, qmEsTop ? "Bater\u00EDa" : "Battery", false);
            pillBat.setGravity(Gravity.CENTER);
            pillBat.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                applyLiveIni(ini, "RSX_SCALE", "0.75");
                applyLiveIni(ini, "DOD3_FPS", "");
                applyLiveIni(ini, "RSX_DYN_RES", "");
                applyLiveIni(ini, "RSX_FSR", "1");
                showQuickMenuPanel(false);
            });
            presetBar.addView(pillBat, pillLp1);

            TextView pillSmooth = makeQmToolPill(d, qmEsTop ? "Fluido 60" : "Smooth 60", false);
            pillSmooth.setGravity(Gravity.CENTER);
            pillSmooth.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                applyLiveIni(ini, "RSX_SCALE", "1");
                applyLiveIni(ini, "DOD3_FPS", "60");
                applyLiveIni(ini, "RSX_DYN_RES", "1");
                applyLiveIni(ini, "RSX_FSR", qmAdreno ? "3" : "1");
                showQuickMenuPanel(false);
            });
            presetBar.addView(pillSmooth, pillLp2);

            TextView pillShot = makeQmToolPill(d, qmEs ? "Captura PNG" : "Screenshot", false);
            pillShot.setGravity(Gravity.CENTER);
            pillShot.setOnClickListener(v -> captureCleanScreenshot());
            presetBar.addView(pillShot, pillLp3);
            body.addView(presetBar, pbLp);

            addQmLabel(body, d, qmEs ? "PANTALLA Y ESCALADO" : "DISPLAY & UPSCALING");
            addQmChoice(body, d, getString(R.string.gfx_res_title),
                    new String[]{ "0.5x", "0.67x", "0.75x", "1.0x", "1.25x", "1.5x", "2.0x" },
                    new String[]{ "0.5", "0.67", "0.75", "1", "1.25", "1.5", "2" },
                    rawScale, v -> applyLiveIni(ini, "RSX_SCALE", v));

            addQmSwitch(body, d, qmEs ? "Resoluci\u00F3n Din\u00E1mica" : "Dynamic Resolution",
                    ini.getBool("RSX_DYN_RES", false),
                    on -> applyLiveIni(ini, "RSX_DYN_RES", on ? "1" : ""));

            addQmChoice(body, d, qmEs ? "Piso Din\u00E1mico" : "Dynamic Floor",
                    new String[]{ "50%", "60%", "75%" },
                    new String[]{ "0.5", "0.6", "0.75" },
                    ini.get("RSX_DYN_RES_MIN", "0.6"), v -> applyLiveIni(ini, "RSX_DYN_RES_MIN", v));

            addQmChoice(body, d, getString(R.string.gfx_fps_title),
                    new String[]{ "30", "40", "45", "60", "90", "120", getString(R.string.home_fps_adaptive), getString(R.string.home_fps_uncapped) },
                    new String[]{ "", "40", "45", "60", "90", "120", "adaptive", "uncapped" },
                    ini.get("DOD3_FPS", ""), v -> applyLiveIni(ini, "DOD3_FPS", v));

            addQmSwitch(body, d, getString(R.string.gfx_vsync_title),
                    ini.getBool("RSX_VSYNC", true),
                    on -> applyLiveIni(ini, "RSX_VSYNC", on ? "1" : "0"));

            String qmPaceCur = ini.get("RSX_PRESENT_PACE", "").trim().toLowerCase(Locale.ROOT);
            if ("2".equals(qmPaceCur)) qmPaceCur = "vsync";
            else if (!"1".equals(qmPaceCur) && !"vsync".equals(qmPaceCur)) qmPaceCur = "0";
            addQmChoice(body, d, getString(R.string.gfx_pace_title),
                    new String[]{ getString(R.string.opt_off), "Timer", "VSync" },
                    new String[]{ "0", "1", "vsync" },
                    qmPaceCur, v -> {
                        applyLiveIni(ini, "RSX_PRESENT_PACE", v);
                        setVsyncCallbackEnabled("vsync".equals(v));
                    });

            addQmSwitch(body, d, qmEs ? "Omitir Oclusi\u00F3n (Reinicio)" : "Skip Occlusion (Restart)",
                    ini.getBool("RSX_SKIP_OCCLUSION", true),
                    on -> {
                        applyLiveIni(ini, "RSX_SKIP_OCCLUSION", on ? "1" : "0");
                        markRestartRequired();
                    });

            String qmFsrVal = ini.get("RSX_FSR", "").toLowerCase(Locale.ROOT);
            if (!qmAdreno && "3".equals(qmFsrVal)) qmFsrVal = "1";
            addQmChoice(body, d, getString(R.string.gfx_fsr_title),
                    qmAdreno
                            ? new String[]{ getString(R.string.opt_off), "FSR 1.0", "RCAS", "SGSR2" }
                            : new String[]{ getString(R.string.opt_off), "FSR 1.0", "RCAS" },
                    qmAdreno
                            ? new String[]{ "", "1", "2", "3" }
                            : new String[]{ "", "1", "2" },
                    qmFsrVal, v -> applyLiveIni(ini, "RSX_FSR", v));

            addQmChoice(body, d, getString(R.string.gfx_fsr_sharp_title),
                    new String[]{ "0.3", "0.5", "0.7", "0.9" },
                    new String[]{ "0.3", "0.5", "0.7", "0.9" },
                    ini.get("RSX_FSR_SHARP", "0.7"), v -> applyLiveIni(ini, "RSX_FSR_SHARP", v));

            addQmChoice(body, d, getString(R.string.gfx_aspect_title),
                    new String[]{ "16:9", "16:10", getString(R.string.opt_auto), "20:9", "21:9" },
                    new String[]{ "", "16:10", "auto", "20:9", "21:9" },
                    ini.get("DOD3_ASPECT", ""), v -> applyLiveIni(ini, "DOD3_ASPECT", v));

            addQmChoice(body, d, getString(R.string.gfx_fov_title),
                    new String[]{ getString(R.string.opt_original), "+5°", "+10°", "+15°", "+20°", "+25°", "+30°" },
                    new String[]{ "", "5", "10", "15", "20", "25", "30" },
                    ini.get("DOD3_FOV", ""), v -> applyLiveIni(ini, "DOD3_FOV", v));

            addQmSwitch(body, d, getString(R.string.gfx_aa_title),
                    "fxaa".equalsIgnoreCase(ini.get("RSX_AA", "")),
                    on -> applyLiveIni(ini, "RSX_AA", on ? "fxaa" : ""));

            addQmChoice(body, d, getString(R.string.gfx_af_title),
                    new String[]{ "1x", "2x", "4x", "8x", "16x" },
                    new String[]{ "1", "2", "4", "8", "16" },
                    ini.get("RSX_ANISO", "4"), v -> applyLiveIni(ini, "RSX_ANISO", v));

            addQmLabel(body, d, qmEs ? "ESCENA Y MOTOR UE3" : "SCENE & UE3 ENGINE");
            addQmChoice(body, d, getString(R.string.gfx_shadows_title),
                    new String[]{ getString(R.string.opt_off), getString(R.string.opt_low), getString(R.string.opt_original), getString(R.string.opt_high), getString(R.string.opt_ultra) },
                    new String[]{ "off", "low", "", "high", "ultra" },
                    ini.get("DOD3_SHADOWS", "").toLowerCase(Locale.ROOT),
                    v -> applyLiveIni(ini, "DOD3_SHADOWS", v));

            addQmChoice(body, d, getString(R.string.gfx_tex_qual_title),
                    new String[]{ getString(R.string.opt_original), getString(R.string.gfx_tex_qual_med), getString(R.string.gfx_tex_qual_low) },
                    new String[]{ "", "medium", "low" },
                    ini.get("DOD3_TEX_QUALITY", "").toLowerCase(Locale.ROOT),
                    v -> applyLiveIni(ini, "DOD3_TEX_QUALITY", v));

            addQmChoice(body, d, getString(R.string.gfx_draw_title),
                    new String[]{ "0.5x", "0.7x", getString(R.string.opt_original), "2x", "3x", "5x", "10x" },
                    new String[]{ "0.5", "0.7", "", "2", "3", "5", "10" },
                    ini.get("DOD3_DRAW_DISTANCE", ""), v -> applyLiveIni(ini, "DOD3_DRAW_DISTANCE", v));

            addQmChoice(body, d, getString(R.string.gfx_tree_title),
                    new String[]{ "0.4x", "0.6x", getString(R.string.opt_original), "2x", "3x", "5x", "10x" },
                    new String[]{ "0.4", "0.6", "", "2", "3", "5", "10" },
                    ini.get("DOD3_TREE_LOD", ""), v -> applyLiveIni(ini, "DOD3_TREE_LOD", v));

            addQmChoice(body, d, getString(R.string.gfx_particles_title),
                    new String[]{ getString(R.string.opt_low), getString(R.string.opt_medium), getString(R.string.opt_original) },
                    new String[]{ "low", "medium", "" },
                    ini.get("DOD3_PARTICLES", "").toLowerCase(Locale.ROOT),
                    v -> applyLiveIni(ini, "DOD3_PARTICLES", v));

            addQmSwitch(body, d, getString(R.string.gfx_postfx_title), ini.getBool("DOD3_POSTFX", true),
                    on -> applyLiveIni(ini, "DOD3_POSTFX", on ? "" : "0"));

            String pqCur = "high".equalsIgnoreCase(ini.get("DOD3_POSTFX_QUALITY", "")) ? "high" : "original";
            addQmChoice(body, d, getString(R.string.gfx_postfx_quality_title),
                    new String[]{ getString(R.string.opt_original), getString(R.string.gfx_postfx_quality_high) },
                    new String[]{ "original", "high" },
                    pqCur, v -> applyLiveIni(ini, "DOD3_POSTFX_QUALITY", v));

            addQmSwitch(body, d, getString(R.string.gfx_dof_title), ini.getBool("DOD3_DOF", true),
                    on -> applyLiveIni(ini, "DOD3_DOF", on ? "" : "0"));
            addQmSwitch(body, d, getString(R.string.gfx_mblur_title), ini.getBool("DOD3_MOTION_BLUR", true),
                    on -> applyLiveIni(ini, "DOD3_MOTION_BLUR", on ? "" : "0"));
            addQmSwitch(body, d, getString(R.string.gfx_distort_title), ini.getBool("DOD3_DISTORTION", true),
                    on -> applyLiveIni(ini, "DOD3_DISTORTION", on ? "" : "0"));

            addQmChoice(body, d, getString(R.string.gfx_blood_title),
                    new String[]{ getString(R.string.opt_original), getString(R.string.gfx_blood_border), getString(R.string.opt_off) },
                    new String[]{ "", "border", "0" },
                    ini.get("DOD3_SCREEN_BLOOD", ""), v -> applyLiveIni(ini, "DOD3_SCREEN_BLOOD", v));

            addQmSwitch(body, d, getString(R.string.gfx_low_qual_title), ini.getBool("DOD3_LOW_QUALITY", false),
                    on -> applyLiveIni(ini, "DOD3_LOW_QUALITY", on ? "1" : ""));
            addQmSwitch(body, d, getString(R.string.gfx_low_latency_title), ini.getBool("DOD3_LOW_LATENCY", false),
                    on -> applyLiveIni(ini, "DOD3_LOW_LATENCY", on ? "1" : ""));

            addQmSwitch(body, d, qmEs ? "Modo Baja RAM (Reinicio)" : "Low-RAM Mode (Restart)",
                    ini.getBool("DOD3_LOW_RAM", false),
                    on -> {
                        applyLiveIni(ini, "DOD3_LOW_RAM", on ? "1" : "");
                        markRestartRequired();
                    });

            addQmChoice(body, d, qmEs ? "Espera Shaders" : "Shader Wait",
                    new String[]{ "Async", qmEs ? "Opacos" : "Opaque", "Sync" },
                    new String[]{ "", "1", "2" },
                    ini.get("DOD3_SHADER_WAIT", ""), v -> applyLiveIni(ini, "DOD3_SHADER_WAIT", v));

            addQmSwitch(body, d, qmEs ? "Pre-calentamiento Shaders (Reinicio)" : "Boot Shader Prewarm (Restart)",
                    ini.getBool("DOD3_SHADER_PREWARM", false),
                    on -> {
                        applyLiveIni(ini, "DOD3_SHADER_PREWARM", on ? "1" : "");
                        markRestartRequired();
                    });

            addQmSwitch(body, d, qmEs ? "Compilaci\u00F3n Sync Shaders (Reinicio)" : "Sync Shader Compile (Restart)",
                    "0".equals(ini.get("RSX_ASYNC_SHADERS", "")),
                    on -> {
                        applyLiveIni(ini, "RSX_ASYNC_SHADERS", on ? "0" : "");
                        markRestartRequired();
                    });

            addQmLabel(body, d, qmEs ? "GPU Y RENDIMIENTO" : "GPU & PERFORMANCE");
            addQmSwitch(body, d, "Adreno Turbo (KGSL)",
                    prefs.getBoolean(DriverManager.PREF_ADRENO_TURBO, false),
                    on -> {
                        prefs.edit().putBoolean(DriverManager.PREF_ADRENO_TURBO, on).apply();
                        try { nativeSetAdrenoTurbo(on); } catch (UnsatisfiedLinkError ignored) {}
                    });
            addQmSwitch(body, d, "ADPF (Android 13+)",
                    ini.getBool("DOD3_ADPF", true),
                    on -> applyLiveIni(ini, "DOD3_ADPF", on ? "" : "0"));
            addQmSwitch(body, d, qmEs ? "Turnip Sysmem (Reinicio)" : "Turnip Sysmem (Restart)",
                    prefs.getBoolean(DriverManager.PREF_TURNIP_SYSMEM, false),
                    on -> {
                        prefs.edit().putBoolean(DriverManager.PREF_TURNIP_SYSMEM, on).apply();
                        markRestartRequired();
                    });
            addQmSwitch(body, d, qmEs ? "Turnip No-UBWC A8xx (Reinicio)" : "Turnip No-UBWC A8xx (Restart)",
                    prefs.getBoolean(DriverManager.PREF_TURNIP_NOUBWC, false),
                    on -> {
                        prefs.edit().putBoolean(DriverManager.PREF_TURNIP_NOUBWC, on).apply();
                        markRestartRequired();
                    });
        } else if (mQmActiveTab == 1) {
            addQmLabel(body, d, qmEs ? "MEN\u00DA R\u00C1PIDO" : "QUICK MENU");
            addQmChoice(body, d, qmEs ? "Posici\u00F3n del men\u00FA" : "Menu Position",
                    new String[]{ qmEs ? "Izquierda" : "Left", qmEs ? "Derecha" : "Right" },
                    new String[]{ "left", "right" },
                    prefs.getString("qm_side", "left"), v -> {
                        prefs.edit().putString("qm_side", v).apply();
                        btnSide.setText("right".equals(v) ? (es ? "⇄ Izq" : "⇄ L") : (es ? "⇄ Der" : "⇄ R"));
                        applyQuickMenuStyle(pal, d);
                    });
            addQmChoice(body, d, qmEs ? "Opacidad del men\u00FA" : "Menu Opacity",
                    new String[]{ "55%", "70%", "85%", "95%", "100%" },
                    new String[]{ "55", "70", "85", "95", "100" },
                    String.valueOf(clampInt(prefs.getInt("qm_opacity", 95), 45, 100)), v -> {
                        int op = 95;
                        try { op = Integer.parseInt(v); } catch (Throwable ignored) {}
                        prefs.edit().putInt("qm_opacity", op).apply();
                        applyQuickMenuStyle(pal, d);
                    });

            addQmLabel(body, d, qmEs ? "RENDIMIENTO Y MODOS" : "PERFORMANCE & MODES");
            addQmSwitch(body, d, qmEs ? "Modo Final D (Baja Latencia)" : "Final D Mode (Low Latency)",
                    ini.getBool("DOD3_FINAL_D_MODE", false),
                    on -> applyLiveIni(ini, "DOD3_FINAL_D_MODE", on ? "1" : ""));
            addQmSwitch(body, d, qmEs ? "Thermal Guard (Auto)" : "Thermal Guard (Auto)",
                    prefs.getBoolean("thermal_guard", true), on -> {
                        prefs.edit().putBoolean("thermal_guard", on).apply();
                        if (!on && mThermalGuardActive) {
                            restoreThermalGuardSettings();
                        }
                    });
            addQmSwitch(body, d, qmEs ? "Cargas en espera (Reinicio)" : "Load Idle Yield (Restart)",
                    "2".equals(ini.get("DOD3_LOAD_IDLE", "")),
                    on -> {
                        applyLiveIni(ini, "DOD3_LOAD_IDLE", on ? "2" : "");
                        markRestartRequired();
                    });
            addQmSwitch(body, d, qmEs ? "Notificaciones de Trofeos" : "Trophy Popups",
                    ini.getBool("DOD3_TROPHY_POPUPS", true),
                    on -> applyLiveIni(ini, "DOD3_TROPHY_POPUPS", on ? "" : "0"));
            addQmSwitch(body, d, qmEs ? "Saltar Intro (Reinicio)" : "Skip Intro (Restart)",
                    ini.getBool("DOD3_SKIP_INTRO", true),
                    on -> {
                        applyLiveIni(ini, "DOD3_SKIP_INTRO", on ? "1" : "0");
                        markRestartRequired();
                    });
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
                syncPadHudAvoidance();
            });

            addQmLabel(body, d, qmEs ? "CONTROLES Y BOTONES" : "CONTROLS & PROMPTS");
            addQmSwitch(body, d, getString(R.string.sys_pad_vis_title), prefs.getBoolean("pad_visible", true), on -> {
                prefs.edit().putBoolean("pad_visible", on).apply();
                syncPadGamepadAutoHide(false);
            });
            addQmSwitch(body, d, qmEs ? "Auto-ocultar con mando" : "Auto-hide on Gamepad",
                    prefs.getBoolean("pad_auto_hide_gamepad", true), on -> {
                        prefs.edit().putBoolean("pad_auto_hide_gamepad", on).apply();
                        syncPadGamepadAutoHide(false);
                    });
            addQmChoice(body, d, qmEs ? "Opacidad del pad t\u00E1ctil" : "Touch Pad Opacity",
                    new String[]{ "25%", "45%", "65%", "75%", "90%", "100%" },
                    new String[]{ "25", "45", "65", "75", "90", "100" },
                    String.valueOf(prefs.getInt("pad_opacity", 75)), v -> {
                        int op = 75;
                        try { op = Integer.parseInt(v); } catch (Throwable ignored) {}
                        prefs.edit().putInt("pad_opacity", op).apply();
                        syncPadGamepadAutoHide(false);
                    });
            addQmChoice(body, d, qmEs ? "Velocidad de c\u00E1mara (Juego)" : "In-Game Camera Speed",
                    new String[]{ getString(R.string.sys_cam_console), getString(R.string.opt_original) },
                    new String[]{ "", "original" },
                    ini.get("DOD3_CAMERA_SPEED", ""),
                    v -> applyLiveIni(ini, "DOD3_CAMERA_SPEED", v));
            addQmChoice(body, d, qmEs ? "Sensibilidad C\u00E1mara" : "Camera Sensitivity",
                    new String[]{ "0.4x", "0.6x", "0.8x", "1.0x", "1.3x", "1.6x", "2.0x", "2.5x" },
                    new String[]{ "40", "60", "80", "100", "130", "160", "200", "250" },
                    String.valueOf(prefs.getInt("pad_cam_sens", 100)), v -> {
                        int pct = 100;
                        try { pct = Integer.parseInt(v); } catch (Throwable ignored) {}
                        prefs.edit().putInt("pad_cam_sens", pct).apply();
                        if (mPadView != null) mPadView.setCameraSensitivity(pct / 100f);
                    });
            addQmSwitch(body, d, qmEs ? "C\u00E1mara T\u00E1ctil Libre" : "Free Touch Camera",
                    prefs.getBoolean("pad_free_cam", false), on -> {
                        prefs.edit().putBoolean("pad_free_cam", on).apply();
                        if (mPadView != null) mPadView.setFreeTouchCameraEnabled(on);
                    });
            addQmSwitch(body, d, qmEs ? "Vibraci\u00F3n t\u00E1ctil" : "Touch Haptics",
                    prefs.getBoolean("pad_haptics", true), on -> {
                        prefs.edit().putBoolean("pad_haptics", on).apply();
                        if (mPadView != null) mPadView.setHapticsEnabled(on);
                    });
            addQmChoice(body, d, qmEs ? "Botones del juego" : "In-game Prompts",
                    new String[]{ "Auto", "Zero", "PS3", "PS4", "PS5", "Xbox", "Switch" },
                    new String[]{ "", "actions", "ps3", "ps4", "ps5", "xbox", "switch" },
                    ini.get("DOD3_PROMPTS", "").trim().toLowerCase(Locale.ROOT), v -> {
                        applyLiveIni(ini, "DOD3_PROMPTS", v);
                        if (mPadView != null && "auto".equals(prefs.getString("pad_template", "actions"))) {
                            String eff = (v != null && !v.isEmpty()) ? v : detectConnectedPadStyle();
                            mPadView.setPadTemplate(eff);
                        }
                    });
            addQmChoice(body, d, qmEs ? "Botones t\u00E1ctiles" : "Touch Pad Style",
                    new String[]{ "Zero", "Auto", "PS3", "PS4", "PS5", "Xbox", "Switch" },
                    new String[]{ "actions", "auto", "ps3", "ps4", "ps5", "xbox", "switch" },
                    prefs.getString("pad_template", "actions").trim().toLowerCase(Locale.ROOT), v -> {
                        prefs.edit().putString("pad_template", v).apply();
                        if (mPadView != null) {
                            String eff = v;
                            if ("auto".equals(eff)) {
                                String pr = ini.get("DOD3_PROMPTS", "").trim().toLowerCase(Locale.ROOT);
                                eff = ("actions".equals(pr) || "ps3".equals(pr) || "ps4".equals(pr)
                                        || "ps5".equals(pr) || "xbox".equals(pr) || "switch".equals(pr))
                                        ? pr : detectConnectedPadStyle();
                            }
                            mPadView.setPadTemplate(eff);
                        }
                    });
        } else if (mQmActiveTab == 2) {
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
        } else {
            addEbootToolsSection(body, d);
        }

        sv.addView(body);
        mQuickMenuCard.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        if (mBackBarCard != null) mBackBarCard.setVisibility(View.GONE);
        mExitConfirmCard.setVisibility(View.GONE);
        ConsoleTheme.applyConsoleTypography(mQuickMenuCard);
        mQuickMenuCard.setVisibility(View.VISIBLE);

        if (animateSlide) {
            boolean slideRight = "right".equals(prefs.getString("qm_side", "left"));
            mQuickMenuCard.setAlpha(0f);
            mQuickMenuCard.setTranslationX(slideRight ? (48 * d) : (-48 * d));
            mQuickMenuCard.animate().alpha(1f).translationX(0f)
                    .setDuration(185L).setInterpolator(new DecelerateInterpolator()).start();
        }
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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.SHUTTER);
            nativeRunPhotoAction(0);
            syncFreeCamBtn.run();
        });

        TextView btnPhotoCombo = makeQmToolPill(d, "Photo Mode", freeCamNow && frozenNow && hudHiddenNow);
        btnPhotoCombo.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.SHUTTER);
            nativeRunPhotoAction(8);
            hideExitOverlay();
        });

        TextView btnHud = makeQmToolPill(d, "HUD", hudHiddenNow);
        btnHud.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
            nativeRunPhotoAction(2);
            styleQmPill(btnHud, d, (safeGetPhotoModeState() & 4) != 0);
        });

        TextView btnFreeze = makeQmToolPill(d, getString(R.string.photo_btn_freeze), frozenNow);
        btnFreeze.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
            nativeRunPhotoAction(1);
            styleQmPill(btnFreeze, d, (safeGetPhotoModeState() & 2) != 0);
        });

        TextView btnPause = makeQmToolPill(d, "Pause", mQmPaused);
        btnPause.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
            mQmPaused = !mQmPaused;
            styleQmPill(btnPause, d, mQmPaused);
            runCmd.onPick("Pause");
        });

        TextView btnStatUnit = makeQmToolPill(d, "Stat Unit", mQmStatUnit);
        btnStatUnit.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
            mQmStatUnit = !mQmStatUnit;
            styleQmPill(btnStatUnit, d, mQmStatUnit);
            runCmd.onPick("Stat Unit");
        });

        TextView btnStatFps = makeQmToolPill(d, "Stat FPS", mQmStatFps);
        btnStatFps.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
            nativeRunPhotoAction(3);
            int idx = (safeGetPhotoModeState() >>> 3) & 0xF;
            btnSlomo.setText(slomoLabels[idx % 3]);
            styleQmPill(btnSlomo, d, idx != 0);
        });
        btnFovMinus.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE); nativeRunPhotoAction(4); });
        btnFovReset.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE); nativeRunPhotoAction(6); });
        btnFovPlus.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE); nativeRunPhotoAction(5); });
        btnTeleport.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM); nativeRunPhotoAction(7); });
        btnWire.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
            mQmWireframe = !mQmWireframe;
            styleQmPill(btnWire, d, mQmWireframe);
            runCmd.onPick(mQmWireframe ? "Viewmode Wireframe" : "Viewmode Lit");
        });
        btnReset.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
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
        inBg.setColor(0xE014141C);
        inBg.setCornerRadius(0);
        inBg.setStroke(Math.max(1, (int) d), 0x44FFFFFF);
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
        btnRun.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            runCmd.onPick(cmdInput.getText().toString());
        });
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
        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        TextView tv = new TextView(this);
        tv.setText(text.toUpperCase(Locale.ROOT));
        tv.setTextColor(pal.accentBright);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setTypeface(Typeface.SERIF, Typeface.BOLD);
        tv.setLetterSpacing(0.08f);
        tv.setPadding(0, Math.round(10 * d), 0, Math.round(4 * d));
        parent.addView(tv);
        parent.addView(ConsoleTheme.hairline(this, pal.border), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(1 * d))));
    }

    private interface QmStrCb { void onPick(String v); }
    private interface QmBoolCb { void onToggle(boolean b); }

    private void addQmChoice(LinearLayout parent, float d, String label, String[] names, String[] vals, String cur, QmStrCb cb) {
        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, Math.round(6 * d), 0, Math.round(6 * d));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(pal.text);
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
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                for (int k = 0; k < btns.length; k++) styleQmPill(btns[k], d, k == idx);
                cb.onPick(vals[idx]);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Math.round(5 * d);
            lp.topMargin = Math.round(4 * d);
            pills.addView(b, lp);
            btns[i] = b;
        }
        hs.addView(pills);
        row.addView(hs);
        parent.addView(row);
        parent.addView(ConsoleTheme.hairline(this, 0x1AFFFFFF), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(1 * d))));
    }

    private void addQmSwitch(LinearLayout parent, float d, String label, boolean init, QmBoolCb cb) {
        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(6 * d), 0, Math.round(6 * d));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(pal.text);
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
            UiSfxPlayer.play(this, st[0] ? UiSfxPlayer.Sfx.TOGGLE_ON : UiSfxPlayer.Sfx.TOGGLE_OFF);
            pill.setText(st[0] ? R.string.opt_on : R.string.opt_off);
            styleQmPill(pill, d, st[0]);
            cb.onToggle(st[0]);
        });
        row.addView(pill);
        parent.addView(row);
        parent.addView(ConsoleTheme.hairline(this, 0x1AFFFFFF), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(1 * d))));
    }

    private void styleQmPill(TextView b, float d, boolean active) {
        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        b.setTextColor(active ? pal.ink : pal.muted);
        b.setBackground(active
                ? ConsoleTheme.rippleTopAccentRect(pal.ivory, pal.accentBright, 0x33000000, Math.round(2 * d), Math.max(1, (int) d))
                : ConsoleTheme.rippleSharp(0xB8181822, pal.border, Math.max(1, (int) d), 0));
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
        mTrophyToastView.setBackground(ConsoleTheme.topAccentRect(
                0xEC0A0A0E, strokeCol, 0x33FFFFFF, Math.round(3 * d), Math.max(1, (int) d)));
        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TROPHY);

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
        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        if (mComboToastView == null) {
            mComboToastView = new TextView(this);
            mComboToastView.setTextColor(pal.text);
            mComboToastView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            mComboToastView.setTypeface(Typeface.SERIF, Typeface.BOLD);
            mComboToastView.setLetterSpacing(0.06f);
            mComboToastView.setPadding(Math.round(14 * d), Math.round(7 * d), Math.round(14 * d), Math.round(7 * d));
            mComboToastView.setBackground(ConsoleTheme.topAccentRect(
                    0xEE0A0A0E, pal.accentBright, pal.border, Math.round(2 * d), Math.max(1, (int) d)));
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
            clp.topMargin = Math.round((barUp ? 122 : mCleanScreenshotHidden ? 16 : 52) * d);
            mComboToastView.setLayoutParams(clp);
        }
        mComboToastView.setText(msg.toUpperCase(Locale.ROOT));
        mComboToastView.setAlpha(0f);
        mComboToastView.setTranslationY(-8 * d);
        mComboToastView.setVisibility(View.VISIBLE);
        mComboToastView.bringToFront();
        mComboToastView.animate().alpha(1f).translationY(0f).setDuration(150L).start();
        mUiHandler.removeCallbacks(mHideComboToast);
        mUiHandler.postDelayed(mHideComboToast, 1500L);
    }

    private void ensurePhotoBarCreated() {
        if (mPhotoBarView != null || mLayout == null) return;
        float d = getResources().getDisplayMetrics().density;
        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        mPhotoBarView = new LinearLayout(this);
        mPhotoBarView.setOrientation(LinearLayout.VERTICAL);
        mPhotoBarView.setGravity(Gravity.CENTER_HORIZONTAL);
        mPhotoBarView.setPadding(Math.round(10 * d), Math.round(7 * d), Math.round(10 * d), Math.round(6 * d));
        mPhotoBarView.setBackground(ConsoleTheme.topAccentRect(
                0xEC0A0A0E, pal.accentBright, pal.border, Math.round(2 * d), Math.max(1, (int) d)));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView camBadge = new TextView(this);
        camBadge.setText("CAM");
        camBadge.setTextColor(pal.ink);
        camBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        camBadge.setTypeface(Typeface.SERIF, Typeface.BOLD);
        camBadge.setLetterSpacing(0.08f);
        camBadge.setPadding(Math.round(8 * d), Math.round(4 * d), Math.round(8 * d), Math.round(4 * d));
        camBadge.setBackground(ConsoleTheme.topAccentRect(pal.ivory, pal.accentBright, 0x33000000, Math.round(2 * d), 0));
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cbLp.rightMargin = Math.round(7 * d);
        btnRow.addView(camBadge, cbLp);

        mPhotoFreezeBtn = makeQmToolPill(d, getString(R.string.photo_btn_freeze), false);
        mPhotoFreezeBtn.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE); nativeRunPhotoAction(1); });

        mPhotoHudBtn = makeQmToolPill(d, getString(R.string.photo_btn_hud), false);
        mPhotoHudBtn.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE); nativeRunPhotoAction(2); });

        mPhotoSlomoBtn = makeQmToolPill(d, "1.0x", false);
        mPhotoSlomoBtn.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE); nativeRunPhotoAction(3); });

        TextView btnFovM = makeQmToolPill(d, "FOV-", false);
        btnFovM.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE); nativeRunPhotoAction(4); });

        mPhotoFovTv = new TextView(this);
        mPhotoFovTv.setText("70");
        mPhotoFovTv.setTextColor(pal.text);
        mPhotoFovTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        mPhotoFovTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        mPhotoFovTv.setPadding(Math.round(4 * d), 0, Math.round(6 * d), 0);

        TextView btnFovP = makeQmToolPill(d, "FOV+", false);
        btnFovP.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE); nativeRunPhotoAction(5); });

        TextView btnTp = makeQmToolPill(d, getString(R.string.photo_btn_tp), false);
        btnTp.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM); nativeRunPhotoAction(7); });

        TextView btnHideUi = makeQmToolPill(d, getString(R.string.photo_btn_hide_ui), false);
        btnHideUi.setOnClickListener(v -> enterCleanScreenshotMode());

        TextView btnExit = makeQmToolPill(d, getString(R.string.photo_btn_exit), true);
        btnExit.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK); nativeRunPhotoAction(0); });

        addQmToolPillToRow(btnRow, mPhotoFreezeBtn, d);
        addQmToolPillToRow(btnRow, mPhotoHudBtn, d);
        addQmToolPillToRow(btnRow, mPhotoSlomoBtn, d);
        addQmToolPillToRow(btnRow, btnFovM, d);
        btnRow.addView(mPhotoFovTv);
        addQmToolPillToRow(btnRow, btnFovP, d);
        addQmToolPillToRow(btnRow, btnTp, d);
        addQmToolPillToRow(btnRow, btnHideUi, d);
        btnRow.addView(btnExit);

        mPhotoLegendRow = new LinearLayout(this);
        mPhotoLegendRow.setOrientation(LinearLayout.HORIZONTAL);
        mPhotoLegendRow.setGravity(Gravity.CENTER_VERTICAL);
        mPhotoLegendRow.setPadding(0, Math.round(4 * d), 0, 0);
        rebuildPhotoLegendChips();

        mPhotoBarView.addView(btnRow);
        mPhotoBarView.addView(mPhotoLegendRow);
        mPhotoBarView.setVisibility(View.GONE);

        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
        lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        lp.addRule(RelativeLayout.CENTER_HORIZONTAL);
        lp.topMargin = Math.round(44 * d);
        mLayout.addView(mPhotoBarView, lp);
    }

    private void rebuildPhotoLegendChips() {
        if (mPhotoLegendRow == null) return;
        float d = getResources().getDisplayMetrics().density;
        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        IniStore ini = new IniStore(new File("/sdcard/Drakengard3/dod3.ini"));
        String effStyle = ConsoleTheme.resolveEffectiveStyle(
                this, ini, !GamepadUtils.listConnectedControllers(this).isEmpty());
        String[][] pairs = ConsoleTheme.formatFreeCamLegendPairs(effStyle, isSpanishUi());
        mPhotoLegendRow.removeAllViews();
        for (int i = 0; i < pairs.length; i++) {
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(Math.round(5 * d), Math.round(2 * d), Math.round(5 * d), Math.round(2 * d));
            chip.setBackground(ConsoleTheme.sharpRect(0xC016161D, pal.border, Math.max(1, Math.round(1 * d)), 0));

            TextView kTv = new TextView(this);
            kTv.setText(pairs[i][0]);
            kTv.setTextColor(pal.ink);
            kTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
            kTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            kTv.setPadding(Math.round(3 * d), Math.round(1 * d), Math.round(3 * d), Math.round(1 * d));
            kTv.setBackgroundColor(pal.ivory);
            LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            kLp.rightMargin = Math.round(4 * d);
            chip.addView(kTv, kLp);

            TextView vTv = new TextView(this);
            vTv.setText(pairs[i][1]);
            vTv.setTextColor(pal.text);
            vTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
            vTv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            chip.addView(vTv);

            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < pairs.length - 1) cLp.rightMargin = Math.round(4 * d);
            mPhotoLegendRow.addView(chip, cLp);
        }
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
            rebuildPhotoLegendChips();
            mPhotoBarView.setVisibility(View.VISIBLE);
            mPhotoBarView.setAlpha(0f);
            mPhotoBarView.setTranslationY(-8 * d);
            mPhotoBarView.animate().alpha(1f).translationY(0f).setDuration(160L).start();
            bringOverlaysToFront();
        }
    }

    private void enterCleanScreenshotMode() {
        if (mLayout == null || mCleanScreenshotHidden) return;
        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.SHUTTER);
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
            mScreenshotCatcher.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.SHUTTER);
                restoreFromCleanScreenshot();
            });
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
        syncPadHudAvoidance();
    }

    private void captureCleanScreenshot() {
        final View decor = getWindow() != null ? getWindow().getDecorView() : null;
        if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0) return;

        final int qmVis = mQuickMenuCard != null ? mQuickMenuCard.getVisibility() : View.GONE;
        final int exitVis = mExitOverlay != null ? mExitOverlay.getVisibility() : View.GONE;
        final int padVis = mPadView != null ? mPadView.getVisibility() : View.GONE;
        final int fpsVis = mFpsView != null ? mFpsView.getVisibility() : View.GONE;
        final int photoVis = mPhotoBarView != null ? mPhotoBarView.getVisibility() : View.GONE;

        if (mQuickMenuCard != null) mQuickMenuCard.setVisibility(View.GONE);
        if (mExitOverlay != null) mExitOverlay.setVisibility(View.GONE);
        if (mPadView != null) {
            mPadView.resetTouches();
            mPadView.setVisibility(View.GONE);
        }
        if (mFpsView != null) mFpsView.setVisibility(View.GONE);
        if (mPhotoBarView != null) mPhotoBarView.setVisibility(View.GONE);

        final Runnable restoreUi = () -> {
            if (isFinishing() || isDestroyed()) return;
            if (mPadView != null) mPadView.setVisibility(padVis);
            if (mFpsView != null) mFpsView.setVisibility(fpsVis);
            if (mPhotoBarView != null) mPhotoBarView.setVisibility(photoVis);
            if (mExitOverlay != null) mExitOverlay.setVisibility(exitVis);
            if (mQuickMenuCard != null) mQuickMenuCard.setVisibility(qmVis);
        };

        mUiHandler.postDelayed(() -> {
            if (isFinishing() || isDestroyed()) return;
            try {
                final Bitmap bmp = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
                android.view.PixelCopy.request(getWindow(), bmp, copyResult -> {
                    restoreUi.run();
                    boolean es = "es".equalsIgnoreCase(Locale.getDefault().getLanguage());
                    if (copyResult == android.view.PixelCopy.SUCCESS) {
                        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.SHUTTER);
                        String fname = saveScreenshotPng(bmp);
                        bmp.recycle();
                        Toast.makeText(this,
                                fname != null
                                        ? (es ? "Captura guardada: " + fname : "Screenshot saved: " + fname)
                                        : (es ? "Error al guardar captura" : "Failed to save screenshot"),
                                Toast.LENGTH_SHORT).show();
                    } else {
                        bmp.recycle();
                        Toast.makeText(this,
                                es ? "Error al capturar pantalla" : "Screen capture failed",
                                Toast.LENGTH_SHORT).show();
                    }
                }, mUiHandler);
            } catch (Throwable t) {
                restoreUi.run();
            }
        }, 100L);
    }

    private String saveScreenshotPng(Bitmap bmp) {
        String name = "PDG3_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".png";
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PDG3Android");
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) return null;
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) return null;
                bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            }
            return name;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void checkThermalGuardTick() {
        if (!mResumed || isFinishing() || isDestroyed()) return;
        SharedPreferences prefs = getSharedPreferences("dod3_android", MODE_PRIVATE);
        if (!prefs.getBoolean("thermal_guard", true)) return;

        int thermalStatus = PowerManager.THERMAL_STATUS_NONE;
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) thermalStatus = pm.getCurrentThermalStatus();
        } catch (Throwable ignored) {}

        float tempC = 0f;
        try {
            Intent bat = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bat != null) {
                int raw = bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
                tempC = raw / 10.0f;
            }
        } catch (Throwable ignored) {}

        boolean hot = (thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) || (tempC >= 42.0f);
        boolean severe = (thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) || (tempC >= 45.0f);
        boolean es = "es".equalsIgnoreCase(Locale.getDefault().getLanguage());
        IniStore ini = new IniStore(new File("/sdcard/Drakengard3/dod3.ini"));
        ini.load();

        if (hot && !mThermalGuardActive) {
            mThermalSavedScale = ini.get("RSX_SCALE", "");
            mThermalSavedFps = ini.get("DOD3_FPS", "");
            mThermalSavedDynRes = ini.get("RSX_DYN_RES", "");
            mThermalGuardActive = true;
            mThermalCoolCount = 0;

            applyLiveIni(ini, "RSX_DYN_RES", "1");
            double curScale = 1.0;
            try {
                if (!mThermalSavedScale.isEmpty()) curScale = Double.parseDouble(mThermalSavedScale);
            } catch (Throwable ignored) {}
            if (curScale > 0.75) {
                applyLiveIni(ini, "RSX_SCALE", "0.75");
            }
            if (severe) {
                String curFps = mThermalSavedFps.trim().toLowerCase(Locale.ROOT);
                if ("60".equals(curFps) || "90".equals(curFps) || "120".equals(curFps)
                        || "uncapped".equals(curFps) || "0".equals(curFps) || "adaptive".equals(curFps)) {
                    applyLiveIni(ini, "DOD3_FPS", "45");
                }
            }
            Toast.makeText(this,
                    es ? "Thermal Guard activo (" + Math.round(tempC) + "\u00B0C)"
                       : "Thermal Guard active (" + Math.round(tempC) + "\u00B0C)",
                    Toast.LENGTH_SHORT).show();
        } else if (mThermalGuardActive) {
            if (severe) {
                String curFps = ini.get("DOD3_FPS", "").trim().toLowerCase(Locale.ROOT);
                if ("60".equals(curFps) || "90".equals(curFps) || "120".equals(curFps)
                        || "uncapped".equals(curFps) || "0".equals(curFps) || "adaptive".equals(curFps)) {
                    applyLiveIni(ini, "DOD3_FPS", "45");
                }
            }
            if (thermalStatus <= PowerManager.THERMAL_STATUS_LIGHT && tempC < 39.5f) {
                mThermalCoolCount++;
                if (mThermalCoolCount >= 2) {
                    restoreThermalGuardSettings();
                    Toast.makeText(this,
                            es ? "Thermal Guard: rendimiento restaurado"
                               : "Thermal Guard: performance restored",
                            Toast.LENGTH_SHORT).show();
                }
            } else {
                mThermalCoolCount = 0;
            }
        }
    }

    private void restoreThermalGuardSettings() {
        if (!mThermalGuardActive) return;
        mThermalGuardActive = false;
        mThermalCoolCount = 0;
        IniStore ini = new IniStore(new File("/sdcard/Drakengard3/dod3.ini"));
        ini.load();
        applyLiveIni(ini, "RSX_SCALE", mThermalSavedScale);
        applyLiveIni(ini, "DOD3_FPS", mThermalSavedFps);
        applyLiveIni(ini, "RSX_DYN_RES", mThermalSavedDynRes);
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

    private void refreshBackRestartStyle(ConsoleTheme.Palette pal, float d) {
        if (mBackRestartBtn == null) return;
        if (mPendingRestartNotice) {
            mBackRestartBtn.setTextColor(Color.WHITE);
            mBackRestartBtn.setBackground(ConsoleTheme.rippleSharp(
                    pal.accent, pal.accentBright, Math.round(1 * d), 0));
        } else {
            mBackRestartBtn.setTextColor(pal.text);
            mBackRestartBtn.setBackground(ConsoleTheme.rippleSharp(
                    0xCC1E1E28, pal.border, Math.round(1 * d), 0));
        }
    }

    private void refreshQmRestartHeaderStyle(ConsoleTheme.Palette pal, float d) {
        if (mQmRestartHdrBtn == null) return;
        if (mPendingRestartNotice) {
            mQmRestartHdrBtn.setTextColor(Color.WHITE);
            mQmRestartHdrBtn.setBackground(ConsoleTheme.rippleSharp(
                    pal.accent, pal.accentBright, Math.round(1 * d), 0));
        } else {
            mQmRestartHdrBtn.setTextColor(pal.ink);
            mQmRestartHdrBtn.setBackground(ConsoleTheme.rippleSharp(
                    0x22000000, pal.borderStrong, Math.round(1 * d), 0));
        }
    }

    private void markRestartRequired() {
        mPendingRestartNotice = true;
        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        float d = getResources().getDisplayMetrics().density;
        refreshBackRestartStyle(pal, d);
        refreshQmRestartHeaderStyle(pal, d);
        if (mQmRestartBanner != null && (mQmActiveTab == 0 || mQmActiveTab == 1)) {
            mQmRestartBanner.setVisibility(View.VISIBLE);
        }
    }

    private void confirmAndRestartGame() {
        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
        boolean es = isSpanishUi();
        String msg = mPendingRestartNotice
                ? (es ? "Se cerrar\u00E1 y volver\u00E1 a iniciar el juego para aplicar los cambios pendientes. El progreso no guardado en el juego se perder\u00E1."
                      : "The game will close and relaunch to apply pending settings. Any unsaved in-game progress will be lost.")
                : (es ? "\u00BFReiniciar el juego ahora? El progreso no guardado se perder\u00E1."
                      : "Restart the game now? Any unsaved progress will be lost.");
        new AlertDialog.Builder(this, R.style.PDG3DialogTheme)
                .setTitle(es ? "Reiniciar juego" : "Restart game")
                .setMessage(msg)
                .setPositiveButton(es ? "Reiniciar" : "Restart", (dlg, w) -> {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                    mRestartAfterExit = true;
                    exitToLauncher();
                })
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private void finishExitProcess() {
        Intent back = new Intent(this, LauncherActivity.class);
        back.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (mRestartAfterExit) {
            back.putExtra(EXTRA_RESTART_GAME, true);
        }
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

    private String bootStageLabel(int stage, boolean es) {
        if (stage >= 100) return es ? "Listo" : "Ready";
        if (stage >= 90)  return es ? "Iniciando Drakengard 3..." : "Starting Drakengard 3...";
        if (stage >= 85)  return es ? "Cargando caché de shaders..." : "Loading shader cache...";
        if (stage >= 75)  return es ? "Inicializando driver Vulkan..." : "Initializing Vulkan driver...";
        if (stage >= 65)  return es ? "Registrando módulos y parches..." : "Registering modules & patches...";
        if (stage >= 55)  return es ? "Cargando núcleo ARM64 y EBOOT..." : "Loading ARM64 core & EBOOT...";
        if (stage >= 45)  return es ? "Finalizando sistema de archivos..." : "Finalizing virtual filesystem...";
        if (stage >= 35)  return es ? "Descifrando EBOOT 1.01 (primera vez)..." : "Decrypting EBOOT 1.01 (first run)...";
        if (stage >= 20)  return es ? "Montando ISO, DLCs y mods..." : "Mounting ISO, DLCs & mods...";
        return es ? "Preparando entorno y caché..." : "Preparing environment & cache...";
    }

    private void createBootOverlay() {
        if (mBootOverlay != null || mLayout == null) return;
        final float d = getResources().getDisplayMetrics().density;
        final ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(this);
        final boolean es = isSpanishUi();

        mBootCreatedMs = android.os.SystemClock.uptimeMillis();
        mBootDisplayPct = 5;
        mBootDismissed = false;

        mBootOverlay = new FrameLayout(this);
        mBootOverlay.setBackgroundColor(pal.bg);
        mBootOverlay.setClickable(true);
        mBootOverlay.setFocusable(true);
        mBootOverlay.setOnTouchListener((v, ev) -> true);

        int cardW = Math.min(Math.round(460 * d),
                Math.round(getResources().getDisplayMetrics().widthPixels * 0.84f));
        mBootBarWidthPx = cardW - Math.round(44 * d);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Math.round(22 * d), Math.round(18 * d), Math.round(22 * d), Math.round(18 * d));
        card.setBackground(ConsoleTheme.topAccentRect(pal.panelSolid, pal.accentBright, pal.border,
                Math.round(3 * d), Math.max(1, Math.round(1 * d))));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("PDG3ANDROID");
        title.setTextColor(pal.ivory);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        title.setLetterSpacing(0.08f);
        hdr.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView ver = new TextView(this);
        ver.setText("v" + BuildConfig.VERSION_TAG);
        ver.setTextColor(pal.ivory);
        ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        ver.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        ver.setPadding(Math.round(8 * d), Math.round(2 * d), Math.round(8 * d), Math.round(2 * d));
        ver.setBackground(ConsoleTheme.sharpRect(pal.accent, pal.accentBright, Math.max(1, Math.round(1 * d)), 0));
        hdr.addView(ver);
        card.addView(hdr, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        card.addView(ConsoleTheme.hairline(this, pal.border), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(1 * d))) {{
            topMargin = Math.round(10 * d);
            bottomMargin = Math.round(12 * d);
        }});

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        mBootStageView = new TextView(this);
        mBootStageView.setText(bootStageLabel(5, es));
        mBootStageView.setTextColor(pal.text);
        mBootStageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        row.addView(mBootStageView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        mBootPctView = new TextView(this);
        mBootPctView.setText("5%");
        mBootPctView.setTextColor(pal.accentBright);
        mBootPctView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mBootPctView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        row.addView(mBootPctView);
        card.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        FrameLayout track = new FrameLayout(this);
        track.setBackground(ConsoleTheme.sharpRect(0xFF1A1A22, pal.border, Math.max(1, Math.round(1 * d)), 0));
        mBootBarFill = new View(this);
        mBootBarFill.setBackgroundColor(pal.accentBright);
        track.addView(mBootBarFill, new FrameLayout.LayoutParams(
                Math.max(1, Math.round(mBootBarWidthPx * 0.05f)), FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                mBootBarWidthPx, Math.round(7 * d));
        trackLp.topMargin = Math.round(10 * d);
        card.addView(track, trackLp);

        mBootDetailView = new TextView(this);
        mBootDetailView.setTextColor(pal.muted);
        mBootDetailView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        mBootDetailView.setTypeface(Typeface.MONOSPACE);
        mBootDetailView.setVisibility(View.GONE);
        LinearLayout.LayoutParams detLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        detLp.topMargin = Math.round(8 * d);
        card.addView(mBootDetailView, detLp);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                cardW, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        mBootOverlay.addView(card, cardLp);
        ConsoleTheme.applyConsoleTypography(mBootOverlay);

        mLayout.addView(mBootOverlay, new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT));
        mUiHandler.removeCallbacks(mBootPollRunnable);
        mUiHandler.post(mBootPollRunnable);
    }

    private void dismissBootOverlay() {
        mBootDismissed = true;
        mUiHandler.removeCallbacks(mBootPollRunnable);
        final FrameLayout overlay = mBootOverlay;
        if (overlay == null) return;
        overlay.animate().alpha(0f).setDuration(280L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    if (mLayout != null) mLayout.removeView(overlay);
                    if (mBootOverlay == overlay) mBootOverlay = null;
                }).start();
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
        if (mBootOverlay != null && mBootOverlay.getVisibility() == View.VISIBLE) {
            mBootOverlay.bringToFront();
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
