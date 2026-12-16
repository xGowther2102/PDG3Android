package com.pdg3android.xgowther2102;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Curated experimental catalog of popular community GPU driver repositories
 * (Adreno Turnip / Qualcomm 6xx-8xx and Mali/Immortalis PanVK) with live
 * GitHub Releases browser + zip downloader.
 */
public final class DriverRepoClient {

    public static final String FAMILY_ADRENO = "adreno";
    public static final String FAMILY_MALI   = "mali";

    public static final class RepoEntry {
        public final String id;
        public final String ownerRepo;
        public final String displayName;
        public final String family;
        public final String targetTag;
        public final String summary;
        public final int maxReleases;

        RepoEntry(String id, String ownerRepo, String displayName, String family,
                  String targetTag, String summary, int maxReleases) {
            this.id = id;
            this.ownerRepo = ownerRepo;
            this.displayName = displayName;
            this.family = family;
            this.targetTag = targetTag;
            this.summary = summary;
            this.maxReleases = maxReleases;
        }
    }

    public static final class RemoteAsset {
        public String releaseTag = "";
        public String releaseTitle = "";
        public String assetName = "";
        public String downloadUrl = "";
        public long sizeBytes;
        public String publishedAt = "";
    }

    public static final class FetchResult {
        public boolean ok;
        public boolean fromCache;
        public String errorMsg = "";
        public final List<RemoteAsset> assets = new ArrayList<>();
    }

    private static final class CacheEntry {
        final FetchResult result;
        final long fetchedAtMs;
        CacheEntry(FetchResult r, long ts) {
            this.result = r;
            this.fetchedAtMs = ts;
        }
    }

    private static final long CACHE_TTL_MS = 10L * 60L * 1000L;
    private static final ConcurrentHashMap<String, CacheEntry> sReleaseCache = new ConcurrentHashMap<>();

    public interface ProgressListener {
        void onProgress(long downloaded, long total);
        boolean isCancelled();
    }

    public static final RepoEntry[] REPOS = new RepoEntry[] {
        new RepoEntry(
            "whitebelyash_gen8",
            "whitebelyash/AdrenoToolsDrivers",
            "Mainline Turnip & Gen8 (whitebelyash)",
            FAMILY_ADRENO,
            "Adreno 7xx / 8xx",
            "Upstream turnip/gen8 builds (Snapdragon 8 Elite / Adreno 830 & 7xx)",
            8
        ),
        new RepoEntry(
            "k11mch1_adrenotools",
            "K11MCH1/AdrenoToolsDrivers",
            "K11MCH1 Turnip & Qualcomm Official",
            FAMILY_ADRENO,
            "Adreno 6xx / 7xx / 8xx",
            "Primary AdrenoTools hub: Mesa Turnip R8/a8xx & Qualcomm v8xx blobs",
            10
        ),
        new RepoEntry(
            "stevenmxz_adreno",
            "StevenMXZ/Adreno-Tools-Drivers",
            "StevenMXZ Turnip v27 & Qualcomm v88x/v89x",
            FAMILY_ADRENO,
            "Adreno Flagship",
            "Latest Mesa Turnip v27+ and extracted flagship Qualcomm Adreno drivers",
            10
        ),
        new RepoEntry(
            "mrpurple_turnip",
            "mrpurple666/purple-turnip",
            "MrPurple Turnip Custom (T27–T30+)",
            FAMILY_ADRENO,
            "Adreno Turnip",
            "Custom Turnip builds by @Mr_Purple_666 tuned for compatibility & FPS",
            8
        ),
        new RepoEntry(
            "weabchan_ci",
            "Weab-chan/freedreno_turnip-CI",
            "Weab-chan Turnip CI (Adreno 6xx/7xx)",
            FAMILY_ADRENO,
            "Adreno 6xx / 7xx",
            "Classic Turnip CI with patched, experimental & 8 Gen 2/3 builds",
            8
        ),
        new RepoEntry(
            "droid_deck_drivers",
            "Droid-Deck/Drivers",
            "Droid Deck Drivers",
            FAMILY_ADRENO,
            "Adreno 6xx / 7xx / 8xx",
            "Community AdrenoTools & Mesa Turnip packages curated by Droid Deck",
            10
        ),
        new RepoEntry(
            "the412banner_turnip",
            "The412Banner/Banners-Turnip",
            "Banner's Turnip (The412Banner)",
            FAMILY_ADRENO,
            "Adreno Turnip",
            "Turnip builds and tests by The412Banner",
            10
        ),
        new RepoEntry(
            "nihui_turnip",
            "nihui/mesa-turnip-android-driver",
            "nihui Mesa Turnip",
            FAMILY_ADRENO,
            "Adreno Turnip",
            "Mesa Turnip for Android built by nihui",
            10
        ),
        new RepoEntry(
            "bmdhacks_armsx2_turnip",
            "bmdhacks/armsx2-turnip",
            "ARM SX2 Turnip (bmdhacks)",
            FAMILY_ADRENO,
            "Adreno Turnip",
            "AdrenoTools Turnip releases tuned for ARM emulation by bmdhacks",
            10
        ),
        new RepoEntry(
            "faux123_turnip",
            "faux123/turnip-faux123-driver",
            "faux123 Turnip",
            FAMILY_ADRENO,
            "Adreno Turnip",
            "Custom Mesa Turnip builds by faux123",
            10
        ),
        new RepoEntry(
            "sherft2607_turnip",
            "sherft2607/turnip-adreno722-duo",
            "Adreno 722 Duo Turnip (sherft2607)",
            FAMILY_ADRENO,
            "Adreno 7xx",
            "Turnip packages tailored for Adreno 7xx / 722 Duo GPUs",
            10
        ),
        new RepoEntry(
            "alexsanz0902_turnip",
            "AlexSanz0902/turnip-sd865-z",
            "SD865-Z Turnip (AlexSanz0902)",
            FAMILY_ADRENO,
            "Adreno 650 / SD865",
            "Turnip releases tuned for Snapdragon 865 / 870 (Adreno 650)",
            10
        ),
        new RepoEntry(
            "jimvulkan_panvk",
            "JimVulkan/mali-panvk",
            "JimVulkan PanVK (Mesa 27 · Mali / Immortalis)",
            FAMILY_MALI,
            "Mali Bifrost / Valhall",
            "Rootless Mesa PanVK over kbase (/dev/mali0) for Mali & Immortalis GPUs",
            8
        ),
        new RepoEntry(
            "fristonerr_panvk",
            "FristOneRR/FristOneRR-Panvk-Driver",
            "FristOneRR PanVK Mali (Dimensity / G-Series)",
            FAMILY_MALI,
            "Mali G57 / Valhall",
            "Mesa 27 PanVK packages for ARM Mali & MediaTek Dimensity chipsets",
            8
        ),
    };

    private DriverRepoClient() {}

    public static FetchResult fetchReleases(RepoEntry repo) {
        return fetchReleases(repo, false);
    }

    public static FetchResult fetchReleases(RepoEntry repo, boolean forceRefresh) {
        FetchResult res = new FetchResult();
        if (repo == null) {
            res.errorMsg = "null repo";
            return res;
        }
        if (!forceRefresh) {
            CacheEntry cached = sReleaseCache.get(repo.ownerRepo);
            if (cached != null && (System.currentTimeMillis() - cached.fetchedAtMs) < CACHE_TTL_MS) {
                FetchResult copy = new FetchResult();
                copy.ok = cached.result.ok;
                copy.fromCache = true;
                copy.errorMsg = cached.result.errorMsg;
                copy.assets.addAll(cached.result.assets);
                return copy;
            }
        }
        HttpURLConnection conn = null;
        try {
            String apiUrl = "https://api.github.com/repos/" + repo.ownerRepo
                    + "/releases?per_page=" + Math.max(1, repo.maxReleases);
            conn = (HttpURLConnection) new URL(apiUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "PDG3Android-DriverInstaller");

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                res.errorMsg = "HTTP " + code;
                return res;
            }

            String jsonText;
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[16 * 1024];
                int n;
                int total = 0;
                while (total < 1024 * 1024 && (n = is.read(buf)) > 0) {
                    baos.write(buf, 0, n);
                    total += n;
                }
                jsonText = baos.toString(StandardCharsets.UTF_8.name());
            }

            JSONArray arr = new JSONArray(jsonText);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject rel = arr.optJSONObject(i);
                if (rel == null || rel.optBoolean("draft", false)) continue;
                String tag = rel.optString("tag_name", "").trim();
                String rName = rel.optString("name", "").trim();
                String pub = rel.optString("published_at", "").trim();
                if (pub.length() >= 10) pub = pub.substring(0, 10);

                JSONArray assets = rel.optJSONArray("assets");
                if (assets == null) continue;
                for (int j = 0; j < assets.length(); j++) {
                    JSONObject a = assets.optJSONObject(j);
                    if (a == null) continue;
                    String aName = a.optString("name", "").trim();
                    String url = a.optString("browser_download_url", "").trim();
                    if (!aName.toLowerCase(Locale.ROOT).endsWith(".zip") || url.isEmpty()) continue;

                    RemoteAsset ra = new RemoteAsset();
                    ra.releaseTag = tag;
                    ra.releaseTitle = rName.isEmpty() ? tag : rName;
                    ra.assetName = aName;
                    ra.downloadUrl = url;
                    ra.sizeBytes = a.optLong("size", 0L);
                    ra.publishedAt = pub;
                    res.assets.add(ra);
                }
            }
            res.ok = true;
            sReleaseCache.put(repo.ownerRepo, new CacheEntry(res, System.currentTimeMillis()));
            return res;
        } catch (Throwable t) {
            res.errorMsg = t.getClass().getSimpleName();
            return res;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static File downloadZipToCache(Context ctx, String urlStr, String assetName,
                                          ProgressListener listener) throws Exception {
        File cacheDir = new File(ctx.getCacheDir(), "driver_dl");
        if (!cacheDir.exists() && !cacheDir.mkdirs()) {
            throw new IOException("Cannot create cache dir");
        }
        String safeName = (assetName != null && !assetName.isEmpty())
                ? assetName.replaceAll("[^a-zA-Z0-9._-]", "_")
                : ("driver_" + System.currentTimeMillis() + ".zip");
        File part = new File(cacheDir, safeName + ".part");
        File dst = new File(cacheDir, safeName);
        if (part.exists()) part.delete();
        if (dst.exists()) dst.delete();

        HttpURLConnection conn = null;
        try {
            URL u = new URL(urlStr);
            conn = (HttpURLConnection) u.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(25000);
            conn.setRequestProperty("User-Agent", "PDG3Android-DriverInstaller");

            int code = conn.getResponseCode();
            // Handle manual cross-host HTTPS redirects if GitHub CDN bounces
            int hops = 0;
            while ((code == HttpURLConnection.HTTP_MOVED_TEMP || code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == 307 || code == 308) && hops < 5) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) break;
                conn = (HttpURLConnection) new URL(loc).openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(25000);
                conn.setRequestProperty("User-Agent", "PDG3Android-DriverInstaller");
                code = conn.getResponseCode();
                hops++;
            }

            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code);
            }

            long total = conn.getContentLengthLong();
            long done = 0L;
            long lastUi = 0L;
            try (InputStream is = conn.getInputStream();
                 FileOutputStream fos = new FileOutputStream(part)) {
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = is.read(buf)) > 0) {
                    if (listener != null && listener.isCancelled()) {
                        part.delete();
                        return null;
                    }
                    fos.write(buf, 0, n);
                    done += n;
                    if (listener != null) {
                        long now = System.currentTimeMillis();
                        if (now - lastUi >= 100L || (total > 0 && done >= total)) {
                            lastUi = now;
                            listener.onProgress(done, total);
                        }
                    }
                }
                fos.flush();
            }

            if (part.length() < 128) {
                throw new IOException("Empty download");
            }
            byte[] magic = new byte[4];
            try (FileInputStream fis = new FileInputStream(part)) {
                if (fis.read(magic) < 4 || magic[0] != 0x50 || magic[1] != 0x4B) {
                    throw new IOException("Not a valid .zip archive");
                }
            }
            if (!part.renameTo(dst)) {
                throw new IOException("Cannot finalize zip");
            }
            return dst;
        } finally {
            if (conn != null) conn.disconnect();
            if (!dst.exists() && part.exists()) part.delete();
        }
    }
}
