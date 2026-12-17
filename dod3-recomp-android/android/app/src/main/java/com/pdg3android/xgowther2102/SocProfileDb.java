package com.pdg3android.xgowther2102;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.opengl.GLES20;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLContext;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.egl.EGLSurface;

/**
 * Hardware-backed SoC / GPU / RAM profile database loaded from assets/soc_profiles.json.
 * Matches Vulkan vendorID/deviceID (from cache/last_vk_driver.txt), exact GL_RENDERER /
 * kgsl gpu_model names, Build.SOC_MODEL, and real /proc/meminfo RAM bounds.
 */
final class SocProfileDb {

    private static final Pattern VK_ID_PAT = Pattern.compile(
            "\\|\\s*([^|(]+?)\\s*\\(0x([0-9A-Fa-f]+)(?::0x([0-9A-Fa-f]+))?");

    private static volatile JSONObject sCachedDb;
    private static volatile String sCachedGlRenderer;
    private static volatile String sCachedGlVendor;
    private static volatile String sCachedGlVersion;
    private static volatile boolean sGlProbed = false;

    private SocProfileDb() {}

    static final class HardwareInfo {
        String deviceModel = "";
        String socModel = "";
        String gpuName = "";
        String gpuVendorName = "";
        String glVersion = "";
        int vendorId = 0;
        int deviceId = 0;
        int cpuCores = 0;
        String cpuFreqSummary = "";
        long totalRamMb = 0L;
        long availRamMb = 0L;
        long swapTotalMb = 0L;
        boolean lowMemory = false;
        String displayInfo = "";
        String thermalState = "";
        float batteryTempC = -1f;
        long storageFreeMb = 0L;
        long storageTotalMb = 0L;

        String formatIds() {
            if (vendorId == 0) return "";
            if (deviceId != 0) {
                return String.format(Locale.US, "0x%04X:0x%08X", vendorId, deviceId);
            }
            return String.format(Locale.US, "0x%04X", vendorId);
        }

        String formatRam(boolean es) {
            if (totalRamMb <= 0L) return es ? "RAM desconocida" : "Unknown RAM";
            double totalGb = totalRamMb / 1024.0;
            if (availRamMb > 0L) {
                double availGb = availRamMb / 1024.0;
                return String.format(Locale.US, "%.1f GB (%.1f GB %s)",
                        totalGb, availGb, es ? "libre" : "free");
            }
            return String.format(Locale.US, "%.1f GB RAM", totalGb);
        }
    }

    static final class Profile {
        String id = "";
        String name = "";
        int tier = 1;
        String basePresetId = "medium";
        String scale = "0.75";
        String dynMin = "0.6";
        String fps = "60";
        String fsr = "3";
        String fsrSharp = "0.7";
        String aniso = "4";
        String shadows = "";
        String texQuality = "";
        boolean lowRam = false;
        String summaryEs = "";
        String summaryEn = "";
        String matchSource = "ram_fallback";
        boolean ramClamped = false;
        HardwareInfo hw = new HardwareInfo();
    }

    static HardwareInfo probeHardware(Context ctx, File baseDir) {
        HardwareInfo hw = new HardwareInfo();

        // 1. Real RAM from /proc/meminfo (exact KiB), with ActivityManager fallback
        readProcMeminfo(hw);
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                hw.lowMemory = mi.lowMemory;
                if (hw.totalRamMb <= 0L && mi.totalMem > 0L) {
                    hw.totalRamMb = mi.totalMem / (1024L * 1024L);
                }
                if (hw.availRamMb <= 0L && mi.availMem > 0L) {
                    hw.availRamMb = mi.availMem / (1024L * 1024L);
                }
            }
        } catch (Throwable ignored) {}

        // 2. SoC Model (API 31+) + fallback BOARD/HARDWARE
        String soc = "";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Build.SOC_MODEL != null) {
            soc = Build.SOC_MODEL.trim();
        }
        if (soc.isEmpty() || "unknown".equalsIgnoreCase(soc)) {
            soc = (Build.BOARD != null && !Build.BOARD.isEmpty()) ? Build.BOARD.trim() : Build.HARDWARE;
        }
        hw.socModel = (soc != null && !soc.isEmpty()) ? soc : "ARM64";

        // 3. Vulkan deviceName + vendorID + deviceID from last_vk_driver.txt (written at game boot)
        if (baseDir != null) {
            String vkTxt = readSmallText(new File(baseDir, "cache/last_vk_driver.txt"), 1024);
            if (!vkTxt.isEmpty()) {
                Matcher m = VK_ID_PAT.matcher(vkTxt);
                if (m.find()) {
                    String gName = m.group(1) != null ? m.group(1).trim() : "";
                    if (!gName.isEmpty()) hw.gpuName = gName;
                    hw.vendorId = parseHexInt(m.group(2));
                    if (m.group(3) != null) {
                        hw.deviceId = parseHexInt(m.group(3));
                    }
                }
            }
        }

        // 4. Exact GL_RENDERER / GL_VENDOR / GL_VERSION probe (cached once per process)
        probeGlStringsOnce();
        if (hw.gpuName.isEmpty() && sCachedGlRenderer != null && !sCachedGlRenderer.isEmpty()) {
            hw.gpuName = sCachedGlRenderer;
        }
        if (sCachedGlVersion != null && !sCachedGlVersion.isEmpty()) {
            hw.glVersion = sCachedGlVersion;
        }

        // 4b. Device model, CPU cores & cluster max frequencies, Display, Thermal, Battery, Storage
        String mfg = Build.MANUFACTURER != null ? Build.MANUFACTURER.trim() : "";
        String mdl = Build.MODEL != null ? Build.MODEL.trim() : "";
        String dev = Build.DEVICE != null ? Build.DEVICE.trim() : "";
        String brandMdl = (!mfg.isEmpty() && !mdl.toLowerCase(Locale.ROOT).startsWith(mfg.toLowerCase(Locale.ROOT)))
                ? (mfg + " " + mdl) : mdl;
        hw.deviceModel = dev.isEmpty() ? brandMdl : (brandMdl + " (" + dev + ")");
        hw.cpuCores = Runtime.getRuntime().availableProcessors();
        hw.cpuFreqSummary = readCpuClusterSummary(hw.cpuCores);
        probeDisplayInfo(ctx, hw);
        probeThermalAndBattery(ctx, hw);
        if (baseDir != null && baseDir.exists()) {
            hw.storageFreeMb = baseDir.getUsableSpace() / (1024L * 1024L);
            hw.storageTotalMb = baseDir.getTotalSpace() / (1024L * 1024L);
        }

        // 5. Sysfs / DriverManager fallback
        DriverManager.GpuEnvironment env = DriverManager.detectGpuEnvironment(baseDir);
        if (hw.gpuName.isEmpty() && env.gpuModel != null && !env.gpuModel.isEmpty()) {
            hw.gpuName = env.gpuModel;
        }
        if (hw.gpuName.isEmpty()) {
            hw.gpuName = env.isAdreno ? "Adreno" : (env.isMali ? "Mali" : "Vulkan GPU");
        }

        // 6. Infer vendorId from GL_VENDOR / GPU name if last_vk_driver.txt hasn't been written yet
        if (hw.vendorId == 0) {
            String vSig = ((sCachedGlVendor != null ? sCachedGlVendor : "") + " " + hw.gpuName).toUpperCase(Locale.ROOT);
            if (vSig.contains("QUALCOMM") || vSig.contains("ADRENO") || vSig.contains("TURNIP")) {
                hw.vendorId = 0x5143;
            } else if (vSig.contains("ARM") || vSig.contains("MALI") || vSig.contains("IMMORTALIS")) {
                hw.vendorId = 0x13B5;
            } else if (vSig.contains("SAMSUNG") || vSig.contains("XCLIPSE")) {
                hw.vendorId = 0x144D;
            } else if (vSig.contains("IMAGINATION") || vSig.contains("POWERVR") || vSig.contains("IMG ")) {
                hw.vendorId = 0x1010;
            } else if (vSig.contains("HUAWEI") || vSig.contains("HISILICON") || vSig.contains("MALEOON")) {
                hw.vendorId = 0x19E5;
            } else if (vSig.contains("NVIDIA")) {
                hw.vendorId = 0x10DE;
            } else if (vSig.contains("AMD") || vSig.contains("RADEON")) {
                hw.vendorId = 0x1002;
            }
        }
        return hw;
    }

    static Profile resolve(Context ctx, File baseDir) {
        HardwareInfo hw = probeHardware(ctx, baseDir);
        JSONObject db = loadDb(ctx);
        if (db == null) {
            Profile p = new Profile();
            p.hw = hw;
            applyRamGuardrail(p);
            return p;
        }

        JSONObject vendors = db.optJSONObject("vendors");
        if (vendors != null && hw.vendorId != 0) {
            String keyUpper = String.format(Locale.US, "0x%04X", hw.vendorId);
            hw.gpuVendorName = vendors.optString(keyUpper, "");
        }

        JSONArray profiles = db.optJSONArray("profiles");
        JSONObject matched = null;
        String matchSrc = "ram_fallback";

        // 1. Exact Vulkan vendorId + deviceId match
        if (profiles != null && hw.vendorId != 0 && hw.deviceId != 0) {
            for (int i = 0; i < profiles.length(); i++) {
                JSONObject obj = profiles.optJSONObject(i);
                if (obj == null) continue;
                int vId = parseHexInt(obj.optString("vendorId", ""));
                if (vId != hw.vendorId) continue;
                JSONArray dIds = obj.optJSONArray("deviceIds");
                if (dIds == null) continue;
                for (int j = 0; j < dIds.length(); j++) {
                    if (parseHexInt(dIds.optString(j, "")) == hw.deviceId) {
                        matched = obj;
                        matchSrc = "vk_id";
                        break;
                    }
                }
                if (matched != null) break;
            }
        }

        // 1b. Silicon-stepping mask match for ARM Mali (bits 31..16) and Qualcomm Adreno (bits 31..8)
        if (matched == null && profiles != null && hw.deviceId != 0
                && (hw.vendorId == 0x13B5 || hw.vendorId == 0x5143)) {
            int mask = (hw.vendorId == 0x13B5) ? 0xFFFF0000 : 0xFFFFFF00;
            for (int i = 0; i < profiles.length(); i++) {
                JSONObject obj = profiles.optJSONObject(i);
                if (obj == null) continue;
                int vId = parseHexInt(obj.optString("vendorId", ""));
                if (vId != hw.vendorId) continue;
                JSONArray dIds = obj.optJSONArray("deviceIds");
                if (dIds == null) continue;
                for (int j = 0; j < dIds.length(); j++) {
                    int candId = parseHexInt(dIds.optString(j, ""));
                    if (candId != 0 && (candId & mask) == (hw.deviceId & mask)) {
                        matched = obj;
                        matchSrc = "vk_id_mask";
                        break;
                    }
                }
                if (matched != null) break;
            }
        }

        // 2. Exact GPU name match (longest substring wins)
        if (matched == null && profiles != null && !hw.gpuName.isEmpty()) {
            String gpuU = hw.gpuName.toUpperCase(Locale.ROOT);
            int bestLen = 0;
            for (int i = 0; i < profiles.length(); i++) {
                JSONObject obj = profiles.optJSONObject(i);
                if (obj == null) continue;
                int vId = parseHexInt(obj.optString("vendorId", ""));
                if (hw.vendorId != 0 && vId != 0 && vId != hw.vendorId) continue;
                JSONArray names = obj.optJSONArray("gpuNames");
                if (names == null) continue;
                for (int j = 0; j < names.length(); j++) {
                    String cand = names.optString(j, "").trim().toUpperCase(Locale.ROOT);
                    if (!cand.isEmpty() && gpuU.contains(cand) && cand.length() > bestLen) {
                        bestLen = cand.length();
                        matched = obj;
                        matchSrc = "gpu_name";
                    }
                }
            }
        }

        // 3. Build.SOC_MODEL / BOARD / HARDWARE match
        if (matched == null && profiles != null) {
            String socSig = (hw.socModel + " "
                    + (Build.BOARD != null ? Build.BOARD : "") + " "
                    + (Build.HARDWARE != null ? Build.HARDWARE : "")).toUpperCase(Locale.ROOT);
            for (int i = 0; i < profiles.length(); i++) {
                JSONObject obj = profiles.optJSONObject(i);
                if (obj == null) continue;
                JSONArray socs = obj.optJSONArray("socModels");
                if (socs == null) continue;
                for (int j = 0; j < socs.length(); j++) {
                    String sCand = socs.optString(j, "").trim().toUpperCase(Locale.ROOT);
                    if (!sCand.isEmpty() && socSig.contains(sCand)) {
                        matched = obj;
                        matchSrc = "soc_model";
                        break;
                    }
                }
                if (matched != null) break;
            }
        }

        // 1b. Silicon-stepping mask match for ARM Mali (bits 31..16) and Qualcomm Adreno (bits 31..8)
        if (matched == null && profiles != null && hw.deviceId != 0
                && (hw.vendorId == 0x13B5 || hw.vendorId == 0x5143)) {
            int mask = (hw.vendorId == 0x13B5) ? 0xFFFF0000 : 0xFFFFFF00;
            for (int i = 0; i < profiles.length(); i++) {
                JSONObject obj = profiles.optJSONObject(i);
                if (obj == null) continue;
                int vId = parseHexInt(obj.optString("vendorId", ""));
                if (vId != hw.vendorId) continue;
                JSONArray dIds = obj.optJSONArray("deviceIds");
                if (dIds == null) continue;
                for (int j = 0; j < dIds.length(); j++) {
                    int candId = parseHexInt(dIds.optString(j, ""));
                    if (candId != 0 && (candId & mask) == (hw.deviceId & mask)) {
                        matched = obj;
                        matchSrc = "vk_id_mask";
                        break;
                    }
                }
                if (matched != null) break;
            }
        }

        // 4. RAM-based fallback
        if (matched == null) {
            JSONArray fallbacks = db.optJSONArray("fallbacks");
            if (fallbacks != null) {
                long ramMb = hw.totalRamMb > 0L ? hw.totalRamMb : 8192L;
                for (int i = 0; i < fallbacks.length(); i++) {
                    JSONObject fb = fallbacks.optJSONObject(i);
                    if (fb == null) continue;
                    if (ramMb <= fb.optLong("maxRamMb", 999999L)) {
                        matched = fb;
                        break;
                    }
                }
            }
        }

        Profile p = fromJson(matched);
        p.hw = hw;
        p.matchSource = matchSrc;
        applyRamGuardrail(p);
        return p;
    }

    private static void applyRamGuardrail(Profile p) {
        if (p.hw.totalRamMb > 0L && p.hw.totalRamMb <= 6500L && !p.lowRam) {
            p.lowRam = true;
            p.basePresetId = "low_ram_6gb";
            p.texQuality = "low";
            p.dynMin = "0.5";
            if ("1".equals(p.scale) || "1.25".equals(p.scale) || "1.5".equals(p.scale)) {
                p.scale = "0.67";
            }
            p.ramClamped = true;
            p.summaryEs += " (Ajustado a ≤6 GB RAM)";
            p.summaryEn += " (Clamped for ≤6 GB RAM)";
        }
    }

    private static Profile fromJson(JSONObject o) {
        Profile p = new Profile();
        if (o == null) return p;
        p.id = o.optString("id", "custom");
        p.name = o.optString("name", "");
        p.tier = o.optInt("tier", 1);
        p.basePresetId = o.optString("basePresetId", "medium");
        p.scale = o.optString("scale", "0.75");
        p.dynMin = o.optString("dynMin", "0.6");
        p.fps = o.optString("fps", "60");
        p.fsr = o.optString("fsr", "3");
        p.fsrSharp = o.optString("fsrSharp", "0.7");
        p.aniso = o.optString("aniso", "4");
        p.shadows = o.optString("shadows", "");
        p.texQuality = o.optString("texQuality", "");
        p.lowRam = o.optBoolean("lowRam", false);
        p.summaryEs = o.optString("summaryEs", "");
        p.summaryEn = o.optString("summaryEn", "");
        return p;
    }

    private static JSONObject loadDb(Context ctx) {
        if (sCachedDb != null) return sCachedDb;
        try (InputStream is = ctx.getAssets().open("soc_profiles.json");
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            sCachedDb = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
        } catch (Throwable ignored) {}
        return sCachedDb;
    }

    private static void readProcMeminfo(HardwareInfo hw) {
        File f = new File("/proc/meminfo");
        if (!f.canRead()) return;
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            int found = 0;
            while ((line = br.readLine()) != null && found < 3) {
                if (line.startsWith("MemTotal:")) {
                    hw.totalRamMb = parseMeminfoKb(line) / 1024L;
                    found++;
                } else if (line.startsWith("MemAvailable:")) {
                    hw.availRamMb = parseMeminfoKb(line) / 1024L;
                    found++;
                } else if (line.startsWith("SwapTotal:")) {
                    hw.swapTotalMb = parseMeminfoKb(line) / 1024L;
                    found++;
                }
            }
        } catch (Throwable ignored) {}
    }

    private static String readCpuClusterSummary(int cores) {
        if (cores <= 0) return "";
        Map<Long, Integer> freqCounts = new TreeMap<>(Collections.reverseOrder());
        for (int i = 0; i < Math.min(cores, 16); i++) {
            String path = "/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq";
            String txt = readSmallText(new File(path), 64);
            if (txt.isEmpty()) continue;
            try {
                long khz = Long.parseLong(txt.trim());
                if (khz > 0L) {
                    Integer prev = freqCounts.get(khz);
                    freqCounts.put(khz, prev == null ? 1 : prev + 1);
                }
            } catch (NumberFormatException ignored) {}
        }
        if (freqCounts.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Long, Integer> e : freqCounts.entrySet()) {
            if (sb.length() > 0) sb.append(" + ");
            sb.append(e.getValue()).append("×")
              .append(String.format(Locale.US, "%.2f GHz", e.getKey() / 1_000_000.0));
        }
        return sb.toString();
    }

    private static void probeDisplayInfo(Context ctx, HardwareInfo hw) {
        try {
            WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) return;
            Display d = wm.getDefaultDisplay();
            if (d == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Display.Mode m = d.getMode();
                if (m != null) {
                    int w = Math.max(m.getPhysicalWidth(), m.getPhysicalHeight());
                    int h = Math.min(m.getPhysicalWidth(), m.getPhysicalHeight());
                    hw.displayInfo = String.format(Locale.US, "%d×%d @ %.0f Hz", w, h, m.getRefreshRate());
                    return;
                }
            }
            DisplayMetrics dm = new DisplayMetrics();
            d.getRealMetrics(dm);
            int w = Math.max(dm.widthPixels, dm.heightPixels);
            int h = Math.min(dm.widthPixels, dm.heightPixels);
            hw.displayInfo = String.format(Locale.US, "%d×%d @ %.0f Hz", w, h, d.getRefreshRate());
        } catch (Throwable ignored) {}
    }

    private static void probeThermalAndBattery(Context ctx, HardwareInfo hw) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    int st = pm.getCurrentThermalStatus();
                    if (st == PowerManager.THERMAL_STATUS_NONE) hw.thermalState = "Normal (0)";
                    else if (st == PowerManager.THERMAL_STATUS_LIGHT) hw.thermalState = "Light (1)";
                    else if (st == PowerManager.THERMAL_STATUS_MODERATE) hw.thermalState = "Moderate (2)";
                    else if (st == PowerManager.THERMAL_STATUS_SEVERE) hw.thermalState = "Severe (3)";
                    else if (st == PowerManager.THERMAL_STATUS_CRITICAL) hw.thermalState = "Critical (4)";
                    else hw.thermalState = "Status " + st;
                }
            } catch (Throwable ignored) {}
        }
        try {
            Intent bat = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bat != null) {
                int tempTenths = bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                if (tempTenths > 0) hw.batteryTempC = tempTenths / 10.0f;
            }
        } catch (Throwable ignored) {}
    }

    private static long parseMeminfoKb(String line) {
        int colon = line.indexOf(':');
        if (colon < 0) return 0L;
        String rest = line.substring(colon + 1).trim();
        int sp = rest.indexOf(' ');
        if (sp > 0) rest = rest.substring(0, sp);
        try {
            return Long.parseLong(rest);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static void probeGlStringsOnce() {
        if (sGlProbed) return;
        sGlProbed = true;
        EGL10 egl = null;
        EGLDisplay dpy = EGL10.EGL_NO_DISPLAY;
        EGLSurface surf = EGL10.EGL_NO_SURFACE;
        EGLContext ctx = EGL10.EGL_NO_CONTEXT;
        try {
            egl = (EGL10) EGLContext.getEGL();
            dpy = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY);
            if (dpy == EGL10.EGL_NO_DISPLAY) return;
            int[] ver = new int[2];
            if (!egl.eglInitialize(dpy, ver)) return;
            int[] cfgSpec = {
                    EGL10.EGL_SURFACE_TYPE, EGL10.EGL_PBUFFER_BIT,
                    EGL10.EGL_RENDERABLE_TYPE, 4,
                    EGL10.EGL_NONE
            };
            EGLConfig[] cfgs = new EGLConfig[1];
            int[] num = new int[1];
            if (!egl.eglChooseConfig(dpy, cfgSpec, cfgs, 1, num) || num[0] <= 0) return;
            int[] ctxAttr = { 0x3098, 2, EGL10.EGL_NONE };
            ctx = egl.eglCreateContext(dpy, cfgs[0], EGL10.EGL_NO_CONTEXT, ctxAttr);
            if (ctx == null || ctx == EGL10.EGL_NO_CONTEXT) return;
            int[] sAttr = { EGL10.EGL_WIDTH, 1, EGL10.EGL_HEIGHT, 1, EGL10.EGL_NONE };
            surf = egl.eglCreatePbufferSurface(dpy, cfgs[0], sAttr);
            if (surf == null || surf == EGL10.EGL_NO_SURFACE) return;
            if (!egl.eglMakeCurrent(dpy, surf, surf, ctx)) return;
            sCachedGlRenderer = GLES20.glGetString(GLES20.GL_RENDERER);
            sCachedGlVendor = GLES20.glGetString(GLES20.GL_VENDOR);
            sCachedGlVersion = GLES20.glGetString(GLES20.GL_VERSION);
        } catch (Throwable ignored) {
        } finally {
            if (egl != null && dpy != EGL10.EGL_NO_DISPLAY) {
                try {
                    egl.eglMakeCurrent(dpy, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT);
                    if (surf != EGL10.EGL_NO_SURFACE) egl.eglDestroySurface(dpy, surf);
                    if (ctx != EGL10.EGL_NO_CONTEXT) egl.eglDestroyContext(dpy, ctx);
                    egl.eglTerminate(dpy);
                } catch (Throwable ignored) {}
            }
        }
    }

    private static int parseHexInt(String raw) {
        if (raw == null) return 0;
        String s = raw.trim();
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        if (s.isEmpty()) return 0;
        try {
            return (int) Long.parseLong(s, 16);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String readSmallText(File f, int maxBytes) {
        if (f == null || !f.isFile()) return "";
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] b = new byte[maxBytes];
            int n = fis.read(b);
            if (n <= 0) return "";
            return new String(b, 0, n, StandardCharsets.UTF_8).trim();
        } catch (Throwable ignored) {
            return "";
        }
    }
}
