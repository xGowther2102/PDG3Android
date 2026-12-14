package com.pdg3android.xgowther2102;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.Locale;

/**
 * Optional Android system notifications when a new PDG3Android release is detected.
 */
public final class UpdateNotifier {

    public static final String CHANNEL_ID = "pdg3_updates";
    public static final int NOTIF_ID = 3001;
    public static final String EXTRA_OPEN_UPDATES = "pdg3_open_updates";

    private UpdateNotifier() {}

    private static boolean isSpanish(Context ctx) {
        try {
            if (ctx != null) {
                Locale loc = ctx.getResources().getConfiguration().getLocales().get(0);
                if (loc != null) return "es".equalsIgnoreCase(loc.getLanguage());
            }
        } catch (Throwable ignored) {}
        return "es".equalsIgnoreCase(Locale.getDefault().getLanguage());
    }

    public static boolean hasPermission(Context ctx) {
        if (ctx == null) return false;
        if (Build.VERSION.SDK_INT < 33) return true;
        return ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static void ensureChannel(Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            boolean es = isSpanish(ctx);
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    es ? "Actualizaciones de PDG3Android" : "PDG3Android Updates",
                    NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription(es
                    ? "Avisos opcionales cuando sale una nueva versi\u00F3n del proyecto."
                    : "Optional alerts when a new version of the project is released.");
            nm.createNotificationChannel(ch);
        } catch (Throwable ignored) {}
    }

    public static void postUpdateNotification(Context ctx, UpdateChecker.Result res, SharedPreferences prefs) {
        if (ctx == null || res == null || !res.ok || !res.updateAvailable) return;
        if (!hasPermission(ctx)) return;

        String tag = (res.latestTag != null) ? res.latestTag.trim() : "";
        if (prefs != null && !tag.isEmpty()) {
            String lastTag = prefs.getString("last_notified_tag", "");
            if (tag.equals(lastTag)) return;
        }

        ensureChannel(ctx);
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            boolean es = isSpanish(ctx);
            Intent intent = new Intent(ctx, LauncherActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            intent.putExtra(EXTRA_OPEN_UPDATES, true);

            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(ctx, NOTIF_ID, intent, piFlags);

            String title = es ? "Nueva versi\u00F3n disponible" : "New version available";
            String body = tag.isEmpty()
                    ? (es ? "Hay una actualizaci\u00F3n de PDG3Android lista. Toca para ver los cambios."
                          : "A PDG3Android update is available. Tap to view changes.")
                    : (es ? ("PDG3Android " + tag + " lista. Toca para ver los cambios.")
                          : ("PDG3Android " + tag + " is out. Tap to view changes."));

            Notification.Builder b = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    ? new Notification.Builder(ctx, CHANNEL_ID)
                    : new Notification.Builder(ctx);
            b.setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setAutoCancel(true)
                    .setContentIntent(pi);

            nm.notify(NOTIF_ID, b.build());
            if (prefs != null && !tag.isEmpty()) {
                prefs.edit().putString("last_notified_tag", tag).apply();
            }
        } catch (RuntimeException ignored) {}
    }
}
