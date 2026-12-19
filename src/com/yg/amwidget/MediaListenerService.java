package com.yg.amwidget;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.MediaDescription;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.util.Log;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;

/**
 * 借「通知使用权」读取系统当前活跃的媒体会话（Apple Music），
 * 一有变化就把新的播放快照推给桌面小组件。
 */
public class MediaListenerService extends NotificationListenerService {

    public static final String APPLE_PKG = "com.apple.android.music";
    private static final int ART_SIZE = 288;
    private static final String TAG = "AMWidget";
    static volatile String sPendingArtUrl;

    private MediaSessionManager mManager;
    private MediaController mController;
    private final Handler mMain = new Handler(Looper.getMainLooper());
    private String mArtKey;
    private Bitmap mArt;
    private String mDownloadingUrl;

    private final Runnable mTick = new Runnable() {
        @Override
        public void run() {
            MediaController c = mController;
            if (c == null) return;
            PlaybackState ps = null;
            try { ps = c.getPlaybackState(); } catch (Throwable ignored) { }
            if (ps == null || ps.getState() != PlaybackState.STATE_PLAYING) return;
            NowPlaying n = StateStore.get(MediaListenerService.this);
            if (!n.playing || !n.hasSession) return;
            n.posMs = computePos(ps);
            NotificationBar.update(MediaListenerService.this, n, n.posMs);
            mMain.postDelayed(this, 1000);
        }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener mSessionsListener =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override
                public void onActiveSessionsChanged(List<MediaController> controllers) {
                    pickController(controllers);
                    refresh();
                }
            };

    private final MediaController.Callback mCallback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) { refresh(); }
        @Override public void onMetadataChanged(MediaMetadata metadata) { refresh(); }
        @Override public void onSessionDestroyed() { pickController(null); refresh(); }
    };

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        mManager = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
        ComponentName cn = new ComponentName(this, MediaListenerService.class);
        try {
            if (mManager != null) {
                mManager.addOnActiveSessionsChangedListener(mSessionsListener, cn, mMain);
                pickController(mManager.getActiveSessions(cn));
            }
        } catch (Throwable t) {
            pickController(null);
        }
        refresh();
    }

    @Override
    public void onListenerDisconnected() {
        scheduleTick(false);
        try {
            if (mManager != null) {
                mManager.removeOnActiveSessionsChangedListener(mSessionsListener);
            }
        } catch (Throwable ignored) { }
        pickController(null);
        publish(null);
        super.onListenerDisconnected();
    }

    private void pickController(List<MediaController> controllers) {
        MediaController playing = null, paused = null;
        if (controllers != null) {
            for (MediaController c : controllers) {
                if (!APPLE_PKG.equals(c.getPackageName())) continue;
                if (isPlaying(c)) { playing = c; break; }
                if (paused == null) paused = c;
            }
        }
        bind(playing != null ? playing : paused);
    }

    private static boolean isPlaying(MediaController c) {
        try {
            PlaybackState ps = c.getPlaybackState();
            return ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
        } catch (Throwable t) {
            return false;
        }
    }

    private void bind(MediaController c) {
        if (mController == c) return;
        if (mController != null) {
            try { mController.unregisterCallback(mCallback); } catch (Throwable ignored) { }
        }
        mController = c;
        if (mController != null) {
            try { mController.registerCallback(mCallback, mMain); } catch (Throwable ignored) { }
        }
    }

    private void refresh() {
        MediaController c = mController;
        if (c == null) {
            scheduleTick(false);
            publish(null);
            return;
        }
        PlaybackState ps = null;
        MediaMetadata md = null;
        try { ps = c.getPlaybackState(); } catch (Throwable ignored) { }
        try { md = c.getMetadata(); } catch (Throwable ignored) { }
        NowPlaying n = new NowPlaying();
        n.hasSession = true;
        n.playing = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
        if (ps != null) n.posMs = computePos(ps);
        if (md != null) {
            n.title = nz(md.getString(MediaMetadata.METADATA_KEY_TITLE));
            n.artist = nz(md.getString(MediaMetadata.METADATA_KEY_ARTIST));
            if (n.artist.isEmpty()) n.artist = nz(md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST));
            n.album = nz(md.getString(MediaMetadata.METADATA_KEY_ALBUM));
            try {
                long dur = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
                if (dur > 0) n.durMs = dur;
            } catch (Throwable ignored) { }
            String key = n.title + "\n" + n.album;
            if (!key.equals(mArtKey)) {
                mArtKey = key;
                mArt = loadArt(this, md);
                checkPendingArt(mArtKey);
            }
            n.art = mArt;
        } else {
            n.art = mArt;
        }
        if (n.title.isEmpty()) n.title = "Apple Music";
        publish(n);
        scheduleTick(n.playing);
    }

    private void scheduleTick(boolean playing) {
        mMain.removeCallbacks(mTick);
        if (playing) mMain.postDelayed(mTick, 1000);
    }

    static long computePos(PlaybackState ps) {
        if (ps == null) return 0;
        long pos = ps.getPosition();
        if (ps.getState() == PlaybackState.STATE_PLAYING) {
            long dt = android.os.SystemClock.elapsedRealtime() - ps.getLastPositionUpdateTime();
            float speed = ps.getPlaybackSpeed();
            if (dt > 0 && speed > 0) pos += (long) (dt * speed);
        }
        return Math.max(0, pos);
    }

    private void publish(NowPlaying n) {
        if (n == null) {
            n = new NowPlaying();
            n.title = "Apple Music";
            mArtKey = null;
            mArt = null;
        }
        StateStore.save(this, n);
        WidgetProvider.refreshAll(this);
    }

    private static String nz(String s) { return s == null ? "" : s; }

    static Bitmap loadArt(Context ctx, MediaMetadata md) {
        Bitmap b = null;
        try { b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART); } catch (Throwable ignored) { }
        if (b == null) {
            try { b = md.getBitmap(MediaMetadata.METADATA_KEY_ART); } catch (Throwable ignored) { }
        }
        if (b == null) {
            try { b = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON); } catch (Throwable ignored) { }
        }
        if (b == null) {
            String uri = null;
            try { uri = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI); } catch (Throwable ignored) { }
            if (uri == null) {
                try { uri = md.getString(MediaMetadata.METADATA_KEY_ART_URI); } catch (Throwable ignored) { }
            }
            if (uri == null) {
                try { uri = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI); } catch (Throwable ignored) { }
            }
            if (uri == null) {
                try {
                    MediaDescription d = md.getDescription();
                    if (d != null && d.getIconUri() != null) uri = d.getIconUri().toString();
                } catch (Throwable ignored) { }
            }
            if (uri != null) {
                if (uri.startsWith("http://") || uri.startsWith("https://")) {
                    sPendingArtUrl = uri;
                } else {
                    try (InputStream in = ctx.getContentResolver().openInputStream(Uri.parse(uri))) {
                        if (in != null) b = BitmapFactory.decodeStream(in);
                    } catch (Throwable ignored) { }
                }
            }
        }
        if (b == null) return null;
        return square(b, ART_SIZE);
    }

    private void checkPendingArt(String key) {
        final String url = sPendingArtUrl;
        sPendingArtUrl = null;
        if (url == null || url.equals(mDownloadingUrl)) return;
        mDownloadingUrl = url;
        final String wantKey = key;
        new Thread(new Runnable() {
            @Override
            public void run() {
                Bitmap b = null;
                HttpURLConnection c = null;
                try {
                    URL u = new URL(url);
                    c = (HttpURLConnection) u.openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setInstanceFollowRedirects(true);
                    try (InputStream in = c.getInputStream()) {
                        b = BitmapFactory.decodeStream(in);
                    }
                } catch (Throwable t) {
                    Log.d(TAG, "download art failed " + t);
                } finally {
                    if (c != null) c.disconnect();
                }
                final Bitmap fb = b == null ? null : square(b, ART_SIZE);
                mMain.post(new Runnable() {
                    @Override
                    public void run() {
                        if (url.equals(mDownloadingUrl)) mDownloadingUrl = null;
                        if (fb != null && wantKey.equals(mArtKey)) {
                            mArt = fb;
                            refresh();
                        }
                    }
                });
            }
        }, "amw-art").start();
    }

    static Bitmap square(Bitmap src, int size) {
        try {
            int w = src.getWidth(), h = src.getHeight();
            int s = Math.min(w, h);
            if (s <= 0) return null;
            Bitmap crop = Bitmap.createBitmap(src, (w - s) / 2, (h - s) / 2, s, s);
            return Bitmap.createScaledBitmap(crop, size, size, true);
        } catch (Throwable t) {
            return src;
        }
    }

    /** 任意组件都可以用：拿到当前 Apple Music 的 MediaController，没权限时返回 null。 */
    public static MediaController findController(Context ctx) {
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) return null;
            List<MediaController> list =
                    msm.getActiveSessions(new ComponentName(ctx, MediaListenerService.class));
            MediaController paused = null;
            for (MediaController c : list) {
                if (!APPLE_PKG.equals(c.getPackageName())) continue;
                if (isPlaying(c)) return c;
                if (paused == null) paused = c;
            }
            return paused;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 直接从系统会话列表构建快照（provider / activity 用，不依赖服务在不在）。 */
    public static NowPlaying fetch(Context ctx) {
        NowPlaying n = new NowPlaying();
        n.title = "Apple Music";
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> list =
                    msm.getActiveSessions(new ComponentName(ctx, MediaListenerService.class));
            MediaController playing = null, paused = null;
            for (MediaController c : list) {
                if (!APPLE_PKG.equals(c.getPackageName())) continue;
                if (isPlaying(c)) { playing = c; break; }
                if (paused == null) paused = c;
            }
            MediaController c = playing != null ? playing : paused;
            if (c == null) return n;
            PlaybackState ps = c.getPlaybackState();
            MediaMetadata md = c.getMetadata();
            n.hasSession = true;
            n.playing = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
            if (ps != null) n.posMs = computePos(ps);
            if (md != null) {
                n.title = nz(md.getString(MediaMetadata.METADATA_KEY_TITLE));
                n.artist = nz(md.getString(MediaMetadata.METADATA_KEY_ARTIST));
                if (n.artist.isEmpty()) n.artist = nz(md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST));
                n.album = nz(md.getString(MediaMetadata.METADATA_KEY_ALBUM));
                try {
                    long dur = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
                    if (dur > 0) n.durMs = dur;
                } catch (Throwable ignored) { }
                n.art = loadArt(ctx, md);
            }
            if (n.title.isEmpty()) n.title = "Apple Music";
        } catch (SecurityException e) {
            n = new NowPlaying();
            n.title = "开启通知使用权";
            n.noPermission = true;
        } catch (Throwable t) {
            n = new NowPlaying();
            n.title = "Apple Music";
        }
        return n;
    }
}
