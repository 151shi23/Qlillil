# 贡献指南

感谢你愿意让 Qlillil 变得更好。

## 反馈问题

提交 Issue 时请尽量包含：

- 设备型号、Android 版本、应用版本；
- 复现步骤（从哪个页面开始、点了什么）；
- 实际表现与期望表现；
- 如果是崩溃，附上堆栈信息；
- 是否登录、是否连接 Wi-Fi（涉及缓存与动态功能时尤其重要）。

功能建议也欢迎直接开 Issue，说明你希望解决什么问题，而不只是描述实现方式。

## 开发环境

- JDK 17+
- Gradle 8.14.5
- Android SDK Platform 36 / Build-Tools 36.1.0
- 本机 `local.properties` 中配置 `sdk.dir`（该文件已忽略，不会提交）

```bash
git clone https://github.com/151shi23/Qlillil.git
cd Qlillil
gradle :app:testDebugUnitTest :app:assembleDebug
```

## 代码约定

- Kotlin + Jetpack Compose，沿用现有目录结构：`ui/` 放界面，根目录放数据模型、缓存、网络与解析。
- 不引入新的重量级依赖；新增第三方库前先在 Issue 中说明理由。
- 保持功能克制：与观看主线无关的入口（会员、购物、频道、直播、投稿等）不接受。
- 网络请求要有缓存与失败降级；列表刷新、翻页要有冷却与防重入，避免重复请求。
- 写操作（赞 / 币 / 藏 / 关注 / 评论）前要检查登录状态，并更新对应缓存。
- 涉及 UI 改动时，沿用 `DESIGN.md` 中的配色与圆角规范。

## 提交前检查

```bash
gradle :app:testDebugUnitTest :app:assembleDebug
```

- 4 个单元测试必须全部通过；
- 编译应为 0 错误、0 告警；
- 提交信息用简短中文或英文描述改动，例如 `fix: 修复全屏返回后进度丢失`。

## Pull Request

- 一个 PR 只做一件事，便于 review；
- 说明改了什么、为什么改、如何验证；
- 如果修改了界面，尽可能附上截图或录屏说明；
- 不要提交构建产物、`local.properties`、个人测试数据。

## 行为准则

保持友善与尊重。不接受刷量、批量操作或绕过账号安全机制的请求。
