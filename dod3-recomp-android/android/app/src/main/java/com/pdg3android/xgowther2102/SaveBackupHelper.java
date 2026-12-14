package com.pdg3android.xgowther2102;

import android.app.ActivityManager;
import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Portable .zip backup/restore for PDG3Android & PC (dod3-recomp) save data
 * and unlocked trophies.
 *
 * Includes:
 *   - gamedata/dev_hdd0/home/00000001/savedata/BLUS31197*
 *   - gamedata/trophies/NPWR04682.json
 * Never touches cache/, dev_flash/flashMP3.pic, or *.tmp files.
 */
final class SaveBackupHelper {

    static final class Result {
        boolean ok;
        int fileCount;
        String errorKey;   // "running", "empty", "invalid", "io"
    }

    private static final String REL_SAVEDATA = "dev_hdd0/home/00000001/savedata";
    private static final String REL_TROPHIES = "trophies";

    private SaveBackupHelper() {}

    static File getBackupsDir(File baseDir) {
        return new File(baseDir, "backups");
    }

    static File quickBackup(File baseDir) {
        if (baseDir == null) return null;
        File dir = getBackupsDir(baseDir);
        if (!dir.isDirectory() && !dir.mkdirs()) return null;
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File out = new File(dir, "save_" + ts + ".zip");
        try (FileOutputStream fos = new FileOutputStream(out)) {
            Result r = exportZip(baseDir, fos);
            if (!r.ok) {
                out.delete();
                return null;
            }
            return out;
        } catch (Throwable ignored) {
            out.delete();
            return null;
        }
    }

    static File[] listQuickBackups(File baseDir) {
        if (baseDir == null) return new File[0];
        File dir = getBackupsDir(baseDir);
        if (!dir.isDirectory()) return new File[0];
        File[] files = dir.listFiles((d, name) -> name != null && name.startsWith("save_") && name.endsWith(".zip"));
        if (files == null || files.length == 0) return new File[0];
        java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return files;
    }

    static Result restoreQuickBackup(Context ctx, File baseDir, File zipFile) {
        if (zipFile == null || !zipFile.isFile()) {
            Result r = new Result();
            r.errorKey = "io";
            return r;
        }
        try (FileInputStream fis = new FileInputStream(zipFile)) {
            return importZip(ctx, baseDir, fis);
        } catch (Throwable t) {
            Result r = new Result();
            r.errorKey = "io";
            return r;
        }
    }

    static boolean isGameProcessRunning(Context ctx) {
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return false;
            List<ActivityManager.RunningAppProcessInfo> procs = am.getRunningAppProcesses();
            if (procs == null) return false;
            String gameProc = ctx.getPackageName() + ":game";
            for (ActivityManager.RunningAppProcessInfo p : procs) {
                if (gameProc.equals(p.processName)) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    static Result countLocalSaves(File baseDir) {
        Result r = new Result();
        if (baseDir == null) return r;
        File saveRoot = new File(baseDir, "gamedata/" + REL_SAVEDATA);
        if (saveRoot.isDirectory()) r.fileCount += countFilesRec(saveRoot);
        File trophyJson = new File(baseDir, "gamedata/" + REL_TROPHIES + "/NPWR04682.json");
        if (trophyJson.isFile()) r.fileCount++;
        r.ok = r.fileCount > 0;
        return r;
    }

    static Result exportZip(File baseDir, OutputStream os) {
        Result r = new Result();
        if (baseDir == null || os == null) { r.errorKey = "io"; return r; }
        File gd = new File(baseDir, "gamedata");
        File saveRoot = new File(gd, REL_SAVEDATA);
        File trophyRoot = new File(gd, REL_TROPHIES);
        try (ZipOutputStream zos = new ZipOutputStream(os)) {
            byte[] buf = new byte[64 * 1024];
            if (saveRoot.isDirectory()) {
                r.fileCount += zipDir(zos, saveRoot, "gamedata/" + REL_SAVEDATA, buf);
            }
            if (trophyRoot.isDirectory()) {
                r.fileCount += zipDir(zos, trophyRoot, "gamedata/" + REL_TROPHIES, buf);
            }
            zos.finish();
            if (r.fileCount == 0) {
                r.errorKey = "empty";
                return r;
            }
            r.ok = true;
            return r;
        } catch (Throwable t) {
            r.errorKey = "io";
            return r;
        }
    }

    static Result importZip(Context ctx, File baseDir, InputStream is) {
        Result r = new Result();
        if (isGameProcessRunning(ctx)) {
            r.errorKey = "running";
            return r;
        }
        if (baseDir == null || is == null) {
            r.errorKey = "io";
            return r;
        }
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File gd = new File(baseDir, "gamedata");
        File staging = new File(gd, ".import_staging_" + ts);
        try {
            if (!staging.mkdirs()) {
                r.errorKey = "io";
                return r;
            }
            String stageCanon = staging.getCanonicalPath() + File.separator;
            byte[] buf = new byte[64 * 1024];
            try (ZipInputStream zis = new ZipInputStream(is)) {
                ZipEntry ze;
                while ((ze = zis.getNextEntry()) != null) {
                    if (ze.isDirectory()) continue;
                    String rel = normalizeSaveRelPath(ze.getName());
                    if (rel == null) continue;
                    File out = new File(staging, rel);
                    if (!out.getCanonicalPath().startsWith(stageCanon)) {
                        deleteRec(staging);
                        r.errorKey = "invalid";
                        return r;
                    }
                    File parent = out.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        int n;
                        while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                    }
                    r.fileCount++;
                }
            }
            if (r.fileCount == 0) {
                deleteRec(staging);
                r.errorKey = "empty";
                return r;
            }

            // Auto-backup existing savedata + trophies before replacing
            File backupDir = new File(baseDir, "backups/pre_import_" + ts);
            File stagedSaves = new File(staging, REL_SAVEDATA);
            if (stagedSaves.isDirectory()) {
                File liveSaves = new File(gd, REL_SAVEDATA);
                moveIfExists(liveSaves, new File(backupDir, REL_SAVEDATA));
                moveOrCopyMerge(stagedSaves, liveSaves);
            }
            File stagedTrophies = new File(staging, REL_TROPHIES);
            if (stagedTrophies.isDirectory()) {
                File liveTrophies = new File(gd, REL_TROPHIES);
                moveIfExists(liveTrophies, new File(backupDir, REL_TROPHIES));
                moveOrCopyMerge(stagedTrophies, liveTrophies);
            }
            deleteRec(staging);
            r.ok = true;
            return r;
        } catch (Throwable t) {
            deleteRec(staging);
            r.errorKey = "io";
            return r;
        }
    }

    /**
     * Normalizes either Android zip paths ("gamedata/dev_hdd0/...") or PC/subdir
     * paths ("savedata/...", "dev_hdd0/home/00000001/savedata/...", "trophies/...")
     * into a safe path relative to gamedata/, or null if disallowed.
     */
    private static String normalizeSaveRelPath(String raw) {
        if (raw == null) return null;
        String s = raw.replace('\\', '/').trim();
        while (s.startsWith("/")) s = s.substring(1);
        if (s.isEmpty() || s.contains("..") || s.endsWith(".tmp")) return null;
        if (s.startsWith("gamedata/")) s = s.substring("gamedata/".length());
        if (s.startsWith(REL_SAVEDATA + "/") || s.startsWith(REL_TROPHIES + "/")) {
            return s;
        }
        if (s.startsWith("savedata/")) {
            return REL_SAVEDATA + "/" + s.substring("savedata/".length());
        }
        if ("NPWR04682.json".equalsIgnoreCase(s)) {
            return REL_TROPHIES + "/NPWR04682.json";
        }
        return null;
    }

    private static int countFilesRec(File dir) {
        int n = 0;
        File[] list = dir.listFiles();
        if (list == null) return 0;
        for (File f : list) {
            if (f.isDirectory()) n += countFilesRec(f);
            else if (f.isFile() && !f.getName().endsWith(".tmp")) n++;
        }
        return n;
    }

    private static int zipDir(ZipOutputStream zos, File dir, String zipPrefix, byte[] buf) throws Exception {
        int n = 0;
        File[] list = dir.listFiles();
        if (list == null) return 0;
        for (File f : list) {
            String entryName = zipPrefix + "/" + f.getName();
            if (f.isDirectory()) {
                n += zipDir(zos, f, entryName, buf);
            } else if (f.isFile() && !f.getName().endsWith(".tmp")) {
                zos.putNextEntry(new ZipEntry(entryName));
                try (FileInputStream fis = new FileInputStream(f)) {
                    int r;
                    while ((r = fis.read(buf)) > 0) zos.write(buf, 0, r);
                }
                zos.closeEntry();
                n++;
            }
        }
        return n;
    }

    private static void moveIfExists(File src, File dst) {
        if (!src.exists()) return;
        File p = dst.getParentFile();
        if (p != null && !p.exists()) p.mkdirs();
        if (!src.renameTo(dst)) {
            copyRec(src, dst);
            deleteRec(src);
        }
    }

    private static void moveOrCopyMerge(File src, File dst) {
        if (!src.exists()) return;
        File p = dst.getParentFile();
        if (p != null && !p.exists()) p.mkdirs();
        if (!src.renameTo(dst)) {
            copyRec(src, dst);
        }
    }

    private static void copyRec(File src, File dst) {
        if (src.isDirectory()) {
            if (!dst.exists()) dst.mkdirs();
            File[] list = src.listFiles();
            if (list != null) {
                for (File f : list) copyRec(f, new File(dst, f.getName()));
            }
        } else if (src.isFile()) {
            File p = dst.getParentFile();
            if (p != null && !p.exists()) p.mkdirs();
            byte[] buf = new byte[64 * 1024];
            try (FileInputStream fis = new FileInputStream(src);
                 FileOutputStream fos = new FileOutputStream(dst)) {
                int r;
                while ((r = fis.read(buf)) > 0) fos.write(buf, 0, r);
            } catch (Throwable ignored) {}
        }
    }

    private static void deleteRec(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] list = f.listFiles();
            if (list != null) for (File c : list) deleteRec(c);
        }
        f.delete();
    }
}
