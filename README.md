<p align="center">
  <img src="icon.png" width="112" alt="Apple Music 小组件图标">
</p>

<h1 align="center">Apple Music 小组件 · Android</h1>

<p align="center">
  Android 版「液态玻璃」音乐组件：<b>桌面 4×2 小组件 + 下拉通知栏播放条 + 控制中心磁贴</b><br>
  只给 Apple Music（Android 版）做的，原生 Java，零第三方依赖，APK 约 47 KB
</p>

<p align="center">
  <img alt="platform" src="https://img.shields.io/badge/platform-Android%208%2B-3DDC84?style=flat-square">
  <img alt="language" src="https://img.shields.io/badge/Java-100%25-ED8B00?style=flat-square">
  <img alt="deps" src="https://img.shields.io/badge/deps-zero-brightgreen?style=flat-square">
  <img alt="license" src="https://img.shields.io/badge/license-MIT-blue?style=flat-square">
  <img alt="version" src="https://img.shields.io/badge/version-v1.6-FA243C?style=flat-square">
</p>

> 姊妹项目：[windows-music-widget](https://github.com/1258930959-a11y/windows-music-widget)（Windows 桌面液态玻璃音乐小组件）。
> 这个 Android 版把它拆成了三件套：桌面卡片、通知栏播放条、控制中心磁贴，共用同一套「模糊封面 + 高光 + 玻璃描边」的视觉。

---

## ✨ 功能特性

### 1. 桌面小组件（4×2）
- 封面 104 dp，标题 / 歌手 · 专辑 / 播放状态（「正在播放」粉色、「已暂停」灰色）
- 背景是**封面自己的模糊版**：封面缩到 24×24 → 三次盒式模糊 → 放大的「毛玻璃」铺底，
  上面叠半透明渐变遮罩 + 顶部镜面高光 + 玻璃描边
- 上一首 / 播放暂停 / 下一首：玻璃圆钮 + 红色渐变播放键，Material 矢量图标
- 点卡片主体直接打开 Apple Music；封面、歌名、状态跟着播放实时刷新

### 2. 下拉通知栏播放条
- 一条 84 dp 的深色玻璃条，常驻通知栏（`IMPORTANCE_LOW` 静默通道，不响不震）
- 封面缩略图 + 歌名 + 歌手 · 专辑 + 进度条 + 上一首 / 播放暂停 / 下一首
- 进度条按 `PlaybackState` 播放位置本地外推，播放时每秒前进一步
- 点条体打开 Apple Music，点按钮直接控制播放

### 3. 控制中心磁贴（Quick Settings Tile）
- 出现在系统的快捷设置 / 控制中心里，可在「编辑」里拖动排序
- 图标随状态切换（▶ / ⏸），标签显示当前歌名（过长截断）
- 点一下播放 / 暂停；App 里有按钮直接发起「添加到快捷设置」

### 其他
- 不需要 Root，不需要电脑；卸载即干净
- 没有第三方库，没有后台常驻进程（通知监听服务由系统绑定）
- 免发版签名（仓库内 `tools/amwidget.jks` 被 .gitignore 忽略，首次构建自动生成）

---

## 📲 安装

1. 下载 [dist/AMWidget-v1.6.apk](dist/AMWidget-v1.6.apk)（或从 [Releases v1.6](https://github.com/1258930959-a11y/android-music-widget/releases/tag/v1.6) 下载附件）
2. 手机点开安装（允许「安装未知来源应用」）
3. 打开 App，按页面上的步骤：
   1. **通知使用权**：点「1 · 开启通知使用权」→ 系统列表里找到「Apple Music 小组件」并允许
   2. **桌面小组件**：点「2 · 把小组件放到桌面」→ 弹窗确认；没弹就长按桌面空白处 → 小组件 → 找到它
   3. **通知栏播放条**：点「3 · 开启通知栏播放条」→ 允许通知权限
   4. **控制中心磁贴**：点「4 · 把播放条加到控制中心」→ 弹窗点「添加功能块」；
      没弹就下拉控制中心 → 编辑 → 找到「Apple Music」拖进去

> Android 8.0 (API 26) 及以上；开发/测试在 Android 14（ZTE MyOS / Nubia）上完成。

---

## 🧠 工作原理

| 部分 | 做法 |
| --- | --- |
| 读 Apple Music 播放状态 | `NotificationListenerService` 拿到通知使用权后，用 `MediaSessionManager.getActiveSessions()` 找到 `com.apple.android.music` 的 `MediaController`，注册 `MediaController.Callback` 监听播放状态和元数据 |
| 封面 | `MediaMetadata.getBitmap(METADATA_KEY_ALBUM_ART / ART / DISPLAY_ICON)`；拿不到就退到 `*_ART_URI`（http(s) 会后台下载） |
| 毛玻璃背景 | `Glass.java`：封面缩到 24×24 做三次 3×3 盒式模糊，放大到 320 再 `centerCrop` 铺满；遮罩/高光是 XML shape |
| 通知栏播放条 | 自定义 `RemoteViews` 通知（`setCustomContentView`），`setProgressBar` 走进度，按钮用 `PendingIntent` 广播回 `WidgetProvider` |
| 进度条 | `PlaybackState.getPosition()` + `(now - lastPositionUpdateTime) * speed` 外推；播放时 1 秒刷新一次通知进度 |
| 控制 播放/暂停/切歌 | 优先 `MediaController.TransportControls`；拿不到就退到 `AudioManager.dispatchMediaKeyEvent` |
| 控制中心磁贴 | `TileService`（`ACTIVE_TILE` + `TOGGLEABLE_TILE`），`onClick` 切播放，标签填当前歌名 |
| 状态缓存 | `StateStore`：进程内单例 + `SharedPreferences` + `filesDir/am_widget_art.png`，小组件/通知/磁贴/Activity 共用 |

---

## 📁 项目结构

```
android-music-widget/
├── AndroidManifest.xml
├── build.sh                     # 一键打包脚本（不用 Android Studio）
├── icon.png
├── dist/
│   └── AMWidget-v1.6.apk
├── src/com/yg/amwidget/
│   ├── MainActivity.java        # 引导页：权限、添加小组件/磁贴、状态显示
│   ├── MediaListenerService.java# 通知监听 → 媒体会话 → 状态快照 + 秒级进度 ticker
│   ├── WidgetProvider.java      # 桌面小组件 AppWidgetProvider + 按钮广播
│   ├── NotificationBar.java     # 通知栏播放条（RemoteViews 通知）
│   ├── MusicTileService.java    # 控制中心磁贴
│   ├── Glass.java               # 封面模糊（毛玻璃背景）
│   ├── StateStore.java          # 状态缓存（内存 + SP + 封面文件）
│   └── NowPlaying.java          # 播放快照数据类
└── res/
    ├── layout/                  # widget_am.xml / notification_bar.xml / activity_main.xml
    ├── drawable/                # 玻璃描边、遮罩、高光、进度条、图标（vector）
    ├── mipmap* / values/ / xml/ # 图标、颜色、字符串、widget_info
```

---

## 🔧 构建

这个工程**不依赖 Android Studio / Gradle**，在手机 Termux 或 proot Ubuntu 里就能打 APK。
`build.sh` 做的事：

```bash
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I android.jar -F build/res.apk
javac -source 8 -target 8 -encoding UTF-8 -bootclasspath android.jar -classpath build/gen -d build/classes $(find src build/gen -name '*.java')
java -cp r8.jar com.android.tools.r8.D8 --lib android.jar --min-api 26 --output build/dex build/classes.jar
(cd build/dex && aapt add ../unsigned.apk classes.dex)
zipalign -f 4 build/unsigned.apk build/aligned.apk
apksigner sign --ks tools/amwidget.jks ... --out build/AMWidget.apk build/aligned.apk
```

环境准备：

```bash
apt-get install -y openjdk-17-jdk-headless aapt apksigner zipalign unzip zip
mkdir -p tools && cd tools
# Android 14 平台 jar（注意：旧版 aapt 解析不了 Android 15 平台的 resources.arsc）
curl -LO https://dl.google.com/android/repository/platform-34-ext7_r03.zip && unzip -q platform-34-ext7_r03.zip
# r8 / d8
curl -LO https://maven.aliyun.com/repository/google/com/android/tools/r8/9.6.3/r8-9.6.3.jar && mv r8-9.6.3.jar r8.jar
cd .. && ./build.sh
```

产物：`build/AMWidget.apk`。

---

## ⚠️ 已知限制

- 只认 Apple Music 的包名 `com.apple.android.music`；换别的播放器读不到（想支持别的播放器改 `MediaListenerService.APPLE_PKG`）
- 需要「通知使用权」才能读媒体会话；没开时小组件会提示开启
- 通知栏播放条在部分 OEM 的通知卡片里会有一圈系统自带的底色，跟玻璃效果叠在一起
- 「正在播放 / 已暂停」和进度条依赖 Apple Music 的 MediaSession 元数据；个别版本可能缺时长（进度条隐藏）
- 只在 Android 14（MyOS）上实测过

## 📄 License

[MIT](LICENSE) © 2026 1258930959-a11y

非 Apple 官方应用，仅个人自用 / 学习交流。
