---
version: alpha
name: Honey Bead
description: "A sunny, confident iOS music style: every screen opens under a honey-yellow glow that melts into a quiet off-white canvas. Heavy, slightly widened black type does the talking, actions are solid black rounded-rectangle buttons, genres are grey tiles with a saturated colour stripe down the left edge, and playback progress is a honey bead with a tiny sparkle riding a thin line. One ember-orange accent marks what is live or loved."
colors:
  primary: "#141414"
  accent: "#F0541E"
  light:
    canvas: "#F7F7F5"
    surface: "#FFFFFF"
    honey: "#FFC83A"
    honey-deep: "#FFB81F"
    honey-soft: "#FFE08C"
    cream: "#FFF4D6"
    tile: "#EEEDEA"
    hairline: "#E4E2DC"
    ink: "#141414"
    text: "#2B2A28"
    secondary: "#77746D"
    tertiary: "#A9A69F"
    ember: "#F0541E"
    stripe-green: "#1FA33B"
    stripe-cyan: "#4FE3E8"
    stripe-blue: "#2F7BF0"
    stripe-violet: "#7B3FD1"
    stripe-pink: "#F56FD0"
    art-navy: "#1D2440"
    art-plum: "#5B4BD6"
  dark:
    canvas: "#141310"
    surface: "#211F1A"
    honey: "#E0A51F"
    honey-deep: "#C98E10"
    honey-soft: "#4A3A12"
    cream: "#2E2815"
    tile: "#2A2823"
    hairline: "#38352E"
    ink: "#F6F4EE"
    text: "#E4E1D9"
    secondary: "#A09C92"
    tertiary: "#6E6A62"
    ember: "#FF6A35"
    stripe-green: "#35C456"
    stripe-cyan: "#5CE9EE"
    stripe-blue: "#5594FF"
    stripe-violet: "#9A68F0"
    stripe-pink: "#FF86DC"
    art-navy: "#2A3358"
    art-plum: "#7466EA"
typography:
  display: { fontFamily: SF Pro (width +0.08), fontSize: 30px, fontWeight: 800, lineHeight: 1.1, letterSpacing: 0px }
  figure: { fontFamily: SF Pro (width +0.08), fontSize: 42px, fontWeight: 800, lineHeight: 1.0, letterSpacing: 0px }
  title: { fontFamily: SF Pro (width +0.08), fontSize: 23px, fontWeight: 800, lineHeight: 1.12 }
  section: { fontFamily: SF Pro (width +0.08), fontSize: 19px, fontWeight: 700, lineHeight: 1.2 }
  button: { fontFamily: SF Pro (width +0.08), fontSize: 16px, fontWeight: 700, lineHeight: 1.0 }
  row-title: { fontFamily: SF Pro, fontSize: 15px, fontWeight: 700, lineHeight: 1.25 }
  tile: { fontFamily: SF Pro, fontSize: 14.5px, fontWeight: 500, lineHeight: 1.2 }
  eyebrow: { fontFamily: SF Pro, fontSize: 13px, fontWeight: 600, lineHeight: 1.2 }
  meta: { fontFamily: SF Pro, fontSize: 12.5px, fontWeight: 400, lineHeight: 1.3 }
  tab: { fontFamily: SF Pro, fontSize: 11px, fontWeight: 700, lineHeight: 1.0 }
rounded:
  genre-tile: 7px
  button: 10px
  art: 10px
  search: 10px
  quick-tile: 14px
  card: 18px
  player: 24px
  bead: 9999px
spacing:
  margin: 20px
  column-gap: 12px
  tile-gap: 10px
  card-padding: 12px
  section-gap: 22px
  button-height: 50px
  compact-button-height: 34px
  genre-tile-height: 50px
  stripe-width: 6px
---
# Design System: Honey Bead (iOS)
All dimensions are iOS points (front matter writes `px`; 1px = 1pt). Reference device: iPhone 17 Pro, 402pt wide. Light mode is the designed mode; the dark column is a derived mapping.
## 1. Visual Theme & Atmosphere
Honey Bead feels like late-afternoon sun coming through a kitchen window onto a record shelf. The top 400–440pt of every screen is a **honey glow** — `#FFB81F` at the status bar, `#FFC83A` behind the title, thinning through `#FFE08C` until it dissolves into the off-white canvas `#F7F7F5`. Two very large, very faint white circles (12–16% white) float inside the glow like lens bokeh. There is no navigation bar and no separator: the title simply sits in the light.
Against that warmth, everything functional is **black and blunt**. Titles are heavy, slightly widened SF Pro in `#141414`. Buttons are solid black rounded rectangles with a 10pt radius — never capsules, never tinted. The contrast of soft yellow and hard black is the whole personality: cheerful, but decisive.
Three small devices make it recognisable. **Stripe tiles**: grey `#EEEDEA` genre tiles with a 6pt saturated stripe on the left edge, each genre its own colour. **Glass quick tiles**: 34% white panes with bubbles in the glow, a white label slab docked at the bottom. And the **bead**: progress is a honey dot with a black pupil and a tiny sparkle, sliding along a 3pt line.
**Key Characteristics:**
- Honey gradient header `#FFB81F → #FFC83A → #FFE08C → #F7F7F5`, with two faint white bokeh circles
- Heavy widened SF Pro titles in near-black; body in neutral SF Pro
- Solid black `#141414` rounded-rectangle buttons (10–12pt radius), white label
- Grey stripe tiles: `#EEEDEA`, 7pt radius, 6pt colour stripe on the leading edge
- Frosted quick tiles: white 34% pane + white label slab, 14pt radius
- Honey bead progress line with sparkle; ember `#F0541E` for live/loved only
- Circular artist avatars and square 10pt-radius cover art, all drawn as flat geometric posters
- Flat off-white tab bar; the active icon gets a small honey dot
## 2. Color Palette & Roles
### Warmth
- **Honey Deep** `#FFB81F`: gradient top, bead fill, progress fill, active-tab dot.
- **Honey** `#FFC83A`: gradient body, chart bars, poster accents.
- **Honey Soft** `#FFE08C`: gradient tail, icon wells, delta capsule.
- **Cream** `#FFF4D6`: poster highlights only.
### Ink & neutrals
- **Ink** `#141414`: titles, every primary button, today's bar, icons.
- **Text** `#2B2A28`: tile labels. **Secondary** `#77746D`: listeners, durations, captions. **Tertiary** `#A9A69F`: track numbers, inactive tabs.
- **Canvas** `#F7F7F5`, **Surface** `#FFFFFF` (cards, banners, player), **Tile** `#EEEDEA`, **Hairline** `#E4E2DC` (tab bar top edge only).
### Accent discipline
- **Ember** `#F0541E`: the record dot top-right, the playing waveform, a filled heart, one eyebrow per screen, today's chart marker. Never a button fill.
- **Stripe colours** (green, cyan, blue, violet, pink, ember): only as the 6pt tile stripe or inside drawn cover art. They never colour text.
Contrast: Ink on Honey 11.6:1; Ink on Canvas 17.2:1; Secondary on Surface 4.7:1. White text only ever sits on Ink.
## 3. Typography & Hierarchy
| Role | Font | Size | Weight | Use |
|---|---|---|---|---|
| Display | SF Pro, width +0.08 | 30pt | 800 | Screen title in the glow |
| Figure | SF Pro, width +0.08 | 42pt | 800 | Hero stat numerals; units in SF 17 bold secondary |
| Title | SF Pro, width +0.08 | 18–23pt | 800 | Playlist and mix names, 2 lines max |
| Section | SF Pro, width +0.08 | 19pt | 700 | "Top artists", "Moods & genres" |
| Button | SF Pro, width +0.08 | 14–16pt | 700 | Black button labels |
| Row Title | SF Pro | 15pt | 700 | Artist, track and tile-slab names |
| Tile | SF Pro | 14.5pt | 500 | Genre tile label |
| Eyebrow | SF Pro | 13pt | 600 | Line above the display title, Ink 62% |
| Meta | SF Pro | 12–13pt | 400 | Listeners, counts, durations |
| Tab | SF Pro | 11pt | 700 / 500 | Tab labels |
Principles: weight, not colour, creates hierarchy — 800 for names, 700 for sections, 400 for facts. Sentence case throughout; the only capitals are the tiny badges on chart posters. Durations and counts use `.monospacedDigit()`.
## 4. Component & Surface Craft
- **Header**: eyebrow + display title left, a 28pt ink ring with a 9pt ember dot right. No bar, no blur.
- **Search field**: 46pt, white 52% over the glow, 10pt radius, bold ink magnifier, no border.
- **Quick tile**: three across, 12pt gaps. Glass pane with one 64pt and one 16pt bubble; 64pt icon zone (26pt bold SF Symbol); white slab with name + count.
- **Feature card**: white, 18pt radius, 12pt padding, shadow `black 5% / r14 / y6`. 124pt poster left; ember eyebrow, heavy two-line title, meta, then a 34pt black Play button and a grey square shuffle button.
- **Stripe tile**: 50pt tall, two columns, 12pt column gap, 10pt row gap. Stripe is flush to the edge and clipped by the 7pt radius.
- **Import banner**: 58pt white row, 12pt radius: 30pt ember circle with a link glyph, bold label, compact black button.
- **Track row**: 52pt; number (or ember waveform), bold title over secondary artist, duration, ellipsis. The playing row sits on a white 12pt-radius slab with a faint shadow.
- **Player panel**: white, 24pt radius, shadow `black 10% / r22 / y8`; bead line, timestamps, and a 68×46pt black rounded-rectangle pause key between ink transport glyphs.
- **Tab bar**: flat canvas with a 0.5pt hairline on top; 21pt glyphs; active = Ink glyph + 10pt honey dot at bottom-right.
## 5. Layout, Spacing & Rhythm
- Screen margin 20pt; two-column grids use a 12pt gutter.
- Title block → first module 14–18pt; module → section title 22–24pt; section title → content 12pt.
- Horizontal shelves bleed to the screen edge and start at the 20pt margin; art is 112–118pt square.
- The honey glow must end above the second module so lower content rests on plain canvas.
- Bottom chrome (mini player 12pt inset, tab bar) is docked; scroll content gets a 24pt tail.
## 6. Data, Media & Interactive States
- **Week bars**: seven 24pt-wide bars, 7pt radius, honey fill; today is Ink with a 6pt ember dot above. No axes or gridlines — only single-letter day labels.
- **Genre share**: stripe tile, 54pt, with a 4pt white track and an Ink fill; percentage right-aligned in bold.
- **Delta**: honey-soft capsule, ink arrow + value. Never red or green.
- **Bead line**: 3pt track (Ink 10%), honey fill, 18pt bead with white 2pt ring, 5pt offset pupil, 9pt sparkle up-right.
- **Cover art**: flat three-colour posters drawn in Canvas — sun and horizon, rings, diagonals, overlapping discs, waves, dot grid. No photos, no gradients inside art.
- **Avatars**: 54pt circles, a two-tone head-and-shoulders silhouette on a saturated field.
- **Pressed**: black buttons dim to 80%; tiles darken to `#E4E3DF`. **Selected chip**: black fill, white label; others white.
## 7. Do's & Don'ts
**Do**
- Let the honey glow fade fully into the canvas; keep the lower half calm and neutral.
- Make every primary action a solid black rounded rectangle.
- Give each genre exactly one stripe colour and keep the tile itself grey.
- Use the bead wherever something progresses — playback, imports, onboarding steps.
**Don't**
- Don't use honey as a text colour or a button fill; it is light, not ink.
- Don't round buttons into capsules or add borders to cards.
- Don't put more than two ember elements on a screen besides the record dot.
- Don't use photos, gradients or glows inside cover art; posters stay flat.
- Don't add nav bars, separators or grouped-list chrome under the glow.

---

# 附录：Embysic (Android) 落地映射

本附录是本项目的实现约定，不属于上游规范；当它和上文冲突时以上文为准。

## A. Token 单一来源

`app/src/main/java/com/kuangru52/embysic/HoneyBeadTokens.kt`（包 `com.kuangru52.embysic`）是唯一的颜色/字号/圆角/间距来源：颜色在 `HoneyPalette`（`HoneyBead.light` / `HoneyBead.dark`，用 `HoneyBead.of(isDark)` 取），尺寸/圆角/字体在 `object HoneyBead`。所有 Composable 与 XML（`res/values/colors.xml`）都从这里取值，禁止再写 `Color(0xFF…)` 字面量。

| 分组 | 名称 | 值 | 用途 |
|---|---|---|---|
| `HoneyPalette` | `canvas` | #F7F7F5 | 页面底色 |
| | `surface` | #FFFFFF | 卡片/播放器/列表行 |
| | `honeyDeep` | #FFB81F | 渐变顶部、进度填充、激活圆点 |
| | `honey` | #FFC83A | 渐变主体 |
| | `honeySoft` | #FFE08C | 渐变尾部 |
| | `cream` | #FFF4D6 | 海报高光 |
| | `tile` | #EEEDEA | 灰色条纹磁贴 |
| | `hairline` | #E4E2DC | 标签栏上边线 |
| | `ink` | #141414 | 标题、主按钮、图标 |
| | `text` | #2B2A28 | 磁贴文字 |
| | `secondary` | #77746D | 副信息 |
| | `tertiary` | #A9A69F | 序号、未激活 tab |
| | `ember` | #F0541E | 直播/收藏/正在播放 |
| | `stripeGreen/Cyan/Blue/Violet/Pink` | 同规范 | 仅作 6pt 色条 |
| | `artNavy` / `artPlum` | #1D2440 / #5B4BD6 | 扁平封面海报 |
| `HoneyBead`（尺寸） | `margin` | 20.dp | 屏幕外边距 |
| | `columnGap` | 12.dp | 两列间隔 |
| | `tileGap` | 10.dp | 磁贴行距 |
| | `cardPadding` | 12.dp | 卡片内边距 |
| | `sectionGap` | 22.dp | 模块间距 |
| | `buttonHeight` | 50.dp | 主按钮 |
| | `compactButtonHeight` | 34.dp | 次按钮 |
| | `stripeTileHeight` | 50.dp | 条纹磁贴 |
| | `stripeWidth` | 6.dp | 色条宽度 |
| `HoneyBead`（圆角） | `button` | 10.dp | 主按钮 |
| | `art` | 10.dp | 封面 |
| | `stripeTile` | 7.dp | 条纹磁贴 |
| | `quickTile` | 14.dp | 玻璃快捷卡 |
| | `card` | 18.dp | feature 卡 |
| | `player` | 24.dp | 播放器面板 |
| `HoneyBead`（字体） | `display` | 30sp / W800 | 页面标题 |
| | `figure` | 42sp / W800 | 大数字 |
| | `title` | 23sp / W800 | 卡片标题 |
| | `section` | 19sp / W700 | 区块标题 |
| | `button` | 16sp / W700 | 按钮 |
| | `rowTitle` | 15sp / W700 | 行标题 |
| | `tile` | 14.5sp / W500 | 磁贴标签 |
| | `eyebrow` | 13sp / W600 | 标题上方小字 |
| | `meta` | 12.5sp / W400 | 副信息 |
| | `tab` | 11sp / W700 | 标签栏 |

字宽 +0.08 对应 Compose 的 `TextStyle(fontFeatureSettings = "wdth 108")`；Android 默认字体没有 SF Pro，用系统无衬线族 + `FontWeight.ExtraBold` 近似，不做字体打包。

## B. 界面与组件的对应关系

| 规范组件 | Embysic 中的位置 |
|---|---|
| Honey glow 头部 | 每个一级页面顶部（库/搜索/收藏/最近/歌手/设置） |
| 3 个玻璃快捷卡 | 首页顶部：本地音乐 / 收藏 / 最近播放 |
| Feature 卡 | 首页「继续播放」卡（封面 + 标题 + 播放/随机） |
| Stripe tile | 音乐库分区、设置项分组标题 |
| Import banner | 首页「连接 Emby 服务器」行 |
| Track row | 曲目列表（条纹/白色浮起行） |
| Player panel | `PlayerDialogFragment` 全屏播放器 |
| Bead line | 播放进度条（含 sparkle） |
| Tab bar | `BottomTabs.kt`：最近 / 音乐库 / 搜索（收藏由 Recent 双击进入，库页连点 5 次触发扫描） |

## C. 功能约束

重构只改视觉与结构样式，不改任何数据链路：Emby 接口调用、歌词、封面、播放上报、下载、缓存、表盘/平板布局全部保持原行为。

## D. 本次重构落地清单（Android 3.24）

Token 层：`HoneyBeadTokens.kt` 提供 `HoneyPalette`、`HoneyBead`（间距/圆角/字体）、以及可复用组件 `HoneyGlowBackdrop`、`HoneyScreenHeader`、`RecordRing`、`HoneyBeadProgress`、`HoneyPrimaryButton`、`HoneyStripeTile`、`HoneyQuickTile`、`HoneySectionHeader`、`HoneyCard`、`EmberWaveform`、`HoneyCapsule`、`HoneyHairline`、`HoneySurface`、`HoneyInkIconButton`。

已改造的界面：

| 文件 | 改造内容 |
|---|---|
| `AlbumDetailScreen.kt`（新增） | **单张专辑播放详情**：蜂蜜页头内 150dp 封面 + eyebrow「专辑」+ 23sp 两行大标题 + 歌手圆头像行 + 「N 首 · M 分钟」；下方墨色「全部播放」50dp + 白色「随机」；「曲目」区标题 + 右侧「按音轨顺序」；曲目行 56dp（序号 tertiary / 标题 rowTitle + 歌手 meta / 时长 + `···`），**正在播放那行浮起成白色卡带阴影、序号位置换成 ember 波形**；另有 `HoneyAlbumPoster`（深蓝底 + 蜂蜜落日 + 横条）作为无封面兜底、`ArtistAvatar` 首字母头像 |
| `LibraryFragment.kt` | 层级判定：这一层没有子文件夹且全是 `Audio` 时自动切到专辑页（隐藏页头与 RecyclerView），标题回落成专辑名而不是「所在目录」；专辑封面多级兜底（曲目 `primaryImageUrl` → 文件夹主图，逐个 `onError` 尝试）；`playAlbumFrom()` 从指定曲目起、按整张专辑建队列，随机走 shuffle；补 `onIsPlayingChanged` 驱动波形 |
| `BottomTabs.kt` | 扁平 canvas 底栏 + 白色迷你播放器（46dp 封面 / 墨色暂停键 / honey 进度细线）+ 0.5dp hairline + 21dp 图标与 honey 圆点；双击/连点 5 次等原有手势全部保留；迷你封面兜底换 `HoneyAlbumPoster` |
| `LibraryAdapter.kt` | 曲目行改为 Honey Bead 行：54dp 高、序号或播放中 `EmberWaveform`、44dp 封面（无图时文件夹画条纹磁贴、曲目画扁平海报，不再出现旧 logo）、rowTitle/meta、音质 `HoneyCapsule`、ember 心、时长；「返回上一级」改为左箭头 + 文件夹名，不再是一整块灰板；选择/删除/双击全部保留 |
| `ArtistAdapter.kt` | 歌手行：52dp 圆形头像 + rowTitle + 曲目数 + hairline |
| `RecentFragment` / `FavoriteFragment` / `LibraryFragment` / `SearchFragment` / `ArtistFragment` | 底部加 `HoneyGlowBackdrop`，顶部加 `HoneyScreenHeader`（标题随库层级变化），列表顶部按 `HoneyBead.headerHeight` 让位；`syncBackground()` 在壁纸模式为 none 时隐藏壁纸层让光晕透出 |
| `SearchFragment` | 搜索框改为 50dp 白色描边输入条（10dp 圆角、墨色放大镜、honey 光标），标题「搜索」用 display 字体；设置入口与开发者手势保留 |
| `SettingsFragment` | 设置头改为 eyebrow + 23sp 标题 + 记录环；卡片统一 18dp 圆角 + hairline 描边 + surface 底；分段控件改为 tile 轨道 + 墨色胶囊 |
| `PlayerDialogFragment` | 播放器改为 canvas 底 + 蜂蜜光晕；唱片环用 hairline；歌名/歌手/音质/时间全部换 token；进度条换成蜜珠（3dp 轨道 + 18dp 珠 + 瞳孔）；主播放键为 68dp 墨色实心圆 |
| `MainActivity` | 启动主题跟随 `app_theme_mode`（不再强制夜间）；登录页改为蜂蜜光晕 + eyebrow/display 标题 + 白色 18dp 圆角表单 + 墨色 50dp 登录按钮 |
| `HomeActivity` | `isDarkForce()` 跟随 `isAppDark()`；无壁纸模式不再铺纯色而是隐藏壁纸层；`HomeScreen` 底层加光晕 |
| `res/values/colors.xml` | 换成 Honey Bead 调色板，并保留旧 Material 名作为别名 |

保留不变：Emby 全部接口调用（鉴权头、播放上报 `PlayMethod`、字幕流歌词、`primaryImageUrl` 封面兜底）、下载与缓存、壁纸三种模式与模糊、平板布局与 `TabletPlayerHandler`、开发者模式与玻璃调参入口、双击收藏与库页连点扫描。

---

## 附录 E · 主题色与深浅色

蜂蜜金不再是写死的常量，而是默认值；用户选的那一档会整页生效，深浅色则完全跟随系统。

- 十档主题：蜂蜜 `#FFB81F`（默认，等同规范原色）、蜜桃 `#FF9C6E`、莓果 `#E25273`、Emby 绿 `#53B54D`（你给的 #FF53B54D，渐变中段即本色）、松石 `#2FA395`、湖蓝 `#4A84DA`、靛青 `#5A67CE`、暮紫 `#8663CF`、玫瑰 `#D173A3`、石墨 `#8A877F`。每档都手工配了浅色/深色两套 `honeyDeep / honey / honeySoft / cream / accent`，统一压过饱和度，避免纯色发呛。
- 单一来源：`HoneyAccent.kt` 的 `HoneyAccentStore`，持久化在 `embysic_prefs` 的 `theme_hue_id`；`HoneyPalette` 的五个蜂蜜色 getter 都转发到当前档位。
- 跟着换的：整页渐变（`HoneyGlowBackdrop` / `HoneyGlowWash`）、页头墨环珠子、播放波形、收藏/无损指示灯、蜂蜜胶囊、海报里的圆点、进度条填充。
- 入口：搜索页「主题色」两行色点（每行 5 个），点内画该档渐变小样，标题右侧显示当前色名。
- 深浅色：`isAppDark()` 只读系统 `uiMode`，`MainActivity` 固定 `MODE_NIGHT_FOLLOW_SYSTEM`，`app_theme_mode` 不再参与判定。深色 `canvas #141310`、`surface #211F1A`，列表下半屏在系统深色时就是近黑。