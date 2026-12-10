package com.pdg3android.xgowther2102;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.SoundPool;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Reproductor de efectos de sonido de consola basado en SoundPool + res/raw/*.wav.
 * Baja latencia (<5 ms), sin bloqueos ni recortes por startThreshold en AudioFlinger.
 */
final class UiSfxPlayer {

    enum Sfx {
        TAB(R.raw.sfx_tab),
        MOVE(R.raw.sfx_move),
        CONFIRM(R.raw.sfx_confirm),
        TOGGLE_ON(R.raw.sfx_toggle_on),
        TOGGLE_OFF(R.raw.sfx_toggle_off),
        BACK(R.raw.sfx_back),
        LAUNCH(R.raw.sfx_launch),
        ALERT(R.raw.sfx_alert),
        SHUTTER(R.raw.sfx_shutter),
        TROPHY(R.raw.sfx_trophy);

        final int resId;
        Sfx(int resId) { this.resId = resId; }
    }

    private static SoundPool sPool;
    private static final Map<Sfx, Integer> sSampleIds = new EnumMap<>(Sfx.class);
    private static final Map<Integer, Boolean> sLoaded = new HashMap<>();
    private static volatile int sPendingPlaySampleId = 0;

    private UiSfxPlayer() {}

    static boolean isEnabled(Context ctx) {
        if (ctx == null) return true;
        SharedPreferences prefs = ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE);
        return prefs.getBoolean(ConsoleTheme.PREF_SFX, true);
    }

    static void setEnabled(Context ctx, boolean enabled) {
        if (ctx == null) return;
        ctx.getSharedPreferences("dod3_android", Context.MODE_PRIVATE)
                .edit().putBoolean(ConsoleTheme.PREF_SFX, enabled).apply();
    }

    static synchronized void init(Context ctx) {
        if (ctx == null) return;
        try {
            if (sPool == null) {
                Context appCtx = ctx.getApplicationContext();
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                sPool = new SoundPool.Builder()
                        .setMaxStreams(6)
                        .setAudioAttributes(attrs)
                        .build();
                sPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
                    if (status == 0) {
                        synchronized (sLoaded) {
                            sLoaded.put(sampleId, Boolean.TRUE);
                        }
                        if (sPendingPlaySampleId == sampleId) {
                            sPendingPlaySampleId = 0;
                            try {
                                pool.play(sampleId, 0.85f, 0.85f, 1, 0, 1.0f);
                            } catch (Throwable ignored) {}
                        }
                    }
                });
                for (Sfx s : Sfx.values()) {
                    int id = sPool.load(appCtx, s.resId, 1);
                    sSampleIds.put(s, id);
                }
            }
        } catch (Throwable ignored) {}
    }

    static void play(Context ctx, Sfx sfx) {
        if (ctx == null || sfx == null || !isEnabled(ctx)) return;
        try {
            init(ctx);
            SoundPool pool = sPool;
            Integer sampleIdObj = sSampleIds.get(sfx);
            if (pool == null || sampleIdObj == null || sampleIdObj <= 0) return;
            int sampleId = sampleIdObj;
            boolean ready;
            synchronized (sLoaded) {
                ready = Boolean.TRUE.equals(sLoaded.get(sampleId));
            }
            if (ready) {
                pool.play(sampleId, 0.85f, 0.85f, 1, 0, 1.0f);
            } else {
                sPendingPlaySampleId = sampleId;
            }
        } catch (Throwable ignored) {}
    }
}
