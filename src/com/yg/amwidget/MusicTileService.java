package com.yg.amwidget;

import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** 控制中心（下拉快捷开关）里的 Apple Music 播放条磁贴：点一下播放 / 暂停。 */
public class MusicTileService extends TileService {
    private final Handler mMain = new Handler(Looper.getMainLooper());

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onTileAdded() {
        super.onTileAdded();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        WidgetProvider.handleAction(this, WidgetProvider.ACTION_TOGGLE);
        mMain.postDelayed(new Runnable() {
            @Override public void run() { updateTile(); }
        }, 350);
        mMain.postDelayed(new Runnable() {
            @Override public void run() { updateTile(); }
        }, 1100);
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) return;
        NowPlaying n = MediaListenerService.fetch(this);
        boolean playing = n.hasSession && n.playing;
        String title = n.hasSession && n.title != null && !n.title.isEmpty() ? n.title : "Apple Music";
        if (title.length() > 12) title = title.substring(0, 12) + "…";
        try {
            tile.setIcon(Icon.createWithResource(this, playing ? R.drawable.ic_pause : R.drawable.ic_play));
        } catch (Throwable ignored) { }
        tile.setLabel(title);
        tile.setState(playing ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
    }
}
