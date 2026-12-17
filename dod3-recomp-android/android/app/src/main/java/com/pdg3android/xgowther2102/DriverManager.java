package com.pdg3android.xgowther2102;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Manages Adrenotools / Mesa Turnip custom Vulkan driver packages inside
 * internal app storage (filesDir/gpu_drivers/) as required by Android W^X.
 */
public final class DriverManager {

    public static final String PREF_DRIVER_ID     = "custom_driver_id";
    public static final String PREF_ADRENO_TURBO  = "adreno_turbo_mode";
    public static final String PREF_TURNIP_SYSMEM = "turnip_sysmem_mode";
    public static final String PREF_TURNIP_NOUBWC = "turnip_noubwc_mode";
    public static final String ID_SYSTEM          = "system";

    private static final String DIR_DRIVERS      = "gpu_drivers";
    private static final String FILE_PROBE_LOCK  = "driver_probe.lock";

    public static final class DriverInfo {
        public String id;
        public String name;
        public String driverVersion;
        public String vendor;
        public String author;
        public String description;
        public String libraryName;
        public int minApi;
        public File dir;
        public long installedAtMs;
        public int soCount;
    }

    public static final class ImportResult {
        public boolean ok;
        public DriverInfo driver;
        public String errorKey = ""; // "io", "meta", "api", "elf", "no_so", "invalid"
        public int requiredApi;
    }

    public static final class GpuEnvironment {
        public boolean isAdreno;
        public boolean isMali;
        public String gpuModel = "";
        public String vulkanHal = "";
        public String lastActiveInfo = "";
    }

    private DriverManager() {}

    public static File getDriversRoot(Context ctx) {
        return new File(ctx.getFilesDir(), DIR_DRIVERS);
    }

    public static File getProbeLockFile(Context ctx) {
        return new File(ctx.getFilesDir(), FILE_PROBE_LOCK);
    }

    public static File getTmpLibDir(Context ctx) {
        return new File(ctx.getCacheDir(), "adrenotools_tmp");
    }

    public static String getSelectedDriverId(SharedPreferences prefs) {
        if (prefs == null) return ID_SYSTEM;
        String v = prefs.getString(PREF_DRIVER_ID, ID_SYSTEM);
        return (v == null || v.trim().isEmpty()) ? ID_SYSTEM : v.trim();
    }

    public static DriverInfo findDriverById(Context ctx, String id) {
        if (id == null || id.isEmpty() || ID_SYSTEM.equals(id)) return null;
        for (DriverInfo d : listDrivers(ctx)) {
            if (id.equals(d.id)) return d;
        }
        return null;
    }

    public static List<DriverInfo> listDrivers(Context ctx) {
        List<DriverInfo> out = new ArrayList<>();
        File root = getDriversRoot(ctx);
        if (!root.isDirectory()) return out;
        File[] dirs = root.listFiles();
        if (dirs == null) return out;
        for (File dir : dirs) {
            if (!dir.isDirectory() || dir.getName().startsWith(".tmp_")) continue;
            DriverInfo info = readDriverDir(dir);
            if (info != null) out.add(info);
        }
        Collections.sort(out, Comparator.comparing((DriverInfo d) -> d.name.toLowerCase(Locale.ROOT)));
        return out;
    }

    public static ImportResult importZip(Context ctx, Uri uri) {
        ImportResult res = new ImportResult();
        if (ctx == null || uri == null) {
            res.errorKey = "io";
            return res;
        }

        File root = getDriversRoot(ctx);
        if (!root.exists() && !root.mkdirs()) {
            res.errorKey = "io";
            return res;
        }

        File stage = new File(root, ".tmp_" + System.currentTimeMillis());
        if (!stage.mkdirs()) {
            res.errorKey = "io";
            return res;
        }

        boolean keepStage = false;
        try {
            String metaJsonText = null;
            int soCount = 0;

            try (InputStream raw = ctx.getContentResolver().openInputStream(uri);
                 ZipInputStream zis = raw != null ? new ZipInputStream(new BufferedInputStream(raw)) : null) {
                if (zis == null) {
                    res.errorKey = "io";
                    return res;
                }
                ZipEntry entry;
                byte[] buf = new byte[64 * 1024];
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    String entryName = entry.getName().replace('\\', '/');
                    while (entryName.startsWith("/")) entryName = entryName.substring(1);
                    if (entryName.isEmpty() || entryName.contains("..")) {
                        res.errorKey = "invalid";
                        return res;
                    }
                    String baseName = new File(entryName).getName();
                    if (baseName.isEmpty()) continue;

                    if ("meta.json".equalsIgnoreCase(baseName) && metaJsonText == null) {
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        int n;
                        while ((n = zis.read(buf)) > 0) {
                            if (baos.size() + n > 512 * 1024) break;
                            baos.write(buf, 0, n);
                        }
                        metaJsonText = new String(baos.toByteArray(), StandardCharsets.UTF_8);
                        File mf = new File(stage, "meta.json");
                        try (FileOutputStream fos = new FileOutputStream(mf)) {
                            fos.write(baos.toByteArray());
                        }
                    } else if (baseName.toLowerCase(Locale.ROOT).endsWith(".so")) {
                        File outSo = new File(stage, baseName);
                        String stageCanon = stage.getCanonicalPath() + File.separator;
                        if (!outSo.getCanonicalPath().startsWith(stageCanon)) {
                            res.errorKey = "invalid";
                            return res;
                        }
                        try (FileOutputStream fos = new FileOutputStream(outSo)) {
                            int n;
                            while ((n = zis.read(buf)) > 0) {
                                fos.write(buf, 0, n);
                            }
                        }
                        outSo.setReadable(true, false);
                        outSo.setExecutable(true, false);
                        soCount++;
                    }
                }
            }

            if (metaJsonText == null || metaJsonText.trim().isEmpty()) {
                res.errorKey = "meta";
                return res;
            }
            if (soCount == 0) {
                res.errorKey = "no_so";
                return res;
            }

            JSONObject obj = new JSONObject(metaJsonText);
            String libName = obj.optString("libraryName", "").trim();
            if (libName.isEmpty()) {
                res.errorKey = "meta";
                return res;
            }
            String libBase = new File(libName.replace('\\', '/')).getName();
            File mainSo = new File(stage, libBase);
            if (!mainSo.isFile()) {
                res.errorKey = "no_so";
                return res;
            }

            int minApi = obj.optInt("minApi", 0);
            if (minApi > Build.VERSION.SDK_INT) {
                res.errorKey = "api";
                res.requiredApi = minApi;
                return res;
            }

            if (!isValidArm64Elf(mainSo)) {
                res.errorKey = "elf";
                return res;
            }

            // Ensure meta.json libraryName matches flattened basename if zip had subfolder
            if (!libName.equals(libBase)) {
                obj.put("libraryName", libBase);
                try (FileOutputStream fos = new FileOutputStream(new File(stage, "meta.json"))) {
                    fos.write(obj.toString(2).getBytes(StandardCharsets.UTF_8));
                }
            }

            String dispName = obj.optString("name", libBase).trim();
            if (dispName.isEmpty()) dispName = libBase;
            String ver = obj.optString("driverVersion", "").trim();
            String baseId = sanitizeId(dispName + (ver.isEmpty() ? "" : "_" + ver));
            File finalDir = new File(root, baseId);
            if (finalDir.exists()) {
                deleteRecursive(finalDir);
            }
            if (!stage.renameTo(finalDir)) {
                res.errorKey = "io";
                return res;
            }
            keepStage = true;
            DriverInfo info = readDriverDir(finalDir);
            if (info == null) {
                res.errorKey = "meta";
                return res;
            }
            res.ok = true;
            res.driver = info;
            return res;
        } catch (Throwable t) {
            if (res.errorKey.isEmpty()) res.errorKey = "invalid";
            return res;
        } finally {
            if (!keepStage) deleteRecursive(stage);
        }
    }

    public static boolean deleteDriver(Context ctx, SharedPreferences prefs, File externalBaseDir, String id) {
        if (ctx == null || id == null || id.isEmpty() || ID_SYSTEM.equals(id)) return false;
        File dir = new File(getDriversRoot(ctx), id);
        boolean removed = deleteRecursive(dir);
        if (prefs != null && id.equals(getSelectedDriverId(prefs))) {
            prefs.edit().putString(PREF_DRIVER_ID, ID_SYSTEM).apply();
        }
        if (externalBaseDir != null) {
            File pc = new File(externalBaseDir, "cache/vk_pipeline_" + id + ".bin");
            if (pc.isFile()) pc.delete();
            File tmp = new File(externalBaseDir, "cache/vk_pipeline_" + id + ".bin.tmp");
            if (tmp.isFile()) tmp.delete();
        }
        return removed;
    }

    /**
     * Checks if the last launch of :game crashed before completing 3 Vulkan frames
     * with a custom driver. Resets to System Driver and returns the failed label, or null.
     */
    public static String checkAndClearCrashGuard(Context ctx, SharedPreferences prefs) {
        if (ctx == null) return null;
        File lock = getProbeLockFile(ctx);
        if (!lock.isFile()) return null;
        if (SaveBackupHelper.isGameProcessRunning(ctx)) return null;
        String label = "";
        try {
            byte[] raw = readSmallFile(lock, 512);
            String text = new String(raw, StandardCharsets.UTF_8).trim();
            int bar = text.indexOf('|');
            label = (bar >= 0 && bar + 1 < text.length()) ? text.substring(bar + 1) : text;
        } catch (Throwable ignored) {}
        lock.delete();
        if (prefs != null) {
            prefs.edit().putString(PREF_DRIVER_ID, ID_SYSTEM).apply();
        }
        return label.isEmpty() ? "Custom Driver" : label;
    }

    public static GpuEnvironment detectGpuEnvironment(File baseDir) {
        GpuEnvironment env = new GpuEnvironment();
        String kgslModel = readTextTrim(new File("/sys/class/kgsl/kgsl-3d0/gpu_model"));
        if (!kgslModel.isEmpty()) {
            env.isAdreno = true;
            env.gpuModel = kgslModel;
        } else if (new File("/dev/kgsl-3d0").exists()) {
            env.isAdreno = true;
        }
        String vkHal = getSystemProperty("ro.hardware.vulkan");
        env.vulkanHal = vkHal;
        String halLower = vkHal.toLowerCase(Locale.ROOT);
        if (!env.isAdreno && halLower.contains("adreno")) {
            env.isAdreno = true;
        }
        if (new File("/dev/mali0").exists() || halLower.contains("mali") || halLower.contains("panfrost")) {
            env.isMali = true;
        }
        if (env.gpuModel.isEmpty()) {
            String board = getSystemProperty("ro.hardware.chipname");
            if (board.isEmpty()) board = Build.HARDWARE;
            env.gpuModel = vkHal.isEmpty() ? board : (vkHal + " (" + board + ")");
        }
        if (baseDir != null) {
            env.lastActiveInfo = readTextTrim(new File(baseDir, "cache/last_vk_driver.txt"));
        }
        return env;
    }

    private static DriverInfo readDriverDir(File dir) {
        File metaFile = new File(dir, "meta.json");
        if (!metaFile.isFile()) return null;
        try {
            String txt = new String(readSmallFile(metaFile, 256 * 1024), StandardCharsets.UTF_8);
            JSONObject obj = new JSONObject(txt);
            String libName = new File(obj.optString("libraryName", "").trim().replace('\\', '/')).getName();
            if (libName.isEmpty()) return null;
            File mainSo = new File(dir, libName);
            if (!mainSo.isFile()) return null;

            DriverInfo d = new DriverInfo();
            d.id = dir.getName();
            d.name = obj.optString("name", d.id).trim();
            if (d.name.isEmpty()) d.name = d.id;
            d.driverVersion = obj.optString("driverVersion", "").trim();
            d.vendor = obj.optString("vendor", "").trim();
            d.author = obj.optString("author", "").trim();
            d.description = obj.optString("description", "").trim();
            d.minApi = obj.optInt("minApi", 0);
            d.libraryName = libName;
            d.dir = dir;
            d.installedAtMs = metaFile.lastModified();
            File[] files = dir.listFiles();
            int sc = 0;
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".so")) sc++;
                }
            }
            d.soCount = sc;
            return d;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isValidArm64Elf(File soFile) {
        try (FileInputStream fis = new FileInputStream(soFile)) {
            byte[] hdr = new byte[20];
            if (fis.read(hdr) < 20) return false;
            if (hdr[0] != 0x7F || hdr[1] != 'E' || hdr[2] != 'L' || hdr[3] != 'F') return false;
            if (hdr[4] != 2) return false; // ELFCLASS64
            int machine = (hdr[18] & 0xFF) | ((hdr[19] & 0xFF) << 8);
            return machine == 183; // EM_AARCH64
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String sanitizeId(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
                (c >= '0' && c <= '9') || c == '_' || c == '-') {
                sb.append(c);
            } else if (sb.length() == 0 || sb.charAt(sb.length() - 1) != '_') {
                sb.append('_');
            }
        }
        String r = sb.toString().replaceAll("^_+|_+$", "");
        if (r.isEmpty()) r = "driver";
        if (r.length() > 48) r = r.substring(0, 48);
        return r;
    }

    private static boolean deleteRecursive(File f) {
        if (f == null || !f.exists()) return false;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        return f.delete();
    }

    private static byte[] readSmallFile(File f, int maxBytes) throws Exception {
        try (FileInputStream fis = new FileInputStream(f)) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            int total = 0;
            while (total < maxBytes && (n = fis.read(buf, 0, Math.min(buf.length, maxBytes - total))) > 0) {
                baos.write(buf, 0, n);
                total += n;
            }
            return baos.toByteArray();
        }
    }

    private static String readTextTrim(File f) {
        if (!f.isFile() || !f.canRead()) return "";
        try {
            return new String(readSmallFile(f, 1024), StandardCharsets.UTF_8).trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String getSystemProperty(String key) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Object val = sp.getMethod("get", String.class, String.class).invoke(null, key, "");
            return val != null ? val.toString().trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }
}
