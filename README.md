# Qlillil（轻量版 0.7.1）

原生 Android 第三方哔哩哔哩客户端，Kotlin + Jetpack Compose。只保留：**双列推荐（自己挑着看）/ 关注动态流（刷动态）/ 搜索视频与用户（创作者）/ 看视频（含全屏）/ 完整互动（含楼中楼）/ 创作者主页（最新/最热）/ 离线视频缓存 / 最基础登录与设置**。不做大会员、购物、频道、直播、番剧。

- 设计与实现说明：[DESIGN.md](DESIGN.md)
- 协议依据：[docs/协议逆向与安卓移植_v1.0.md](docs/协议逆向与安卓移植_v1.0.md)；速查表 `docs/api_quickref.csv`、`docs/error_codes.csv`；实测探针 `tools/probe*.py`

## 界面与功能

- 首页：双列推荐网格（封面/时长/标题/UP/播放弹幕），顶栏「推荐 + 动态 + 刷新 + 搜索 + 设置」，下拉刷新 + 顶栏刷新（2.5 秒冷却），滑到底自动翻页（1.2 秒冷却、防重入、按 bvid 去重）；**已缓存视频封面左上显示「已缓存」角标**。
- 动态：顶栏「动态」入口进入，**关注动态流竖向刷取**（游标 `offset` 分页、滑到底自动加载、下拉/顶栏刷新 2.5 秒冷却），卡片含作者/时间/正文/视频预览与点赞·评论·分享；**点赞（长按一键三连：动态赞 + 视频赞/币/藏）**；匿名会提示去设置页扫码登录（B 站动态流本身要求登录）。
- 搜索：「视频 / 用户 · 创作者」两个分类；用户结果含头像、昵称、等级、认证、签名、粉丝/投稿数；点用户进入创作者主页。
- 创作者主页：粉紫渐变名片头部（头像、昵称、等级、认证、签名、粉丝/关注/获赞/投稿），**关注 / 取消关注**（互关显示「互相关注」，关注后粉丝数即时 +1），双列投稿网格滑到底自动翻页；投稿标题行可切「**最新 / 最热**」（`order=pubdate / click`，切换即重置列表，缓存 key 隔离）。
- 看视频：竖屏沉浸播放（Media3 MP4）、单击暂停/播放、弹幕开关与自绘弹幕、清晰度、分P、**全屏**（横屏铺满 + 隐藏系统栏 + 自绘控制栏，4 秒自动隐藏，返回键先退全屏）；**右上角缓存按钮**（缓存此视频 / 进度百分比 / 取消 / 删除）；**已缓存的视频优先本地播放**，不请求取流与弹幕接口，断网也能看。
- 互动（全部放在播放页）：
  - 右侧互动栏自上而下：**UP 头像（点进主页，角标关注/取关）**、**点赞（长按一键三连：赞 + 币 + 藏）**、投币、收藏、评论、分享（复制链接 / 系统分享）；
  - 左下 **@UP名（可点击进主页，带已关注/互关标签）**、标题、弹幕/清晰度/分P/全屏胶囊；
  - 评论弹层：列表分页、点赞、**回复某条评论**（输入框显示「回复 @昵称」）、发评论；**楼中楼**：点「N 条回复 ▾」展开二级列表（`x/v2/reply/reply`，每页 20 条，可加载更多），可点赞二级评论、回复二级评论（`root=顶级 rpid, parent=子 rpid`），回复后局部刷新；发评论/回复后强制刷新首屏。
- 设置：账号（扫码登录/退出）、默认开启弹幕、清除缓存（图片 + 接口）、**离线缓存管理**（已缓存数量与占用、自动预缓存开关、仅 Wi-Fi 开关、清空全部缓存）、版本号。

## 动态与楼中楼（v0.7.0）

| 项 | 实现 |
|---|---|
| 动态流 | `GET x/polymer/web-dynamic/v1/feed/all?type=all&offset=&features=itemOpusStyle`，游标分页；匿名实测 `-101`（B 站动态流要求登录），登录态可用；缓存 5 分钟 / 离线回退 1 天，按 UID 隔离 |
| 其他动态路径 | `x/polymer/web-dynamic/v1/feed` 与 `v2/feed/all` 实测 404；`v1/feed/space` 匿名 `-352`；因此采用 `v1/feed/all` |
| 动态字段 | `items[]` → `modules.module_author{mid,name,face,pub_ts}`、`module_dynamic.major.archive{bvid,aid,pic,title,duration_text}`、`module_stat.like/comment/forward.count`；`type` 区分投稿视频/转发/文字 |
| 动态点赞 | `POST x/dynamic/feed/dyn/thumb`（`dynamic_id, type=1|2, csrf`），路径实测匿名 `-101`，登录后可用 |
| 动态一键三连 | 视频动态长按点赞：动态赞 + 视频 `archive/like` + `coin/add` + `medialist/.../deal`（投币/收藏按已有视频接口）；文字动态长按只点赞 |
| 楼中楼 | `GET x/v2/reply/reply?type=1&oid=aid&root=rpid&ps=20&pn=`（匿名实测 `code=0`、11 条子评论），缓存 3 分钟；顶级评论显示「N 条回复 ▾」，展开后缩进卡片、点赞、回复、加载更多 |
| 二级回复 | `reply/add`（`root=顶级 rpid, parent=子 rpid`），发送后局部刷新对应楼中楼并刷新评论首屏 |
| 创作者排序 | `x/space/wbi/arc/search` 的 `order` 参数：`pubdate`（最新）/ `click`（最热）；缓存 key 含 order，切换不串数据 |

## 离线视频缓存（v0.6.0，`VideoCache`）

| 项 | 说明 |
|---|---|
| 存储位置 | `filesDir/qlillil_videos/<bvid>/{video.mp4, meta.json, dms.json}` |
| 下载队列 | 单线程串行（`Dispatchers.IO.limitedParallelism(1)`）+ 下载专用 OkHttp `Dispatcher(1/1)`，一次只下一个视频 |
| 原子写入 | 先写 `video.mp4.part`，全部分段下完再重命名为 `video.mp4`；失败/取消即删除 `.part`，不留半成品 |
| 多段合并 | `playurl` 的 `durl[]` 全部分段按顺序追加进同一个 `.part`（支持分 P 视频的多段 MP4） |
| 元数据 | `meta.json`（详情 + 清晰度 + 保存时间 + 大小 + 分 P 列表）+ `dms.json`（离线弹幕） |
| 手动缓存 | 播放页右上角缓存按钮 → 「缓存此视频（当前清晰度）」；进度百分比实时显示，可取消 / 删除 / 重试 |
| 本地优先播放 | 进入播放页先查 `VideoCache.load(bvid)`：命中则直接播放本地文件并加载离线弹幕，跳过 `view/playurl/danmaku` 网络请求；删除缓存时自动切回在线播放 |
| 自动预缓存 | 设置页开启后，首页加载成功时自动缓存前 3 个视频（480P，`qn=32`，省流量）；仅 Wi-Fi 开启时非 Wi-Fi 网络跳过 |
| 网络约束 | 「仅 Wi-Fi 缓存」默认开启（Wi-Fi / 以太网才允许下载） |
| 容量 | 总上限 2GB，超限拒绝新任务并提示清理；设置页「清空全部缓存」一键删除所有视频/弹幕/进行中任务 |
| 界面联动 | `version` 与 `tasks` 为 Compose 状态：首页「已缓存」角标、播放页缓存按钮与进度、设置页数量/占用实时刷新 |

## 接口缓存（v0.5.0）

`ApiCache`：磁盘 `cacheDir/qlillil_api/<md5(key)>`（首行 savedAt + 原文）+ 内存 LruCache 96 条；总容量上限 40MB，超限按最后访问时间 LRU 淘汰到 28MB 以下。

| 数据 | Key | TTL | 离线回退 |
|---|---|---|---|
| 首页推荐首屏 | `rcmd:1` | 10 分钟 | 3 天（主动刷新失败退回） |
| 视频 / 用户搜索 | `search:video:kw:page` / `search:user:kw:page` | 30 分钟 | 7 天 |
| 创作者投稿 | `uservideos:mid:page:ps` | 15 分钟 | 7 天 |
| 视频详情 | `view:bvid` | 30 分钟 | 7 天 |
| 取流地址 | `playurl:bvid:cid:qn` | 10 分钟 | 不回退（URL 有时效） |
| 弹幕段 | `dm:cid:seg`（Base64） | 7 天 | 30 天 |
| 评论分页 | `replies:aid:offset` | 3 分钟 | 1 天 |
| 名片 / 关注数 | `card:mid` / `relstat:mid` | 30 分钟 | 7 天 |
| 点赞/投币/收藏/关注状态 | 按登录 UID 隔离 | 60 秒 | 不回退 |

- 写操作（赞/币/藏/关注/评论/回复）成功后同步更新或绕过对应缓存；退出登录/扫码成功清空接口缓存；设置页一键清图片 + 接口缓存。
- 首页/搜索/创作者页/评论均为缓存优先，只有主动刷新或写操作后才回源。

## 对服务器友好

- 全局 API 串行 + 最小间隔 320ms；Dispatcher 总并发 6 / 单主机 3；412/429/-412/-509/-799/v_voucher 指数退避（1.5s→3s→6s→12s，上限 15s）。
- 刷新 2.5s 冷却、翻页 1.2s 冷却 + 防重入、搜索 500ms 去抖 + 取消旧请求；首页/搜索/创作者页缓存优先，显著减少请求。
- 视频下载独立客户端，全局串行 1/1，不占用 API 节流通道；已缓存视频播放零网络请求（除互动状态查询外）。
- 图片：无 Cookie 独立客户端，并发 4/2，内存 16MB + 磁盘 32MB。
- 启动只打必要请求：`spi` → `nav` → `GenWebTicket`（ticket 本地剩余 >24h 不续期）。

## 构建

```bash
cd Qlillil
gradle :app:testDebugUnitTest :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

环境：JDK 17+、Gradle 8.14.5、Android SDK Platform 36、Build-Tools 36.1.0。

## 验证

- `:app:testDebugUnitTest`：4 passed / 0 failed
- `:app:assembleDebug`：BUILD SUCCESSFUL，0 告警，versionName 0.7.1，APK 约 21.9 MB
- 0.7.1 修复：首页 `loading` 初值误设为 `true` 且 `loadFirst(false)` 守卫把它当成“加载中”，导致首屏永远不发请求；已改为初值 `false` 并收紧守卫，同时把推荐缓存 key 升级为 `rcmd:v7:*` 避免旧缓存干扰；`signedGet` 在 WBI key 获取失败时抛可读异常而非 NPE。
- 匿名实测（2026-12-20，`tools/probe7_card_relation.py`）：`x/web-interface/card?mid=2` → `code=0`；`x/relation/stat?vmid=2` → `code=0`；`x/relation?fid=2` 匿名 → `-101`
- 动态/楼中楼实测（2026-12-20，`probe8_dynamic.py` / `probe9_dynamic_v2.py` / `probe10_dynamic_like.py`）：`v1/feed/all` 匿名 `-101`、`v1/feed` 与 `v2/feed/all` 404、`v1/feed/space` 匿名 `-352`；`x/v2/reply/reply` `code=0`（11 条子评论）；`x/dynamic/feed/dyn/thumb` 匿名 `-101`
- 离线缓存走查：入队校验（重复/已缓存/仅 Wi-Fi/2GB 上限）、`.part` 原子重命名、失败与取消清理、`durl` 多段拼接、本地优先播放跳过取流与弹幕、删除后切回在线
- 真机 UI/播放/缓存下载/离线播放/全屏待设备验证

## 声明

仅供学习与研究使用。登录只走官方扫码通道，不收集账号密码；不含批量操作、刷量或自动化能力。
