package com.yg.amwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.TileService;
import android.view.KeyEvent;
import android.graphics.Bitmap;
import android.widget.RemoteViews;

public class WidgetProvider extends AppWidgetProvider {

    public static final String ACTION_TOGGLE = "com.yg.amwidget.ACTION_TOGGLE";
    public static final String ACTION_NEXT = "com.yg.amwidget.ACTION_NEXT";
    public static final String ACTION_PREV = "com.yg.amwidget.ACTION_PREV";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        NowPlaying n = MediaListenerService.fetch(context);
        StateStore.save(context, n);
        for (int id : appWidgetIds) render(context, appWidgetManager, id, n);
    }

    @Override
    public void onReceive(Context context, final Intent intent) {
        final String action = intent == null ? null : intent.getAction();
        if (ACTION_TOGGLE.equals(action) || ACTION_NEXT.equals(action) || ACTION_PREV.equals(action)) {
            handleAction(context, action);
            final PendingResult result = goAsync();
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        NowPlaying n = MediaListenerService.fetch(context);
                        StateStore.save(context, n);
                        refreshAll(context);
                    } finally {
                        result.finish();
                    }
                }
            }, 500);
            return;
        }
        super.onReceive(context, intent);
    }

    public static void refreshAll(Context context) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(context, WidgetProvider.class));
            NowPlaying n = StateStore.get(context);
            for (int id : ids) render(context, mgr, id, n);
            NotificationBar.update(context, n, n.posMs);
            try {
                TileService.requestListeningState(context,
                        new ComponentName(context, MusicTileService.class));
            } catch (Throwable ignored) { }
        } catch (Throwable ignored) { }
    }

    static void render(Context ctx, AppWidgetManager mgr, int id, NowPlaying n) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_am);

        String title;
        String sub;
        String state = "";
        int stateColor = ctx.getColor(R.color.text_dim);
        if (n.noPermission) {
            title = "开启通知使用权";
            sub = "点按这里打开 App 设置";
            state = "未开启";
            stateColor = ctx.getColor(R.color.red);
        } else if (!n.hasSession) {
            title = "Apple Music";
            sub = ctx.getString(R.string.idle_sub);
        } else {
            title = n.title == null || n.title.isEmpty() ? "Apple Music" : n.title;
            sub = join(n.artist, n.album);
            if (sub.isEmpty()) sub = "Apple Music";
            state = n.playing ? "正在播放" : "已暂停";
            if (n.playing) stateColor = ctx.getColor(R.color.state_play);
        }
        rv.setTextViewText(R.id.w_title, title);
        rv.setTextViewText(R.id.w_sub, sub);
        rv.setTextViewText(R.id.w_state, state);
        rv.setTextColor(R.id.w_state, stateColor);

        if (n.art != null) {
            rv.setImageViewBitmap(R.id.w_cover, n.art);
        } else {
            rv.setImageViewResource(R.id.w_cover, R.drawable.cover_placeholder);
        }
        Bitmap bg = Glass.blurCached(n.art);
        if (bg != null) {
            rv.setImageViewBitmap(R.id.w_bg, bg);
        } else {
            rv.setImageViewResource(R.id.w_bg, R.drawable.widget_bg);
        }
        rv.setImageViewResource(R.id.w_toggle,
                n.playing ? R.drawable.ic_pause : R.drawable.ic_play);

        rv.setOnClickPendingIntent(R.id.w_root, openPending(ctx, n.noPermission));
        rv.setOnClickPendingIntent(R.id.w_toggle, actionPending(ctx, ACTION_TOGGLE, 11));
        rv.setOnClickPendingIntent(R.id.w_prev, actionPending(ctx, ACTION_PREV, 12));
        rv.setOnClickPendingIntent(R.id.w_next, actionPending(ctx, ACTION_NEXT, 13));
        mgr.updateAppWidget(id, rv);
    }

    private static String join(String a, String b) {
        boolean ea = a == null || a.isEmpty();
        boolean eb = b == null || b.isEmpty();
        if (ea) return eb ? "" : b;
        if (eb) return a;
        return a + " · " + b;
    }

    static PendingIntent openPending(Context ctx, boolean openSettings) {
        Intent i = null;
        if (!openSettings) {
            try {
                i = ctx.getPackageManager().getLaunchIntentForPackage(MediaListenerService.APPLE_PKG);
            } catch (Throwable ignored) { }
        }
        if (i == null) {
            i = new Intent(ctx, MainActivity.class);
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, 10, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent actionPending(Context ctx, String action, int code) {
        Intent i = new Intent(ctx, WidgetProvider.class);
        i.setAction(action);
        return PendingIntent.getBroadcast(ctx, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void handleAction(Context ctx, String action) {
        boolean done = false;
        MediaController c = MediaListenerService.findController(ctx);
        if (c != null) {
            try {
                MediaController.TransportControls tc = c.getTransportControls();
                if (ACTION_TOGGLE.equals(action)) {
                    PlaybackState ps = c.getPlaybackState();
                    if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) tc.pause();
                    else tc.play();
                    done = true;
                } else if (ACTION_NEXT.equals(action)) {
                    tc.skipToNext();
                    done = true;
                } else if (ACTION_PREV.equals(action)) {
                    tc.skipToPrevious();
                    done = true;
                }
            } catch (Throwable ignored) { }
        }
        if (!done) {
            try {
                AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
                if (am == null) return;
                int key;
                if (ACTION_TOGGLE.equals(action)) key = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
                else if (ACTION_NEXT.equals(action)) key = KeyEvent.KEYCODE_MEDIA_NEXT;
                else key = KeyEvent.KEYCODE_MEDIA_PREVIOUS;
                am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
                am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
            } catch (Throwable ignored) { }
        }
    }
}
