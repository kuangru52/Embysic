# Embysic

给自己的 Emby 音乐库做的 Android 客户端：蜂蜜渐变 + 大字排版 + 卡片列表，面板是真采样的液态玻璃。

`v4.06` · `Android 7.0+` · Kotlin · Jetpack Compose · Media3

## 界面

| 曲库 | 文件夹 | 专辑 |
|:---:|:---:|:---:|
| <img src="界面预览/音乐库.png" width="240"> | <img src="界面预览/文件夹.png" width="240"> | <img src="界面预览/专辑页.png" width="240"> |

| 播放页 | 歌词 | 搜索 |
|:---:|:---:|:---:|
| <img src="界面预览/播放页.png" width="240"> | <img src="界面预览/歌词页.png" width="240"> | <img src="界面预览/搜索页.png" width="240"> |

| 最近播放 | 收藏 |
|:---:|:---:|
| <img src="界面预览/最近播放.png" width="240"> | <img src="界面预览/收藏.png" width="240"> |

## 有什么

- 曲库按 Emby 服务器上的文件夹层级逐层进入；最近播放 / 曲库 / 收藏三页常驻底栏。
- 专辑页「全部播放 / 随机播放」，长按曲目可直接删除服务器上的文件。
- 播放页黑胶 ⇄ 滚动歌词；拖动进度、切换顺序 / 列表 / 单曲、左右滑动底部空白调音量。
- 液态玻璃迷你播放条常驻底部，点开就是播放页。
- 搜索页：最新音乐 / 经常播放、12 档主题色、一键刷新媒体库。
- 封面缺失时自动补图；歌词优先 Emby 字幕流，缺失回退网易云。

## 下载

到 [Releases](https://github.com/kuangru52/Embysic/releases) 取最新 APK 侧载安装，仅个人使用。

## 从源码构建

```bash
git clone https://github.com/kuangru52/Embysic.git
cd Embysic
./gradlew :app:assembleDebug --offline
```

产物在 `app/build/outputs/apk/debug/`，`adb install -r` 即可。

## 说明

- 个人自用项目，**非 Emby 官方客户端**，与 Emby LLC 无关。
- 只连接你自己配置的 Emby 服务器，不收集、不上报任何数据。
- 删除歌曲、扫描媒体库都是对服务器的真实写操作，请谨慎使用。

## English

A personal Emby music client for Android: folder-first library browsing, vinyl/lyrics player, and real backdrop-sampled liquid glass panels.

- Folder hierarchy browsing, album pages with play-all / shuffle, long-press to delete on server.
- Player with vinyl ⇄ synced lyrics, draggable seek, shuffle / repeat-all / repeat-one, swipe on the bottom gutter for volume.
- Liquid glass mini player, search page with latest & most-played, 12 accent themes.
- Cover art fallback, Emby subtitle lyrics with Netease fallback.

Download from [Releases](https://github.com/kuangru52/Embysic/releases), or build with `./gradlew :app:assembleDebug`.

Not an official Emby client. It only talks to the server you configure; no telemetry. Deleting tracks and scanning the library are real server-side writes.