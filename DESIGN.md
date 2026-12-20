# Qlillil 轻量版 0.7.1 · 设计说明

> 2026-12-20 重做：彻底砍掉首页 Tab、排行榜、我的页面、关于卡片、独立详情页结构。
> 只保留：**刷视频 / 动态 / 搜索 / 看视频 / 互动 / 最基础登录与设置**。
> 0.3.0：恢复推荐流竖向刷视频外壳，新增横屏全屏观看。
> 0.4.0：**取消自动播放的视频流，首页改双列推荐网格（用户自己挑）+ 刷新**；**搜索支持视频 / 用户（创作者）**，新增创作者投稿页；全链路加入限流节流。
> 0.5.0：**播放页点击 UP 名/头像进入创作者主页**（渐变名片 + 关注/取关 + 投稿网格）；**补全互动**（长按点赞一键三连、分享、评论回复、UP 头像关注角标）；**完整接口缓存**（内存 + 磁盘 + TTL + 离线回退 + LRU 容量控制）。
> 0.6.0：**离线视频缓存 `VideoCache`**——播放页右上角一键缓存（当前清晰度、进度实时、可取消/删除/重试）、已缓存视频本地优先播放（跳过取流与弹幕请求）、首页「已缓存」角标、设置页离线缓存管理（数量/占用/自动预缓存/仅 Wi-Fi/清空）、自动预缓存首页前 3 个 480P。
> 0.7.0：**关注动态流**（`x/polymer/web-dynamic/v1/feed/all`，登录后刷动态、游标分页、点赞、长按一键三连）；**评论楼中楼**（`x/v2/reply/reply` 展开二级、点赞/回复/加载更多）；**创作者主页「最新 / 最热」排序切换**（`order=pubdate / click`）。
> 0.7.1：**修复首页拉取不到视频**——`HomeScreen.loading` 初值 `true` 与 `loadFirst(false)` 的“加载中”守卫互相锁死，首屏永远不发请求；改为初值 `false` + 守卫只拦真正的加载中；推荐缓存 key 升版 `rcmd:v7:*`；`signedGet` 的 WBI key 缺失改为可读异常。

## 1. 功能范围（只剩这些）

| 模块 | 内容 |
|---|---|
| 推荐（首页） | `x/web-interface/wbi/index/top/feed/rcmd`，**双列网格**（`LazyVerticalGrid` 2 列），点哪个看哪个；顶栏刷新 + 下拉刷新（2.5s 冷却，强制回源）；滑到底自动加载下一批（`fresh_idx` 递增，1.2s 冷却、防重入、按 bvid 去重）；首屏缓存 10 分钟；**已缓存视频封面左上「已缓存」角标**；顶栏新增**动态入口** |
| 动态 | `x/polymer/web-dynamic/v1/feed/all`（登录态，匿名 -101）：**竖向刷动态**，`offset` 游标分页、下滑自动加载、下拉/顶栏刷新 2.5s 冷却；卡片含作者/发布时间/正文/视频预览；点赞 + **长按一键三连**（动态赞 + 视频赞/币/藏）；评论跳播放页；缓存 5 分钟 / 离线回退 1 天 |
| 搜索 | 分类「视频 / 用户 · 创作者」；视频 `search_type=video`、用户 `search_type=bili_user`；手动提交（500ms 去抖 + 取消旧请求）、手动「加载更多」分页；点用户进入创作者主页；结果缓存 30 分钟 |
| 创作者主页 | 渐变名片（`x/web-interface/card` + `x/relation/stat`）：头像、昵称、等级、认证、签名、粉丝/关注/获赞/投稿；**关注 / 取消关注 / 互关**（`x/relation?fid=` + `x/relation/modify`）；投稿双列网格（`x/space/wbi/arc/search`）滑到底自动翻页（1.2s 冷却）；**「最新 / 最热」排序切换**（`order=pubdate / click`，切换重置列表、key 隔离） |
| 看视频 | 竖屏沉浸播放（Media3，MP4 渐进流）、单击暂停/播放、底部进度条、弹幕开关与自绘弹幕、清晰度切换、多 P 切换；**全屏**：横屏铺满 + 隐藏系统栏 + 自绘控制栏（播放/暂停、可拖动进度条、弹幕开关、退出全屏、标题），控制栏 4 秒自动隐藏；**离线缓存**：右上角缓存按钮（缓存/进度/取消/删除），已缓存视频本地优先播放 |
| 互动 | 点赞（**长按一键三连**：赞+币+藏）、投币、收藏、评论（列表、分页、点赞、**回复某条评论**、发评论、**楼中楼展开/点赞/回复**）、分享（复制链接 / 系统分享）、**UP 头像角标关注/取关**、点击 @UP名/头像进主页 |
| 登录 | 设置页 → 扫码登录（官方二维码接口 + 轮询），已登录显示头像/昵称/UID/退出 |
| 设置 | 账号（登录/退出）、默认开启弹幕开关、清除缓存（图片 + 接口）、**离线缓存管理**（已缓存数量/占用、自动预缓存、仅 Wi-Fi 缓存、清空全部缓存）、版本号 |

**已删除**：热门/排行榜 Tab、底部导航栏、「我的」页面、关于卡片、硬币展示、简介/评论 Tab 结构、独立视频详情页、自动播放的竖向视频流（`WatchPager`）。
**明确不做**：大会员、购物、频道、直播、番剧/影视、私信、投稿、举报、弹幕发送。

## 2. 界面设计

### 2.1 推荐（首页，双列网格）

```
┌──────────────────────────────┐
│ 推荐 •          ↻   🔍   ⚙   │ ← 白底顶栏：刷新 + 搜索 + 设置
├──────────────────────────────┤
│ ┌───────────┐ ┌───────────┐  │
│ │ 封面 16:9 │ │ 封面 16:9 │  │ ← 时长角标右下
│ │       12:30│ │       08:15│  │
│ ├───────────┤ ├───────────┤  │
│ │ 标题两行…… │ │ 标题两行…… │  │
│ │ UP · 作者  │ │ UP · 作者  │  │
│ │ ▶12.3万 ▣456│ │ ▶8.1万  ▣120│  │
│ └───────────┘ └───────────┘  │
│           …… 下拉刷新 ……       │
│        加载中 / 加载更多       │
└──────────────────────────────┘
```

- 卡片组件 `VideoCard`：16:9 封面（`NetImage`，磁盘+内存缓存）、时长角标、标题固定两行、UP 名、播放/弹幕数。
- 刷新：顶栏 `Refresh` 按钮或 `PullToRefreshBox` 下拉；2.5 秒内重复刷新只提示「刷新太快了」，不发请求；刷新成功后回到顶部。
- 翻页：`derivedStateOf` 监听可见最后一项，距底部 5 项内触发 `loadMore()`；1.2 秒冷却 + `loadingMore` 防重入；底部同时提供手动「加载更多」。
- 只有点击卡片进入 `SingleWatchScreen` 后才请求 `view / playurl / danmaku / replies`。

### 2.1.1 动态（关注动态流，竖刷）

```
┌──────────────────────────────┐
│ ← 动态                    ↻  │ ← 顶栏返回 + 刷新
├──────────────────────────────┤
│ ┌──────────────────────────┐ │
│ │ ◯ UP 名         投稿视频  │ │ ← 头像/昵称可点进创作者主页
│ │ 12 分钟前                │ │
│ │ 动态正文，最多四行……      │ │
│ │ ┌────────┬─────────────┐ │ │
│ │ │封面 16:9│ 视频标题两行 │ │ │ ← 点击进播放页
│ │ │  时长   │ 点击观看…   │ │ │
│ │ └────────┴─────────────┘ │ │
│ │  ♥ 1.2万     💬 345   ↗分享│ │ ← 点赞（长按 = 一键三连 ⚡）
│ └──────────────────────────┘ │
│           …… 下拉刷新 ……       │
│        加载中 / 加载更多       │
└──────────────────────────────┘
```

- 入口：首页顶栏 `DynamicFeed` 图标 → `Route.Dynamic`；返回键回首页。
- 未登录：显示「动态需要登录」引导，点击去设置页扫码；不发起动态请求（接口匿名返回 -101）。
- 数据源：`x/polymer/web-dynamic/v1/feed/all?type=all&offset=&features=itemOpusStyle`，游标 `offset` 分页；`has_more` 决定是否到底；按 `id_str` 去重。
- 刷新：顶栏 / 下拉共用 2.5s 冷却，`force=true` 强制回源；翻页：`derivedStateOf` 距底部 4 项触发 + 防重入。
- 点赞：`POST x/dynamic/feed/dyn/thumb`（`dynamic_id, type=1|2, csrf`），成功后本地计数 ±1；长按点赞（`combinedClickable`）对视频动态执行「动态赞 + 视频赞/币/藏」三连，非视频动态只点赞并提示。
- 评论按钮：视频动态跳播放页（楼中楼在播放页评论弹层），文字动态提示暂不支持。
- 缓存：`dynamicfeed:<uid>:<offset>`，TTL 5 分钟、stale 1 天，按登录 UID 隔离；主动刷新才回源。

### 2.2 搜索（视频 / 用户 · 创作者）

```
┌──────────────────────────────┐
│ ←  [ 搜索视频 / 用户 / UP主  🔍 ] │
│ ┌──────────┬───────────────┐ │
│ │   视频    │  用户 / 创作者 │ │ ← 选中项粉字 + 2dp 粉色下划线
│ └──────────┴───────────────┘ │
│ ┌────┐ 标题两行……            │  │
│ │封面│ UP · 作者              │  │
│ │    │ ▶ 12.3万  ▣ 456       │  │
│ └────┘                       │  │
│ ……                   加载更多 │  │
└──────────────────────────────┘
```

用户结果行 `UserRow`：52dp 圆形头像、昵称、`LV6` 粉色等级牌、认证描述（`official_verify.desc`）、签名（空则「这个人很神秘，什么都没写」）、粉丝数 · 投稿数。

- 切换分类：清空当前结果并用同一关键词重新搜索（`force = true`，取消进行中的旧请求）。
- 手动提交 + 手动加载更多，500ms 冷却；失败显示错误与重试。

### 2.2.1 创作者主页

```
┌──────────────────────────────┐
│ ←                  创作者主页 │ ← 粉→紫渐变头部（#FB7299 → #8E7CFF）+ 光斑
│  ◯  影视飓风  LV6             │ ← 72dp 头像（白边）+ 昵称 + 等级
│     ✓ 认证描述               │
│     签名两行……               │
│  1234万   128   560万   678  │ ← 粉丝 / 关注 / 获赞 / 投稿
│  [ ＋ 关注 / ✓ 已关注 · 点击取消 ] │ ← 白底粉字 → 半透明白字，互关显示「互相关注」
├──────────────────────────────┤
│ ▎TA 的投稿  共 678 个         │
│ ┌───────────┐ ┌───────────┐  │
│ │ 封面 16:9 │ │ 封面 16:9 │  │ ← 双列 VideoCard，滑到底自动翻页
│ └───────────┘ └───────────┘  │
│        加载中 / 加载更多       │
└──────────────────────────────┘
```

- 入口：播放页点击 `@UP名`（带 `›` 与「已关注 / 互相关注」小标签）或右侧 UP 头像；搜索「用户 / 创作者」结果行。
- 名片数据：`x/web-interface/card?mid=&photo=false`（`data.card.name/face/sign/fans/level_info/official_verify`、`data.follower/archive_count/like_num`）+ `x/relation/stat?vmid=`（关注数）。
- 关注状态：登录后 `x/relation?fid=` → `data.attribute`（0 未关注 / 2 已关注 / 6 互关 / 128 拉黑）；点击按钮 `POST x/relation/modify`（`fid, act=1|2, re_src=11, csrf`），成功后本地更新状态、粉丝数 ±1，并写回关系缓存。
- 投稿：每页 30 条（`ps=30, order=pubdate`）；返回不足 30 条或空列表即判定到底；风控失败（-352 / -799 / -412 / -509）显示「该 UP 主的投稿暂时不可见（…），请稍后重试」。
- 导航栈：`Route.Watch(bvid, back)` 与 `Route.User(mid, uname, back)` 记录来路，返回键按「主页 ← 视频 ← 主页 ← 搜索/首页」原路返回。

### 2.3 全屏观看（横屏）

```
┌──────────────────────────────────────────────┐
│ ⤡ 视频标题…………………………                         │ ← 点击控制栏显示，4 秒后自动隐藏
│                                              │
│               视频画面铺满 16:9                │
│                 + 弹幕层（全屏）               │
│                                              │
│ ▶  01:23 ━━━━━●━━━━━━━━━━━━━━━━━━  09:58  ▣ │ ← 自绘控制栏（Slider 拖动 seek）
└──────────────────────────────────────────────┘
```

- 进入：竖屏左下「全屏」胶囊 → `activity.requestedOrientation = SCREEN_ORIENTATION_SENSOR_LANDSCAPE` + `WindowInsetsControllerCompat.hide(systemBars)`，`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`。
- 退出：控制栏左上 `FullscreenExit` 或系统返回键（`BackHandler` 先退全屏）→ 恢复系统栏与竖屏；`AndroidManifest` 已声明 `configChanges`，旋转不重建 Activity，播放/进度/评论状态不丢。
- 全屏交互：单击切换控制栏显隐；`Slider` 拖动时显示 `dragValue`，松手 `seekTo`；弹幕开关与竖屏共用 `danmaku_default` 偏好。
- 单视频页（`SingleWatchScreen`）复用同一 `WatchPage`，全屏时隐藏其顶部返回栏。

### 2.3.1 播放页竖屏互动布局

```
┌──────────────────────────────┐
│ (←)                          │ ← 半透明圆形返回
│                          [⤓] │ ← 右上角缓存按钮（进度 % / 已缓存 ✓ / 菜单）
│                              │
│        视频画面 16:9          │
│         + 弹幕层（自绘）       │
│                              │
│                      ╭──╮    │ ← UP 头像（白边），右下角标 ＋/✓ 关注
│                      │👤│    │
│                      ╰+─╯    │
│                      👍 12.3万│ ← 点赞（长按 = 一键三连 ⚡）
│                      ◉ 456   │ ← 投币（已投显示「已投」）
│                      ★ 1.2万 │ ← 收藏
│                      💬 234  │ ← 评论（弹层）
│                      ↗ 分享  │ ← 复制链接 / 系统分享
│ @UP名 ›  已关注               │ ← 点击进入创作者主页
│ 视频标题，最多两行……          │
│ [弹幕 开] [720P] [P1/3] [全屏] │
│ ▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬ │ ← 2dp 粉色进度条
└──────────────────────────────┘
```

- 图标颜色与缩放用 `animateColorAsState` / `animateFloatAsState` 做激活过渡（白 → `#FB7299`，1.0 → 1.12）。
- 长按点赞触发 `triple()`：依次对未完成的项执行 点赞 → 投币 → 收藏（串行，由全局节流自动错开 320ms），提示「一键三连成功 ⚡」。
- 所有写操作前 `requireLogin()` 拦截，未登录提示「请先到设置页扫码登录」。
- 右上角缓存按钮（36dp 圆形半透明，全屏时隐藏）：
  - 未缓存：`Download` 图标 → 菜单「缓存此视频（当前清晰度）」→ `VideoCache.enqueue`，提示失败原因（正在缓存 / 已缓存 / 仅 Wi-Fi / 空间满）；
  - 缓存中：按钮显示进度百分比，菜单「缓存中 xx% · 阶段」「取消缓存」；
  - 已缓存：`DownloadDone` 粉色图标，菜单「已缓存，可离线观看」「删除缓存」（本地播放中删除会切回在线并重载）；
  - 上次失败：菜单额外显示「上次失败：原因」，可再次点击重试。
- 本地优先播放：`LaunchedEffect(active, item.bvid, reloadTick)` 先 `VideoCache.load(bvid)`；命中则 `localMode = true`，详情/弹幕/播放地址全部取本地（`file://` 用 `DefaultDataSource` 播放），`playurl` 与 `danmaku` 协程直接跳过，不产生取流请求；本地模式隐藏分 P 胶囊（缓存的是当前分 P）。

### 2.4 评论面板（底部弹层，覆盖 72% 屏高）

```
┌──────────────────────────────┐
│ 评论 234                  ✕  │
├──────────────────────────────┤
│ ◯ 昵称  12-20 13:00          │
│   评论正文……                  │
│   ♡ 12   回复   3 条回复      │ ← 点赞 / 回复该条 / 回复数
│ ……                           │
│         加载更多              │
├──────────────────────────────┤
│ 回复 @昵称                ✕  │ ← 点击「回复」后出现
│ [ 说点什么…            ➤ ]   │ ← 仅登录后显示
└──────────────────────────────┘
```

- 回复：点击某条评论的「回复」→ 输入框提示「回复 @昵称」；发送调用 `reply/add`（顶级回复 `root = parent = 该评论 rpid`；二级回复 `root = 顶级 rpid, parent = 子 rpid`），成功后评论数 +1 并 `force=true` 刷新首屏（绕过 3 分钟缓存）。
- **楼中楼**：顶级评论 `rcount > 0` 时显示「N 条回复 ▾」，点击展开缩进卡片；数据来自 `x/v2/reply/reply?type=1&oid=aid&root=rpid&ps=20&pn=`（匿名实测 `code=0`、11 条）；支持点赞二级评论、回复二级评论、加载更多（每页 20 条）；回复后局部刷新对应楼中楼。
- 评论列表缓存 3 分钟；楼中楼缓存 3 分钟（按 `aid:root:pn` 隔离）；发评论/回复后强制回源刷新。

### 2.5 设置

```
┌──────────────────────────────┐
│ ← 设置                       │
├──────────────────────────────┤
│ ┌──────────────────────────┐ │
│ │ 未登录       [ 扫码登录 ] │ │  已登录：头像+昵称+UID+退出
│ └──────────────────────────┘ │
│ ┌──────────────────────────┐ │
│ │ 默认开启弹幕        ●──  │ │  Switch
│ │ 清除缓存（图片+接口）  ›   │ │
│ └──────────────────────────┘ │
│ ┌──────────────────────────┐ │
│ │ 离线缓存                  │ │
│ │ 已缓存 3 个 · 占用 45.2 MB│ │  上限 2GB
│ │ 自动预缓存          ○──  │ │  Wi-Fi 下缓存首页前 3 个 480P
│ │ 仅 Wi-Fi 缓存       ●──  │ │
│ │ 清空全部缓存           ›  │ │
│ └──────────────────────────┘ │
│ ┌──────────────────────────┐ │
│ │ 版本       Qlillil 0.7.1 │ │
│ └──────────────────────────┘ │
└──────────────────────────────┘
```

扫码弹窗：ZXing 本地生成二维码（220dp）+ 状态文字（待扫码 / 已扫码待确认 / 过期可刷新 / 成功自动关闭）。

### 2.6 视觉规范

| 项 | 取值 |
|---|---|
| 播放页 | 纯黑背景 + 上下黑色渐变遮罩；白色文字/图标，激活态 `#FB7299` |
| 首页/搜索/创作者/设置 | 背景 `#F6F7F8`，白卡片圆角 10–14dp，主文字 `#18191C`，次要 `#61666D`，提示 `#9499A0` |
| 强调色 | `#FB7299`（进度条、激活图标、开关、按钮、加载圈、选中分类下划线） |
| 创作者主页头部 | 粉→紫线性渐变 `#FB7299 → #C56BE0 → #8E7CFF` + 两枚半透明白色光斑；白字，头像 72dp 白边圆形；关注按钮白底粉字 ↔ 半透明白字，`animateColorAsState` 过渡 |
| 卡片 | 白色圆角 12dp + 2dp 投影；封面底部 34dp 黑色渐变保证时长角标可读 |
| 状态栏 | 播放页/创作者主页白色图标（深色背景），其余页面深色图标（浅色背景），由 `SystemBarStyle` 切换 |
| 边缘 | 全屏 edge-to-edge，顶部 `statusBarsPadding`，底部 `navigationBarsPadding` |

## 3. 限流与节流（对服务器友好）

| 层 | 策略 |
|---|---|
| 全局 API 节流 | `BiliApi` 拦截器对 `api.bilibili.com` / `passport.bilibili.com` 的请求串行化，两次请求最小间隔 `MIN_GAP_MS = 320ms`（`awaitSlot()` 持锁 sleep） |
| 并发上限 | OkHttp `Dispatcher`：`maxRequests = 6`、`maxRequestsPerHost = 3` |
| 风控退避 | HTTP 412/429 或业务码 `-412 / -509 / -799`、gaia `v_voucher` → `noteRateLimited()`：连续命中时冷却 1.5s→3s→6s→12s（上限 15s），冷却期内所有 API 请求在 `awaitSlot()` 等待；成功后 `rateStreak` 清零 |
| 首页刷新 | 顶栏刷新与下拉刷新共用 2.5s 冷却；刷新中按钮禁用；失败只 Toast 不清空已有列表 |
| 首页/创作者翻页 | `loadingMore` 防重入 + 1.2s 冷却 + 距底部 5/4 项才触发 + `bvid` 去重；空列表才判定到底 |
| 搜索 | 手动提交、500ms 冷却、`searchJob?.cancel()` 取消旧请求；手动「加载更多」；`page_size/order/platform` 一律不带 |
| 图片 | 独立无 Cookie 客户端；`Dispatcher` 4/2；内存 `LruCache` 16MB + 磁盘 `Cache` 32MB（`cacheDir/qlillil_img`）；设置页「清除缓存」同时清图片与接口缓存 |
| 动态流 | 登录后按游标分页；顶栏/下拉刷新 2.5s 冷却；`loading` 防重入 + `id_str` 去重；缓存 5 分钟，只有主动刷新/翻页才回源 |
| 楼中楼 | 仅在用户展开时请求 `reply/reply`，每页 20 条、缓存 3 分钟；回复后只刷新对应 root 与评论首屏 |
| 播放与弹幕 | 单视频页一次只加载当前视频；弹幕最多前 3 段；离开页面即 `player.release()` |
| 启动请求 | 仅 `spi` → `nav` → `GenWebTicket` 三次；`bili_ticket` 本地 JWT `exp` 剩余 > 24h 不再申请；`b_lsid` 本地生成 24h 有效 |

## 3.1 接口缓存（`ApiCache`，v0.5.0）

- 存储：磁盘 `cacheDir/qlillil_api/<md5(key)>`（首行 `savedAt` 毫秒时间戳，其后为响应原文）；内存 `LruCache<String, CacheEntry>(96)` 热数据层。
- 读取：内存命中直接返回；否则读盘并刷新文件 mtime（用于 LRU 排序）。所有磁盘 IO 在 `Dispatchers.IO`，失败静默降级。
- 容量：总大小 > 40MB 时按 mtime 从旧到新删除，直到 ≤ 28MB。
- 策略（`cachedJson(key, ttl, staleMs, fetch)`）：未过期直接返回缓存不发请求；过期回源并覆盖；回源失败且旧缓存未超过 `ttl + staleMs` 时降级返回旧缓存（离线可用）。
- 强制回源（`refreshJson`）：首页主动刷新、发评论后的评论首屏。
- 写操作：赞/币/藏/关注成功后写回对应状态缓存；退出登录、扫码成功清空接口缓存；`playurl` 不做过期回退（`staleMs = 0`）。
- 与限流配合：缓存命中完全不产生网络请求，只有未命中/过期/主动刷新才走 320ms 串行节流。

| 数据 | Key | TTL | 离线回退 |
|---|---|---|---|
| 首页推荐首屏 | `rcmd:1` | 10 分钟 | 3 天 |
| 视频搜索 | `search:video:kw:page` | 30 分钟 | 7 天 |
| 用户搜索 | `search:user:kw:page` | 30 分钟 | 7 天 |
| 创作者投稿 | `uservideos:mid:page:ps` | 15 分钟 | 7 天 |
| 视频详情 | `view:bvid` | 30 分钟 | 7 天 |
| 取流地址 | `playurl:bvid:cid:qn` | 10 分钟 | 无 |
| 弹幕段（Base64） | `dm:cid:seg` | 7 天 | 30 天 |
| 评论分页 | `replies:aid:offset` | 3 分钟 | 1 天 |
| 名片 / 关注数 | `card:mid` / `relstat:mid` | 30 分钟 | 7 天 |
| 点赞/投币/收藏/关注状态 | 按登录 UID 隔离 | 60 秒 | 无 |
| 关注动态流 | `dynamicfeed:<uid>:<offset>` | 5 分钟 | 1 天 |
| 楼中楼 | `subreplies:<aid>:<root>:<pn>` | 3 分钟 | 1 天 |

## 3.2 离线视频缓存（`VideoCache`，v0.6.0）

**目录结构**

```
filesDir/qlillil_videos/
└── <bvid>/
    ├── video.mp4      下载完成的 MP4（durl 全部分段顺序拼接）
    ├── video.mp4.part 下载中的临时文件（成功后重命名，失败/取消即删除）
    ├── meta.json      详情 + 清晰度 + 保存时间 + 大小 + 分 P 列表
    └── dms.json       离线弹幕（id/p/m/c/t/w）
```

**队列与并发**

- 下载作用域 `CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))`：所有缓存任务串行执行，一次只下一个视频；
- 下载专用 `OkHttpClient`：`Dispatcher(maxRequests = 1, maxRequestsPerHost = 1)`，带 `UA` 与 `Referer: https://www.bilibili.com/`，与 API 节流通道完全隔离；
- 任务状态 `tasks: SnapshotStateMap<bvid, CacheTask>`（status：0 排队 / 1 缓存中 / 3 失败；progress 0–1；message 阶段文案），`version: MutableIntState` 在完成/删除/清空时 +1。

**任务流程（`runTask`）**

1. `api.view(bvid)` → 取 `cid` 与标题（走接口缓存，不额外加压）；
2. `api.playurl(bvid, cid, qn)` → 收集 `durl[]` 全部分段 URL（无分段时回退主 URL）；
3. `api.danmaku(cid, aid, duration)` 取弹幕（失败忽略，不影响视频缓存）；
4. 顺序下载各分段追加写入 `video.mp4.part`（64KB 缓冲，每 250ms 回调进度，阶段权重 0.05 + 0.93 × 下载进度）；
5. `part.renameTo(video.mp4)`（失败则复制后删除），写入 `meta.json` / `dms.json`；
6. `cachedIds.add(bvid)`、`lastBytes += size`、`version++`、`tasks.remove(bvid)`。

**约束与保护**

| 项 | 实现 |
|---|---|
| 入队校验 `enqueue` | 返回 `null` 表示已入队；否则返回原因：正在缓存 / 已缓存 / 仅 Wi-Fi 缓存且当前非 Wi-Fi / 空间已满（`lastBytes > 2GB`） |
| 仅 Wi-Fi | `cache_wifi_only` 默认 `true`；`isWifi()` 判断 `TRANSPORT_WIFI` 或 `TRANSPORT_ETHERNET` |
| 自动预缓存 | `cache_auto` 默认 `false`；开启后首页加载成功且网络满足时，对前 3 个视频调用 `enqueue(qn=32, "480P")`，已缓存/进行中的自动跳过 |
| 取消 / 删除 | `cancel(bvid)` 取消协程并删 `.part`；`delete(bvid)` 删目录与记录并 `version++`；`clearAll()` 取消全部任务并清空根目录 |
| 上限 | 总容量 2GB，超限拒绝新任务并提示先清理 |
| 读取 | `load(bvid)` 校验 `video.mp4` 非空且 `meta.json` 存在，解析为 `CachedVideo(detail, file, qn, qualityLabel, dms, savedAt, sizeBytes)`；`isCached(bvid)` 基于内存 `cachedIds`（启动时扫描目录重建） |
| 统计 | `count()`、`totalBytes()`（遍历目录求和，IO 线程）、`formatSize()`（B/KB/MB/GB） |

**与播放页/首页/设置页的联动**

- 播放页 `WatchPage`：右上角缓存按钮与菜单；`localMode` 本地优先播放（见 2.3.1）；缓存完成后 `version++` 使按钮自动切为「已缓存 ✓」；
- 首页 `HomeScreen`：读取 `vc.version`，每个 `VideoCard` 以 `remember(cacheVer, bvid) { vc.isCached(bvid) }` 显示「已缓存」角标；
- 设置页 `SettingsScreen`：`LaunchedEffect(cacheVer)` 刷新数量与占用；三个开关/操作直连 `VideoCache` prefs 与方法。

## 4. 代码结构

```
Qlillil/app/src/main/java/com/qlillil/app/
├── MainActivity.kt        Route{Home, Search, Settings, Watch(bvid, back), User(mid, uname, back)}；无底部导航；BackHandler
├── BiliSign.kt            WBI / md5 / encodeURIComponent / bv2av / biliTicketHexsign(HMAC-SHA256)
├── ApiCache.kt            接口磁盘+内存缓存（md5 文件名、savedAt 首行、40MB LRU 淘汰、clear/sizeBytes）
├── VideoCache.kt          离线视频缓存（串行下载队列、.part 原子重命名、durl 多段拼接、meta/dms、2GB 上限、自动预缓存/仅 Wi-Fi）
├── BiliApi.kt             OkHttp + org.json + 全局节流 + 缓存：ensureBuvid / ensureTicket / rcmd / search / searchUsers /
│                          userVideos(order) / card / followingCount / followState / follow / view / playurl（收集 durl 全部分段）/ danmaku /
│                          dynamicFeed / dynamicLike / like / coin / fav / 状态查询 / replies / subReplies / replyLike / replyAdd / qr / logout / clearCache
├── CookieStore.kt         PersistentCookieJar（仅 bilibili 域，私有 SharedPreferences）
├── DmParser.kt            手写 protobuf 解析 DmSegMobileReply
├── ImageLoader.kt         独立 OkHttp（无 Cookie，4/2 并发）+ 磁盘 Cache 32MB + LruCache 16MB + init()/clear()
├── Models.kt              User / FeedItem / UserItem / VideoDetail / PlayInfo / DmItem / ReplyItem …
└── ui/
    ├── Theme.kt           颜色、Material3 主题、SystemBarStyle
    ├── Components.kt      NetImage / FeedRow / VideoCard（双列卡片，含「已缓存」角标）/ UserRow / LoadingBox / ErrorBox
    ├── HomeScreen.kt      双列推荐网格 + 刷新（顶栏/下拉）+ 自动翻页 + 已缓存角标 + 自动预缓存 + 动态入口
    ├── DynamicScreen.kt   关注动态流（竖刷/游标分页/刷新）+ 动态卡片 + 点赞与长按一键三连 + 未登录引导
    ├── WatchScreen.kt     SingleWatchScreen + WatchPage（播放/全屏/本地优先/缓存按钮/互动：UP 头像关注、长按三连、分享、点击 UP 进主页）+ CommentSheet（回复 + 楼中楼）+ DanmakuOverlay
    ├── SearchScreen.kt    搜索页（视频 / 用户 · 创作者 两个分类）
    ├── UserScreen.kt      创作者主页（渐变名片 + 关注/取关 + 投稿双列网格）
    └── SettingsScreen.kt  设置页（账号/播放/离线缓存管理/关于）+ LoginDialog
```

依赖未变（仍为 6 组）：Compose 1.11.1 / material3 1.4.0 / icons 1.7.8、activity-compose 1.11.0、lifecycle-runtime-compose 2.9.4、coroutines 1.9.0、OkHttp 4.12.0、Media3 1.9.4、ZXing core 3.5.3；测试 JUnit 4.13.2。

## 5. 协议口径（实测于 2026-12-20，0.5.0–0.7.0 复测）

| 功能 | 端点 | 实测 |
|---|---|---|
| 推荐流 | `x/web-interface/wbi/index/top/feed/rcmd`（WBI；`ps=20, fresh_type=4, feed_version=V8, fresh_idx, fresh_idx_1h`） | `code=0`，20 条，其中 17–18 条 `goto=av`，广告/直播已过滤 |
| 视频搜索 | `x/web-interface/search/type?search_type=video&keyword=&page=`（旧接口，带 Cookie + Referer） | `code=0`，20 条/页；`wbi/search/type` 复测对匿名会话只回 `data.v_voucher`（gaia 校验），故改走旧接口；命中 `v_voucher` 时抛 `-352` 并冷却 |
| 用户搜索 | `x/web-interface/search/type?search_type=bili_user&keyword=&page=` | `code=0`，20 条，`numPages=50`；字段 `mid/uname/upic/usign/fans/videos/level/official_verify{type,desc}` |
| 创作者投稿 | `x/space/wbi/arc/search`（WBI；`mid, pn, ps=30, order=pubdate, dm_img_list, dm_img_str, dm_cover_img_str, dm_img_inter` + `bili_ticket` + `b_lsid` Cookie） | `code=0`，`data.list.vlist[]`：`bvid/title/pic/author/length/play/video_review`；缺 ticket/lsid/dm 参数会 `-352`，旧接口易 `-799` |
| bili_ticket | `POST /bapis/bilibili.api.ticket.v1.Ticket/GenWebTicket?key_id=ec02&hexsign=HMAC_SHA256("XgwSnGZ1p","ts"+ts)&context[ts]=&csrf=` | `code=0`，`ttl=259200`；同时返回 `nav.img/sub` 可复用为 WBI key |
| 取流 | `x/player/playurl`（`qn=80` 默认，`fnval=1, fnver=0, fourk=0, platform=html5, high_quality=1`） | `code=0`，`durl[0].url` MP4；匿名回落 720P/360P |
| 弹幕 | `x/v2/dm/web/seg.so` | 样本 639 条（滚动 467 / 顶部 171 / 底部 1） |
| 评论 | `x/v2/reply/wbi/main`（WBI；`type=1, oid=aid, mode=3, pagination_str, plat=1, web_location=1315875`） | `code=0`，匿名 3 条 |
| 创作者名片 | `x/web-interface/card?mid=&photo=false`（匿名可用） | `code=0`，`data.card{mid,name,face,sign,fans,level_info,official_verify}` + `data.follower/archive_count/like_num` |
| 关注数 | `x/relation/stat?vmid=` | `code=0`，`data.following/follower` |
| 关注状态 | `x/relation?fid=`（登录） | 匿名 `-101`；登录后 `data.attribute`：0 未关注 / 2 已关注 / 6 互关 / 128 拉黑 |
| 关注/取关 | `POST x/relation/modify`（`fid, act=1|2, re_src=11, csrf`） | 未登录写操作由客户端前置拦截 |
| 互动/登录 | like / coin / fav / has-like / coins / favoured / reply action / reply add（`root,parent` 支持回复）/ qr generate+poll / logout | 未登录写操作由客户端前置拦截 |
| 关注动态流 | `x/polymer/web-dynamic/v1/feed/all`（`type=all, offset, features=itemOpusStyle`，登录态） | 匿名 `-101`；`v1/feed` 与 `v2/feed/all` 实测 404；`v1/feed/space` 匿名 `-352`；items[] 含 `modules.module_author/module_dynamic/module_stat` |
| 动态点赞 | `POST x/dynamic/feed/dyn/thumb`（`dynamic_id, type=1|2, csrf`） | 匿名 `-101`（接口存在），登录后可用 |
| 楼中楼 | `x/v2/reply/reply?type=1&oid=&root=&ps=20&pn=` | 实测 `code=0`、11 条；字段 `rpid/parent/root/like/content.message` |
| 投稿排序 | `x/space/wbi/arc/search` 的 `order=pubdate`（最新）/ `click`（最热） | 与已验证的 pubdate 同签名参数，仅 order 值不同 |

探针脚本（仓库 `tools/`）：`probe4_search_user.py`、`probe5_user_variants.py`、`probe6_search_matrix.py`、`probe7_card_relation.py`、`probe8_dynamic.py`、`probe9_dynamic_v2.py`、`probe10_dynamic_like.py`、`probe11_rcmd.py`。

## 6. 构建与验证

```bash
cd C:/Users/admin/Downloads/Compressed/P3d/Qlillil
gradle :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

| 项 | 结果 |
|---|---|
| `assembleDebug` | BUILD SUCCESSFUL，0 告警；`versionName 0.7.1`（versionCode 8），APK 约 21.9 MB |
| `testDebugUnitTest` | 4 passed / 0 failed（WBI 向量、bv2av、真实弹幕段 639 条、bili_ticket HMAC 向量） |
| 接口实测 | 匿名 `code=0`：旧 search/type 视频/用户各 20 条、space/wbi/arc/search、card、relation/stat；relation 匿名 `-101`；楼中楼 `reply/reply` `code=0`（11 条） |
| 动态实测 | `v1/feed/all` 匿名 `-101`、`v1/feed`/`v2/feed/all` 404、`v1/feed/space` 匿名 `-352`、`dyn/thumb` 匿名 `-101`；登录后 behavior 需真机验证 |
| 缓存逻辑 | 代码走查覆盖：TTL 命中不发请求、过期回源、失败回退 stale、写操作更新状态缓存、退出/登录清缓存、LRU 淘汰 |
| 离线缓存走查 | 入队校验（正在缓存/已缓存/仅 Wi-Fi/2GB 上限）、`.part` 原子重命名与失败/取消清理、`durl` 多段顺序拼接、本地优先播放跳过 `playurl/danmaku`、删除缓存切回在线、首页角标与设置页统计随 `version` 刷新 |
| 真机运行 | 未执行（本机无设备/AVD）：登录态动态流与一键三连、楼中楼展开/回复、投稿排序切换、缓存下载进度与离线播放、关注/取关、三连、分享、评论回复需真机回归 |

## 7. 限制

- 仅 MP4 渐进流，无 DASH；匿名最高 720P。
- 弹幕最多前 3 段（约 18 分钟）；未做弹幕发送/屏蔽词。
- 评论支持一级列表与楼中楼展开（`x/v2/reply/reply`，点赞/回复/加载更多），可做点赞、回复与发表；不做删除/举报。
- 搜索只支持视频与用户（创作者）两类，未做番剧/影视/直播/专栏分类；`wbi/search/type` 触发 gaia 时无自动 `v_voucher` 验证流程，只做降速提示。
- 创作者投稿受风控最严（-352 / -799），失败时只提示稍后重试，无自动 gaia 验证。
- 未做 Cookie 刷新（`refresh_token`）；会话过期需重新扫码。`bili_ticket` 已实现本地缓存与续期。
- 无深色/浅色主题切换（播放页固定深色，其余固定浅色）。
- 动态流仅登录可用（匿名 `-101`）；只做关注动态（`v1/feed/all`），不做用户动态空间（`v1/feed/space` 匿名 `-352`）；动态正文最多 4 行，图片/专栏动态不展示完整内容；视频动态评论跳播放页，文字动态不支持评论；动态点赞的 `type=1|2` 与登录后 feed 字段需真机回归。
- 不做大会员、购物、频道、直播、番剧/影视、动态以外的社区功能、私信、投稿、举报；不做弹幕发送。
- 缓存未加密（位于应用私有 cacheDir，随系统清理可能被回收）；关注状态/点赞等个人状态缓存 60 秒，多端同时操作可能短暂不一致。
- 离线视频只缓存当前分 P（本地模式隐藏分 P 胶囊）；不缓存 1080P+/4K（接口仍走 `platform=html5`，匿名最高 720P）；无后台 Service 保活，App 被系统杀死后未完成任务不续传（已下完的保留）；未做「缓存列表页」与「批量选择缓存」，仅播放页单视频缓存 + 首页自动预缓存前 3 个；总上限固定 2GB，未做按旧 LRU 自动淘汰。
