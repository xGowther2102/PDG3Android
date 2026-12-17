package com.pdg3android.xgowther2102;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Dynamic PC-style Launcher for Drakengard 3 Recompiled (Android).
 * Reads/writes dod3.ini directly, parses ISO/PKG headers in /sdcard/Drakengard3/,
 * separates optional Mods from Required/DLC Game Files, and exposes full PC settings.
 */
public class LauncherActivity extends Activity {

    private ConsoleTheme.Palette mTheme = ConsoleTheme.palette(ConsoleTheme.PALETTE_CRIMSON);
    private int COL_BG      = 0xFF0A0A0C;
    private int COL_CARD    = 0xEB111116;
    private int COL_SIDEBAR = 0xF5111116;
    private int COL_ACCENT  = 0xFFBE123C;
    private int COL_ACCENT2 = 0xFFE11D48;
    private int COL_TEXT    = 0xFFF4EFE6;
    private int COL_MUTED   = 0xFF9CA3AF;
    private int COL_BORDER  = 0x2EFFFFFF;
    private int COL_OK      = 0xFF4ADE80;
    private int COL_WARN    = 0xFFFBBF24;
    private int COL_IVORY   = 0xFFF2ECE1;
    private int COL_INK     = 0xFF0E0E12;

    private static final int TAB_PLAY     = 0;
    private static final int TAB_SETTINGS = 1;
    private static final int TAB_PAD      = 2;
    private static final int TAB_TROPHIES = 3;
    private static final int TAB_FILES    = 4;
    private static final int TAB_INFO     = 5;

    private static final int REQ_PICK_MOD     = 1001;
    private static final int REQ_PICK_BASE    = 1002;
    private static final int REQ_PICK_DLC     = 1003;
    private static final int REQ_EXPORT_SAVES = 1004;
    private static final int REQ_IMPORT_SAVES = 1005;
    private static final int REQ_PICK_DRIVER  = 1006;
    private static final int REQ_EXPORT_SHADERS = 1007;
    private static final int REQ_IMPORT_SHADERS = 1008;
    private static final int REQ_POST_NOTIFICATIONS = 1009;
    private static final int REQ_EXPORT_PROFILE = 1010;
    private static final int REQ_IMPORT_PROFILE = 1011;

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
    private ScrollView mSettingsDetailScroll;
    private LinearLayout mCtrlFreeCamRow;
    private FrameLayout mStageContainer;
    private View mCurrentSceneView;
    private ImageView mBackdrop;
    private TextView[] mNavButtons;
    private TextView mStatusChipGame;
    private TextView mQuickPlayBtn;
    private TextView mShoulderLeftTv;
    private TextView mShoulderRightTv;
    private TextView mBottomHintTv;
    private TextView mBottomPromptTv;
    private TextView mPresetDescView;
    private ControllerPreviewView mCtrlPreview;
    private TextView mCtrlPreviewTitle;
    private final Map<String, TextView> mPresetButtons = new LinkedHashMap<>();
    private int mActiveTab = 0;
    private int mSelectedHomeTile = 0;
    private int mSettingsCategory = 0; // 0=Gfx+Presets, 1=Scene+RAM, 2=PerfHUD, 3=System+Theme, 4=Cheats, 5=Drivers
    private int mInfoCategory = 0;     // 0=Resumen, 1=Zero, 2=Actualizaciones, 3=Arquitectura, 4=Créditos, 5=Legal, 6=Glosario
    private int mGlossaryCatFilter = GraphicsGlossary.CAT_GRAPHICS;
    private int mFilesSubTab = 0;      // 0=Base+DLCs+Diag+Saves, 1=Mods
    private int mModFilter = 0;        // 0=All, 1=Active, 2=Inactive, 3=Spanish
    private int mDlcFilter = 0;        // 0=All, 1=Story, 2=Voices/BGM, 3=Outfits/Weapons
    private int mTrophyFilter = 0;     // 0=All, 1=Unlocked, 2=Locked
    private volatile TrophyPackReader.PackSummary mCachedTrophies;
    private volatile boolean mTrophiesLoading = false;
    private TextView[] mHomeTileCards;
    private LinearLayout mHeroTextCol;
    private TextView mHeroBadgeTv;
    private TextView mHeroTitleTv;
    private TextView mHeroDescTv;
    private TextView mHeroMetaTv;
    private TextView mHeroCtaBtn;
    private ImageView mHeroBgA;
    private ImageView mHeroBgB;
    private boolean mHeroUseA = true;
    private int mHeroCurrentDrawableRes = 0;

    private static final int QUICK_ONBOARD_VERSION = 70;

    private FrameLayout mSetupOverlay;
    private LinearLayout mSetupStepperRow;
    private LinearLayout mSetupCardsContainer;
    private TextView mSetupStatusView;
    private TextView mSetupBackBtn;
    private TextView mSetupFinishBtn;
    private int mSetupStep = 0;
    private boolean mSetupManualOpen = false;
    private FrameLayout mQuickNewOverlay;
    private LinearLayout mQuickNewBody;
    private boolean mQuickNewManualOpen = false;
    private FrameLayout mQuickInfoOverlay;
    private LinearLayout mQuickInfoBody;
    private boolean mCrashDialogShowing = false;
    private boolean mDriverGuardDialogShown = false;
    private int mDriverRepoFilter = 0; // 0=Recommended, 1=Adreno, 2=Mali, 3=All
    private volatile boolean mUpdateDialogShowing = false;
    private volatile boolean mUpdateDownloadCancelled = false;
    private volatile File mPendingInstallApk = null;
    private boolean mKeepBgmOnRecreate = false;

    private static final int TAG_PAD_WIRED = 0x7F0F1001;
    private static final int TAG_NO_PAD_FOCUS = 0x7F0F1002;
    private boolean mLastInputFromGamepad = false;
    private int mStickLastDir = 0;
    private long mStickNextRepeatMs = 0L;
    private long mLastFocusSfxMs = 0L;
    private boolean mSuppressFocusSfx = false;

    private void recreateKeepingBgm() {
        mKeepBgmOnRecreate = true;
        recreate();
    }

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
        boolean enabled = true;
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
                } else if (n.endsWith(".PKG") || (inDlcDir && n.endsWith(".PKG.DISABLED"))) {
                    PkgMeta meta = readPkgMeta(f);
                    if (!meta.valid) continue;
                    String cidU = meta.contentId.toUpperCase();
                    if (!n.endsWith(".DISABLED") && !meta.debug && (cidU.contains("DOD3PATCH") || cidU.contains("BLUS31197"))) {
                        if (depth == 0 && s.updatePkg == null) {
                            s.updatePkg = f;
                        } else if (depth > 0) {
                            s.misplacedNotes.add(getString(R.string.misplaced_update, f.getName()));
                        }
                    } else if (!meta.debug && cidU.contains("NPUB31251")) {
                        if (inDlcDir) {
                            DlcEntry d = new DlcEntry();
                            d.file = f;
                            d.enabled = !n.endsWith(".DISABLED");
                            d.id = knownDlcId(cidU);
                            String cleanFn = f.getName();
                            if (cleanFn.toLowerCase(Locale.ROOT).endsWith(".disabled")) {
                                cleanFn = cleanFn.substring(0, cleanFn.length() - ".disabled".length());
                            }
                            String friendly = knownDlcName(cidU);
                            d.name = friendly != null ? friendly : cleanFn;
                            s.dlcs.add(d);
                        } else {
                            s.misplacedNotes.add(getString(R.string.misplaced_dlc, f.getName()));
                        }
                    } else if (!n.endsWith(".DISABLED") && (meta.debug || inModsDir)) {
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

    private void applyThemePalette() {
        mTheme = ConsoleTheme.currentPalette(this);
        COL_BG      = mTheme.bg;
        COL_CARD    = mTheme.panel;
        COL_SIDEBAR = mTheme.panelSolid;
        COL_ACCENT  = mTheme.accent;
        COL_ACCENT2 = mTheme.accentBright;
        COL_TEXT    = mTheme.text;
        COL_MUTED   = mTheme.muted;
        COL_BORDER  = mTheme.border;
        COL_OK      = mTheme.ok;
        COL_WARN    = mTheme.warn;
        COL_IVORY   = mTheme.ivory;
        COL_INK     = mTheme.ink;
    }

    private boolean isSpanishUi() {
        try {
            Locale loc = getResources().getConfiguration().getLocales().get(0);
            return loc != null && "es".equalsIgnoreCase(loc.getLanguage());
        } catch (Throwable ignored) {
            return true;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("active_tab", mActiveTab);
        outState.putInt("settings_cat", mSettingsCategory);
        outState.putInt("info_cat", mInfoCategory);
        outState.putInt("home_tile", mSelectedHomeTile);
        outState.putBoolean("quick_new_open",
                mQuickNewOverlay != null && mQuickNewOverlay.getVisibility() == View.VISIBLE);
        outState.putBoolean("quick_new_manual", mQuickNewManualOpen);
        outState.putBoolean("quick_info_open",
                mQuickInfoOverlay != null && mQuickInfoOverlay.getVisibility() == View.VISIBLE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashReporter.install(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUI();

        mBaseDir = new File("/sdcard/Drakengard3");
        mPrefs = getSharedPreferences("dod3_android", MODE_PRIVATE);
        UiSfxPlayer.init(this);
        applyThemePalette();
        ensureDrakengardFolders();
        mIni = new IniStore(new File(mBaseDir, "dod3.ini"));

        if (hasStoragePermission()) {
            boolean dirty = false;
            if (mIni.get("RSX_DISPLAY", "").isEmpty()) { mIni.setInMemory("RSX_DISPLAY", "borderless"); dirty = true; }
            if (mIni.get("DOD3_LAUNCHER", "").isEmpty()) { mIni.setInMemory("DOD3_LAUNCHER", "0"); dirty = true; }
            if (dirty) mIni.save();
        }

        UpdateNotifier.ensureChannel(this);
        Intent launchIntent = getIntent();
        boolean openUpdatesFromNotif = launchIntent != null
                && launchIntent.getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATES, false);

        int initialTab = (savedInstanceState != null) ? savedInstanceState.getInt("active_tab", 0) : 0;
        if (initialTab < 0 || initialTab > TAB_INFO) initialTab = 0;
        mSettingsCategory = (savedInstanceState != null) ? savedInstanceState.getInt("settings_cat", 0) : 0;
        mInfoCategory = (savedInstanceState != null) ? savedInstanceState.getInt("info_cat", 0) : 0;
        mSelectedHomeTile = (savedInstanceState != null) ? savedInstanceState.getInt("home_tile", 0) : 0;
        if (openUpdatesFromNotif) {
            initialTab = TAB_INFO;
            mInfoCategory = 2;
        }

        buildRootUI();
        selectTabInternal(initialTab, false);
        if (needsMandatorySetup(getScan())) {
            if (mPrefs != null) mPrefs.edit().putBoolean("support_notice_v074_shown", true).apply();
            showSetupGuide(false);
        } else if (savedInstanceState != null && savedInstanceState.getBoolean("quick_new_open", false)) {
            showQuickNewVersionOverlay(savedInstanceState.getBoolean("quick_new_manual", false));
        } else if (savedInstanceState != null && savedInstanceState.getBoolean("quick_info_open", false)) {
            showQuickInfoOverlay();
        }
        if (openUpdatesFromNotif) {
            checkUpdatesAsync(true);
        } else if (savedInstanceState == null && mPrefs.getBoolean("auto_update_check", true)) {
            checkUpdatesAsync(false);
        }
        if (savedInstanceState == null && !needsMandatorySetup(getScan())) {
            getWindow().getDecorView().postDelayed(this::maybeShowNotificationOptInDialog, 450);
        }
        refreshTrophiesAsync();
        handleAutoRestartIntent(launchIntent);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATES, false)) {
            mInfoCategory = 2;
            selectTabInternal(TAB_INFO, false);
            checkUpdatesAsync(true);
        }
        handleAutoRestartIntent(intent);
    }

    private void handleAutoRestartIntent(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(Dod3Activity.EXTRA_RESTART_GAME, false)) return;
        intent.removeExtra(Dod3Activity.EXTRA_RESTART_GAME);
        Toast.makeText(this,
                isSpanishUi() ? "Reiniciando juego..." : "Restarting game...",
                Toast.LENGTH_SHORT).show();
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(this::launchGame, 450L);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_POST_NOTIFICATIONS) {
            boolean granted = (grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED);
            if (granted) {
                UpdateNotifier.ensureChannel(this);
                boolean es = isSpanishUi();
                Toast.makeText(this,
                        es ? "Avisos de actualizaci\u00F3n activados." : "Update notifications enabled.",
                        Toast.LENGTH_SHORT).show();
            }
            if (mActiveTab == TAB_INFO) {
                selectTabInternal(TAB_INFO, false);
            }
        }
    }

    private void maybeShowNotificationOptInDialog() {
        if (isFinishing() || isDestroyed()) return;
        if (mSetupOverlay != null && mSetupOverlay.getVisibility() == View.VISIBLE) return;
        if (mUpdateDialogShowing || mCrashDialogShowing) return;
        if (Build.VERSION.SDK_INT < 33 || UpdateNotifier.hasPermission(this)
                || mPrefs == null || mPrefs.getBoolean("notif_prompt_shown", false)) {
            maybeShowSupportNoticeDialog();
            return;
        }

        mPrefs.edit().putBoolean("notif_prompt_shown", true).apply();
        final boolean es = isSpanishUi();

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, mTheme.borderStrong, dp(1), 0));

        box.addView(ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                es ? "NOTIFICACIONES (OPCIONAL)" : "NOTIFICATIONS (OPTIONAL)",
                es ? "NUEVAS VERSIONES" : "NEW RELEASES"));

        TextView body = new TextView(this);
        body.setText(es
                ? "Este permiso es opcional. Solo sirve para avisarte cuando haya una nueva versi\u00F3n del proyecto. No se env\u00EDan otros avisos."
                : "This permission is optional. It is only used to alert you when a new release is available. No other alerts are sent.");
        body.setTextColor(COL_TEXT);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        body.setLineSpacing(dp(2), 1.15f);
        body.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.addView(body);

        box.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btns.setPadding(dp(14), dp(10), dp(14), dp(10));
        btns.setBackgroundColor(mTheme.panel);

        TextView btnLater = makeActionButton(es ? "Ahora no" : "Not now");
        btnLater.setSingleLine(true);
        ((LinearLayout.LayoutParams) btnLater.getLayoutParams()).rightMargin = dp(8);
        btns.addView(btnLater);

        TextView btnEnable = makeAccentButton(es ? "Activar" : "Enable");
        btnEnable.setSingleLine(true);
        btns.addView(btnEnable);
        box.addView(btns);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(box)
                .create();
        applyLauncherFont(box);
        btnLater.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            dlg.dismiss();
        });
        btnEnable.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            dlg.dismiss();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIFICATIONS);
        });
        wireDialogGamepadFocus(dlg);
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int dlgW = Math.min(dp(500), (int) (dm.widthPixels * 0.86f));
            dlg.getWindow().setLayout(dlgW, LinearLayout.LayoutParams.WRAP_CONTENT);
        }
    }

    private void maybeShowSupportNoticeDialog() {
        if (isFinishing() || isDestroyed() || mPrefs == null) return;
        if (mPrefs.getBoolean("support_notice_v074_shown", false)) return;
        if (mSetupOverlay != null && mSetupOverlay.getVisibility() == View.VISIBLE) return;
        if (mUpdateDialogShowing || mCrashDialogShowing) return;

        mPrefs.edit().putBoolean("support_notice_v074_shown", true).apply();
        final boolean es = isSpanishUi();

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, mTheme.borderStrong, dp(1), 0));

        box.addView(ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                es ? "GRACIAS POR JUGAR" : "THANK YOU FOR PLAYING",
                "PDG3ANDROID v0.7.4"));

        TextView body = new TextView(this);
        body.setText(es
                ? "Gracias por probar y acompa\u00F1ar el desarrollo de PDG3Android. Si el port te est\u00E1 gustando y deseas apoyar el proyecto de forma opcional, puedes dejar una \u2B50 en GitHub o visitar la secci\u00F3n Info (Ko-fi / PayPal)."
                : "Thank you for trying and following the development of PDG3Android. If you're enjoying the port and would like to optionally support the project, you can leave a \u2B50 on GitHub or check the Info tab (Ko-fi / PayPal).");
        body.setTextColor(COL_TEXT);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        body.setLineSpacing(dp(2), 1.15f);
        body.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.addView(body);

        box.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btns.setPadding(dp(14), dp(10), dp(14), dp(10));
        btns.setBackgroundColor(mTheme.panel);

        TextView btnClose = makeActionButton(es ? "Cerrar" : "Close");
        btnClose.setSingleLine(true);
        ((LinearLayout.LayoutParams) btnClose.getLayoutParams()).rightMargin = dp(8);
        btns.addView(btnClose);

        TextView btnInfo = makeAccentButton(es ? "Ir a Info" : "Open Info");
        btnInfo.setSingleLine(true);
        btns.addView(btnInfo);
        box.addView(btns);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(box)
                .create();
        applyLauncherFont(box);
        btnClose.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            dlg.dismiss();
        });
        btnInfo.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            dlg.dismiss();
            mInfoCategory = 0;
            selectTabInternal(TAB_INFO, false);
        });
        wireDialogGamepadFocus(dlg);
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int dlgW = Math.min(dp(520), (int) (dm.widthPixels * 0.88f));
            dlg.getWindow().setLayout(dlgW, LinearLayout.LayoutParams.WRAP_CONTENT);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUI();
        MenuBgmPlayer.startOrResume(this);
        ensureDrakengardFolders();
        if (mIni != null && hasStoragePermission()) mIni.load();
        loadBackdrop();
        updateAdaptiveChrome();
        refreshArchivesAsync(() -> {
            if (isFinishing() || isDestroyed()) return;
            ArchiveScan s = getScan();
            if (needsMandatorySetup(s)) {
                showSetupGuide(false);
            } else if (mSetupOverlay != null && mSetupOverlay.getVisibility() == View.VISIBLE) {
                populateSetupOverlay();
            } else if (mQuickNewOverlay != null && mQuickNewOverlay.getVisibility() == View.VISIBLE) {
                populateQuickNewVersionOverlay();
            } else if (needsQuickNewVersionDialog()) {
                showQuickNewVersionOverlay(false);
            } else if (mQuickInfoOverlay != null && mQuickInfoOverlay.getVisibility() == View.VISIBLE) {
                populateQuickInfoOverlay();
            } else if (mStageContainer != null && (mActiveTab == TAB_PLAY || mActiveTab == TAB_FILES
                    || (mActiveTab == TAB_SETTINGS && mSettingsCategory == 5))) {
                selectTabInternal(mActiveTab, false);
            }
        });
        refreshTrophiesAsync();
        checkDriverCrashGuard();
        checkGpuLostNotice();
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
    protected void onPause() {
        super.onPause();
        if (!mKeepBgmOnRecreate) {
            MenuBgmPlayer.pause();
        }
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && !mKeepBgmOnRecreate) {
            MenuBgmPlayer.stopAndRelease();
        }
        mBgExec.shutdownNow();
        mNetExec.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (mSetupOverlay != null && mSetupOverlay.getVisibility() == View.VISIBLE) {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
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
        if (mQuickNewOverlay != null && mQuickNewOverlay.getVisibility() == View.VISIBLE) {
            dismissQuickNewVersionOverlay(true);
            return;
        }
        if (mQuickInfoOverlay != null && mQuickInfoOverlay.getVisibility() == View.VISIBLE) {
            dismissQuickInfoOverlay(false);
            return;
        }
        if (mActiveTab != TAB_PLAY) {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            selectTab(TAB_PLAY);
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev != null && ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mLastInputFromGamepad = false;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (event != null
                && (event.getSource() & (InputDevice.SOURCE_JOYSTICK | InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_DPAD)) != 0
                && event.getAction() == MotionEvent.ACTION_MOVE) {
            float lx = event.getAxisValue(MotionEvent.AXIS_X);
            float ly = event.getAxisValue(MotionEvent.AXIS_Y);
            float hx = event.getAxisValue(MotionEvent.AXIS_HAT_X);
            float hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
            float ax = Math.abs(hx) > Math.abs(lx) ? hx : lx;
            float ay = Math.abs(hy) > Math.abs(ly) ? hy : ly;

            boolean consumed = false;
            float mag = Math.max(Math.abs(ax), Math.abs(ay));
            if (mag >= 0.55f) {
                mLastInputFromGamepad = true;
                int dir;
                if (Math.abs(ax) >= Math.abs(ay)) {
                    dir = ax < 0f ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
                } else {
                    dir = ay < 0f ? KeyEvent.KEYCODE_DPAD_UP : KeyEvent.KEYCODE_DPAD_DOWN;
                }
                long now = SystemClock.uptimeMillis();
                if (dir != mStickLastDir) {
                    mStickLastDir = dir;
                    mStickNextRepeatMs = now + 280L;
                    dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, dir, 0));
                    dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, dir, 0));
                } else if (now >= mStickNextRepeatMs) {
                    mStickNextRepeatMs = now + 120L;
                    dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, dir, 0));
                    dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, dir, 0));
                }
                consumed = true;
            } else if (mag < 0.35f) {
                mStickLastDir = 0;
            }

            float ry = event.getAxisValue(MotionEvent.AXIS_RZ);
            if (Math.abs(ry) < 0.2f) ry = event.getAxisValue(MotionEvent.AXIS_RY);
            if (Math.abs(ry) >= 0.35f) {
                mLastInputFromGamepad = true;
                scrollActivePaneBy((int) (ry * dp(24)));
                consumed = true;
            }
            if (consumed) return true;
        }
        return super.dispatchGenericMotionEvent(event);
    }

    private static boolean isGamepadOrDpadKey(int kc) {
        return KeyEvent.isGamepadButton(kc)
                || kc == KeyEvent.KEYCODE_DPAD_UP
                || kc == KeyEvent.KEYCODE_DPAD_DOWN
                || kc == KeyEvent.KEYCODE_DPAD_LEFT
                || kc == KeyEvent.KEYCODE_DPAD_RIGHT
                || kc == KeyEvent.KEYCODE_DPAD_CENTER;
    }

    private View getActiveOverlayView() {
        if (mSetupOverlay != null && mSetupOverlay.getVisibility() == View.VISIBLE) return mSetupOverlay;
        if (mQuickNewOverlay != null && mQuickNewOverlay.getVisibility() == View.VISIBLE) return mQuickNewOverlay;
        if (mQuickInfoOverlay != null && mQuickInfoOverlay.getVisibility() == View.VISIBLE) return mQuickInfoOverlay;
        return null;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int kc = event.getKeyCode();
            if (isGamepadOrDpadKey(kc)) {
                mLastInputFromGamepad = true;
            }

            View activeOverlay = getActiveOverlayView();
            if (activeOverlay != null) {
                if (kc == KeyEvent.KEYCODE_BUTTON_B) {
                    if (activeOverlay == mSetupOverlay) {
                        onBackPressed();
                    } else if (activeOverlay == mQuickNewOverlay) {
                        dismissQuickNewVersionOverlay(true);
                    } else {
                        dismissQuickInfoOverlay(false);
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_BUTTON_A || kc == KeyEvent.KEYCODE_DPAD_CENTER || kc == KeyEvent.KEYCODE_ENTER) {
                    View f = getCurrentFocus();
                    if (f != null && isDescendantOf(f, activeOverlay)) {
                        f.performClick();
                    } else {
                        focusFirstIn(activeOverlay);
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_DPAD_UP || kc == KeyEvent.KEYCODE_DPAD_DOWN
                        || kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    View f = getCurrentFocus();
                    if (f == null || !isDescendantOf(f, activeOverlay)) {
                        focusFirstIn(activeOverlay);
                        return true;
                    }
                    boolean handled = super.dispatchKeyEvent(event);
                    View nf = getCurrentFocus();
                    if (nf == null || !isDescendantOf(nf, activeOverlay)) {
                        f.requestFocus();
                    }
                    return handled || true;
                }
                if (kc == KeyEvent.KEYCODE_BUTTON_L1 || kc == KeyEvent.KEYCODE_BUTTON_R1
                        || kc == KeyEvent.KEYCODE_BUTTON_L2 || kc == KeyEvent.KEYCODE_BUTTON_R2
                        || kc == KeyEvent.KEYCODE_BUTTON_Y || kc == KeyEvent.KEYCODE_BUTTON_START) {
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }

            if (kc == KeyEvent.KEYCODE_BUTTON_L1) {
                int prev = (mActiveTab - 1 + 6) % 6;
                selectTab(prev);
                return true;
            }
            if (kc == KeyEvent.KEYCODE_BUTTON_R1) {
                int next = (mActiveTab + 1) % 6;
                selectTab(next);
                return true;
            }
            if (kc == KeyEvent.KEYCODE_BUTTON_L2 || kc == KeyEvent.KEYCODE_BUTTON_R2) {
                int step = (kc == KeyEvent.KEYCODE_BUTTON_R2) ? 1 : -1;
                if (mActiveTab == TAB_SETTINGS) {
                    mSettingsCategory = (mSettingsCategory + step + 7) % 7;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    selectTabInternal(TAB_SETTINGS, false);
                    return true;
                } else if (mActiveTab == TAB_INFO) {
                    mInfoCategory = (mInfoCategory + step + 7) % 7;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    selectTabInternal(TAB_INFO, false);
                    return true;
                } else if (mActiveTab == TAB_FILES) {
                    mFilesSubTab = (mFilesSubTab + step + 2) % 2;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    selectTabInternal(TAB_FILES, false);
                    return true;
                }
            }
            if (kc == KeyEvent.KEYCODE_BUTTON_B && mActiveTab != TAB_PLAY) {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
                selectTab(TAB_PLAY);
                return true;
            }
            if ((kc == KeyEvent.KEYCODE_BUTTON_Y && mActiveTab != TAB_PLAY)
                    || kc == KeyEvent.KEYCODE_BUTTON_START) {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.LAUNCH);
                launchGame();
                return true;
            }
            if (mActiveTab == TAB_PLAY) {
                if (kc == KeyEvent.KEYCODE_DPAD_LEFT) {
                    focusHomeTile((mSelectedHomeTile - 1 + 6) % 6, true);
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    focusHomeTile((mSelectedHomeTile + 1) % 6, true);
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_BUTTON_A || kc == KeyEvent.KEYCODE_DPAD_CENTER || kc == KeyEvent.KEYCODE_ENTER) {
                    executeHomeTile(mSelectedHomeTile);
                    return true;
                }
            } else if (mCurrentSceneView != null) {
                View f = getCurrentFocus();
                if (kc == KeyEvent.KEYCODE_BUTTON_A || kc == KeyEvent.KEYCODE_DPAD_CENTER || kc == KeyEvent.KEYCODE_ENTER) {
                    if (f != null && isDescendantOf(f, mCurrentSceneView)) {
                        if (!(f instanceof SeekBar)) {
                            f.performClick();
                            return true;
                        }
                    } else {
                        focusFirstIn(mCurrentSceneView);
                        return true;
                    }
                }
                if ((kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_DPAD_RIGHT)
                        && f instanceof SeekBar) {
                    SeekBar sb = (SeekBar) f;
                    int delta = Math.max(1, sb.getMax() / 20);
                    int nextP = sb.getProgress() + (kc == KeyEvent.KEYCODE_DPAD_RIGHT ? delta : -delta);
                    sb.setProgress(Math.max(0, Math.min(sb.getMax(), nextP)));
                    return true;
                }
                if ((kc == KeyEvent.KEYCODE_DPAD_UP || kc == KeyEvent.KEYCODE_DPAD_DOWN
                        || kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_DPAD_RIGHT)
                        && (f == null || !isDescendantOf(f, mCurrentSceneView))) {
                    focusFirstIn(mCurrentSceneView);
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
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
        mBackdrop.setAlpha(0.16f);
        loadBackdrop();
        root.addView(mBackdrop, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        View scrim = new View(this);
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { 0xEC08080B, 0xD80A0A0D, 0xF008080B });
        scrim.setBackground(grad);
        root.addView(scrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        root.addView(shell, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // --- TOP HORIZONTAL CONSOLE NAV BAR ---
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(6), dp(12), dp(6));
        topBar.setBackgroundColor(0xEA0A0A0E);
        topBar.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        shell.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46)));

        // Left: L1 badge + 6 horizontal tabs + R1 badge inside HorizontalScrollView
        HorizontalScrollView navScroll = new HorizontalScrollView(this);
        navScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout navStrip = new LinearLayout(this);
        navStrip.setOrientation(LinearLayout.HORIZONTAL);
        navStrip.setGravity(Gravity.CENTER_VERTICAL);
        navScroll.addView(navStrip, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT));

        mShoulderLeftTv = new TextView(this);
        mShoulderLeftTv.setText("L1");
        mShoulderLeftTv.setTextColor(COL_TEXT);
        mShoulderLeftTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        mShoulderLeftTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        mShoulderLeftTv.setGravity(Gravity.CENTER);
        mShoulderLeftTv.setPadding(dp(7), dp(3), dp(7), dp(3));
        mShoulderLeftTv.setBackground(ConsoleTheme.rippleSharp(0xFF1A1A22, COL_BORDER, dp(1), 0));
        mShoulderLeftTv.setOnClickListener(v -> selectTab((mActiveTab - 1 + 6) % 6));
        LinearLayout.LayoutParams l1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        l1Lp.rightMargin = dp(8);
        navStrip.addView(mShoulderLeftTv, l1Lp);

        boolean es = isSpanishUi();
        String[] tabNames = {
            es ? "JUGAR" : "PLAY",
            es ? "AJUSTES" : "SETTINGS",
            es ? "MANDO" : "CONTROLLER",
            es ? "TROFEOS" : "TROPHIES",
            es ? "ARCHIVOS" : "FILES",
            es ? "INFO" : "INFO"
        };
        mNavButtons = new TextView[tabNames.length];
        for (int i = 0; i < tabNames.length; i++) {
            final int idx = i;
            TextView b = new TextView(this);
            b.setText(tabNames[i]);
            b.setGravity(Gravity.CENTER);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            b.setTypeface(Typeface.SERIF, Typeface.BOLD);
            b.setLetterSpacing(0.06f);
            b.setSingleLine(true);
            b.setPadding(dp(13), dp(6), dp(13), dp(6));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(32));
            blp.rightMargin = dp(4);
            b.setOnClickListener(v -> selectTab(idx));
            navStrip.addView(b, blp);
            mNavButtons[i] = b;
        }

        mShoulderRightTv = new TextView(this);
        mShoulderRightTv.setText("R1");
        mShoulderRightTv.setTextColor(COL_TEXT);
        mShoulderRightTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        mShoulderRightTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        mShoulderRightTv.setGravity(Gravity.CENTER);
        mShoulderRightTv.setPadding(dp(7), dp(3), dp(7), dp(3));
        mShoulderRightTv.setBackground(ConsoleTheme.rippleSharp(0xFF1A1A22, COL_BORDER, dp(1), 0));
        mShoulderRightTv.setOnClickListener(v -> selectTab((mActiveTab + 1) % 6));
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r1Lp.leftMargin = dp(4);
        navStrip.addView(mShoulderRightTv, r1Lp);

        topBar.addView(navScroll, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        // Right cluster: Ready status pill + quick Play button
        mStatusChipGame = makeStatusChip(getString(R.string.status_checking));
        mStatusChipGame.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        mStatusChipGame.setSingleLine(true);
        mStatusChipGame.setEllipsize(TextUtils.TruncateAt.END);
        mStatusChipGame.setPadding(dp(8), dp(4), dp(8), dp(4));
        mStatusChipGame.setBackground(ConsoleTheme.sharpRect(0xCC16161D, COL_BORDER, dp(1), 0));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        chipLp.leftMargin = dp(8);
        topBar.addView(mStatusChipGame, chipLp);

        mQuickPlayBtn = new TextView(this);
        mQuickPlayBtn.setText(es ? "INICIAR" : "LAUNCH");
        mQuickPlayBtn.setGravity(Gravity.CENTER);
        mQuickPlayBtn.setTextColor(Color.WHITE);
        mQuickPlayBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        mQuickPlayBtn.setTypeface(Typeface.SERIF, Typeface.BOLD);
        mQuickPlayBtn.setLetterSpacing(0.06f);
        mQuickPlayBtn.setPadding(dp(12), dp(5), dp(12), dp(5));
        mQuickPlayBtn.setBackground(ConsoleTheme.rippleSharp(COL_ACCENT, COL_ACCENT2, dp(1), 0));
        mQuickPlayBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.LAUNCH);
            launchGame();
        });
        LinearLayout.LayoutParams qpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qpLp.leftMargin = dp(8);
        topBar.addView(mQuickPlayBtn, qpLp);

        shell.addView(ConsoleTheme.hairline(this, COL_BORDER), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        // --- CENTER SCENE STAGE ---
        mStageContainer = new FrameLayout(this);
        shell.addView(mStageContainer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        shell.addView(ConsoleTheme.hairline(this, COL_BORDER), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        // --- BOTTOM ADAPTIVE PROMPT BAR ---
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setPadding(dp(14), dp(4), dp(14), dp(4));
        bottomBar.setBackgroundColor(0xEB0A0A0E);

        mBottomHintTv = new TextView(this);
        mBottomHintTv.setTextColor(COL_MUTED);
        mBottomHintTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        mBottomHintTv.setSingleLine(true);
        mBottomHintTv.setEllipsize(TextUtils.TruncateAt.END);
        bottomBar.addView(mBottomHintTv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        mBottomPromptTv = new TextView(this);
        mBottomPromptTv.setTextColor(COL_TEXT);
        mBottomPromptTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        mBottomPromptTv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        mBottomPromptTv.setSingleLine(true);
        bottomBar.addView(mBottomPromptTv);

        shell.addView(bottomBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(28)));

        buildSetupOverlay(root);
        buildQuickNewVersionOverlay(root);
        buildQuickInfoOverlay(root);

        applyLauncherFont(root);
        setContentView(root);
        updateAdaptiveChrome();
        refreshStatusChips();
    }

    private void buildSetupOverlay(FrameLayout root) {
        mSetupOverlay = new FrameLayout(this);
        mSetupOverlay.setBackgroundColor(Color.argb(248, Color.red(mTheme.bg), Color.green(mTheme.bg), Color.blue(mTheme.bg)));
        mSetupOverlay.setClickable(true);
        mSetupOverlay.setFocusable(false);
        mSetupOverlay.setTag(TAG_NO_PAD_FOCUS, Boolean.TRUE);
        mSetupOverlay.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        mSetupOverlay.setVisibility(View.GONE);

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setPadding(dp(20), dp(14), dp(20), dp(12));
        mSetupOverlay.addView(shell, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Framed console ivory header + dark subtitle strip
        LinearLayout titleWrap = new LinearLayout(this);
        titleWrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams twLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        twLp.bottomMargin = dp(8);

        LinearLayout hdrBar = ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                getString(R.string.setup_title).toUpperCase(Locale.ROOT),
                "PDG3Android v" + getAppVersion());
        titleWrap.addView(hdrBar);

        LinearLayout subStrip = new LinearLayout(this);
        subStrip.setOrientation(LinearLayout.HORIZONTAL);
        subStrip.setGravity(Gravity.CENTER_VERTICAL);
        subStrip.setPadding(dp(14), dp(6), dp(14), dp(6));
        subStrip.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, COL_BORDER, dp(1), 0));

        ImageView ic = new ImageView(this);
        ic.setImageResource(R.mipmap.ic_launcher);
        ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        icLp.rightMargin = dp(8);
        subStrip.addView(ic, icLp);

        TextView tSub = new TextView(this);
        tSub.setText(R.string.setup_subtitle);
        tSub.setTextColor(COL_MUTED);
        tSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        subStrip.addView(tSub, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        titleWrap.addView(subStrip);

        shell.addView(titleWrap, twLp);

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
        bottomBar.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, COL_BORDER, dp(1), 0));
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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            if (mSetupStep > 0) {
                mSetupStep--;
                populateSetupOverlay();
            }
        });
        bottomBar.addView(mSetupBackBtn);

        TextView btnVerify = makeActionButton(getString(R.string.setup_btn_verify));
        ((LinearLayout.LayoutParams) btnVerify.getLayoutParams()).rightMargin = dp(8);
        btnVerify.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
            mCachedScan = null;
            refreshArchivesAsync(this::populateSetupOverlay);
        });
        bottomBar.addView(btnVerify);

        mSetupFinishBtn = makeAccentButton(getString(R.string.setup_btn_next));
        mSetupFinishBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            handleSetupPrimaryAction();
        });
        bottomBar.addView(mSetupFinishBtn);

        shell.addView(bottomBar, bbLp);
        root.addView(mSetupOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void updateAdaptiveChrome() {
        boolean hasPad = !listConnectedControllers().isEmpty();
        String effStyle = ConsoleTheme.resolveEffectiveStyle(this, mIni, hasPad);
        ConsoleTheme.PadPromptSet prompts = ConsoleTheme.promptsForStyle(effStyle, isSpanishUi());
        if (mShoulderLeftTv != null) mShoulderLeftTv.setText(prompts.lb);
        if (mShoulderRightTv != null) mShoulderRightTv.setText(prompts.rb);
        if (mBottomPromptTv != null) {
            boolean es = isSpanishUi();
            if ("touch".equals(prompts.family)) {
                mBottomPromptTv.setText(es
                        ? "Toca un mosaico para explorar · Toca de nuevo para abrir"
                        : "Tap a tile to preview · Tap again to open");
            } else {
                String subHint = (mActiveTab == TAB_SETTINGS || mActiveTab == TAB_INFO || mActiveTab == TAB_FILES)
                        ? ("  ·  [L2/R2] " + (es ? "Submenú" : "Section"))
                        : "";
                mBottomPromptTv.setText("[" + prompts.lb + "/" + prompts.rb + "] "
                        + (es ? "Pestañas" : "Tabs")
                        + subHint
                        + "  ·  [" + prompts.accept + "] "
                        + (es ? "Seleccionar" : "Select")
                        + "  ·  [" + prompts.back + "] "
                        + (es ? "Volver" : "Back"));
            }
        }
        updateBottomHint();
    }

    private void updateBottomHint() {
        if (mBottomHintTv == null) return;
        boolean es = isSpanishUi();
        switch (mActiveTab) {
            case TAB_PLAY:
                mBottomHintTv.setText(es
                        ? "PDG3Android v" + getAppVersion() + " · Selecciona un modo para continuar"
                        : "PDG3Android v" + getAppVersion() + " · Pick a mode to continue");
                break;
            case TAB_SETTINGS:
                mBottomHintTv.setText(es
                        ? "Ajustes guardados en /sdcard/Drakengard3/dod3.ini"
                        : "Settings saved to /sdcard/Drakengard3/dod3.ini");
                break;
            case TAB_PAD:
                mBottomHintTv.setText(es
                        ? "Personaliza la vista de botones y posiciones táctiles"
                        : "Customize controller icons and touch button positions");
                break;
            case TAB_TROPHIES:
                mBottomHintTv.setText(es
                        ? "Progreso leído en tiempo real desde TROPHY.TRP"
                        : "Live progress read from TROPHY.TRP");
                break;
            case TAB_FILES:
                mBottomHintTv.setText("/sdcard/Drakengard3/  ·  ISO / PKG / DLC / MODS");
                break;
            default:
                mBottomHintTv.setText("PDG3Android · Build v" + getAppVersion());
                break;
        }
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
        mSetupOverlay.setAlpha(0f);
        mSetupOverlay.setScaleX(0.97f);
        mSetupOverlay.setScaleY(0.97f);
        mSetupOverlay.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(200L).setInterpolator(new DecelerateInterpolator()).start();
        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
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
                pill.setTextColor(COL_INK);
                pill.setTypeface(Typeface.SERIF, Typeface.BOLD);
                pill.setBackground(ConsoleTheme.topAccentRect(COL_IVORY, COL_ACCENT2, mTheme.borderStrong, dp(3), dp(1)));
            } else if (done[i]) {
                pill.setTextColor(COL_OK);
                pill.setBackground(ConsoleTheme.topAccentRect(mTheme.rowBg, COL_OK, COL_BORDER, dp(2), dp(1)));
            } else {
                pill.setTextColor(COL_MUTED);
                pill.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, COL_BORDER, dp(1), 0));
            }
            pill.setOnClickListener(v -> {
                if (idx == 0 || (permOk && (idx == 1 || mandatoryOk))) {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    mSetupStep = idx;
                    populateSetupOverlay();
                } else if (!permOk) {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
                    Toast.makeText(this, getString(R.string.setup_toast_step1_first), Toast.LENGTH_SHORT).show();
                } else {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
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
        warnCard.setBackground(ConsoleTheme.topAccentRect(0xE0261A0A, COL_WARN, COL_WARN, dp(3), dp(1)));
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
                btnPerm.setOnClickListener(v -> {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                    requestStoragePermission();
                });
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
            btnImportBase.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                openFilePicker(REQ_PICK_BASE);
            });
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
            btnDlc.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                openFilePicker(REQ_PICK_DLC);
            });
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
            btnMod.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                openFilePicker(REQ_PICK_MOD);
            });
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
                mSetupFinishBtn.setTextColor(COL_INK);
                mSetupFinishBtn.setTypeface(Typeface.SERIF, Typeface.BOLD);
                mSetupFinishBtn.setBackground(ConsoleTheme.rippleTopAccentRect(COL_IVORY, COL_ACCENT2, 0x33000000, dp(3), dp(1)));
            } else {
                mSetupFinishBtn.setTextColor(COL_MUTED);
                mSetupFinishBtn.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
                mSetupFinishBtn.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, COL_BORDER, dp(1), 0));
            }
        }
        applyLauncherFont(mSetupOverlay);
        applyGamepadFocusTree(mSetupOverlay);
        if (mLastInputFromGamepad || !listConnectedControllers().isEmpty()) {
            mSetupOverlay.post(() -> focusFirstIn(mSetupOverlay));
        }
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
        if (needsQuickNewVersionDialog()) {
            showQuickNewVersionOverlay(false);
        } else {
            selectTab(mActiveTab);
        }
    }

    private boolean needsQuickNewVersionDialog() {
        return mPrefs.getInt("quick_onboard_ver", 0) < QUICK_ONBOARD_VERSION;
    }

    private void buildQuickNewVersionOverlay(FrameLayout root) {
        mQuickNewOverlay = new FrameLayout(this);
        mQuickNewOverlay.setBackgroundColor(Color.argb(232, Color.red(mTheme.bg), Color.green(mTheme.bg), Color.blue(mTheme.bg)));
        mQuickNewOverlay.setClickable(true);
        mQuickNewOverlay.setFocusable(false);
        mQuickNewOverlay.setTag(TAG_NO_PAD_FOCUS, Boolean.TRUE);
        mQuickNewOverlay.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        mQuickNewOverlay.setVisibility(View.GONE);

        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int cardW = Math.min(dp(660), Math.max(dp(360), dm.widthPixels - dp(36)));
        int cardH = Math.min(dp(420), (int) (dm.heightPixels * 0.90f));

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, mTheme.borderStrong, dp(1), 0));

        boolean es = isSpanishUi();
        shell.addView(ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                es ? "NOVEDADES \u00B7 AJUSTES R\u00C1PIDOS" : "WHAT'S NEW \u00B7 QUICK SETUP",
                "v" + getAppVersion()));

        TextView introBanner = new TextView(this);
        introBanner.setText(es
                ? "Esta versi\u00F3n estrena interfaz horizontal renovada, m\u00FAsica de men\u00FA, sonidos, estilos visuales y configuraci\u00F3n r\u00E1pida."
                : "This build introduces the redesigned horizontal UI, menu music, interface sounds, color themes, and quick setup.");
        introBanner.setTextColor(COL_MUTED);
        introBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        introBanner.setPadding(dp(14), dp(8), dp(14), dp(8));
        introBanner.setBackgroundColor(mTheme.rowBg);
        shell.addView(introBanner);
        shell.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        mQuickNewBody = new LinearLayout(this);
        mQuickNewBody.setOrientation(LinearLayout.VERTICAL);
        mQuickNewBody.setPadding(dp(14), dp(10), dp(14), dp(10));
        scroll.addView(mQuickNewBody, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        shell.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        shell.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(14), dp(9), dp(14), dp(9));
        footer.setBackgroundColor(mTheme.panel);

        TextView hint = new TextView(this);
        hint.setText(es
                ? "Puedes ajustar todo despu\u00E9s en AJUSTES \u2192 Sistema"
                : "You can change all of this later in SETTINGS \u2192 System");
        hint.setTextColor(COL_MUTED);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        footer.addView(hint, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnDone = makeAccentButton(es ? "APLICAR Y CONTINUAR" : "APPLY & CONTINUE");
        btnDone.setOnClickListener(v -> dismissQuickNewVersionOverlay(true));
        footer.addView(btnDone);
        shell.addView(footer);

        FrameLayout.LayoutParams shellLp = new FrameLayout.LayoutParams(cardW, cardH, Gravity.CENTER);
        mQuickNewOverlay.addView(shell, shellLp);
        root.addView(mQuickNewOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void showQuickNewVersionOverlay(boolean manual) {
        if (mQuickNewOverlay == null) return;
        mQuickNewManualOpen = manual;
        mQuickNewOverlay.setVisibility(View.VISIBLE);
        mQuickNewOverlay.bringToFront();
        mQuickNewOverlay.setAlpha(0f);
        mQuickNewOverlay.setScaleX(0.97f);
        mQuickNewOverlay.setScaleY(0.97f);
        mQuickNewOverlay.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(200L).setInterpolator(new DecelerateInterpolator()).start();
        if (manual) UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
        populateQuickNewVersionOverlay();
    }

    private boolean needsQuickInfoIntro() {
        return mPrefs.getInt("quick_info_intro_ver", 0) < QUICK_ONBOARD_VERSION;
    }

    private void dismissQuickNewVersionOverlay(boolean playSfx) {
        boolean wasManual = mQuickNewManualOpen;
        mPrefs.edit().putInt("quick_onboard_ver", QUICK_ONBOARD_VERSION).apply();
        mQuickNewManualOpen = false;
        if (playSfx) UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
        if (mQuickNewOverlay != null) mQuickNewOverlay.setVisibility(View.GONE);
        if (!wasManual && needsQuickInfoIntro()) {
            showQuickInfoOverlay();
        } else {
            selectTabInternal(mActiveTab, false);
            refreshStatusChips();
        }
    }

    private void buildQuickInfoOverlay(FrameLayout root) {
        mQuickInfoOverlay = new FrameLayout(this);
        mQuickInfoOverlay.setBackgroundColor(Color.argb(232, Color.red(mTheme.bg), Color.green(mTheme.bg), Color.blue(mTheme.bg)));
        mQuickInfoOverlay.setClickable(true);
        mQuickInfoOverlay.setFocusable(false);
        mQuickInfoOverlay.setTag(TAG_NO_PAD_FOCUS, Boolean.TRUE);
        mQuickInfoOverlay.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        mQuickInfoOverlay.setVisibility(View.GONE);

        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int cardW = Math.min(dp(680), Math.max(dp(360), dm.widthPixels - dp(36)));
        int cardH = Math.min(dp(430), (int) (dm.heightPixels * 0.90f));

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, mTheme.borderStrong, dp(1), 0));

        boolean es = isSpanishUi();
        shell.addView(ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                es ? "CONOCE M\u00C1S \u00B7 PESTA\u00D1A INFO" : "DISCOVER \u00B7 INFO TAB",
                "PDG3Android v" + getAppVersion()));

        TextView banner = new TextView(this);
        banner.setText(es
                ? "Prioridad #1: mejorar la estabilidad y el rendimiento del juego antes que cualquier extra visual del launcher. Aqu\u00ED tienes un resumen de la pesta\u00F1a INFO."
                : "Priority #1: improving game stability and performance always comes before any visual launcher extras. Here is a quick overview of the INFO tab.");
        banner.setTextColor(COL_TEXT);
        banner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        banner.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        banner.setPadding(dp(14), dp(8), dp(14), dp(8));
        banner.setBackground(ConsoleTheme.topAccentRect(mTheme.rowBg, COL_ACCENT2, COL_BORDER, dp(2), dp(1)));
        shell.addView(banner);
        shell.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        mQuickInfoBody = new LinearLayout(this);
        mQuickInfoBody.setOrientation(LinearLayout.VERTICAL);
        mQuickInfoBody.setPadding(dp(14), dp(10), dp(14), dp(10));
        scroll.addView(mQuickInfoBody, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        shell.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        shell.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(14), dp(9), dp(14), dp(9));
        footer.setBackgroundColor(mTheme.panel);

        TextView hint = new TextView(this);
        hint.setText(es
                ? "Siempre disponible en la pesta\u00F1a superior INFO"
                : "Always accessible from the top INFO tab");
        hint.setTextColor(COL_MUTED);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        footer.addView(hint, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnGoInfo = makeActionButton(es ? "VER INFO AHORA" : "OPEN INFO NOW");
        btnGoInfo.setSingleLine(true);
        ((LinearLayout.LayoutParams) btnGoInfo.getLayoutParams()).rightMargin = dp(8);
        btnGoInfo.setOnClickListener(v -> dismissQuickInfoOverlay(true));
        footer.addView(btnGoInfo);

        TextView btnPlay = makeAccentButton(es ? "EMPEZAR A JUGAR" : "START PLAYING");
        btnPlay.setSingleLine(true);
        btnPlay.setOnClickListener(v -> dismissQuickInfoOverlay(false));
        footer.addView(btnPlay);
        shell.addView(footer);

        mQuickInfoOverlay.addView(shell, new FrameLayout.LayoutParams(cardW, cardH, Gravity.CENTER));
        root.addView(mQuickInfoOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void showQuickInfoOverlay() {
        if (mQuickInfoOverlay == null) return;
        mQuickInfoOverlay.setVisibility(View.VISIBLE);
        mQuickInfoOverlay.bringToFront();
        mQuickInfoOverlay.setAlpha(0f);
        mQuickInfoOverlay.setScaleX(0.97f);
        mQuickInfoOverlay.setScaleY(0.97f);
        mQuickInfoOverlay.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(200L).setInterpolator(new DecelerateInterpolator()).start();
        populateQuickInfoOverlay();
    }

    private void dismissQuickInfoOverlay(boolean goToInfo) {
        mPrefs.edit().putInt("quick_info_intro_ver", QUICK_ONBOARD_VERSION).apply();
        UiSfxPlayer.play(this, goToInfo ? UiSfxPlayer.Sfx.TAB : UiSfxPlayer.Sfx.CONFIRM);
        if (mQuickInfoOverlay != null) mQuickInfoOverlay.setVisibility(View.GONE);
        if (goToInfo) {
            mInfoCategory = 0;
            selectTabInternal(TAB_INFO, true);
        } else {
            selectTabInternal(TAB_PLAY, false);
        }
        refreshStatusChips();
    }

    private LinearLayout makeMiniBrandChip(int iconRes, int iconBg, int accentColor, String label) {
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(6), dp(5), dp(9), dp(5));
        chip.setBackground(ConsoleTheme.topAccentRect(mTheme.panelSolid, accentColor, COL_BORDER, dp(2), dp(1)));

        FrameLayout box = new FrameLayout(this);
        box.setBackground(ConsoleTheme.sharpRect(iconBg, accentColor, dp(1), 0));
        box.setPadding(dp(4), dp(4), dp(4), dp(4));
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        box.addView(iv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        bLp.rightMargin = dp(7);
        chip.addView(box, bLp);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(COL_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        tv.setSingleLine(true);
        chip.addView(tv);
        return chip;
    }

    private void populateQuickInfoOverlay() {
        if (mQuickInfoBody == null) return;
        mQuickInfoBody.removeAllViews();
        final boolean es = isSpanishUi();

        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        cols.setWeightSum(2f);

        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lcLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lcLp.rightMargin = dp(8);

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rcLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);

        // Left 0: Core Priority
        LinearLayout cPrio = makeQuickCard(
                es ? "Prioridad #1: Estabilidad y Rendimiento" : "Priority #1: Stability & Performance",
                es ? "La meta principal en cada versi\u00F3n sigue siendo optimizar FPS, estabilidad y tiempos de carga del juego; el redise\u00F1o del launcher es solo complemento."
                   : "Our main goal in every release remains optimizing in-game FPS, stability, and loading times; launcher visuals never replace core optimization.");
        cPrio.setBackground(ConsoleTheme.topAccentRect(mTheme.rowBg, COL_ACCENT2, COL_BORDER, dp(2), dp(1)));
        leftCol.addView(cPrio);

        // Left 1: Authorship & Non-Profit
        LinearLayout cAuth = makeQuickCard(
                es ? "Autor\u00EDa y Proyecto Sin Fines de Lucro" : "Authorship & Non-Profit Project",
                es ? "Port independiente creado por xGowther2102, 100% gratuito. Incluye ficha de Zero, arquitectura ARM64/Vulkan y secci\u00F3n Legal y Licencia."
                   : "Independent, 100% free port created by xGowther2102. Includes Zero's showcase, ARM64/Vulkan architecture, and Legal & License.");
        leftCol.addView(cAuth);

        // Left 2: Direct Updates
        LinearLayout cUpd = makeQuickCard(
                es ? "Actualizaciones Directas" : "Direct OTA Updates",
                es ? "Comprueba y descarga nuevas versiones desde GitHub Releases sin perder tus partidas ni ajustes."
                   : "Check and install new versions directly from GitHub Releases without losing saves or settings.");
        leftCol.addView(cUpd);

        // Right 1: Official Platforms
        LinearLayout cPlat = makeQuickCard(
                es ? "Plataformas Oficiales" : "Official Platforms",
                es ? "Sigue releases, gu\u00EDas de Obtainium y novedades del proyecto:"
                   : "Follow releases, Obtainium guides, and updates:");
        HorizontalScrollView pScroll = new HorizontalScrollView(this);
        pScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout pRow = new LinearLayout(this);
        pRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pGap = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pGap.rightMargin = dp(6);
        pRow.addView(makeMiniBrandChip(R.drawable.ic_brand_recompa, 0xFF1B1650, 0xFFB44DFF, "Recompa.app"), pGap);
        pRow.addView(makeMiniBrandChip(R.drawable.ic_brand_androidports, 0xFF24144B, 0xFF8B5CF6, "Android Ports"), pGap);
        pRow.addView(makeMiniBrandChip(R.drawable.ic_brand_github, 0xFF181C24, 0xFF94A3B8, "GitHub"));
        pScroll.addView(pRow);
        cPlat.addView(pScroll);
        rightCol.addView(cPlat);

        // Right 2: Voluntary Donations & Credits
        LinearLayout cDon = makeQuickCard(
                es ? "Apoyo Voluntario y Cr\u00E9ditos" : "Voluntary Support & Credits",
                es ? "Cr\u00E9ditos a Yougplat y librer\u00EDas open-source integradas. Donaciones 100% voluntarias:"
                   : "Credits to Yougplat & integrated open-source libraries. 100% voluntary tip links:");
        LinearLayout dRow = new LinearLayout(this);
        dRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams dGap = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        dGap.rightMargin = dp(6);
        dRow.addView(makeMiniBrandChip(R.drawable.ic_brand_kofi, 0xFFFF5E5B, 0xFFFF5E5B, "Ko-fi"), dGap);
        dRow.addView(makeMiniBrandChip(R.drawable.ic_brand_paypal, 0xFF00457C, 0xFF009CDE, "PayPal"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        cDon.addView(dRow);
        rightCol.addView(cDon);

        cols.addView(leftCol, lcLp);
        cols.addView(rightCol, rcLp);
        mQuickInfoBody.addView(cols);
        applyLauncherFont(mQuickInfoOverlay);
        applyGamepadFocusTree(mQuickInfoOverlay);
        if (mLastInputFromGamepad || !listConnectedControllers().isEmpty()) {
            mQuickInfoOverlay.post(() -> focusFirstIn(mQuickInfoOverlay));
        }
    }

    private void populateQuickNewVersionOverlay() {
        if (mQuickNewBody == null) return;
        mQuickNewBody.removeAllViews();
        final boolean es = isSpanishUi();

        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        cols.setWeightSum(2f);

        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lcLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lcLp.rightMargin = dp(8);

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rcLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);

        // 1. Menu Music
        LinearLayout bgmCard = makeQuickCard(
                es ? "M\u00FAsica del Men\u00FA" : "Menu Music",
                es ? "Elige pista continua, entrada/salida suave o silencio."
                   : "Pick seamless loop, breathing fade in/out, or off.");
        addQuickChoicePills(bgmCard,
                new String[] {
                    es ? "Loop continuo" : "Seamless Loop",
                    es ? "Fade in/out" : "Fade In/Out",
                    es ? "Desactivada" : "Off"
                },
                new String[] {
                    ConsoleTheme.BGM_MODE_LOOP,
                    ConsoleTheme.BGM_MODE_FADE,
                    ConsoleTheme.BGM_MODE_OFF
                },
                MenuBgmPlayer.getMode(this),
                val -> {
                    MenuBgmPlayer.setMode(this, val);
                    UiSfxPlayer.play(this, ConsoleTheme.BGM_MODE_OFF.equals(val)
                            ? UiSfxPlayer.Sfx.TOGGLE_OFF : UiSfxPlayer.Sfx.MOVE);
                });
        leftCol.addView(bgmCard);

        // 2. UI Sound Effects
        LinearLayout sfxCard = makeQuickCard(
                es ? "Sonidos de Interfaz" : "UI Sound Effects",
                es ? "Tonos cortos al navegar pesta\u00F1as, mosaicos y ajustes."
                   : "Short feedback tones while navigating tabs, tiles, and settings.");
        final boolean sfxOn = UiSfxPlayer.isEnabled(this);
        addQuickChoicePills(sfxCard,
                new String[] { getString(R.string.opt_on), getString(R.string.opt_off) },
                new String[] { "on", "off" },
                sfxOn ? "on" : "off",
                val -> {
                    boolean enable = "on".equals(val);
                    UiSfxPlayer.setEnabled(this, enable);
                    if (enable) UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_ON);
                });
        leftCol.addView(sfxCard);

        // 3. Theme Palette
        LinearLayout themeCard = makeQuickCard(
                es ? "Estilo del Tema" : "Visual Theme Style",
                es ? "Cambia al instante la paleta de colores de toda la app."
                   : "Switch launcher and overlay color palette.");
        addQuickChoicePills(themeCard,
                new String[] {
                    es ? "Carmes\u00ED Zero" : "Zero Crimson",
                    es ? "Libro de Ramas" : "Sepia Tome",
                    es ? "Monocromo" : "Monochrome"
                },
                new String[] {
                    ConsoleTheme.PALETTE_CRIMSON,
                    ConsoleTheme.PALETTE_SEPIA,
                    ConsoleTheme.PALETTE_MONO
                },
                ConsoleTheme.getSavedPaletteId(this),
                val -> {
                    if (!val.equals(ConsoleTheme.getSavedPaletteId(this))) {
                        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                        ConsoleTheme.setSavedPaletteId(this, val);
                        recreateKeepingBgm();
                    }
                });
        rightCol.addView(themeCard);

        // 4. Quick Spanish Mod Toggle (if detected in /mods)
        ArchiveScan scan = getScan();
        final List<ModEntry> esMods = new ArrayList<>();
        int esEnabledCount = 0;
        for (ModEntry m : scan.mods) {
            if (m.isSpanish) {
                esMods.add(m);
                if (m.enabled) esEnabledCount++;
            }
        }
        String modDesc = esMods.isEmpty()
                ? (es ? "No detectado en /sdcard/Drakengard3/mods/"
                      : "Not detected in /sdcard/Drakengard3/mods/")
                : (es ? (esMods.size() + " paquete(s) detectado(s) (" + esEnabledCount + " activo(s))")
                      : (esMods.size() + " package(s) detected (" + esEnabledCount + " active)"));
        LinearLayout modCard = makeQuickCard(
                es ? "Mod de Espa\u00F1ol" : "Spanish Translation Mod",
                modDesc);
        if (!esMods.isEmpty()) {
            addQuickChoicePills(modCard,
                    new String[] { getString(R.string.opt_on), getString(R.string.opt_off) },
                    new String[] { "on", "off" },
                    esEnabledCount > 0 ? "on" : "off",
                    val -> {
                        boolean enable = "on".equals(val);
                        setSpanishModsEnabled(esMods, enable);
                        UiSfxPlayer.play(this, enable
                                ? UiSfxPlayer.Sfx.TOGGLE_ON : UiSfxPlayer.Sfx.TOGGLE_OFF);
                        populateQuickNewVersionOverlay();
                    });
        } else {
            TextView noneTv = new TextView(this);
            noneTv.setText(es ? "Inst\u00E1lalo despu\u00E9s desde la pesta\u00F1a ARCHIVOS \u2192 Mods."
                              : "You can install it later in FILES \u2192 Mods.");
            noneTv.setTextColor(COL_MUTED);
            noneTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            modCard.addView(noneTv);
        }
        rightCol.addView(modCard);

        cols.addView(leftCol, lcLp);
        cols.addView(rightCol, rcLp);
        mQuickNewBody.addView(cols);
        populateGraphicsCheckerCard(mQuickNewBody, SocProfileDb.resolve(this, mBaseDir), true,
                this::populateQuickNewVersionOverlay);
        applyLauncherFont(mQuickNewOverlay);
        applyGamepadFocusTree(mQuickNewOverlay);
        if (mLastInputFromGamepad || !listConnectedControllers().isEmpty()) {
            mQuickNewOverlay.post(() -> focusFirstIn(mQuickNewOverlay));
        }
    }

    private LinearLayout makeQuickCard(String title, String desc) {
        LinearLayout card = makeRowCard();
        card.setBackground(ConsoleTheme.sharpRect(mTheme.rowBg, COL_BORDER, dp(1), 0));
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(COL_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        card.addView(tv);
        TextView td = new TextView(this);
        td.setText(desc);
        td.setTextColor(COL_MUTED);
        td.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        td.setPadding(0, dp(2), 0, dp(8));
        card.addView(td);
        return card;
    }

    private void addQuickChoicePills(LinearLayout parent, String[] labels, String[] values,
                                     String current, StrCallback cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] btns = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView p = new TextView(this);
            configureTogglePill(p, labels[i], values[i].equalsIgnoreCase(current));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < labels.length - 1) lp.rightMargin = dp(6);
            p.setOnClickListener(v -> {
                for (int k = 0; k < btns.length; k++) stylePill(btns[k], k == idx);
                cb.onSelect(values[idx]);
            });
            row.addView(p, lp);
            btns[i] = p;
        }
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.addView(row);
        parent.addView(hsv);
    }

    private void setSpanishModsEnabled(List<ModEntry> esMods, boolean enable) {
        try {
            File modsOffDir = new File(mBaseDir, "cache/mods_off");
            if (!modsOffDir.exists()) modsOffDir.mkdirs();
            for (ModEntry m : esMods) {
                File flag = new File(modsOffDir, m.file.getName() + ".off");
                if (enable) {
                    if (flag.exists()) flag.delete();
                } else {
                    flag.createNewFile();
                }
            }
            File legacyOff = new File(mBaseDir, "cache/ES-DATA.off");
            if (enable && legacyOff.exists()) legacyOff.delete();
            syncSpanishMenuLanguage();
        } catch (Exception ignored) {}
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

    private final Map<Integer, Bitmap> mTrophyIconCache = new LinkedHashMap<>();

    private void refreshTrophiesAsync() {
        if (mTrophiesLoading || mBaseDir == null || !hasStoragePermission()) return;
        mTrophiesLoading = true;
        mBgExec.execute(() -> {
            TrophyPackReader.PackSummary loaded = TrophyPackReader.load(mBaseDir);
            Map<Integer, Bitmap> icons = new LinkedHashMap<>();
            if (loaded.loaded && loaded.trpFile != null) {
                for (TrophyPackReader.TrophyItem it : loaded.items) {
                    try {
                        byte[] png = TrophyPackReader.readIconPng(loaded.trpFile, it.id);
                        if (png != null && png.length > 0) {
                            Bitmap b = BitmapFactory.decodeByteArray(png, 0, png.length);
                            if (b != null) icons.put(it.id, b);
                        }
                    } catch (Throwable ignored) {}
                }
            }
            mCachedTrophies = loaded;
            synchronized (mTrophyIconCache) {
                mTrophyIconCache.clear();
                mTrophyIconCache.putAll(icons);
            }
            mTrophiesLoading = false;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (mActiveTab == TAB_TROPHIES) {
                    selectTabInternal(TAB_TROPHIES, false);
                } else if (mActiveTab == TAB_PLAY && mHomeTileCards != null && mHomeTileCards.length > 4) {
                    boolean es = isSpanishUi();
                    mHomeTileCards[4].setText(loaded.loaded
                            ? ((es ? "TROFEOS\n" : "TROPHIES\n") + loaded.unlockedCount + "/" + loaded.items.size())
                            : (es ? "TROFEOS" : "TROPHIES"));
                }
            });
        });
    }

    private void selectTab(int idx) {
        selectTabInternal(idx, true);
    }

    private void selectTabInternal(int idx, boolean withFeedback) {
        if (idx < 0 || idx > TAB_INFO) idx = 0;
        int prev = mActiveTab;
        boolean changed = (prev != idx);
        mActiveTab = idx;
        if (withFeedback && changed) {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TAB);
        }
        for (int i = 0; i < mNavButtons.length; i++) {
            boolean active = (i == idx);
            mNavButtons[i].setTextColor(active ? COL_INK : COL_MUTED);
            mNavButtons[i].setBackground(active
                    ? ConsoleTheme.topAccentRect(COL_IVORY, COL_ACCENT2, Color.TRANSPARENT, dp(3), 0)
                    : ConsoleTheme.rippleSharp(Color.TRANSPARENT, Color.TRANSPARENT, 0, 0));
        }
        if (mQuickPlayBtn != null) {
            mQuickPlayBtn.setVisibility(idx == TAB_PLAY ? View.GONE : View.VISIBLE);
        }
        updateBottomHint();
        if (mStageContainer == null) return;
        mStageContainer.removeAllViews();
        mContentContainer = null;

        View scene;
        switch (idx) {
            case TAB_SETTINGS: scene = buildSettingsScene(); break;
            case TAB_PAD:      scene = buildControllerScene(); break;
            case TAB_TROPHIES: scene = buildTrophiesScene(); break;
            case TAB_FILES:    scene = buildFilesHubScene(); break;
            case TAB_INFO:     scene = buildInfoHubScene(); break;
            default:           scene = buildPlayScene(); break;
        }
        mCurrentSceneView = scene;
        applyLauncherFont(scene);
        if (idx != TAB_PLAY) {
            applyGamepadFocusTree(scene);
        }
        mStageContainer.addView(scene, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        if (idx != TAB_PLAY && (mLastInputFromGamepad || !listConnectedControllers().isEmpty())) {
            scene.post(() -> focusFirstIn(scene));
        }

        if (withFeedback && changed) {
            int dir = (idx >= prev) ? 1 : -1;
            scene.setAlpha(0f);
            scene.setTranslationX(dir * dp(24));
            scene.animate().alpha(1f).translationX(0f)
                    .setDuration(185L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
    }

    private String getAppVersion() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pi != null && pi.versionName != null && !pi.versionName.isEmpty()) {
                return pi.versionName;
            }
        } catch (Exception ignored) {}
        return "0.7.0";
    }

    // ==================== TAB 0: JUGAR (FIVEPOCKET EDITORIAL SHOWCASE) ====================
    private View buildPlayScene() {
        final boolean es = isSpanishUi();
        final boolean ready = hasStoragePermission() && isMandatoryReady(getScan());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // --- UPPER HERO STAGE ---
        FrameLayout hero = new FrameLayout(this);
        hero.setBackgroundColor(0xFF0A0A0D);

        mHeroBgA = new ImageView(this);
        mHeroBgA.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mHeroBgA.setAlpha(1f);
        mHeroBgB = new ImageView(this);
        mHeroBgB.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mHeroBgB.setAlpha(0f);
        mHeroUseA = true;
        mHeroCurrentDrawableRes = 0;
        hero.addView(mHeroBgA, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        hero.addView(mHeroBgB, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        View heroScrim = new View(this);
        GradientDrawable hGrad = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] { 0xEC060609, 0x8A060609, 0x16060609 });
        heroScrim.setBackground(hGrad);
        hero.addView(heroScrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        View bottomFade = new View(this);
        GradientDrawable bGrad = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { Color.TRANSPARENT, 0xB808080B });
        bottomFade.setBackground(bGrad);
        hero.addView(bottomFade, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(72), Gravity.BOTTOM));

        mHeroTextCol = new LinearLayout(this);
        mHeroTextCol.setOrientation(LinearLayout.VERTICAL);
        mHeroTextCol.setGravity(Gravity.CENTER_VERTICAL);
        mHeroTextCol.setPadding(dp(24), dp(14), dp(24), dp(14));

        mHeroBadgeTv = new TextView(this);
        mHeroBadgeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        mHeroBadgeTv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        mHeroBadgeTv.setLetterSpacing(0.08f);
        mHeroBadgeTv.setPadding(dp(8), dp(3), dp(8), dp(3));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeLp.bottomMargin = dp(8);
        mHeroTextCol.addView(mHeroBadgeTv, badgeLp);

        mHeroTitleTv = new TextView(this);
        mHeroTitleTv.setTextColor(COL_TEXT);
        mHeroTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        mHeroTitleTv.setTypeface(Typeface.SERIF, Typeface.BOLD);
        mHeroTitleTv.setLetterSpacing(0.04f);
        mHeroTextCol.addView(mHeroTitleTv);

        mHeroDescTv = new TextView(this);
        mHeroDescTv.setTextColor(0xFFD6D1C9);
        mHeroDescTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mHeroDescTv.setLineSpacing(dp(2), 1.15f);
        mHeroDescTv.setPadding(0, dp(6), 0, dp(10));
        int descMaxW = Math.min(dp(520), Math.round(getResources().getDisplayMetrics().widthPixels * 0.62f));
        mHeroTextCol.addView(mHeroDescTv, new LinearLayout.LayoutParams(
                descMaxW, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout ctaRow = new LinearLayout(this);
        ctaRow.setOrientation(LinearLayout.HORIZONTAL);
        ctaRow.setGravity(Gravity.CENTER_VERTICAL);

        mHeroCtaBtn = new TextView(this);
        mHeroCtaBtn.setTextColor(COL_INK);
        mHeroCtaBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        mHeroCtaBtn.setTypeface(Typeface.SERIF, Typeface.BOLD);
        mHeroCtaBtn.setLetterSpacing(0.08f);
        mHeroCtaBtn.setPadding(dp(18), dp(9), dp(18), dp(9));
        mHeroCtaBtn.setBackground(ConsoleTheme.rippleTopAccentRect(
                COL_IVORY, COL_ACCENT2, 0x44000000, dp(3), dp(1)));
        mHeroCtaBtn.setOnClickListener(v -> executeHomeTile(mSelectedHomeTile));
        LinearLayout.LayoutParams ctaLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ctaLp.rightMargin = dp(12);
        ctaRow.addView(mHeroCtaBtn, ctaLp);

        mHeroMetaTv = new TextView(this);
        mHeroMetaTv.setTextColor(COL_MUTED);
        mHeroMetaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        ctaRow.addView(mHeroMetaTv);

        mHeroTextCol.addView(ctaRow);
        hero.addView(mHeroTextCol, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        root.addView(hero, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(ConsoleTheme.hairline(this, COL_BORDER), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        // --- LOWER 6-TILE STRIP ---
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setBackgroundColor(0xF00A0A0E);
        strip.setPadding(dp(12), dp(8), dp(12), dp(8));
        strip.setClipChildren(false);
        strip.setClipToPadding(false);

        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float widthDp = dm.widthPixels / Math.max(1f, dm.density);
        float tileWdp = (widthDp - 24f - 30f) / 6f;
        float tileTextDp = tileWdp < 100f ? 8.8f : (tileWdp < 118f ? 9.6f : 10.5f);

        TrophyPackReader.PackSummary trp = mCachedTrophies;
        String trpTileLbl = (trp != null && trp.loaded)
                ? ((es ? "TROFEOS\n" : "TROPHIES\n") + trp.unlockedCount + "/" + trp.items.size())
                : (es ? "TROFEOS" : "TROPHIES");

        String[] tileTitles = {
            ready ? (es ? "MODO HISTORIA" : "STORY MODE")
                  : (es ? "HISTORIA\n[BLOQUEADO]" : "STORY\n[LOCKED]"),
            es ? "PREPARAR\nJUEGO" : "SETUP\nWIZARD",
            es ? "CALIDAD\nVISUAL" : "VISUAL\nQUALITY",
            es ? "CONTROLES\nY MANDO" : "CONTROLS\n& PAD",
            trpTileLbl,
            es ? "ARCHIVOS\nY MODS" : "FILES\n& MODS"
        };

        mHomeTileCards = new TextView[6];
        for (int i = 0; i < 6; i++) {
            final int ti = i;
            FrameLayout cell = new FrameLayout(this);
            cell.setClipChildren(true);
            cell.setClipToPadding(true);
            cell.setOutlineProvider(android.view.ViewOutlineProvider.BOUNDS);
            cell.setClipToOutline(true);

            ImageView thumb = new ImageView(this);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setImageResource(homeTileDrawable(i));
            thumb.setAlpha(i == 0 && !ready ? 0.28f : 0.62f);
            cell.addView(thumb, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            View shade = new View(this);
            shade.setBackgroundColor(i == 0 && !ready ? 0xA808080B : 0x7A08080B);
            cell.addView(shade, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            TextView lbl = new TextView(this);
            lbl.setText(tileTitles[i]);
            lbl.setGravity(Gravity.BOTTOM | Gravity.START);
            lbl.setTextColor(Color.WHITE);
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_DIP, tileTextDp);
            lbl.setTypeface(Typeface.SERIF, Typeface.BOLD);
            lbl.setMaxLines(2);
            lbl.setEllipsize(android.text.TextUtils.TruncateAt.END);
            lbl.setPadding(dp(7), dp(6), dp(7), dp(6));
            lbl.setBackground(null);
            lbl.setOnClickListener(v -> {
                if (mSelectedHomeTile == ti) {
                    executeHomeTile(ti);
                } else {
                    focusHomeTile(ti, true);
                }
            });
            cell.addView(lbl, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            mHomeTileCards[i] = lbl;

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            if (i < 5) clp.rightMargin = dp(6);
            strip.addView(cell, clp);
        }

        int stripH = Math.max(dp(78), Math.min(dp(112),
                Math.round(getResources().getDisplayMetrics().heightPixels * 0.27f)));
        root.addView(strip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, stripH));

        focusHomeTile(mSelectedHomeTile, false);
        return root;
    }

    private int homeTileDrawable(int idx) {
        switch (idx) {
            case 1: return R.drawable.ui_tile_setup;
            case 2: return R.drawable.ui_tile_visual;
            case 3: return R.drawable.ui_tile_controls;
            case 4: return R.drawable.ui_tile_trophy;
            case 5: return R.drawable.ui_tile_files;
            default: return R.drawable.ui_tile_story;
        }
    }

    private void focusHomeTile(int idx, boolean animate) {
        if (idx < 0 || idx > 5) idx = 0;
        mSelectedHomeTile = idx;
        boolean es = isSpanishUi();
        boolean ready = hasStoragePermission() && isMandatoryReady(getScan());

        if (animate) {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
        }

        if (mHomeTileCards != null) {
            long dur = animate ? 160L : 0L;
            for (int i = 0; i < mHomeTileCards.length; i++) {
                TextView lbl = mHomeTileCards[i];
                ViewParent parent = lbl.getParent();
                boolean sel = (i == idx);
                lbl.setBackground(null);
                if (parent instanceof FrameLayout) {
                    FrameLayout card = (FrameLayout) parent;
                    card.setScaleX(1f);
                    card.setScaleY(1f);
                    card.setForeground(sel
                            ? ConsoleTheme.topAccentRect(Color.TRANSPARENT, COL_ACCENT2, COL_IVORY, dp(3), dp(1))
                            : ConsoleTheme.sharpRect(Color.TRANSPARENT, COL_BORDER, dp(1), 0));
                    if (card.getChildCount() >= 2) {
                        View thumb = card.getChildAt(0);
                        View shade = card.getChildAt(1);
                        float targetAlpha = (i == 0 && !ready) ? 0.28f : (sel ? 0.86f : 0.52f);
                        float shadeAlpha = sel ? 0.45f : 0.85f;
                        thumb.animate().scaleX(sel ? 1.06f : 1f).scaleY(sel ? 1.06f : 1f)
                                .alpha(targetAlpha).setDuration(dur).start();
                        shade.animate().alpha(shadeAlpha).setDuration(dur).start();
                    }
                }
            }
        }

        int targetRes = homeTileDrawable(idx);
        if (mHeroBgA != null && mHeroBgB != null && targetRes != mHeroCurrentDrawableRes) {
            mHeroCurrentDrawableRes = targetRes;
            ImageView incoming = mHeroUseA ? mHeroBgA : mHeroBgB;
            ImageView outgoing = mHeroUseA ? mHeroBgB : mHeroBgA;
            mHeroUseA = !mHeroUseA;
            incoming.setImageResource(targetRes);
            incoming.setAlpha(0f);
            incoming.animate().alpha(1f).setDuration(animate ? 260L : 0L).start();
            outgoing.animate().alpha(0f).setDuration(animate ? 260L : 0L).start();
        }

        String badge;
        String title;
        String desc;
        String cta;
        boolean lockedMode = false;
        ArchiveScan scan = hasStoragePermission() ? getScan() : null;
        String presetName = presetLabel(detectGraphicsPreset());
        DriverManager.DriverInfo drv = DriverManager.findDriverById(this, DriverManager.getSelectedDriverId(mPrefs));
        String drvLabel = (drv != null ? drv.name : (es ? "Driver del sistema" : "System Driver"));
        String styleLabel = ControllerPreviewView.friendlyStyleName(this, resolveControllerPreviewStyle());

        switch (idx) {
            case 0:
                lockedMode = !ready;
                badge = ready ? (es ? "LISTO PARA JUGAR" : "READY TO PLAY")
                              : (es ? "BLOQUEADO · FALTAN ARCHIVOS" : "LOCKED · MISSING FILES");
                title = es ? "MODO HISTORIA" : "STORY MODE";
                desc = ready
                        ? (es ? "Acompaña a Zero y a Mikhail en la historia completa de Drakengard 3, con cinemáticas, voces y guardado directo en tu dispositivo."
                              : "Join Zero and Mikhail through the full Drakengard 3 campaign with cutscenes, voices, and direct device saves.")
                        : (es ? "Antes de entrar en combate, prepara tu copia del juego y la actualización 1.01 usando el asistente guiado."
                              : "Before entering battle, prepare your game disc and 1.01 update using the guided setup wizard.");
                cta = ready ? (es ? "INICIAR HISTORIA" : "START STORY")
                            : (es ? "ABRIR ASISTENTE" : "OPEN WIZARD");
                break;
            case 1:
                badge = es ? "ASISTENTE GUIADO" : "GUIDED SETUP";
                title = es ? "PREPARAR JUEGO" : "SETUP WIZARD";
                desc = es
                        ? "Revisa en 4 pasos sencillos si ya tienes permisos, la copia del juego, tus DLCs y cualquier parche de idioma listo."
                        : "Check in 4 easy steps whether permissions, your game copy, DLCs, and language patches are ready.";
                cta = es ? "REVISAR ARCHIVOS" : "CHECK FILES";
                break;
            case 2:
                badge = es ? "PERFIL ACTIVO: " + presetName.toUpperCase(Locale.ROOT)
                           : "ACTIVE PROFILE: " + presetName.toUpperCase(Locale.ROOT);
                title = es ? "CALIDAD VISUAL" : "VISUAL QUALITY";
                desc = es
                        ? "Elige entre más nitidez visual o más fluidez en combate, ajusta la distancia de vista, trucos o prueba drivers de video."
                        : "Choose between sharper visuals or smoother combat framerate, adjust view distance, cheats, or GPU drivers.";
                cta = es ? "ABRIR AJUSTES" : "OPEN SETTINGS";
                break;
            case 3:
                badge = es ? "ESTILO ACTUAL: " + styleLabel.toUpperCase(Locale.ROOT)
                           : "ACTIVE STYLE: " + styleLabel.toUpperCase(Locale.ROOT);
                title = es ? "CONTROLES Y MANDO" : "CONTROLS & PAD";
                desc = es
                        ? "Cambia los iconos entre PlayStation, Xbox, Nintendo o diseño Zero, y acomoda los botones en pantalla a tu gusto."
                        : "Switch prompts between PlayStation, Xbox, Nintendo, or Zero icons, and freely arrange touch buttons.";
                cta = es ? "CONFIGURAR MANDO" : "CONFIGURE PAD";
                break;
            case 4:
                TrophyPackReader.PackSummary tp = mCachedTrophies;
                badge = (tp != null && tp.loaded)
                        ? (es ? tp.unlockedCount + " DE " + tp.items.size() + " DESBLOQUEADOS"
                              : tp.unlockedCount + " OF " + tp.items.size() + " UNLOCKED")
                        : (es ? "REGISTRO DE TROFEOS" : "TROPHY COLLECTION");
                title = es ? "TROFEOS" : "TROPHIES";
                desc = es
                        ? "Consulta tu progreso hacia el Platino, revisa los trofeos secretos y mira cuándo desbloqueaste cada logro."
                        : "Track your road to the Platinum trophy, view unlocked icons, and check unlock timestamps.";
                cta = es ? "VER TROFEOS" : "VIEW TROPHIES";
                break;
            default:
                int dlcCount = scan != null ? scan.dlcs.size() : 0;
                int modCount = scan != null ? scan.activeModsCount : 0;
                badge = es ? (dlcCount + " DLCs · " + modCount + " MODS ACTIVOS")
                           : (dlcCount + " DLCs · " + modCount + " ACTIVE MODS");
                title = es ? "ARCHIVOS Y MODS" : "FILES & MODS";
                desc = es
                        ? "Agrega paquetes adicionales, activa o pausa traducciones, respalda tus partidas guardadas y exporta registros de diagnóstico."
                        : "Install expansion packs, toggle translations or mods, back up savedata, and export diagnostic logs.";
                cta = es ? "GESTIONAR ARCHIVOS" : "MANAGE FILES";
                break;
        }

        if (mHeroBadgeTv != null) {
            mHeroBadgeTv.setText(badge);
            mHeroBadgeTv.setTextColor(lockedMode ? COL_WARN : Color.WHITE);
            mHeroBadgeTv.setBackground(ConsoleTheme.sharpRect(
                    lockedMode ? 0xD93B240C : COL_ACCENT,
                    lockedMode ? COL_WARN : COL_ACCENT2,
                    dp(1), 0));
        }
        if (mHeroTitleTv != null) mHeroTitleTv.setText(title);
        if (mHeroDescTv != null) mHeroDescTv.setText(desc);
        if (mHeroCtaBtn != null) mHeroCtaBtn.setText(cta);
        if (mHeroMetaTv != null) {
            mHeroMetaTv.setText(presetName + "  ·  " + drvLabel + "  ·  " + styleLabel);
        }

        if (animate && mHeroTextCol != null) {
            mHeroTextCol.setAlpha(0.15f);
            mHeroTextCol.setTranslationY(dp(10));
            mHeroTextCol.animate().alpha(1f).translationY(0f)
                    .setDuration(190L).setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    private void executeHomeTile(int idx) {
        boolean ready = hasStoragePermission() && isMandatoryReady(getScan());
        switch (idx) {
            case 0:
                if (ready) {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.LAUNCH);
                    launchGame();
                } else {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
                    showSetupGuide(true);
                }
                break;
            case 1:
                showSetupGuide(true);
                break;
            case 2:
                mSettingsCategory = 0;
                selectTab(TAB_SETTINGS);
                break;
            case 3:
                selectTab(TAB_PAD);
                break;
            case 4:
                selectTab(TAB_TROPHIES);
                break;
            case 5:
                selectTab(TAB_FILES);
                break;
        }
    }

    // ==================== TAB 1: AJUSTES (FIVEPOCKET 2-COL CONSOLE TABLE) ====================
    private View buildSettingsScene() {
        final boolean es = isSpanishUi();
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setBackground(ConsoleTheme.sharpRect(COL_CARD, COL_BORDER, dp(1), 0));

        String[] catNames = {
            es ? "Gráficos" : "Graphics",
            es ? "Escena" : "Scene",
            es ? "Métricas" : "Metrics",
            es ? "Sistema" : "System",
            es ? "Trucos" : "Cheats",
            es ? "Drivers GPU" : "GPU Drivers",
            es ? "Info Dispositivo" : "Device Info"
        };
        if (mSettingsCategory < 0 || mSettingsCategory >= catNames.length) mSettingsCategory = 0;

        frame.addView(ConsoleTheme.buildIvoryHeader(this, mTheme,
                es ? "AJUSTES" : "SETTINGS", catNames[mSettingsCategory].toUpperCase(Locale.ROOT)),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);

        // Left category rail (short names, clean architectural width)
        ScrollView catScroll = new ScrollView(this);
        catScroll.setVerticalScrollBarEnabled(false);
        LinearLayout catList = new LinearLayout(this);
        catList.setOrientation(LinearLayout.VERTICAL);
        catList.setBackgroundColor(0xD80C0C10);

        final TextView[] catBtns = new TextView[catNames.length];
        for (int i = 0; i < catNames.length; i++) {
            final int ci = i;
            boolean sel = (i == mSettingsCategory);
            TextView cb = new TextView(this);
            cb.setText(catNames[i]);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            cb.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            cb.setSingleLine(true);
            cb.setEllipsize(TextUtils.TruncateAt.END);
            cb.setPadding(dp(12), dp(11), dp(10), dp(11));
            cb.setTextColor(sel ? COL_INK : COL_TEXT);
            cb.setBackground(sel
                    ? ConsoleTheme.topAccentRect(COL_IVORY, COL_ACCENT2, Color.TRANSPARENT, dp(3), 0)
                    : ConsoleTheme.rippleSharp(Color.TRANSPARENT, Color.TRANSPARENT, 0, 0));
            cb.setOnClickListener(v -> {
                if (mSettingsCategory != ci) {
                    mSettingsCategory = ci;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    selectTabInternal(TAB_SETTINGS, false);
                }
            });
            catList.addView(cb, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            catList.addView(ConsoleTheme.hairline(this, COL_BORDER), new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
            catBtns[i] = cb;
        }
        catScroll.addView(catList, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        split.addView(catScroll, new LinearLayout.LayoutParams(dp(148), LinearLayout.LayoutParams.MATCH_PARENT));

        split.addView(ConsoleTheme.hairline(this, COL_BORDER), new LinearLayout.LayoutParams(
                dp(1), LinearLayout.LayoutParams.MATCH_PARENT));

        // Right detail pane
        mSettingsDetailScroll = new ScrollView(this);
        mSettingsDetailScroll.setFillViewport(true);
        mContentContainer = new LinearLayout(this);
        mContentContainer.setOrientation(LinearLayout.VERTICAL);
        mContentContainer.setPadding(dp(16), dp(14), dp(16), dp(16));
        mSettingsDetailScroll.addView(mContentContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        split.addView(mSettingsDetailScroll, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        populateSettingsCategory();

        mContentContainer.setAlpha(0f);
        mContentContainer.animate().alpha(1f).setDuration(140L).start();

        frame.addView(split, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(frame, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        return outer;
    }

    private void populateSettingsCategory() {
        if (mContentContainer == null) return;
        mContentContainer.removeAllViews();
        switch (mSettingsCategory) {
            case 0: buildGraphicsCoreCategory(); break;
            case 1: buildGraphicsSceneCategory(); break;
            case 2: buildPerfHudCategory(); break;
            case 3: buildSystemAndThemeCategory(); break;
            case 4: buildCheatsTab(); break;
            case 5: buildDriversTab(); break;
            case 6: buildDeviceAndCheckerCategory(); break;
        }
        applyLauncherFont(mContentContainer);
        applyGamepadFocusTree(mContentContainer);
    }

    private void refreshSettingsDetailPane(boolean preserveScroll) {
        if (mActiveTab != TAB_SETTINGS || mContentContainer == null || mSettingsDetailScroll == null) {
            selectTabInternal(mActiveTab, false);
            return;
        }
        final int prevY = preserveScroll ? mSettingsDetailScroll.getScrollY() : 0;
        populateSettingsCategory();
        mSettingsDetailScroll.post(() -> {
            if (mSettingsDetailScroll != null) {
                mSettingsDetailScroll.scrollTo(0, prevY);
            }
        });
    }

    // ==================== TAB 2: MANDO ====================
    private View buildControllerScene() {
        final boolean es = isSpanishUi();
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setBackground(ConsoleTheme.sharpRect(COL_CARD, COL_BORDER, dp(1), 0));

        frame.addView(ConsoleTheme.buildIvoryHeader(this, mTheme,
                es ? "MANDO Y CONTROLES" : "CONTROLLER & TOUCH",
                ControllerPreviewView.friendlyStyleName(this, resolveControllerPreviewStyle()).toUpperCase(Locale.ROOT)),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);

        ScrollView leftScroll = new ScrollView(this);
        leftScroll.setFillViewport(true);
        mContentContainer = new LinearLayout(this);
        mContentContainer.setOrientation(LinearLayout.VERTICAL);
        mContentContainer.setPadding(dp(14), dp(12), dp(14), dp(14));
        leftScroll.addView(mContentContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        split.addView(leftScroll, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.15f));

        buildControllerLeftControls();

        split.addView(ConsoleTheme.hairline(this, COL_BORDER), new LinearLayout.LayoutParams(
                dp(1), LinearLayout.LayoutParams.MATCH_PARENT));

        // Right preview pane
        LinearLayout rightPane = new LinearLayout(this);
        rightPane.setOrientation(LinearLayout.VERTICAL);
        rightPane.setPadding(dp(14), dp(12), dp(14), dp(12));

        String initialStyle = resolveControllerPreviewStyle();
        mCtrlPreviewTitle = new TextView(this);
        mCtrlPreviewTitle.setText(getString(R.string.sys_preview_title,
                ControllerPreviewView.friendlyStyleName(this, initialStyle)));
        mCtrlPreviewTitle.setTextColor(COL_TEXT);
        mCtrlPreviewTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mCtrlPreviewTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        mCtrlPreviewTitle.setPadding(0, 0, 0, dp(6));
        rightPane.addView(mCtrlPreviewTitle);

        mCtrlPreview = new ControllerPreviewView(this);
        mCtrlPreview.setStyle(initialStyle);
        rightPane.addView(mCtrlPreview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout guideBox = new LinearLayout(this);
        guideBox.setOrientation(LinearLayout.VERTICAL);
        guideBox.setPadding(dp(10), dp(8), dp(10), dp(8));
        guideBox.setBackground(ConsoleTheme.topAccentRect(0xCC16161D, COL_ACCENT, COL_BORDER, dp(2), dp(1)));
        TextView gt = new TextView(this);
        gt.setText(es ? "CONTROLES EN MODO FOTO CAM" : "PHOTO MODE (CAM) LAYOUT");
        gt.setTextColor(COL_ACCENT2);
        gt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        gt.setTypeface(Typeface.SERIF, Typeface.BOLD);
        gt.setLetterSpacing(0.06f);
        guideBox.addView(gt);

        mCtrlFreeCamRow = new LinearLayout(this);
        mCtrlFreeCamRow.setOrientation(LinearLayout.HORIZONTAL);
        mCtrlFreeCamRow.setGravity(Gravity.CENTER_VERTICAL);
        mCtrlFreeCamRow.setPadding(0, dp(5), 0, dp(2));
        HorizontalScrollView fcScroll = new HorizontalScrollView(this);
        fcScroll.setHorizontalScrollBarEnabled(false);
        fcScroll.addView(mCtrlFreeCamRow);
        guideBox.addView(fcScroll);
        rebuildControllerFreeCamStrip(initialStyle);

        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gLp.topMargin = dp(8);
        rightPane.addView(guideBox, gLp);

        split.addView(rightPane, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.95f));

        frame.addView(split, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(frame, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        return outer;
    }

    // ==================== TAB 3: TROFEOS (INLINE TROPHY VIEWER) ====================
    private View buildTrophiesScene() {
        final boolean es = isSpanishUi();
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setBackground(ConsoleTheme.sharpRect(COL_CARD, COL_BORDER, dp(1), 0));

        TrophyPackReader.PackSummary pack = mCachedTrophies;
        String rightMeta = (pack != null && pack.loaded)
                ? (pack.unlockedCount + " / " + pack.items.size())
                : "NPWR04682";
        frame.addView(ConsoleTheme.buildIvoryHeader(this, mTheme,
                es ? "TROFEOS DE DRAKENGARD 3" : "DRAKENGARD 3 TROPHIES", rightMeta),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        if (pack == null || !pack.loaded) {
            if (!mTrophiesLoading) refreshTrophiesAsync();
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(24), dp(24), dp(24), dp(24));

            TextView et = new TextView(this);
            et.setText(mTrophiesLoading
                    ? (es ? "Leyendo archivo TROPHY.TRP..." : "Reading TROPHY.TRP...")
                    : getString(R.string.files_trophies_missing));
            et.setTextColor(COL_MUTED);
            et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            et.setGravity(Gravity.CENTER);
            empty.addView(et);

            TextView btnOpenFiles = makeAccentButton(es ? "IR A ARCHIVOS" : "OPEN FILES");
            ((LinearLayout.LayoutParams) btnOpenFiles.getLayoutParams()).topMargin = dp(12);
            btnOpenFiles.setOnClickListener(v -> selectTab(TAB_FILES));
            empty.addView(btnOpenFiles);

            frame.addView(empty, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            outer.addView(frame, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            return outer;
        }

        // Top progress + filter strip
        LinearLayout topSummary = new LinearLayout(this);
        topSummary.setOrientation(LinearLayout.HORIZONTAL);
        topSummary.setGravity(Gravity.CENTER_VERTICAL);
        topSummary.setPadding(dp(14), dp(10), dp(14), dp(10));
        topSummary.setBackgroundColor(0xD80D0D12);

        LinearLayout progCol = new LinearLayout(this);
        progCol.setOrientation(LinearLayout.VERTICAL);
        int total = Math.max(1, pack.items.size());
        int pct = (pack.unlockedCount * 100) / total;
        TextView statsTv = new TextView(this);
        statsTv.setText(getString(R.string.trophy_dlg_sub,
                pack.unlockedCount, pack.items.size(),
                pack.platUnlocked, pack.goldUnlocked, pack.silverUnlocked, pack.bronzeUnlocked)
                + "  (" + pct + "%)");
        statsTv.setTextColor(COL_TEXT);
        statsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        statsTv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        progCol.addView(statsTv);

        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(total);
        pb.setProgress(pack.unlockedCount);
        pb.setProgressTintList(ColorStateList.valueOf(COL_ACCENT2));
        pb.setProgressBackgroundTintList(ColorStateList.valueOf(0x33FFFFFF));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(6));
        pbLp.topMargin = dp(5);
        progCol.addView(pb, pbLp);

        topSummary.addView(progCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout filterBox = new LinearLayout(this);
        filterBox.setOrientation(LinearLayout.HORIZONTAL);
        String[] fLabels = {
            getString(R.string.trophy_filter_all),
            getString(R.string.trophy_filter_unlocked),
            getString(R.string.trophy_filter_locked)
        };
        final TextView[] fBtns = new TextView[3];
        final LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(14), dp(10), dp(14), dp(14));

        final Runnable rebuildTrophyList = () -> {
            listBox.removeAllViews();
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
            int nonPlatTotal = Math.max(1, pack.items.size() - pack.platTotal);
            int nonPlatUnlocked = Math.max(0, pack.unlockedCount - pack.platUnlocked);

            for (TrophyPackReader.TrophyItem item : pack.items) {
                if (mTrophyFilter == 1 && !item.unlocked) continue;
                if (mTrophyFilter == 2 && item.unlocked) continue;

                int gradeColor = "P".equals(item.grade) ? 0xFF7DD3FC
                        : "G".equals(item.grade) ? 0xFFFACC15
                        : "S".equals(item.grade) ? 0xFFCBD5E1
                        : 0xFFD97706;

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(9), dp(10), dp(9));
                row.setBackground(item.unlocked
                        ? ConsoleTheme.topAccentRect(0xDC1B1720, gradeColor, COL_BORDER, dp(2), dp(1))
                        : ConsoleTheme.sharpRect(0xAA121218, COL_BORDER, dp(1), 0));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(6);

                ImageView iv = new ImageView(this);
                Bitmap bmp;
                synchronized (mTrophyIconCache) {
                    bmp = mTrophyIconCache.get(item.id);
                }
                if (bmp != null) iv.setImageBitmap(bmp);
                iv.setAlpha(item.unlocked ? 1f : 0.35f);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(44), dp(44));
                ilp.rightMargin = dp(12);
                row.addView(iv, ilp);

                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                String gradeLbl = "P".equals(item.grade) ? getString(R.string.trophy_grade_platinum)
                        : "G".equals(item.grade) ? getString(R.string.trophy_grade_gold)
                        : "S".equals(item.grade) ? getString(R.string.trophy_grade_silver)
                        : getString(R.string.trophy_grade_bronze);
                boolean hideDetails = item.hidden && !item.unlocked;

                TextView tTitle = new TextView(this);
                tTitle.setText("[" + gradeLbl.toUpperCase(Locale.ROOT) + "]  "
                        + (hideDetails ? getString(R.string.trophy_hidden_name) : item.name));
                tTitle.setTextColor(item.unlocked ? COL_TEXT : COL_MUTED);
                tTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                tTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
                col.addView(tTitle);

                TextView tDesc = new TextView(this);
                tDesc.setText(hideDetails ? getString(R.string.trophy_hidden_desc) : item.detail);
                tDesc.setTextColor(COL_MUTED);
                tDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                col.addView(tDesc);

                // Per-trophy progress bar & status percentage
                int tMax;
                int tCur;
                String tProgText;
                if ("P".equals(item.grade)) {
                    tMax = nonPlatTotal;
                    tCur = item.unlocked ? nonPlatTotal : nonPlatUnlocked;
                    int tPct = (tCur * 100) / Math.max(1, tMax);
                    tProgText = (es ? "PROGRESO " : "PROGRESS ") + tCur + "/" + tMax + " (" + tPct + "%)";
                } else {
                    tMax = 100;
                    tCur = item.unlocked ? 100 : 0;
                    tProgText = item.unlocked
                            ? (item.unlockedAtSec > 0
                                ? ("100%  ·  " + getString(R.string.trophy_unlocked_on, df.format(new Date(item.unlockedAtSec * 1000L))))
                                : (es ? "100%  ·  DESBLOQUEADO" : "100%  ·  UNLOCKED"))
                            : (hideDetails
                                ? (es ? "0%  ·  TROFEO OCULTO" : "0%  ·  HIDDEN TROPHY")
                                : (es ? "0%  ·  PENDIENTE" : "0%  ·  LOCKED"));
                }

                LinearLayout tProgRow = new LinearLayout(this);
                tProgRow.setOrientation(LinearLayout.HORIZONTAL);
                tProgRow.setGravity(Gravity.CENTER_VERTICAL);
                tProgRow.setPadding(0, dp(5), 0, 0);

                ProgressBar tPb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                tPb.setMax(tMax);
                tPb.setProgress(tCur);
                tPb.setProgressTintList(ColorStateList.valueOf(item.unlocked ? COL_OK : gradeColor));
                tPb.setProgressBackgroundTintList(ColorStateList.valueOf(0x28FFFFFF));
                LinearLayout.LayoutParams tPbLp = new LinearLayout.LayoutParams(0, dp(5), 1f);
                tPbLp.rightMargin = dp(8);
                tProgRow.addView(tPb, tPbLp);

                TextView tPctTv = new TextView(this);
                tPctTv.setText(tProgText);
                tPctTv.setTextColor(item.unlocked ? COL_OK : COL_MUTED);
                tPctTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
                tPctTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                tProgRow.addView(tPctTv);

                col.addView(tProgRow);
                row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                listBox.addView(row, rlp);
            }
            applyLauncherFont(listBox);
        };

        for (int i = 0; i < 3; i++) {
            final int fi = i;
            TextView b = new TextView(this);
            configureTogglePill(b, fLabels[i], i == mTrophyFilter);
            b.setOnClickListener(v -> {
                mTrophyFilter = fi;
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                for (int k = 0; k < 3; k++) stylePill(fBtns[k], k == fi);
                rebuildTrophyList.run();
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = dp(6);
            filterBox.addView(b, blp);
            fBtns[i] = b;
        }
        topSummary.addView(filterBox);

        frame.addView(topSummary, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        frame.addView(ConsoleTheme.hairline(this, COL_BORDER), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        ScrollView listScroll = new ScrollView(this);
        listScroll.addView(listBox, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        rebuildTrophyList.run();

        frame.addView(listScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(frame, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        return outer;
    }

    // ==================== TAB 4: ARCHIVOS Y MODS ====================
    private View buildFilesHubScene() {
        final boolean es = isSpanishUi();
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setBackground(ConsoleTheme.sharpRect(COL_CARD, COL_BORDER, dp(1), 0));

        frame.addView(ConsoleTheme.buildIvoryHeader(this, mTheme,
                es ? "ARCHIVOS Y MODS" : "FILES & MODS", "/sdcard/Drakengard3/"),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout subBar = new LinearLayout(this);
        subBar.setOrientation(LinearLayout.HORIZONTAL);
        subBar.setGravity(Gravity.CENTER_VERTICAL);
        subBar.setPadding(dp(14), dp(8), dp(14), dp(8));
        subBar.setBackgroundColor(0xD80D0D12);

        TextView tabBase = new TextView(this);
        configureTogglePill(tabBase, es ? "Base, DLCs y Respaldo" : "Base, DLCs & Backups", mFilesSubTab == 0);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tbLp.rightMargin = dp(6);
        tabBase.setOnClickListener(v -> {
            if (mFilesSubTab != 0) {
                mFilesSubTab = 0;
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                selectTabInternal(TAB_FILES, false);
            }
        });
        subBar.addView(tabBase, tbLp);

        TextView tabMods = new TextView(this);
        configureTogglePill(tabMods, es ? "Mods y Traducción" : "Mods & Patches", mFilesSubTab == 1);
        tabMods.setOnClickListener(v -> {
            if (mFilesSubTab != 1) {
                mFilesSubTab = 1;
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                selectTabInternal(TAB_FILES, false);
            }
        });
        subBar.addView(tabMods);

        subBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView btnWizard = makeAccentButton(es ? "Asistente 4 Pasos" : "4-Step Wizard");
        btnWizard.setPadding(dp(12), dp(6), dp(12), dp(6));
        btnWizard.setOnClickListener(v -> showSetupGuide(true));
        subBar.addView(btnWizard);

        frame.addView(subBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        frame.addView(ConsoleTheme.hairline(this, COL_BORDER), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        mContentContainer = new LinearLayout(this);
        mContentContainer.setOrientation(LinearLayout.VERTICAL);
        mContentContainer.setPadding(dp(16), dp(14), dp(16), dp(16));
        scroll.addView(mContentContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        if (mFilesSubTab == 1) buildModsTab();
        else buildFilesTab();

        frame.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(frame, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        return outer;
    }

    // ==================== TAB 5: INFO (SIDEBAR + DETAIL) ====================
    private View buildInfoHubScene() {
        final boolean es = isSpanishUi();
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setBackground(ConsoleTheme.sharpRect(COL_CARD, COL_BORDER, dp(1), 0));

        String[] catNames = {
            es ? "Resumen" : "Overview",
            "Zero",
            es ? "Actualizaciones" : "Updates",
            es ? "Arquitectura" : "Architecture",
            es ? "Cr\u00E9ditos" : "Credits",
            es ? "Legal y Licencia" : "Legal & License",
            es ? "Glosario" : "Glossary"
        };
        if (mInfoCategory < 0 || mInfoCategory >= catNames.length) mInfoCategory = 0;

        frame.addView(ConsoleTheme.buildIvoryHeader(this, mTheme,
                es ? "INFORMACI\u00D3N" : "INFORMATION",
                catNames[mInfoCategory].toUpperCase(Locale.ROOT) + "  \u00B7  v" + getAppVersion()),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);

        // Left category rail (matching AJUSTES style & active accent)
        ScrollView catScroll = new ScrollView(this);
        catScroll.setVerticalScrollBarEnabled(false);
        LinearLayout catList = new LinearLayout(this);
        catList.setOrientation(LinearLayout.VERTICAL);
        catList.setBackgroundColor(0xD80C0C10);

        for (int i = 0; i < catNames.length; i++) {
            final int ci = i;
            boolean sel = (i == mInfoCategory);
            TextView cb = new TextView(this);
            cb.setText(catNames[i]);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            cb.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            cb.setSingleLine(true);
            cb.setEllipsize(TextUtils.TruncateAt.END);
            cb.setPadding(dp(12), dp(11), dp(10), dp(11));
            cb.setTextColor(sel ? COL_INK : COL_TEXT);
            cb.setBackground(sel
                    ? ConsoleTheme.topAccentRect(COL_IVORY, COL_ACCENT2, Color.TRANSPARENT, dp(3), 0)
                    : ConsoleTheme.rippleSharp(Color.TRANSPARENT, Color.TRANSPARENT, 0, 0));
            cb.setOnClickListener(v -> {
                if (mInfoCategory != ci) {
                    mInfoCategory = ci;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    selectTabInternal(TAB_INFO, false);
                }
            });
            catList.addView(cb, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            catList.addView(ConsoleTheme.hairline(this, COL_BORDER), new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        }
        catScroll.addView(catList, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        split.addView(catScroll, new LinearLayout.LayoutParams(dp(152), LinearLayout.LayoutParams.MATCH_PARENT));

        split.addView(ConsoleTheme.hairline(this, COL_BORDER), new LinearLayout.LayoutParams(
                dp(1), LinearLayout.LayoutParams.MATCH_PARENT));

        // Right detail pane
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        mContentContainer = new LinearLayout(this);
        mContentContainer.setOrientation(LinearLayout.VERTICAL);
        mContentContainer.setPadding(dp(16), dp(14), dp(16), dp(16));
        scroll.addView(mContentContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        split.addView(scroll, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        populateInfoCategory();

        mContentContainer.setAlpha(0f);
        mContentContainer.animate().alpha(1f).setDuration(140L).start();

        frame.addView(split, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(frame, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        return outer;
    }

    private void populateInfoCategory() {
        if (mContentContainer == null) return;
        mContentContainer.removeAllViews();
        switch (mInfoCategory) {
            case 0: buildInfoOverviewCategory(); break;
            case 1: buildInfoZeroCategory(); break;
            case 2: buildInfoUpdatesCategory(); break;
            case 3: buildInfoArchitectureCategory(); break;
            case 4: buildInfoCreditsCategory(); break;
            case 5: buildInfoLegalCategory(); break;
            case 6: buildInfoGlossaryCategory(); break;
        }
        applyLauncherFont(mContentContainer);
        applyGamepadFocusTree(mContentContainer);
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
        boolean dynRes     = mIni.getBool("RSX_DYN_RES", false);
        String dynMin      = mIni.get("RSX_DYN_RES_MIN", "0.6");
        String shaderWait  = mIni.get("DOD3_SHADER_WAIT", "");

        SocProfileDb.Profile sp = SocProfileDb.resolve(this, mBaseDir);
        if (dynRes
                && normalizeScale(sp.scale).equals(scale)
                && sp.dynMin.equals(dynMin)
                && sp.fps.equalsIgnoreCase(fps)
                && sp.fsr.equals(fsr)
                && shaderWait.isEmpty()
                && sp.aniso.equals(aniso)
                && sp.shadows.equals(shadows)
                && sp.texQuality.equals(texQuality)
                && sp.lowRam == lowRam) {
            return "recommended";
        }

        for (GfxPreset p : GFX_PRESETS) {
            if ("recommended".equals(p.id)) continue;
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

    private void applySocAutoConfig(SocProfileDb.Profile sp) {
        if (sp == null) return;
        GfxPreset target = null;
        for (GfxPreset p : GFX_PRESETS) {
            if (p.id.equals(sp.basePresetId)) { target = p; break; }
        }
        if (target != null) {
            mIni.setInMemory("DOD3_DRAW_DISTANCE", target.drawDist);
            mIni.setInMemory("DOD3_TREE_LOD", target.treeLod);
            mIni.setInMemory("DOD3_PARTICLES", target.particles);
            mIni.setInMemory("DOD3_POSTFX", target.postfx ? "" : "0");
            mIni.setInMemory("DOD3_POSTFX_QUALITY", (target.postfx && sp.tier >= 2) ? "high" : "");
            mIni.setInMemory("DOD3_DOF", target.dof ? "" : "0");
            mIni.setInMemory("DOD3_MOTION_BLUR", target.motionBlur ? "" : "0");
            mIni.setInMemory("DOD3_DISTORTION", target.distortion ? "" : "0");
            mIni.setInMemory("DOD3_LOW_QUALITY", target.lowQuality ? "1" : "");
            mIni.setInMemory("RSX_VSYNC", target.vsync);
            mIni.setInMemory("RSX_AA", target.aa);
        }
        mIni.setInMemory("RSX_SCALE", sp.scale);
        mIni.setInMemory("RSX_DYN_RES", "1");
        mIni.setInMemory("RSX_DYN_RES_MIN", sp.dynMin);
        mIni.setInMemory("DOD3_FPS", sp.fps);
        mIni.setInMemory("RSX_FSR", sp.fsr);
        mIni.setInMemory("RSX_FSR_SHARP", sp.fsrSharp);
        mIni.setInMemory("DOD3_SHADER_WAIT", "");
        mIni.setInMemory("RSX_ASYNC_SHADERS", "");
        mIni.setInMemory("RSX_ANISO", sp.aniso);
        mIni.setInMemory("DOD3_SHADOWS", sp.shadows);
        mIni.setInMemory("DOD3_TEX_QUALITY", sp.texQuality);
        mIni.setInMemory("DOD3_LOW_RAM", sp.lowRam ? "1" : "");
        mIni.setInMemory("DOD3_SCREEN_BLOOD", sp.lowRam ? "0" : "");
        mIni.setInMemory("RSX_SKIP_OCCLUSION", "1");
        mIni.save();

        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
        refreshSettingsDetailPane(true);
        boolean es = isSpanishUi();
        String label = (sp.name != null && !sp.name.isEmpty()) ? sp.name : sp.hw.socModel;
        Toast.makeText(this,
                (es ? "Auto-configurado para " : "Auto-configured for ") + label,
                Toast.LENGTH_SHORT).show();
    }

    private String presetLabel(String id) {
        for (GfxPreset p : GFX_PRESETS) {
            if (p.id.equals(id)) return getString(p.labelRes);
        }
        return getString(R.string.preset_custom_label);
    }

    private String presetDescription(String id) {
        if ("recommended".equals(id)) {
            SocProfileDb.Profile sp = SocProfileDb.resolve(this, mBaseDir);
            String title = (sp.name != null && !sp.name.isEmpty()) ? sp.name : sp.hw.gpuName;
            return title + " \u2014 " + (isSpanishUi() ? sp.summaryEs : sp.summaryEn);
        }
        for (GfxPreset p : GFX_PRESETS) {
            if (p.id.equals(id)) return getString(p.descRes);
        }
        return getString(R.string.preset_custom_desc);
    }

    private void applyGraphicsPreset(String id, boolean fromHome) {
        if ("recommended".equals(id)) {
            applySocAutoConfig(SocProfileDb.resolve(this, mBaseDir));
            return;
        }
        if ("custom".equals(id)) {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
            if (fromHome) {
                mSettingsCategory = 0;
                selectTab(TAB_SETTINGS);
            } else {
                refreshPresetBanner();
            }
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

        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
        refreshSettingsDetailPane(true);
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

    // ==================== AJUSTES CATEGORIES & MANDO LEFT ====================
    private void buildGraphicsCoreCategory() {
        addSectionHeader(getString(R.string.gfx_sec_title), getString(R.string.gfx_sec_sub));
        addGlossaryShortcutRow(GraphicsGlossary.CAT_GRAPHICS);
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

        String paceVal = mIni.get("RSX_PRESENT_PACE", "").trim().toLowerCase(Locale.ROOT);
        if ("2".equals(paceVal)) paceVal = "vsync";
        else if (!"1".equals(paceVal) && !"vsync".equals(paceVal)) paceVal = "0";
        addChoiceRow(getString(R.string.gfx_pace_title), getString(R.string.gfx_pace_desc),
                new String[] { getString(R.string.opt_off), "Timer", "VSync" },
                new String[] { "0", "1", "vsync" },
                paceVal,
                val -> mIni.set("RSX_PRESENT_PACE", val));

        addChoiceRow(getString(R.string.gfx_aa_title), getString(R.string.gfx_aa_desc),
                new String[] { getString(R.string.opt_off), "FXAA" },
                new String[] { "", "fxaa" },
                mIni.get("RSX_AA", ""),
                val -> { mIni.set("RSX_AA", val); refreshPresetBanner(); });

        final boolean isAdrenoGpu = DriverManager.detectGpuEnvironment(mBaseDir).isAdreno;
        String curFsr = mIni.get("RSX_FSR", "").toLowerCase(Locale.ROOT);
        if (!isAdrenoGpu && "3".equals(curFsr)) curFsr = "1";
        addChoiceRow(getString(R.string.gfx_fsr_title), getString(R.string.gfx_fsr_desc),
                isAdrenoGpu
                        ? new String[] { getString(R.string.opt_off), getString(R.string.gfx_fsr_on), getString(R.string.gfx_fsr_rcas), "SGSR2" }
                        : new String[] { getString(R.string.opt_off), getString(R.string.gfx_fsr_on), getString(R.string.gfx_fsr_rcas) },
                isAdrenoGpu
                        ? new String[] { "", "1", "2", "3" }
                        : new String[] { "", "1", "2" },
                curFsr,
                val -> { mIni.set("RSX_FSR", val); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_fsr_sharp_title), getString(R.string.gfx_fsr_sharp_desc),
                new String[] { getString(R.string.gfx_fsr_sharp_soft), getString(R.string.gfx_fsr_sharp_med), getString(R.string.gfx_fsr_sharp_high), getString(R.string.gfx_fsr_sharp_max) },
                new String[] { "0.3", "0.5", "0.7", "0.9" },
                mIni.get("RSX_FSR_SHARP", "0.7"),
                val -> mIni.set("RSX_FSR_SHARP", val));

        boolean es = isSpanishUi();
        addSwitchRow(
                es ? "Resolución Dinámica" : "Dynamic Resolution",
                es ? "Baja o sube la escala interna automáticamente si cae el frametime."
                   : "Automatically adjusts internal scale when frametime misses the FPS target.",
                mIni.getBool("RSX_DYN_RES", false),
                on -> mIni.set("RSX_DYN_RES", on ? "1" : ""));

        addChoiceRow(
                es ? "Escala Mínima Dinámica" : "Dynamic Resolution Floor",
                es ? "Límite inferior al que puede bajar la resolución dinámica."
                   : "Minimum internal resolution scale allowed for dynamic scaling.",
                new String[] { "50%", "60%", "75%" },
                new String[] { "0.5", "0.6", "0.75" },
                mIni.get("RSX_DYN_RES_MIN", "0.6"),
                val -> mIni.set("RSX_DYN_RES_MIN", val));

        addChoiceRow(
                es ? "Espera de Shaders Vulkan" : "Vulkan Shader Wait",
                es ? "Async evita stutter al compilar; Opacos evita mallas negras breves."
                   : "Async prevents compile stutter; Opaque waits briefly for opaque draws.",
                new String[] {
                    es ? "Async (Sin stutter)" : "Async (No stutter)",
                    es ? "Esperar Opacos" : "Wait Opaque",
                    es ? "Sincrónico" : "Sync All"
                },
                new String[] { "", "1", "2" },
                mIni.get("DOD3_SHADER_WAIT", ""),
                val -> mIni.set("DOD3_SHADER_WAIT", val));

        addSwitchRow(
                es ? "Modo Final D (Baja Latencia)" : "Final D Mode (Low Latency)",
                es ? "Cola de audio ~10 ms, present pacing, OneFrameThreadLag=0 y pausa escala dinámica."
                   : "~10 ms audio queue, present pacing, OneFrameThreadLag=0, and pauses dynamic scaling.",
                mIni.getBool("DOD3_FINAL_D_MODE", false),
                on -> mIni.set("DOD3_FINAL_D_MODE", on ? "1" : ""));

        addChoiceRow(getString(R.string.gfx_af_title), getString(R.string.gfx_af_desc),
                new String[] { "1x", "2x", "4x", "8x", "16x" },
                new String[] { "1", "2", "4", "8", "16" },
                mIni.get("RSX_ANISO", "4"),
                val -> { mIni.set("RSX_ANISO", val); refreshPresetBanner(); });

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

        addChoiceRow(getString(R.string.gfx_tex_qual_title), getString(R.string.gfx_tex_qual_desc),
                new String[] { getString(R.string.opt_original), getString(R.string.gfx_tex_qual_med), getString(R.string.gfx_tex_qual_low) },
                new String[] { "", "medium", "low" },
                mIni.get("DOD3_TEX_QUALITY", "").toLowerCase(),
                val -> { mIni.set("DOD3_TEX_QUALITY", val); refreshPresetBanner(); });
    }

    private void buildGraphicsSceneCategory() {
        boolean es = isSpanishUi();
        addSectionHeader(es ? "Escena, Efectos y RAM" : "Scene, Effects & RAM",
                es ? "Ajusta cámara, distancia de dibujado, efectos y límites de memoria." : "Tune camera FOV, draw distance, FX, and memory limits.");
        addGlossaryShortcutRow(GraphicsGlossary.CAT_SCENE);

        addChoiceRow(getString(R.string.gfx_fov_title), getString(R.string.gfx_fov_desc),
                new String[] { getString(R.string.opt_original), "+5°", "+10°", "+15°", "+20°", "+25°", "+30°" },
                new String[] { "", "5", "10", "15", "20", "25", "30" },
                mIni.get("DOD3_FOV", ""),
                val -> mIni.set("DOD3_FOV", val));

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

        addSwitchRow(getString(R.string.gfx_low_ram_title), getString(R.string.gfx_low_ram_desc),
                mIni.getBool("DOD3_LOW_RAM", false),
                on -> { mIni.set("DOD3_LOW_RAM", on ? "1" : ""); refreshPresetBanner(); });

        addChoiceRow(getString(R.string.gfx_blood_title), getString(R.string.gfx_blood_desc),
                new String[] { getString(R.string.opt_original), getString(R.string.gfx_blood_border), getString(R.string.opt_off) },
                new String[] { "", "border", "0" },
                mIni.get("DOD3_SCREEN_BLOOD", ""),
                val -> mIni.set("DOD3_SCREEN_BLOOD", val));
    }

    private void buildPerfHudCategory() {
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
        cb.setOnCheckedChangeListener((b, c) -> {
            UiSfxPlayer.play(this, c ? UiSfxPlayer.Sfx.TOGGLE_ON : UiSfxPlayer.Sfx.TOGGLE_OFF);
            mPrefs.edit().putBoolean(prefKey, c).apply();
        });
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
        return ConsoleTheme.resolveEffectiveStyle(this, mIni, !listConnectedControllers().isEmpty());
    }

    private void updateControllerPreview() {
        updateAdaptiveChrome();
        String style = resolveControllerPreviewStyle();
        if (mCtrlPreview != null) {
            mCtrlPreview.setStyle(style);
        }
        if (mCtrlPreviewTitle != null) {
            mCtrlPreviewTitle.setText(getString(R.string.sys_preview_title,
                    ControllerPreviewView.friendlyStyleName(this, style)));
        }
        rebuildControllerFreeCamStrip(style);
    }

    private void rebuildControllerFreeCamStrip(String style) {
        if (mCtrlFreeCamRow == null) return;
        mCtrlFreeCamRow.removeAllViews();
        String[][] pairs = ConsoleTheme.formatFreeCamLegendPairs(style, isSpanishUi());
        for (int i = 0; i < pairs.length; i++) {
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(dp(6), dp(3), dp(6), dp(3));
            chip.setBackground(ConsoleTheme.sharpRect(0xD01E1E28, COL_BORDER, dp(1), 0));

            TextView kTv = new TextView(this);
            kTv.setText(pairs[i][0]);
            kTv.setTextColor(COL_INK);
            kTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            kTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            kTv.setPadding(dp(4), dp(1), dp(4), dp(1));
            kTv.setBackgroundColor(COL_IVORY);
            LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            kLp.rightMargin = dp(5);
            chip.addView(kTv, kLp);

            TextView vTv = new TextView(this);
            vTv.setText(pairs[i][1]);
            vTv.setTextColor(COL_TEXT);
            vTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            vTv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            chip.addView(vTv);

            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < pairs.length - 1) cLp.rightMargin = dp(5);
            mCtrlFreeCamRow.addView(chip, cLp);
        }
    }

    private void showGamepadRemapDialog() {
        final boolean es = isSpanishUi();
        final String effStyle = resolveControllerPreviewStyle();
        final String labelStyle = "actions".equals(effStyle) ? "xbox" : effStyle;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(ConsoleTheme.topAccentRect(COL_SIDEBAR, COL_ACCENT2, COL_BORDER, dp(3), dp(1)));

        box.addView(ConsoleTheme.buildIvoryHeader(this, mTheme,
                es ? "PERSONALIZAR BOTONES DEL MANDO" : "REMAP CONTROLLER BUTTONS",
                ControllerPreviewView.friendlyStyleName(this, labelStyle).toUpperCase(Locale.ROOT)),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView sub = new TextView(this);
        sub.setText(es
                ? "Toca cualquier acción para asignarle otro botón físico (puedes pulsar el botón real en tu mando o elegirlo en pantalla)."
                : "Tap any action to assign a different physical button (press the real button on your controller or pick it on screen).");
        sub.setTextColor(COL_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        sub.setPadding(dp(14), dp(10), dp(14), dp(8));
        box.addView(sub);

        ScrollView sv = new ScrollView(this);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(14), dp(4), dp(14), dp(10));
        sv.addView(list, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        box.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.min(dp(230), Math.round(getResources().getDisplayMetrics().heightPixels * 0.48f))));

        final Runnable[] rebuildRows = new Runnable[1];
        rebuildRows[0] = () -> {
            list.removeAllViews();
            for (final GamepadRemapper.ActionSlot slot : GamepadRemapper.SLOTS) {
                int phys = GamepadRemapper.getPhysicalForAction(this, slot.gameKeyCode);
                boolean custom = (phys != slot.gameKeyCode);

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(7), dp(10), dp(7));
                row.setBackground(ConsoleTheme.rippleSharp(
                        custom ? 0xD820161C : 0xB814141C,
                        custom ? COL_ACCENT2 : COL_BORDER, dp(1), 0));
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(5);

                LinearLayout left = new LinearLayout(this);
                left.setOrientation(LinearLayout.VERTICAL);
                TextView aTv = new TextView(this);
                aTv.setText(es ? slot.labelEs : slot.labelEn);
                aTv.setTextColor(COL_TEXT);
                aTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                aTv.setTypeface(Typeface.SERIF, Typeface.BOLD);
                left.addView(aTv);

                TextView defTv = new TextView(this);
                defTv.setText((es ? "Por defecto: " : "Default: ") + GamepadRemapper.keyLabel(slot.gameKeyCode, labelStyle));
                defTv.setTextColor(COL_MUTED);
                defTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
                left.addView(defTv);
                row.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView keyPill = new TextView(this);
                keyPill.setText(GamepadRemapper.keyLabel(phys, labelStyle));
                keyPill.setTextColor(custom ? COL_INK : COL_TEXT);
                keyPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                keyPill.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                keyPill.setPadding(dp(10), dp(4), dp(10), dp(4));
                keyPill.setBackground(custom
                        ? ConsoleTheme.topAccentRect(COL_IVORY, COL_ACCENT2, 0x33000000, dp(2), dp(1))
                        : ConsoleTheme.sharpRect(0xD022222C, COL_BORDER, dp(1), 0));
                row.addView(keyPill);

                row.setOnClickListener(v -> {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    showGamepadCaptureDialog(slot, labelStyle, () -> {
                        rebuildRows[0].run();
                        updateControllerPreview();
                    });
                });
                list.addView(row, rLp);
            }
            applyLauncherFont(list);
            applyGamepadFocusTree(list);
        };
        rebuildRows[0].run();

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setPadding(dp(14), dp(8), dp(14), dp(12));

        TextView btnReset = makeActionButton(es ? "Restablecer" : "Reset All");
        ((LinearLayout.LayoutParams) btnReset.getLayoutParams()).rightMargin = dp(8);
        btnReset.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            GamepadRemapper.resetAll(this);
            rebuildRows[0].run();
            updateControllerPreview();
        });
        footer.addView(btnReset);

        TextView btnDone = makeAccentButton(es ? "Listo" : "Done");
        footer.addView(btnDone);
        box.addView(footer);

        final AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        btnDone.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            dlg.dismiss();
        });
        applyLauncherFont(box);
        wireDialogGamepadFocus(dlg);
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            dlg.getWindow().setLayout(Math.min(dp(560), (int) (dm.widthPixels * 0.90f)),
                    LinearLayout.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showGamepadCaptureDialog(final GamepadRemapper.ActionSlot slot, final String labelStyle, final Runnable onPicked) {
        final boolean es = isSpanishUi();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(12));
        box.setBackground(ConsoleTheme.topAccentRect(COL_SIDEBAR, COL_ACCENT2, COL_BORDER, dp(3), dp(1)));

        TextView title = new TextView(this);
        title.setText(es ? slot.labelEs : slot.labelEn);
        title.setTextColor(COL_TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        box.addView(title);

        TextView hint = new TextView(this);
        hint.setText(es
                ? "Pulsa ahora un botón en tu mando físico (Xbox / PS / Switch) o elige un botón debajo:"
                : "Press any button on your connected controller now, or tap a button below:");
        hint.setTextColor(COL_MUTED);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        hint.setPadding(0, dp(4), 0, dp(10));
        box.addView(hint);

        final AlertDialog[] dlgRef = new AlertDialog[1];

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        int curPhys = GamepadRemapper.getPhysicalForAction(this, slot.gameKeyCode);
        for (int r = 0; r < GamepadRemapper.ASSIGNABLE_KEYS.length; r += 4) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            for (int c = 0; c < 4 && (r + c) < GamepadRemapper.ASSIGNABLE_KEYS.length; c++) {
                final int kc = GamepadRemapper.ASSIGNABLE_KEYS[r + c];
                TextView btn = new TextView(this);
                configureTogglePill(btn, GamepadRemapper.keyLabel(kc, labelStyle), kc == curPhys);
                btn.setOnClickListener(v -> {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                    GamepadRemapper.assignPhysicalToAction(this, slot.gameKeyCode, kc);
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    onPicked.run();
                });
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (c < 3) blp.rightMargin = dp(6);
                row.addView(btn, blp);
            }
            grid.addView(row, rlp);
        }
        box.addView(grid);

        TextView cancel = makeActionButton(getString(R.string.btn_cancel));
        ((LinearLayout.LayoutParams) cancel.getLayoutParams()).topMargin = dp(6);
        cancel.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            if (dlgRef[0] != null) dlgRef[0].dismiss();
        });
        box.addView(cancel);

        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        dlgRef[0] = dlg;
        dlg.setOnKeyListener((d, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && GamepadRemapper.isSupportedButtonKey(keyCode)) {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                GamepadRemapper.assignPhysicalToAction(this, slot.gameKeyCode, keyCode);
                dlg.dismiss();
                onPicked.run();
                return true;
            }
            return false;
        });
        applyLauncherFont(box);
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
    }

    private void buildControllerLeftControls() {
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

        boolean esCtrl = isSpanishUi();
        addSwitchRow(
                esCtrl ? "C\u00E1mara T\u00E1ctil Libre" : "Free Touch Camera",
                esCtrl ? "Desliza el dedo en el lado derecho de la pantalla para girar la c\u00E1mara sin usar solo el stick."
                       : "Drag across open right-side screen space to rotate camera without staying inside the right stick.",
                mPrefs.getBoolean("pad_free_cam", false),
                on -> mPrefs.edit().putBoolean("pad_free_cam", on).apply());

        addChoiceRow(
                esCtrl ? "Sensibilidad C\u00E1mara T\u00E1ctil" : "Touch Camera Sensitivity",
                esCtrl ? "Ajusta la velocidad del stick derecho y del arrastre libre (0.4x a 2.5x)."
                       : "Adjusts right-stick and free-drag camera speed (0.4x to 2.5x).",
                new String[] { "0.4x", "0.6x", "0.8x", "1.0x", "1.3x", "1.6x", "2.0x", "2.5x" },
                new String[] { "40", "60", "80", "100", "130", "160", "200", "250" },
                String.valueOf(mPrefs.getInt("pad_cam_sens", 100)),
                val -> {
                    int pct = 100;
                    try { pct = Integer.parseInt(val); } catch (Throwable ignored) {}
                    mPrefs.edit().putInt("pad_cam_sens", pct).apply();
                });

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

        TextView btnCustomize = makeAccentButton(getString(R.string.sys_pad_customize_btn));
        btnCustomize.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            Intent ed = new Intent(this, PadLayoutEditorActivity.class);
            ed.putExtra("pad_template", mPrefs.getString("pad_template", "actions"));
            ed.putExtra("pad_opacity", mPrefs.getInt("pad_opacity", 75));
            startActivity(ed);
        });
        customizeCard.addView(btnCustomize);
        mContentContainer.addView(customizeCard);

        boolean es = isSpanishUi();
        LinearLayout remapCard = makeRowCard();
        TextView rmTitle = new TextView(this);
        rmTitle.setText(es ? "Botones del mando físico" : "Physical Gamepad Mapping");
        rmTitle.setTextColor(COL_TEXT);
        rmTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        rmTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        remapCard.addView(rmTitle);

        TextView rmDesc = new TextView(this);
        rmDesc.setText(es
                ? "Reasigna saltar, ataques, esquivar, fijar blanco, armas o pausa a cualquier botón de tu mando."
                : "Remap jump, attacks, dodge, lock-on, weapons, or pause to any button on your controller.");
        rmDesc.setTextColor(COL_MUTED);
        rmDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        rmDesc.setPadding(0, dp(2), 0, dp(8));
        remapCard.addView(rmDesc);

        TextView btnRemap = makeAccentButton(es ? "Personalizar botones del mando" : "Customize Gamepad Buttons");
        btnRemap.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            showGamepadRemapDialog();
        });
        remapCard.addView(btnRemap);
        mContentContainer.addView(remapCard);
    }

    private String getActiveAppIconId() {
        try {
            PackageManager pm = getPackageManager();
            int state = pm.getComponentEnabledSetting(new ComponentName(
                    getPackageName(), "com.pdg3android.xgowther2102.LauncherIconStory"));
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return ConsoleTheme.ICON_STORY;
            }
            int logoState = pm.getComponentEnabledSetting(new ComponentName(
                    getPackageName(), "com.pdg3android.xgowther2102.LauncherIconLogo"));
            if (logoState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    || logoState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
                return ConsoleTheme.ICON_LOGO;
            }
        } catch (Throwable ignored) {}
        return mPrefs != null
                ? mPrefs.getString(ConsoleTheme.PREF_APP_ICON, ConsoleTheme.ICON_LOGO)
                : ConsoleTheme.ICON_LOGO;
    }

    private void applyAppIconAndRestart(String iconId) {
        if (iconId == null || iconId.equals(getActiveAppIconId())) return;
        boolean es = isSpanishUi();
        if (mPrefs != null) {
            mPrefs.edit().putString(ConsoleTheme.PREF_APP_ICON, iconId).commit();
        }
        PackageManager pm;
        ComponentName target;
        ComponentName other;
        try {
            pm = getPackageManager();
            String pkg = getPackageName();
            ComponentName logoAlias = new ComponentName(
                    pkg, "com.pdg3android.xgowther2102.LauncherIconLogo");
            ComponentName storyAlias = new ComponentName(
                    pkg, "com.pdg3android.xgowther2102.LauncherIconStory");
            target = ConsoleTheme.ICON_STORY.equals(iconId) ? storyAlias : logoAlias;
            other = ConsoleTheme.ICON_STORY.equals(iconId) ? logoAlias : storyAlias;

            pm.setComponentEnabledSetting(target,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        } catch (Throwable t) {
            Toast.makeText(this,
                    (es ? "No se pudo cambiar el icono: " : "Could not switch app icon: ") + t.getMessage(),
                    Toast.LENGTH_LONG).show();
            return;
        }

        Toast.makeText(this,
                es ? "Aplicando icono y reiniciando launcher..." : "Applying icon and restarting launcher...",
                Toast.LENGTH_SHORT).show();
        mKeepBgmOnRecreate = true;
        Intent restart = Intent.makeMainActivity(target);
        restart.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        startActivity(restart);
        finishAndRemoveTask();
        overridePendingTransition(0, 0);

        try {
            pm.setComponentEnabledSetting(other,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        } catch (Throwable ignored) {}
    }

    private void buildSystemAndThemeCategory() {
        boolean es = isSpanishUi();
        addSectionHeader(es ? "Sistema, Tema y Sonido" : "System, Theme & Audio",
                es ? "Idioma, paleta visual de la interfaz, sonidos y caché." : "Language, UI color palette, sound effects, and cache.");

        addChoiceRow(es ? "Paleta Visual" : "UI Palette",
                es ? "Cambia el tema de color del launcher y menús internos." : "Switch launcher and in-game menu color theme.",
                new String[] {
                    es ? "Carmesí Zero" : "Zero Crimson",
                    es ? "Libro de Ramas" : "Sepia Tome",
                    es ? "Monocromo" : "Monochrome"
                },
                new String[] { ConsoleTheme.PALETTE_CRIMSON, ConsoleTheme.PALETTE_SEPIA, ConsoleTheme.PALETTE_MONO },
                ConsoleTheme.getSavedPaletteId(this),
                val -> {
                    if (!val.equals(ConsoleTheme.getSavedPaletteId(this))) {
                        ConsoleTheme.setSavedPaletteId(this, val);
                        recreateKeepingBgm();
                    }
                });

        addChoiceRow(es ? "Tipograf\u00EDa del Launcher" : "Launcher Font",
                es ? "Fuerza la fuente cl\u00E1sica del launcher o elige un estilo alternativo (ignora fuentes personalizadas del sistema salvo en modo Sistema)."
                   : "Force the classic launcher typeface or pick an alternate style (bypasses system font overlays unless System is selected).",
                new String[] {
                    "Drakengard Serif",
                    es ? "Mixta (Serif + Sans)" : "Mixed (Serif + Sans)",
                    es ? "Moderna (Roboto)" : "Modern (Roboto)",
                    es ? "Sistema" : "System"
                },
                new String[] {
                    ConsoleTheme.FONT_SERIF,
                    ConsoleTheme.FONT_MIXED,
                    ConsoleTheme.FONT_SANS,
                    ConsoleTheme.FONT_SYSTEM
                },
                ConsoleTheme.getSavedFontStyle(this),
                val -> {
                    if (!val.equals(ConsoleTheme.getSavedFontStyle(this))) {
                        ConsoleTheme.setSavedFontStyle(this, val);
                        recreateKeepingBgm();
                    }
                });

        addChoiceRow(es ? "Icono de la App" : "App Icon",
                es ? "Elige el icono de PDG3Android en tu pantalla de inicio. Al cambiarlo, el launcher se reinicia para aplicarlo."
                   : "Choose the PDG3Android home screen icon. Switching restarts the launcher to apply it.",
                new String[] {
                    "Logo PDG3Android",
                    "Zero y Mikhail"
                },
                new String[] { ConsoleTheme.ICON_LOGO, ConsoleTheme.ICON_STORY },
                getActiveAppIconId(),
                this::applyAppIconAndRestart);

        addSwitchRow(es ? "Sonidos de Interfaz" : "UI Sound Effects",
                es ? "Tonos cortos de interfaz al mover pestañas, mosaicos o alternar ajustes."
                   : "Short UI feedback tones when navigating tabs, tiles, or toggles.",
                UiSfxPlayer.isEnabled(this),
                on -> {
                    UiSfxPlayer.setEnabled(this, on);
                    if (on) UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                });

        addChoiceRow(es ? "Música del Menú" : "Menu Music",
                es ? "Pista coral oscura original en loop continuo, con entrada/salida suave o apagada."
                   : "Original dark choral launcher track: seamless loop, breathing fade in/out, or off.",
                new String[] {
                    es ? "Loop continuo" : "Seamless Loop",
                    es ? "Fade in/out" : "Fade In/Out",
                    es ? "Desactivada" : "Off"
                },
                new String[] {
                    ConsoleTheme.BGM_MODE_LOOP,
                    ConsoleTheme.BGM_MODE_FADE,
                    ConsoleTheme.BGM_MODE_OFF
                },
                MenuBgmPlayer.getMode(this),
                val -> MenuBgmPlayer.setMode(this, val));

        int curBgmVol = MenuBgmPlayer.getVolumePercent(this);
        LinearLayout bgmVolCard = makeRowCard();
        TextView bgmVolLbl = new TextView(this);
        bgmVolLbl.setText(es
                ? ("Volumen de Música: " + curBgmVol + "%")
                : ("Menu Music Volume: " + curBgmVol + "%"));
        bgmVolLbl.setTextColor(COL_TEXT);
        bgmVolLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        bgmVolLbl.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        bgmVolCard.addView(bgmVolLbl);

        SeekBar bgmVolBar = new SeekBar(this);
        bgmVolBar.setMax(100);
        bgmVolBar.setProgress(curBgmVol);
        styleMaterialSeekBar(bgmVolBar);
        bgmVolBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                int v = Math.max(0, Math.min(100, p));
                bgmVolLbl.setText(es
                        ? ("Volumen de Música: " + v + "%")
                        : ("Menu Music Volume: " + v + "%"));
                if (u) MenuBgmPlayer.setVolumePercent(LauncherActivity.this, v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                MenuBgmPlayer.setVolumePercent(LauncherActivity.this, s.getProgress());
            }
        });
        bgmVolCard.addView(bgmVolBar);
        mContentContainer.addView(bgmVolCard);

        LinearLayout testSfxCard = makeRowCard();
        testSfxCard.setOrientation(LinearLayout.HORIZONTAL);
        testSfxCard.setGravity(Gravity.CENTER_VERTICAL);
        TextView tsLbl = new TextView(this);
        tsLbl.setText(es ? "Prueba rápida de audio de interfaz (canal Multimedia/Juego)"
                         : "Quick UI audio check (Media/Game audio stream)");
        tsLbl.setTextColor(COL_MUTED);
        tsLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        testSfxCard.addView(tsLbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView btnTestSfx = makeActionButton(es ? "Probar sonido" : "Test Sound");
        btnTestSfx.setOnClickListener(v -> UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE));
        testSfxCard.addView(btnTestSfx);
        mContentContainer.addView(testSfxCard);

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
                        recreateKeepingBgm();
                    }
                });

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
        btnClear.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            clearAllShaderCaches();
        });
        cacheCard.addView(btnClear);
        mContentContainer.addView(cacheCard);

        LinearLayout quickCard = makeRowCard();
        quickCard.setOrientation(LinearLayout.HORIZONTAL);
        quickCard.setGravity(Gravity.CENTER_VERTICAL);
        TextView qLbl = new TextView(this);
        qLbl.setText(es ? "Revisar novedades y ajustes rápidos de esta versión"
                        : "Revisit what's new & quick setup for this version");
        qLbl.setTextColor(COL_MUTED);
        qLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        quickCard.addView(qLbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView btnQuick = makeActionButton(es ? "Ajustes rápidos" : "Quick Setup");
        btnQuick.setOnClickListener(v -> showQuickNewVersionOverlay(true));
        quickCard.addView(btnQuick);
        mContentContainer.addView(quickCard);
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
        btnAddMod.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openFilePicker(REQ_PICK_MOD);
        });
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

        final boolean es = isSpanishUi();
        LinearLayout bar = makeRowCard();
        bar.setOrientation(LinearLayout.VERTICAL);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView sumTv = new TextView(this);
        sumTv.setText(s.activeModsCount + " / " + s.mods.size() + (es ? " activos" : " active"));
        sumTv.setTextColor(s.activeModsCount > 0 ? COL_OK : COL_MUTED);
        sumTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sumTv.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        topRow.addView(sumTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnEnableAll = makeActionButton(es ? "Activar todos" : "Enable All");
        btnEnableAll.setPadding(dp(10), dp(5), dp(10), dp(5));
        ((LinearLayout.LayoutParams) btnEnableAll.getLayoutParams()).rightMargin = dp(6);
        btnEnableAll.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_ON);
            for (ModEntry m : s.mods) setModEnabled(m.file, true);
            syncSpanishMenuLanguage();
            refreshStatusChips();
            selectTabInternal(TAB_FILES, false);
        });
        topRow.addView(btnEnableAll);

        TextView btnDisableAll = makeActionButton(es ? "Desactivar todos" : "Disable All");
        btnDisableAll.setPadding(dp(10), dp(5), dp(10), dp(5));
        btnDisableAll.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_OFF);
            for (ModEntry m : s.mods) setModEnabled(m.file, false);
            syncSpanishMenuLanguage();
            refreshStatusChips();
            selectTabInternal(TAB_FILES, false);
        });
        topRow.addView(btnDisableAll);
        bar.addView(topRow);

        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams frlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        frlp.topMargin = dp(8);
        String[] fLbls = {
            es ? "Todos" : "All",
            es ? "Activos" : "Active",
            es ? "Inactivos" : "Inactive",
            es ? "Español" : "Spanish"
        };
        for (int i = 0; i < fLbls.length; i++) {
            final int fi = i;
            TextView fp = new TextView(this);
            configureTogglePill(fp, fLbls[i], mModFilter == fi);
            fp.setPadding(dp(10), dp(5), dp(10), dp(5));
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            flp.rightMargin = dp(6);
            fp.setOnClickListener(v -> {
                if (mModFilter != fi) {
                    mModFilter = fi;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    selectTabInternal(TAB_FILES, false);
                }
            });
            filterRow.addView(fp, flp);
        }
        bar.addView(filterRow, frlp);
        mContentContainer.addView(bar);

        int shownMods = 0;
        for (ModEntry m : s.mods) {
            if (mModFilter == 1 && !m.enabled) continue;
            if (mModFilter == 2 && m.enabled) continue;
            if (mModFilter == 3 && !m.isSpanish) continue;
            mContentContainer.addView(makeModCard(m));
            shownMods++;
        }
        if (shownMods == 0) {
            LinearLayout empty = makeRowCard();
            TextView tv = new TextView(this);
            tv.setText(es ? "Ningún mod coincide con el filtro." : "No mods match the current filter.");
            tv.setTextColor(COL_MUTED);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            empty.addView(tv);
            mContentContainer.addView(empty);
        }
    }

    private LinearLayout makeModCard(final ModEntry m) {
        LinearLayout card = makeRowCard();
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);

        final boolean es = isSpanishUi();
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        LinearLayout tagRow = new LinearLayout(this);
        tagRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trlp.bottomMargin = dp(4);

        TextView kindTag = makeSharpTag(m.isSpanish ? (es ? "ESPAÑOL" : "SPANISH") : "MOD", m.isSpanish);
        kindTag.setPadding(dp(6), dp(2), dp(6), dp(2));
        kindTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        LinearLayout.LayoutParams ktlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ktlp.rightMargin = dp(5);
        tagRow.addView(kindTag, ktlp);

        final TextView stateTag = makeSharpTag(
                m.enabled ? (es ? "ACTIVO" : "ACTIVE") : (es ? "INACTIVO" : "INACTIVE"),
                false);
        stateTag.setPadding(dp(6), dp(2), dp(6), dp(2));
        stateTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        stateTag.setTextColor(m.enabled ? COL_OK : COL_MUTED);
        tagRow.addView(stateTag);
        left.addView(tagRow, trlp);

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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_OFF);
            m.enabled = false;
            setModEnabled(m.file, false);
            stylePill(bOff, true);
            stylePill(bOn, false);
            stateTag.setText(es ? "INACTIVO" : "INACTIVE");
            stateTag.setTextColor(COL_MUTED);
            refreshStatusChips();
        });
        bOn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_ON);
            m.enabled = true;
            setModEnabled(m.file, true);
            stylePill(bOff, false);
            stylePill(bOn, true);
            stateTag.setText(es ? "ACTIVO" : "ACTIVE");
            stateTag.setTextColor(COL_OK);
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
        bDel.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
            confirmDeleteMod(m);
        });
        actions.addView(bDel);

        card.addView(actions);
        return card;
    }

    private void confirmDeleteMod(final ModEntry m) {
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(R.string.mods_del_title)
                .setMessage(getString(R.string.mods_del_msg, m.file.getName()))
                .setPositiveButton(R.string.btn_delete, (d, w) -> {
                    File flag = new File(mBaseDir, "cache/mods_off/" + m.file.getName() + ".off");
                    if (flag.exists()) flag.delete();
                    if (m.file.delete()) {
                        syncSpanishMenuLanguage();
                        refreshStatusChips();
                        mFilesSubTab = 1;
                        selectTabInternal(TAB_FILES, false);
                        Toast.makeText(this, getString(R.string.mods_del_ok), Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, getString(R.string.mods_del_fail, m.file.getName()), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .create();
        wireDialogGamepadFocus(dlg);
        dlg.show();
    }

    private String dlcCategoryBadge(String contentId, boolean es) {
        String u = contentId != null ? contentId.toUpperCase(Locale.ROOT) : "";
        if (u.contains("JAPANESEVOICE")) return es ? "VOZ" : "VOICE";
        if (u.contains("SCENARIO")) return es ? "HISTORIA" : "STORY";
        if (u.contains("SONG")) return es ? "MÚSICA" : "BGM";
        if (u.contains("WEAPONCLOTHE")) return es ? "TRAJE" : "GARB";
        return "DLC";
    }

    private boolean toggleDlcEnabled(DlcEntry d) {
        if (d == null || d.file == null || !d.file.exists()) return false;
        if (SaveBackupHelper.isGameProcessRunning(this)) {
            Toast.makeText(this, getString(R.string.saves_import_running), Toast.LENGTH_SHORT).show();
            return false;
        }
        String name = d.file.getName();
        File target;
        boolean nextEnabled;
        if (d.enabled) {
            target = new File(d.file.getParentFile(), name + ".disabled");
            nextEnabled = false;
        } else {
            String stripped = name.toLowerCase(Locale.ROOT).endsWith(".disabled")
                    ? name.substring(0, name.length() - ".disabled".length())
                    : name;
            target = new File(d.file.getParentFile(), stripped);
            nextEnabled = true;
        }
        if (target.exists() && !target.equals(d.file)) {
            target.delete();
        }
        if (d.file.renameTo(target)) {
            d.file = target;
            d.enabled = nextEnabled;
            refreshStatusChips();
            return true;
        }
        return false;
    }

    private LinearLayout makeDlcGridTile(final DlcEntry d, final Runnable onRefreshGrid) {
        final boolean es = isSpanishUi();
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(10), dp(9), dp(10), dp(9));
        tile.setBackground(ConsoleTheme.sharpRect(
                d.enabled ? 0xCC161620 : 0x80101016,
                d.enabled ? mTheme.borderStrong : COL_BORDER,
                dp(1), 0));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        String badge = dlcCategoryBadge(d.id, es);
        TextView catTag = makeSharpTag(badge, "VOZ".equals(badge) || "VOICE".equals(badge));
        catTag.setPadding(dp(6), dp(2), dp(6), dp(2));
        catTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        top.addView(catTag);

        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView stateTag = new TextView(this);
        stateTag.setText(d.enabled ? (es ? "ACTIVO" : "ACTIVE") : (es ? "INACTIVO" : "DISABLED"));
        stateTag.setTextColor(d.enabled ? COL_OK : COL_MUTED);
        stateTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        stateTag.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        top.addView(stateTag);
        tile.addView(top);

        TextView t = new TextView(this);
        t.setText(d.name);
        t.setTextColor(d.enabled ? COL_TEXT : COL_MUTED);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        t.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(0, dp(6), 0, dp(2));
        tile.addView(t);

        String cleanName = d.file.getName();
        if (cleanName.toLowerCase(Locale.ROOT).endsWith(".disabled")) {
            cleanName = cleanName.substring(0, cleanName.length() - ".disabled".length());
        }
        TextView sub = new TextView(this);
        sub.setText((d.id != null && !d.id.isEmpty() ? d.id + " · " : "") + formatBytes(d.file.length()));
        sub.setTextColor(COL_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        tile.addView(sub);

        TextView fnTv = new TextView(this);
        fnTv.setText(cleanName);
        fnTv.setTextColor(COL_MUTED);
        fnTv.setAlpha(0.75f);
        fnTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        fnTv.setSingleLine(true);
        fnTv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        fnTv.setPadding(0, dp(1), 0, dp(8));
        tile.addView(fnTv);

        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        acts.setGravity(Gravity.CENTER_VERTICAL);

        TextView bToggle = d.enabled
                ? makeActionButton(es ? "Desactivar" : "Disable")
                : makeAccentButton(es ? "Activar" : "Enable");
        bToggle.setPadding(dp(10), dp(5), dp(10), dp(5));
        bToggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        bToggle.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            if (toggleDlcEnabled(d) && onRefreshGrid != null) {
                onRefreshGrid.run();
            }
        });
        acts.addView(bToggle);

        acts.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView bDel = new TextView(this);
        bDel.setText(R.string.btn_delete);
        bDel.setTextColor(Color.rgb(255, 138, 128));
        bDel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        bDel.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        bDel.setPadding(dp(8), dp(5), dp(8), dp(5));
        bDel.setBackground(makeRounded(Color.argb(120, 75, 25, 30), dp(6), Color.argb(110, 229, 57, 65)));
        bDel.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
            confirmDeleteDlc(d);
        });
        acts.addView(bDel);
        tile.addView(acts);
        return tile;
    }

    private LinearLayout makeDlcCard(final DlcEntry d) {
        final boolean es = isSpanishUi();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(7), dp(8), dp(7));
        row.setBackground(ConsoleTheme.sharpRect(0xAA161620, COL_BORDER, dp(1), 0));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(5);
        row.setLayoutParams(rlp);

        TextView catTag = makeSharpTag(dlcCategoryBadge(d.id, es), "VOZ".equals(dlcCategoryBadge(d.id, es)) || "VOICE".equals(dlcCategoryBadge(d.id, es)));
        catTag.setPadding(dp(6), dp(3), dp(6), dp(3));
        catTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        LinearLayout.LayoutParams ctlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ctlp.rightMargin = dp(8);
        row.addView(catTag, ctlp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(d.name);
        t.setTextColor(COL_TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        t.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        col.addView(t);

        TextView sub = new TextView(this);
        sub.setText((d.id != null && !d.id.isEmpty() ? d.id + "  ·  " : "")
                + formatBytes(d.file.length()) + "  ·  " + d.file.getName());
        sub.setTextColor(COL_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        col.addView(sub);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = dp(8);
        row.addView(col, clp);

        TextView bDel = new TextView(this);
        bDel.setText(R.string.btn_delete);
        bDel.setTextColor(Color.rgb(255, 138, 128));
        bDel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        bDel.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        bDel.setPadding(dp(9), dp(5), dp(9), dp(5));
        bDel.setBackground(makeRounded(Color.argb(120, 75, 25, 30), dp(6), Color.argb(110, 229, 57, 65)));
        bDel.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
            confirmDeleteDlc(d);
        });
        row.addView(bDel);
        return row;
    }

    private void confirmDeleteDlc(final DlcEntry d) {
        final boolean es = isSpanishUi();
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(es ? "Eliminar DLC" : "Delete DLC")
                .setMessage(es
                        ? "¿Eliminar " + d.name + " (" + d.file.getName() + ")?"
                        : "Delete " + d.name + " (" + d.file.getName() + ")?")
                .setPositiveButton(R.string.btn_delete, (di, w) -> {
                    if (d.file.delete()) {
                        refreshStatusChips();
                        mFilesSubTab = 0;
                        selectTabInternal(TAB_FILES, false);
                        Toast.makeText(this, es ? "DLC eliminado" : "DLC deleted", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, es ? "No se pudo eliminar" : "Failed to delete", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .create();
        wireDialogGamepadFocus(dlg);
        dlg.show();
    }

    private static class VerifyRow {
        final int state; // 0=ok, 1=warn, 2=err
        final String title;
        final String detail;
        VerifyRow(int state, String title, String detail) {
            this.state = state; this.title = title; this.detail = detail;
        }
    }

    private void runQuickFileVerifyDialog() {
        final boolean es = isSpanishUi();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, mTheme.borderStrong, dp(1), 0));

        box.addView(ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                es ? "VERIFICADOR DE ARCHIVOS" : "QUICK FILE VERIFIER",
                "/sdcard/Drakengard3/"));

        final TextView banner = new TextView(this);
        banner.setText(es ? "Comprobando cabeceras ISO, PKG, ELF, DLCs y mods..." : "Checking ISO, PKG, ELF, DLC and mod headers...");
        banner.setTextColor(COL_TEXT);
        banner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        banner.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        banner.setPadding(dp(14), dp(9), dp(14), dp(9));
        banner.setBackgroundColor(mTheme.rowBg);
        box.addView(banner);

        final ProgressBar prog = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        prog.setIndeterminate(true);
        box.addView(prog, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)));

        ScrollView sv = new ScrollView(this);
        final LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(14), dp(10), dp(14), dp(10));
        sv.addView(listBox, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        int listH = Math.max(dp(160), Math.min(dp(340),
                Math.round(getResources().getDisplayMetrics().heightPixels * 0.48f)));
        box.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, listH));

        box.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END);
        btns.setPadding(dp(14), dp(9), dp(14), dp(9));
        btns.setBackgroundColor(mTheme.panel);
        TextView btnClose = makeAccentButton(getString(R.string.btn_close));
        btns.addView(btnClose);
        box.addView(btns);

        final AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        btnClose.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            dlg.dismiss();
        });
        applyLauncherFont(box);
        wireDialogGamepadFocus(dlg);
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            dlg.getWindow().setLayout(Math.min(dp(580), (int) (dm.widthPixels * 0.90f)),
                    LinearLayout.LayoutParams.WRAP_CONTENT);
        }

        mBgExec.execute(() -> {
            final List<VerifyRow> rows = new ArrayList<>();
            int okCnt = 0, warnCnt = 0, errCnt = 0;
            ArchiveScan s = scanArchives();
            mCachedScan = s;

            // 1. ISO check
            if (s.isoFile == null) {
                if (s.hasLegacyUnpacked) {
                    rows.add(new VerifyRow(0, es ? "Juego Base (extraído)" : "Base Game (unpacked)",
                            es ? "Carpeta extraída detectada." : "Unpacked folder detected."));
                    okCnt++;
                } else {
                    rows.add(new VerifyRow(2, es ? "ISO Base (BLUS31197)" : "Base ISO (BLUS31197)",
                            es ? "No encontrada en /sdcard/Drakengard3/" : "Not found in /sdcard/Drakengard3/"));
                    errCnt++;
                }
            } else {
                long sz = s.isoFile.length();
                boolean pvdOk = false;
                boolean ps3Hdr = false;
                boolean hasBlusId = false;
                String detectedId = "";
                try (RandomAccessFile raf = new RandomAccessFile(s.isoFile, "r")) {
                    if (sz > 0x8050L) {
                        byte[] pvd = new byte[0x50];
                        raf.seek(0x8000L);
                        if (raf.read(pvd) == pvd.length) {
                            pvdOk = (pvd[1] == 'C' && pvd[2] == 'D' && pvd[3] == '0' && pvd[4] == '0' && pvd[5] == '1');
                        }
                    }
                    if (sz > 0x840L) {
                        byte[] ps3 = new byte[0x40];
                        raf.seek(0x800L);
                        if (raf.read(ps3) == ps3.length) {
                            String txt = new String(ps3, StandardCharsets.US_ASCII);
                            ps3Hdr = txt.contains("PlayStation3");
                            hasBlusId = txt.contains("BLUS-31197") || txt.contains("BLUS31197");
                            String upperTxt = txt.toUpperCase(Locale.ROOT);
                            for (String prefix : new String[]{"BLUS", "BLES", "BLJM", "BCUS", "BCES", "NPUB", "NPEB"}) {
                                int idx = upperTxt.indexOf(prefix);
                                if (idx >= 0) {
                                    int end = Math.min(upperTxt.length(), idx + 10);
                                    detectedId = upperTxt.substring(idx, end).replaceAll("[^A-Z0-9-]", "");
                                    break;
                                }
                            }
                        }
                    }
                } catch (Exception ignored) {}
                if (!pvdOk) {
                    rows.add(new VerifyRow(2, s.isoFile.getName(),
                            es ? "Cabecera ISO-9660 (CD001) inv\u00E1lida o archivo corrupto." : "Invalid ISO-9660 (CD001) header or corrupted file."));
                    errCnt++;
                } else if (sz < 10L * 1024L * 1024L * 1024L) {
                    rows.add(new VerifyRow(1, s.isoFile.getName(),
                            (es ? "ISO v\u00E1lida pero no original / incompleta (< 10 GB, " : "Valid ISO header but non-original / truncated (< 10 GB, ")
                                    + formatBytes(sz) + (es ? "). La copia original BLUS31197 (US) es m\u00E1s compatible." : "). Original BLUS31197 (US) dump is more compatible.")));
                    warnCnt++;
                } else if (ps3Hdr && hasBlusId) {
                    rows.add(new VerifyRow(0, s.isoFile.getName(),
                            (es ? "Original (BLUS31197 US) · ISO-9660 · PlayStation3 · " : "Original (BLUS31197 US) · ISO-9660 · PlayStation3 · ")
                                    + formatBytes(sz)));
                    okCnt++;
                } else {
                    String idHint = detectedId.isEmpty() ? "" : (" [" + detectedId + "]");
                    rows.add(new VerifyRow(1, s.isoFile.getName(),
                            (es ? ("No original / modificada" + idHint + " · " + formatBytes(sz)
                                    + ". Se recomienda la copia original BLUS31197 (US), es m\u00E1s compatible.")
                                : ("Non-original / modified" + idHint + " · " + formatBytes(sz)
                                    + ". Original BLUS31197 (US) dump is recommended for best compatibility."))));
                    warnCnt++;
                }
            }

            // 2. Update 1.01 PKG
            if (s.updatePkg != null) {
                PkgMeta pm = readPkgMeta(s.updatePkg);
                long sz = s.updatePkg.length();
                if (!pm.valid || sz < 5L * 1024L * 1024L) {
                    rows.add(new VerifyRow(2, s.updatePkg.getName(),
                            es ? "PKG inv\u00E1lido o incompleto (" + formatBytes(sz) + ")." : "Invalid or incomplete PKG (" + formatBytes(sz) + ")."));
                    errCnt++;
                } else if (pm.debug || !pm.contentId.toUpperCase(Locale.ROOT).contains("BLUS31197")) {
                    rows.add(new VerifyRow(1, s.updatePkg.getName(),
                            (es ? ("No original (debug o ID distinto: " + pm.contentId + "). El update original BLUS31197 es m\u00E1s compatible.")
                                : ("Non-original (debug or non-BLUS31197 ID: " + pm.contentId + "). Original retail BLUS31197 update is more compatible."))));
                    warnCnt++;
                } else {
                    rows.add(new VerifyRow(0, "Update 1.01 PKG",
                            (es ? "Original · " : "Original · ") + pm.contentId + " · " + formatBytes(sz)));
                    okCnt++;
                }
            } else if (s.hasCachedEboot) {
                rows.add(new VerifyRow(0, "Update 1.01 PKG",
                        es ? "No requerido (EBOOT_101.ELF ya está en caché)." : "Not required (EBOOT_101.ELF already cached)."));
                okCnt++;
            } else {
                rows.add(new VerifyRow(2, "Update 1.01 PKG",
                        es ? "Falta el paquete de actualización 1.01." : "Missing 1.01 update PKG."));
                errCnt++;
            }

            // 3. Cached EBOOT_101.ELF
            File eboot = new File(mBaseDir, "cache/EBOOT_101.ELF");
            if (eboot.isFile()) {
                boolean elfOk = false;
                try (RandomAccessFile raf = new RandomAccessFile(eboot, "r")) {
                    byte[] h = new byte[6];
                    if (raf.read(h) == 6) {
                        elfOk = (h[0] == 0x7F && h[1] == 'E' && h[2] == 'L' && h[3] == 'F' && h[4] == 2 && h[5] == 2);
                    }
                } catch (Exception ignored) {}
                if (elfOk && eboot.length() >= 1024L * 1024L) {
                    rows.add(new VerifyRow(0, "EBOOT_101.ELF", "ELF64 Big-Endian OK · " + formatBytes(eboot.length())));
                    okCnt++;
                } else {
                    rows.add(new VerifyRow(2, "EBOOT_101.ELF",
                            es ? "ELF corrupto o truncado; borra cache/EBOOT_101.ELF." : "Corrupt or truncated ELF; delete cache/EBOOT_101.ELF."));
                    errCnt++;
                }
            } else if (s.updatePkg != null) {
                rows.add(new VerifyRow(0, "EBOOT_101.ELF",
                        es ? "Se extraerá del PKG en el primer inicio." : "Will be extracted from PKG on first launch."));
                okCnt++;
            } else {
                rows.add(new VerifyRow(2, "EBOOT_101.ELF",
                        es ? "No existe ni hay PKG 1.01 para extraerlo." : "Missing and no 1.01 PKG available."));
                errCnt++;
            }

            // 4. DLCs check
            Set<String> seenDlcIds = new HashSet<>();
            int badDlcs = 0, dupDlcs = 0;
            for (DlcEntry d : s.dlcs) {
                PkgMeta pm = readPkgMeta(d.file);
                if (!pm.valid || d.file.length() <= 0L) badDlcs++;
                if (d.id != null && !d.id.isEmpty() && !seenDlcIds.add(d.id)) dupDlcs++;
            }
            if (badDlcs > 0) {
                rows.add(new VerifyRow(2, "DLCs (" + s.dlcs.size() + ")",
                        es ? (badDlcs + " DLC(s) con cabecera PKG inválida.") : (badDlcs + " DLC(s) with invalid PKG header.")));
                errCnt++;
            } else if (dupDlcs > 0) {
                rows.add(new VerifyRow(1, "DLCs (" + s.dlcs.size() + ")",
                        es ? (dupDlcs + " DLC(s) duplicados detectados.") : (dupDlcs + " duplicate DLC(s) detected.")));
                warnCnt++;
            } else {
                rows.add(new VerifyRow(0, "DLCs (" + s.dlcs.size() + ")",
                        s.dlcs.isEmpty() ? (es ? "Sin DLCs opcionales instalados." : "No optional DLCs installed.")
                                         : (es ? "Todas las cabeceras PKG son válidas." : "All DLC PKG headers valid.")));
                okCnt++;
            }

            // 5. Mods & misplaced check
            int emptyMods = 0;
            for (ModEntry m : s.mods) {
                if (!m.file.isFile() || m.file.length() <= 0L) emptyMods++;
            }
            if (emptyMods > 0) {
                rows.add(new VerifyRow(2, "Mods (" + s.mods.size() + ")",
                        es ? (emptyMods + " archivo(s) de mod vacío o inaccesible.") : (emptyMods + " empty or unreadable mod file(s).")));
                errCnt++;
            } else if (!s.misplacedNotes.isEmpty()) {
                rows.add(new VerifyRow(1, "Mods (" + s.mods.size() + ")",
                        es ? (s.misplacedNotes.size() + " archivo(s) fuera de su carpeta.") : (s.misplacedNotes.size() + " misplaced file(s) detected.")));
                warnCnt++;
            } else {
                rows.add(new VerifyRow(0, "Mods (" + s.mods.size() + ")",
                        s.activeModsCount + "/" + s.mods.size() + (es ? " activos · sin errores." : " active · no errors.")));
                okCnt++;
            }

            // 6. Free storage check
            long freeBytes = mBaseDir.getUsableSpace();
            if (freeBytes > 0L && freeBytes < 1500L * 1024L * 1024L) {
                rows.add(new VerifyRow(1, es ? "Espacio libre" : "Free Storage",
                        formatBytes(freeBytes) + (es ? " (se recomiendan ≥ 1.5 GB libres para cachés)." : " (≥ 1.5 GB recommended for caches).")));
                warnCnt++;
            } else {
                rows.add(new VerifyRow(0, es ? "Espacio libre" : "Free Storage", formatBytes(freeBytes) + " OK"));
                okCnt++;
            }

            final int fOk = okCnt, fWarn = warnCnt, fErr = errCnt;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !dlg.isShowing()) return;
                prog.setVisibility(View.GONE);
                if (fErr > 0) {
                    banner.setText((es ? "✗ " : "✗ ") + fErr + (es ? " error(es), " : " error(s), ")
                            + fWarn + (es ? " aviso(s), " : " warning(s), ") + fOk + " OK");
                    banner.setTextColor(COL_ACCENT2);
                } else if (fWarn > 0) {
                    banner.setText("⚠ " + fWarn + (es ? " aviso(s) · " : " warning(s) · ") + fOk + " OK");
                    banner.setTextColor(COL_WARN);
                } else {
                    banner.setText("✓ " + fOk + "/" + rows.size() + (es ? " comprobaciones OK — todo listo" : " checks OK — ready to play"));
                    banner.setTextColor(COL_OK);
                }
                for (VerifyRow r : rows) {
                    LinearLayout row = new LinearLayout(LauncherActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, dp(5), 0, dp(5));

                    TextView ic = new TextView(LauncherActivity.this);
                    ic.setText(r.state == 0 ? "✓" : (r.state == 1 ? "⚠" : "✗"));
                    ic.setTextColor(r.state == 0 ? COL_OK : (r.state == 1 ? COL_WARN : COL_ACCENT2));
                    ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    ic.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
                    row.addView(ic, new LinearLayout.LayoutParams(dp(22), LinearLayout.LayoutParams.WRAP_CONTENT));

                    LinearLayout col = new LinearLayout(LauncherActivity.this);
                    col.setOrientation(LinearLayout.VERTICAL);
                    TextView tt = new TextView(LauncherActivity.this);
                    tt.setText(r.title);
                    tt.setTextColor(COL_TEXT);
                    tt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                    tt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
                    col.addView(tt);

                    TextView dd = new TextView(LauncherActivity.this);
                    dd.setText(r.detail);
                    dd.setTextColor(COL_MUTED);
                    dd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                    col.addView(dd);

                    row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    listBox.addView(row);
                    listBox.addView(ConsoleTheme.hairline(LauncherActivity.this, COL_BORDER),
                            new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
                }
                applyLauncherFont(listBox);
                applyGamepadFocusTree(box);
            });
        });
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
        TextView btnVerify = makeAccentButton(isSpanishUi() ? "Verificar archivos" : "Verify Files");
        ((LinearLayout.LayoutParams) btnVerify.getLayoutParams()).rightMargin = dp(8);
        btnVerify.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            runQuickFileVerifyDialog();
        });
        guideCard.addView(btnVerify);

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

        // 2-column balanced landscape layout (Left: Game + Logs + Dirs | Right: Saves + Trophies)
        // Bottom full-width section: Official DLCs grid ("por cuadros") with live in-place filter & toggle
        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        cols.setBaselineAligned(false);
        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lColLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lColLp.rightMargin = dp(10);
        LinearLayout.LayoutParams rColLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);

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
        btnAddBase.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openFilePicker(REQ_PICK_BASE);
        });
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

        leftCol.addView(reqCard);

        // 2. Local folders & crash logs on LEFT column
        LinearLayout dirsCard = makeRowCard();
        addInfoLine(dirsCard, getString(R.string.files_dir_main), mBaseDir.getAbsolutePath());
        addInfoLine(dirsCard, getString(R.string.files_dir_saves), new File(mBaseDir, "gamedata").getAbsolutePath());
        addInfoLine(dirsCard, getString(R.string.files_dir_cache), new File(mBaseDir, "cache").getAbsolutePath());
        addInfoLine(dirsCard, getString(R.string.files_dir_logs), new File(mBaseDir, "logs").getAbsolutePath());

        // 3. Crash logs & diagnostic export card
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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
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
        leftCol.addView(logCard);
        leftCol.addView(dirsCard);

        // 5. Portable Saves Backup (.zip) card on RIGHT column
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
        btnExportSaves.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openSaveExportPicker();
        });
        saveBtns.addView(btnExportSaves);

        TextView btnImportSaves = makeActionButton(getString(R.string.files_btn_import_saves));
        btnImportSaves.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openSaveImportPicker();
        });
        saveBtns.addView(btnImportSaves);
        savesCard.addView(saveBtns);

        boolean esSv = isSpanishUi();
        LinearLayout quickSaveRow = new LinearLayout(this);
        quickSaveRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams qsrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qsrLp.topMargin = dp(8);

        TextView btnQuickBk = makeAccentButton(esSv ? "Backup r\u00E1pido" : "Quick Backup");
        ((LinearLayout.LayoutParams) btnQuickBk.getLayoutParams()).rightMargin = dp(8);
        btnQuickBk.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            if (!hasStoragePermission()) { requestStoragePermission(); return; }
            mBgExec.execute(() -> {
                File bk = SaveBackupHelper.quickBackup(mBaseDir);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (bk != null) {
                        Toast.makeText(this,
                                esSv ? ("Respaldo guardado: " + bk.getName()) : ("Backup saved: " + bk.getName()),
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, getString(R.string.files_saves_empty), Toast.LENGTH_SHORT).show();
                    }
                });
            });
        });
        quickSaveRow.addView(btnQuickBk);

        TextView btnRestoreBk = makeActionButton(esSv ? "Restaurar backup" : "Restore Backup");
        btnRestoreBk.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            showQuickBackupsDialog();
        });
        quickSaveRow.addView(btnRestoreBk);
        savesCard.addView(quickSaveRow, qsrLp);

        LinearLayout profRow = new LinearLayout(this);
        profRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        prLp.topMargin = dp(8);

        TextView btnExpProf = makeActionButton(esSv ? "Exportar perfil (.ini)" : "Export Profile (.ini)");
        ((LinearLayout.LayoutParams) btnExpProf.getLayoutParams()).rightMargin = dp(8);
        btnExpProf.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openProfileExportPicker();
        });
        profRow.addView(btnExpProf);

        TextView btnImpProf = makeActionButton(esSv ? "Importar perfil (.ini)" : "Import Profile (.ini)");
        btnImpProf.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openProfileImportPicker();
        });
        profRow.addView(btnImpProf);
        savesCard.addView(profRow, prLp);

        rightCol.addView(savesCard);

        // 6. PS3 Trophies Viewer card on RIGHT column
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
        btnTrophies.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            showTrophiesDialog(tp);
        });
        trpCard.addView(btnTrophies);
        rightCol.addView(trpCard);

        cols.addView(leftCol, lColLp);
        cols.addView(rightCol, rColLp);
        mContentContainer.addView(cols);

        // Bottom full-width section: Official DLCs grid ("por cuadros") with in-place filter & toggle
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

        final boolean esDlc = isSpanishUi();
        final TextView ds = new TextView(this);
        ds.setTextColor(s.dlcs.isEmpty() ? COL_MUTED : COL_OK);
        ds.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        ds.setPadding(0, dp(2), 0, dp(6));
        dlcLeft.addView(ds);
        dlcHdr.addView(dlcLeft, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnAddDlc = makeActionButton(getString(R.string.files_btn_add_dlc));
        btnAddDlc.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openFilePicker(REQ_PICK_DLC);
        });
        dlcHdr.addView(btnAddDlc);
        dlcCard.addView(dlcHdr);

        if (s.dlcs.isEmpty()) {
            ds.setText(getString(R.string.files_dlc_desc, 0));
            addInfoLine(dlcCard, getString(R.string.setup_s4_empty_label), getString(R.string.files_dlc_empty));
        } else {
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout filterBar = new LinearLayout(this);
            filterBar.setOrientation(LinearLayout.HORIZONTAL);
            String[] dlcFilterLabels = {
                esDlc ? "Todos" : "All",
                esDlc ? "Historia" : "Story",
                esDlc ? "Voces/BGM" : "Voices/BGM",
                esDlc ? "Trajes/Armas" : "Outfits/Weapons"
            };
            final TextView[] dlcFilterBtns = new TextView[dlcFilterLabels.length];
            final LinearLayout dlcGridBox = new LinearLayout(this);
            dlcGridBox.setOrientation(LinearLayout.VERTICAL);

            final Runnable[] rebuildDlcGridRef = { null };
            rebuildDlcGridRef[0] = () -> {
                int activeCnt = 0;
                for (DlcEntry de : s.dlcs) {
                    if (de.enabled) activeCnt++;
                }
                ds.setText(esDlc
                        ? (activeCnt + "/" + s.dlcs.size() + " DLCs activos en /sdcard/Drakengard3/dlc/")
                        : (activeCnt + "/" + s.dlcs.size() + " active DLCs in /sdcard/Drakengard3/dlc/"));
                ds.setTextColor(activeCnt > 0 ? COL_OK : COL_MUTED);

                dlcGridBox.removeAllViews();
                List<DlcEntry> filtered = new ArrayList<>();
                for (DlcEntry de : s.dlcs) {
                    if (matchesDlcFilter(de, mDlcFilter)) filtered.add(de);
                }
                if (filtered.isEmpty()) {
                    TextView emptyDlc = new TextView(this);
                    emptyDlc.setText(esDlc ? "Ning\u00FAn DLC en esta categor\u00EDa." : "No DLCs in this category.");
                    emptyDlc.setTextColor(COL_MUTED);
                    emptyDlc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                    emptyDlc.setPadding(0, dp(4), 0, dp(2));
                    dlcGridBox.addView(emptyDlc);
                } else {
                    for (int i = 0; i < filtered.size(); i += 2) {
                        LinearLayout gridRow = new LinearLayout(this);
                        gridRow.setOrientation(LinearLayout.HORIZONTAL);
                        gridRow.setBaselineAligned(false);
                        LinearLayout.LayoutParams grLp = new LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                        grLp.bottomMargin = dp(8);

                        LinearLayout leftTile = makeDlcGridTile(filtered.get(i), rebuildDlcGridRef[0]);
                        LinearLayout.LayoutParams ltLp = new LinearLayout.LayoutParams(
                                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                        ltLp.rightMargin = dp(8);
                        gridRow.addView(leftTile, ltLp);

                        if (i + 1 < filtered.size()) {
                            LinearLayout rightTile = makeDlcGridTile(filtered.get(i + 1), rebuildDlcGridRef[0]);
                            gridRow.addView(rightTile, new LinearLayout.LayoutParams(
                                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
                        } else {
                            gridRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
                        }
                        dlcGridBox.addView(gridRow, grLp);
                    }
                }
                applyLauncherFont(dlcGridBox);
                applyGamepadFocusTree(dlcGridBox);
            };

            for (int fi = 0; fi < dlcFilterLabels.length; fi++) {
                final int fIdx = fi;
                TextView fp = new TextView(this);
                configureTogglePill(fp, dlcFilterLabels[fi], mDlcFilter == fi);
                fp.setPadding(dp(9), dp(5), dp(9), dp(5));
                fp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                fp.setSingleLine(true);
                LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (fi < dlcFilterLabels.length - 1) fLp.rightMargin = dp(5);
                fp.setOnClickListener(v -> {
                    if (mDlcFilter != fIdx) {
                        mDlcFilter = fIdx;
                        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                        for (int k = 0; k < dlcFilterBtns.length; k++) {
                            stylePill(dlcFilterBtns[k], k == fIdx);
                        }
                        rebuildDlcGridRef[0].run();
                    }
                });
                filterBar.addView(fp, fLp);
                dlcFilterBtns[fi] = fp;
            }
            hsv.addView(filterBar);
            LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            hsvLp.bottomMargin = dp(8);
            dlcCard.addView(hsv, hsvLp);
            dlcCard.addView(dlcGridBox);
            rebuildDlcGridRef[0].run();
        }
        mContentContainer.addView(dlcCard);
    }

    private boolean matchesDlcFilter(DlcEntry d, int filter) {
        if (filter == 0 || d == null) return true;
        String id = d.id != null ? d.id.toUpperCase(Locale.ROOT) : "";
        String fn = d.file != null ? d.file.getName().toUpperCase(Locale.ROOT) : "";
        String key = id + " " + fn;
        if (filter == 1) return key.contains("ADDSCENARIO") || key.contains("PROLOGUE");
        if (filter == 2) return key.contains("JAPANESEVOICE") || key.contains("ADDSONG") || key.contains("BGM");
        return !key.contains("ADDSCENARIO") && !key.contains("PROLOGUE")
                && !key.contains("JAPANESEVOICE") && !key.contains("ADDSONG") && !key.contains("BGM");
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
        btnPerm.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            requestStoragePermission();
        });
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
        btnInstall.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openDriverZipPicker();
        });
        btnRow.addView(btnInstall);

        TextView btnClear = makeActionButton(getString(R.string.drv_btn_clear_cache));
        btnClear.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            clearAllShaderCaches();
        });
        btnRow.addView(btnClear);

        hwCard.addView(btnRow);
        mContentContainer.addView(hwCard);

        // 1b. Portable Shader Cache Prewarm & Exchange Card
        final boolean es = isSpanishUi();
        File spirvDir = new File(mBaseDir, "cache/spirv");
        File guestPipes = new File(mBaseDir, "cache/guest/guest_pipelines.txt");
        int spirvCount = 0;
        if (spirvDir.isDirectory() && spirvDir.listFiles() != null) {
            for (File f : spirvDir.listFiles()) if (f.isFile()) spirvCount++;
        }
        int pipeCount = 0;
        if (guestPipes.isFile()) {
            try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(guestPipes))) {
                while (br.readLine() != null) pipeCount++;
            } catch (Throwable ignored) {}
        }
        LinearLayout shCard = makeRowCard();
        TextView shTitle = new TextView(this);
        shTitle.setText(es ? "Caché de Shaders (Pre-calentamiento e Intercambio)" : "Shader Cache (Prewarm & Exchange)");
        shTitle.setTextColor(COL_TEXT);
        shTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        shTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        shCard.addView(shTitle);

        TextView shMeta = new TextView(this);
        shMeta.setText(es
                ? ("Pipelines portables: " + pipeCount + "  ·  Módulos SPIR-V: " + spirvCount)
                : ("Portable pipelines: " + pipeCount + "  ·  SPIR-V modules: " + spirvCount));
        shMeta.setTextColor(pipeCount > 0 || spirvCount > 0 ? COL_OK : COL_MUTED);
        shMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        shMeta.setPadding(0, dp(2), 0, dp(8));
        shCard.addView(shMeta);

        LinearLayout shBtns = new LinearLayout(this);
        shBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView btnExpSh = makeActionButton(es ? "Exportar pack (.zip)" : "Export Pack (.zip)");
        ((LinearLayout.LayoutParams) btnExpSh.getLayoutParams()).rightMargin = dp(8);
        btnExpSh.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openShaderExportPicker();
        });
        shBtns.addView(btnExpSh);

        TextView btnImpSh = makeAccentButton(es ? "Importar pack (.zip)" : "Import Pack (.zip)");
        btnImpSh.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openShaderImportPicker();
        });
        shBtns.addView(btnImpSh);
        shCard.addView(shBtns);
        mContentContainer.addView(shCard);

        addSwitchRow(
                es ? "Pre-calentamiento al iniciar" : "Prewarm Shaders on Boot",
                es ? "Recompila en paralelo los pipelines guardados antes de entrar al juego (ideal tras importar o cambiar driver)."
                   : "Precompiles recorded pipelines in parallel at boot (ideal after importing a pack or changing drivers).",
                mIni.getBool("DOD3_SHADER_PREWARM", false),
                on -> mIni.set("DOD3_SHADER_PREWARM", on ? "1" : ""));

        // 2. Adreno Turbo Toggle (Experimental)
        addSwitchRow(getString(R.string.drv_turbo_title), getString(R.string.drv_turbo_desc),
                mPrefs.getBoolean(DriverManager.PREF_ADRENO_TURBO, false),
                on -> mPrefs.edit().putBoolean(DriverManager.PREF_ADRENO_TURBO, on).apply());

        addSwitchRow(getString(R.string.drv_sysmem_title), getString(R.string.drv_sysmem_desc),
                mPrefs.getBoolean(DriverManager.PREF_TURNIP_SYSMEM, false),
                on -> mPrefs.edit().putBoolean(DriverManager.PREF_TURNIP_SYSMEM, on).apply());

        boolean esDrv = isSpanishUi();
        addSwitchRow(
                esDrv ? "Turnip Sin UBWC (Adreno 8xx)" : "Turnip No-UBWC (Adreno 8xx)",
                esDrv ? "Agrega TU_DEBUG=noubwc al driver custom Turnip (útil si ves cuadros o artefactos de textura en Adreno 840)."
                      : "Adds TU_DEBUG=noubwc to custom Turnip drivers (helps fix tile/block artifacts on Adreno 840).",
                mPrefs.getBoolean(DriverManager.PREF_TURNIP_NOUBWC, false),
                on -> mPrefs.edit().putBoolean(DriverManager.PREF_TURNIP_NOUBWC, on).apply());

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
            configureTogglePill(pill, fLabels[i], sel);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            plp.rightMargin = dp(6);
            pill.setOnClickListener(v -> {
                mDriverRepoFilter = fi;
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                refreshSettingsDetailPane(true);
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
        card.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openRepoReleasesDialog(repo);
        });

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
        btnBrowse.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openRepoReleasesDialog(repo);
        });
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
        wireDialogGamepadFocus(dlg);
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
                            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
                            Toast.makeText(this, getString(R.string.drv_game_running_warn), Toast.LENGTH_LONG).show();
                            return;
                        }
                        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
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
                applyGamepadFocusTree(listBox);
                if (mLastInputFromGamepad || !listConnectedControllers().isEmpty()) {
                    listBox.post(() -> focusFirstIn(listBox));
                }
            });
        });
    }

    private void handleDriverImportResult(DriverManager.ImportResult res) {
        if (res != null && res.ok && res.driver != null) {
            mPrefs.edit().putString(DriverManager.PREF_DRIVER_ID, res.driver.id).apply();
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            refreshSettingsDetailPane(true);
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
        card.setBackground(active
                ? ConsoleTheme.topAccentRect(0xDC22141B, COL_ACCENT2, COL_ACCENT2, dp(2), dp(1))
                : ConsoleTheme.sharpRect(COL_CARD, COL_BORDER, dp(1), 0));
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
            btnDel.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
                confirmDeleteDriver(removable);
            });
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
        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
        refreshSettingsDetailPane(true);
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
        AlertDialog confirmDlg = new AlertDialog.Builder(this)
                .setTitle(R.string.drv_delete_title)
                .setMessage(getString(R.string.drv_delete_msg, info.name))
                .setPositiveButton(R.string.drv_btn_delete, (dlg, w) -> {
                    DriverManager.deleteDriver(this, mPrefs, mBaseDir, info.id);
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
                    refreshSettingsDetailPane(true);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        wireDialogGamepadFocus(confirmDlg);
        confirmDlg.show();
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

    private void checkGpuLostNotice() {
        try {
            if (mBaseDir == null) return;
            File nf = new File(mBaseDir, "logs/gpu_lost_notice.txt");
            if (!nf.isFile()) return;
            String why = "";
            try (BufferedReader br = new BufferedReader(new FileReader(nf))) {
                String line = br.readLine();
                if (line != null) why = line.trim();
            } catch (Throwable ignored) {}
            //noinspection ResultOfMethodCallIgnored
            nf.delete();
            boolean es = isSpanishUi();
            String msg = es
                    ? "La GPU se reinici\u00F3 (VK_ERROR_DEVICE_LOST: " + (why.isEmpty() ? "driver" : why)
                      + "). Se guard\u00F3 logs/gpu_hang.txt y el juego cerr\u00F3 de forma segura."
                    : "GPU reset detected (VK_ERROR_DEVICE_LOST: " + (why.isEmpty() ? "driver" : why)
                      + "). Saved logs/gpu_hang.txt and closed safely.";
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {}
    }

    private void checkDriverCrashGuard() {
        String failed = DriverManager.checkAndClearCrashGuard(this, mPrefs);
        if (failed != null && !mDriverGuardDialogShown) {
            mDriverGuardDialogShown = true;
            AlertDialog guardDlg = new AlertDialog.Builder(this)
                    .setTitle(R.string.drv_guard_title)
                    .setMessage(getString(R.string.drv_guard_msg, failed))
                    .setPositiveButton(android.R.string.ok, null)
                    .create();
            wireDialogGamepadFocus(guardDlg);
            guardDlg.show();
            if (mActiveTab == TAB_SETTINGS && mSettingsCategory == 5 && mContentContainer != null) {
                selectTabInternal(TAB_SETTINGS, false);
            }
        }
    }

    private static class GfxCheckItem {
        final String key;
        final String label;
        final String curDisp;
        final String recDisp;
        final String recValue;
        final String actionVerb;
        final boolean ok;
        GfxCheckItem(String key, String label, String curDisp, String recDisp,
                     String recValue, String actionVerb, boolean ok) {
            this.key = key;
            this.label = label;
            this.curDisp = curDisp;
            this.recDisp = recDisp;
            this.recValue = recValue;
            this.actionVerb = actionVerb;
            this.ok = ok;
        }
    }

    private String formatCheckVal(String key, String val, boolean es) {
        if ("RSX_SCALE".equals(key)) return normalizeScale(val) + "x";
        if ("RSX_DYN_RES".equals(key)) return ("1".equals(val)) ? (es ? "Activado" : "On") : (es ? "Desactivado" : "Off");
        if ("RSX_DYN_RES_MIN".equals(key)) {
            if ("0.5".equals(val)) return "50%";
            if ("0.75".equals(val)) return "75%";
            return "60%";
        }
        if ("DOD3_FPS".equals(key)) return (val == null || val.isEmpty()) ? "30 FPS" : (val + " FPS");
        if ("RSX_FSR".equals(key)) {
            if ("3".equals(val)) return "SGSR2";
            if ("1".equals(val)) return "FSR 1.0";
            if ("2".equals(val)) return "RCAS";
            return es ? "Desactivado" : "Off";
        }
        if ("DOD3_SHADER_WAIT".equals(key)) {
            if ("1".equals(val)) return es ? "Opacos" : "Opaque";
            if ("2".equals(val)) return "Sync";
            return "Async";
        }
        if ("RSX_ANISO".equals(key)) return (val == null || val.isEmpty() ? "4" : val) + "x";
        if ("DOD3_SHADOWS".equals(key)) {
            if ("off".equals(val)) return es ? "Desactivadas" : "Off";
            if ("low".equals(val)) return es ? "Bajas" : "Low";
            if ("high".equals(val)) return es ? "Altas" : "High";
            if ("ultra".equals(val)) return "Ultra";
            return es ? "Original" : "Original";
        }
        if ("DOD3_TEX_QUALITY".equals(key)) {
            if ("low".equals(val)) return es ? "Baja" : "Low";
            if ("medium".equals(val)) return es ? "Media" : "Medium";
            return es ? "Original" : "Original";
        }
        if ("RSX_VSYNC".equals(key) || "DOD3_POSTFX".equals(key) || "DOD3_DOF".equals(key)
                || "DOD3_MOTION_BLUR".equals(key) || "DOD3_DISTORTION".equals(key)
                || "DOD3_LOW_QUALITY".equals(key) || "DOD3_LOW_RAM".equals(key)
                || "DOD3_SHADER_PREWARM".equals(key)) {
            boolean boolVal;
            if ("DOD3_POSTFX".equals(key) || "DOD3_DOF".equals(key)
                    || "DOD3_MOTION_BLUR".equals(key) || "DOD3_DISTORTION".equals(key)) {
                boolVal = !"0".equals(val);
            } else if ("RSX_VSYNC".equals(key)) {
                boolVal = !"0".equals(val);
            } else {
                boolVal = "1".equals(val);
            }
            return boolVal ? (es ? "Activado" : "On") : (es ? "Desactivado" : "Off");
        }
        if ("RSX_AA".equals(key)) return "fxaa".equalsIgnoreCase(val) ? "FXAA" : (es ? "Desactivado" : "Off");
        if ("RSX_FSR_SHARP".equals(key)) return (val == null || val.isEmpty()) ? "0.7" : val;
        if ("DOD3_DRAW_DISTANCE".equals(key)) {
            if ("0.5".equals(val)) return "50%";
            if ("0.75".equals(val)) return "75%";
            if ("1.5".equals(val)) return "150%";
            if ("2".equals(val)) return "200%";
            return es ? "Original (100%)" : "Original (100%)";
        }
        if ("DOD3_TREE_LOD".equals(key)) {
            if ("0.5".equals(val)) return es ? "Bajo (50%)" : "Low (50%)";
            if ("0.75".equals(val)) return es ? "Medio (75%)" : "Medium (75%)";
            if ("1.5".equals(val)) return es ? "Alto (150%)" : "High (150%)";
            return es ? "Original" : "Original";
        }
        if ("DOD3_PARTICLES".equals(key)) {
            if ("low".equalsIgnoreCase(val)) return es ? "Bajas" : "Low";
            if ("medium".equalsIgnoreCase(val)) return es ? "Medias" : "Medium";
            return es ? "Original" : "Original";
        }
        return val != null ? val : "";
    }

    private List<GfxCheckItem> evaluateGraphicsChecker(SocProfileDb.Profile sp, boolean es) {
        List<GfxCheckItem> list = new ArrayList<>();
        String actMove = es ? "Mover" : "Move";
        String actOn   = es ? "Activar" : "Enable";
        String actOff  = es ? "Desactivar" : "Disable";

        GfxPreset base = null;
        for (GfxPreset p : GFX_PRESETS) {
            if (p.id.equals(sp.basePresetId)) { base = p; break; }
        }

        String curScale = normalizeScale(mIni.get("RSX_SCALE", "1"));
        String recScale = normalizeScale(sp.scale);
        list.add(new GfxCheckItem("RSX_SCALE", es ? "Resolución Interna" : "Internal Resolution",
                formatCheckVal("RSX_SCALE", curScale, es), formatCheckVal("RSX_SCALE", recScale, es),
                sp.scale, actMove, curScale.equals(recScale)));

        boolean curDyn = mIni.getBool("RSX_DYN_RES", false);
        list.add(new GfxCheckItem("RSX_DYN_RES", es ? "Resolución Dinámica" : "Dynamic Resolution",
                formatCheckVal("RSX_DYN_RES", curDyn ? "1" : "", es),
                formatCheckVal("RSX_DYN_RES", "1", es),
                "1", actOn, curDyn));

        String curDynMin = mIni.get("RSX_DYN_RES_MIN", "0.6");
        list.add(new GfxCheckItem("RSX_DYN_RES_MIN", es ? "Piso Dinámico" : "Dynamic Floor",
                formatCheckVal("RSX_DYN_RES_MIN", curDynMin, es),
                formatCheckVal("RSX_DYN_RES_MIN", sp.dynMin, es),
                sp.dynMin, actMove, curDynMin.equals(sp.dynMin)));

        String curFps = mIni.get("DOD3_FPS", "");
        list.add(new GfxCheckItem("DOD3_FPS", es ? "Límite de FPS" : "FPS Cap",
                formatCheckVal("DOD3_FPS", curFps, es),
                formatCheckVal("DOD3_FPS", sp.fps, es),
                sp.fps, actMove, curFps.equalsIgnoreCase(sp.fps)));

        String recVsync = base != null ? base.vsync : "0";
        boolean curVsync = mIni.getBool("RSX_VSYNC", true);
        boolean wantVsync = !"0".equals(recVsync);
        list.add(new GfxCheckItem("RSX_VSYNC", "VSync",
                formatCheckVal("RSX_VSYNC", curVsync ? "1" : "0", es),
                formatCheckVal("RSX_VSYNC", recVsync, es),
                recVsync, wantVsync ? actOn : actOff, curVsync == wantVsync));

        String recAa = base != null ? base.aa : "";
        String curAa = mIni.get("RSX_AA", "").toLowerCase(Locale.ROOT);
        list.add(new GfxCheckItem("RSX_AA", "Anti-Aliasing (FXAA)",
                formatCheckVal("RSX_AA", curAa, es), formatCheckVal("RSX_AA", recAa, es),
                recAa, recAa.isEmpty() ? actOff : actOn, curAa.equals(recAa)));

        String curFsr = mIni.get("RSX_FSR", "").toLowerCase(Locale.ROOT);
        boolean fsrOk = curFsr.equals(sp.fsr);
        String fsrVerb = sp.fsr.isEmpty() ? actOff : (curFsr.isEmpty() ? actOn : actMove);
        list.add(new GfxCheckItem("RSX_FSR", es ? "Escalador (SGSR2 / FSR)" : "Upscaler (SGSR2 / FSR)",
                formatCheckVal("RSX_FSR", curFsr, es), formatCheckVal("RSX_FSR", sp.fsr, es),
                sp.fsr, fsrVerb, fsrOk));

        String curSharp = mIni.get("RSX_FSR_SHARP", "0.7");
        list.add(new GfxCheckItem("RSX_FSR_SHARP", es ? "Nitidez Escalador" : "Upscaler Sharpness",
                formatCheckVal("RSX_FSR_SHARP", curSharp, es), formatCheckVal("RSX_FSR_SHARP", sp.fsrSharp, es),
                sp.fsrSharp, actMove, curSharp.equals(sp.fsrSharp)));

        String curWait = mIni.get("DOD3_SHADER_WAIT", "");
        list.add(new GfxCheckItem("DOD3_SHADER_WAIT", es ? "Espera Shaders Vulkan" : "Vulkan Shader Wait",
                formatCheckVal("DOD3_SHADER_WAIT", curWait, es),
                formatCheckVal("DOD3_SHADER_WAIT", "", es),
                "", actMove, curWait.isEmpty()));

        String curAf = mIni.get("RSX_ANISO", "4");
        list.add(new GfxCheckItem("RSX_ANISO", es ? "Filtro Anisotrópico" : "Anisotropic Filter",
                formatCheckVal("RSX_ANISO", curAf, es), formatCheckVal("RSX_ANISO", sp.aniso, es),
                sp.aniso, actMove, curAf.equals(sp.aniso)));

        String curShad = mIni.get("DOD3_SHADOWS", "").toLowerCase(Locale.ROOT);
        list.add(new GfxCheckItem("DOD3_SHADOWS", es ? "Calidad de Sombras" : "Shadow Quality",
                formatCheckVal("DOD3_SHADOWS", curShad, es), formatCheckVal("DOD3_SHADOWS", sp.shadows, es),
                sp.shadows, actMove, curShad.equals(sp.shadows)));

        String curTex = mIni.get("DOD3_TEX_QUALITY", "").toLowerCase(Locale.ROOT);
        list.add(new GfxCheckItem("DOD3_TEX_QUALITY", es ? "Calidad de Texturas" : "Texture Quality",
                formatCheckVal("DOD3_TEX_QUALITY", curTex, es), formatCheckVal("DOD3_TEX_QUALITY", sp.texQuality, es),
                sp.texQuality, actMove, curTex.equals(sp.texQuality)));

        if (base != null) {
            String curDraw = mIni.get("DOD3_DRAW_DISTANCE", "");
            list.add(new GfxCheckItem("DOD3_DRAW_DISTANCE", es ? "Distancia de Dibujado" : "Draw Distance",
                    formatCheckVal("DOD3_DRAW_DISTANCE", curDraw, es),
                    formatCheckVal("DOD3_DRAW_DISTANCE", base.drawDist, es),
                    base.drawDist, actMove, curDraw.equals(base.drawDist)));

            String curTree = mIni.get("DOD3_TREE_LOD", "");
            list.add(new GfxCheckItem("DOD3_TREE_LOD", es ? "Detalle de Árboles (LOD)" : "Tree Detail (LOD)",
                    formatCheckVal("DOD3_TREE_LOD", curTree, es),
                    formatCheckVal("DOD3_TREE_LOD", base.treeLod, es),
                    base.treeLod, actMove, curTree.equals(base.treeLod)));

            String curPart = mIni.get("DOD3_PARTICLES", "").toLowerCase(Locale.ROOT);
            list.add(new GfxCheckItem("DOD3_PARTICLES", es ? "Partículas y Efectos" : "Particles & FX",
                    formatCheckVal("DOD3_PARTICLES", curPart, es),
                    formatCheckVal("DOD3_PARTICLES", base.particles, es),
                    base.particles, actMove, curPart.equals(base.particles)));

            boolean curPost = mIni.getBool("DOD3_POSTFX", true);
            list.add(new GfxCheckItem("DOD3_POSTFX", es ? "Post-procesado (Bloom)" : "Post-Processing (Bloom)",
                    formatCheckVal("DOD3_POSTFX", curPost ? "" : "0", es),
                    formatCheckVal("DOD3_POSTFX", base.postfx ? "" : "0", es),
                    base.postfx ? "" : "0", base.postfx ? actOn : actOff, curPost == base.postfx));

            boolean curDof = mIni.getBool("DOD3_DOF", true);
            list.add(new GfxCheckItem("DOD3_DOF", es ? "Profundidad de Campo (DoF)" : "Depth of Field (DoF)",
                    formatCheckVal("DOD3_DOF", curDof ? "" : "0", es),
                    formatCheckVal("DOD3_DOF", base.dof ? "" : "0", es),
                    base.dof ? "" : "0", base.dof ? actOn : actOff, curDof == base.dof));

            boolean curBlur = mIni.getBool("DOD3_MOTION_BLUR", true);
            list.add(new GfxCheckItem("DOD3_MOTION_BLUR", "Motion Blur",
                    formatCheckVal("DOD3_MOTION_BLUR", curBlur ? "" : "0", es),
                    formatCheckVal("DOD3_MOTION_BLUR", base.motionBlur ? "" : "0", es),
                    base.motionBlur ? "" : "0", base.motionBlur ? actOn : actOff, curBlur == base.motionBlur));

            boolean curDist = mIni.getBool("DOD3_DISTORTION", true);
            list.add(new GfxCheckItem("DOD3_DISTORTION", es ? "Distorsión de Calor/Agua" : "Heat/Water Distortion",
                    formatCheckVal("DOD3_DISTORTION", curDist ? "" : "0", es),
                    formatCheckVal("DOD3_DISTORTION", base.distortion ? "" : "0", es),
                    base.distortion ? "" : "0", base.distortion ? actOn : actOff, curDist == base.distortion));

            boolean curLowQ = mIni.getBool("DOD3_LOW_QUALITY", false);
            list.add(new GfxCheckItem("DOD3_LOW_QUALITY", es ? "Modo Baja Calidad (UE3)" : "Low Quality Mode (UE3)",
                    formatCheckVal("DOD3_LOW_QUALITY", curLowQ ? "1" : "", es),
                    formatCheckVal("DOD3_LOW_QUALITY", base.lowQuality ? "1" : "", es),
                    base.lowQuality ? "1" : "", base.lowQuality ? actOn : actOff, curLowQ == base.lowQuality));
        }

        boolean curLowRam = mIni.getBool("DOD3_LOW_RAM", false);
        list.add(new GfxCheckItem("DOD3_LOW_RAM", es ? "Modo Bajo RAM" : "Low-RAM Mode",
                formatCheckVal("DOD3_LOW_RAM", curLowRam ? "1" : "", es),
                formatCheckVal("DOD3_LOW_RAM", sp.lowRam ? "1" : "", es),
                sp.lowRam ? "1" : "", sp.lowRam ? actOn : actOff, curLowRam == sp.lowRam));

        File guestPipes = new File(mBaseDir, "cache/guest/guest_pipelines.txt");
        if (guestPipes.isFile() && guestPipes.length() > 0L) {
            boolean curPrewarm = mIni.getBool("DOD3_SHADER_PREWARM", false);
            list.add(new GfxCheckItem("DOD3_SHADER_PREWARM", es ? "Pre-calentamiento Shaders" : "Boot Shader Prewarm",
                    formatCheckVal("DOD3_SHADER_PREWARM", curPrewarm ? "1" : "", es),
                    formatCheckVal("DOD3_SHADER_PREWARM", "1", es),
                    "1", actOn, curPrewarm));
        }

        return list;
    }

    private void populateGraphicsCheckerCard(LinearLayout parent, final SocProfileDb.Profile sp,
                                             final boolean compact, final Runnable onApplied) {
        final boolean es = isSpanishUi();
        List<GfxCheckItem> items = evaluateGraphicsChecker(sp, es);
        int pendingCount = 0;
        for (GfxCheckItem it : items) if (!it.ok) pendingCount++;

        LinearLayout card = makeRowCard();
        card.setBackground(ConsoleTheme.topAccentRect(mTheme.rowBg, pendingCount == 0 ? COL_OK : COL_ACCENT2, COL_BORDER, dp(2), dp(1)));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        if (!compact) {
            LinearLayout titleRow = new LinearLayout(this);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView title = new TextView(this);
            title.setText(es ? "Auto-Checador de Gr\u00E1ficos (Recomendado)" : "Graphics Auto-Checker (Recommended)");
            title.setTextColor(COL_TEXT);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            title.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tLp.rightMargin = dp(8);
            titleRow.addView(title, tLp);
            titleRow.addView(makeSharpTag("EXPERIMENTAL", true));
            left.addView(titleRow);

            TextView expNote = new TextView(this);
            expNote.setText(es
                    ? "Funci\u00F3n experimental: las sugerencias seg\u00FAn tu SoC/RAM pueden variar por ROM o driver."
                    : "Experimental feature: suggestions based on your SoC/RAM may vary by ROM or driver.");
            expNote.setTextColor(COL_MUTED);
            expNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            expNote.setPadding(0, dp(2), 0, dp(2));
            left.addView(expNote);
        } else {
            TextView title = new TextView(this);
            title.setText(es ? "Auto-Checador de Gr\u00E1ficos (Recomendado)" : "Graphics Auto-Checker (Recommended)");
            title.setTextColor(COL_TEXT);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            title.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            left.addView(title);
        }

        String profName = (sp.name != null && !sp.name.isEmpty()) ? sp.name : sp.hw.gpuName;
        TextView sub = new TextView(this);
        if (pendingCount == 0) {
            sub.setText("✓ " + (es ? "Todo coincide con el perfil recomendado para " : "All settings match recommended profile for ") + profName);
            sub.setTextColor(COL_OK);
        } else {
            sub.setText("⚠ " + pendingCount + (es ? " ajuste(s) recomendado(s) para " : " recommended change(s) for ") + profName);
            sub.setTextColor(COL_WARN);
        }
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        left.addView(sub);

        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        llp.rightMargin = dp(8);
        hdr.addView(left, llp);

        if (pendingCount > 0) {
            TextView btnAll = makeAccentButton(es ? "Aplicar Recomendado" : "Apply Recommended");
            btnAll.setPadding(dp(10), dp(6), dp(10), dp(6));
            btnAll.setOnClickListener(v -> {
                applySocAutoConfig(sp);
                if (onApplied != null) onApplied.run();
            });
            hdr.addView(btnAll);
        }
        card.addView(hdr);

        if (compact) {
            int shown = 0;
            for (final GfxCheckItem it : items) {
                if (it.ok) continue;
                if (shown >= 4) break;
                TextView rowTv = new TextView(this);
                rowTv.setText("• " + it.actionVerb + " " + it.label + ": " + it.curDisp + " → " + it.recDisp);
                rowTv.setTextColor(COL_MUTED);
                rowTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                rowTv.setPadding(0, dp(3), 0, 0);
                card.addView(rowTv);
                shown++;
            }
            if (pendingCount > 4) {
                TextView moreTv = new TextView(this);
                moreTv.setText(es ? ("+ " + (pendingCount - 4) + " más en Ajustes → Info Dispositivo")
                                  : ("+ " + (pendingCount - 4) + " more in Settings → Device Info"));
                moreTv.setTextColor(COL_ACCENT2);
                moreTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                moreTv.setPadding(0, dp(3), 0, 0);
                card.addView(moreTv);
            }
        } else {
            card.addView(ConsoleTheme.hairline(this, COL_BORDER),
                    new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
            for (final GfxCheckItem it : items) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(6), 0, dp(6));

                TextView ic = new TextView(this);
                ic.setText(it.ok ? "✓" : "→");
                ic.setTextColor(it.ok ? COL_OK : COL_WARN);
                ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                ic.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
                row.addView(ic, new LinearLayout.LayoutParams(dp(20), LinearLayout.LayoutParams.WRAP_CONTENT));

                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView lt = new TextView(this);
                lt.setText(it.label);
                lt.setTextColor(COL_TEXT);
                lt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                lt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
                col.addView(lt);

                TextView ld = new TextView(this);
                ld.setText(it.ok
                        ? ((es ? "Óptimo: " : "Optimal: ") + it.curDisp)
                        : (it.actionVerb + ": " + it.curDisp + " → " + it.recDisp));
                ld.setTextColor(it.ok ? COL_MUTED : COL_WARN);
                ld.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                col.addView(ld);

                row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                if (!it.ok) {
                    TextView btnFix = makeActionButton(it.actionVerb);
                    btnFix.setPadding(dp(10), dp(5), dp(10), dp(5));
                    btnFix.setOnClickListener(v -> {
                        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                        mIni.set(it.key, it.recValue);
                        if (onApplied != null) onApplied.run();
                    });
                    row.addView(btnFix);
                }
                card.addView(row);
            }
        }
        parent.addView(card);
    }

    private void buildDeviceAndCheckerCategory() {
        final boolean es = isSpanishUi();
        addSectionHeader(
                es ? "Información del Dispositivo" : "Device Information",
                es ? "Especificaciones reales del teléfono (SoC, CPU, GPU, RAM, térmica) y Auto-Checador del perfil Recomendado."
                   : "Real device specs (SoC, CPU, GPU, RAM, thermals) and Recommended profile Auto-Checker.");

        SocProfileDb.Profile sp = SocProfileDb.resolve(this, mBaseDir);
        DriverManager.GpuEnvironment env = DriverManager.detectGpuEnvironment(mBaseDir);

        // Card 1: SoC, CPU & GPU
        LinearLayout hwCard = makeRowCard();
        TextView ht = new TextView(this);
        ht.setText(es ? "SoC, Procesador y GPU" : "SoC, Processor & GPU");
        ht.setTextColor(COL_TEXT);
        ht.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        ht.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        ht.setPadding(0, 0, 0, dp(6));
        hwCard.addView(ht);

        if (!sp.hw.deviceModel.isEmpty()) {
            addInfoLine(hwCard, es ? "Dispositivo" : "Device", sp.hw.deviceModel);
        }
        addInfoLine(hwCard, "SoC / Board / Hardware",
                sp.hw.socModel + " · " + Build.BOARD + " · " + Build.HARDWARE);
        String cpuLine = sp.hw.cpuCores + (es ? " núcleos" : " cores")
                + (!sp.hw.cpuFreqSummary.isEmpty() ? (" (" + sp.hw.cpuFreqSummary + ")") : "");
        addInfoLine(hwCard, "CPU", cpuLine);
        addInfoLine(hwCard, "GPU", sp.hw.gpuName);
        String ids = sp.hw.formatIds();
        if (!ids.isEmpty()) {
            addInfoLine(hwCard, "Vulkan vendorID : deviceID",
                    ids + (!sp.hw.gpuVendorName.isEmpty() ? (" (" + sp.hw.gpuVendorName + ")") : ""));
        }
        if (!sp.hw.glVersion.isEmpty()) {
            addInfoLine(hwCard, "OpenGL ES", sp.hw.glVersion);
        }
        addInfoLine(hwCard, es ? "Driver Vulkan" : "Vulkan Driver",
                (env.lastActiveInfo != null && !env.lastActiveInfo.isEmpty())
                        ? env.lastActiveInfo
                        : (es ? "Sin registro aún (inicia el juego 1 vez)" : "Not recorded yet (launch game once)"));
        mContentContainer.addView(hwCard);

        // Card 2: Memory, Display, Thermal, Storage & Profile
        LinearLayout sysCard = makeRowCard();
        TextView st = new TextView(this);
        st.setText(es ? "Memoria, Pantalla, Térmica y Perfil" : "Memory, Display, Thermal & Profile");
        st.setTextColor(COL_TEXT);
        st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        st.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        st.setPadding(0, 0, 0, dp(6));
        sysCard.addView(st);

        String ramStr = sp.hw.formatRam(es)
                + (sp.hw.swapTotalMb > 0 ? (" · Swap " + String.format(Locale.US, "%.1f GB", sp.hw.swapTotalMb / 1024.0)) : "")
                + (sp.hw.lowMemory ? (es ? " [Presión alta]" : " [Low-mem]") : "");
        addInfoLine(sysCard, es ? "RAM Real (/proc/meminfo)" : "Real RAM (/proc/meminfo)", ramStr);
        if (!sp.hw.displayInfo.isEmpty()) {
            addInfoLine(sysCard, es ? "Pantalla" : "Display", sp.hw.displayInfo);
        }
        String therm = (!sp.hw.thermalState.isEmpty() ? sp.hw.thermalState : "N/A")
                + (sp.hw.batteryTempC > 0f ? String.format(Locale.US, " · %.1f °C (%s)", sp.hw.batteryTempC, es ? "batería" : "battery") : "");
        addInfoLine(sysCard, es ? "Estado Térmico" : "Thermal State", therm);
        if (sp.hw.storageTotalMb > 0L) {
            addInfoLine(sysCard, es ? "Almacenamiento (/sdcard)" : "Storage (/sdcard)",
                    String.format(Locale.US, "%.1f GB %s / %.1f GB",
                            sp.hw.storageFreeMb / 1024.0, es ? "libres" : "free",
                            sp.hw.storageTotalMb / 1024.0));
        }
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0) ? Build.SUPPORTED_ABIS[0] : "arm64-v8a";
        addInfoLine(sysCard, "Android / ABI", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") · " + abi);
        addInfoLine(sysCard, es ? "Perfil Recomendado" : "Recommended Profile",
                ((sp.name != null && !sp.name.isEmpty()) ? sp.name : "Generic")
                        + " · Tier " + sp.tier + " [" + sp.matchSource + "]"
                        + (sp.ramClamped ? (es ? " · Ajustado ≤6GB" : " · Clamped ≤6GB") : ""));
        mContentContainer.addView(sysCard);

        populateGraphicsCheckerCard(mContentContainer, sp, false, () -> refreshSettingsDetailPane(true));
    }

    // ==================== TAB 5 DETAIL CATEGORIES ====================
    private void openExternalUrl(final String url) {
        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, url, Toast.LENGTH_SHORT).show();
        }
    }

    private TextView makeSharpTag(String label, boolean highlight) {
        TextView ch = new TextView(this);
        ch.setText(label);
        ch.setTextColor(highlight ? COL_INK : COL_TEXT);
        ch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        ch.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        ch.setPadding(dp(9), dp(4), dp(9), dp(4));
        ch.setBackground(highlight
                ? ConsoleTheme.topAccentRect(COL_IVORY, COL_ACCENT2, 0x33000000, dp(2), dp(1))
                : ConsoleTheme.sharpRect(mTheme.panelSolid, COL_BORDER, dp(1), 0));
        return ch;
    }

    private LinearLayout makeStoreBadgeButton(int iconRes, int iconBgColor, int accentColor,
                                              String topSmall, String mainTitle, final String url) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(7), dp(12), dp(7));
        card.setBackground(ConsoleTheme.rippleTopAccentRect(mTheme.panelSolid, accentColor, COL_BORDER, dp(2), dp(1)));

        FrameLayout iconBox = new FrameLayout(this);
        iconBox.setBackground(ConsoleTheme.sharpRect(iconBgColor, accentColor, dp(1), 0));
        iconBox.setPadding(dp(5), dp(5), dp(5), dp(5));
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconBox.addView(iv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        ibLp.rightMargin = dp(9);
        card.addView(iconBox, ibLp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tvTop = new TextView(this);
        tvTop.setText(topSmall);
        tvTop.setTextColor(COL_MUTED);
        tvTop.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
        tvTop.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        tvTop.setLetterSpacing(0.08f);
        textCol.addView(tvTop);

        TextView tvMain = new TextView(this);
        tvMain.setText(mainTitle);
        tvMain.setTextColor(COL_TEXT);
        tvMain.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvMain.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        tvMain.setSingleLine(true);
        textCol.addView(tvMain);

        card.addView(textCol);
        card.setOnClickListener(v -> openExternalUrl(url));
        return card;
    }

    private LinearLayout makeDonationBrandCard(int iconRes, int badgeBg, int cardFill, int accentColor,
                                               String brandName, String subtitle, String handleUrl, final String url) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(11), dp(9), dp(11), dp(9));
        card.setBackground(ConsoleTheme.rippleTopAccentRect(cardFill, accentColor, accentColor, dp(3), dp(1)));

        FrameLayout iconBox = new FrameLayout(this);
        iconBox.setBackground(ConsoleTheme.sharpRect(badgeBg, Color.argb(120, 255, 255, 255), dp(1), 0));
        iconBox.setPadding(dp(7), dp(7), dp(7), dp(7));
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconBox.addView(iv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        ibLp.rightMargin = dp(10);
        card.addView(iconBox, ibLp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tvBrand = new TextView(this);
        tvBrand.setText(brandName);
        tvBrand.setTextColor(Color.WHITE);
        tvBrand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tvBrand.setTypeface(Typeface.SERIF, Typeface.BOLD);
        textCol.addView(tvBrand);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextColor(0xFFE6E6EC);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        tvSub.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        textCol.addView(tvSub);

        TextView tvHandle = new TextView(this);
        tvHandle.setText(handleUrl);
        tvHandle.setTextColor(0xFFD0D4DC);
        tvHandle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        tvHandle.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        tvHandle.setSingleLine(true);
        tvHandle.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(tvHandle);

        card.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.setOnClickListener(v -> openExternalUrl(url));
        return card;
    }

    private void buildInfoOverviewCategory() {
        final boolean es = isSpanishUi();
        final String ver = getAppVersion();

        // 1. Compact Horizontal Identity Card (proportional logo + prominent authorship)
        LinearLayout idCard = new LinearLayout(this);
        idCard.setOrientation(LinearLayout.HORIZONTAL);
        idCard.setGravity(Gravity.CENTER_VERTICAL);
        idCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        idCard.setBackground(ConsoleTheme.topAccentRect(mTheme.rowBg, COL_ACCENT, COL_BORDER, dp(2), dp(1)));
        LinearLayout.LayoutParams idLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        idLp.bottomMargin = dp(8);
        idCard.setLayoutParams(idLp);

        FrameLayout logoBox = new FrameLayout(this);
        logoBox.setPadding(dp(10), dp(8), dp(10), dp(8));
        logoBox.setBackground(ConsoleTheme.sharpRect(COL_IVORY, COL_BORDER, dp(1), 0));
        ImageView ivLogo = new ImageView(this);
        ivLogo.setImageResource(R.drawable.pdg3_project_logo);
        ivLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logoBox.addView(ivLogo, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(dp(146), dp(92));
        lbLp.rightMargin = dp(14);
        idCard.addView(logoBox, lbLp);

        LinearLayout idRight = new LinearLayout(this);
        idRight.setOrientation(LinearLayout.VERTICAL);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView appTitle = new TextView(this);
        appTitle.setText("PDG3Android");
        appTitle.setTextColor(COL_TEXT);
        appTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        appTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        LinearLayout.LayoutParams atLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        atLp.rightMargin = dp(8);
        titleRow.addView(appTitle, atLp);

        TextView verBadge = new TextView(this);
        verBadge.setText("v" + ver);
        verBadge.setTextColor(Color.WHITE);
        verBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        verBadge.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        verBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
        verBadge.setBackground(ConsoleTheme.sharpRect(COL_ACCENT, COL_ACCENT2, dp(1), 0));
        titleRow.addView(verBadge);
        idRight.addView(titleRow);

        TextView authorLine = new TextView(this);
        authorLine.setText(es
                ? "Port Android por xGowther2102 \u00B7 PDG3Android"
                : "Android port by xGowther2102 \u00B7 PDG3Android");
        authorLine.setTextColor(COL_ACCENT2);
        authorLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        authorLine.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        authorLine.setPadding(0, dp(3), 0, dp(4));
        idRight.addView(authorLine);

        TextView appDesc = new TextView(this);
        appDesc.setText(R.string.info_app_desc);
        appDesc.setTextColor(COL_MUTED);
        appDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        appDesc.setLineSpacing(dp(2), 1.08f);
        idRight.addView(appDesc);

        TextView priorityNote = new TextView(this);
        priorityNote.setText(es
                ? "PRIORIDAD PRINCIPAL: mejorar la estabilidad, compatibilidad y rendimiento del juego est\u00E1 siempre por encima de cualquier cambio visual del launcher."
                : "CORE PRIORITY: improving in-game stability, compatibility, and performance always comes before any visual launcher changes.");
        priorityNote.setTextColor(COL_TEXT);
        priorityNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        priorityNote.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        priorityNote.setLineSpacing(dp(2), 1.08f);
        priorityNote.setPadding(dp(10), dp(7), dp(10), dp(7));
        priorityNote.setBackground(ConsoleTheme.topAccentRect(mTheme.rowBg, COL_ACCENT2, COL_BORDER, dp(2), dp(1)));
        LinearLayout.LayoutParams prioLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        prioLp.topMargin = dp(8);
        idRight.addView(priorityNote, prioLp);

        idCard.addView(idRight, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mContentContainer.addView(idCard);

        // 2. Store-style Platform & Distribution Badges ("DISPONIBLE EN / GET IT ON")
        LinearLayout platCard = makeRowCard();
        TextView plTitle = new TextView(this);
        plTitle.setText(es ? "Disponible en / Plataformas" : "Available on / Platforms");
        plTitle.setTextColor(COL_TEXT);
        plTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        plTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        plTitle.setPadding(0, 0, 0, dp(8));
        platCard.addView(plTitle);

        HorizontalScrollView platScroll = new HorizontalScrollView(this);
        platScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout platRow = new LinearLayout(this);
        platRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout bRecompa = makeStoreBadgeButton(
                R.drawable.ic_brand_recompa, 0xFF1B1650, 0xFFB44DFF,
                es ? "DISPONIBLE EN" : "GET IT ON", "Recompa.app",
                "https://recompa.app/port/pdg3android/");
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brLp.rightMargin = dp(8);
        platRow.addView(bRecompa, brLp);

        LinearLayout bAndroidPorts = makeStoreBadgeButton(
                R.drawable.ic_brand_androidports, 0xFF24144B, 0xFF8B5CF6,
                es ? "DISPONIBLE EN" : "GET IT ON", "Android Ports",
                "https://www.androidports.games/game-details?recordId=28Qq21uTbRokCR");
        LinearLayout.LayoutParams baLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        baLp.rightMargin = dp(8);
        platRow.addView(bAndroidPorts, baLp);

        LinearLayout bGitHub = makeStoreBadgeButton(
                R.drawable.ic_brand_github, 0xFF181C24, 0xFF94A3B8,
                es ? "REPOSITORIO" : "SOURCE & RELEASES", "GitHub",
                "https://github.com/xGowther2102/PDG3Android");
        platRow.addView(bGitHub);

        platScroll.addView(platRow);
        platCard.addView(platScroll);
        mContentContainer.addView(platCard);

        // 2b. Highlighted Voluntary Donation Brand Cards (Ko-fi & PayPal)
        LinearLayout donCard = makeRowCard();
        TextView dnTitle = new TextView(this);
        dnTitle.setText(es ? "Apoyar el Proyecto \u00B7 Donaciones Voluntarias"
                           : "Support the Project \u00B7 Voluntary Donations");
        dnTitle.setTextColor(COL_TEXT);
        dnTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        dnTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        dnTitle.setPadding(0, 0, 0, dp(8));
        donCard.addView(dnTitle);

        LinearLayout donRow = new LinearLayout(this);
        donRow.setOrientation(LinearLayout.HORIZONTAL);
        donRow.setWeightSum(2f);

        LinearLayout kofiCard = makeDonationBrandCard(
                R.drawable.ic_brand_kofi, 0xFFFF5E5B, 0xEB2A1417, 0xFFFF5E5B,
                "Ko-fi",
                es ? "DONACI\u00D3N VOLUNTARIA" : "VOLUNTARY TIP",
                "ko-fi.com/xGowther2102",
                "https://ko-fi.com/xGowther2102");
        LinearLayout.LayoutParams kfLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        kfLp.rightMargin = dp(8);
        donRow.addView(kofiCard, kfLp);

        LinearLayout paypalCard = makeDonationBrandCard(
                R.drawable.ic_brand_paypal, 0xFF00457C, 0xEB102238, 0xFF009CDE,
                "PayPal",
                es ? "DONACI\u00D3N DIRECTA" : "DIRECT DONATION",
                "paypal.me/xGowther2102",
                "https://paypal.me/xGowther2102");
        LinearLayout.LayoutParams ppLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        donRow.addView(paypalCard, ppLp);

        donCard.addView(donRow);
        mContentContainer.addView(donCard);

        // 3. Technical Specs + Non-Profit Tag Strip
        LinearLayout metaCard = makeRowCard();
        TextView metaTv = new TextView(this);
        metaTv.setText(getString(R.string.info_meta, ver, getPackageName()));
        metaTv.setTextColor(COL_TEXT);
        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        metaTv.setLineSpacing(dp(2), 1.1f);
        metaTv.setPadding(0, 0, 0, dp(8));
        metaCard.addView(metaTv);

        HorizontalScrollView tagScroll = new HorizontalScrollView(this);
        tagScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] tags = {
            getString(R.string.info_tag_vulkan),
            getString(R.string.info_tag_arm64),
            getString(R.string.info_tag_vfs),
            es ? "Sin fines de lucro" : "Non-Profit"
        };
        for (int i = 0; i < tags.length; i++) {
            TextView ch = makeSharpTag(tags[i], i == 3);
            LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < tags.length - 1) chLp.rightMargin = dp(6);
            chipRow.addView(ch, chLp);
        }
        tagScroll.addView(chipRow);
        metaCard.addView(tagScroll);
        mContentContainer.addView(metaCard);
    }

    private void buildInfoZeroCategory() {
        LinearLayout zeroCard = new LinearLayout(this);
        zeroCard.setOrientation(LinearLayout.HORIZONTAL);
        zeroCard.setGravity(Gravity.CENTER_VERTICAL);
        zeroCard.setPadding(dp(16), dp(14), dp(14), dp(14));
        zeroCard.setBackground(ConsoleTheme.topAccentRect(mTheme.rowBg, COL_ACCENT, COL_BORDER, dp(2), dp(1)));
        LinearLayout.LayoutParams zcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        zeroCard.setLayoutParams(zcLp);

        LinearLayout zLeft = new LinearLayout(this);
        zLeft.setOrientation(LinearLayout.VERTICAL);

        TextView heroRole = new TextView(this);
        heroRole.setText(R.string.info_zero_role);
        heroRole.setTextColor(COL_ACCENT2);
        heroRole.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        heroRole.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        zLeft.addView(heroRole);

        TextView heroName = new TextView(this);
        heroName.setText("Zero");
        heroName.setTextColor(COL_TEXT);
        heroName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        heroName.setTypeface(Typeface.SERIF, Typeface.BOLD);
        heroName.setPadding(0, dp(2), 0, 0);
        zLeft.addView(heroName);

        TextView heroSub = new TextView(this);
        heroSub.setText(R.string.info_zero_sub);
        heroSub.setTextColor(COL_MUTED);
        heroSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        heroSub.setPadding(0, 0, 0, dp(8));
        zLeft.addView(heroSub);

        zLeft.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        TextView zeroBio = new TextView(this);
        zeroBio.setText(R.string.info_zero_bio);
        zeroBio.setTextColor(COL_TEXT);
        zeroBio.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        zeroBio.setLineSpacing(dp(2), 1.15f);
        zeroBio.setPadding(0, dp(8), 0, 0);
        zLeft.addView(zeroBio);

        LinearLayout.LayoutParams zlLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        zlLp.rightMargin = dp(14);
        zeroCard.addView(zLeft, zlLp);

        FrameLayout artWrap = new FrameLayout(this);
        int accentGlow = Color.argb(65, Color.red(COL_ACCENT), Color.green(COL_ACCENT), Color.blue(COL_ACCENT));
        artWrap.setBackground(ConsoleTheme.sharpRect(accentGlow, COL_BORDER, dp(1), 0));
        artWrap.setPadding(dp(4), dp(4), dp(4), dp(4));

        ImageView ivZero = new ImageView(this);
        ivZero.setImageResource(R.drawable.zero_art);
        ivZero.setScaleType(ImageView.ScaleType.FIT_CENTER);
        artWrap.addView(ivZero, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        zeroCard.addView(artWrap, new LinearLayout.LayoutParams(dp(144), dp(208)));
        mContentContainer.addView(zeroCard);
    }

    private void buildInfoUpdatesCategory() {
        final String ver = getAppVersion();
        LinearLayout updCard = makeRowCard();
        updCard.setBackground(ConsoleTheme.topAccentRect(mTheme.rowBg, COL_ACCENT, COL_BORDER, dp(2), dp(1)));

        TextView ut = new TextView(this);
        ut.setText(R.string.upd_card_title);
        ut.setTextColor(COL_TEXT);
        ut.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        ut.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        updCard.addView(ut);

        TextView uVer = new TextView(this);
        uVer.setText(getString(R.string.upd_installed_ver, ver));
        uVer.setTextColor(COL_MUTED);
        uVer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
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
            uStatus.setText("\u2022 " + mLastUpdateResult.errorMsg);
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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_OFF);
            stylePill(bAutoOff, true);
            stylePill(bAutoOn, false);
            mPrefs.edit().putBoolean("auto_update_check", false).apply();
        });
        bAutoOn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_ON);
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
        btnCheckUpd.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            checkUpdatesAsync(true);
        });
        updRow1.addView(btnCheckUpd);

        if (mLastUpdateResult != null && mLastUpdateResult.ok && mLastUpdateResult.updateAvailable) {
            final UpdateChecker.Result updRes = mLastUpdateResult;
            TextView btnDl = makeAccentButton(updRes.hasApkAsset
                    ? getString(R.string.upd_btn_dl_install)
                    : getString(R.string.upd_btn_dl_tag, updRes.latestTag));
            btnDl.setSingleLine(true);
            btnDl.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                startApkDownloadAndInstall(updRes);
            });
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
            btnNotes.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                showReleaseNotesDialog(notesRes);
            });
            updRow2.addView(btnNotes);
        }

        TextView btnRel = makeActionButton(getString(R.string.upd_btn_open_releases));
        btnRel.setSingleLine(true);
        btnRel.setOnClickListener(v -> {
            String page = (mLastUpdateResult != null && !mLastUpdateResult.pageUrl.isEmpty())
                    ? mLastUpdateResult.pageUrl : UpdateChecker.RELEASES_URL;
            openExternalUrl(page);
        });
        updRow2.addView(btnRel);
        updCard.addView(updRow2);

        if (Build.VERSION.SDK_INT >= 33 && !UpdateNotifier.hasPermission(this)) {
            boolean esUpd = isSpanishUi();
            LinearLayout updRow3 = new LinearLayout(this);
            updRow3.setOrientation(LinearLayout.HORIZONTAL);
            updRow3.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams r3Lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            r3Lp.topMargin = dp(8);
            TextView btnNotifPerm = makeActionButton(esUpd
                    ? "Activar notificaciones de actualizaci\u00F3n"
                    : "Enable update notifications");
            btnNotifPerm.setSingleLine(true);
            btnNotifPerm.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIFICATIONS);
            });
            updRow3.addView(btnNotifPerm);
            updCard.addView(updRow3, r3Lp);
        }
        mContentContainer.addView(updCard);
    }

    private void buildInfoArchitectureCategory() {
        addSectionHeader(getString(R.string.arch_card_title),
                isSpanishUi()
                        ? "Componentes nativos y traducci\u00F3n de hardware en ARM64."
                        : "Native runtime layers and hardware translation on ARM64.");

        String[][] items = {
            { getString(R.string.arch_recomp_t), getString(R.string.arch_recomp_d) },
            { getString(R.string.arch_vk_t), getString(R.string.arch_vk_d) },
            { getString(R.string.arch_vfs_t), getString(R.string.arch_vfs_d) },
            { getString(R.string.arch_input_t), getString(R.string.arch_input_d) }
        };

        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setWeightSum(2f);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (r == 0) rLp.bottomMargin = dp(8);

            for (int c = 0; c < 2; c++) {
                int idx = r * 2 + c;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setPadding(dp(12), dp(10), dp(12), dp(12));
                cell.setBackground(ConsoleTheme.topAccentRect(mTheme.rowBg, COL_ACCENT, COL_BORDER, dp(2), dp(1)));

                TextView t = new TextView(this);
                t.setText(items[idx][0]);
                t.setTextColor(COL_TEXT);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                t.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
                t.setPadding(0, 0, 0, dp(4));
                cell.addView(t);

                TextView d = new TextView(this);
                d.setText(items[idx][1]);
                d.setTextColor(COL_MUTED);
                d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                d.setLineSpacing(dp(2), 1.08f);
                cell.addView(d);

                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                if (c == 0) cLp.rightMargin = dp(8);
                row.addView(cell, cLp);
            }
            mContentContainer.addView(row, rLp);
        }
    }

    private void buildInfoCreditsCategory() {
        final boolean es = isSpanishUi();

        LinearLayout teamCard = makeRowCard();
        TextView tt = new TextView(this);
        tt.setText(es ? "Autor\u00EDa, Apoyo y Plataformas" : "Authorship, Support & Platforms");
        tt.setTextColor(COL_TEXT);
        tt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        tt.setPadding(0, 0, 0, dp(8));
        teamCard.addView(tt);

        addRepoRow(teamCard,
                es ? "xGowther2102 \u00B7 Creador principal" : "xGowther2102 \u00B7 Lead Creator",
                es ? "Desarrollo del port Android, optimizaciones gr\u00E1ficas, interfaz y mantenimiento de PDG3Android."
                   : "Android port development, graphics optimizations, launcher UI, and maintenance of PDG3Android.",
                "https://github.com/xGowther2102/PDG3Android", true);
        addRepoRow(teamCard,
                es ? "Ko-fi \u00B7 Apoyar el proyecto" : "Ko-fi \u00B7 Support the Project",
                es ? "Donaci\u00F3n voluntaria v\u00EDa Ko-fi para caf\u00E9 y dispositivos de prueba (totalmente gratuito)."
                   : "Voluntary Ko-fi tip jar for coffee and test hardware (PDG3Android remains completely free).",
                "https://ko-fi.com/xGowther2102", true);
        addRepoRow(teamCard,
                es ? "PayPal \u00B7 Donaci\u00F3n directa" : "PayPal \u00B7 Direct Donation",
                es ? "Aporte voluntario directo v\u00EDa PayPal para apoyar el mantenimiento del proyecto."
                   : "Direct voluntary PayPal support for ongoing maintenance and testing.",
                "https://paypal.me/xGowther2102", true);
        addRepoRow(teamCard,
                es ? "Agradecimientos \u00B7 Yougplat" : "Special Thanks \u00B7 Yougplat",
                es ? "Pruebas continuas en hardware y apoyo en el desarrollo de PDG3Android."
                   : "Continuous hardware testing and development support on PDG3Android.",
                "https://github.com/yugplat", false);
        addRepoRow(teamCard,
                "Recompa.app",
                es ? "Ficha del port y descargas directas para Android en Recompa."
                   : "Android port listing and direct updates on Recompa.",
                "https://recompa.app/port/pdg3android/", false);
        addRepoRow(teamCard,
                "Android Ports",
                es ? "Portal de puertos nativos para Android: ficha oficial de PDG3Android."
                   : "Android native ports catalog: official PDG3Android entry.",
                "https://www.androidports.games/game-details?recordId=28Qq21uTbRokCR", false);
        addRepoRow(teamCard,
                es ? "Gu\u00EDa de Obtainium \u00B7 Android Ports" : "Obtainium Guide \u00B7 Android Ports",
                es ? "C\u00F3mo recibir actualizaciones autom\u00E1ticas de PDG3Android con Obtainium."
                   : "How to track and install automatic PDG3Android updates with Obtainium.",
                "https://www.androidports.games/how-to-obtainium", false);
        mContentContainer.addView(teamCard);

        LinearLayout ossCard = makeRowCard();
        TextView rt = new TextView(this);
        rt.setText(es ? "Librer\u00EDas Open-Source Integradas" : "Integrated Open-Source Libraries");
        rt.setTextColor(COL_TEXT);
        rt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        rt.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        rt.setPadding(0, 0, 0, dp(2));
        ossCard.addView(rt);

        TextView rs = new TextView(this);
        rs.setText(es ? "Pulsa cualquier fila para abrir su repositorio oficial."
                      : "Tap any entry to open its official repository.");
        rs.setTextColor(COL_MUTED);
        rs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        rs.setPadding(0, 0, 0, dp(8));
        ossCard.addView(rs);

        addRepoRow(ossCard, "SDL2 & SDL_GameControllerDB", getString(R.string.repo_sdl_d),
                "https://github.com/libsdl-org/SDL", false);
        addRepoRow(ossCard, "SDL_GameControllerDB", getString(R.string.repo_gcdb_d),
                "https://github.com/mdqinc/SDL_GameControllerDB", false);
        addRepoRow(ossCard, "glslang \u00B7 SPIRV-Tools \u00B7 SPIRV-Cross", getString(R.string.repo_glsl_d),
                "https://github.com/KhronosGroup/glslang", false);
        addRepoRow(ossCard, "ps3libraries", getString(R.string.repo_ps3lib_d),
                "https://github.com/ps3dev/ps3libraries", false);
        addRepoRow(ossCard, "zlib & minimp3", getString(R.string.repo_zlib_d),
                "https://github.com/lieff/minimp3", false);
        mContentContainer.addView(ossCard);
    }

    private void buildInfoLegalCategory() {
        final boolean es = isSpanishUi();

        LinearLayout nonprofitCard = new LinearLayout(this);
        nonprofitCard.setOrientation(LinearLayout.VERTICAL);
        nonprofitCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        nonprofitCard.setBackground(ConsoleTheme.topAccentRect(mTheme.rowBg, COL_ACCENT2, COL_BORDER, dp(3), dp(1)));
        LinearLayout.LayoutParams npLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        npLp.bottomMargin = dp(8);

        TextView npTitle = new TextView(this);
        npTitle.setText(es ? "Proyecto Sin Fines de Lucro" : "Non-Profit Project");
        npTitle.setTextColor(COL_TEXT);
        npTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        npTitle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        npTitle.setPadding(0, 0, 0, dp(4));
        nonprofitCard.addView(npTitle);

        TextView npBody = new TextView(this);
        npBody.setText(es
                ? "PDG3Android es un proyecto independiente, gratuito y estrictamente sin fines de lucro desarrollado por xGowther2102 con fines educativos, de investigaci\u00F3n t\u00E9cnica y de preservaci\u00F3n.\n\n"
                  + "\u2022 No incluye ni distribuye archivos con copyright (sin ISO, actualizaciones PKG, DLCs, claves ni recursos del juego): cada usuario debe aportar su propia copia legal en /sdcard/Drakengard3/.\n"
                  + "\u2022 Cualquier apoyo recibido por Ko-fi o PayPal es estrictamente voluntario y no desbloquea funciones ni vende software o contenido del juego."
                : "PDG3Android is an independent, free, and strictly non-profit project developed by xGowther2102 for educational, technical research, and preservation purposes.\n\n"
                  + "\u2022 It includes and distributes NO copyrighted game files (no ISO, PKG updates, DLCs, keys, or game assets): users must supply their own legal copy in /sdcard/Drakengard3/.\n"
                  + "\u2022 Any support via Ko-fi or PayPal is strictly voluntary and does not sell software or unlock copyrighted content.");
        npBody.setTextColor(COL_TEXT);
        npBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        npBody.setLineSpacing(dp(2), 1.15f);
        nonprofitCard.addView(npBody);
        mContentContainer.addView(nonprofitCard, npLp);

        LinearLayout crCard = makeRowCard();
        TextView crTitle = new TextView(this);
        crTitle.setText(es ? "Copyright y Marcas Registradas" : "Copyright & Trademarks");
        crTitle.setTextColor(COL_TEXT);
        crTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        crTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        crTitle.setPadding(0, 0, 0, dp(4));
        crCard.addView(crTitle);

        TextView crBody = new TextView(this);
        crBody.setText(es
                ? "Drakengard 3 (Drag-On Dragoon 3), sus personajes, historia, m\u00FAsica oficial y marcas comerciales son propiedad de Square Enix Co., Ltd. y Access Games Inc. Este proyecto no est\u00E1 afiliado, patrocinado ni respaldado por Square Enix, Access Games ni Sony Interactive Entertainment."
                : "Drakengard 3 (Drag-On Dragoon 3), its characters, story, official soundtrack, and trademarks belong to Square Enix Co., Ltd. and Access Games Inc. This project is not affiliated with, sponsored, or endorsed by Square Enix, Access Games, or Sony Interactive Entertainment.");
        crBody.setTextColor(COL_MUTED);
        crBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        crBody.setLineSpacing(dp(2), 1.12f);
        crCard.addView(crBody);
        mContentContainer.addView(crCard);

        LinearLayout licCard = makeRowCard();
        TextView licTitle = new TextView(this);
        licTitle.setText(es ? "Autor\u00EDa, Contenido Original y Licencias" : "Authorship, Original Assets & Licenses");
        licTitle.setTextColor(COL_TEXT);
        licTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        licTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        licTitle.setPadding(0, 0, 0, dp(4));
        licCard.addView(licTitle);

        TextView licBody = new TextView(this);
        licBody.setText(es
                ? "\u00A9 2026 xGowther2102 \u00B7 PDG3Android.\n"
                  + "\u2022 La interfaz del launcher, herramientas integradas, efectos de sonido y pistas ambientales del men\u00FA son creaciones originales generadas para este proyecto.\n"
                  + "\u2022 El software se entrega \"tal cual\" (AS IS), sin garant\u00EDa expresa ni impl\u00EDcita.\n"
                  + "\u2022 Las bibliotecas open-source integradas (SDL2, glslang, SPIRV-Tools, SPIRV-Cross, zlib, minimp3) conservan sus respectivas licencias abiertas."
                : "\u00A9 2026 xGowther2102 \u00B7 PDG3Android.\n"
                  + "\u2022 The launcher interface, built-in utilities, UI sound effects, and launcher menu ambient tracks are original creations produced for this project.\n"
                  + "\u2022 Provided \"AS IS\", without warranty of any kind.\n"
                  + "\u2022 Integrated third-party open-source libraries (SDL2, glslang, SPIRV-Tools, SPIRV-Cross, zlib, minimp3) remain under their respective open licenses.");
        licBody.setTextColor(COL_MUTED);
        licBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        licBody.setLineSpacing(dp(2), 1.12f);
        licCard.addView(licBody);
        mContentContainer.addView(licCard);
    }

    private void addGlossaryShortcutRow(final int category) {
        final boolean es = isSpanishUi();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = dp(8);

        TextView hint = new TextView(this);
        hint.setText(es ? "\u00BFDudas sobre alguna opci\u00F3n o su impacto en FPS?"
                        : "Unsure what an option does or its FPS cost?");
        hint.setTextColor(COL_MUTED);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        row.addView(hint, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btn = makeActionButton(es ? "? Glosario" : "? Glossary");
        btn.setSingleLine(true);
        btn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            showGlossaryDialog(category);
        });
        row.addView(btn);
        mContentContainer.addView(row, rLp);
    }

    private void buildInfoGlossaryCategory() {
        final boolean es = isSpanishUi();
        addSectionHeader(es ? "Glosario de Gr\u00E1ficos y Escena" : "Graphics & Scene Glossary",
                es ? "Explicaci\u00F3n de cada ajuste y su impacto real en GPU, CPU, RAM y t\u00E9rmica."
                   : "What every option does and its real impact on GPU, CPU, RAM, and thermals.");

        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pLp.bottomMargin = dp(10);

        String[] labels = {
            es ? "Gr\u00E1ficos" : "Graphics",
            es ? "Escena UE3" : "UE3 Scene",
            es ? "Drivers/Shaders" : "Drivers/Shaders",
            es ? "Controles/Tools" : "Controls/Tools"
        };
        for (int i = 0; i < 4; i++) {
            final int cat = i;
            TextView p = new TextView(this);
            configureTogglePill(p, labels[i], mGlossaryCatFilter == cat);
            p.setPadding(dp(8), dp(6), dp(8), dp(6));
            p.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            p.setSingleLine(true);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 3) blp.rightMargin = dp(6);
            p.setOnClickListener(v -> {
                if (mGlossaryCatFilter != cat) {
                    mGlossaryCatFilter = cat;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    selectTabInternal(TAB_INFO, false);
                }
            });
            pills.addView(p, blp);
        }
        mContentContainer.addView(pills, pLp);
        mContentContainer.addView(GraphicsGlossary.buildGlossaryContent(this, mTheme, es, mGlossaryCatFilter));
    }

    private void showGlossaryDialog(final int initialCat) {
        final boolean es = isSpanishUi();
        final int[] curCat = { initialCat };

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, mTheme.borderStrong, dp(1), 0));

        box.addView(ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                es ? "GLOSARIO T\u00C9CNICO" : "SETTINGS GLOSSARY",
                GraphicsGlossary.categoryTitle(initialCat, es)));

        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setPadding(dp(12), dp(8), dp(12), dp(6));
        filterRow.setBackgroundColor(mTheme.rowBg);

        final ScrollView sv = new ScrollView(this);
        sv.setPadding(dp(12), dp(8), dp(12), dp(8));
        final TextView[] fBtns = new TextView[4];
        String[] labels = {
            es ? "Gr\u00E1ficos" : "Graphics",
            es ? "Escena UE3" : "UE3 Scene",
            es ? "Drivers/Shaders" : "Drivers/Shaders",
            es ? "Controles/Tools" : "Controls/Tools"
        };
        final Runnable refreshBody = () -> {
            sv.removeAllViews();
            View content = GraphicsGlossary.buildGlossaryContent(this, mTheme, es, curCat[0]);
            applyLauncherFont(content);
            sv.addView(content);
            sv.scrollTo(0, 0);
        };
        for (int i = 0; i < 4; i++) {
            final int cat = i;
            TextView b = new TextView(this);
            configureTogglePill(b, labels[i], curCat[0] == cat);
            b.setPadding(dp(6), dp(6), dp(6), dp(6));
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            b.setSingleLine(true);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 3) blp.rightMargin = dp(5);
            b.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                curCat[0] = cat;
                for (int k = 0; k < 4; k++) stylePill(fBtns[k], k == cat);
                refreshBody.run();
            });
            filterRow.addView(b, blp);
            fBtns[i] = b;
        }
        box.addView(filterRow);
        box.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        box.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        refreshBody.run();

        box.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.END);
        foot.setPadding(dp(12), dp(8), dp(12), dp(8));
        foot.setBackgroundColor(mTheme.panel);
        TextView btnClose = makeAccentButton(es ? "Cerrar" : "Close");
        foot.addView(btnClose);
        box.addView(foot);

        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        applyLauncherFont(box);
        btnClose.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            dlg.dismiss();
        });
        wireDialogGamepadFocus(dlg);
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            dlg.getWindow().setLayout(
                    Math.min(dp(640), (int) (dm.widthPixels * 0.92f)),
                    Math.min(dp(440), (int) (dm.heightPixels * 0.88f)));
        }
    }

    private void showQuickBackupsDialog() {
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
        final boolean es = isSpanishUi();
        final File[] backups = SaveBackupHelper.listQuickBackups(mBaseDir);
        if (backups.length == 0) {
            Toast.makeText(this,
                    es ? "No hay backups r\u00E1pidos en /sdcard/Drakengard3/backups todav\u00EDa."
                       : "No quick backups in /sdcard/Drakengard3/backups yet.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, mTheme.borderStrong, dp(1), 0));
        box.addView(ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                es ? "BACKUPS R\u00C1PIDOS" : "QUICK BACKUPS",
                backups.length + (es ? " guardados" : " snapshots")));

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(10), dp(12), dp(10));

        final AlertDialog[] dlgRef = { null };
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        for (final File bk : backups) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setBackground(ConsoleTheme.sharpRect(mTheme.rowBg, COL_BORDER, dp(1), 0));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView nTv = new TextView(this);
            nTv.setText(bk.getName());
            nTv.setTextColor(COL_TEXT);
            nTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            nTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            info.addView(nTv);

            TextView dTv = new TextView(this);
            dTv.setText(fmt.format(new Date(bk.lastModified())) + " \u00B7 " + formatBytes(bk.length()));
            dTv.setTextColor(COL_MUTED);
            dTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            info.addView(dTv);
            row.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView btnRest = makeAccentButton(es ? "Restaurar" : "Restore");
            btnRest.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                if (SaveBackupHelper.isGameProcessRunning(this)) {
                    Toast.makeText(this, getString(R.string.saves_import_running), Toast.LENGTH_LONG).show();
                    return;
                }
                mBgExec.execute(() -> {
                    SaveBackupHelper.Result res = SaveBackupHelper.restoreQuickBackup(this, mBaseDir, bk);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (dlgRef[0] != null) dlgRef[0].dismiss();
                        if (res.ok) {
                            selectTab(mActiveTab);
                            Toast.makeText(this, getString(R.string.saves_import_ok, res.fileCount), Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(this, getString(R.string.saves_import_err), Toast.LENGTH_LONG).show();
                        }
                    });
                });
            });
            row.addView(btnRest);
            list.addView(row, rlp);
        }
        sv.addView(list);
        box.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.END);
        foot.setPadding(dp(12), dp(8), dp(12), dp(8));
        foot.setBackgroundColor(mTheme.panel);
        TextView btnClose = makeActionButton(es ? "Cerrar" : "Close");
        foot.addView(btnClose);
        box.addView(foot);

        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        dlgRef[0] = dlg;
        applyLauncherFont(box);
        btnClose.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            dlg.dismiss();
        });
        wireDialogGamepadFocus(dlg);
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            dlg.getWindow().setLayout(
                    Math.min(dp(560), (int) (dm.widthPixels * 0.90f)),
                    Math.min(dp(390), (int) (dm.heightPixels * 0.85f)));
        }
    }

    private void openProfileExportPicker() {
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
        String ts = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, "PDG3-Profile-" + ts + ".ini");
        startActivityForResult(intent, REQ_EXPORT_PROFILE);
    }

    private void openProfileImportPicker() {
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQ_IMPORT_PROFILE);
    }

    private void addRepoRow(LinearLayout parent, String title, String desc, final String url, boolean primary) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(9), dp(12), dp(9));
        row.setBackground(primary
                ? ConsoleTheme.rippleTopAccentRect(mTheme.rowBg, COL_ACCENT2, COL_ACCENT, dp(2), dp(1))
                : ConsoleTheme.rippleSharp(mTheme.panelSolid, COL_BORDER, dp(1), 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        TextView tvT = new TextView(this);
        tvT.setText((primary ? "\u2605  " : "\u2022  ") + title);
        tvT.setTextColor(COL_TEXT);
        tvT.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
        tvT.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        left.addView(tvT);

        TextView tvD = new TextView(this);
        tvD.setText(desc);
        tvD.setTextColor(COL_MUTED);
        tvD.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        left.addView(tvD);

        TextView tvU = new TextView(this);
        tvU.setText(url);
        tvU.setTextColor(primary ? COL_ACCENT2 : COL_MUTED);
        tvU.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        tvU.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        tvU.setPadding(0, dp(2), 0, 0);
        left.addView(tvU);

        row.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(this);
        badge.setText(primary ? R.string.repo_badge_primary : R.string.repo_badge_open);
        badge.setTextColor(primary ? COL_INK : COL_TEXT);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        badge.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        badge.setPadding(dp(8), dp(4), dp(8), dp(4));
        badge.setBackground(primary
                ? ConsoleTheme.topAccentRect(COL_IVORY, COL_ACCENT2, 0x33000000, dp(2), dp(1))
                : ConsoleTheme.sharpRect(mTheme.rowBg, COL_BORDER, dp(1), 0));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.leftMargin = dp(10);
        row.addView(badge, bLp);

        row.setOnClickListener(v -> openExternalUrl(url));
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

    private void openShaderExportPicker() {
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
        String ts = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, "PDG3Android-Shaders-" + ts + ".zip");
        startActivityForResult(intent, REQ_EXPORT_SHADERS);
    }

    private void openShaderImportPicker() {
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
        if (SaveBackupHelper.isGameProcessRunning(this)) {
            Toast.makeText(this, getString(R.string.sys_cache_game_running), Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        startActivityForResult(intent, REQ_IMPORT_SHADERS);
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
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                filter[0] = idx;
                for (int k = 0; k < 3; k++) stylePill(fBtns[k], k == idx);
                rebuildList.run();
                applyGamepadFocusTree(listBox);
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

        AlertDialog trpDlg = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.trophy_dlg_title))
                .setView(root)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        wireDialogGamepadFocus(trpDlg);
        trpDlg.show();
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
        if (requestCode == REQ_EXPORT_SHADERS) {
            final boolean es = isSpanishUi();
            mBgExec.execute(() -> {
                int count = 0;
                boolean ok = false;
                try (OutputStream os = getContentResolver().openOutputStream(uri);
                     ZipOutputStream zos = os != null ? new ZipOutputStream(os) : null) {
                    if (zos != null) {
                        byte[] buf = new byte[16384];
                        File[] roots = {
                            new File(mBaseDir, "cache/guest"),
                            new File(mBaseDir, "cache/spirv")
                        };
                        String[] prefixes = { "guest/", "spirv/" };
                        for (int ri = 0; ri < roots.length; ri++) {
                            File dir = roots[ri];
                            File[] files = dir.isDirectory() ? dir.listFiles() : null;
                            if (files == null) continue;
                            for (File f : files) {
                                if (!f.isFile() || f.length() <= 0L) continue;
                                zos.putNextEntry(new ZipEntry(prefixes[ri] + f.getName()));
                                try (java.io.FileInputStream fis = new java.io.FileInputStream(f)) {
                                    int n;
                                    while ((n = fis.read(buf)) > 0) zos.write(buf, 0, n);
                                }
                                zos.closeEntry();
                                count++;
                            }
                        }
                        ok = count > 0;
                    }
                } catch (Throwable ignored) { ok = false; }
                final int fc = count;
                final boolean fOk = ok;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this,
                            fOk ? (es ? ("Pack de shaders exportado (" + fc + " archivos)") : ("Shader pack exported (" + fc + " files)"))
                                : (es ? "No hay shaders portables para exportar todavía." : "No portable shaders available to export yet."),
                            Toast.LENGTH_LONG).show();
                });
            });
            return;
        }
        if (requestCode == REQ_IMPORT_SHADERS) {
            final boolean es = isSpanishUi();
            mBgExec.execute(() -> {
                int count = 0;
                boolean ok = false;
                File cacheRoot = new File(mBaseDir, "cache");
                try (InputStream is = getContentResolver().openInputStream(uri);
                     ZipInputStream zis = is != null ? new ZipInputStream(is) : null) {
                    if (zis != null) {
                        byte[] buf = new byte[16384];
                        ZipEntry ze;
                        while ((ze = zis.getNextEntry()) != null) {
                            String name = ze.getName().replace('\\', '/');
                            if (ze.isDirectory() || name.contains("..")) continue;
                            if (!name.startsWith("guest/") && !name.startsWith("spirv/")) continue;
                            File out = new File(cacheRoot, name);
                            File parent = out.getParentFile();
                            if (parent != null && !parent.exists()) parent.mkdirs();
                            try (FileOutputStream fos = new FileOutputStream(out)) {
                                int n;
                                while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                            }
                            count++;
                        }
                        ok = count > 0;
                    }
                } catch (Throwable ignored) { ok = false; }
                final int fc = count;
                final boolean fOk = ok;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (fOk) {
                        mIni.set("DOD3_SHADER_PREWARM", "1");
                        refreshSettingsDetailPane(true);
                        Toast.makeText(this,
                                es ? ("Importados " + fc + " archivos de shaders (Pre-calentamiento activado)")
                                   : ("Imported " + fc + " shader files (Boot prewarm enabled)"),
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this,
                                es ? "ZIP inválido: debe contener guest/ o spirv/." : "Invalid ZIP: expected guest/ or spirv/ entries.",
                                Toast.LENGTH_LONG).show();
                    }
                });
            });
            return;
        }
        if (requestCode == REQ_EXPORT_PROFILE) {
            final boolean es = isSpanishUi();
            mBgExec.execute(() -> {
                boolean ok = false;
                File iniFile = new File(mBaseDir, "dod3.ini");
                if (iniFile.isFile()) {
                    try (java.io.FileInputStream fis = new java.io.FileInputStream(iniFile);
                         OutputStream os = getContentResolver().openOutputStream(uri)) {
                        if (os != null) {
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = fis.read(buf)) > 0) os.write(buf, 0, n);
                            ok = true;
                        }
                    } catch (Throwable ignored) { ok = false; }
                }
                final boolean fOk = ok;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this,
                            fOk ? (es ? "Perfil dod3.ini exportado." : "Profile dod3.ini exported.")
                                : (es ? "No se pudo exportar dod3.ini." : "Could not export dod3.ini."),
                            Toast.LENGTH_LONG).show();
                });
            });
            return;
        }
        if (requestCode == REQ_IMPORT_PROFILE) {
            final boolean es = isSpanishUi();
            mBgExec.execute(() -> {
                boolean ok = false;
                File iniFile = new File(mBaseDir, "dod3.ini");
                File tmp = new File(mBaseDir, "dod3.ini.import.tmp");
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    if (is != null) {
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int n, total = 0;
                        while ((n = is.read(buf)) > 0) {
                            total += n;
                            if (total > 512 * 1024) break;
                            baos.write(buf, 0, n);
                        }
                        String text = baos.toString("UTF-8");
                        if (text.contains("=") || text.contains("[") || text.contains("RSX_") || text.contains("DOD3_")) {
                            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                                fos.write(baos.toByteArray());
                            }
                            if (iniFile.exists()) iniFile.delete();
                            ok = tmp.renameTo(iniFile);
                        }
                    }
                } catch (Throwable ignored) { ok = false; }
                if (!ok && tmp.exists()) tmp.delete();
                final boolean fOk = ok;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (fOk) {
                        if (mIni != null) mIni.load();
                        selectTab(mActiveTab);
                        Toast.makeText(this,
                                es ? "Perfil importado correctamente." : "Profile imported successfully.",
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this,
                                es ? "Archivo de perfil (.ini) inv\u00E1lido." : "Invalid profile (.ini) file.",
                                Toast.LENGTH_LONG).show();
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
        ConsoleTheme.applyConsoleTypography(root);
    }

    private StateListDrawable makeFocusRingDrawable() {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(0x24FFFFFF);
        focused.setStroke(dp(2), COL_ACCENT2);
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[] { android.R.attr.state_focused }, focused);
        sld.addState(new int[0], new ColorDrawable(Color.TRANSPARENT));
        return sld;
    }

    private boolean hasClickableDescendant(ViewGroup vg) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (Boolean.TRUE.equals(c.getTag(TAG_NO_PAD_FOCUS))) continue;
            if (c.isClickable() || c instanceof CompoundButton || c instanceof SeekBar) {
                return true;
            }
            if (c instanceof ViewGroup && hasClickableDescendant((ViewGroup) c)) {
                return true;
            }
        }
        return false;
    }

    private void applyGamepadFocusTree(View root) {
        if (root == null) return;
        if (Boolean.TRUE.equals(root.getTag(TAG_NO_PAD_FOCUS))) {
            root.setFocusable(false);
            if (root instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) root;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    applyGamepadFocusTree(vg.getChildAt(i));
                }
            }
            return;
        }
        boolean isLeafInteractive = (root instanceof CompoundButton || root instanceof SeekBar)
                || (root.isClickable() && (!(root instanceof ViewGroup) || !hasClickableDescendant((ViewGroup) root)));
        if (isLeafInteractive && !Boolean.TRUE.equals(root.getTag(TAG_PAD_WIRED))) {
            root.setTag(TAG_PAD_WIRED, Boolean.TRUE);
            root.setFocusable(true);
            root.setFocusableInTouchMode(false);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && root.getForeground() == null) {
                root.setForeground(makeFocusRingDrawable());
            }
            final View.OnFocusChangeListener prev = root.getOnFocusChangeListener();
            root.setOnFocusChangeListener((v, hasFocus) -> {
                if (prev != null) prev.onFocusChange(v, hasFocus);
                if (hasFocus) {
                    long now = SystemClock.uptimeMillis();
                    if (!mSuppressFocusSfx && (now - mLastFocusSfxMs) > 70L) {
                        mLastFocusSfxMs = now;
                        UiSfxPlayer.play(LauncherActivity.this, UiSfxPlayer.Sfx.MOVE);
                    }
                    Rect r = new Rect(0, -dp(24), Math.max(1, v.getWidth()), Math.max(1, v.getHeight()) + dp(24));
                    v.requestRectangleOnScreen(r, false);
                    if (!(v instanceof SeekBar)) {
                        v.animate().scaleX(1.02f).scaleY(1.02f).setDuration(85L).start();
                    }
                } else if (!(v instanceof SeekBar)) {
                    v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(85L).start();
                }
            });
        }
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyGamepadFocusTree(vg.getChildAt(i));
            }
        }
    }

    private View findFirstFocusable(View root) {
        if (root == null || root.getVisibility() != View.VISIBLE || !root.isEnabled()) return null;
        if (root.isFocusable()
                && !Boolean.TRUE.equals(root.getTag(TAG_NO_PAD_FOCUS))
                && !(root instanceof ScrollView)
                && !(root instanceof HorizontalScrollView)
                && (root.isClickable() || root instanceof CompoundButton || root instanceof SeekBar)) {
            return root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findFirstFocusable(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void focusFirstIn(final View root) {
        if (root == null) return;
        View target = findFirstFocusable(root);
        if (target != null) {
            mSuppressFocusSfx = true;
            target.requestFocus();
            mSuppressFocusSfx = false;
        }
    }

    private boolean isDescendantOf(View child, View ancestor) {
        if (child == null || ancestor == null) return false;
        if (child == ancestor) return true;
        ViewParent p = child.getParent();
        while (p != null) {
            if (p == ancestor) return true;
            p = p.getParent();
        }
        return false;
    }

    private ScrollView findFirstVisibleScrollView(View root) {
        if (root == null || root.getVisibility() != View.VISIBLE) return null;
        if (root instanceof ScrollView) return (ScrollView) root;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                ScrollView sv = findFirstVisibleScrollView(vg.getChildAt(i));
                if (sv != null) return sv;
            }
        }
        return null;
    }

    private void scrollActivePaneBy(int dy) {
        if (dy == 0) return;
        View activeOverlay = getActiveOverlayView();
        ScrollView sv = null;
        if (activeOverlay != null) {
            sv = findFirstVisibleScrollView(activeOverlay);
        } else if (mActiveTab == TAB_SETTINGS && mSettingsDetailScroll != null) {
            sv = mSettingsDetailScroll;
        } else if (mCurrentSceneView != null) {
            sv = findFirstVisibleScrollView(mCurrentSceneView);
        }
        if (sv != null) {
            sv.smoothScrollBy(0, dy);
        }
    }

    private void wireDialogGamepadFocus(final AlertDialog dlg) {
        if (dlg == null) return;
        final Runnable initFocus = () -> {
            if (dlg.getWindow() == null) return;
            final View decor = dlg.getWindow().getDecorView();
            applyGamepadFocusTree(decor);
            if (mLastInputFromGamepad || !listConnectedControllers().isEmpty()) {
                decor.post(() -> focusFirstIn(decor));
            }
        };
        dlg.setOnShowListener(d -> initFocus.run());
        dlg.setOnKeyListener((d, keyCode, ev) -> {
            if (ev == null || ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (isGamepadOrDpadKey(keyCode)) mLastInputFromGamepad = true;
            if (keyCode == KeyEvent.KEYCODE_BUTTON_B) {
                UiSfxPlayer.play(LauncherActivity.this, UiSfxPlayer.Sfx.BACK);
                d.dismiss();
                return true;
            }
            View decor = dlg.getWindow() != null ? dlg.getWindow().getDecorView() : null;
            if (keyCode == KeyEvent.KEYCODE_BUTTON_A || keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                View f = dlg.getCurrentFocus();
                if (f != null) {
                    f.performClick();
                    return true;
                }
                if (decor != null) {
                    focusFirstIn(decor);
                    return true;
                }
            }
            if ((keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                    || keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
                    && dlg.getCurrentFocus() == null && decor != null) {
                focusFirstIn(decor);
                return true;
            }
            return false;
        });
        if (dlg.isShowing()) {
            initFocus.run();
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
        card.setBackground(ConsoleTheme.sharpRect(mTheme.rowBg, COL_BORDER, dp(1), 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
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
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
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
        p.setTextColor(active ? COL_INK : COL_MUTED);
        p.setBackground(active
                ? ConsoleTheme.rippleTopAccentRect(COL_IVORY, COL_ACCENT2, 0x33000000, dp(2), dp(1))
                : ConsoleTheme.rippleSharp(0xB4191922, COL_BORDER, dp(1), 0));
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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_OFF);
            stylePill(bOff, true);
            stylePill(bOn, false);
            cb.onToggle(false);
        });
        bOn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_ON);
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
        b.setTextColor(COL_TEXT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        b.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setBackground(ConsoleTheme.rippleSharp(0xCC22222C, COL_BORDER, dp(1), 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView makeAccentButton(String label) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(COL_INK);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        b.setTypeface(Typeface.SERIF, Typeface.BOLD);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setBackground(ConsoleTheme.rippleTopAccentRect(COL_IVORY, COL_ACCENT2, 0x33000000, dp(3), dp(1)));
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
        if (manual && mActiveTab == TAB_INFO) selectTabInternal(TAB_INFO, false);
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
                if (mActiveTab == TAB_INFO) selectTabInternal(TAB_INFO, false);
                if (res.ok && res.updateAvailable) {
                    UpdateNotifier.postUpdateNotification(this, res, mPrefs);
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
        sc.setBackground(ConsoleTheme.sharpRect(mTheme.bg, COL_BORDER, dp(1), 0));
        sc.setPadding(dp(12), dp(10), dp(12), dp(10));

        TextView notesTv = new TextView(this);
        float density = getResources().getDisplayMetrics().density;
        notesTv.setText(MarkdownRenderer.render(notes, density));
        notesTv.setTextColor(COL_TEXT);
        notesTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        notesTv.setLineSpacing(dp(2), 1.15f);
        notesTv.setLinkTextColor(COL_ACCENT2);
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
        box.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, mTheme.borderStrong, dp(1), 0));

        box.addView(ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                getString(R.string.upd_dlg_title).toUpperCase(Locale.ROOT),
                res.latestTag));

        LinearLayout subStrip = new LinearLayout(this);
        subStrip.setOrientation(LinearLayout.VERTICAL);
        subStrip.setPadding(dp(14), dp(8), dp(14), dp(8));
        subStrip.setBackgroundColor(mTheme.rowBg);

        TextView sub = new TextView(this);
        sub.setText(getString(R.string.upd_dlg_sub, getAppVersion(), res.latestTag));
        sub.setTextColor(COL_TEXT);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        sub.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        subStrip.addView(sub);

        TextView notesHdr = new TextView(this);
        notesHdr.setText(R.string.upd_dlg_whats_new_hdr);
        notesHdr.setTextColor(COL_MUTED);
        notesHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        notesHdr.setPadding(0, dp(2), 0, 0);
        subStrip.addView(notesHdr);
        box.addView(subStrip);

        box.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout notesWrap = new LinearLayout(this);
        notesWrap.setOrientation(LinearLayout.VERTICAL);
        notesWrap.setPadding(dp(14), dp(10), dp(14), dp(8));
        ScrollView sc = createReleaseNotesScrollView(res.notes);
        notesWrap.addView(sc, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView hint = new TextView(this);
        hint.setText(R.string.upd_dlg_later_hint);
        hint.setTextColor(COL_MUTED);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        hint.setPadding(0, dp(6), 0, 0);
        notesWrap.addView(hint);
        box.addView(notesWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        box.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btns.setPadding(dp(14), dp(9), dp(14), dp(9));
        btns.setBackgroundColor(mTheme.panel);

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
        btnLater.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            dialog.dismiss();
        });
        btnInstall.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            dialog.dismiss();
            startApkDownloadAndInstall(res);
        });
        dialog.setOnDismissListener(d -> mUpdateDialogShowing = false);
        wireDialogGamepadFocus(dialog);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int dlgW = Math.min(dp(590), (int) (dm.widthPixels * 0.90f));
            int dlgH = Math.min(dp(410), (int) (dm.heightPixels * 0.88f));
            dialog.getWindow().setLayout(dlgW, dlgH);
        }
    }

    private void showReleaseNotesDialog(final UpdateChecker.Result res) {
        if (res == null) return;
        boolean es = isSpanishUi();

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, mTheme.borderStrong, dp(1), 0));

        box.addView(ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                es ? "QU\u00C9 HAY DE NUEVO" : "WHAT'S NEW",
                res.latestTag));

        TextView subStrip = new TextView(this);
        if (res.releaseTitle != null && !res.releaseTitle.isEmpty() && !res.releaseTitle.equals(res.latestTag)) {
            subStrip.setText(res.releaseTitle);
        } else {
            subStrip.setText(R.string.upd_notes_sub_default);
        }
        subStrip.setTextColor(COL_MUTED);
        subStrip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        subStrip.setPadding(dp(14), dp(8), dp(14), dp(8));
        subStrip.setBackgroundColor(mTheme.rowBg);
        box.addView(subStrip);

        box.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout notesWrap = new LinearLayout(this);
        notesWrap.setOrientation(LinearLayout.VERTICAL);
        notesWrap.setPadding(dp(14), dp(10), dp(14), dp(10));
        ScrollView sc = createReleaseNotesScrollView(res.notes);
        notesWrap.addView(sc, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        box.addView(notesWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        box.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btns.setPadding(dp(14), dp(9), dp(14), dp(9));
        btns.setBackgroundColor(mTheme.panel);

        TextView btnClose = makeActionButton(getString(R.string.btn_close));
        btnClose.setSingleLine(true);
        btns.addView(btnClose);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(box)
                .create();
        btnClose.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            dialog.dismiss();
        });

        if (res.updateAvailable) {
            ((LinearLayout.LayoutParams) btnClose.getLayoutParams()).rightMargin = dp(8);
            TextView btnInstall = makeAccentButton(getString(
                    res.hasApkAsset ? R.string.upd_btn_dl_install : R.string.upd_btn_open_releases));
            btnInstall.setSingleLine(true);
            btnInstall.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                dialog.dismiss();
                startApkDownloadAndInstall(res);
            });
            btns.addView(btnInstall);
        }

        box.addView(btns);
        applyLauncherFont(box);
        wireDialogGamepadFocus(dialog);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int dlgW = Math.min(dp(590), (int) (dm.widthPixels * 0.90f));
            int dlgH = Math.min(dp(410), (int) (dm.heightPixels * 0.88f));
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
        box.setBackground(ConsoleTheme.sharpRect(mTheme.panelSolid, mTheme.borderStrong, dp(1), 0));

        box.addView(ConsoleTheme.buildIvoryHeader(
                this, mTheme,
                getString(R.string.upd_dl_title).toUpperCase(Locale.ROOT),
                res.latestTag));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView fileBadge = new TextView(this);
        fileBadge.setText(safeName);
        fileBadge.setTextColor(COL_TEXT);
        fileBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        fileBadge.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        fileBadge.setPadding(dp(10), dp(6), dp(10), dp(6));
        fileBadge.setBackground(ConsoleTheme.sharpRect(mTheme.rowBg, COL_BORDER, dp(1), 0));
        LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fbLp.bottomMargin = dp(10);
        body.addView(fileBadge, fbLp);

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        bar.setProgressTintList(ColorStateList.valueOf(COL_ACCENT2));
        bar.setIndeterminateTintList(ColorStateList.valueOf(COL_ACCENT2));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        barLp.bottomMargin = dp(8);
        body.addView(bar, barLp);

        TextView progressTv = new TextView(this);
        progressTv.setText(R.string.upd_dl_connecting);
        progressTv.setTextColor(COL_TEXT);
        progressTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        progressTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        body.addView(progressTv);
        box.addView(body);

        box.addView(ConsoleTheme.hairline(this, COL_BORDER),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btns.setPadding(dp(14), dp(9), dp(14), dp(9));
        btns.setBackgroundColor(mTheme.panel);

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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            mUpdateDownloadCancelled = true;
            btnCancel.setEnabled(false);
            progressTv.setText(R.string.upd_dl_cancelling);
        });
        wireDialogGamepadFocus(dlg);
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
                File downloaded = UpdateChecker.downloadApk(
                        this, res.downloadUrl, destFile,
                        res.apkSizeBytes, res.apkSha256,
                        new UpdateChecker.DownloadListener() {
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
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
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
        btnSave.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            mBgExec.execute(() -> {
                File saved = CrashReporter.saveReportToTxt(this, mBaseDir, report, "crash");
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (saved != null) {
                        Toast.makeText(this, getString(R.string.toast_saved_to, saved.getAbsolutePath()), Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, getString(R.string.crash_toast_save_fail), Toast.LENGTH_LONG).show();
                    }
                });
            });
        });
        btns.addView(btnSave);

        TextView btnClose = makeAccentButton(getString(R.string.btn_close));
        btnClose.setSingleLine(true);
        btns.addView(btnClose);
        box.addView(btns, btnBarLp);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(box)
                .create();
        applyLauncherFont(box);
        btnClose.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            dialog.dismiss();
        });
        dialog.setOnDismissListener(d -> {
            mCrashDialogShowing = false;
            if (requireAck) CrashReporter.acknowledgeCrash(this, exitTs);
        });
        wireDialogGamepadFocus(dialog);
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
        i.putExtra("turnip_noubwc", mPrefs.getBoolean(DriverManager.PREF_TURNIP_NOUBWC, false));
        MenuBgmPlayer.stopAndRelease();
        startActivity(i);
    }
}
