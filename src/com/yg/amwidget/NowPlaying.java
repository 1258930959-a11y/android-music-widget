package com.yg.amwidget;

import android.graphics.Bitmap;

/** 小组件要显示的一份播放快照。 */
public final class NowPlaying {
    public String title = "";
    public String artist = "";
    public String album = "";
    public boolean playing;
    public boolean hasSession;
    public boolean noPermission;
    public Bitmap art;
    public long posMs;
    public long durMs;
}
