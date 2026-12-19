package com.yg.amwidget;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;

/** 进程内缓存 + SharedPreferences / 封面文件，保证小组件刷新时能拿到最近状态。 */
public final class StateStore {
    private static final String PREFS = "am_widget_state";
    private static final String ART_FILE = "am_widget_art.png";
    private static NowPlaying sCache;
    private static Bitmap sSavedArt;

    private StateStore() { }

    public static synchronized NowPlaying get(Context ctx) {
        if (sCache != null) return sCache;
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        NowPlaying n = new NowPlaying();
        n.title = sp.getString("title", "");
        n.artist = sp.getString("artist", "");
        n.album = sp.getString("album", "");
        n.playing = sp.getBoolean("playing", false);
        n.hasSession = sp.getBoolean("hasSession", false);
        n.noPermission = sp.getBoolean("noPermission", false);
        n.posMs = sp.getLong("posMs", 0);
        n.durMs = sp.getLong("durMs", 0);
        File f = new File(ctx.getFilesDir(), ART_FILE);
        if (f.exists()) {
            try {
                n.art = BitmapFactory.decodeFile(f.getAbsolutePath());
            } catch (Throwable ignored) { }
        }
        sCache = n;
        return n;
    }

    public static synchronized void save(Context ctx, NowPlaying n) {
        sCache = n;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit()
                    .putString("title", n.title == null ? "" : n.title)
                    .putString("artist", n.artist == null ? "" : n.artist)
                    .putString("album", n.album == null ? "" : n.album)
                    .putBoolean("playing", n.playing)
                    .putBoolean("hasSession", n.hasSession)
                    .putBoolean("noPermission", n.noPermission)
                    .putLong("posMs", n.posMs)
                    .putLong("durMs", n.durMs)
                    .apply();
            File f = new File(ctx.getFilesDir(), ART_FILE);
            if (n.art == null) {
                if (f.exists()) f.delete();
                sSavedArt = null;
            } else if (n.art != sSavedArt) {
                FileOutputStream out = new FileOutputStream(f);
                try {
                    n.art.compress(Bitmap.CompressFormat.PNG, 100, out);
                } finally {
                    out.close();
                }
                sSavedArt = n.art;
            }
        } catch (Throwable ignored) { }
    }
}
