# Qlillil

一个克制、轻快的第三方哔哩哔哩安卓客户端。

[![version](https://img.shields.io/badge/version-0.8.0-FB7299?style=flat-square)](https://github.com/151shi23/Qlillil/releases)
[![platform](https://img.shields.io/badge/platform-Android%2024%2B-3DDC84?style=flat-square)](https://developer.android.com/)
[![stack](https://img.shields.io/badge/stack-Kotlin%20%7C%20Compose-7B68EE?style=flat-square)](https://developer.android.com/jetpack/compose)
[![license](https://img.shields.io/badge/license-MIT-61666D?style=flat-square)](LICENSE)

> 只看视频，自己挑着看。没有大会员入口，没有购物，没有频道，没有直播。

## 为什么是 Qlillil

- **干净**：只有推荐、动态、搜索、播放、互动、设置，没有多余入口。
- **好看**：全液态玻璃界面——顶栏、搜索栏、胶囊与按钮均带折射与边缘高光；粉紫渐变创作者名片、沉浸式播放页，细节到位。
- **省流**：本地缓存 + 离线视频缓存，看过的不再重复下载；支持只连 Wi-Fi 时缓存。
- **顺手**：长按点赞一键三连、评论楼中楼、UP 主页直接关注，互动都在该在的位置。
- **原生**：Kotlin + Jetpack Compose，无跨平台壳，启动快、动画顺。

## 界面一览

| 页面 | 说明 |
|---|---|
| 推荐 | 双列视频网格，封面 / 时长 / 标题 / UP / 播放量；顶栏可进动态、刷新、搜索、设置；滑到底自动加载下一批 |
| 动态 | 关注动态竖刷，卡片含作者、正文、视频预览与互动；长按点赞一键三连 |
| 搜索 | 视频 / 用户 · 创作者两个分类，点用户直达主页 |
| 创作者主页 | 渐变名片、粉丝 / 关注 / 获赞 / 投稿数据、关注按钮、投稿网格、最新 / 最热排序 |
| 播放页 | 竖屏沉浸播放、右侧互动栏、底部胶囊与进度条；全屏横屏铺满、控制栏自动隐藏 |
| 评论 | 底部弹层，支持分页、点赞、回复、楼中楼展开 |
| 设置 | 扫码登录、默认弹幕、离线缓存管理、清除缓存 |

## 功能

| 模块 | 能力 |
|---|---|
| 推荐 | 双列网格、下拉 / 顶栏刷新、自动翻页、已缓存角标 |
| 动态 | 竖刷关注动态、游标分页、点赞、一键三连、未登录引导 |
| 搜索 | 视频 / 创作者两分类，手动分页，结果缓存；热门关键词与本地搜索历史一键搜索 |
| 创作者主页 | 名片、关注 / 取关 / 互关、投稿网格、最新 / 最热切换 |
| 播放 | Media3 MP4、全屏横屏、自绘弹幕、清晰度、分 P |
| 互动 | 点赞、投币、收藏、一键三连、评论、楼中楼、回复、分享 |
| 离线缓存 | 单视频缓存、进度显示、取消 / 删除、自动预缓存、仅 Wi-Fi、2GB 上限 |
| 账号 | 官方扫码登录 / 退出，不收集账号密码 |

## 安装

前往 [Releases](https://github.com/151shi23/Qlillil/releases) 下载 `app-debug.apk`：

```bash
adb install -r app-debug.apk
```

要求 Android 8.0（API 24）及以上。

## 使用指南

**看推荐**：首页就是双列视频网格，点封面进播放页；下拉或点顶栏刷新图标获取新内容；滑到底自动加载更多。

**刷动态**：首页顶栏点动态图标；动态需要登录后使用，未登录时会引导去设置页扫码。视频动态的卡片长按点赞可一键三连，普通点击只点赞。

**找人和找视频**：首页顶栏搜索，未搜索时会显示热门关键词和最近搜索历史，点一下即可直接搜；也可以输入自己的关键词。切换「视频」或「用户 · 创作者」分类后，点击用户头像或昵称进入创作者主页，可关注、取消关注、切换投稿排序。搜索历史只保存在本机，最多 8 条，可在搜索页一键清空。

**看视频**：竖屏播放页单击画面暂停 / 继续，底部胶囊可切弹幕、清晰度、分 P、全屏。右侧互动栏的点赞按钮长按触发一键三连；点 UP 头像进主页；点评论打开弹层，点「N 条回复」展开楼中楼。

**离线缓存**：播放页右上角下载按钮可缓存当前清晰度的视频，菜单里能看到进度、取消或删除。设置页可打开自动预缓存（首页前 3 个 480P 视频）、仅 Wi-Fi 缓存，查看占用与一键清空。已缓存的视频下次打开直接本地播放，断网也能看。

## 隐私与账号

- 登录只走官方扫码通道，不收集账号密码，会话 Cookie 仅保存在应用私有存储。
- 视频文件、图片、接口数据均缓存在应用私有目录，设置页可随时清除。
- 不含批量操作、刷量或自动化能力。

## 技术栈

| 层 | 选型 |
|---|---|
| 语言 | Kotlin |
| UI | Jetpack Compose + Material 3 |
| 播放 | Media3 ExoPlayer |
| 网络 | OkHttp + Kotlin Coroutines |
| 二维码 | ZXing |
| 液态玻璃 | Backdrop 1.0.6 + Shapes 1.2.0（遵循 android-liquid-glass 规则） |
| 构建 | Gradle 8.14.5 / AGP 8.13.2 |

依赖刻意保持精简，没有引入 Retrofit、序列化框架、图片加载库、Room、Navigation 或依赖注入框架。

## 从源码构建

```bash
git clone https://github.com/151shi23/Qlillil.git
cd Qlillil
gradle :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

环境：JDK 17+、Gradle 8.14.5、Android SDK Platform 36、Build-Tools 36.1.0。首次构建需在本机 `local.properties` 配置 `sdk.dir`（该文件已忽略）。

## 文档

- [DESIGN.md](DESIGN.md) — 界面布局、交互设计、缓存策略与已知限制
- [CHANGELOG.md](CHANGELOG.md) — 版本变更记录
- [CONTRIBUTING.md](CONTRIBUTING.md) — 贡献指南
- [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) — 第三方组件许可声明

## 已知限制

- 仅支持 MP4 渐进流，不做 1080P+ / 4K / DASH。
- 弹幕最多拉取前 3 段（约 18 分钟），不支持发送弹幕。
- 评论支持楼中楼展示与回复，不支持删除、举报。
- 动态仅展示关注动态，图片 / 专栏动态不展示完整内容。
- 无深色 / 浅色主题切换；播放页固定深色，其余固定浅色。
- 液态玻璃折射依赖设备支持 RuntimeShader（Android 13+），旧设备自动降级为半透明表面。
- 视频缓存为单视频手动或首页前 3 个自动预缓存，没有独立的缓存列表页。
- 尚未做真机回归测试，播放、下载、离线播放、三连、楼中楼需在真机验证。

## 贡献

欢迎提交 Issue 反馈问题或建议，也欢迎 Pull Request。提交前请先阅读 [CONTRIBUTING.md](CONTRIBUTING.md)，并确保 `:app:testDebugUnitTest` 通过。

## 许可证

[MIT](LICENSE) © 2026 151shi23

## 声明

本项目仅供学习与研究使用。使用第三方客户端可能违反服务条款，请自行评估风险。
