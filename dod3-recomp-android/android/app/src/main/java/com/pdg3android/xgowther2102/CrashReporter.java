package com.pdg3android.xgowther2102;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Environment;
import android.os.Process;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Captura cierres inesperados de Java y del proceso nativo (:game),
 * permitiendo copiar el informe al portapapeles o guardarlo en .txt.
 */
public final class CrashReporter {

    private static final String PREFS_NAME = "dod3_android";
    private static final String PREF_LAST_ACK_TS = "last_ack_exit_ts";

    private static final String FILE_PENDING_CRASH = "pending_crash.txt";
    private static final String FILE_LATEST_REPORT = "latest_crash_report.txt";
    private static final String FILE_SESSION_MARKER = "game_session.marker";
    private static final String FILE_BG_MARKER = "game_bg.marker";
    private static final String FILE_CLEAN_EXITS = "clean_exits.log";

    private static volatile boolean sInstalled = false;

    public static final class PendingCrash {
        public final String report;
        public final long exitTs;
        public final boolean fromJavaFile;

        PendingCrash(String report, long exitTs, boolean fromJavaFile) {
            this.report = report;
            this.exitTs = exitTs;
            this.fromJavaFile = fromJavaFile;
        }
    }

    private CrashReporter() {}

    public static void install(Context context) {
        if (sInstalled || context == null) return;
        sInstalled = true;
        final Context appCtx = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, ex) -> {
            try {
                String report = buildUncaughtJavaReport(appCtx, thread, ex);
                writeInternalFile(appCtx, FILE_PENDING_CRASH, report);
                writeInternalFile(appCtx, FILE_LATEST_REPORT, report);
            } catch (Throwable ignored) {}
            if (prev != null) {
                prev.uncaughtException(thread, ex);
            } else {
                Process.killProcess(Process.myPid());
                System.exit(10);
            }
        });
    }

    public static void markGameSessionStart(Context context) {
        if (context == null) return;
        markGameBackground(context, false);
        String payload = System.currentTimeMillis() + ":" + Process.myPid();
        writeInternalFile(context, FILE_SESSION_MARKER, payload);
    }

    public static void markGameBackground(Context context, boolean inBackground) {
        if (context == null) return;
        if (inBackground) {
            String payload = System.currentTimeMillis() + ":" + Process.myPid();
            writeInternalFile(context, FILE_BG_MARKER, payload);
        } else {
            File bg = new File(context.getFilesDir(), FILE_BG_MARKER);
            if (bg.exists()) bg.delete();
        }
    }

    public static void markCleanExit(Context context) {
        if (context == null) return;
        File marker = new File(context.getFilesDir(), FILE_SESSION_MARKER);
        if (marker.exists()) marker.delete();
        markGameBackground(context, false);

        List<String> lines = new ArrayList<>();
        File cleanFile = new File(context.getFilesDir(), FILE_CLEAN_EXITS);
        if (cleanFile.isFile()) {
            String prev = readFileUtf8(cleanFile, 4096);
            for (String line : prev.split("\\r?\\n")) {
                String t = line.trim();
                if (!t.isEmpty()) lines.add(t);
            }
        }
        lines.add(System.currentTimeMillis() + ":" + Process.myPid());
        while (lines.size() > 10) lines.remove(0);
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l).append('\n');
        writeInternalFile(context, FILE_CLEAN_EXITS, sb.toString());
    }

    public static PendingCrash checkPendingCrash(Context context, File baseDir) {
        if (context == null) return null;

        // 1. Check uncaught Java exception saved to internal storage
        File pendingFile = new File(context.getFilesDir(), FILE_PENDING_CRASH);
        if (pendingFile.isFile() && pendingFile.length() > 0) {
            String report = readFileUtf8(pendingFile, 64 * 1024);
            if (!report.trim().isEmpty()) {
                writeInternalFile(context, FILE_LATEST_REPORT, report);
                return new PendingCrash(report, System.currentTimeMillis(), true);
            }
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        final long origAckTs = prefs.getLong(PREF_LAST_ACK_TS, 0L);
        long newAckTs = origAckTs;
        List<long[]> cleanExits = loadCleanExits(context);
        boolean wasBackground = new File(context.getFilesDir(), FILE_BG_MARKER).isFile();

        // 2. Android 11+ (API 30+): inspect ApplicationExitInfo for native crashes / ANRs / abnormal kills
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    List<ApplicationExitInfo> exits = am.getHistoricalProcessExitReasons(context.getPackageName(), 0, 12);
                    if (exits != null) {
                        for (ApplicationExitInfo info : exits) {
                            long ts = info.getTimestamp();
                            if (ts <= origAckTs) break;

                            int reason = info.getReason();
                            int status = info.getStatus();
                            String proc = info.getProcessName() != null ? info.getProcessName() : "";

                            boolean cleanMatch = isRecordedCleanExit(info.getPid(), ts, cleanExits)
                                    && (reason == ApplicationExitInfo.REASON_SIGNALED
                                    || reason == ApplicationExitInfo.REASON_EXIT_SELF
                                    || reason == ApplicationExitInfo.REASON_USER_REQUESTED);

                            boolean bgOrUserExit = reason == ApplicationExitInfo.REASON_USER_REQUESTED
                                    || (reason == ApplicationExitInfo.REASON_EXIT_SELF && status == 0)
                                    || (wasBackground && (reason == ApplicationExitInfo.REASON_LOW_MEMORY
                                    || reason == ApplicationExitInfo.REASON_SIGNALED
                                    || reason == ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE));

                            if (cleanMatch || bgOrUserExit) {
                                if (ts > newAckTs) {
                                    newAckTs = ts;
                                }
                                if (proc.endsWith(":game") || wasBackground) {
                                    File marker = new File(context.getFilesDir(), FILE_SESSION_MARKER);
                                    if (marker.exists()) marker.delete();
                                    markGameBackground(context, false);
                                }
                                continue;
                            }

                            boolean isCrash = reason == ApplicationExitInfo.REASON_CRASH
                                    || reason == ApplicationExitInfo.REASON_CRASH_NATIVE
                                    || reason == ApplicationExitInfo.REASON_ANR
                                    || reason == ApplicationExitInfo.REASON_INITIALIZATION_FAILURE
                                    || reason == ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE
                                    || (reason == ApplicationExitInfo.REASON_LOW_MEMORY && proc.endsWith(":game"))
                                    || reason == ApplicationExitInfo.REASON_SIGNALED
                                    || (reason == ApplicationExitInfo.REASON_EXIT_SELF && status != 0);

                            if (!isCrash) continue;

                            if (newAckTs > origAckTs) {
                                prefs.edit().putLong(PREF_LAST_ACK_TS, newAckTs).apply();
                            }
                            String report = buildProcessExitReport(context, baseDir, info);
                            writeInternalFile(context, FILE_LATEST_REPORT, report);
                            return new PendingCrash(report, ts, false);
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (newAckTs > origAckTs) {
            prefs.edit().putLong(PREF_LAST_ACK_TS, newAckTs).apply();
        }

        // 3. Fallback for API < 30 or unreported native aborts: active game marker while :game is gone
        File sessionMarker = new File(context.getFilesDir(), FILE_SESSION_MARKER);
        if (sessionMarker.isFile() && !isGameProcessRunning(context)) {
            long sessionTs = parseSessionTs(readFileUtf8(sessionMarker, 256));
            boolean hadCleanAfterSession = false;
            for (long[] pair : cleanExits) {
                if (pair[0] >= sessionTs && sessionTs > 0) {
                    hadCleanAfterSession = true;
                    break;
                }
            }
            if (hadCleanAfterSession || wasBackground) {
                sessionMarker.delete();
                markGameBackground(context, false);
                return null;
            }
            long now = System.currentTimeMillis();
            if (now - sessionTs > 1500L) {
                String report = buildUnexpectedExitFallback(context, baseDir, sessionTs);
                writeInternalFile(context, FILE_LATEST_REPORT, report);
                return new PendingCrash(report, now, false);
            }
        }
        return null;
    }

    public static void acknowledgeCrash(Context context, long exitTs) {
        if (context == null) return;
        File pending = new File(context.getFilesDir(), FILE_PENDING_CRASH);
        if (pending.exists()) pending.delete();
        File marker = new File(context.getFilesDir(), FILE_SESSION_MARKER);
        if (marker.exists()) marker.delete();
        markGameBackground(context, false);

        if (exitTs > 0L) {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            long prev = prefs.getLong(PREF_LAST_ACK_TS, 0L);
            if (exitTs > prev) {
                prefs.edit().putLong(PREF_LAST_ACK_TS, exitTs).apply();
            }
        }
    }

    public static String readLatestReport(Context context) {
        if (context == null) return "";
        File latest = new File(context.getFilesDir(), FILE_LATEST_REPORT);
        if (!latest.isFile()) return "";
        return readFileUtf8(latest, 64 * 1024);
    }

    public static String buildDiagnosticSnapshot(Context context, File baseDir) {
        Context r = LocaleHelper.wrap(context);
        StringBuilder sb = new StringBuilder();
        sb.append(r.getString(R.string.crash_hdr_diag));
        appendEnvironmentHeader(r, sb, getCurrentProcessName(r));
        appendIniSummary(r, sb, baseDir);
        appendLogTail(r, sb, baseDir, 80);
        appendLogcatTail(r, sb, 100);
        return sb.toString();
    }

    public static File saveReportToTxt(Context context, File baseDir, String report, String prefix) {
        if (context == null || report == null) return null;
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String cleanPrefix = (prefix == null || prefix.trim().isEmpty()) ? "report" : prefix.trim();
        String fileName = cleanPrefix + "_" + stamp + ".txt";

        File dir = null;
        boolean canExt = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
        if (canExt && baseDir != null) {
            File extLogs = new File(baseDir, "logs");
            if (extLogs.isDirectory() || extLogs.mkdirs()) {
                dir = extLogs;
            }
        }
        if (dir == null) {
            File appLogs = context.getExternalFilesDir("logs");
            if (appLogs != null && (appLogs.isDirectory() || appLogs.mkdirs())) {
                dir = appLogs;
            }
        }
        if (dir == null) {
            dir = new File(context.getFilesDir(), "logs");
            dir.mkdirs();
        }

        File out = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(report.getBytes(StandardCharsets.UTF_8));
            fos.flush();
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String buildUncaughtJavaReport(Context ctx, Thread thread, Throwable ex) {
        Context r = LocaleHelper.wrap(ctx);
        StringBuilder sb = new StringBuilder();
        sb.append(r.getString(R.string.crash_hdr_java));
        appendEnvironmentHeader(r, sb, getCurrentProcessName(r));
        String threadName = (thread != null) ? thread.getName() : r.getString(R.string.crash_unknown_thread);
        sb.append(r.getString(R.string.crash_label_thread, threadName));

        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        if (ex != null) ex.printStackTrace(pw);
        pw.flush();
        sb.append(r.getString(R.string.crash_sec_exception)).append(sw.toString()).append('\n');

        File baseDir = new File("/sdcard/Drakengard3");
        appendIniSummary(r, sb, baseDir);
        appendLogTail(r, sb, baseDir, 60);
        appendLogcatTail(r, sb, 60);
        return sb.toString();
    }

    private static String buildProcessExitReport(Context ctx, File baseDir, ApplicationExitInfo info) {
        Context r = LocaleHelper.wrap(ctx);
        StringBuilder sb = new StringBuilder();
        sb.append(r.getString(R.string.crash_hdr_process));
        String proc = Build.VERSION.SDK_INT >= 30 && info.getProcessName() != null
                ? info.getProcessName() : r.getPackageName();
        appendEnvironmentHeader(r, sb, proc);
        if (Build.VERSION.SDK_INT >= 30) {
            sb.append(r.getString(R.string.crash_label_exit_time, formatTime(info.getTimestamp())));
            sb.append(r.getString(R.string.crash_label_reason, reasonLabel(r, info.getReason())));
            sb.append(r.getString(R.string.crash_label_status_signal, info.getStatus()));
            if (info.getDescription() != null && !info.getDescription().isEmpty()) {
                sb.append(r.getString(R.string.crash_label_detail, info.getDescription()));
            }
            sb.append(r.getString(R.string.crash_label_pss_rss, info.getPss() / 1024L, info.getRss() / 1024L));

            try (InputStream is = info.getTraceInputStream()) {
                if (is != null) {
                    byte[] raw = readStreamBytes(is, 24 * 1024);
                    if (raw.length > 0) {
                        if (isReadableText(raw)) {
                            String trace = new String(raw, StandardCharsets.UTF_8).trim();
                            if (!trace.isEmpty()) {
                                sb.append(r.getString(R.string.crash_sec_sys_trace)).append(trace).append('\n');
                            }
                        } else {
                            sb.append(r.getString(R.string.crash_sec_sys_trace))
                                    .append(r.getString(R.string.crash_protobuf_omitted));
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        appendCrashLogcatTail(r, sb, 100);
        appendIniSummary(r, sb, baseDir);
        appendLogTail(r, sb, baseDir, 60);
        appendLogcatTail(r, sb, 80);
        return sb.toString();
    }

    private static String buildUnexpectedExitFallback(Context ctx, File baseDir, long sessionTs) {
        Context r = LocaleHelper.wrap(ctx);
        StringBuilder sb = new StringBuilder();
        sb.append(r.getString(R.string.crash_hdr_game));
        appendEnvironmentHeader(r, sb, r.getPackageName() + ":game");
        if (sessionTs > 0) {
            sb.append(r.getString(R.string.crash_label_session_start, formatTime(sessionTs)));
        }
        sb.append(r.getString(R.string.crash_unexpected_game_exit_reason));
        appendIniSummary(r, sb, baseDir);
        appendLogTail(r, sb, baseDir, 80);
        appendLogcatTail(r, sb, 100);
        return sb.toString();
    }

    private static void appendEnvironmentHeader(Context ctx, StringBuilder sb, String processName) {
        String ver = "?";
        long code = 0;
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (pi != null) {
                if (pi.versionName != null) ver = pi.versionName;
                code = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            }
        } catch (Throwable ignored) {}
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
                ? Build.SUPPORTED_ABIS[0] : "arm64-v8a";
        sb.append(ctx.getString(R.string.crash_label_report_time, formatTime(System.currentTimeMillis())));
        sb.append(ctx.getString(R.string.crash_label_app, ver, code));
        sb.append(ctx.getString(R.string.crash_label_package, ctx.getPackageName()));
        sb.append(ctx.getString(R.string.crash_label_process, processName));
        sb.append(ctx.getString(R.string.crash_label_system, Build.VERSION.RELEASE, Build.VERSION.SDK_INT, abi));
        boolean es = Locale.getDefault().getLanguage().startsWith("es");
        sb.append(es ? "Dispositivo: " : "Device: ").append(buildDeviceSummary()).append('\n');
        String vkInfo = readFileUtf8(new File("/sdcard/Drakengard3/cache/last_vk_driver.txt"), 512).trim();
        if (vkInfo.isEmpty()) {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            vkInfo = DriverManager.getSelectedDriverId(prefs);
        }
        sb.append(ctx.getString(R.string.crash_label_driver, vkInfo));
    }

    public static String buildDeviceSummary() {
        String mfg = Build.MANUFACTURER != null ? Build.MANUFACTURER.trim() : "";
        String model = Build.MODEL != null ? Build.MODEL.trim() : "";
        String dev = Build.DEVICE != null ? Build.DEVICE.trim() : "";
        String hw = Build.HARDWARE != null ? Build.HARDWARE.trim() : "";
        String soc = "";
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                if (Build.SOC_MODEL != null && !Build.SOC_MODEL.trim().isEmpty()
                        && !"unknown".equalsIgnoreCase(Build.SOC_MODEL.trim())) {
                    soc = Build.SOC_MODEL.trim();
                }
            } catch (Throwable ignored) {}
        }
        String name = (model.toLowerCase(Locale.ROOT).startsWith(mfg.toLowerCase(Locale.ROOT)))
                ? model
                : (mfg.isEmpty() ? model : (mfg + " " + model));
        if (name.isEmpty()) name = "Android Device";
        List<String> meta = new ArrayList<>();
        if (!dev.isEmpty()) meta.add(dev);
        if (!hw.isEmpty()) meta.add(hw);
        if (!soc.isEmpty()) meta.add(soc);
        double ramGb = readTotalRamGb();
        if (ramGb > 0.1) meta.add(String.format(Locale.US, "%.1f GB RAM", ramGb));
        if (meta.isEmpty()) return name;
        StringBuilder out = new StringBuilder(name).append(" (");
        for (int i = 0; i < meta.size(); i++) {
            if (i > 0) out.append(" \u00B7 ");
            out.append(meta.get(i));
        }
        out.append(')');
        return out.toString();
    }

    private static double readTotalRamGb() {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream("/proc/meminfo"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("MemTotal:")) {
                    String num = line.replaceAll("[^0-9]", "");
                    if (!num.isEmpty()) {
                        long kb = Long.parseLong(num);
                        return kb / (1024.0 * 1024.0);
                    }
                    break;
                }
            }
        } catch (Throwable ignored) {}
        return 0.0;
    }

    private static void appendIniSummary(Context ctx, StringBuilder sb, File baseDir) {
        if (baseDir == null) return;
        File iniFile = new File(baseDir, "dod3.ini");
        if (!iniFile.isFile() || !iniFile.canRead()) return;
        IniStore ini = new IniStore(iniFile);
        sb.append(ctx.getString(R.string.crash_sec_ini));
        String[] keys = {
                "RSX_SCALE", "RSX_DYN_RES", "RSX_DYN_RES_MIN", "RSX_FSR", "RSX_FSR_SHARP",
                "DOD3_FPS", "RSX_VSYNC", "RSX_AA", "RSX_ANISO",
                "DOD3_SHADOWS", "DOD3_DRAW_DISTANCE", "DOD3_TREE_LOD",
                "DOD3_PARTICLES", "DOD3_LOW_QUALITY", "DOD3_TEX_QUALITY", "DOD3_LOW_RAM",
                "DOD3_POSTFX", "DOD3_DOF", "DOD3_MOTION_BLUR", "DOD3_DISTORTION",
                "RSX_ASYNC_SHADERS", "DOD3_SHADER_WAIT", "DOD3_SHADER_PREWARM",
                "DOD3_FINAL_D_MODE", "DOD3_MENU_LANGUAGE", "DOD3_PROMPTS"
        };
        for (String k : keys) {
            String v = ini.get(k, "");
            if (!v.isEmpty()) sb.append(k).append('=').append(v).append('\n');
        }
    }

    private static void appendLogTail(Context ctx, StringBuilder sb, File baseDir, int maxLines) {
        if (baseDir == null) return;
        File log = new File(baseDir, "dod3.log");
        if (!log.isFile() || !log.canRead()) return;
        List<String> lines = readTailLines(log, maxLines);
        if (lines.isEmpty()) return;
        sb.append(ctx.getString(R.string.crash_sec_dod3_log));
        for (String l : lines) sb.append(l).append('\n');
    }

    private static void appendCrashLogcatTail(Context ctx, StringBuilder sb, int maxLines) {
        try {
            java.lang.Process p = new ProcessBuilder("logcat", "-d", "-b", "crash", "-v", "time", "-t", String.valueOf(maxLines))
                    .redirectErrorStream(true)
                    .start();
            String out = readStreamUtf8(p.getInputStream(), 24 * 1024);
            p.waitFor();
            if (!out.trim().isEmpty()) {
                sb.append(ctx.getString(R.string.crash_sec_logcat_crash)).append(out.trim()).append('\n');
            }
        } catch (Throwable ignored) {}
    }

    private static void appendLogcatTail(Context ctx, StringBuilder sb, int maxLines) {
        try {
            java.lang.Process p = new ProcessBuilder("logcat", "-d", "-v", "time", "-t", String.valueOf(maxLines))
                    .redirectErrorStream(true)
                    .start();
            String out = readStreamUtf8(p.getInputStream(), 24 * 1024);
            p.waitFor();
            if (!out.trim().isEmpty()) {
                sb.append(ctx.getString(R.string.crash_sec_logcat_app)).append(out.trim()).append('\n');
            }
        } catch (Throwable ignored) {}
    }

    private static String reasonLabel(Context ctx, int reason) {
        if (Build.VERSION.SDK_INT < 30) return String.valueOf(reason);
        switch (reason) {
            case ApplicationExitInfo.REASON_CRASH: return ctx.getString(R.string.crash_reason_crash);
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return ctx.getString(R.string.crash_reason_native);
            case ApplicationExitInfo.REASON_ANR: return ctx.getString(R.string.crash_reason_anr);
            case ApplicationExitInfo.REASON_LOW_MEMORY: return ctx.getString(R.string.crash_reason_low_mem);
            case ApplicationExitInfo.REASON_SIGNALED: return ctx.getString(R.string.crash_reason_signaled);
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: return "INITIALIZATION_FAILURE";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "EXCESSIVE_RESOURCE_USAGE";
            case ApplicationExitInfo.REASON_EXIT_SELF: return ctx.getString(R.string.crash_reason_exit_self);
            default: return ctx.getString(R.string.crash_reason_code, reason);
        }
    }

    private static boolean isGameProcessRunning(Context ctx) {
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return false;
            List<ActivityManager.RunningAppProcessInfo> procs = am.getRunningAppProcesses();
            if (procs == null) return false;
            String target = ctx.getPackageName() + ":game";
            for (ActivityManager.RunningAppProcessInfo p : procs) {
                if (target.equals(p.processName)) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static List<long[]> loadCleanExits(Context ctx) {
        List<long[]> list = new ArrayList<>();
        File f = new File(ctx.getFilesDir(), FILE_CLEAN_EXITS);
        if (!f.isFile()) return list;
        String raw = readFileUtf8(f, 4096);
        for (String line : raw.split("\\r?\\n")) {
            String[] parts = line.trim().split(":");
            if (parts.length == 2) {
                try {
                    list.add(new long[] { Long.parseLong(parts[0]), Long.parseLong(parts[1]) });
                } catch (NumberFormatException ignored) {}
            }
        }
        return list;
    }

    private static boolean isRecordedCleanExit(int pid, long exitTs, List<long[]> cleanExits) {
        for (long[] pair : cleanExits) {
            long cleanTs = pair[0];
            long cleanPid = pair[1];
            if (cleanPid > 0 && cleanPid == pid && Math.abs(exitTs - cleanTs) <= 30000L) {
                return true;
            }
            if (Math.abs(exitTs - cleanTs) <= 5000L) {
                return true;
            }
        }
        return false;
    }

    private static long parseSessionTs(String s) {
        if (s == null) return 0L;
        String[] parts = s.trim().split(":");
        if (parts.length >= 1 && !parts[0].isEmpty()) {
            try { return Long.parseLong(parts[0]); } catch (NumberFormatException ignored) {}
        }
        return 0L;
    }

    private static String getCurrentProcessName(Context ctx) {
        if (Build.VERSION.SDK_INT >= 28) {
            String p = Application.getProcessName();
            if (p != null && !p.isEmpty()) return p;
        }
        return ctx.getPackageName();
    }

    private static String formatTime(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(ms));
    }

    private static void writeInternalFile(Context ctx, String name, String content) {
        try {
            File f = new File(ctx.getFilesDir(), name);
            File tmp = new File(ctx.getFilesDir(), name + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            if (f.exists()) f.delete();
            tmp.renameTo(f);
        } catch (Throwable ignored) {}
    }

    private static String readFileUtf8(File f, int maxBytes) {
        if (f == null || !f.isFile()) return "";
        try (FileInputStream fis = new FileInputStream(f)) {
            return readStreamUtf8(fis, maxBytes);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static byte[] readStreamBytes(InputStream is, int maxBytes) {
        try {
            byte[] buf = new byte[4096];
            int total = 0;
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            int n;
            while (total < maxBytes && (n = is.read(buf, 0, Math.min(buf.length, maxBytes - total))) > 0) {
                baos.write(buf, 0, n);
                total += n;
            }
            return baos.toByteArray();
        } catch (Throwable ignored) {
            return new byte[0];
        }
    }

    private static boolean isReadableText(byte[] raw) {
        if (raw == null || raw.length == 0) return false;
        int len = Math.min(raw.length, 512);
        int bad = 0;
        for (int i = 0; i < len; i++) {
            int b = raw[i] & 0xFF;
            if (b == 0) return false;
            if (b < 0x20 && b != '\n' && b != '\r' && b != '\t') bad++;
        }
        return bad * 20 <= len;
    }

    private static String readStreamUtf8(InputStream is, int maxBytes) {
        byte[] raw = readStreamBytes(is, maxBytes);
        if (raw.length == 0) return "";
        try {
            return new String(raw, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static List<String> readTailLines(File file, int maxLines) {
        List<String> ring = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                ring.add(line);
                if (ring.size() > maxLines) ring.remove(0);
            }
        } catch (Throwable ignored) {}
        return ring;
    }
}
