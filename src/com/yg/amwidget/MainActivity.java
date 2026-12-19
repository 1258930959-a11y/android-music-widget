package com.yg.amwidget;

import android.app.Activity;
import android.app.StatusBarManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private TextView mStatus;
    private TextView mStatusHint;
    private TextView mNow;
    private ImageView mNowCover;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mStatus = findViewById(R.id.status);
        mStatusHint = findViewById(R.id.status_hint);
        mNow = findViewById(R.id.now_text);
        mNowCover = findViewById(R.id.now_cover);

        findViewById(R.id.btn_perm).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openListenerSettings(); }
        });
        findViewById(R.id.btn_pin).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pinWidget(); }
        });
        findViewById(R.id.btn_refresh).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { refreshNow(); }
        });
        findViewById(R.id.btn_bar).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { enableBar(); }
        });
        findViewById(R.id.btn_tile).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { addTile(); }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionView();
        refreshNow();
    }

    private void updatePermissionView() {
        boolean on = isListenerEnabled(this);
        if (on) {
            mStatus.setText("已开启");
            mStatus.setTextColor(getResources().getColor(R.color.green, getTheme()));
            mStatusHint.setText("小组件会实时显示 Apple Music 的播放状态");
        } else {
            mStatus.setText("未开启");
            mStatus.setTextColor(getResources().getColor(R.color.red, getTheme()));
            mStatusHint.setText("点下面的「开启通知使用权」，在系统列表里找到「Apple Music 小组件」并允许");
        }
    }

    public static boolean isListenerEnabled(Context ctx) {
        try {
            String enabled = Settings.Secure.getString(
                    ctx.getContentResolver(), "enabled_notification_listeners");
            if (enabled == null) return false;
            ComponentName me = new ComponentName(ctx, MediaListenerService.class);
            for (String s : enabled.split(":")) {
                ComponentName cn = ComponentName.unflattenFromString(s);
                if (me.equals(cn)) return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    private void openListenerSettings() {
        ComponentName cn = new ComponentName(this, MediaListenerService.class);
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS);
                i.putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, cn.flattenToString());
                startActivity(i);
                return;
            } catch (Throwable ignored) { }
        }
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Throwable t) {
            Toast.makeText(this, "请到 设置 → 通知使用权 里开启", Toast.LENGTH_LONG).show();
        }
    }

    private void pinWidget() {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(this);
            ComponentName cn = new ComponentName(this, WidgetProvider.class);
            if (Build.VERSION.SDK_INT >= 26 && mgr.isRequestPinAppWidgetSupported()) {
                boolean ok = mgr.requestPinAppWidget(cn, null, null);
                if (ok) {
                    Toast.makeText(this, "按桌面弹窗确认即可添加", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            Toast.makeText(this, "长按桌面空白处 → 小组件 → Apple Music 小组件",
                    Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "长按桌面空白处 → 小组件 → Apple Music 小组件",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void refreshNow() {
        NowPlaying n = MediaListenerService.fetch(this);
        StateStore.save(this, n);
        WidgetProvider.refreshAll(this);
        if (n.noPermission) {
            mNow.setText("还没有通知使用权。点上面的按钮 1 去开启。");
            mNowCover.setImageResource(R.drawable.cover_placeholder);
        } else if (!n.hasSession) {
            mNow.setText("当前没有 Apple Music 会话——打开 Apple Music 播一首歌试试。");
            mNowCover.setImageResource(R.drawable.cover_placeholder);
        } else {
            String sub = (n.artist == null ? "" : n.artist)
                    + (n.album == null || n.album.isEmpty() ? "" : " · " + n.album);
            mNow.setText((n.playing ? "正在播放\n" : "已暂停\n") + n.title
                    + (sub.isEmpty() ? "" : "\n" + sub));
            Bitmap b = n.art;
            if (b != null) mNowCover.setImageBitmap(b);
            else mNowCover.setImageResource(R.drawable.cover_placeholder);
        }
    }

    private void enableBar() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1001);
            return;
        }
        NowPlaying n = MediaListenerService.fetch(this);
        StateStore.save(this, n);
        WidgetProvider.refreshAll(this);
        Toast.makeText(this, n.hasSession ? "通知栏播放条已开启" : "已允许；播放 Apple Music 后通知栏会出现播放条",
                Toast.LENGTH_LONG).show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1001) {
            boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (ok) enableBar();
            else Toast.makeText(this, "没给通知权限，通知栏播放条不会出现", Toast.LENGTH_LONG).show();
        }
    }

    private void addTile() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                StatusBarManager sbm = getSystemService(StatusBarManager.class);
                if (sbm != null) {
                    sbm.requestAddTileService(
                            new ComponentName(this, MusicTileService.class),
                            getString(R.string.tile_label),
                            Icon.createWithResource(this, R.drawable.ic_tile_note),
                            getMainExecutor(),
                            new java.util.function.Consumer<Integer>() {
                                @Override
                                public void accept(Integer result) {
                                    int r = result == null ? -1 : result;
                                    if (r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED
                                            || r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                                        Toast.makeText(MainActivity.this, "播放条已加到控制中心",
                                                Toast.LENGTH_SHORT).show();
                                    } else {
                                        Toast.makeText(MainActivity.this,
                                                "没加成？到控制中心「编辑」里手动加 Apple Music",
                                                Toast.LENGTH_LONG).show();
                                    }
                                }
                            });
                    return;
                }
            } catch (Throwable ignored) { }
        }
        Toast.makeText(this, "到控制中心的「编辑」里找到 Apple Music 播放条加进去",
                Toast.LENGTH_LONG).show();
    }
}
