# Embysic

一款为 Android 手写的 Emby 音乐客户端。视觉走 **Honey Bead** 设计系统（蜂蜜渐变 + 大字排版 + 卡片化列表），关键面板用 **液态玻璃**（真实背景采样 + 模糊 + 透镜折射）叠在内容之上。

[中文](#中文) · [English](#english)

`Android 7.0+` · `v4.01 (401)` · `Kotlin` · `Jetpack Compose` · `Media3`

---

<a name="中文"></a>
## 中文

### 这是什么

Embysic 不是通用播放器，而是「我自己的 Emby 音乐库」的专用前端：曲库完全按 Emby 服务器的文件夹层级浏览，元数据、封面、歌词优先用服务器给的，服务器没给的再去网上补。界面为手机竖屏优化，同时适配平板（sw600dp）。

首次启动需要填写 Emby 服务器地址（含端口）与用户名密码，登录后 Token 存在本机 `SharedPreferences`，不上传任何第三方服务器。

### 功能

- **三标签底栏**：最近播放 / 曲库 / 收藏。曲库按文件夹逐层进入，不再是平铺的一堆歌曲。
- **专辑详情页**：封面、歌手、总时长、`全部播放` 与 `随机播放` 双按钮（未选中黑色、选中放大变白），曲目行右侧是「音质胶囊 + 时长」，长按可直接删除服务器上的文件。
- **播放页**：旋转黑胶 ⇄ 滚动歌词；进度条跟手拖动，松手从落点继续播；随机与循环拆成两颗独立按钮（循环三态：顺序 / 列表 / 单曲）。
- **悬浮迷你播放条**：液态玻璃卡片，左播放键（空心描边圆环）、右封面，歌名与「歌手 · 专辑」右对齐，底部一条细进度线。
- **正在播放的标记**：列表里正在播放的那一行是强调色磨砂底 + 强调色描边 + 强调色标题，左侧三根跳动波形；暂停时波形定住。文件夹（含「← 上一级」那行）同样标记。
- **搜索页**：液态玻璃搜索框与搜索记录；`最新音乐` 与 `经常播放` 两个标签，数据语义与 Emby 网页端一致（`/Items/Latest` 混排、`Filters=IsPlayed&SortBy=PlayCount`）；点专辑行直接进专辑页而不是文件夹；12 档主题色即点即换。
- **媒体库刷新**：搜索页右上「刷新媒体库」胶囊，等效于连点底栏「曲库」5 次，直接触发服务器扫描。
- **元数据补齐**：专辑封面/元数据缺失时用 Discogs 匹配，歌词优先走 Emby 字幕流，缺失时回退网易云，支持 LRC 与 CUE。
- **播放质量**：默认源码直连（可精确 seek），遇到不支持的容器自动转码兜底；播放页音质文案可手动切换。
- **应用内更新**：启动时比对 GitHub Releases 最新版本，有新版弹液态玻璃提示，可直达下载页。捐赠页底部显示当前版本号。
- **细节**：iOS 预览式右滑返回、爱心碎裂/飞出的收藏动效、中英双语、深浅色跟随系统。

### 手势与隐藏操作

为了界面干净，不少操作没有按钮，藏在手势里：

| 操作 | 位置 | 效果 |
| --- | --- | --- |
| 点旋转唱片 | 播放页 | 切到歌词 |
| 点歌词的某一句 | 歌词页 | 从这一句开始播放 |
| 上下滑动 | 歌词区（中间栏） | 滚动歌词，不会收起页面 |
| 点左右空白 | 歌词页两侧 | 回到旋转唱片 |
| 在左右空白处下拉 | 歌词页两侧 | 收起播放页 |
| 缓慢下拉后松手 | 播放页 | 从当前位置继续滑出屏幕底部（跟手，不回弹） |
| 点「歌手 · 专辑」那一行 | 播放页 | 进入这张专辑的专辑页 |
| 连点音质文案 5 次 | 播放页进度条下方 | 源码播放 ⇄ 转码播放 |
| 左右滑动 | 播放页最底部空白区 | 调音量（带圆点提示动效） |
| 连点「曲库」5 次 | 底栏 | 触发 Emby 服务器媒体库扫描 |
| 长按曲目 | 曲库 / 专辑页列表 | 弹出红色「删除」胶囊 → 液态玻璃确认弹窗 |

### 下载

到 [Releases](https://github.com/kuangru52/Embysic/releases) 取最新的 `Embysic-x.xx.apk` 侧载安装（仅供个人使用，无签名商店分发）。

### 从源码构建

需要 Android Studio（含自带 JDK 17+）与 Android SDK 36：

```bash
git clone https://github.com/kuangru52/Embysic.git
cd Embysic
./gradlew :app:assembleDebug --offline
```

产物在 `app/build/outputs/apk/debug/Embysic-4.01.apk`，`adb install -r` 即可装机。

### 技术栈

| 层 | 选型 |
| --- | --- |
| 语言 / UI | Kotlin、Jetpack Compose（BOM）+ 传统 View/RecyclerView 混合 |
| 播放 | Media3 ExoPlayer、MediaSessionService、OkHttp DataSource |
| 网络 | Retrofit + Gson（Emby、GitHub、Discogs、网易云） |
| 图片 | Coil（含 transformers） |
| 玻璃 | [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) 的 `backdrop`：`drawBackdrop` 采样 + 模糊 + 透镜 + 色散 |
| 构建 | AGP + Gradle Version Catalog，`minSdk 24 / targetSdk 36` |

### 代码导览

| 文件 | 职责 |
| --- | --- |
| `HoneyBeadTokens.kt` | 设计 token、调色板、`liquidGlassSurface` / `frostedRow` / 跳动波形等公共组件 |
| `HoneyAccent.kt` | 12 档主题色与持久化 |
| `HomeActivity.kt` / `BottomTabs.kt` | 宿主、连接 MediaController、液态玻璃迷你播放条 |
| `LibraryFragment.kt` / `LibraryAdapter.kt` | 曲库文件夹层级浏览、长按删除 |
| `AlbumDetailScreen.kt` | 单张专辑详情页 |
| `PlayerDialogFragment.kt` | 播放页：滑出底部、歌词三栏手势、进度拖动、质量切换 |
| `SearchFragment.kt` | 搜索、最新音乐 / 经常播放、主题色、刷新媒体库 |
| `PlaybackUiState.kt` | 全局播放状态，驱动「正在播放」波形 |
| `PlaybackService.kt` / `MediaItemUtils.kt` | Media3 服务、源码/转码 URL 组装 |
| `GlassUpdateDialog.kt` / `GlassConfirmDialog.kt` | 液态玻璃的更新与确认弹窗 |
| `DESIGN.md` | Honey Bead 设计规范 |

### 说明

- 个人自用项目，**非 Emby 官方客户端**，与 Emby LLC 无关。
- 只连接你自己配置的 Emby 服务器；应用本身不收集、不上报任何统计数据。
- 歌曲删除、媒体库扫描都是对服务器的真实写操作，请谨慎使用。

---

<a name="english"></a>
## English

A hand-built Emby music client for Android. The UI follows a **Honey Bead** design language (honey gradients, large type, card lists) with **liquid glass** panels — real backdrop sampling, blur, lens refraction — layered on top of the content.

### What it is

Not a generic player: it browses your own Emby music library the way the server stores it (folder hierarchy first), and only fills in metadata the server is missing. Phone-first, with tablet layouts (`sw600dp`).

On first launch you enter your Emby server URL (with port) and credentials. The token stays in local `SharedPreferences`; nothing is sent anywhere else.

### Features

- **Three-tab dock**: Recent / Library / Favorites. Library drills into folders level by level.
- **Album page**: artwork, artist, total time, `Play all` and `Shuffle` buttons (black when idle, white and scaled up when active), per-track quality capsule + duration, long-press to delete on the server.
- **Player**: vinyl ⇄ synced lyrics, draggable seek bar that resumes from where you dropped it, separate shuffle and repeat buttons (repeat cycles off / all / one).
- **Floating mini player**: liquid glass card, outlined circular play button, right-aligned title and "artist · album", hairline progress at the bottom.
- **Now-playing marking**: the active row gets an accent-tinted frosted background, accent border, accent text, and a three-bar waveform that actually animates while playing and freezes when paused. Folder rows (including the "← parent" row) are marked too.
- **Search**: glass search field and recent keywords, `Latest` and `Most played` tabs matching Emby web semantics, album rows open the album page rather than a folder, 12 accent presets applied instantly.
- **Library refresh**: a glass capsule in the search header, same effect as tapping the Library tab five times.
- **Metadata**: Discogs fallback for covers, Emby subtitle streams first for lyrics with a Netease fallback; LRC and CUE supported.
- **Playback quality**: direct play by default (byte-range seeking), automatic transcoding fallback when the container isn't supported; toggle manually from the quality label.
- **In-app update**: compares against GitHub Releases on launch and shows a glass dialog; the donation screen prints the current version.
- **Extras**: iOS-style swipe-back, heart-break favorite animation, Chinese/English, system dark mode.

### Gestures

| Gesture | Where | Result |
| --- | --- | --- |
| Tap the vinyl | Player | Show lyrics |
| Tap a lyric line | Lyrics | Seek to that line and play |
| Scroll up/down | Lyrics column | Scroll lyrics only, page stays |
| Tap the side gutters | Lyrics | Back to vinyl |
| Pull down on the gutters | Lyrics | Dismiss the player |
| Slow drag then release | Player | Slides out from where you left it (no snap-back) |
| Tap "artist · album" | Player | Open that album |
| Tap the quality label 5× | Under the seek bar | Direct play ⇄ transcode |
| Swipe left/right | Bottom empty area | Volume (with dot indicator) |
| Tap Library tab 5× | Dock | Trigger a server library scan |
| Long-press a track | Library / album lists | Red Delete capsule → glass confirm dialog |

### Download & build

Grab `Embysic-x.xx.apk` from [Releases](https://github.com/kuangru52/Embysic/releases). To build yourself (Android Studio with JDK 17+, SDK 36):

```bash
git clone https://github.com/kuangru52/Embysic.git
cd Embysic
./gradlew :app:assembleDebug --offline
```

The APK lands in `app/build/outputs/apk/debug/`, install with `adb install -r`.

### Stack

Kotlin · Jetpack Compose mixed with classic Views/RecyclerView · Media3 ExoPlayer + MediaSessionService · Retrofit/Gson · Coil · [Kyant0 `backdrop`](https://github.com/Kyant0/AndroidLiquidGlass) for the glass · `minSdk 24 / targetSdk 36`.

### Notes

- A personal project, **not** an official Emby client and not affiliated with Emby LLC.
- It only talks to the Emby server you configure; no analytics, no telemetry.
- Deleting tracks and triggering library scans are real write operations on your server.