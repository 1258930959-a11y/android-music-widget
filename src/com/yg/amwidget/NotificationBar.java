package com.yg.amwidget;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

/** 下拉通知栏里的液态玻璃播放条。 */
public final class NotificationBar {
    public static final int ID = 1001;
    public static final String CHANNEL = "am_playing_bar";

    private NotificationBar() { }

    public static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL,
                ctx.getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }

    public static void update(Context ctx, NowPlaying n, long posMs) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (n == null || !n.hasSession || n.noPermission) {
            cancel(ctx, nm);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        ensureChannel(ctx);

        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.notification_bar);
        String title = n.title == null || n.title.isEmpty() ? "Apple Music" : n.title;
        String sub = join(n.artist, n.album);
        if (sub.isEmpty()) sub = "Apple Music";
        rv.setTextViewText(R.id.bar_title, title);
        rv.setTextViewText(R.id.bar_sub, sub);

        Bitmap bg = Glass.blurCached(n.art);
        if (bg != null) rv.setImageViewBitmap(R.id.bar_bg, bg);
        else rv.setImageViewResource(R.id.bar_bg, R.drawable.bar_bg);
        if (n.art != null) rv.setImageViewBitmap(R.id.bar_cover, n.art);
        else rv.setImageViewResource(R.id.bar_cover, R.drawable.cover_placeholder);
        rv.setImageViewResource(R.id.bar_toggle, n.playing ? R.drawable.ic_pause : R.drawable.ic_play);

        if (n.durMs > 0) {
            rv.setViewVisibility(R.id.bar_progress, View.VISIBLE);
            long permille = posMs * 1000 / n.durMs;
            if (permille < 0) permille = 0;
            if (permille > 1000) permille = 1000;
            rv.setProgressBar(R.id.bar_progress, 1000, (int) permille, false);
        } else {
            rv.setViewVisibility(R.id.bar_progress, View.GONE);
        }

        rv.setOnClickPendingIntent(R.id.bar_root, WidgetProvider.openPending(ctx, false));
        rv.setOnClickPendingIntent(R.id.bar_toggle, WidgetProvider.actionPending(ctx, WidgetProvider.ACTION_TOGGLE, 11));
        rv.setOnClickPendingIntent(R.id.bar_prev, WidgetProvider.actionPending(ctx, WidgetProvider.ACTION_PREV, 12));
        rv.setOnClickPendingIntent(R.id.bar_next, WidgetProvider.actionPending(ctx, WidgetProvider.ACTION_NEXT, 13));

        Notification.Builder b = new Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile_note)
                .setCustomContentView(rv)
                .setCustomBigContentView(rv)
                .setContentIntent(WidgetProvider.openPending(ctx, false))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setVisibility(Notification.VISIBILITY_PUBLIC);
        try {
            nm.notify(ID, b.build());
        } catch (Throwable ignored) { }
    }

    public static void cancel(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) cancel(ctx, nm);
    }

    private static void cancel(Context ctx, NotificationManager nm) {
        try { nm.cancel(ID); } catch (Throwable ignored) { }
    }

    private static String join(String a, String b) {
        boolean ea = a == null || a.isEmpty();
        boolean eb = b == null || b.isEmpty();
        if (ea) return eb ? "" : b;
        if (eb) return a;
        return a + " · " + b;
    }
}
