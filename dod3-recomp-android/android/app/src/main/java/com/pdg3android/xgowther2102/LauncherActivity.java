package com.pdg3android.xgowther2102;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dynamic PC-style Launcher for Drakengard 3 Recompiled (Android).
 * Reads/writes dod3.ini directly, parses ISO/PKG headers in /sdcard/Drakengard3/,
 * separates optional Mods from Required/DLC Game Files, and exposes full PC settings.
 */
public class LauncherActivity extends Activity {

    private static final int COL_BG      = Color.rgb(12, 12, 16);
    private static final int COL_CARD    = Color.argb(218, 18, 18, 25);
    private static final int COL_SIDEBAR = Color.argb(232, 14, 14, 20);
    private static final int COL_ACCENT  = Color.rgb(198, 40, 48);
    private static final int COL_ACCENT2 = Color.rgb(229, 57, 65);
    private static final int COL_TEXT    = Color.rgb(242, 240, 238);
    private static final int COL_MUTED   = Color.rgb(168, 165, 174);
    private static final int COL_BORDER  = Color.argb(46, 255, 255, 255);
    private static final int COL_OK      = Color.rgb(76, 175, 80);
    private static final int COL_WARN    = Color.rgb(255, 167, 38);

    private static final int REQ_PICK_MOD     = 1001;
    private static final int REQ_PICK_BASE    = 1002;
    private static final int REQ_PICK_DLC     = 1003;
    private static final int REQ_EXPORT_SAVES = 1004;
    private static final int REQ_IMPORT_SAVES = 1005;
    private static final int REQ_PICK_DRIVER  = 1006;

    private static final Map<String, String> KNOWN_DLC_NAMES = new LinkedHashMap<>();
    static {
        KNOWN_DLC_NAMES.put("ADDJAPANESEVOICE", "Japanese Voice Pack");
        KNOWN_DLC_NAMES.put("ADDSCENARIO00000", "Zero's Prologue");
        KNOWN_DLC_NAMES.put("ADDSCENARIO00001", "One's Prologue");
        KNOWN_DLC_NAMES.put("ADDSCENARIO00002", "Two's Prologue");
        KNOWN_DLC_NAMES.put("ADDSCENARIO00003", "Three's Prologue");
        KNOWN_DLC_NAMES.put("ADDSCENARIO00004", "Four's Prologue");
        KNOWN_DLC_NAMES.put("ADDSCENARIO00005", "Five's Prologue");
        KNOWN_DLC_NAMES.put("ADDSONG000000001", "Drakengard BGM Remix Pack");
        KNOWN_DLC_NAMES.put("ADDSONG000000002", "NieR BGM Remix Pack");
        KNOWN_DLC_NAMES.put("ADDSONG000000003", "BGM Remix Pack");
        KNOWN_DLC_NAMES.put("ADDWEAPONCLOTHE0", "Zero's Garb (Variety Pack)");
        KNOWN_DLC_NAMES.put("ADDWEAPONCLOTHE1", "Caim's Garb");
        KNOWN_DLC_NAMES.put("ADDWEAPONCLOTHE2", "Furiae's Garb");
        KNOWN_DLC_NAMES.put("ADDWEAPONCLOTHE3", "Manah's Garb");
        KNOWN_DLC_NAMES.put("ADDWEAPONCLOTHE4", "Eris's Garb");
        KNOWN_DLC_NAMES.put("ADDWEAPONCLOTHE5", "Nier's Garb");
        KNOWN_DLC_NAMES.put("ADDWEAPONCLOTHE6", "Kainé's Garb");
        KNOWN_DLC_NAMES.put("ADDWEAPONCLOTHE7", "Beautiful Child");
        KNOWN_DLC_NAMES.put("ADDWEAPONCLOTHE8", "Tokyo Tower");
        KNOWN_DLC_NAMES.put("ADDWEAPONCLOTHE9", "Experimental Weapon 7");
    }

    private File mBaseDir;
    private IniStore mIni;
    private SharedPreferences mPrefs;
    private final ExecutorService mBgExec = Executors.newSingleThreadExecutor();
    private final ExecutorService mNetExec = Executors.newSingleThreadExecutor();
    private volatile ArchiveScan mCachedScan;
    private volatile boolean mScanInFlight = false;
    private volatile Bitmap mBackdropBmp;
    private volatile boolean mBackdropLoading = false;
    private volatile UpdateChecker.Result mLastUpdateResult;
    private volatile boolean mUpdateChecking = false;

    private LinearLayout mContentContainer;
    private ImageView mBackdrop;
    private TextView[] mNavButtons;
    private TextView mStatusChipGame;
    private TextView mPresetDescView;
    private ControllerPreviewView mCtrlPreview;
    private TextView mCtrlPreviewTitle;
    private final Map<String, TextView> mPresetButtons = new LinkedHashMap<>();
    private int mActiveTab = 0;

    private FrameLayout mSetupOverlay;
    private LinearLayout mSetupStepperRow;
    private LinearLayout mSetupCardsContainer;
    private TextView mSetupStatusView;
    private TextView mSetupBackBtn;
    private TextView mSetupFinishBtn;
    private int mSetupStep = 0;
    private boolean mSetupManualOpen = false;
    private boolean mCrashDialogShowing = false;
    private boolean mDriverGuardDialogShown = false;
    private int mDriverRepoFilter = 0; // 0=Recommended, 1=Adreno, 2=Mali, 3=All
    private volatile boolean mUpdateDialogShowing = false;
    private volatile boolean mUpdateDownloadCancelled = false;
    private volatile File mPendingInstallApk = null;

    private static class GfxPreset {
        final String id;
        final int labelRes, descRes;
        final String scale, fps, vsync, aa, aniso, shadows, drawDist, treeLod, particles, fsr, fsrSharp, texQuality;
        final boolean postfx, dof, motionBlur, distortion, lowQuality, lowRam;

        GfxPreset(String id, int labelRes, int descRes,
                  String scale, String fps, String vsync, String aa, String aniso,
                  String shadows, String drawDist, String treeLod, String particles,
                  boolean postfx, boolean dof, boolean motionBlur, boolean distortion,
                  boolean lowQuality, boolean lowRam, String fsr, String fsrSharp, String texQuality) {
            this.id = id;
            this.labelRes = labelRes;
            this.descRes = descRes;
            this.scale = scale;
            this.fps = fps;
            this.vsync = vsync;
            this.aa = aa;
            this.aniso = aniso;
            this.shadows = shadows;
            this.drawDist = drawDist;
            this.treeLod = treeLod;
            this.particles = particles;
            this.postfx = postfx;
            this.dof = dof;
            this.motionBlur = motionBlur;
            this.distortion = distortion;
            this.lowQuality = lowQuality;
            this.lowRam = lowRam;
            this.fsr = fsr;
            this.fsrSharp = fsrSharp;
            this.texQuality = texQuality;
        }
    }

    private static final GfxPreset[] GFX_PRESETS = new GfxPreset[] {
        new GfxPreset("recommended", R.string.preset_recommended_label, R.string.preset_recommended_desc,
                "1", "60", "0", "", "4", "low", "", "", "medium", false, false, false, false, false, false, "", "0.7", ""),
        new GfxPreset("low_ram_6gb", R.string.preset_6gb_label, R.string.preset_6gb_desc,
                "0.5", "", "0", "", "1", "off", "0.5", "0.4", "low", false, false, false, false, true, true, "", "0.7", "low"),
        new GfxPreset("low", R.string.preset_low_label, R.string.preset_low_desc,
                "0.67", "", "0", "", "1", "off", "0.7", "0.6", "low", false, false, false, false, true, false, "", "0.7", ""),
        new GfxPreset("medium", R.string.preset_medium_label, R.string.preset_medium_desc,
                "0.75", "", "0", "", "2", "low", "", "", "medium", false, false, false, false, false, false, "", "0.7", ""),
        new GfxPreset("high", R.string.preset_high_label, R.string.preset_high_desc,
                "1.25", "60", "0", "", "8", "", "", "", "", true, false, false, true, false, false, "", "0.7", ""),
        new GfxPreset("ultra", R.string.preset_ultra_label, R.string.preset_ultra_desc,
                "1.5", "60", "0", "", "16", "", "", "", "", true, false, true, true, false, false, "", "0.7", ""),
    };

    private static class PkgMeta {
        boolean valid;
        boolean debug;
        String contentId = "";
    }

    private static class DlcEntry {
        File file;
        String id;
        String name;
    }

    private static class ModEntry {
        File file;
        String label;
        boolean isSpanish;
        boolean enabled;
    }

    private static class ArchiveScan {
        File isoFile;
        File updatePkg;
        final List<DlcEntry> dlcs = new ArrayList<>();
        final List<ModEntry> mods = new ArrayList<>();
        final List<String> misplacedNotes = new ArrayList<>();
        int activeModsCount;
        int activeSpanishCount;
        boolean hasUndub;
        boolean hasCachedEboot;
        boolean hasLegacyUnpacked;
    }

    private boolean isMandatoryReady(ArchiveScan s) {
        if (s == null || !hasStoragePermission()) return false;
        return ((s.isoFile != null && (s.updatePkg != null || s.hasCachedEboot)) || s.hasLegacyUnpacked);
    }

    private void ensureDrakengardFolders() {
        if (!hasStoragePermission() || mBaseDir == null) return;
        if (!mBaseDir.exists()) mBaseDir.mkdirs();
        File dlcDir = new File(mBaseDir, "dlc");
        if (!dlcDir.exists()) dlcDir.mkdirs();
        File modsDir = new File(mBaseDir, "mods");
        if (!modsDir.exists()) modsDir.mkdirs();
        File logsDir = new File(mBaseDir, "logs");
        if (!logsDir.exists()) logsDir.mkdirs();
    }

    private ArchiveScan getScan() {
        ArchiveScan s = mCachedScan;
        if (s == null) {
            s = scanArchives();
            mCachedScan = s;
        }
        return s;
    }

    private void refreshArchivesAsync(final Runnable onUiDone) {
        if (mScanInFlight) return;
        mScanInFlight = true;
        mBgExec.execute(() -> {
            ArchiveScan fresh = scanArchives();
            mCachedScan = fresh;
            mScanInFlight = false;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                refreshStatusChips();
                if (onUiDone != null) onUiDone.run();
            });
        });
    }

    private boolean hasStoragePermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return true;
    }

    private void requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                startActivity(intent);
            }
        }
    }

    private PkgMeta readPkgMeta(File f) {
        PkgMeta m = new PkgMeta();
        if (f == null || !f.isFile() || f.length() < 0x80) return m;
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            byte[] h = new byte[0x60];
            if (raf.read(h) != h.length) return m;
            if (h[0] != 0x7F || h[1] != 'P' || h[2] != 'K' || h[3] != 'G') return m;
            m.valid = true;
            m.debug = (h[4] & 0x80) == 0;
            int len = 0;
            while (len < 0x24 && h[0x30 + len] != 0) len++;
            m.contentId = new String(h, 0x30, len, StandardCharsets.US_ASCII).trim();
        } catch (Exception ignored) {}
        return m;
    }

    private String knownDlcName(String contentId) {
        if (contentId == null) return null;
        String cidU = contentId.toUpperCase();
        for (Map.Entry<String, String> e : KNOWN_DLC_NAMES.entrySet()) {
            if (cidU.contains(e.getKey())) return e.getValue();
        }
        return null;
    }

    private String knownDlcId(String contentId) {
        if (contentId == null) return "";
        String cidU = contentId.toUpperCase();
        for (String k : KNOWN_DLC_NAMES.keySet()) {
            if (cidU.contains(k)) return k;
        }
        return contentId;
    }

    private String friendlyModLabel(String fname) {
        String u = fname.toUpperCase();
        if (u.equals("DRAKENGARD_ES_BLUS31197_V2.PKG")) return getString(R.string.mod_label_es_patch);
        if (u.equals("DRAKENGARD_ES_BLUS31197DATA_V3.PKG")) return getString(R.string.mod_label_es_data);
        if (u.equals("DRAKENGARD_DLC_ES_BLUS31197_NPUB31251_V2.PKG")) return getString(R.string.mod_label_es_dlc);
        if (u.equals("MOVIES.ZIP")) return getString(R.string.mod_label_es_movies);
        if (u.contains("_ES_") || u.contains("ES_BLUS") || u.contains("ESP")) return getString(R.string.mod_label_es_pkg);
        return fname;
    }

    private boolean isSpanishFile(String fname) {
        String u = fname.toUpperCase();
        return u.contains("_ES_") || u.contains("ES_BLUS") || u.contains("ESP") || u.equals("MOVIES.ZIP");
    }

    private boolean isModEnabled(File f) {
        String name = f.getName();
        File perModOff = new File(mBaseDir, "cache/mods_off/" + name + ".off");
        if (perModOff.exists()) return false;
        File legacyOff = new File(mBaseDir, "cache/ES-DATA.off");
        if (legacyOff.exists() && isSpanishFile(name)) return false;
        return true;
    }

    private void setModEnabled(File f, boolean enable) {
        try {
            File modsOffDir = new File(mBaseDir, "cache/mods_off");
            if (!modsOffDir.exists()) modsOffDir.mkdirs();
            File flag = new File(modsOffDir, f.getName() + ".off");
            if (enable) {
                if (flag.exists()) flag.delete();
                File legacyOff = new File(mBaseDir, "cache/ES-DATA.off");
                if (legacyOff.exists()) legacyOff.delete();
            } else {
                flag.createNewFile();
            }
            syncSpanishMenuLanguage();
        } catch (Exception ignored) {}
    }

    private void syncSpanishMenuLanguage() {
        mCachedScan = scanArchives();
        if (mCachedScan.activeSpanishCount > 0) {
            mIni.set("DOD3_MENU_LANGUAGE", "es");
        } else {
            mIni.set("DOD3_MENU_LANGUAGE", "");
        }
    }

    private ArchiveScan scanArchives() {
        ArchiveScan s = new ArchiveScan();
        s.hasCachedEboot = new File(mBaseDir, "cache/EBOOT_101.ELF").isFile();
        s.hasLegacyUnpacked = new File(mBaseDir, "elf/EBOOT_101.ELF").isFile()
                && new File(mBaseDir, "game/disc/PS3_GAME").isDirectory();
        if (!hasStoragePermission() || !mBaseDir.isDirectory()) return s;
        scanDirRecursive(mBaseDir, 0, false, false, s);
        Collections.sort(s.dlcs, Comparator.comparing(a -> a.name));
        Collections.sort(s.mods, Comparator.comparing(a -> a.label));
        return s;
    }

    private void scanDirRecursive(File dir, int depth, boolean inModsDir, boolean inDlcDir, ArchiveScan s) {
        if (depth > 4) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            String n = f.getName().toUpperCase();
            if (f.isDirectory()) {
                if (n.equals("CACHE") || n.equals("GAMEDATA") || n.equals("GAME") || n.equals("SAVES")) continue;
                if (n.startsWith("ADDSCENARIO0000") && n.length() == 16 && n.charAt(15) >= '0' && n.charAt(15) <= '5') {
                    s.hasUndub = true;
                    continue;
                }
                scanDirRecursive(f, depth + 1, inModsDir || (depth == 0 && n.equals("MODS")), inDlcDir || (depth == 0 && n.equals("DLC")), s);
            } else if (f.isFile()) {
                if (n.endsWith(".ISO")) {
                    if (depth == 0 && s.isoFile == null) {
                        s.isoFile = f;
                    } else if (depth > 0) {
                        s.misplacedNotes.add(getString(R.string.misplaced_iso, f.getName()));
                    }
                } else if (n.endsWith(".PKG")) {
                    PkgMeta meta = readPkgMeta(f);
                    if (!meta.valid) continue;
                    String cidU = meta.contentId.toUpperCase();
                    if (!meta.debug && (cidU.contains("DOD3PATCH") || cidU.contains("BLUS31197"))) {
                        if (depth == 0 && s.updatePkg == null) {
                            s.updatePkg = f;
                        } else if (depth > 0) {
                            s.misplacedNotes.add(getString(R.string.misplaced_update, f.getName()));
                        }
                    } else if (!meta.debug && cidU.contains("NPUB31251")) {
                        if (inDlcDir) {
                            DlcEntry d = new DlcEntry();
                            d.file = f;
                            d.id = knownDlcId(cidU);
                            String friendly = knownDlcName(cidU);
                            d.name = friendly != null ? friendly : f.getName();
                            s.dlcs.add(d);
                        } else {
                            s.misplacedNotes.add(getString(R.string.misplaced_dlc, f.getName()));
                        }
                    } else if (meta.debug || inModsDir) {
                        if (inModsDir) {
                            ModEntry m = new ModEntry();
                            m.file = f;
                            m.label = friendlyModLabel(f.getName());
                            m.isSpanish = isSpanishFile(f.getName());
                            m.enabled = isModEnabled(f);
                            s.mods.add(m);
                            if (m.enabled) {
                                s.activeModsCount++;
                                if (m.isSpanish) s.activeSpanishCount++;
                            }
                        } else {
                            s.misplacedNotes.add(getString(R.string.misplaced_mod, f.getName()));
                        }
                    }
                } else if (n.endsWith(".ZIP")) {
                    if (n.contains("UNDUB") && (!inModsDir || isModEnabled(f))) s.hasUndub = true;
                    if (inModsDir) {
                        ModEntry m = new ModEntry();
                        m.file = f;
                        m.label = friendlyModLabel(f.getName());
                        m.isSpanish = isSpanishFile(f.getName());
                        m.enabled = isModEnabled(f);
                        s.mods.add(m);
                        if (m.enabled) {
                            s.activeModsCount++;
                            if (m.isSpanish) s.activeSpanishCount++;
                        }
                    } else if (n.contains("MOVIES")) {
                        s.misplacedNotes.add(getString(R.string.misplaced_movies, f.getName()));
                    }
                }
            }
        }
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("active_tab", mActiveTab);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashReporter.install(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUI();

        mBaseDir = new File("/sdcard/Drakengard3");
        mPrefs = getSharedPreferences("dod3_android", MODE_PRIVATE);
        ensureDrakengardFolders();
        mIni = new IniStore(new File(mBaseDir, "dod3.ini"));

        if (hasStoragePermission()) {
            boolean dirty = false;
            if (mIni.get("RSX_DISPLAY", "").isEmpty()) { mIni.setInMemory("RSX_DISPLAY", "borderless"); dirty = true; }
            if (mIni.get("DOD3_LAUNCHER", "").isEmpty()) { mIni.setInMemory("DOD3_LAUNCHER", "0"); dirty = true; }
            if (dirty) mIni.save();
        }

        int initialTab = (savedInstanceState != null) ? savedInstanceState.getInt("active_tab", 0) : 0;
        buildRootUI();
        selectTab(initialTab);
        if (needsMandatorySetup(getScan())) {
            showSetupGuide(false);
        }
        if (savedInstanceState == null && mPrefs.getBoolean("auto_update_check", true)) {
            checkUpdatesAsync(false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUI();
        ensureDrakengardFolders();
        if (mIni != null && hasStoragePermission()) mIni.load();
        loadBackdrop();
        refreshArchivesAsync(() -> {
            if (isFinishing() || isDestroyed()) return;
            ArchiveScan s = getScan();
            if (needsMandatorySetup(s)) {
                showSetupGuide(false);
            } else if (mSetupOverlay != null && mSetupOverlay.getVisibility() == View.VISIBLE) {
                populateSetupOverlay();
            } else if (mContentContainer != null && (mActiveTab == 0 || mActiveTab == 3 || mActiveTab == 4 || mActiveTab == 6)) {
                selectTab(mActiveTab);
            }
        });
        checkDriverCrashGuard();
        checkPendingCrashAsync();
        if (mPendingInstallApk != null) {
            File apkToInstall = mPendingInstallApk;
            mPendingInstallApk = null;
            if (apkToInstall.isFile() && (Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                    || getPackageManager().canRequestPackageInstalls())) {
                launchApkInstaller(apkToInstall);
            }
        }
    }

    @Override
    protected void onDestroy() {
        mBgExec.shutdownNow();
        mNetExec.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (mSetupOverlay != null && mSetupOverlay.getVisibility() == View.VISIBLE) {
            if (mSetupStep > 0) {
                mSetupStep--;
                populateSetupOverlay();
                return;
            }
            if (needsMandatorySetup(getScan())) {
                finish();
                return;
            }
            mSetupOverlay.setVisibility(View.GONE);
            mSetupManualOpen = false;
            return;
        }
        super.onBackPressed();
    }

    private boolean needsMandatorySetup(ArchiveScan s) {
        return !mPrefs.getBoolean("setup_completed", false) || !hasStoragePermission() || !isMandatoryReady(s);
    }

    private void loadBackdrop() {
        if (mBackdrop == null || !hasStoragePermission() || mBackdropBmp != null || mBackdropLoading) return;
        mBackdropLoading = true;
        mBgExec.execute(() -> {
            Bitmap bmp = null;
            try {
                File pic1 = new File(mBaseDir, "cache/PIC1.PNG");
                if (!pic1.isFile()) pic1 = new File(mBaseDir, "game/disc/PS3_GAME/PIC1.PNG");
                if (pic1.isFile()) {
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = 2;
                    opts.inPreferredConfig = Bitmap.Config.RGB_565;
                    bmp = BitmapFactory.decodeFile(pic1.getAbsolutePath(), opts);
                }
            } catch (Throwable ignored) {}
            final Bitmap loaded = bmp;
            mBackdropLoading = false;
            if (loaded != null) {
                mBackdropBmp = loaded;
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed() && mBackdrop != null) {
                        mBackdrop.setImageBitmap(loaded);
                    }
                });
            }
        });
    }

    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void buildRootUI() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(COL_BG);

        mBackdrop = new ImageView(this);
        mBackdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        loadBackdrop();
        root.addView(mBackdrop, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        View scrim = new View(this);
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] { Color.argb(235, 10, 10, 14), Color.argb(185, 12, 10, 16), Color.argb(215, 10, 10, 14) });
        scrim.setBackground(grad);
        root.addView(scrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout mainRow = new LinearLayout(this);
        mainRow.setOrientation(LinearLayout.HORIZONTAL);
        mainRow.setPadding(dp(14), dp(10), dp(14), dp(10));
        root.addView(mainRow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // --- LEFT SIDEBAR ---
        LinearLayout sidebar = new LinearLayout(this);
        sidebar.setOrientation(LinearLayout.VERTICAL);
        sidebar.setPadding(dp(12), dp(10), dp(12), dp(10));
        sidebar.setBackground(makeRounded(COL_SIDEBAR, dp(14), COL_BORDER));
        LinearLayout.LayoutParams sideLp = new LinearLayout.LayoutParams(dp(216), LinearLayout.LayoutParams.MATCH_PARENT);
        sideLp.rightMargin = dp(12);
        mainRow.addView(sidebar, sideLp);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(4);

        ImageView ivIcon = new ImageView(this);
        ivIcon.setImageResource(R.mipmap.ic_launcher);
        ivIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(32), dp(32));
        icLp.rightMargin = dp(8);
        headerRow.addView(ivIcon, icLp);

        LinearLayout hdrCol = new LinearLayout(this);
        hdrCol.setOrientation(LinearLayout.VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("PDG3Android");
        tvTitle.setTextColor(COL_TEXT);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        hdrCol.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText("DRAKENGARD 3 · v" + getAppVersion());
        tvSub.setTextColor(COL_ACCENT2);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        tvSub.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        tvSub.setSingleLine(true);
        hdrCol.addView(tvSub);

        headerRow.addView(hdrCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        sidebar.addView(headerRow, hlp);

        mStatusChipGame = makeStatusChip(getString(R.string.status_checking));
        mStatusChipGame.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        mStatusChipGame.setSingleLine(true);
        mStatusChipGame.setEllipsize(TextUtils.TruncateAt.END);
        sidebar.addView(mStatusChipGame);

        View div = new View(this);
        div.setBackgroundColor(COL_BORDER);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        divLp.topMargin = dp(4);
        divLp.bottomMargin = dp(6);
        sidebar.addView(div, divLp);

        // Dedicated Nav Tabs inside ScrollView so PLAY button never overflows
        ScrollView navScroll = new ScrollView(this);
        navScroll.setVerticalScrollBarEnabled(false);
        LinearLayout navList = new LinearLayout(this);
        navList.setOrientation(LinearLayout.VERTICAL);
        navScroll.addView(navList, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        String[] tabNames = {
            getString(R.string.tab_home),
            getString(R.string.tab_graphics),
            getString(R.string.tab_system),
            getString(R.string.tab_mods),
            getString(R.string.tab_files),
            getString(R.string.tab_cheats),
            getString(R.string.tab_drivers),
            getString(R.string.tab_info)
        };
        mNavButtons = new TextView[tabNames.length];
        for (int i = 0; i < tabNames.length; i++) {
            final int idx = i;
            TextView b = new TextView(this);
            b.setText(tabNames[i]);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            b.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            b.setSingleLine(true);
            b.setEllipsize(TextUtils.TruncateAt.END);
            b.setPadding(dp(10), dp(7), dp(10), dp(7));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.bottomMargin = dp(3);
            b.setOnClickListener(v -> selectTab(idx));
            navList.addView(b, blp);
            mNavButtons[i] = b;
        }
        sidebar.addView(navScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView btnPlay = new TextView(this);
        btnPlay.setText(R.string.btn_play);
        btnPlay.setGravity(Gravity.CENTER);
        btnPlay.setTextColor(Color.WHITE);
        btnPlay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btnPlay.setTypeface(Typeface.SERIF, Typeface.BOLD);
        btnPlay.setPadding(dp(10), dp(9), dp(10), dp(9));
        btnPlay.setBackground(makeRounded(COL_ACCENT, dp(10), Color.argb(90, 255, 160, 160)));
        btnPlay.setOnClickListener(v -> launchGame());
        LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        playLp.topMargin = dp(8);
        sidebar.addView(btnPlay, playLp);

        // --- RIGHT CONTENT PANE ---
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(makeRounded(COL_CARD, dp(14), COL_BORDER));
        mainRow.addView(scroll, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        mContentContainer = new LinearLayout(this);
        mContentContainer.setOrientation(LinearLayout.VERTICAL);
        mContentContainer.setPadding(dp(20), dp(16), dp(20), dp(20));
        scroll.addView(mContentContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        buildSetupOverlay(root);

        applyLauncherFont(root);
        setContentView(root);
        refreshStatusChips();
    }

    private void buildSetupOverlay(FrameLayout root) {
        mSetupOverlay = new FrameLayout(this);
        mSetupOverlay.setBackgroundColor(Color.argb(248, 10, 10, 15));
        mSetupOverlay.setClickable(true);
        mSetupOverlay.setFocusable(true);
        mSetupOverlay.setVisibility(View.GONE);

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setPadding(dp(20), dp(14), dp(20), dp(12));
        mSetupOverlay.addView(shell, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Header bar
        LinearLayout topHdr = new LinearLayout(this);
        topHdr.setOrientation(LinearLayout.HORIZONTAL);
        topHdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams thLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        thLp.bottomMargin = dp(8);

        ImageView ic = new ImageView(this);
        ic.setImageResource(R.mipmap.ic_launcher);
        ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        icLp.rightMargin = dp(10);
        topHdr.addView(ic, icLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView tMain = new TextView(this);
        tMain.setText(R.string.setup_title);
        tMain.setTextColor(COL_TEXT);
        tMain.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        tMain.setTypeface(Typeface.SERIF, Typeface.BOLD);
        titleCol.addView(tMain);

        TextView tSub = new TextView(this);
        tSub.setText(R.string.setup_subtitle);
        tSub.setTextColor(COL_MUTED);
        tSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        titleCol.addView(tSub);
        topHdr.addView(titleCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        shell.addView(topHdr, thLp);

        // 4-step horizontal stepper
        mSetupStepperRow = new LinearLayout(this);
        mSetupStepperRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams stpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stpLp.bottomMargin = dp(10);
        shell.addView(mSetupStepperRow, stpLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        mSetupCardsContainer = new LinearLayout(this);
        mSetupCardsContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(mSetupCardsContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        shell.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom wizard bar
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        bottomBar.setBackground(makeRounded(Color.argb(230, 18, 18, 26), dp(10), COL_BORDER));
        LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bbLp.topMargin = dp(8);

        mSetupStatusView = new TextView(this);
        mSetupStatusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        mSetupStatusView.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        stLp.rightMargin = dp(10);
        bottomBar.addView(mSetupStatusView, stLp);

        mSetupBackBtn = makeActionButton(getString(R.string.setup_btn_back));
        ((LinearLayout.LayoutParams) mSetupBackBtn.getLayoutParams()).rightMargin = dp(8);
        mSetupBackBtn.setOnClickListener(v -> {
            if (mSetupStep > 0) {
                mSetupStep--;
                populateSetupOverlay();
            }
        });
        bottomBar.addView(mSetupBackBtn);

        TextView btnVerify = makeActionButton(getString(R.string.setup_btn_verify));
        ((LinearLayout.LayoutParams) btnVerify.getLayoutParams()).rightMargin = dp(8);
        btnVerify.setOnClickListener(v -> {
            mCachedScan = null;
            refreshArchivesAsync(this::populateSetupOverlay);
        });
        bottomBar.addView(btnVerify);

        mSetupFinishBtn = makeAccentButton(getString(R.string.setup_btn_next));
        mSetupFinishBtn.setOnClickListener(v -> handleSetupPrimaryAction());
        bottomBar.addView(mSetupFinishBtn);

        shell.addView(bottomBar, bbLp);
        root.addView(mSetupOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void showSetupGuide(boolean manual) {
        if (mSetupOverlay == null) return;
        mSetupManualOpen = manual;
        ArchiveScan s = getScan();
        if (!hasStoragePermission()) {
            mSetupStep = 0;
        } else if (!manual && !isMandatoryReady(s)) {
            mSetupStep = 1;
        } else {
            mSetupStep = 0;
        }
        mSetupOverlay.setVisibility(View.VISIBLE);
        mSetupOverlay.bringToFront();
        populateSetupOverlay();
    }

    private void updateSetupStepper(boolean permOk, boolean mandatoryOk, ArchiveScan s) {
        if (mSetupStepperRow == null) return;
        mSetupStepperRow.removeAllViews();
        String[] labels = {
            getString(R.string.setup_step1_pill),
            getString(R.string.setup_step2_pill),
            getString(R.string.setup_step3_pill, s.dlcs.size()),
            getString(R.string.setup_step4_pill)
        };
        boolean[] done = {
            permOk,
            permOk && mandatoryOk,
            permOk && mandatoryOk && !s.dlcs.isEmpty(),
            permOk && mandatoryOk && mPrefs.getBoolean("setup_completed", false)
        };
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean active = (i == mSetupStep);
            TextView pill = new TextView(this);
            pill.setText((done[i] && !active ? "✓ " : "") + labels[i]);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            pill.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            pill.setPadding(dp(8), dp(6), dp(8), dp(6));
            if (active) {
                pill.setTextColor(Color.WHITE);
                pill.setBackground(makeRounded(COL_ACCENT, dp(8), COL_ACCENT2));
            } else if (done[i]) {
                pill.setTextColor(COL_OK);
                pill.setBackground(makeRounded(Color.argb(120, 24, 52, 32), dp(8), Color.argb(110, 76, 175, 80)));
            } else {
                pill.setTextColor(COL_MUTED);
                pill.setBackground(makeRounded(Color.argb(130, 32, 32, 44), dp(8), COL_BORDER));
            }
            pill.setOnClickListener(v -> {
                if (idx == 0 || (permOk && (idx == 1 || mandatoryOk))) {
                    mSetupStep = idx;
                    populateSetupOverlay();
                } else if (!permOk) {
                    Toast.makeText(this, getString(R.string.setup_toast_step1_first), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, getString(R.string.setup_toast_step2_first), Toast.LENGTH_SHORT).show();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < labels.length - 1) lp.rightMargin = dp(6);
            mSetupStepperRow.addView(pill, lp);
        }
    }

    private void addStepMisplacedCard(List<String> notes, String filterKeyword) {
        if (notes == null || notes.isEmpty()) return;
        List<String> matching = new ArrayList<>();
        for (String n : notes) {
            if (filterKeyword == null || n.toUpperCase().contains(filterKeyword)) {
                matching.add(n);
            }
        }
        if (matching.isEmpty()) return;
        LinearLayout warnCard = makeRowCard();
        warnCard.setBackground(makeRounded(Color.argb(170, 58, 38, 12), dp(10), COL_WARN));
        TextView wt = new TextView(this);
        wt.setText(R.string.misplaced_title);
        wt.setTextColor(COL_WARN);
        wt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        wt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        warnCard.addView(wt);
        int limit = Math.min(8, matching.size());
        for (int i = 0; i < limit; i++) {
            addInfoLine(warnCard, "•", matching.get(i));
        }
        if (matching.size() > limit) {
            addInfoLine(warnCard, "•", getString(R.string.misplaced_more, matching.size() - limit));
        }
        mSetupCardsContainer.addView(warnCard);
    }

    private void populateSetupOverlay() {
        if (mSetupCardsContainer == null) return;
        mSetupCardsContainer.removeAllViews();
        if (mSetupStep < 0) mSetupStep = 0;
        if (mSetupStep > 3) mSetupStep = 3;

        final boolean permOk = hasStoragePermission();
        if (permOk) ensureDrakengardFolders();
        final ArchiveScan s = getScan();
        final boolean isoOk = permOk && s.isoFile != null;
        final boolean updOk = permOk && (s.updatePkg != null || s.hasCachedEboot);
        final boolean mandatoryOk = permOk && isMandatoryReady(s);

        updateSetupStepper(permOk, mandatoryOk, s);

        if (mSetupStep == 0) {
            // STEP 1 of 4: Permission & Directory Layout
            LinearLayout card1 = makeRowCard();
            LinearLayout hdr1 = new LinearLayout(this);
            hdr1.setOrientation(LinearLayout.HORIZONTAL);
            hdr1.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout left1 = new LinearLayout(this);
            left1.setOrientation(LinearLayout.VERTICAL);
            TextView t1 = new TextView(this);
            t1.setText(R.string.setup_s1_title);
            t1.setTextColor(COL_TEXT);
            t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            t1.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            left1.addView(t1);

            TextView s1 = new TextView(this);
            s1.setText(R.string.setup_s1_desc);
            s1.setTextColor(COL_MUTED);
            s1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            s1.setPadding(0, dp(2), 0, dp(6));
            left1.addView(s1);
            hdr1.addView(left1, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            if (!permOk) {
                TextView btnPerm = makeAccentButton(getString(R.string.setup_btn_grant_perm));
                btnPerm.setOnClickListener(v -> requestStoragePermission());
                hdr1.addView(btnPerm);
            }
            card1.addView(hdr1);

            addStatusLine(card1, permOk,
                    getString(R.string.setup_s1_perm_title),
                    permOk ? getString(R.string.setup_s1_perm_ok)
                           : getString(R.string.setup_s1_perm_pending));
            mSetupCardsContainer.addView(card1);

            LinearLayout mapCard = makeRowCard();
            TextView mt = new TextView(this);
            mt.setText(R.string.setup_s1_layout_title);
            mt.setTextColor(COL_TEXT);
            mt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            mt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            mt.setPadding(0, 0, 0, dp(4));
            mapCard.addView(mt);
            addInfoLine(mapCard, getString(R.string.setup_s1_layout_base_k), "/sdcard/Drakengard3/");
            addInfoLine(mapCard, getString(R.string.setup_s1_layout_dlc_k), "/sdcard/Drakengard3/dlc/");
            addInfoLine(mapCard, getString(R.string.setup_s1_layout_mods_k), "/sdcard/Drakengard3/mods/");
            addInfoLine(mapCard, getString(R.string.setup_s1_layout_logs_k), "/sdcard/Drakengard3/logs/");
            mSetupCardsContainer.addView(mapCard);

        } else if (mSetupStep == 1) {
            // STEP 2 of 4: Mandatory Files
            LinearLayout card2 = makeRowCard();
            LinearLayout hdr2 = new LinearLayout(this);
            hdr2.setOrientation(LinearLayout.HORIZONTAL);
            hdr2.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout left2 = new LinearLayout(this);
            left2.setOrientation(LinearLayout.VERTICAL);
            TextView t2 = new TextView(this);
            t2.setText(R.string.setup_s2_title);
            t2.setTextColor(COL_TEXT);
            t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            t2.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            left2.addView(t2);

            TextView s2 = new TextView(this);
            s2.setText(R.string.setup_s2_desc);
            s2.setTextColor(COL_MUTED);
            s2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            s2.setPadding(0, dp(2), 0, dp(6));
            left2.addView(s2);
            hdr2.addView(left2, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView btnImportBase = makeAccentButton(getString(R.string.setup_btn_import_base));
            btnImportBase.setOnClickListener(v -> openFilePicker(REQ_PICK_BASE));
            hdr2.addView(btnImportBase);
            card2.addView(hdr2);

            addStatusLine(card2, isoOk,
                    getString(R.string.setup_s2_iso_title),
                    isoOk ? (s.isoFile.getName() + " (" + formatBytes(s.isoFile.length()) + ")")
                          : getString(R.string.setup_s2_iso_missing));
            addStatusLine(card2, updOk,
                    getString(R.string.setup_s2_upd_title),
                    s.updatePkg != null ? (s.updatePkg.getName() + " (" + formatBytes(s.updatePkg.length()) + ")")
                                        : (s.hasCachedEboot ? getString(R.string.setup_s2_upd_cached)
                                                            : getString(R.string.setup_s2_upd_missing)));
            mSetupCardsContainer.addView(card2);

            addStepMisplacedCard(s.misplacedNotes, "DRAKENGARD3/");

        } else if (mSetupStep == 2) {
            // STEP 3 of 4: Optional Official DLCs
            LinearLayout card3 = makeRowCard();
            LinearLayout dlcHdr = new LinearLayout(this);
            dlcHdr.setOrientation(LinearLayout.HORIZONTAL);
            dlcHdr.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout dlcLeft = new LinearLayout(this);
            dlcLeft.setOrientation(LinearLayout.VERTICAL);
            TextView dt = new TextView(this);
            dt.setText(R.string.setup_s3_title);
            dt.setTextColor(COL_TEXT);
            dt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            dt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            dlcLeft.addView(dt);

            TextView ds = new TextView(this);
            ds.setText(getString(R.string.setup_s3_desc, s.dlcs.size()));
            ds.setTextColor(s.dlcs.isEmpty() ? COL_MUTED : COL_OK);
            ds.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            ds.setPadding(0, dp(2), 0, dp(6));
            dlcLeft.addView(ds);
            dlcHdr.addView(dlcLeft, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView btnDlc = makeAccentButton(getString(R.string.setup_btn_import_dlc));
            btnDlc.setOnClickListener(v -> openFilePicker(REQ_PICK_DLC));
            dlcHdr.addView(btnDlc);
            card3.addView(dlcHdr);

            addInfoLine(card3, getString(R.string.setup_s3_note_label), getString(R.string.setup_s3_note));
            int showCount = Math.min(5, s.dlcs.size());
            for (int i = 0; i < showCount; i++) {
                DlcEntry d = s.dlcs.get(i);
                addStatusLine(card3, true, d.name, formatBytes(d.file.length()) + " · " + d.file.getName());
            }
            if (s.dlcs.size() > showCount) {
                addInfoLine(card3, "+", getString(R.string.setup_s3_more, s.dlcs.size() - showCount));
            }
            mSetupCardsContainer.addView(card3);

            addStepMisplacedCard(s.misplacedNotes, "/DLC/");

        } else {
            // STEP 4 of 4: Optional Mods & Final Readiness Summary
            LinearLayout card4 = makeRowCard();
            LinearLayout modHdr = new LinearLayout(this);
            modHdr.setOrientation(LinearLayout.HORIZONTAL);
            modHdr.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout modLeft = new LinearLayout(this);
            modLeft.setOrientation(LinearLayout.VERTICAL);
            TextView mt = new TextView(this);
            mt.setText(R.string.setup_s4_title);
            mt.setTextColor(COL_TEXT);
            mt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            mt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            modLeft.addView(mt);

            TextView ms = new TextView(this);
            ms.setText(getString(R.string.setup_s4_desc, s.activeModsCount, s.mods.size()));
            ms.setTextColor(s.mods.isEmpty() ? COL_MUTED : COL_OK);
            ms.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            ms.setPadding(0, dp(2), 0, dp(6));
            modLeft.addView(ms);
            modHdr.addView(modLeft, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView btnMod = makeAccentButton(getString(R.string.setup_btn_import_mod));
            btnMod.setOnClickListener(v -> openFilePicker(REQ_PICK_MOD));
            modHdr.addView(btnMod);
            card4.addView(modHdr);

            int modShow = Math.min(5, s.mods.size());
            if (modShow == 0) {
                addInfoLine(card4, getString(R.string.setup_s4_empty_label), getString(R.string.setup_s4_empty));
            } else {
                for (int i = 0; i < modShow; i++) {
                    ModEntry m = s.mods.get(i);
                    addStatusLine(card4, m.enabled, m.label,
                            getString(m.enabled ? R.string.setup_mod_active_prefix : R.string.setup_mod_disabled_prefix,
                                    m.file.getName()));
                }
                if (s.mods.size() > modShow) {
                    addInfoLine(card4, "+", getString(R.string.setup_s4_more, s.mods.size() - modShow));
                }
            }
            mSetupCardsContainer.addView(card4);

            addStepMisplacedCard(s.misplacedNotes, "/MODS/");

            LinearLayout sumCard = makeRowCard();
            TextView st = new TextView(this);
            st.setText(R.string.setup_summary_title);
            st.setTextColor(COL_TEXT);
            st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            st.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            st.setPadding(0, 0, 0, dp(4));
            sumCard.addView(st);
            addStatusLine(sumCard, permOk, getString(R.string.setup_summary_perm),
                    getString(permOk ? R.string.setup_summary_ok : R.string.setup_summary_pending));
            addStatusLine(sumCard, mandatoryOk, getString(R.string.setup_summary_base),
                    getString(mandatoryOk ? R.string.setup_summary_base_ok : R.string.setup_summary_base_missing));
            addInfoLine(sumCard, getString(R.string.setup_summary_dlc_k), getString(R.string.setup_summary_dlc_v, s.dlcs.size()));
            addInfoLine(sumCard, getString(R.string.setup_summary_mods_k),
                    getString(R.string.setup_summary_mods_v, s.activeModsCount, s.mods.size()));
            mSetupCardsContainer.addView(sumCard);
        }

        if (mSetupBackBtn != null) {
            mSetupBackBtn.setVisibility(mSetupStep > 0 ? View.VISIBLE : View.GONE);
        }

        if (mSetupStatusView != null) {
            if (mSetupStep == 0) {
                mSetupStatusView.setText(permOk ? R.string.setup_status_s1_ok : R.string.setup_status_s1_req);
                mSetupStatusView.setTextColor(permOk ? COL_OK : COL_WARN);
            } else if (mSetupStep == 1) {
                mSetupStatusView.setText(mandatoryOk ? R.string.setup_status_s2_ok : R.string.setup_status_s2_missing);
                mSetupStatusView.setTextColor(mandatoryOk ? COL_OK : COL_WARN);
            } else if (mSetupStep == 2) {
                mSetupStatusView.setText(getString(R.string.setup_status_s3, s.dlcs.size()));
                mSetupStatusView.setTextColor(s.dlcs.isEmpty() ? COL_MUTED : COL_OK);
            } else {
                mSetupStatusView.setText(mandatoryOk
                        ? getString(R.string.setup_status_s4_ok, s.dlcs.size(), s.activeModsCount)
                        : getString(R.string.setup_status_s4_missing));
                mSetupStatusView.setTextColor(mandatoryOk ? COL_OK : COL_WARN);
            }
        }

        if (mSetupFinishBtn != null) {
            boolean stepCanAdvance = (mSetupStep == 0 && permOk)
                    || (mSetupStep == 1 && mandatoryOk)
                    || (mSetupStep == 2)
                    || (mSetupStep == 3 && mandatoryOk);
            if (mSetupStep < 3) {
                mSetupFinishBtn.setText(R.string.setup_btn_next);
            } else {
                mSetupFinishBtn.setText(mSetupManualOpen ? R.string.setup_btn_close : R.string.setup_btn_finish);
            }
            if (stepCanAdvance) {
                mSetupFinishBtn.setTextColor(Color.WHITE);
                mSetupFinishBtn.setBackground(makeRounded(COL_ACCENT, dp(8), COL_ACCENT2));
            } else {
                mSetupFinishBtn.setTextColor(COL_MUTED);
                mSetupFinishBtn.setBackground(makeRounded(Color.argb(130, 55, 55, 68), dp(8), COL_BORDER));
            }
        }
        applyLauncherFont(mSetupOverlay);
    }

    private void handleSetupPrimaryAction() {
        if (mSetupStep == 0) {
            if (!hasStoragePermission()) {
                Toast.makeText(this, getString(R.string.setup_toast_perm_req), Toast.LENGTH_LONG).show();
                requestStoragePermission();
                return;
            }
            ensureDrakengardFolders();
            mSetupStep = 1;
            populateSetupOverlay();
            return;
        }
        if (mSetupStep == 1) {
            mCachedScan = scanArchives();
            ArchiveScan s = mCachedScan;
            if (!isMandatoryReady(s)) {
                if (s.isoFile == null && s.updatePkg == null && !s.hasCachedEboot) {
                    Toast.makeText(this, getString(R.string.setup_toast_both_missing), Toast.LENGTH_LONG).show();
                } else if (s.isoFile == null) {
                    Toast.makeText(this, getString(R.string.setup_toast_iso_missing), Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, getString(R.string.setup_toast_upd_missing), Toast.LENGTH_LONG).show();
                }
                populateSetupOverlay();
                return;
            }
            mSetupStep = 2;
            populateSetupOverlay();
            return;
        }
        if (mSetupStep == 2) {
            mSetupStep = 3;
            populateSetupOverlay();
            return;
        }
        handleSetupFinish();
    }

    private void handleSetupFinish() {
        if (!hasStoragePermission()) {
            mSetupStep = 0;
            Toast.makeText(this, getString(R.string.setup_toast_perm_req), Toast.LENGTH_LONG).show();
            requestStoragePermission();
            populateSetupOverlay();
            return;
        }
        mCachedScan = null;
        mCachedScan = scanArchives();
        ArchiveScan s = mCachedScan;
        if (!isMandatoryReady(s)) {
            mSetupStep = 1;
            Toast.makeText(this, getString(R.string.setup_toast_mandatory_missing), Toast.LENGTH_LONG).show();
            populateSetupOverlay();
            return;
        }
        mPrefs.edit().putBoolean("setup_completed", true).apply();
        mSetupManualOpen = false;
        if (mSetupOverlay != null) mSetupOverlay.setVisibility(View.GONE);
        refreshStatusChips();
        selectTab(mActiveTab);
    }

    private TextView makeStatusChip(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tv.setTextColor(COL_MUTED);
        tv.setPadding(0, dp(2), 0, dp(2));
        return tv;
    }

    private void refreshStatusChips() {
        if (mStatusChipGame == null) return;
        if (!hasStoragePermission()) {
            mStatusChipGame.setText(R.string.chip_perm_req);
            mStatusChipGame.setTextColor(COL_WARN);
            return;
        }
        ArchiveScan s = getScan();
        boolean readyDirect = (s.isoFile != null) && (s.updatePkg != null || s.hasCachedEboot);
        if (readyDirect) {
            mStatusChipGame.setText(getString(R.string.chip_ready_direct, s.dlcs.size()));
            mStatusChipGame.setTextColor(COL_OK);
        } else if (s.hasLegacyUnpacked) {
            mStatusChipGame.setText(R.string.chip_ready_legacy);
            mStatusChipGame.setTextColor(COL_OK);
        } else {
            mStatusChipGame.setText(R.string.chip_missing_base);
            mStatusChipGame.setTextColor(COL_WARN);
        }
    }

    private void selectTab(int idx) {
        mActiveTab = idx;
        for (int i = 0; i < mNavButtons.length; i++) {
            boolean active = (i == idx);
            mNavButtons[i].setTextColor(active ? Color.WHITE : COL_MUTED);
            mNavButtons[i].setBackground(active
                    ? makeRounded(Color.argb(180, 198, 40, 48), dp(8), Color.TRANSPARENT)
                    : makeRounded(Color.TRANSPARENT, dp(8), Color.TRANSPARENT));
        }
        mContentContainer.removeAllViews();
        switch (idx) {
            case 0: buildHomeTab(); break;
            case 1: buildGraphicsTab(); break;
            case 2: buildSystemTab(); break;
            case 3: buildModsTab(); break;
            case 4: buildFilesTab(); break;
            case 5: buildCheatsTab(); break;
            case 6: buildDriversTab(); break;
            case 7: buildInfoTab(); break;
        }
        applyLauncherFont(mContentContainer);
    }

    private String getAppVersion() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pi != null && pi.versionName != null && !pi.versionName.isEmpty()) {
                return pi.versionName;
            }
        } catch (Exception ignored) {}
        return "0.6.0";
    }

    // ==================== TAB 0: HOME ====================
    private void buildHomeTab() {
        // 1. Hero card
        LinearLayout hero = makeRowCard();
        TextView ht = new TextView(this);
        ht.setText(R.string.home_title);
        ht.setTextColor(COL_TEXT);
        ht.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        ht.setTypeface(Typeface.SERIF, Typeface.BOLD);
        hero.addView(ht);

        TextView hs = new TextView(this);
        hs.setText(R.string.home_subtitle);
        hs.setTextColor(COL_MUTED);
        hs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hs.setPadding(0, dp(2), 0, dp(10));
        hero.addView(hs);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);

        TextView btnStart = makeAccentButton(getString(R.string.home_btn_launch));
        ((LinearLayout.LayoutParams) btnStart.getLayoutParams()).rightMargin = dp(8);
        btnStart.setOnClickListener(v -> launchGame());
        actions.addView(btnStart);

        TextView btnGfx = makeActionButton(getString(R.string.tab_graphics));
        btnGfx.setPadding(dp(11), dp(8), dp(11), dp(8));
        ((LinearLayout.LayoutParams) btnGfx.getLayoutParams()).rightMargin = dp(6);
        btnGfx.setOnClickListener(v -> selectTab(1));
        actions.addView(btnGfx);

        TextView btnMods = makeActionButton(getString(R.string.tab_mods));
        btnMods.setPadding(dp(11), dp(8), dp(11), dp(8));
        ((LinearLayout.LayoutParams) btnMods.getLayoutParams()).rightMargin = dp(6);
        btnMods.setOnClickListener(v -> selectTab(3));
        actions.addView(btnMods);

        TextView btnFiles = makeActionButton(getString(R.string.tab_files));
        btnFiles.setPadding(dp(11), dp(8), dp(11), dp(8));
        btnFiles.setOnClickListener(v -> selectTab(4));
        actions.addView(btnFiles);

        hero.addView(actions);
        mContentContainer.addView(hero);

        // 2. Quick Graphics Preset card
        addGraphicsPresetCard(true);

        // 3. System Status summary card
        LinearLayout statusCard = makeRowCard();
        TextView stHdr = new TextView(this);
        stHdr.setText(R.string.home_sys_status_title);
        stHdr.setTextColor(COL_TEXT);
        stHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        stHdr.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        stHdr.setPadding(0, 0, 0, dp(4));
        statusCard.addView(stHdr);

        if (!hasStoragePermission()) {
            addStatusLine(statusCard, false, getString(R.string.home_perm_title),
                    getString(R.string.home_perm_desc));
            TextView btnPerm = makeActionButton(getString(R.string.btn_request_perm));
            ((LinearLayout.LayoutParams) btnPerm.getLayoutParams()).topMargin = dp(6);
            btnPerm.setOnClickListener(v -> requestStoragePermission());
            statusCard.addView(btnPerm);
        } else {
            ArchiveScan s = getScan();
            boolean readyDirect = (s.isoFile != null) && (s.updatePkg != null || s.hasCachedEboot);
            boolean gameOk = readyDirect || s.hasLegacyUnpacked;
            String gameDetail = readyDirect
                    ? getString(R.string.home_game_detail_direct, s.dlcs.size())
                    : (s.hasLegacyUnpacked ? getString(R.string.home_game_detail_legacy, s.dlcs.size())
                                           : getString(R.string.home_game_detail_missing));
            addStatusLine(statusCard, gameOk, getString(R.string.home_base_dlc_title), gameDetail);

            String modDetail = s.mods.isEmpty()
                    ? getString(R.string.home_mods_none)
                    : (s.activeModsCount > 0
                        ? (getString(R.string.home_mods_active, s.activeModsCount, s.mods.size())
                            + (s.activeSpanishCount > 0 ? getString(R.string.home_mods_es_tag) : "")
                            + (s.hasUndub ? getString(R.string.home_mods_undub_tag) : ""))
                        : getString(R.string.home_mods_paused, s.mods.size()));
            if (s.mods.isEmpty() && s.hasUndub) {
                modDetail = "JP DLC Undub";
            }
            addStatusLine(statusCard, s.activeModsCount > 0 || s.hasUndub, getString(R.string.home_mods_title), modDetail);

            File sc = new File(mBaseDir, "cache/spirv");
            int spvCount = (sc.isDirectory() && sc.list() != null) ? sc.list().length : 0;
            File vkCache = new File(mBaseDir, "cache/vk_pipeline.bin");
            String cacheDetail = vkCache.isFile()
                    ? getString(R.string.home_cache_ready, spvCount, formatBytes(vkCache.length()))
                    : getString(R.string.home_cache_pending, spvCount);
            addStatusLine(statusCard, spvCount > 0 || vkCache.isFile(), getString(R.string.home_cache_title), cacheDetail);

            String curPreset = detectGraphicsPreset();
            String scale = normalizeScale(mIni.get("RSX_SCALE", "1"));
            String fpsRaw = mIni.get("DOD3_FPS", "");
            String fpsLbl = fpsRaw.isEmpty() ? "30 FPS"
                    : (fpsRaw.equalsIgnoreCase("adaptive") ? getString(R.string.home_fps_adaptive)
                    : (fpsRaw.equalsIgnoreCase("uncapped") ? getString(R.string.home_fps_uncapped) : fpsRaw + " FPS"));
            String aaLbl = mIni.get("RSX_AA", "").equalsIgnoreCase("fxaa") ? "FXAA" : getString(R.string.home_aa_none);
            String aniso = mIni.get("RSX_ANISO", "4");
            addStatusLine(statusCard, true,
                    getString(R.string.home_profile_title, presetLabel(curPreset)),
                    getString(R.string.home_profile_detail, scale, fpsLbl, aaLbl, aniso));
        }
        mContentContainer.addView(statusCard);
    }

    // ==================== QUICK GRAPHICS PRESETS ====================
    private String normalizeScale(String v) {
        if (v == null || v.isEmpty()) return "1";
        if (v.equals("1.0") || v.equals("1.00")) return "1";
        return v;
    }

    private String detectGraphicsPreset() {
        String scale      = normalizeScale(mIni.get("RSX_SCALE", "1"));
        String fps        = mIni.get("DOD3_FPS", "");
        String vsync      = mIni.getBool("RSX_VSYNC", true) ? "1" : "0";
        String aa         = mIni.get("RSX_AA", "").toLowerCase();
        String aniso      = mIni.get("RSX_ANISO", "4");
        String shadows    = mIni.get("DOD3_SHADOWS", "").toLowerCase();
        String drawDist   = mIni.get("DOD3_DRAW_DISTANCE", "");
        String treeLod    = mIni.get("DOD3_TREE_LOD", "");
        String particles  = mIni.get("DOD3_PARTICLES", "").toLowerCase();
        boolean postfx    = mIni.getBool("DOD3_POSTFX", true);
        boolean dof       = mIni.getBool("DOD3_DOF", true);
        boolean blur       = mIni.getBool("DOD3_MOTION_BLUR", true);
        boolean distortion = mIni.getBool("DOD3_DISTORTION", true);
        boolean lowQuality = mIni.getBool("DOD3_LOW_QUALITY", false);
        boolean lowRam     = mIni.getBool("DOD3_LOW_RAM", false);
        String fsr         = mIni.get("RSX_FSR", "").toLowerCase();
        String texQuality  = mIni.get("DOD3_TEX_QUALITY", "").toLowerCase();

        for (GfxPreset p : GFX_PRESETS) {
            if (p.scale.equals(scale)
                    && p.fps.equalsIgnoreCase(fps)
                    && p.vsync.equals(vsync)
                    && p.aa.equals(aa)
                    && p.aniso.equals(aniso)
                    && p.shadows.equals(shadows)
                    && p.drawDist.equals(drawDist)
                    && p.treeLod.equals(treeLod)
                    && p.particles.equals(particles)
                    && p.postfx == postfx
                    && p.dof == dof
                    && p.motionBlur == blur
                    && p.distortion == distortion
                    && p.lowQuality == lowQuality
                    && p.lowRam == lowRam
                    && p.fsr.equals(fsr)
                    && p.texQuality.equals(texQuality)) {
                return p.id;
            }
        }
        return "custom";
    }

    private boolean isLowEndHardware() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                if (mi.totalMem > 0 && mi.totalMem <= 6800000000L) return true;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Build.SOC_MODEL != null) {
                String soc = Build.SOC_MODEL.toUpperCase(java.util.Locale.ROOT);
                if (soc.startsWith("MT6789") || soc.startsWith("MT6781")
                        || soc.startsWith("MT6769") || soc.startsWith("MT6768")
                        || soc.startsWith("SM6115") || soc.startsWith("SM6225")
                        || soc.startsWith("SM6375")) {
                    return true;
                }
            }
            String hw = Build.HARDWARE != null ? Build.HARDWARE.toLowerCase(java.util.Locale.ROOT) : "";
            if (hw.contains("mt6789") || hw.contains("mt6781") || hw.contains("mt6768") || hw.contains("mt6769")) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private String presetLabel(String id) {
        for (GfxPreset p : GFX_PRESETS) {
            if (p.id.equals(id)) return getString(p.labelRes);
        }
        return getString(R.string.preset_custom_label);
    }

    private String presetDescription(String id) {
        for (GfxPreset p : GFX_PRESETS) {
            if (p.id.equals(id)) return getString(p.descRes);
        }
        return getString(R.string.preset_custom_desc);
    }

    private void applyGraphicsPreset(String id, boolean fromHome) {
        if ("custom".equals(id)) {
            if (fromHome) selectTab(1);
            else refreshPresetBanner();
            return;
        }
        GfxPreset target = null;
        for (GfxPreset p : GFX_PRESETS) {
            if (p.id.equals(id)) { target = p; break; }
        }
        if (target == null) return;

        mIni.setInMemory("RSX_SCALE", target.scale);
        mIni.setInMemory("DOD3_FPS", target.fps);
        mIni.setInMemory("RSX_VSYNC", target.vsync);
        mIni.setInMemory("RSX_AA", target.aa);
        mIni.setInMemory("RSX_ANISO", target.aniso);
        mIni.setInMemory("DOD3_SHADOWS", target.shadows);
        mIni.setInMemory("DOD3_DRAW_DISTANCE", target.drawDist);
        mIni.setInMemory("DOD3_TREE_LOD", target.treeLod);
        mIni.setInMemory("DOD3_PARTICLES", target.particles);
        mIni.setInMemory("DOD3_POSTFX", target.postfx ? "" : "0");
        mIni.setInMemory("DOD3_POSTFX_QUALITY",
                (target.postfx && ("high".equals(target.id) || "ultra".equals(target.id))) ? "high" : "");
        mIni.setInMemory("DOD3_DOF", target.dof ? "" : "0");
        mIni.setInMemory("DOD3_MOTION_BLUR", target.motionBlur ? "" : "0");
        mIni.setInMemory("DOD3_DISTORTION", target.distortion ? "" : "0");
        mIni.setInMemory("DOD3_LOW_QUALITY", target.lowQuality ? "1" : "");
        mIni.setInMemory("DOD3_LOW_RAM", target.lowRam ? "1" : "");
        mIni.setInMemory("DOD3_SCREEN_BLOOD", target.lowRam ? "0" : "");
        if (target.lowRam) mIni.setInMemory("RSX_ASYNC_SHADERS", "");
        mIni.setInMemory("RSX_FSR", target.fsr);
        mIni.setInMemory("RSX_FSR_SHARP", target.fsrSharp);
        mIni.setInMemory("DOD3_TEX_QUALITY", target.texQuality);
        mIni.setInMemory("RSX_SKIP_OCCLUSION", "1");
        mIni.save();

        selectTab(mActiveTab);
    }

    private void refreshPresetBanner() {
        String activeId = detectGraphicsPreset();
        for (Map.Entry<String, TextView> e : mPresetButtons.entrySet()) {
            stylePill(e.getValue(), e.getKey().equals(activeId));
        }
        if (mPresetDescView != null) {
            String d = presetDescription(activeId);
            if (isLowEndHardware() && !"low_ram_6gb".equals(activeId)) {
                d += getString(R.string.preset_6gb_hint);
            }
            mPresetDescView.setText(d);
        }
    }

    private void addGraphicsPresetCard(final boolean fromHome) {
        LinearLayout card = makeRowCard();
        TextView tv = new TextView(this);
        tv.setText(R.string.preset_card_title);
        tv.setTextColor(COL_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        card.addView(tv);

        TextView desc = new TextView(this);
        String activeId = detectGraphicsPreset();
        String dText = presetDescription(activeId);
        if (isLowEndHardware() && !"low_ram_6gb".equals(activeId)) {
            dText += getString(R.string.preset_6gb_hint);
        }
        desc.setText(dText);
        desc.setTextColor(COL_MUTED);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        desc.setPadding(0, dp(2), 0, dp(8));
        card.addView(desc);
        mPresetDescView = desc;

        mPresetButtons.clear();
        String[][] rows = {
            { "recommended", getString(R.string.preset_recommended_label),
              "low_ram_6gb", getString(R.string.preset_6gb_label),
              "low", getString(R.string.preset_low_label),
              "medium", getString(R.string.preset_medium_label) },
            { "high", getString(R.string.preset_high_label),
              "ultra", getString(R.string.preset_ultra_label),
              "custom", getString(R.string.preset_custom_label) }
        };
        for (int r = 0; r < rows.length; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            if (r == 0) {
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(6);
                row.setLayoutParams(rlp);
            }
            int cols = rows[r].length / 2;
            for (int c = 0; c < cols; c++) {
                final String id = rows[r][c * 2];
                final String lbl = rows[r][c * 2 + 1];
                TextView p = new TextView(this);
                configureTogglePill(p, lbl, id.equals(activeId));
                p.setPadding(dp(5), dp(6), dp(5), dp(6));
                p.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                p.setSingleLine(true);
                p.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (c < cols - 1) plp.rightMargin = dp(6);
                p.setOnClickListener(v -> applyGraphicsPreset(id, fromHome));
                row.addView(p, plp);
                mPresetButtons.put(id, p);
            }
            card.addView(row);
        }
        mContentContainer.addView(card);
    }

    // ==================== TAB 1: GRAPHICS ====================
    private void buildGraphicsTab() {
        addSectionHeader(getString(R.string.gfx_sec_title), getString(R.string.gfx_sec_sub));
        addGraphicsPresetCard(false);

        addChoiceRow(getString(R.string.gfx_res_title), getString(R.string.gfx_res_desc),
                new String[] { "0.5x (360p)", "0.67x (480p)", "0.75x (540p)", "1.0x (720p)", "1.25x (900p)", "1.5x (1080p)" },
                new String[] { "0.5", "0.67", "0.75", "1", "1.25", "1.5" },
                normalizeScale(mIni.get("RSX_SCALE", "1")),
                val -> { mIni.set("RSX_SCALE", val); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_fps_title), getString(R.string.gfx_fps_desc),
                new String[] { "30 FPS", "40 FPS", "45 FPS", "60 FPS", "90 FPS", "120 FPS", getString(R.string.home_fps_adaptive), getString(R.string.home_fps_uncapped) },
                new String[] { "", "40", "45", "60", "90", "120", "adaptive", "uncapped" },
                mIni.get("DOD3_FPS", ""),
                val -> { mIni.set("DOD3_FPS", val); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_aspect_title), getString(R.string.gfx_aspect_desc),
                new String[] { "16:9", "16:10", getString(R.string.opt_auto), "20:9", "21:9" },
                new String[] { "", "16:10", "auto", "20:9", "21:9" },
                mIni.get("DOD3_ASPECT", ""),
                val -> mIni.set("DOD3_ASPECT", val));

        addSwitchRow(getString(R.string.gfx_vsync_title), getString(R.string.gfx_vsync_desc),
                mIni.getBool("RSX_VSYNC", true),
                on -> { mIni.set("RSX_VSYNC", on ? "1" : "0"); refreshPresetBanner(); });

        addSwitchRow(getString(R.string.gfx_pace_title), getString(R.string.gfx_pace_desc),
                mIni.getBool("RSX_PRESENT_PACE", false),
                on -> mIni.set("RSX_PRESENT_PACE", on ? "1" : "0"));

        addChoiceRow(getString(R.string.gfx_aa_title), getString(R.string.gfx_aa_desc),
                new String[] { getString(R.string.opt_off), "FXAA" },
                new String[] { "", "fxaa" },
                mIni.get("RSX_AA", ""),
                val -> { mIni.set("RSX_AA", val); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_fsr_title), getString(R.string.gfx_fsr_desc),
                new String[] { getString(R.string.opt_off), getString(R.string.gfx_fsr_on), getString(R.string.gfx_fsr_rcas) },
                new String[] { "", "1", "2" },
                mIni.get("RSX_FSR", "").toLowerCase(),
                val -> { mIni.set("RSX_FSR", val); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_fsr_sharp_title), getString(R.string.gfx_fsr_sharp_desc),
                new String[] { getString(R.string.gfx_fsr_sharp_soft), getString(R.string.gfx_fsr_sharp_med), getString(R.string.gfx_fsr_sharp_high), getString(R.string.gfx_fsr_sharp_max) },
                new String[] { "0.3", "0.5", "0.7", "0.9" },
                mIni.get("RSX_FSR_SHARP", "0.7"),
                val -> mIni.set("RSX_FSR_SHARP", val));

        addChoiceRow(getString(R.string.gfx_af_title), getString(R.string.gfx_af_desc),
                new String[] { "1x", "2x", "4x", "8x", "16x" },
                new String[] { "1", "2", "4", "8", "16" },
                mIni.get("RSX_ANISO", "4"),
                val -> { mIni.set("RSX_ANISO", val); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_fov_title), getString(R.string.gfx_fov_desc),
                new String[] { getString(R.string.opt_original), "+5°", "+10°", "+15°", "+20°", "+25°", "+30°" },
                new String[] { "", "5", "10", "15", "20", "25", "30" },
                mIni.get("DOD3_FOV", ""),
                val -> mIni.set("DOD3_FOV", val));

        addChoiceRow(getString(R.string.gfx_shadows_title), getString(R.string.gfx_shadows_desc),
                new String[] {
                    getString(R.string.opt_off),
                    getString(R.string.opt_low),
                    getString(R.string.opt_original),
                    getString(R.string.opt_high),
                    getString(R.string.opt_ultra)
                },
                new String[] { "off", "low", "", "high", "ultra" },
                mIni.get("DOD3_SHADOWS", ""),
                val -> { mIni.set("DOD3_SHADOWS", val); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_draw_title), getString(R.string.gfx_draw_desc),
                new String[] { "0.5x", "0.7x", getString(R.string.opt_original), "2x", "3x", "5x", "10x" },
                new String[] { "0.5", "0.7", "", "2", "3", "5", "10" },
                mIni.get("DOD3_DRAW_DISTANCE", ""),
                val -> { mIni.set("DOD3_DRAW_DISTANCE", val); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_tree_title), getString(R.string.gfx_tree_desc),
                new String[] { "0.4x", "0.6x", getString(R.string.opt_original), "2x", "3x", "5x", "10x" },
                new String[] { "0.4", "0.6", "", "2", "3", "5", "10" },
                mIni.get("DOD3_TREE_LOD", ""),
                val -> { mIni.set("DOD3_TREE_LOD", val); refreshPresetBanner(); });

        addSwitchRow(getString(R.string.gfx_postfx_title), getString(R.string.gfx_postfx_desc),
                mIni.getBool("DOD3_POSTFX", true),
                on -> { mIni.set("DOD3_POSTFX", on ? "" : "0"); refreshPresetBanner(); });

        String pqVal = mIni.get("DOD3_POSTFX_QUALITY", "");
        String curPq = "high".equalsIgnoreCase(pqVal) ? "high" : "original";
        addChoiceRow(getString(R.string.gfx_postfx_quality_title), getString(R.string.gfx_postfx_quality_desc),
                new String[] { getString(R.string.opt_original), getString(R.string.gfx_postfx_quality_high) },
                new String[] { "original", "high" },
                curPq,
                val -> { mIni.set("DOD3_POSTFX_QUALITY", val); refreshPresetBanner(); });

        addSwitchRow(getString(R.string.gfx_dof_title), getString(R.string.gfx_dof_desc),
                mIni.getBool("DOD3_DOF", true),
                on -> { mIni.set("DOD3_DOF", on ? "" : "0"); refreshPresetBanner(); });

        addSwitchRow(getString(R.string.gfx_mblur_title), getString(R.string.gfx_mblur_desc),
                mIni.getBool("DOD3_MOTION_BLUR", true),
                on -> { mIni.set("DOD3_MOTION_BLUR", on ? "" : "0"); refreshPresetBanner(); });

        addSwitchRow(getString(R.string.gfx_low_latency_title), getString(R.string.gfx_low_latency_desc),
                mIni.getBool("DOD3_LOW_LATENCY", false),
                on -> { mIni.set("DOD3_LOW_LATENCY", on ? "1" : ""); refreshPresetBanner(); });

        addSwitchRow(getString(R.string.gfx_distort_title), getString(R.string.gfx_distort_desc),
                mIni.getBool("DOD3_DISTORTION", true),
                on -> { mIni.set("DOD3_DISTORTION", on ? "" : "0"); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_particles_title), getString(R.string.gfx_particles_desc),
                new String[] { getString(R.string.opt_low), getString(R.string.opt_medium), getString(R.string.opt_original) },
                new String[] { "low", "medium", "" },
                mIni.get("DOD3_PARTICLES", "").toLowerCase(),
                val -> { mIni.set("DOD3_PARTICLES", val); refreshPresetBanner(); });

        addSwitchRow(getString(R.string.gfx_low_qual_title), getString(R.string.gfx_low_qual_desc),
                mIni.getBool("DOD3_LOW_QUALITY", false),
                on -> { mIni.set("DOD3_LOW_QUALITY", on ? "1" : ""); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_tex_qual_title), getString(R.string.gfx_tex_qual_desc),
                new String[] { getString(R.string.opt_original), getString(R.string.gfx_tex_qual_med), getString(R.string.gfx_tex_qual_low) },
                new String[] { "", "medium", "low" },
                mIni.get("DOD3_TEX_QUALITY", "").toLowerCase(),
                val -> { mIni.set("DOD3_TEX_QUALITY", val); refreshPresetBanner(); });

        addSwitchRow(getString(R.string.gfx_low_ram_title), getString(R.string.gfx_low_ram_desc),
                mIni.getBool("DOD3_LOW_RAM", false),
                on -> { mIni.set("DOD3_LOW_RAM", on ? "1" : ""); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_blood_title), getString(R.string.gfx_blood_desc),
                new String[] { getString(R.string.opt_original), getString(R.string.gfx_blood_border), getString(R.string.opt_off) },
                new String[] { "", "border", "0" },
                mIni.get("DOD3_SCREEN_BLOOD", ""),
                val -> mIni.set("DOD3_SCREEN_BLOOD", val));

        addSectionHeader(getString(R.string.perf_sec_title), getString(R.string.perf_sec_sub));

        addSwitchRow(getString(R.string.perf_show_title),
                getString(R.string.perf_show_desc),
                mPrefs.getBoolean("fps_hud", true),
                on -> mPrefs.edit().putBoolean("fps_hud", on).apply());

        addChoiceRow(getString(R.string.perf_style_title), getString(R.string.perf_style_desc),
                new String[] {
                    getString(R.string.perf_style_fps),
                    getString(R.string.perf_style_std),
                    getString(R.string.perf_style_det)
                },
                new String[] { "0", "1", "2" },
                String.valueOf(Math.max(0, Math.min(2, mPrefs.getInt("perf_style", Dod3Activity.PERF_STYLE_BAR)))),
                val -> mPrefs.edit().putInt("perf_style", Integer.parseInt(val)).apply());

        addChoiceRow(getString(R.string.perf_pos_title), getString(R.string.perf_pos_desc),
                new String[] {
                    getString(R.string.perf_pos_left),
                    getString(R.string.perf_pos_center),
                    getString(R.string.perf_pos_right)
                },
                new String[] { "0", "1", "2" },
                String.valueOf(Math.max(0, Math.min(2, mPrefs.getInt("perf_pos", Dod3Activity.PERF_POS_LEFT)))),
                val -> mPrefs.edit().putInt("perf_pos", Integer.parseInt(val)).apply());

        addChoiceRow(getString(R.string.perf_size_title), getString(R.string.perf_size_desc),
                new String[] {
                    getString(R.string.perf_size_small),
                    getString(R.string.perf_size_normal),
                    getString(R.string.perf_size_large)
                },
                new String[] { "0", "1", "2" },
                String.valueOf(Math.max(0, Math.min(2, mPrefs.getInt("perf_size", 1)))),
                val -> mPrefs.edit().putInt("perf_size", Integer.parseInt(val)).apply());

        int curPerfBg = Math.max(0, Math.min(100, mPrefs.getInt("perf_bg_opacity", 65)));
        LinearLayout perfOpCard = makeRowCard();
        TextView perfOpLbl = new TextView(this);
        perfOpLbl.setText(getString(R.string.perf_bg_opacity, curPerfBg));
        perfOpLbl.setTextColor(COL_TEXT);
        perfOpLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        perfOpLbl.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        perfOpCard.addView(perfOpLbl);

        SeekBar perfOpBar = new SeekBar(this);
        perfOpBar.setMax(100);
        perfOpBar.setProgress(curPerfBg);
        styleMaterialSeekBar(perfOpBar);
        perfOpBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                int v = Math.max(0, Math.min(100, Math.round(p / 5f) * 5));
                perfOpLbl.setText(getString(R.string.perf_bg_opacity, v));
                mPrefs.edit().putInt("perf_bg_opacity", v).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        perfOpCard.addView(perfOpBar);
        mContentContainer.addView(perfOpCard);

        LinearLayout metricsCard = makeRowCard();
        TextView metricsTitle = new TextView(this);
        metricsTitle.setText(R.string.perf_metrics_title);
        metricsTitle.setTextColor(COL_TEXT);
        metricsTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        metricsTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        metricsCard.addView(metricsTitle);

        TextView metricsDesc = new TextView(this);
        metricsDesc.setText(R.string.perf_metrics_desc);
        metricsDesc.setTextColor(COL_MUTED);
        metricsDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        metricsDesc.setPadding(0, dp(1), 0, dp(6));
        metricsCard.addView(metricsDesc);

        LinearLayout metricsRow = new LinearLayout(this);
        metricsRow.setOrientation(LinearLayout.HORIZONTAL);
        metricsRow.addView(makePerfMetricCheck("ms",   "perf_show_frametime"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        metricsRow.addView(makePerfMetricCheck("CPU",  "perf_show_cpu"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        metricsRow.addView(makePerfMetricCheck("GPU",  "perf_show_gpu"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        metricsRow.addView(makePerfMetricCheck("RAM",  "perf_show_ram"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        metricsRow.addView(makePerfMetricCheck("Temp", "perf_show_temp"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        metricsCard.addView(metricsRow);
        mContentContainer.addView(metricsCard);
    }

    private CheckBox makePerfMetricCheck(String label, final String prefKey) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setTextColor(COL_TEXT);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        cb.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        if (Build.VERSION.SDK_INT >= 21) {
            cb.setButtonTintList(ColorStateList.valueOf(COL_ACCENT2));
        }
        cb.setChecked(mPrefs.getBoolean(prefKey, true));
        cb.setOnCheckedChangeListener((b, c) -> mPrefs.edit().putBoolean(prefKey, c).apply());
        return cb;
    }

    // ==================== TAB 2: SYSTEM & CONTROLS ====================
    private String detectConnectedPadFamily() {
        return GamepadUtils.detectConnectedPadFamily();
    }

    private List<String> listConnectedControllers() {
        return GamepadUtils.listConnectedControllers(this);
    }

    private String resolveControllerPreviewStyle() {
        String tpl = mPrefs.getString("pad_template", "actions");
        if (tpl.equals("actions") || tpl.equals("ps3") || tpl.equals("ps4") || tpl.equals("ps5")
                || tpl.equals("xbox") || tpl.equals("switch")) {
            return tpl;
        }
        String prompts = mIni.get("DOD3_PROMPTS", "").trim().toLowerCase();
        if (prompts.equals("actions") || prompts.equals("ps3") || prompts.equals("ps4")
                || prompts.equals("ps5") || prompts.equals("xbox") || prompts.equals("switch")) {
            return prompts;
        }
        return detectConnectedPadFamily();
    }

    private void updateControllerPreview() {
        if (mCtrlPreview == null) return;
        String style = resolveControllerPreviewStyle();
        mCtrlPreview.setStyle(style);
        if (mCtrlPreviewTitle != null) {
            mCtrlPreviewTitle.setText(getString(R.string.sys_preview_title,
                    ControllerPreviewView.friendlyStyleName(this, style)));
        }
    }

    private void buildSystemTab() {
        addSectionHeader(getString(R.string.sys_sec_title), getString(R.string.sys_sec_sub));

        addChoiceRow(getString(R.string.sys_app_lang_title), getString(R.string.sys_app_lang_desc),
                new String[] {
                    getString(R.string.sys_app_lang_auto),
                    getString(R.string.sys_app_lang_en),
                    getString(R.string.sys_app_lang_es)
                },
                new String[] { LocaleHelper.LANG_AUTO, LocaleHelper.LANG_EN, LocaleHelper.LANG_ES },
                LocaleHelper.getSavedLanguage(this),
                val -> {
                    if (!val.equals(LocaleHelper.getSavedLanguage(this))) {
                        LocaleHelper.setSavedLanguage(this, val);
                        recreate();
                    }
                });

        // Connected hardware controllers card
        LinearLayout hwCard = makeRowCard();
        TextView hwTitle = new TextView(this);
        hwTitle.setText(R.string.sys_hw_title);
        hwTitle.setTextColor(COL_TEXT);
        hwTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hwTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        hwTitle.setPadding(0, 0, 0, dp(4));
        hwCard.addView(hwTitle);

        List<String> pads = listConnectedControllers();
        if (pads.isEmpty()) {
            addStatusLine(hwCard, false, getString(R.string.sys_hw_none_title),
                    getString(R.string.sys_hw_none_desc));
        } else {
            for (String p : pads) {
                addStatusLine(hwCard, true, getString(R.string.sys_hw_detected), p);
            }
        }
        mContentContainer.addView(hwCard);

        addChoiceRow(getString(R.string.sys_prompts_title), getString(R.string.sys_prompts_desc),
                new String[] { getString(R.string.opt_auto), getString(R.string.opt_action_icons), "PS3", "PS4", "PS5", "Xbox", "Switch" },
                new String[] { "", "actions", "ps3", "ps4", "ps5", "xbox", "switch" },
                mIni.get("DOD3_PROMPTS", ""),
                val -> { mIni.set("DOD3_PROMPTS", val); updateControllerPreview(); });

        addChoiceRow(getString(R.string.sys_pad_tpl_title), getString(R.string.sys_pad_tpl_desc),
                new String[] { getString(R.string.opt_action_icons), getString(R.string.sys_pad_tpl_match), "PS3", "PS4", "PS5", "Xbox", "Switch" },
                new String[] { "actions", "auto", "ps3", "ps4", "ps5", "xbox", "switch" },
                mPrefs.getString("pad_template", "actions"),
                val -> { mPrefs.edit().putString("pad_template", val).apply(); updateControllerPreview(); });

        // Visual controller template & button mapping preview card
        LinearLayout prevCard = makeRowCard();
        String initialStyle = resolveControllerPreviewStyle();
        mCtrlPreviewTitle = new TextView(this);
        mCtrlPreviewTitle.setText(getString(R.string.sys_preview_title,
                ControllerPreviewView.friendlyStyleName(this, initialStyle)));
        mCtrlPreviewTitle.setTextColor(COL_TEXT);
        mCtrlPreviewTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        mCtrlPreviewTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        mCtrlPreviewTitle.setPadding(0, 0, 0, dp(6));
        prevCard.addView(mCtrlPreviewTitle);

        mCtrlPreview = new ControllerPreviewView(this);
        mCtrlPreview.setStyle(initialStyle);
        prevCard.addView(mCtrlPreview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(180)));
        mContentContainer.addView(prevCard);

        addSwitchRow(getString(R.string.sys_pad_vis_title), getString(R.string.sys_pad_vis_desc),
                mPrefs.getBoolean("pad_visible", true),
                on -> mPrefs.edit().putBoolean("pad_visible", on).apply());

        int curAlpha = mPrefs.getInt("pad_opacity", 75);
        LinearLayout opRow = makeRowCard();
        TextView opLbl = new TextView(this);
        opLbl.setText(getString(R.string.sys_pad_opacity, curAlpha));
        opLbl.setTextColor(COL_TEXT);
        opLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        opLbl.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        opRow.addView(opLbl);

        SeekBar sb = new SeekBar(this);
        sb.setMax(70); // 30..100
        sb.setProgress(Math.max(0, Math.min(70, curAlpha - 30)));
        styleMaterialSeekBar(sb);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                int v = p + 30;
                opLbl.setText(getString(R.string.sys_pad_opacity, v));
                mPrefs.edit().putInt("pad_opacity", v).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        opRow.addView(sb);
        mContentContainer.addView(opRow);

        LinearLayout customizeCard = makeRowCard();
        TextView custTitle = new TextView(this);
        custTitle.setText(R.string.sys_pad_customize_title);
        custTitle.setTextColor(COL_TEXT);
        custTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        custTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        customizeCard.addView(custTitle);

        TextView custDesc = new TextView(this);
        custDesc.setText(R.string.sys_pad_customize_desc);
        custDesc.setTextColor(COL_MUTED);
        custDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        custDesc.setPadding(0, dp(2), 0, dp(8));
        customizeCard.addView(custDesc);

        TextView btnCustomize = makeActionButton(getString(R.string.sys_pad_customize_btn));
        btnCustomize.setOnClickListener(v -> {
            Intent ed = new Intent(this, PadLayoutEditorActivity.class);
            ed.putExtra("pad_template", mPrefs.getString("pad_template", "actions"));
            ed.putExtra("pad_opacity", mPrefs.getInt("pad_opacity", 75));
            startActivity(ed);
        });
        customizeCard.addView(btnCustomize);
        mContentContainer.addView(customizeCard);

        addChoiceRow(getString(R.string.sys_cam_title), getString(R.string.sys_cam_desc),
                new String[] { getString(R.string.sys_cam_console), getString(R.string.opt_original) },
                new String[] { "", "original" },
                mIni.get("DOD3_CAMERA_SPEED", ""),
                val -> mIni.set("DOD3_CAMERA_SPEED", val));

        addChoiceRow(getString(R.string.sys_disc_lang_title), getString(R.string.sys_disc_lang_desc),
                new String[] { getString(R.string.sys_disc_lang_en), getString(R.string.sys_disc_lang_fr) },
                new String[] { "", "fr" },
                mIni.get("DOD3_LANGUAGE", ""),
                val -> mIni.set("DOD3_LANGUAGE", val));

        addSwitchRow(getString(R.string.sys_skip_intro_title), getString(R.string.sys_skip_intro_desc),
                mIni.getBool("DOD3_SKIP_INTRO", true),
                on -> mIni.set("DOD3_SKIP_INTRO", on ? "1" : "0"));

        addSwitchRow(getString(R.string.sys_trophies_title), getString(R.string.sys_trophies_desc),
                mIni.getBool("DOD3_TROPHY_POPUPS", true),
                on -> mIni.set("DOD3_TROPHY_POPUPS", on ? "" : "0"));

        addSwitchRow(getString(R.string.sys_occ_title), getString(R.string.sys_occ_desc),
                mIni.getBool("RSX_SKIP_OCCLUSION", true),
                on -> mIni.set("RSX_SKIP_OCCLUSION", on ? "1" : "0"));

        addSwitchRow(getString(R.string.sys_load_idle_title), getString(R.string.sys_load_idle_desc),
                "2".equals(mIni.get("DOD3_LOAD_IDLE", "")),
                on -> mIni.set("DOD3_LOAD_IDLE", on ? "2" : ""));

        addSwitchRow(getString(R.string.sys_sync_shaders_title), getString(R.string.sys_sync_shaders_desc),
                "0".equals(mIni.get("RSX_ASYNC_SHADERS", "")),
                on -> mIni.set("RSX_ASYNC_SHADERS", on ? "0" : ""));

        LinearLayout cacheCard = makeRowCard();
        TextView t = new TextView(this);
        t.setText(R.string.sys_cache_title);
        t.setTextColor(COL_TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        cacheCard.addView(t);

        TextView d = new TextView(this);
        d.setText(R.string.sys_cache_desc);
        d.setTextColor(COL_MUTED);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        d.setPadding(0, dp(2), 0, dp(8));
        cacheCard.addView(d);

        TextView btnClear = makeActionButton(getString(R.string.sys_cache_btn));
        btnClear.setOnClickListener(v -> clearAllShaderCaches());
        cacheCard.addView(btnClear);
        mContentContainer.addView(cacheCard);
    }

    // ==================== TAB 2: MODS (OPTIONAL) ====================
    private void buildModsTab() {
        addSectionHeader(getString(R.string.mods_sec_title), getString(R.string.mods_sec_sub));
        if (!ensurePermissionCard()) return;

        ArchiveScan s = getScan();

        // Install custom mod button card
        LinearLayout topCard = makeRowCard();
        topCard.setOrientation(LinearLayout.HORIZONTAL);
        topCard.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout topLeft = new LinearLayout(this);
        topLeft.setOrientation(LinearLayout.VERTICAL);
        TextView tt = new TextView(this);
        tt.setText(R.string.mods_dir_title);
        tt.setTextColor(COL_TEXT);
        tt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        topLeft.addView(tt);

        TextView td = new TextView(this);
        td.setText(R.string.mods_dir_desc);
        td.setTextColor(COL_MUTED);
        td.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        topLeft.addView(td);
        topCard.addView(topLeft, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnAddMod = makeAccentButton(getString(R.string.mods_btn_install));
        btnAddMod.setOnClickListener(v -> openFilePicker(REQ_PICK_MOD));
        topCard.addView(btnAddMod);
        mContentContainer.addView(topCard);

        if (s.mods.isEmpty()) {
            LinearLayout empty = makeRowCard();
            TextView tv = new TextView(this);
            tv.setText(R.string.mods_empty);
            tv.setTextColor(COL_MUTED);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            empty.addView(tv);
            mContentContainer.addView(empty);
            return;
        }

        for (ModEntry m : s.mods) {
            mContentContainer.addView(makeModCard(m));
        }
    }

    private LinearLayout makeModCard(final ModEntry m) {
        LinearLayout card = makeRowCard();
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        TextView tv = new TextView(this);
        tv.setText(m.label);
        tv.setTextColor(COL_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        left.addView(tv);

        TextView td = new TextView(this);
        td.setText(m.file.getName() + "  ·  " + formatBytes(m.file.length()));
        td.setTextColor(COL_MUTED);
        td.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        left.addView(td);

        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        llp.rightMargin = dp(8);
        card.addView(left, llp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);

        final TextView bOff = new TextView(this);
        final TextView bOn  = new TextView(this);
        configureTogglePill(bOff, getString(R.string.opt_off), !m.enabled);
        configureTogglePill(bOn, getString(R.string.opt_on), m.enabled);

        LinearLayout.LayoutParams pOffLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pOffLp.rightMargin = dp(4);
        LinearLayout.LayoutParams pOnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pOnLp.rightMargin = dp(8);

        bOff.setOnClickListener(v -> {
            m.enabled = false;
            setModEnabled(m.file, false);
            stylePill(bOff, true);
            stylePill(bOn, false);
            refreshStatusChips();
        });
        bOn.setOnClickListener(v -> {
            m.enabled = true;
            setModEnabled(m.file, true);
            stylePill(bOff, false);
            stylePill(bOn, true);
            refreshStatusChips();
        });
        actions.addView(bOff, pOffLp);
        actions.addView(bOn, pOnLp);

        TextView bDel = new TextView(this);
        bDel.setText(R.string.btn_delete);
        bDel.setTextColor(Color.rgb(255, 138, 128));
        bDel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        bDel.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        bDel.setPadding(dp(10), dp(6), dp(10), dp(6));
        bDel.setBackground(makeRounded(Color.argb(120, 75, 25, 30), dp(7), Color.argb(110, 229, 57, 65)));
        bDel.setOnClickListener(v -> confirmDeleteMod(m));
        actions.addView(bDel);

        card.addView(actions);
        return card;
    }

    private void confirmDeleteMod(final ModEntry m) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.mods_del_title)
                .setMessage(getString(R.string.mods_del_msg, m.file.getName()))
                .setPositiveButton(R.string.btn_delete, (d, w) -> {
                    File flag = new File(mBaseDir, "cache/mods_off/" + m.file.getName() + ".off");
                    if (flag.exists()) flag.delete();
                    if (m.file.delete()) {
                        syncSpanishMenuLanguage();
                        refreshStatusChips();
                        selectTab(3);
                        Toast.makeText(this, getString(R.string.mods_del_ok), Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, getString(R.string.mods_del_fail, m.file.getName()), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    // ==================== TAB 3: GAME FILES & DLCs ====================
    private void buildFilesTab() {
        addSectionHeader(getString(R.string.files_sec_title), getString(R.string.files_sec_sub));
        if (!ensurePermissionCard()) return;

        ArchiveScan s = getScan();

        // Guide + Folder overview card
        LinearLayout guideCard = makeRowCard();
        guideCard.setOrientation(LinearLayout.HORIZONTAL);
        guideCard.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout gLeft = new LinearLayout(this);
        gLeft.setOrientation(LinearLayout.VERTICAL);
        TextView gt = new TextView(this);
        gt.setText(R.string.files_guide_title);
        gt.setTextColor(COL_TEXT);
        gt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        gt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        gLeft.addView(gt);
        TextView gs = new TextView(this);
        gs.setText(R.string.files_guide_desc);
        gs.setTextColor(COL_MUTED);
        gs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        gLeft.addView(gs);
        guideCard.addView(gLeft, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView btnGuide = makeActionButton(getString(R.string.files_btn_guide));
        btnGuide.setOnClickListener(v -> showSetupGuide(true));
        guideCard.addView(btnGuide);
        mContentContainer.addView(guideCard);

        if (!s.misplacedNotes.isEmpty()) {
            LinearLayout warnCard = makeRowCard();
            warnCard.setBackground(makeRounded(Color.argb(170, 58, 38, 12), dp(10), COL_WARN));
            TextView wt = new TextView(this);
            wt.setText(R.string.misplaced_title);
            wt.setTextColor(COL_WARN);
            wt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            wt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            warnCard.addView(wt);
            int limit = Math.min(6, s.misplacedNotes.size());
            for (int i = 0; i < limit; i++) {
                addInfoLine(warnCard, "•", s.misplacedNotes.get(i));
            }
            mContentContainer.addView(warnCard);
        }

        // 1. Required files section
        LinearLayout reqCard = makeRowCard();
        LinearLayout reqHdr = new LinearLayout(this);
        reqHdr.setOrientation(LinearLayout.HORIZONTAL);
        reqHdr.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout reqLeft = new LinearLayout(this);
        reqLeft.setOrientation(LinearLayout.VERTICAL);
        TextView rt = new TextView(this);
        rt.setText(R.string.files_req_title);
        rt.setTextColor(COL_TEXT);
        rt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        rt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        reqLeft.addView(rt);

        TextView rs = new TextView(this);
        rs.setText(R.string.files_req_desc);
        rs.setTextColor(COL_MUTED);
        rs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        reqLeft.addView(rs);
        reqHdr.addView(reqLeft, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnAddBase = makeAccentButton(getString(R.string.files_btn_add_base));
        btnAddBase.setOnClickListener(v -> openFilePicker(REQ_PICK_BASE));
        reqHdr.addView(btnAddBase);
        reqCard.addView(reqHdr);

        addStatusLine(reqCard, s.isoFile != null,
                getString(R.string.files_iso_title),
                s.isoFile != null ? (s.isoFile.getName() + " (" + formatBytes(s.isoFile.length()) + ")")
                                  : getString(R.string.setup_s2_iso_missing));

        boolean updOk = (s.updatePkg != null || s.hasCachedEboot);
        addStatusLine(reqCard, updOk,
                getString(R.string.files_upd_title),
                s.updatePkg != null ? (s.updatePkg.getName() + " (" + formatBytes(s.updatePkg.length()) + ")")
                                    : (s.hasCachedEboot ? getString(R.string.files_upd_cached)
                                                        : getString(R.string.files_upd_missing)));

        addStatusLine(reqCard, s.hasCachedEboot,
                getString(R.string.files_eboot_title),
                s.hasCachedEboot ? ("EBOOT_101.ELF (" + formatBytes(new File(mBaseDir, "cache/EBOOT_101.ELF").length()) + ")")
                                 : getString(R.string.files_eboot_pending));

        mContentContainer.addView(reqCard);

        // 2. Optional Official DLCs section
        LinearLayout dlcCard = makeRowCard();
        LinearLayout dlcHdr = new LinearLayout(this);
        dlcHdr.setOrientation(LinearLayout.HORIZONTAL);
        dlcHdr.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout dlcLeft = new LinearLayout(this);
        dlcLeft.setOrientation(LinearLayout.VERTICAL);
        TextView dt = new TextView(this);
        dt.setText(R.string.files_dlc_title);
        dt.setTextColor(COL_TEXT);
        dt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        dt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        dlcLeft.addView(dt);

        TextView ds = new TextView(this);
        ds.setText(getString(R.string.files_dlc_desc, s.dlcs.size()));
        ds.setTextColor(s.dlcs.isEmpty() ? COL_MUTED : COL_OK);
        ds.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        ds.setPadding(0, dp(2), 0, dp(6));
        dlcLeft.addView(ds);
        dlcHdr.addView(dlcLeft, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnAddDlc = makeActionButton(getString(R.string.files_btn_add_dlc));
        btnAddDlc.setOnClickListener(v -> openFilePicker(REQ_PICK_DLC));
        dlcHdr.addView(btnAddDlc);
        dlcCard.addView(dlcHdr);

        if (s.dlcs.isEmpty()) {
            addInfoLine(dlcCard, getString(R.string.setup_s4_empty_label), getString(R.string.files_dlc_empty));
        } else {
            for (DlcEntry d : s.dlcs) {
                addStatusLine(dlcCard, true, d.name, formatBytes(d.file.length()) + "  ·  " + d.file.getName());
            }
        }
        mContentContainer.addView(dlcCard);

        // 3. Local folders card
        LinearLayout dirsCard = makeRowCard();
        addInfoLine(dirsCard, getString(R.string.files_dir_main), mBaseDir.getAbsolutePath());
        addInfoLine(dirsCard, getString(R.string.files_dir_saves), new File(mBaseDir, "gamedata").getAbsolutePath());
        addInfoLine(dirsCard, getString(R.string.files_dir_cache), new File(mBaseDir, "cache").getAbsolutePath());
        addInfoLine(dirsCard, getString(R.string.files_dir_logs), new File(mBaseDir, "logs").getAbsolutePath());
        mContentContainer.addView(dirsCard);

        // 4. Crash logs & diagnostic export card
        LinearLayout logCard = makeRowCard();
        TextView lt = new TextView(this);
        lt.setText(R.string.files_logs_title);
        lt.setTextColor(COL_TEXT);
        lt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        lt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        logCard.addView(lt);

        String latestReport = CrashReporter.readLatestReport(this);
        boolean hasReport = latestReport != null && !latestReport.trim().isEmpty();
        TextView ls = new TextView(this);
        ls.setText(hasReport ? R.string.files_logs_has_report : R.string.files_logs_empty);
        ls.setTextColor(COL_MUTED);
        ls.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        ls.setPadding(0, dp(2), 0, dp(10));
        logCard.addView(ls);

        LinearLayout logBtns = new LinearLayout(this);
        logBtns.setOrientation(LinearLayout.HORIZONTAL);
        logBtns.setGravity(Gravity.CENTER_VERTICAL);

        TextView btnViewCrash = makeActionButton(getString(R.string.files_btn_view_crash));
        ((LinearLayout.LayoutParams) btnViewCrash.getLayoutParams()).rightMargin = dp(8);
        btnViewCrash.setOnClickListener(v -> {
            String rep = CrashReporter.readLatestReport(this);
            if (rep == null || rep.trim().isEmpty()) {
                Toast.makeText(this, getString(R.string.files_toast_no_crash), Toast.LENGTH_SHORT).show();
            } else {
                showCrashReportDialog(rep, 0L, false);
            }
        });
        logBtns.addView(btnViewCrash);

        TextView btnSaveDiag = makeAccentButton(getString(R.string.files_btn_save_diag));
        btnSaveDiag.setOnClickListener(v -> {
            Toast.makeText(this, getString(R.string.files_toast_collecting), Toast.LENGTH_SHORT).show();
            mBgExec.execute(() -> {
                String snap = CrashReporter.buildDiagnosticSnapshot(this, mBaseDir);
                File saved = CrashReporter.saveReportToTxt(this, mBaseDir, snap, "diag");
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (saved != null) {
                        Toast.makeText(this, getString(R.string.toast_saved_to, saved.getAbsolutePath()), Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, getString(R.string.files_toast_save_diag_fail), Toast.LENGTH_LONG).show();
                    }
                });
            });
        });
        logBtns.addView(btnSaveDiag);
        logCard.addView(logBtns);
        mContentContainer.addView(logCard);

        // 5. Portable Saves Backup (.zip) card
        LinearLayout savesCard = makeRowCard();
        TextView st = new TextView(this);
        st.setText(R.string.files_saves_title);
        st.setTextColor(COL_TEXT);
        st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        st.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        savesCard.addView(st);

        SaveBackupHelper.Result scnt = SaveBackupHelper.countLocalSaves(mBaseDir);
        TextView sd = new TextView(this);
        sd.setText(scnt.ok ? getString(R.string.files_saves_summary, scnt.fileCount) : getString(R.string.files_saves_empty));
        sd.setTextColor(scnt.ok ? COL_OK : COL_MUTED);
        sd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sd.setPadding(0, dp(2), 0, dp(10));
        savesCard.addView(sd);

        LinearLayout saveBtns = new LinearLayout(this);
        saveBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView btnExportSaves = makeAccentButton(getString(R.string.files_btn_export_saves));
        ((LinearLayout.LayoutParams) btnExportSaves.getLayoutParams()).rightMargin = dp(8);
        btnExportSaves.setOnClickListener(v -> openSaveExportPicker());
        saveBtns.addView(btnExportSaves);

        TextView btnImportSaves = makeActionButton(getString(R.string.files_btn_import_saves));
        btnImportSaves.setOnClickListener(v -> openSaveImportPicker());
        saveBtns.addView(btnImportSaves);
        savesCard.addView(saveBtns);
        mContentContainer.addView(savesCard);

        // 6. PS3 Trophies Viewer card
        LinearLayout trpCard = makeRowCard();
        TextView tt = new TextView(this);
        tt.setText(R.string.files_trophies_title);
        tt.setTextColor(COL_TEXT);
        tt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        trpCard.addView(tt);

        TrophyPackReader.PackSummary tp = TrophyPackReader.load(mBaseDir);
        TextView td = new TextView(this);
        td.setText(tp.loaded
                ? getString(R.string.files_trophies_ready, tp.unlockedCount, tp.items.size())
                : getString(R.string.files_trophies_missing));
        td.setTextColor(tp.loaded ? COL_OK : COL_MUTED);
        td.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        td.setPadding(0, dp(2), 0, dp(10));
        trpCard.addView(td);

        TextView btnTrophies = makeActionButton(getString(R.string.files_btn_trophies));
        btnTrophies.setOnClickListener(v -> showTrophiesDialog(tp));
        trpCard.addView(btnTrophies);
        mContentContainer.addView(trpCard);
    }

    private boolean ensurePermissionCard() {
        if (hasStoragePermission()) return true;
        LinearLayout permCard = makeRowCard();
        TextView pt = new TextView(this);
        pt.setText(R.string.perm_card_title);
        pt.setTextColor(COL_WARN);
        pt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        pt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        permCard.addView(pt);

        TextView pd = new TextView(this);
        pd.setText(R.string.perm_card_desc);
        pd.setTextColor(COL_MUTED);
        pd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        pd.setPadding(0, dp(4), 0, dp(10));
        permCard.addView(pd);

        TextView btnPerm = makeActionButton(getString(R.string.btn_request_perm));
        btnPerm.setOnClickListener(v -> requestStoragePermission());
        permCard.addView(btnPerm);
        mContentContainer.addView(permCard);
        return false;
    }

    // ==================== TAB 4: CHEATS ====================
    private void buildCheatsTab() {
        addSectionHeader(getString(R.string.cheats_sec_title), getString(R.string.cheats_sec_sub));

        addSwitchRow(getString(R.string.cheat_health_title), getString(R.string.cheat_health_desc),
                mIni.getBool("DOD3_CHEAT_HEALTH", false),
                on -> mIni.set("DOD3_CHEAT_HEALTH", on ? "1" : ""));

        addSwitchRow(getString(R.string.cheat_intoner_title), getString(R.string.cheat_intoner_desc),
                mIni.getBool("DOD3_CHEAT_INTONER", false),
                on -> mIni.set("DOD3_CHEAT_INTONER", on ? "1" : ""));

        addSwitchRow(getString(R.string.cheat_items_title), getString(R.string.cheat_items_desc),
                mIni.getBool("DOD3_CHEAT_ITEMS", false),
                on -> mIni.set("DOD3_CHEAT_ITEMS", on ? "1" : ""));

        addSwitchRow(getString(R.string.cheat_time_title), getString(R.string.cheat_time_desc),
                mIni.getBool("DOD3_CHEAT_TIME", false),
                on -> mIni.set("DOD3_CHEAT_TIME", on ? "1" : ""));

        addSwitchRow(getString(R.string.cheat_song_title), getString(R.string.cheat_song_desc),
                mIni.getBool("DOD3_SONG_AUTOPLAY", false),
                on -> mIni.set("DOD3_SONG_AUTOPLAY", on ? "1" : ""));

        addSectionHeader(getString(R.string.cheats_exp_title), getString(R.string.cheats_exp_sub));

        addSwitchRow(getString(R.string.cheat_stamina_title), getString(R.string.cheat_stamina_desc),
                mIni.getBool("DOD3_CHEAT_STAMINA", false),
                on -> mIni.set("DOD3_CHEAT_STAMINA", on ? "1" : ""));

        addSwitchRow(getString(R.string.cheat_air_title), getString(R.string.cheat_air_desc),
                mIni.getBool("DOD3_CHEAT_AIR_STEP", false),
                on -> mIni.set("DOD3_CHEAT_AIR_STEP", on ? "1" : ""));

        addSwitchRow(getString(R.string.cheat_ohk_title), getString(R.string.cheat_ohk_desc),
                mIni.getBool("DOD3_CHEAT_OHK", false),
                on -> mIni.set("DOD3_CHEAT_OHK", on ? "1" : ""));

        addSwitchRow(getString(R.string.cheat_allies_title), getString(R.string.cheat_allies_desc),
                mIni.getBool("DOD3_CHEAT_ALLIES", false),
                on -> mIni.set("DOD3_CHEAT_ALLIES", on ? "1" : ""));

        addChoiceRow(getString(R.string.cheat_exp_title), getString(R.string.cheat_exp_desc),
                new String[] { "1x", "2x", "5x" },
                new String[] { "", "2", "5" },
                mIni.get("DOD3_CHEAT_EXP", ""),
                val -> mIni.set("DOD3_CHEAT_EXP", val));

        addSwitchRow(getString(R.string.cheat_materials_title), getString(R.string.cheat_materials_desc),
                mIni.getBool("DOD3_CHEAT_MATERIALS", false),
                on -> mIni.set("DOD3_CHEAT_MATERIALS", on ? "1" : ""));

        addSwitchRow(getString(R.string.cheat_gold_title), getString(R.string.cheat_gold_desc),
                mIni.getBool("DOD3_CHEAT_GOLD", false),
                on -> mIni.set("DOD3_CHEAT_GOLD", on ? "1" : ""));
    }

    // ==================== TAB 6: GPU DRIVERS (EXPERIMENTAL) ====================
    private void buildDriversTab() {
        addSectionHeader(getString(R.string.drv_sec_title), getString(R.string.drv_sec_sub));

        DriverManager.GpuEnvironment env = DriverManager.detectGpuEnvironment(mBaseDir);
        String selectedId = DriverManager.getSelectedDriverId(mPrefs);
        List<DriverManager.DriverInfo> installed = DriverManager.listDrivers(this);

        if (!DriverManager.ID_SYSTEM.equals(selectedId)
                && DriverManager.findDriverById(this, selectedId) == null) {
            selectedId = DriverManager.ID_SYSTEM;
            mPrefs.edit().putString(DriverManager.PREF_DRIVER_ID, DriverManager.ID_SYSTEM).apply();
        }

        // 0. Experimental Warning Banner
        LinearLayout expCard = new LinearLayout(this);
        expCard.setOrientation(LinearLayout.VERTICAL);
        expCard.setPadding(dp(14), dp(11), dp(14), dp(11));
        expCard.setBackground(makeRounded(
                Color.argb(185, 62, 34, 14),
                dp(10),
                Color.argb(210, 255, 167, 38)));
        LinearLayout.LayoutParams expLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        expLp.bottomMargin = dp(10);
        expCard.setLayoutParams(expLp);

        TextView expHdr = new TextView(this);
        expHdr.setText(R.string.drv_exp_banner_title);
        expHdr.setTextColor(COL_WARN);
        expHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        expHdr.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        expCard.addView(expHdr);

        TextView expBody = new TextView(this);
        expBody.setText(R.string.drv_exp_banner_desc);
        expBody.setTextColor(Color.rgb(240, 228, 212));
        expBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        expBody.setPadding(0, dp(3), 0, 0);
        expCard.addView(expBody);
        mContentContainer.addView(expCard);

        // 1. Hardware & Active Loader Status Card
        LinearLayout hwCard = makeRowCard();
        TextView hwTitle = new TextView(this);
        hwTitle.setText(R.string.drv_hw_title);
        hwTitle.setTextColor(COL_TEXT);
        hwTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        hwTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        hwCard.addView(hwTitle);

        TextView hwModel = new TextView(this);
        if (env.isAdreno) {
            hwModel.setText(getString(R.string.drv_hw_adreno) + " · " + env.gpuModel);
            hwModel.setTextColor(COL_OK);
        } else if (env.isMali) {
            hwModel.setText(getString(R.string.drv_hw_mali, env.gpuModel));
            hwModel.setTextColor(COL_WARN);
        } else {
            hwModel.setText(getString(R.string.drv_hw_other, env.gpuModel));
            hwModel.setTextColor(COL_WARN);
        }
        hwModel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        hwModel.setPadding(0, dp(4), 0, dp(4));
        hwCard.addView(hwModel);

        if (!env.lastActiveInfo.isEmpty()) {
            TextView lastTv = new TextView(this);
            lastTv.setText(getString(R.string.drv_last_active, env.lastActiveInfo));
            lastTv.setTextColor(COL_MUTED);
            lastTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            lastTv.setPadding(0, dp(2), 0, dp(6));
            hwCard.addView(lastTv);
        }

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(4), 0, 0);

        TextView btnInstall = makeAccentButton(getString(R.string.drv_btn_install));
        ((LinearLayout.LayoutParams) btnInstall.getLayoutParams()).rightMargin = dp(8);
        btnInstall.setOnClickListener(v -> openDriverZipPicker());
        btnRow.addView(btnInstall);

        TextView btnClear = makeActionButton(getString(R.string.drv_btn_clear_cache));
        btnClear.setOnClickListener(v -> clearAllShaderCaches());
        btnRow.addView(btnClear);

        hwCard.addView(btnRow);
        mContentContainer.addView(hwCard);

        // 2. Adreno Turbo Toggle (Experimental)
        addSwitchRow(getString(R.string.drv_turbo_title), getString(R.string.drv_turbo_desc),
                mPrefs.getBoolean(DriverManager.PREF_ADRENO_TURBO, false),
                on -> mPrefs.edit().putBoolean(DriverManager.PREF_ADRENO_TURBO, on).apply());

        addSwitchRow(getString(R.string.drv_sysmem_title), getString(R.string.drv_sysmem_desc),
                mPrefs.getBoolean(DriverManager.PREF_TURNIP_SYSMEM, false),
                on -> mPrefs.edit().putBoolean(DriverManager.PREF_TURNIP_SYSMEM, on).apply());

        // 3. Automatic Online Installer (GitHub Repos)
        TextView repoHdr = new TextView(this);
        repoHdr.setText(R.string.drv_repo_hdr);
        repoHdr.setTextColor(COL_TEXT);
        repoHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        repoHdr.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        repoHdr.setPadding(dp(2), dp(8), 0, dp(2));
        mContentContainer.addView(repoHdr);

        TextView repoSub = new TextView(this);
        repoSub.setText(R.string.drv_repo_sub);
        repoSub.setTextColor(COL_MUTED);
        repoSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        repoSub.setPadding(dp(2), 0, 0, dp(8));
        mContentContainer.addView(repoSub);

        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams fRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fRowLp.bottomMargin = dp(8);
        filterRow.setLayoutParams(fRowLp);
        String[] fLabels = {
            getString(R.string.drv_filter_rec),
            getString(R.string.drv_filter_adreno),
            getString(R.string.drv_filter_mali),
            getString(R.string.drv_filter_all)
        };
        for (int i = 0; i < fLabels.length; i++) {
            final int fi = i;
            boolean sel = (mDriverRepoFilter == fi);
            TextView pill = new TextView(this);
            pill.setText(fLabels[i]);
            pill.setTextColor(sel ? Color.WHITE : COL_MUTED);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            pill.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            pill.setPadding(dp(11), dp(6), dp(11), dp(6));
            pill.setBackground(makeRounded(
                    sel ? COL_ACCENT : Color.argb(180, 32, 32, 46),
                    dp(8),
                    sel ? COL_ACCENT2 : COL_BORDER));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            plp.rightMargin = dp(6);
            pill.setOnClickListener(v -> {
                mDriverRepoFilter = fi;
                selectTab(mActiveTab);
            });
            filterRow.addView(pill, plp);
        }
        mContentContainer.addView(filterRow);

        for (DriverRepoClient.RepoEntry repo : DriverRepoClient.REPOS) {
            if (!matchesRepoFilter(repo, env, mDriverRepoFilter)) continue;
            addRepoCatalogCard(repo);
        }

        // 4. Installed Drivers List
        TextView listHdr = new TextView(this);
        listHdr.setText(R.string.drv_list_hdr);
        listHdr.setTextColor(COL_TEXT);
        listHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        listHdr.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        listHdr.setPadding(dp(2), dp(8), 0, dp(6));
        mContentContainer.addView(listHdr);

        addDriverOptionCard(
                DriverManager.ID_SYSTEM,
                getString(R.string.drv_system_title),
                getString(R.string.drv_system_desc),
                null,
                DriverManager.ID_SYSTEM.equals(selectedId),
                null);

        if (installed.isEmpty()) {
            LinearLayout hintCard = makeRowCard();
            TextView ht = new TextView(this);
            ht.setText(R.string.drv_empty_hint);
            ht.setTextColor(COL_MUTED);
            ht.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            hintCard.addView(ht);
            mContentContainer.addView(hintCard);
        } else {
            for (DriverManager.DriverInfo d : installed) {
                String title = d.driverVersion.isEmpty()
                        ? d.name : (d.name + " · v" + d.driverVersion);
                String vendor = d.vendor.isEmpty() ? d.libraryName : d.vendor;
                String meta = getString(R.string.drv_meta_fmt, vendor, d.libraryName,
                        Math.max(26, d.minApi), d.soCount);
                String desc = d.description.isEmpty() ? meta : (meta + "\n" + d.description);
                addDriverOptionCard(d.id, title, desc, d.author,
                        d.id.equals(selectedId), d);
            }
        }
    }

    private boolean matchesRepoFilter(DriverRepoClient.RepoEntry repo, DriverManager.GpuEnvironment env, int filter) {
        if (filter == 1) return DriverRepoClient.FAMILY_ADRENO.equals(repo.family);
        if (filter == 2) return DriverRepoClient.FAMILY_MALI.equals(repo.family);
        if (filter == 3) return true;
        // 0 = Recommended for current GPU (if neither Adreno nor Mali detected, show all)
        if (env.isAdreno) return DriverRepoClient.FAMILY_ADRENO.equals(repo.family);
        if (env.isMali) return DriverRepoClient.FAMILY_MALI.equals(repo.family);
        return true;
    }

    private void addRepoCatalogCard(final DriverRepoClient.RepoEntry repo) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(10), dp(14), dp(10));
        card.setBackground(makeRounded(COL_CARD, dp(10), COL_BORDER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);
        card.setOnClickListener(v -> openRepoReleasesDialog(repo));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvName = new TextView(this);
        tvName.setText(repo.displayName);
        tvName.setTextColor(COL_TEXT);
        tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvName.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        top.addView(tvName, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(this);
        badge.setText(repo.targetTag);
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        badge.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        badge.setPadding(dp(6), dp(2), dp(6), dp(2));
        boolean isMali = DriverRepoClient.FAMILY_MALI.equals(repo.family);
        badge.setBackground(makeRounded(
                isMali ? Color.argb(180, 120, 72, 20) : Color.argb(180, 48, 72, 120),
                dp(5), Color.TRANSPARENT));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(8);
        top.addView(badge, blp);
        left.addView(top);

        TextView tvSlug = new TextView(this);
        tvSlug.setText(repo.ownerRepo + (isMali ? " · " + getString(R.string.drv_repo_mali_note) : ""));
        tvSlug.setTextColor(Color.rgb(142, 168, 210));
        tvSlug.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tvSlug.setPadding(0, dp(2), 0, 0);
        left.addView(tvSlug);

        TextView tvSum = new TextView(this);
        tvSum.setText(repo.summary);
        tvSum.setTextColor(COL_MUTED);
        tvSum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvSum.setPadding(0, dp(2), 0, 0);
        left.addView(tvSum);

        card.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnBrowse = makeActionButton(getString(R.string.drv_repo_btn_browse));
        ((LinearLayout.LayoutParams) btnBrowse.getLayoutParams()).leftMargin = dp(10);
        btnBrowse.setOnClickListener(v -> openRepoReleasesDialog(repo));
        card.addView(btnBrowse);

        mContentContainer.addView(card);
    }

    private void openRepoReleasesDialog(final DriverRepoClient.RepoEntry repo) {
        if (SaveBackupHelper.isGameProcessRunning(this)) {
            Toast.makeText(this, getString(R.string.drv_game_running_warn), Toast.LENGTH_LONG).show();
            return;
        }
        final boolean[] cancelled = { false };

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(14), dp(16), dp(14));
        root.setBackgroundColor(COL_BG);

        TextView title = new TextView(this);
        title.setText(repo.displayName);
        title.setTextColor(COL_TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText(repo.ownerRepo + " · " + getString(R.string.drv_exp_banner_title));
        sub.setTextColor(COL_WARN);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sub.setPadding(0, dp(2), 0, dp(8));
        root.addView(sub);

        final TextView statusTv = new TextView(this);
        statusTv.setText(R.string.drv_repo_loading);
        statusTv.setTextColor(COL_MUTED);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusTv.setPadding(0, dp(4), 0, dp(8));
        root.addView(statusTv);

        final android.widget.ProgressBar prog = new android.widget.ProgressBar(
                this, null, android.R.attr.progressBarStyleHorizontal);
        prog.setIndeterminate(true);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        plp.bottomMargin = dp(8);
        root.addView(prog, plp);

        ScrollView sv = new ScrollView(this);
        final LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listBox);
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(240)));

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, (d, w) -> cancelled[0] = true)
                .create();
        dlg.setOnCancelListener(d -> cancelled[0] = true);
        dlg.show();

        mNetExec.execute(() -> {
            final DriverRepoClient.FetchResult res = DriverRepoClient.fetchReleases(repo);
            runOnUiThread(() -> {
                if (cancelled[0] || !dlg.isShowing() || isFinishing() || isDestroyed()) return;
                prog.setIndeterminate(false);
                prog.setVisibility(View.GONE);
                if (!res.ok) {
                    statusTv.setText(getString(R.string.drv_repo_err, res.errorMsg));
                    statusTv.setTextColor(COL_ACCENT2);
                    return;
                }
                if (res.assets.isEmpty()) {
                    statusTv.setText(R.string.drv_repo_empty);
                    return;
                }
                statusTv.setVisibility(View.GONE);
                for (final DriverRepoClient.RemoteAsset asset : res.assets) {
                    LinearLayout row = makeRowCard();
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);

                    LinearLayout infoCol = new LinearLayout(this);
                    infoCol.setOrientation(LinearLayout.VERTICAL);

                    TextView tvAsset = new TextView(this);
                    tvAsset.setText(asset.assetName);
                    tvAsset.setTextColor(COL_TEXT);
                    tvAsset.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                    tvAsset.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
                    infoCol.addView(tvAsset);

                    String sz = asset.sizeBytes > 0 ? formatBytes(asset.sizeBytes) : "";
                    String meta = asset.releaseTag
                            + (asset.publishedAt.isEmpty() ? "" : " · " + asset.publishedAt)
                            + (sz.isEmpty() ? "" : " · " + sz);
                    TextView tvMeta = new TextView(this);
                    tvMeta.setText(meta);
                    tvMeta.setTextColor(COL_MUTED);
                    tvMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                    infoCol.addView(tvMeta);

                    row.addView(infoCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                    final TextView btnDl = makeAccentButton(getString(R.string.drv_repo_dl_btn));
                    btnDl.setPadding(dp(10), dp(6), dp(10), dp(6));
                    ((LinearLayout.LayoutParams) btnDl.getLayoutParams()).leftMargin = dp(8);
                    btnDl.setOnClickListener(v -> {
                        if (SaveBackupHelper.isGameProcessRunning(this)) {
                            Toast.makeText(this, getString(R.string.drv_game_running_warn), Toast.LENGTH_LONG).show();
                            return;
                        }
                        btnDl.setEnabled(false);
                        statusTv.setVisibility(View.VISIBLE);
                        statusTv.setTextColor(COL_TEXT);
                        statusTv.setText(getString(R.string.drv_repo_downloading, asset.assetName, 0));
                        prog.setVisibility(View.VISIBLE);
                        prog.setIndeterminate(false);
                        prog.setMax(100);
                        prog.setProgress(0);

                        mNetExec.execute(() -> {
                            File zip = null;
                            try {
                                zip = DriverRepoClient.downloadZipToCache(this, asset.downloadUrl, asset.assetName,
                                        new DriverRepoClient.ProgressListener() {
                                            @Override
                                            public void onProgress(long downloaded, long total) {
                                                int pct = (total > 0) ? (int) Math.min(100L, (downloaded * 100L) / total) : 0;
                                                runOnUiThread(() -> {
                                                    if (!dlg.isShowing() || cancelled[0]) return;
                                                    prog.setIndeterminate(total <= 0);
                                                    prog.setProgress(pct);
                                                    statusTv.setText(getString(R.string.drv_repo_downloading, asset.assetName, pct));
                                                });
                                            }

                                            @Override
                                            public boolean isCancelled() {
                                                return cancelled[0] || isFinishing() || isDestroyed();
                                            }
                                        });
                                if (zip == null || cancelled[0]) return;
                                final DriverManager.ImportResult imp = DriverManager.importZip(this, Uri.fromFile(zip));
                                runOnUiThread(() -> {
                                    if (isFinishing() || isDestroyed()) return;
                                    prog.setVisibility(View.GONE);
                                    btnDl.setEnabled(true);
                                    handleDriverImportResult(imp);
                                    if (imp.ok && dlg.isShowing()) dlg.dismiss();
                                });
                            } catch (final Throwable t) {
                                runOnUiThread(() -> {
                                    if (isFinishing() || isDestroyed()) return;
                                    prog.setVisibility(View.GONE);
                                    btnDl.setEnabled(true);
                                    String err = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                                    statusTv.setText(getString(R.string.drv_repo_dl_err, err));
                                    statusTv.setTextColor(COL_ACCENT2);
                                });
                            } finally {
                                if (zip != null && zip.exists()) zip.delete();
                            }
                        });
                    });
                    row.addView(btnDl);
                    listBox.addView(row);
                }
            });
        });
    }

    private void handleDriverImportResult(DriverManager.ImportResult res) {
        if (res != null && res.ok && res.driver != null) {
            mPrefs.edit().putString(DriverManager.PREF_DRIVER_ID, res.driver.id).apply();
            selectTab(mActiveTab);
            Toast.makeText(this, getString(R.string.drv_install_ok, res.driver.name), Toast.LENGTH_LONG).show();
        } else if (res != null && "api".equals(res.errorKey)) {
            Toast.makeText(this, getString(R.string.drv_err_api, res.requiredApi), Toast.LENGTH_LONG).show();
        } else {
            String ek = (res != null) ? res.errorKey : "io";
            int errRes = "meta".equals(ek) ? R.string.drv_err_meta
                    : "no_so".equals(ek) ? R.string.drv_err_no_so
                    : "elf".equals(ek) ? R.string.drv_err_elf
                    : "invalid".equals(ek) ? R.string.drv_err_invalid
                    : R.string.drv_err_io;
            Toast.makeText(this, getString(errRes), Toast.LENGTH_LONG).show();
        }
    }

    private void addDriverOptionCard(String id, String title, String desc, String author,
                                     boolean active, DriverManager.DriverInfo removable) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(10), dp(14), dp(10));
        card.setBackground(makeRounded(
                active ? Color.argb(175, 52, 24, 30) : COL_CARD,
                dp(10),
                active ? Color.argb(210, 229, 57, 65) : COL_BORDER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);
        card.setOnClickListener(v -> selectDriverId(id));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(COL_TEXT);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tvTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        titleRow.addView(tvTitle);

        if (active) {
            TextView badge = new TextView(this);
            badge.setText(R.string.drv_badge_active);
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            badge.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            badge.setPadding(dp(7), dp(2), dp(7), dp(2));
            badge.setBackground(makeRounded(COL_ACCENT, dp(6), Color.TRANSPARENT));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = dp(8);
            titleRow.addView(badge, blp);
        }
        left.addView(titleRow);

        TextView tvDesc = new TextView(this);
        tvDesc.setText(desc);
        tvDesc.setTextColor(COL_MUTED);
        tvDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvDesc.setPadding(0, dp(3), 0, 0);
        left.addView(tvDesc);

        if (author != null && !author.isEmpty()) {
            TextView tvAuth = new TextView(this);
            tvAuth.setText("by " + author);
            tvAuth.setTextColor(Color.rgb(138, 138, 158));
            tvAuth.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            tvAuth.setPadding(0, dp(2), 0, 0);
            left.addView(tvAuth);
        }

        card.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (removable != null) {
            TextView btnDel = makeActionButton(getString(R.string.drv_btn_delete));
            ((LinearLayout.LayoutParams) btnDel.getLayoutParams()).leftMargin = dp(10);
            btnDel.setOnClickListener(v -> confirmDeleteDriver(removable));
            card.addView(btnDel);
        }

        mContentContainer.addView(card);
    }

    private void selectDriverId(String id) {
        if (SaveBackupHelper.isGameProcessRunning(this)) {
            Toast.makeText(this, getString(R.string.drv_game_running_warn), Toast.LENGTH_LONG).show();
            return;
        }
        mPrefs.edit().putString(DriverManager.PREF_DRIVER_ID, id).apply();
        selectTab(mActiveTab);
    }

    private void openDriverZipPicker() {
        if (SaveBackupHelper.isGameProcessRunning(this)) {
            Toast.makeText(this, getString(R.string.drv_game_running_warn), Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "application/zip", "application/x-zip-compressed", "application/octet-stream" });
        startActivityForResult(intent, REQ_PICK_DRIVER);
    }

    private void confirmDeleteDriver(final DriverManager.DriverInfo info) {
        if (SaveBackupHelper.isGameProcessRunning(this)) {
            Toast.makeText(this, getString(R.string.drv_game_running_warn), Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.drv_delete_title)
                .setMessage(getString(R.string.drv_delete_msg, info.name))
                .setPositiveButton(R.string.drv_btn_delete, (dlg, w) -> {
                    DriverManager.deleteDriver(this, mPrefs, mBaseDir, info.id);
                    selectTab(mActiveTab);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void clearAllShaderCaches() {
        if (SaveBackupHelper.isGameProcessRunning(this)) {
            Toast.makeText(this, getString(R.string.sys_cache_game_running), Toast.LENGTH_LONG).show();
            return;
        }
        int removed = 0;
        File sc = new File(mBaseDir, "cache/spirv");
        if (sc.isDirectory() && sc.listFiles() != null) {
            for (File f : sc.listFiles()) if (f.delete()) removed++;
        }
        File cacheDir = new File(mBaseDir, "cache");
        if (cacheDir.isDirectory() && cacheDir.listFiles() != null) {
            for (File f : cacheDir.listFiles()) {
                String n = f.getName();
                if (f.isFile() && n.startsWith("vk_pipeline") && (n.endsWith(".bin") || n.endsWith(".bin.tmp"))) {
                    if (f.delete()) removed++;
                }
            }
        }
        refreshStatusChips();
        Toast.makeText(this, getString(R.string.sys_cache_toast, removed), Toast.LENGTH_SHORT).show();
    }

    private void checkDriverCrashGuard() {
        String failed = DriverManager.checkAndClearCrashGuard(this, mPrefs);
        if (failed != null && !mDriverGuardDialogShown) {
            mDriverGuardDialogShown = true;
            new AlertDialog.Builder(this)
                    .setTitle(R.string.drv_guard_title)
                    .setMessage(getString(R.string.drv_guard_msg, failed))
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            if (mActiveTab == 6 && mContentContainer != null) {
                selectTab(6);
            }
        }
    }

    // ==================== TAB 7: INFORMATION & CREDITS ====================
    private void buildInfoTab() {
        String ver = getAppVersion();
        addSectionHeader(getString(R.string.info_sec_title), getString(R.string.info_sec_sub, ver));

        // 1. Project Showcase Banner & General App Info Card (above Zero)
        LinearLayout projectCard = new LinearLayout(this);
        projectCard.setOrientation(LinearLayout.VERTICAL);
        projectCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable projectBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] { Color.argb(215, 36, 16, 25), Color.argb(195, 18, 18, 28) });
        projectBg.setCornerRadius(dp(12));
        projectBg.setStroke(dp(1), Color.argb(160, 229, 57, 65));
        projectCard.setBackground(projectBg);
        LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pcLp.bottomMargin = dp(10);
        projectCard.setLayoutParams(pcLp);

        FrameLayout bannerBox = new FrameLayout(this);
        bannerBox.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable bannerBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { Color.argb(242, 246, 242, 244), Color.argb(232, 228, 218, 224) });
        bannerBg.setCornerRadius(dp(10));
        bannerBg.setStroke(dp(1), Color.argb(130, 229, 57, 65));
        bannerBox.setBackground(bannerBg);
        LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(130));
        bbLp.bottomMargin = dp(12);

        ImageView ivProjectLogo = new ImageView(this);
        ivProjectLogo.setImageResource(R.drawable.pdg3_project_logo);
        ivProjectLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bannerBox.addView(ivProjectLogo, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        projectCard.addView(bannerBox, bbLp);

        LinearLayout titleBar = new LinearLayout(this);
        titleBar.setOrientation(LinearLayout.HORIZONTAL);
        titleBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView appTitle = new TextView(this);
        appTitle.setText("PDG3Android");
        appTitle.setTextColor(COL_TEXT);
        appTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        appTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        LinearLayout.LayoutParams atLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        atLp.rightMargin = dp(8);
        titleBar.addView(appTitle, atLp);

        TextView verBadge = new TextView(this);
        verBadge.setText("v" + ver);
        verBadge.setTextColor(Color.WHITE);
        verBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        verBadge.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        verBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
        verBadge.setBackground(makeRounded(COL_ACCENT, dp(6), COL_ACCENT2));
        titleBar.addView(verBadge);
        projectCard.addView(titleBar);

        TextView projSub = new TextView(this);
        projSub.setText(R.string.info_project_sub);
        projSub.setTextColor(COL_ACCENT2);
        projSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        projSub.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        projSub.setPadding(0, dp(4), 0, 0);
        projectCard.addView(projSub);

        TextView creatorLine = new TextView(this);
        creatorLine.setText(R.string.info_creator_line);
        creatorLine.setTextColor(Color.rgb(242, 220, 224));
        creatorLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        creatorLine.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        creatorLine.setPadding(0, dp(2), 0, dp(8));
        projectCard.addView(creatorLine);

        TextView appDesc = new TextView(this);
        appDesc.setText(R.string.info_app_desc);
        appDesc.setTextColor(Color.rgb(220, 218, 226));
        appDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        appDesc.setLineSpacing(dp(2), 1.0f);
        appDesc.setPadding(0, 0, 0, dp(8));
        projectCard.addView(appDesc);

        LinearLayout infoBox = new LinearLayout(this);
        infoBox.setOrientation(LinearLayout.VERTICAL);
        infoBox.setPadding(dp(10), dp(8), dp(10), dp(8));
        infoBox.setBackground(makeRounded(Color.argb(115, 22, 20, 30), dp(8), COL_BORDER));
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ibLp.bottomMargin = dp(10);

        TextView metaTv = new TextView(this);
        metaTv.setText(getString(R.string.info_meta, ver, getPackageName()));
        metaTv.setTextColor(Color.rgb(208, 206, 216));
        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        metaTv.setLineSpacing(dp(2), 1.0f);
        infoBox.addView(metaTv);
        projectCard.addView(infoBox, ibLp);

        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] tags = {
            getString(R.string.info_tag_vulkan),
            getString(R.string.info_tag_arm64),
            getString(R.string.info_tag_vfs)
        };
        for (int i = 0; i < tags.length; i++) {
            TextView ch = new TextView(this);
            ch.setText(tags[i]);
            ch.setTextColor(COL_TEXT);
            ch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            ch.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            ch.setPadding(dp(8), dp(4), dp(8), dp(4));
            ch.setBackground(makeRounded(Color.argb(160, 40, 28, 36), dp(6), Color.argb(90, 229, 57, 65)));
            LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < tags.length - 1) chLp.rightMargin = dp(6);
            chipRow.addView(ch, chLp);
        }
        projectCard.addView(chipRow);
        mContentContainer.addView(projectCard);

        // 2. Protagonist Showcase Card: Zero (below Project card)
        LinearLayout zeroCard = new LinearLayout(this);
        zeroCard.setOrientation(LinearLayout.HORIZONTAL);
        zeroCard.setGravity(Gravity.CENTER_VERTICAL);
        zeroCard.setPadding(dp(16), dp(14), dp(12), dp(14));
        GradientDrawable zeroBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] { Color.argb(210, 36, 16, 25), Color.argb(190, 20, 20, 30) });
        zeroBg.setCornerRadius(dp(12));
        zeroBg.setStroke(dp(1), Color.argb(150, 229, 57, 65));
        zeroCard.setBackground(zeroBg);
        LinearLayout.LayoutParams zcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        zcLp.bottomMargin = dp(10);
        zeroCard.setLayoutParams(zcLp);

        LinearLayout zLeft = new LinearLayout(this);
        zLeft.setOrientation(LinearLayout.VERTICAL);

        TextView heroRole = new TextView(this);
        heroRole.setText(R.string.info_zero_role);
        heroRole.setTextColor(COL_ACCENT2);
        heroRole.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        heroRole.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        zLeft.addView(heroRole);

        TextView heroName = new TextView(this);
        heroName.setText("Zero");
        heroName.setTextColor(COL_TEXT);
        heroName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        heroName.setTypeface(Typeface.SERIF, Typeface.BOLD);
        heroName.setPadding(0, dp(2), 0, 0);
        zLeft.addView(heroName);

        TextView heroSub = new TextView(this);
        heroSub.setText(R.string.info_zero_sub);
        heroSub.setTextColor(COL_MUTED);
        heroSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        heroSub.setPadding(0, 0, 0, dp(6));
        zLeft.addView(heroSub);

        TextView zeroBio = new TextView(this);
        zeroBio.setText(R.string.info_zero_bio);
        zeroBio.setTextColor(Color.rgb(220, 218, 226));
        zeroBio.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        zeroBio.setLineSpacing(dp(2), 1.0f);
        zLeft.addView(zeroBio);

        LinearLayout.LayoutParams zlLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        zlLp.rightMargin = dp(10);
        zeroCard.addView(zLeft, zlLp);

        FrameLayout artWrap = new FrameLayout(this);
        View halo = new View(this);
        GradientDrawable glow = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { Color.argb(75, 229, 57, 65), Color.argb(18, 198, 40, 48), Color.TRANSPARENT });
        glow.setShape(GradientDrawable.OVAL);
        halo.setBackground(glow);
        FrameLayout.LayoutParams haloLp = new FrameLayout.LayoutParams(dp(124), dp(124), Gravity.CENTER);
        artWrap.addView(halo, haloLp);

        ImageView ivZero = new ImageView(this);
        ivZero.setImageResource(R.drawable.zero_art);
        ivZero.setScaleType(ImageView.ScaleType.FIT_CENTER);
        artWrap.addView(ivZero, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        zeroCard.addView(artWrap, new LinearLayout.LayoutParams(dp(130), dp(188)));
        mContentContainer.addView(zeroCard);

        // 2b. GitHub Releases update checker card (below Zero)
        LinearLayout updCard = makeRowCard();
        TextView ut = new TextView(this);
        ut.setText(R.string.upd_card_title);
        ut.setTextColor(COL_TEXT);
        ut.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        ut.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        updCard.addView(ut);

        TextView uVer = new TextView(this);
        uVer.setText(getString(R.string.upd_installed_ver, ver));
        uVer.setTextColor(COL_MUTED);
        uVer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        uVer.setPadding(0, dp(2), 0, dp(4));
        updCard.addView(uVer);

        TextView uStatus = new TextView(this);
        if (mUpdateChecking) {
            uStatus.setText(R.string.upd_checking);
            uStatus.setTextColor(COL_MUTED);
        } else if (mLastUpdateResult != null && mLastUpdateResult.ok) {
            if (mLastUpdateResult.updateAvailable) {
                uStatus.setText(getString(R.string.upd_available,
                        mLastUpdateResult.latestTag, mLastUpdateResult.releaseTitle));
                uStatus.setTextColor(COL_OK);
            } else {
                uStatus.setText(getString(R.string.upd_up_to_date, mLastUpdateResult.latestTag));
                uStatus.setTextColor(COL_OK);
            }
        } else if (mLastUpdateResult != null && !mLastUpdateResult.errorMsg.isEmpty()) {
            uStatus.setText("• " + mLastUpdateResult.errorMsg);
            uStatus.setTextColor(COL_WARN);
        } else {
            uStatus.setText(R.string.upd_prompt);
            uStatus.setTextColor(COL_MUTED);
        }
        uStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        uStatus.setPadding(0, 0, 0, dp(8));
        updCard.addView(uStatus);

        if (mLastUpdateResult != null && mLastUpdateResult.ok && mLastUpdateResult.updateAvailable) {
            String rawNotes = mLastUpdateResult.notes != null ? mLastUpdateResult.notes.trim() : "";
            String preview = MarkdownRenderer.toPlainPreview(rawNotes);
            if (!preview.isEmpty()) {
                TextView uNotesPreview = new TextView(this);
                uNotesPreview.setText(getString(R.string.upd_whats_new_prefix, preview));
                uNotesPreview.setTextColor(COL_TEXT);
                uNotesPreview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                uNotesPreview.setMaxLines(2);
                uNotesPreview.setEllipsize(TextUtils.TruncateAt.END);
                uNotesPreview.setPadding(0, 0, 0, dp(8));
                updCard.addView(uNotesPreview);
            }
        }

        LinearLayout autoRow = new LinearLayout(this);
        autoRow.setOrientation(LinearLayout.HORIZONTAL);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        arLp.bottomMargin = dp(10);

        TextView autoLbl = new TextView(this);
        autoLbl.setText(R.string.upd_auto_check);
        autoLbl.setTextColor(COL_TEXT);
        autoLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        autoRow.addView(autoLbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        boolean autoOn = mPrefs.getBoolean("auto_update_check", true);
        final TextView bAutoOff = new TextView(this);
        final TextView bAutoOn  = new TextView(this);
        configureTogglePill(bAutoOff, getString(R.string.opt_off), !autoOn);
        configureTogglePill(bAutoOn, getString(R.string.opt_on), autoOn);
        LinearLayout.LayoutParams aoLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        aoLp.rightMargin = dp(6);
        bAutoOff.setOnClickListener(v -> {
            stylePill(bAutoOff, true);
            stylePill(bAutoOn, false);
            mPrefs.edit().putBoolean("auto_update_check", false).apply();
        });
        bAutoOn.setOnClickListener(v -> {
            stylePill(bAutoOff, false);
            stylePill(bAutoOn, true);
            mPrefs.edit().putBoolean("auto_update_check", true).apply();
        });
        autoRow.addView(bAutoOff, aoLp);
        autoRow.addView(bAutoOn);
        updCard.addView(autoRow, arLp);

        LinearLayout updRow1 = new LinearLayout(this);
        updRow1.setOrientation(LinearLayout.HORIZONTAL);
        updRow1.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r1Lp.bottomMargin = dp(8);

        TextView btnCheckUpd = makeActionButton(getString(
                mUpdateChecking ? R.string.upd_btn_checking : R.string.upd_btn_check));
        btnCheckUpd.setSingleLine(true);
        ((LinearLayout.LayoutParams) btnCheckUpd.getLayoutParams()).rightMargin = dp(8);
        btnCheckUpd.setOnClickListener(v -> checkUpdatesAsync(true));
        updRow1.addView(btnCheckUpd);

        if (mLastUpdateResult != null && mLastUpdateResult.ok && mLastUpdateResult.updateAvailable) {
            final UpdateChecker.Result updRes = mLastUpdateResult;
            TextView btnDl = makeAccentButton(updRes.hasApkAsset
                    ? getString(R.string.upd_btn_dl_install)
                    : getString(R.string.upd_btn_dl_tag, updRes.latestTag));
            btnDl.setSingleLine(true);
            btnDl.setOnClickListener(v -> startApkDownloadAndInstall(updRes));
            updRow1.addView(btnDl);
        }
        updCard.addView(updRow1, r1Lp);

        LinearLayout updRow2 = new LinearLayout(this);
        updRow2.setOrientation(LinearLayout.HORIZONTAL);
        updRow2.setGravity(Gravity.CENTER_VERTICAL);

        if (mLastUpdateResult != null && mLastUpdateResult.ok) {
            final UpdateChecker.Result notesRes = mLastUpdateResult;
            TextView btnNotes = makeActionButton(getString(R.string.upd_btn_whats_new));
            btnNotes.setSingleLine(true);
            ((LinearLayout.LayoutParams) btnNotes.getLayoutParams()).rightMargin = dp(8);
            btnNotes.setOnClickListener(v -> showReleaseNotesDialog(notesRes));
            updRow2.addView(btnNotes);
        }

        TextView btnRel = makeActionButton(getString(R.string.upd_btn_open_releases));
        btnRel.setSingleLine(true);
        btnRel.setOnClickListener(v -> {
            String page = (mLastUpdateResult != null && !mLastUpdateResult.pageUrl.isEmpty())
                    ? mLastUpdateResult.pageUrl : UpdateChecker.RELEASES_URL;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(page)));
            } catch (Exception e) {
                Toast.makeText(this, page, Toast.LENGTH_LONG).show();
            }
        });
        updRow2.addView(btnRel);
        updCard.addView(updRow2);
        mContentContainer.addView(updCard);

        // 3. General architecture card
        LinearLayout genCard = makeRowCard();
        TextView gt = new TextView(this);
        gt.setText(R.string.arch_card_title);
        gt.setTextColor(COL_TEXT);
        gt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        gt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        gt.setPadding(0, 0, 0, dp(4));
        genCard.addView(gt);

        addStatusLine(genCard, true, getString(R.string.arch_recomp_t), getString(R.string.arch_recomp_d));
        addStatusLine(genCard, true, getString(R.string.arch_vk_t), getString(R.string.arch_vk_d));
        addStatusLine(genCard, true, getString(R.string.arch_vfs_t), getString(R.string.arch_vfs_d));
        addStatusLine(genCard, true, getString(R.string.arch_input_t), getString(R.string.arch_input_d));
        mContentContainer.addView(genCard);

        // 3. Main repository & dependency repositories
        LinearLayout repoCard = makeRowCard();
        TextView rt = new TextView(this);
        rt.setText(R.string.repo_card_title);
        rt.setTextColor(COL_TEXT);
        rt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        rt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        rt.setPadding(0, 0, 0, dp(2));
        repoCard.addView(rt);

        TextView rs = new TextView(this);
        rs.setText(R.string.repo_card_sub);
        rs.setTextColor(COL_MUTED);
        rs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        rs.setPadding(0, 0, 0, dp(8));
        repoCard.addView(rs);

        addRepoRow(repoCard, getString(R.string.repo_dod3_t), getString(R.string.repo_dod3_d),
                "https://github.com/soyjxck/dod3-recomp", true);
        addRepoRow(repoCard, getString(R.string.repo_ps3fork_t), getString(R.string.repo_ps3fork_d),
                "https://github.com/soyjxck/ps3recomp", false);
        addRepoRow(repoCard, getString(R.string.repo_ps3orig_t), getString(R.string.repo_ps3orig_d),
                "https://github.com/sp00nznet/ps3recomp", false);
        addRepoRow(repoCard, "SDL2 & SDL_GameControllerDB", getString(R.string.repo_sdl_d),
                "https://github.com/libsdl-org/SDL", false);
        addRepoRow(repoCard, "SDL_GameControllerDB", getString(R.string.repo_gcdb_d),
                "https://github.com/mdqinc/SDL_GameControllerDB", false);
        addRepoRow(repoCard, "glslang · SPIRV-Tools · SPIRV-Cross", getString(R.string.repo_glsl_d),
                "https://github.com/KhronosGroup/glslang", false);
        addRepoRow(repoCard, "ps3libraries", getString(R.string.repo_ps3lib_d),
                "https://github.com/ps3dev/ps3libraries", false);
        addRepoRow(repoCard, "zlib & minimp3", getString(R.string.repo_zlib_d),
                "https://github.com/lieff/minimp3", false);

        mContentContainer.addView(repoCard);
    }

    private void addRepoRow(LinearLayout parent, String title, String desc, final String url, boolean primary) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(8), dp(12), dp(8));
        row.setBackground(makeRounded(
                primary ? Color.argb(150, 56, 22, 30) : Color.argb(100, 26, 26, 36),
                dp(8),
                primary ? COL_ACCENT2 : COL_BORDER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        TextView tvT = new TextView(this);
        tvT.setText((primary ? "★  " : "•  ") + title);
        tvT.setTextColor(primary ? Color.WHITE : COL_TEXT);
        tvT.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvT.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        left.addView(tvT);

        TextView tvD = new TextView(this);
        tvD.setText(desc);
        tvD.setTextColor(COL_MUTED);
        tvD.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        left.addView(tvD);

        TextView tvU = new TextView(this);
        tvU.setText(url);
        tvU.setTextColor(primary ? Color.rgb(255, 165, 172) : Color.rgb(138, 178, 245));
        tvU.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tvU.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        tvU.setPadding(0, dp(2), 0, 0);
        left.addView(tvU);

        row.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(this);
        badge.setText(primary ? R.string.repo_badge_primary : R.string.repo_badge_open);
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        badge.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        badge.setPadding(dp(8), dp(4), dp(8), dp(4));
        badge.setBackground(makeRounded(primary ? COL_ACCENT : Color.argb(145, 52, 52, 72), dp(6), COL_BORDER));
        row.addView(badge);

        row.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception e) {
                Toast.makeText(this, url, Toast.LENGTH_SHORT).show();
            }
        });
        parent.addView(row);
    }

    private void openSaveExportPicker() {
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
        String ts = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, "PDG3Android-Saves-" + ts + ".zip");
        startActivityForResult(intent, REQ_EXPORT_SAVES);
    }

    private void openSaveImportPicker() {
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
        if (SaveBackupHelper.isGameProcessRunning(this)) {
            Toast.makeText(this, getString(R.string.saves_import_running), Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        startActivityForResult(intent, REQ_IMPORT_SAVES);
    }

    private void showTrophiesDialog(TrophyPackReader.PackSummary pack) {
        if (!pack.loaded) {
            Toast.makeText(this, getString(R.string.files_trophies_missing), Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(14), dp(16), dp(12));

        TextView sub = new TextView(this);
        sub.setText(getString(R.string.trophy_dlg_sub,
                pack.unlockedCount, pack.items.size(),
                pack.platUnlocked, pack.goldUnlocked, pack.silverUnlocked, pack.bronzeUnlocked));
        sub.setTextColor(COL_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setPadding(0, 0, 0, dp(10));
        root.addView(sub);

        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        final int[] filter = { 0 }; // 0=all, 1=unlocked, 2=locked

        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        filters.setPadding(0, 0, 0, dp(10));
        String[] fLabels = {
                getString(R.string.trophy_filter_all),
                getString(R.string.trophy_filter_unlocked),
                getString(R.string.trophy_filter_locked)
        };
        TextView[] fBtns = new TextView[3];
        Runnable rebuildList = () -> {
            listBox.removeAllViews();
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
            for (TrophyPackReader.TrophyItem item : pack.items) {
                if (filter[0] == 1 && !item.unlocked) continue;
                if (filter[0] == 2 && item.unlocked) continue;

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setBackground(makeRounded(
                        item.unlocked ? Color.argb(170, 34, 34, 48) : Color.argb(110, 22, 22, 30),
                        dp(8),
                        item.unlocked ? COL_ACCENT : COL_BORDER));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(6);

                ImageView iv = new ImageView(this);
                byte[] png = TrophyPackReader.readIconPng(pack.trpFile, item.id);
                if (png != null && png.length > 0) {
                    Bitmap bmp = BitmapFactory.decodeByteArray(png, 0, png.length);
                    if (bmp != null) iv.setImageBitmap(bmp);
                }
                iv.setAlpha(item.unlocked ? 1.0f : 0.35f);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(42), dp(42));
                ilp.rightMargin = dp(10);
                row.addView(iv, ilp);

                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                String gradeLbl = "P".equals(item.grade) ? getString(R.string.trophy_grade_platinum)
                        : "G".equals(item.grade) ? getString(R.string.trophy_grade_gold)
                        : "S".equals(item.grade) ? getString(R.string.trophy_grade_silver)
                        : getString(R.string.trophy_grade_bronze);
                boolean hideDetails = item.hidden && !item.unlocked;
                TextView title = new TextView(this);
                title.setText("[" + gradeLbl + "] " + (hideDetails ? getString(R.string.trophy_hidden_name) : item.name));
                title.setTextColor(item.unlocked ? COL_TEXT : COL_MUTED);
                title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                title.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
                col.addView(title);

                TextView desc = new TextView(this);
                desc.setText(hideDetails ? getString(R.string.trophy_hidden_desc) : item.detail);
                desc.setTextColor(COL_MUTED);
                desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                col.addView(desc);

                if (item.unlocked && item.unlockedAtSec > 0) {
                    TextView dt = new TextView(this);
                    dt.setText(getString(R.string.trophy_unlocked_on, df.format(new Date(item.unlockedAtSec * 1000L))));
                    dt.setTextColor(COL_OK);
                    dt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                    col.addView(dt);
                }
                row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                listBox.addView(row, rlp);
            }
        };
        ScrollView sv = new ScrollView(this);
        sv.setNestedScrollingEnabled(true);
        sv.setScrollbarFadingEnabled(false);
        sv.addView(listBox);

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView b = new TextView(this);
            configureTogglePill(b, fLabels[i], i == 0);
            b.setOnClickListener(v -> {
                filter[0] = idx;
                for (int k = 0; k < 3; k++) stylePill(fBtns[k], k == idx);
                rebuildList.run();
                sv.scrollTo(0, 0);
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.rightMargin = dp(6);
            filters.addView(b, blp);
            fBtns[i] = b;
        }
        root.addView(filters);

        int listH = Math.max(dp(140), Math.min(dp(360),
                Math.round(getResources().getDisplayMetrics().heightPixels * 0.42f)));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, listH));
        rebuildList.run();

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.trophy_dlg_title))
                .setView(root)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    // ==================== FILE PICKER ====================
    private void openFilePicker(int reqCode) {
        if (!hasStoragePermission()) {
            requestStoragePermission();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, reqCode);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (requestCode == REQ_EXPORT_SAVES) {
            mBgExec.execute(() -> {
                SaveBackupHelper.Result res;
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    res = SaveBackupHelper.exportZip(mBaseDir, os);
                } catch (Throwable t) {
                    res = new SaveBackupHelper.Result();
                    res.errorKey = "io";
                }
                final SaveBackupHelper.Result fin = res;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this,
                            fin.ok ? getString(R.string.saves_export_ok, fin.fileCount)
                                   : getString("empty".equals(fin.errorKey) ? R.string.files_saves_empty : R.string.saves_export_err),
                            Toast.LENGTH_LONG).show();
                });
            });
            return;
        }
        if (requestCode == REQ_IMPORT_SAVES) {
            mBgExec.execute(() -> {
                SaveBackupHelper.Result res;
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    res = SaveBackupHelper.importZip(this, mBaseDir, is);
                } catch (Throwable t) {
                    res = new SaveBackupHelper.Result();
                    res.errorKey = "io";
                }
                final SaveBackupHelper.Result fin = res;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (fin.ok) {
                        selectTab(mActiveTab);
                        Toast.makeText(this, getString(R.string.saves_import_ok, fin.fileCount), Toast.LENGTH_LONG).show();
                    } else {
                        int msgId = "running".equals(fin.errorKey) ? R.string.saves_import_running
                                : "empty".equals(fin.errorKey) ? R.string.saves_import_empty
                                : "invalid".equals(fin.errorKey) ? R.string.saves_import_invalid
                                : R.string.saves_import_err;
                        Toast.makeText(this, getString(msgId), Toast.LENGTH_LONG).show();
                    }
                });
            });
            return;
        }
        if (requestCode == REQ_PICK_DRIVER) {
            final String fname = queryDisplayName(uri);
            if (!fname.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                Toast.makeText(this, getString(R.string.drv_err_ext), Toast.LENGTH_LONG).show();
                return;
            }
            Toast.makeText(this, getString(R.string.drv_installing), Toast.LENGTH_SHORT).show();
            mBgExec.execute(() -> {
                DriverManager.ImportResult res = DriverManager.importZip(this, uri);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    handleDriverImportResult(res);
                });
            });
            return;
        }
        final File destDir;
        if (requestCode == REQ_PICK_MOD) destDir = new File(mBaseDir, "mods");
        else if (requestCode == REQ_PICK_DLC) destDir = new File(mBaseDir, "dlc");
        else if (requestCode == REQ_PICK_BASE) destDir = mBaseDir;
        else return;

        final String fname = queryDisplayName(uri);
        final String lower = fname.toLowerCase();
        if (requestCode == REQ_PICK_BASE && !lower.endsWith(".iso") && !lower.endsWith(".pkg")) {
            Toast.makeText(this, getString(R.string.picker_err_base), Toast.LENGTH_LONG).show();
            return;
        }
        if (requestCode == REQ_PICK_DLC && !lower.endsWith(".pkg")) {
            Toast.makeText(this, getString(R.string.picker_err_dlc), Toast.LENGTH_LONG).show();
            return;
        }
        if (requestCode == REQ_PICK_MOD && !lower.endsWith(".pkg") && !lower.endsWith(".zip")) {
            Toast.makeText(this, getString(R.string.picker_err_mod), Toast.LENGTH_LONG).show();
            return;
        }

        Toast.makeText(this, getString(R.string.picker_copying, fname, destDir.getName()), Toast.LENGTH_LONG).show();

        mBgExec.execute(() -> {
            boolean ok = false;
            String errMsg = null;
            try {
                if (!destDir.exists()) destDir.mkdirs();
                File dst = new File(destDir, fname);
                File tmp = new File(destDir, fname + ".part");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    if (in != null) {
                        byte[] buf = new byte[256 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        ok = true;
                    }
                }
                if (ok && lower.endsWith(".pkg")) {
                    PkgMeta meta = readPkgMeta(tmp);
                    if (!meta.valid) {
                        ok = false;
                        errMsg = getString(R.string.picker_invalid_pkg);
                    }
                }
                if (ok) {
                    if (dst.exists()) dst.delete();
                    ok = tmp.renameTo(dst);
                } else if (tmp.exists()) {
                    tmp.delete();
                }
            } catch (Exception ignored) {
                ok = false;
            }
            final boolean doneOk = ok;
            final String failReason = errMsg;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (doneOk) {
                    if (requestCode == REQ_PICK_MOD) syncSpanishMenuLanguage();
                    mCachedScan = null;
                    refreshArchivesAsync(() -> {
                        if (mSetupOverlay != null && mSetupOverlay.getVisibility() == View.VISIBLE) {
                            populateSetupOverlay();
                        } else {
                            selectTab(mActiveTab);
                        }
                    });
                    Toast.makeText(this, getString(R.string.picker_installed, fname), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, failReason != null ? failReason : getString(R.string.picker_copy_err, fname), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private String queryDisplayName(Uri uri) {
        String name = null;
        try (Cursor c = getContentResolver().query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (Exception ignored) {}
        if (name == null || name.isEmpty()) {
            String p = uri.getLastPathSegment();
            name = (p != null && !p.isEmpty()) ? new File(p).getName() : getString(R.string.picker_fallback_filename);
        }
        return name.replaceAll("[/\\\\]", "_");
    }

    // ==================== UI HELPERS ====================
    private static void applyLauncherFont(View root) {
        if (root instanceof TextView) {
            TextView tv = (TextView) root;
            Typeface cur = tv.getTypeface();
            if (cur != Typeface.MONOSPACE) {
                int style = (cur != null && cur.isBold()) ? Typeface.BOLD : Typeface.NORMAL;
                tv.setTypeface(Typeface.SERIF, style);
            }
        } else if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyLauncherFont(vg.getChildAt(i));
            }
        }
    }

    private void addSectionHeader(String title, String sub) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(COL_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        tv.setTypeface(Typeface.SERIF, Typeface.BOLD);
        mContentContainer.addView(tv);

        TextView ts = new TextView(this);
        ts.setText(sub);
        ts.setTextColor(COL_MUTED);
        ts.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        ts.setPadding(0, dp(2), 0, dp(12));
        mContentContainer.addView(ts);
    }

    private LinearLayout makeRowCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(10), dp(14), dp(10));
        card.setBackground(makeRounded(Color.argb(130, 28, 28, 38), dp(10), COL_BORDER));
        card.setElevation(dp(3));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);
        return card;
    }

    interface StrCallback { void onSelect(String val); }
    interface BoolCallback { void onToggle(boolean val); }

    private void addChoiceRow(String title, String desc, String[] labels, String[] values, String current, StrCallback cb) {
        LinearLayout card = makeRowCard();
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(COL_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        card.addView(tv);

        TextView td = new TextView(this);
        td.setText(desc);
        td.setTextColor(COL_MUTED);
        td.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        td.setPadding(0, dp(1), 0, dp(8));
        card.addView(td);

        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] btns = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView p = new TextView(this);
            boolean sel = values[i].equalsIgnoreCase(current);
            configureTogglePill(p, labels[i], sel);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            plp.rightMargin = dp(6);
            p.setOnClickListener(v -> {
                for (int k = 0; k < btns.length; k++) stylePill(btns[k], k == idx);
                cb.onSelect(values[idx]);
            });
            pills.addView(p, plp);
            btns[i] = p;
        }
        HorizontalScrollView pillsScroll = new HorizontalScrollView(this);
        pillsScroll.setHorizontalScrollBarEnabled(false);
        pillsScroll.addView(pills);
        card.addView(pillsScroll);
        mContentContainer.addView(card);
    }

    private void configureTogglePill(TextView p, String text, boolean active) {
        p.setText(text);
        p.setGravity(Gravity.CENTER);
        p.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        p.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        p.setPadding(dp(12), dp(6), dp(12), dp(6));
        stylePill(p, active);
    }

    private void stylePill(TextView p, boolean active) {
        p.setTextColor(active ? Color.WHITE : COL_MUTED);
        p.setBackground(makeRippleRounded(
                active ? COL_ACCENT : Color.argb(145, 44, 44, 60),
                dp(7),
                active ? COL_ACCENT2 : COL_BORDER));
    }

    private void addSwitchRow(String title, String desc, boolean initial, BoolCallback cb) {
        LinearLayout card = makeRowCard();
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(COL_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        left.addView(tv);

        TextView td = new TextView(this);
        td.setText(desc);
        td.setTextColor(COL_MUTED);
        td.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        left.addView(td);

        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        llp.rightMargin = dp(10);
        card.addView(left, llp);

        LinearLayout toggleBox = new LinearLayout(this);
        toggleBox.setOrientation(LinearLayout.HORIZONTAL);
        final TextView bOff = new TextView(this);
        final TextView bOn  = new TextView(this);
        configureTogglePill(bOff, getString(R.string.opt_off), !initial);
        configureTogglePill(bOn, getString(R.string.opt_on), initial);

        LinearLayout.LayoutParams pOffLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pOffLp.rightMargin = dp(6);

        bOff.setOnClickListener(v -> {
            stylePill(bOff, true);
            stylePill(bOn, false);
            cb.onToggle(false);
        });
        bOn.setOnClickListener(v -> {
            stylePill(bOff, false);
            stylePill(bOn, true);
            cb.onToggle(true);
        });
        toggleBox.addView(bOff, pOffLp);
        toggleBox.addView(bOn);
        card.addView(toggleBox);
        mContentContainer.addView(card);
    }

    private void addStatusLine(LinearLayout parent, boolean ok, String title, String detail) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        TextView icon = new TextView(this);
        icon.setText(ok ? "✓" : "✗");
        icon.setTextColor(ok ? COL_OK : COL_WARN);
        icon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        icon.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(20), LinearLayout.LayoutParams.WRAP_CONTENT);
        row.addView(icon, ilp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(COL_TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        col.addView(t);

        TextView d = new TextView(this);
        d.setText(detail);
        d.setTextColor(COL_MUTED);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        col.addView(d);

        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row);
    }

    private void addInfoLine(LinearLayout parent, String k, String v) {
        TextView tv = new TextView(this);
        tv.setText(k + ":  " + v);
        tv.setTextColor(COL_MUTED);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setPadding(0, dp(3), 0, dp(3));
        parent.addView(tv);
    }

    private TextView makeActionButton(String label) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setBackground(makeRippleRounded(Color.argb(180, 70, 70, 92), dp(8), COL_BORDER));
        b.setElevation(dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView makeAccentButton(String label) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setBackground(makeRippleRounded(COL_ACCENT, dp(8), COL_ACCENT2));
        b.setElevation(dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        b.setLayoutParams(lp);
        return b;
    }

    private Drawable makeRippleRounded(int fill, int radius, int stroke) {
        GradientDrawable content = makeRounded(fill, radius, stroke);
        return new RippleDrawable(ColorStateList.valueOf(Color.argb(64, 255, 255, 255)), content, null);
    }

    private void styleMaterialSeekBar(SeekBar sb) {
        sb.setSplitTrack(false);
        sb.setProgressTintList(ColorStateList.valueOf(COL_ACCENT));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(Color.argb(120, 120, 120, 145)));
        sb.setThumbTintList(ColorStateList.valueOf(Color.rgb(229, 57, 65)));
        sb.setPadding(dp(4), dp(8), dp(4), dp(6));
    }

    private GradientDrawable makeRounded(int fill, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radius);
        if (stroke != Color.TRANSPARENT) d.setStroke(dp(1), stroke);
        return d;
    }

    private String formatBytes(long b) {
        if (b >= (1024L * 1024L * 1024L)) {
            return String.format("%.2f GB", b / (1024.0 * 1024.0 * 1024.0));
        }
        if (b >= (1024L * 1024L)) {
            return String.format("%.1f MB", b / (1024.0 * 1024.0));
        }
        return String.format("%d KB", Math.max(1L, b / 1024L));
    }

    private void checkUpdatesAsync(final boolean manual) {
        if (mUpdateChecking) return;
        mUpdateChecking = true;
        if (manual && mActiveTab == 7) selectTab(7);
        final String curVer = getAppVersion();
        mNetExec.execute(() -> {
            UpdateChecker.Result res = UpdateChecker.checkLatest(this, curVer);
            mLastUpdateResult = res;
            mUpdateChecking = false;
            if (res.ok) {
                mPrefs.edit().putLong("last_update_check_ms", System.currentTimeMillis()).apply();
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (mActiveTab == 7) selectTab(7);
                if (res.ok && res.updateAvailable) {
                    if (!mUpdateDialogShowing && (manual || !mCrashDialogShowing)) {
                        showUpdateAvailableDialog(res);
                    }
                } else if (manual && res.ok) {
                    Toast.makeText(this,
                            getString(R.string.upd_toast_up_to_date, curVer, res.latestTag),
                            Toast.LENGTH_SHORT).show();
                } else if (manual && !res.errorMsg.isEmpty()) {
                    Toast.makeText(this, res.errorMsg, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private ScrollView createReleaseNotesScrollView(String rawNotes) {
        String notes = rawNotes != null ? rawNotes.trim() : "";
        if (notes.length() > 8000) {
            notes = notes.substring(0, 8000).trim() + "\n...";
        }
        if (notes.isEmpty()) {
            notes = getString(R.string.upd_dlg_no_notes);
        }

        ScrollView sc = new ScrollView(this);
        sc.setBackground(makeRounded(Color.rgb(10, 10, 14), dp(8), COL_BORDER));
        sc.setPadding(dp(12), dp(10), dp(12), dp(10));

        TextView notesTv = new TextView(this);
        float density = getResources().getDisplayMetrics().density;
        notesTv.setText(MarkdownRenderer.render(notes, density));
        notesTv.setTextColor(Color.rgb(225, 223, 232));
        notesTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        notesTv.setLineSpacing(dp(2), 1.15f);
        notesTv.setLinkTextColor(Color.rgb(255, 138, 143));
        notesTv.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        sc.addView(notesTv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        return sc;
    }

    private void showUpdateAvailableDialog(final UpdateChecker.Result res) {
        if (mUpdateDialogShowing || res == null || !res.updateAvailable) return;
        mUpdateDialogShowing = true;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(12));
        box.setBackground(makeRounded(Color.rgb(18, 18, 25), dp(12), COL_ACCENT2));

        TextView title = new TextView(this);
        title.setText(R.string.upd_dlg_title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        box.addView(title);

        TextView sub = new TextView(this);
        sub.setText(getString(R.string.upd_dlg_sub, getAppVersion(), res.latestTag));
        sub.setTextColor(COL_TEXT);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setPadding(0, dp(4), 0, dp(6));
        box.addView(sub);

        TextView notesHdr = new TextView(this);
        notesHdr.setText(R.string.upd_dlg_whats_new_hdr);
        notesHdr.setTextColor(COL_TEXT);
        notesHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        notesHdr.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        notesHdr.setPadding(0, 0, 0, dp(4));
        box.addView(notesHdr);

        ScrollView sc = createReleaseNotesScrollView(res.notes);
        box.addView(sc, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView hint = new TextView(this);
        hint.setText(R.string.upd_dlg_later_hint);
        hint.setTextColor(COL_MUTED);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hint.setPadding(0, dp(6), 0, dp(10));
        box.addView(hint);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END);

        TextView btnLater = makeActionButton(getString(R.string.upd_btn_later));
        btnLater.setSingleLine(true);
        ((LinearLayout.LayoutParams) btnLater.getLayoutParams()).rightMargin = dp(8);
        btns.addView(btnLater);

        TextView btnInstall = makeAccentButton(getString(
                res.hasApkAsset ? R.string.upd_btn_dl_install : R.string.upd_btn_open_releases));
        btnInstall.setSingleLine(true);
        btns.addView(btnInstall);
        box.addView(btns);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(box)
                .create();
        applyLauncherFont(box);
        btnLater.setOnClickListener(v -> dialog.dismiss());
        btnInstall.setOnClickListener(v -> {
            dialog.dismiss();
            startApkDownloadAndInstall(res);
        });
        dialog.setOnDismissListener(d -> mUpdateDialogShowing = false);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int dlgW = Math.min(dp(560), (int) (dm.widthPixels * 0.90f));
            int dlgH = Math.min(dp(390), (int) (dm.heightPixels * 0.88f));
            dialog.getWindow().setLayout(dlgW, dlgH);
        }
    }

    private void showReleaseNotesDialog(final UpdateChecker.Result res) {
        if (res == null) return;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(12));
        box.setBackground(makeRounded(Color.rgb(18, 18, 25), dp(12), COL_ACCENT2));

        TextView title = new TextView(this);
        title.setText(getString(R.string.upd_notes_title, res.latestTag));
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        box.addView(title);

        if (res.releaseTitle != null && !res.releaseTitle.isEmpty() && !res.releaseTitle.equals(res.latestTag)) {
            TextView sub = new TextView(this);
            sub.setText(res.releaseTitle);
            sub.setTextColor(COL_MUTED);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            sub.setPadding(0, dp(3), 0, dp(8));
            box.addView(sub);
        } else {
            TextView spacer = new TextView(this);
            spacer.setText(R.string.upd_notes_sub_default);
            spacer.setTextColor(COL_MUTED);
            spacer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            spacer.setPadding(0, dp(3), 0, dp(8));
            box.addView(spacer);
        }

        ScrollView sc = createReleaseNotesScrollView(res.notes);
        box.addView(sc, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END);
        LinearLayout.LayoutParams btnBarLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnBarLp.topMargin = dp(10);

        TextView btnClose = makeActionButton(getString(R.string.btn_close));
        btnClose.setSingleLine(true);
        btns.addView(btnClose);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(box)
                .create();
        applyLauncherFont(box);
        btnClose.setOnClickListener(v -> dialog.dismiss());

        if (res.updateAvailable) {
            ((LinearLayout.LayoutParams) btnClose.getLayoutParams()).rightMargin = dp(8);
            TextView btnInstall = makeAccentButton(getString(
                    res.hasApkAsset ? R.string.upd_btn_dl_install : R.string.upd_btn_open_releases));
            btnInstall.setSingleLine(true);
            btnInstall.setOnClickListener(v -> {
                dialog.dismiss();
                startApkDownloadAndInstall(res);
            });
            btns.addView(btnInstall);
        }

        box.addView(btns, btnBarLp);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int dlgW = Math.min(dp(560), (int) (dm.widthPixels * 0.90f));
            int dlgH = Math.min(dp(390), (int) (dm.heightPixels * 0.88f));
            dialog.getWindow().setLayout(dlgW, dlgH);
        }
    }

    private void startApkDownloadAndInstall(final UpdateChecker.Result res) {
        if (res == null) return;
        if (!res.hasApkAsset || res.downloadUrl.isEmpty()) {
            String page = (res.pageUrl != null && !res.pageUrl.isEmpty()) ? res.pageUrl : UpdateChecker.RELEASES_URL;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(page)));
            } catch (Exception e) {
                Toast.makeText(this, page, Toast.LENGTH_LONG).show();
            }
            return;
        }

        String rawName = (res.apkFileName != null && !res.apkFileName.trim().isEmpty())
                ? res.apkFileName.trim()
                : ("PDG3Android-" + res.latestTag + ".apk");
        String safeName = rawName.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (!safeName.toLowerCase(Locale.ROOT).endsWith(".apk")) {
            safeName = safeName + ".apk";
        }

        mUpdateDownloadCancelled = false;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(12));
        box.setBackground(makeRounded(Color.rgb(18, 18, 25), dp(12), COL_ACCENT2));

        TextView title = new TextView(this);
        title.setText(R.string.upd_dl_title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        box.addView(title);

        TextView sub = new TextView(this);
        sub.setText(res.latestTag + " · " + safeName);
        sub.setTextColor(COL_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sub.setPadding(0, dp(3), 0, dp(10));
        box.addView(sub);

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        bar.setProgressTintList(ColorStateList.valueOf(COL_ACCENT2));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        barLp.bottomMargin = dp(8);
        box.addView(bar, barLp);

        TextView progressTv = new TextView(this);
        progressTv.setText(R.string.upd_dl_connecting);
        progressTv.setTextColor(COL_TEXT);
        progressTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        progressTv.setPadding(0, 0, 0, dp(10));
        box.addView(progressTv);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END);
        TextView btnCancel = makeActionButton(getString(R.string.btn_cancel));
        btnCancel.setSingleLine(true);
        btns.addView(btnCancel);
        box.addView(btns);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(box)
                .setCancelable(false)
                .create();
        applyLauncherFont(box);
        dlg.setCanceledOnTouchOutside(false);
        btnCancel.setOnClickListener(v -> {
            mUpdateDownloadCancelled = true;
            btnCancel.setEnabled(false);
            progressTv.setText(R.string.upd_dl_cancelling);
        });
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int dlgW = Math.min(dp(460), (int) (dm.widthPixels * 0.84f));
            dlg.getWindow().setLayout(dlgW, WindowManager.LayoutParams.WRAP_CONTENT);
        }

        final File destFile = new File(ApkFileProvider.getUpdatesDir(this), safeName);
        mNetExec.execute(() -> {
            try {
                File downloaded = UpdateChecker.downloadApk(this, res.downloadUrl, destFile, new UpdateChecker.DownloadListener() {
                    @Override
                    public void onProgress(long downloadedBytes, long totalBytes) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed() || !dlg.isShowing()) return;
                            double dlMb = downloadedBytes / (1024.0 * 1024.0);
                            if (totalBytes > 0L) {
                                int pct = (int) Math.min(100L, (downloadedBytes * 100L) / totalBytes);
                                double totMb = totalBytes / (1024.0 * 1024.0);
                                bar.setIndeterminate(false);
                                bar.setProgress(pct);
                                progressTv.setText(String.format(Locale.US, "%.1f MB / %.1f MB (%d%%)", dlMb, totMb, pct));
                            } else {
                                bar.setIndeterminate(true);
                                progressTv.setText(getString(R.string.upd_dl_mb_progress, dlMb));
                            }
                        });
                    }

                    @Override
                    public boolean isCancelled() {
                        return mUpdateDownloadCancelled || isFinishing() || isDestroyed();
                    }
                });
                runOnUiThread(() -> {
                    if (dlg.isShowing()) dlg.dismiss();
                    if (isFinishing() || isDestroyed()) return;
                    if (downloaded == null || mUpdateDownloadCancelled) {
                        Toast.makeText(this, getString(R.string.upd_dl_cancelled_toast), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    installDownloadedApk(downloaded);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (dlg.isShowing()) dlg.dismiss();
                    if (isFinishing() || isDestroyed()) return;
                    String msg = (e.getMessage() != null && !e.getMessage().isEmpty())
                            ? e.getMessage() : getString(R.string.upd_dl_error_default);
                    Toast.makeText(this, getString(R.string.upd_dl_error_toast, msg), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void installDownloadedApk(File apkFile) {
        if (apkFile == null || !apkFile.isFile()) {
            Toast.makeText(this, getString(R.string.upd_apk_missing), Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
            mPendingInstallApk = apkFile;
            Toast.makeText(this,
                    getString(R.string.upd_apk_perm_toast),
                    Toast.LENGTH_LONG).show();
            try {
                Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName()));
                startActivity(permIntent);
            } catch (Exception e) {
                mPendingInstallApk = null;
                Toast.makeText(this, getString(R.string.upd_apk_perm_open_err), Toast.LENGTH_LONG).show();
            }
            return;
        }
        launchApkInstaller(apkFile);
    }

    private void launchApkInstaller(File apkFile) {
        try {
            Uri uri = ApkFileProvider.getUriForFile(apkFile);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.upd_apk_installer_err), Toast.LENGTH_LONG).show();
        }
    }

    private void checkPendingCrashAsync() {
        mBgExec.execute(() -> {
            CrashReporter.PendingCrash pending = CrashReporter.checkPendingCrash(this, mBaseDir);
            if (pending == null || pending.report == null || pending.report.trim().isEmpty()) return;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || mCrashDialogShowing) return;
                showCrashReportDialog(pending.report, pending.exitTs, true);
            });
        });
    }

    private void showCrashReportDialog(final String report, final long exitTs, final boolean requireAck) {
        if (mCrashDialogShowing || report == null || report.trim().isEmpty()) return;
        mCrashDialogShowing = true;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(12));
        box.setBackground(makeRounded(Color.rgb(18, 18, 25), dp(12), COL_ACCENT2));

        TextView title = new TextView(this);
        title.setText(requireAck ? R.string.crash_dlg_title_ack : R.string.crash_dlg_title_diag);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        box.addView(title);

        TextView sub = new TextView(this);
        sub.setText(requireAck ? R.string.crash_dlg_sub_ack : R.string.crash_dlg_sub_diag);
        sub.setTextColor(COL_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sub.setPadding(0, dp(3), 0, dp(10));
        box.addView(sub);

        ScrollView sc = new ScrollView(this);
        sc.setBackground(makeRounded(Color.rgb(10, 10, 14), dp(8), COL_BORDER));
        sc.setPadding(dp(10), dp(8), dp(10), dp(8));

        TextView logTv = new TextView(this);
        logTv.setText(report);
        logTv.setTextColor(Color.rgb(225, 223, 232));
        logTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        logTv.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        logTv.setTextIsSelectable(true);
        sc.addView(logTv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        box.addView(sc, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END);
        LinearLayout.LayoutParams btnBarLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnBarLp.topMargin = dp(10);

        TextView btnCopy = makeActionButton(getString(R.string.crash_btn_copy));
        btnCopy.setSingleLine(true);
        ((LinearLayout.LayoutParams) btnCopy.getLayoutParams()).rightMargin = dp(8);
        btnCopy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("PDG3Android Error", report));
                Toast.makeText(this, getString(R.string.crash_toast_copied), Toast.LENGTH_SHORT).show();
            }
        });
        btns.addView(btnCopy);

        TextView btnSave = makeActionButton(getString(R.string.crash_btn_save));
        btnSave.setSingleLine(true);
        ((LinearLayout.LayoutParams) btnSave.getLayoutParams()).rightMargin = dp(8);
        btnSave.setOnClickListener(v -> mBgExec.execute(() -> {
            File saved = CrashReporter.saveReportToTxt(this, mBaseDir, report, "crash");
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (saved != null) {
                    Toast.makeText(this, getString(R.string.toast_saved_to, saved.getAbsolutePath()), Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, getString(R.string.crash_toast_save_fail), Toast.LENGTH_LONG).show();
                }
            });
        }));
        btns.addView(btnSave);

        TextView btnClose = makeAccentButton(getString(R.string.btn_close));
        btnClose.setSingleLine(true);
        btns.addView(btnClose);
        box.addView(btns, btnBarLp);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(box)
                .create();
        applyLauncherFont(box);
        btnClose.setOnClickListener(v -> dialog.dismiss());
        dialog.setOnDismissListener(d -> {
            mCrashDialogShowing = false;
            if (requireAck) CrashReporter.acknowledgeCrash(this, exitTs);
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int dlgW = Math.min(dp(560), (int) (dm.widthPixels * 0.90f));
            int dlgH = Math.min(dp(340), (int) (dm.heightPixels * 0.88f));
            dialog.getWindow().setLayout(dlgW, dlgH);
        }
    }

    private void launchGame() {
        if (!hasStoragePermission()) {
            Toast.makeText(this, getString(R.string.launch_err_perm), Toast.LENGTH_LONG).show();
            requestStoragePermission();
            return;
        }
        mCachedScan = scanArchives();
        ArchiveScan s = mCachedScan;
        if (!isMandatoryReady(s)) {
            Toast.makeText(this, getString(R.string.launch_err_missing, mBaseDir.getAbsolutePath()),
                    Toast.LENGTH_LONG).show();
            showSetupGuide(false);
            return;
        }
        CrashReporter.markGameSessionStart(this);
        Intent i = new Intent(this, Dod3Activity.class);
        i.putExtra("pad_template", mPrefs.getString("pad_template", "actions"));
        i.putExtra("pad_visible", mPrefs.getBoolean("pad_visible", true));
        i.putExtra("pad_opacity", mPrefs.getInt("pad_opacity", 75));
        i.putExtra("fps_hud", mPrefs.getBoolean("fps_hud", true));
        i.putExtra("perf_style", mPrefs.getInt("perf_style", Dod3Activity.PERF_STYLE_BAR));
        i.putExtra("perf_pos", mPrefs.getInt("perf_pos", Dod3Activity.PERF_POS_LEFT));
        i.putExtra("perf_size", mPrefs.getInt("perf_size", 1));
        i.putExtra("perf_bg_opacity", mPrefs.getInt("perf_bg_opacity", 65));
        i.putExtra("perf_show_frametime", mPrefs.getBoolean("perf_show_frametime", true));
        i.putExtra("perf_show_cpu", mPrefs.getBoolean("perf_show_cpu", true));
        i.putExtra("perf_show_gpu", mPrefs.getBoolean("perf_show_gpu", true));
        i.putExtra("perf_show_ram", mPrefs.getBoolean("perf_show_ram", true));
        i.putExtra("perf_show_temp", mPrefs.getBoolean("perf_show_temp", true));
        String selDriverId = DriverManager.getSelectedDriverId(mPrefs);
        DriverManager.DriverInfo drv = DriverManager.findDriverById(this, selDriverId);
        if (drv != null && drv.dir != null) {
            i.putExtra("custom_driver_id", drv.id);
            i.putExtra("custom_driver_dir", drv.dir.getAbsolutePath());
            i.putExtra("custom_driver_lib", drv.libraryName);
            i.putExtra("custom_driver_label", drv.name);
        } else {
            i.putExtra("custom_driver_id", DriverManager.ID_SYSTEM);
            i.putExtra("custom_driver_dir", "");
            i.putExtra("custom_driver_lib", "");
            i.putExtra("custom_driver_label", "System");
        }
        i.putExtra("adreno_turbo", mPrefs.getBoolean(DriverManager.PREF_ADRENO_TURBO, false));
        i.putExtra("turnip_sysmem", mPrefs.getBoolean(DriverManager.PREF_TURNIP_SYSMEM, false));
        startActivity(i);
    }
}
