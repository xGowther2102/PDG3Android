package com.pdg3android.xgowther2102;

import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java reader for PS3 TROPHY.TRP archives and sceNpTrophy unlock JSON
 * (gamedata/trophies/NPWR04682.json), so the launcher displays real trophy
 * names, descriptions, PNG icons, and unlock timestamps without loading libdod3.so.
 */
final class TrophyPackReader {

    static final class TrophyItem {
        int id;
        String grade = "B";   // P, G, S, B
        boolean hidden;
        int group = -1;
        String name = "";
        String detail = "";
        boolean unlocked;
        long unlockedAtSec;
    }

    static final class PackSummary {
        boolean loaded;
        String title = "Drakengard 3";
        String npCommId = "NPWR04682_00";
        final List<TrophyItem> items = new ArrayList<>();
        final Map<Integer, String> groupNames = new LinkedHashMap<>();
        int unlockedCount;
        int platUnlocked, goldUnlocked, silverUnlocked, bronzeUnlocked;
        int platTotal, goldTotal, silverTotal, bronzeTotal;
        File trpFile;
    }

    private static final class TocEntry {
        final String name;
        final long offset;
        final long size;
        TocEntry(String n, long o, long s) { name = n; offset = o; size = s; }
    }

    private TrophyPackReader() {}

    static File findTrpFile(File baseDir) {
        if (baseDir == null) return null;
        File cached = new File(baseDir, "cache/TROPDIR/NPWR04682_00/TROPHY.TRP");
        if (cached.isFile()) return cached;
        File direct = new File(baseDir, "game/disc/PS3_GAME/TROPDIR/NPWR04682_00/TROPHY.TRP");
        if (direct.isFile()) return direct;
        return null;
    }

    static File findUnlocksFile(File baseDir) {
        if (baseDir == null) return null;
        return new File(baseDir, "gamedata/trophies/NPWR04682.json");
    }

    static PackSummary load(File baseDir) {
        PackSummary out = new PackSummary();
        Map<Integer, Long> unlocks = readUnlocks(findUnlocksFile(baseDir));
        File trp = findTrpFile(baseDir);
        out.trpFile = trp;
        if (trp == null || !trp.isFile()) {
            out.unlockedCount = unlocks.size();
            return out;
        }
        try (RandomAccessFile raf = new RandomAccessFile(trp, "r")) {
            byte[] hdr = new byte[0x40];
            if (raf.read(hdr) != 0x40 || be32(hdr, 0) != 0xDCA24D00L) return out;
            int count = (int) be32(hdr, 0x10);
            int esize = (int) be32(hdr, 0x14);
            if (esize < 0x40 || esize > 0x1000 || count <= 0 || count > 2048) return out;

            Map<String, TocEntry> toc = new LinkedHashMap<>();
            byte[] rec = new byte[esize];
            for (int i = 0; i < count; i++) {
                if (raf.read(rec) != esize) break;
                int len = 0;
                while (len < 32 && rec[len] != 0) len++;
                String name = new String(rec, 0, len, StandardCharsets.UTF_8).toUpperCase(Locale.US);
                long off = be64(rec, 0x20);
                long sz = be64(rec, 0x28);
                if (!name.isEmpty() && sz >= 0) toc.put(name, new TocEntry(name, off, sz));
            }

            String[] wantSfm = { "TROP_01.SFM", "TROP_18.SFM", "TROP.SFM", "TROPCONF.SFM" };
            byte[] xmlBytes = null;
            for (String w : wantSfm) {
                TocEntry te = toc.get(w);
                if (te != null && te.size > 0 && te.size < 4 * 1024 * 1024) {
                    xmlBytes = readEntry(raf, te);
                    if (xmlBytes != null) break;
                }
            }
            if (xmlBytes == null) return out;

            parseSfm(xmlBytes, out, unlocks);
            out.loaded = !out.items.isEmpty();
        } catch (Throwable ignored) {}
        return out;
    }

    static byte[] readIconPng(File trpFile, int trophyId) {
        if (trpFile == null || !trpFile.isFile()) return null;
        String target = String.format(Locale.US, "TROP%03d.PNG", trophyId);
        try (RandomAccessFile raf = new RandomAccessFile(trpFile, "r")) {
            byte[] hdr = new byte[0x40];
            if (raf.read(hdr) != 0x40 || be32(hdr, 0) != 0xDCA24D00L) return null;
            int count = (int) be32(hdr, 0x10);
            int esize = (int) be32(hdr, 0x14);
            if (esize < 0x40 || esize > 0x1000 || count <= 0 || count > 2048) return null;
            byte[] rec = new byte[esize];
            for (int i = 0; i < count; i++) {
                if (raf.read(rec) != esize) break;
                int len = 0;
                while (len < 32 && rec[len] != 0) len++;
                String name = new String(rec, 0, len, StandardCharsets.UTF_8);
                if (target.equalsIgnoreCase(name)) {
                    long off = be64(rec, 0x20);
                    long sz = be64(rec, 0x28);
                    if (sz <= 0 || sz > 4 * 1024 * 1024) return null;
                    return readEntry(raf, new TocEntry(name, off, sz));
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static byte[] readEntry(RandomAccessFile raf, TocEntry te) throws Exception {
        byte[] buf = new byte[(int) te.size];
        raf.seek(te.offset);
        raf.readFully(buf);
        return buf;
    }

    private static Map<Integer, Long> readUnlocks(File jsonFile) {
        Map<Integer, Long> map = new HashMap<>();
        if (jsonFile == null || !jsonFile.isFile() || jsonFile.length() > 1024 * 1024) return map;
        try (FileInputStream in = new FileInputStream(jsonFile)) {
            byte[] buf = new byte[(int) jsonFile.length()];
            int total = 0;
            while (total < buf.length) {
                int r = in.read(buf, total, buf.length - total);
                if (r < 0) break;
                total += r;
            }
            JSONObject obj = new JSONObject(new String(buf, 0, total, StandardCharsets.UTF_8));
            JSONArray arr = obj.optJSONArray("trophies");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item == null || !item.has("id")) continue;
                    int id = item.getInt("id");
                    long ts = item.optLong("timestamp", 0L);
                    map.put(id, ts);
                }
            }
        } catch (Throwable ignored) {}
        return map;
    }

    private static void parseSfm(byte[] xmlBytes, PackSummary out, Map<Integer, Long> unlocks) throws Exception {
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        p.setInput(new ByteArrayInputStream(xmlBytes), "UTF-8");

        TrophyItem curTrophy = null;
        int curGroupId = -1;
        boolean inGroup = false;
        StringBuilder text = new StringBuilder();

        int ev = p.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                text.setLength(0);
                String tag = p.getName();
                if ("group".equals(tag)) {
                    inGroup = true;
                    String idStr = p.getAttributeValue(null, "id");
                    curGroupId = idStr != null ? parseIntSafe(idStr, -1) : -1;
                } else if ("trophy".equals(tag)) {
                    curTrophy = new TrophyItem();
                    curTrophy.id = parseIntSafe(p.getAttributeValue(null, "id"), -1);
                    String hid = p.getAttributeValue(null, "hidden");
                    curTrophy.hidden = hid != null && (hid.equalsIgnoreCase("yes") || hid.equalsIgnoreCase("true"));
                    String tt = p.getAttributeValue(null, "ttype");
                    if (tt != null && !tt.isEmpty()) curTrophy.grade = tt.substring(0, 1).toUpperCase(Locale.US);
                    curTrophy.group = parseIntSafe(p.getAttributeValue(null, "gid"), -1);
                    Long ts = unlocks.get(curTrophy.id);
                    if (ts != null) {
                        curTrophy.unlocked = true;
                        curTrophy.unlockedAtSec = ts;
                    }
                }
            } else if (ev == XmlPullParser.TEXT) {
                text.append(p.getText());
            } else if (ev == XmlPullParser.END_TAG) {
                String tag = p.getName();
                String val = text.toString().trim();
                if (curTrophy != null) {
                    if ("name".equals(tag)) curTrophy.name = val;
                    else if ("detail".equals(tag)) curTrophy.detail = val;
                    else if ("trophy".equals(tag)) {
                        if (curTrophy.id >= 0) {
                            out.items.add(curTrophy);
                            switch (curTrophy.grade) {
                                case "P": out.platTotal++; if (curTrophy.unlocked) out.platUnlocked++; break;
                                case "G": out.goldTotal++; if (curTrophy.unlocked) out.goldUnlocked++; break;
                                case "S": out.silverTotal++; if (curTrophy.unlocked) out.silverUnlocked++; break;
                                default:  out.bronzeTotal++; if (curTrophy.unlocked) out.bronzeUnlocked++; break;
                            }
                            if (curTrophy.unlocked) out.unlockedCount++;
                        }
                        curTrophy = null;
                    }
                } else if (inGroup) {
                    if ("name".equals(tag) && curGroupId >= 0) out.groupNames.put(curGroupId, val);
                    else if ("group".equals(tag)) inGroup = false;
                } else {
                    if ("title-name".equals(tag) && !val.isEmpty()) out.title = val;
                    else if ("npcommid".equals(tag) && !val.isEmpty()) out.npCommId = val;
                }
            }
            ev = p.next();
        }
        Collections.sort(out.items, (a, b) -> Integer.compare(a.id, b.id));
    }

    private static int parseIntSafe(String s, int def) {
        if (s == null) return def;
        try { return Integer.parseInt(s.trim()); } catch (Throwable t) { return def; }
    }

    private static long be32(byte[] b, int o) {
        return ((b[o] & 0xFFL) << 24) | ((b[o + 1] & 0xFFL) << 16)
                | ((b[o + 2] & 0xFFL) << 8) | (b[o + 3] & 0xFFL);
    }

    private static long be64(byte[] b, int o) {
        return (be32(b, o) << 32) | be32(b, o + 4);
    }
}
