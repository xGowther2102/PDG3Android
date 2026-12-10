package com.pdg3android.xgowther2102;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

/**
 * Reproductor singleton de música de fondo para el launcher basado en MediaPlayer.
 * Soporta dos pistas integradas (loop continuo y versión con fade-in/out) o apagado,
 * control de volumen en vivo y pausa automática al entrar al juego o minimizar.
 */
final class MenuBgmPlayer {

    private static final float MAX_SCALE = 0.78f;
    private static final int DEFAULT_VOL_PCT = 55;

    private static MediaPlayer sPlayer;
    private static String sLoadedMode;
    private static boolean sPrepared = false;
    private static Context sAppCtx;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static Runnable sRampTask;

    private MenuBgmPlayer() {}

    static String getMode(Context ctx) {
        if (ctx == null) return ConsoleTheme.BGM_MODE_LOOP;
        SharedPreferences prefs = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        String mode = prefs.getString(ConsoleTheme.PREF_BGM_MODE, ConsoleTheme.BGM_MODE_LOOP);
        if (!ConsoleTheme.BGM_MODE_FADE.equals(mode) && !ConsoleTheme.BGM_MODE_OFF.equals(mode)) {
            return ConsoleTheme.BGM_MODE_LOOP;
        }
        return mode;
    }

    static synchronized void setMode(Context ctx, String mode) {
        if (ctx == null) return;
        String clean = ConsoleTheme.BGM_MODE_FADE.equals(mode) ? ConsoleTheme.BGM_MODE_FADE
                : ConsoleTheme.BGM_MODE_OFF.equals(mode) ? ConsoleTheme.BGM_MODE_OFF
                : ConsoleTheme.BGM_MODE_LOOP;
        ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE)
                .edit().putString(ConsoleTheme.PREF_BGM_MODE, clean).apply();
        if (ConsoleTheme.BGM_MODE_OFF.equals(clean)) {
            stopAndRelease();
        } else {
            if (!clean.equals(sLoadedMode)) {
                stopAndRelease();
            }
            startOrResume(ctx);
        }
    }

    static int getVolumePercent(Context ctx) {
        if (ctx == null) return DEFAULT_VOL_PCT;
        SharedPreferences prefs = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        int pct = prefs.getInt(ConsoleTheme.PREF_BGM_VOL, DEFAULT_VOL_PCT);
        return Math.max(0, Math.min(100, pct));
    }

    static synchronized void setVolumePercent(Context ctx, int pct) {
        if (ctx == null) return;
        int clean = Math.max(0, Math.min(100, pct));
        ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE)
                .edit().putInt(ConsoleTheme.PREF_BGM_VOL, clean).apply();
        sAppCtx = ctx.getApplicationContext();
        cancelRamp();
        applyVolume(clean);
    }

    static synchronized void startOrResume(Context ctx) {
        if (ctx == null) return;
        sAppCtx = ctx.getApplicationContext();
        String mode = getMode(sAppCtx);
        if (ConsoleTheme.BGM_MODE_OFF.equals(mode)) {
            stopAndRelease();
            return;
        }
        try {
            if (sPlayer != null && sPrepared && mode.equals(sLoadedMode)) {
                if (!sPlayer.isPlaying()) {
                    sPlayer.setVolume(0f, 0f);
                    sPlayer.start();
                    rampToTargetVolume(300L);
                } else {
                    applyVolume(getVolumePercent(sAppCtx));
                }
                return;
            }
            stopAndRelease();
            int resId = ConsoleTheme.BGM_MODE_FADE.equals(mode)
                    ? R.raw.bgm_menu_fade
                    : R.raw.bgm_menu_loop;
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            AssetFileDescriptor afd = sAppCtx.getResources().openRawResourceFd(resId);
            if (afd == null) {
                mp.release();
                return;
            }
            try {
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            } finally {
                try { afd.close(); } catch (Throwable ignored) {}
            }
            mp.setLooping(true);
            mp.setVolume(0f, 0f);
            mp.setOnErrorListener((player, what, extra) -> {
                stopAndRelease();
                return true;
            });
            mp.prepare();
            sPlayer = mp;
            sLoadedMode = mode;
            sPrepared = true;
            mp.start();
            rampToTargetVolume(350L);
        } catch (Throwable ignored) {
            stopAndRelease();
        }
    }

    static synchronized void pause() {
        cancelRamp();
        try {
            if (sPlayer != null && sPrepared && sPlayer.isPlaying()) {
                sPlayer.pause();
            }
        } catch (Throwable ignored) {}
    }

    static synchronized void stopAndRelease() {
        cancelRamp();
        MediaPlayer mp = sPlayer;
        sPlayer = null;
        sLoadedMode = null;
        sPrepared = false;
        if (mp != null) {
            try {
                if (mp.isPlaying()) mp.stop();
            } catch (Throwable ignored) {}
            try {
                mp.reset();
            } catch (Throwable ignored) {}
            try {
                mp.release();
            } catch (Throwable ignored) {}
        }
    }

    private static void applyVolume(int pct) {
        try {
            if (sPlayer != null && sPrepared) {
                float v = (pct / 100f) * MAX_SCALE;
                sPlayer.setVolume(v, v);
            }
        } catch (Throwable ignored) {}
    }

    private static void cancelRamp() {
        if (sRampTask != null) {
            sHandler.removeCallbacks(sRampTask);
            sRampTask = null;
        }
    }

    private static void rampToTargetVolume(long durationMs) {
        cancelRamp();
        final Context ctx = sAppCtx;
        if (ctx == null || sPlayer == null || !sPrepared) return;
        final float target = (getVolumePercent(ctx) / 100f) * MAX_SCALE;
        final int steps = Math.max(1, (int) (durationMs / 30L));
        final int[] step = { 0 };
        sRampTask = new Runnable() {
            @Override
            public void run() {
                synchronized (MenuBgmPlayer.class) {
                    if (sPlayer == null || !sPrepared || sRampTask != this) return;
                    step[0]++;
                    float frac = Math.min(1f, step[0] / (float) steps);
                    float v = target * frac;
                    try {
                        sPlayer.setVolume(v, v);
                    } catch (Throwable ignored) {
                        return;
                    }
                    if (step[0] < steps) {
                        sHandler.postDelayed(this, 30L);
                    } else {
                        sRampTask = null;
                    }
                }
            }
        };
        sHandler.post(sRampTask);
    }
}
