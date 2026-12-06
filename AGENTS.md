# 项目：DayTiles

[简体中文（默认）](AGENTS.md) | [English](AGENTS.en.md)

## 目标

以离线使用为核心的 Android 日记与可视化规划应用。

## 技术栈

- Kotlin
- Jetpack Compose 与 Material 3
- Room / SQLite
- Coroutines 与 StateFlow
- Gradle Kotlin DSL

## 功能要求

- 充分利用屏幕高度的月历。
- 与日期关联的原生贴纸对象。
- 独立的每日日记条目。
- 可勾选的每日任务。
- 在月历日期格中展示日记摘要、贴纸和任务。
- 完全离线运行。
- 不含广告、订阅或后端服务。

## 开发规则

- 优先采用简单、易维护的架构。
- 初期只使用一个应用模块。
- 不要用日历事件替代日记条目。
- 日记、贴纸和任务分别使用独立的数据模型。
- 修改数据库结构时保留已有用户数据。
- 不要引入不必要的外部服务。
- 不要修改与任务无关的文件。

## 文档语言

- 所有默认文档使用简体中文，包括根目录 README 和发布说明。
- 英文文档使用 `.en.md` 后缀；香港、台湾繁体文档使用 `.zh_HK.md`、`.zh_TW.md` 后缀或对应的地区目录。
- 每个已发布版本均维护简体中文、English、香港繁体和台湾繁体说明。GitHub Release 先展示简体中文正文，其余语言使用可展开的独立章节。
- 翻译需保留原版本的功能范围、验证结果、下载说明和限制；授权原文保持完整。

## 真机保护与测试规则

- **安装前强制完整备份**：在向连接的真机安装、更新或卸载任何 APK 之前，必须先运行 `bash scripts/backup-phone-data.sh` 将真机上的全部应用数据（数据库及 WAL、贴纸文件、偏好设置及已安装 APK）备份至本机。
- **包名隔离**：`debug` 构建固定使用 `applicationIdSuffix = ".debug"`（`com.december172.daytiles.debug`）并启用 `android.injected.androidTest.leaveApksInstalledAfterRun=true`，严禁覆盖、卸载或清空真机上的日常正式包 `com.december172.daytiles`。
- **真机仅运行必要测试**：完整的插桩/UI 测试（`connectedDebugAndroidTest`）应在 AVD 模拟器上执行；真机仅用于必要的安装冒烟验证或真机专属问题排查，严禁在真机上执行 `pm clear`、`adb uninstall` 或会清理数据的测试套件。

## 验证

修改 Kotlin 或 Gradle 代码后：

- 运行 `./gradlew assembleDebug`。
- 运行相关单元测试。
- 报告构建失败和未解决的问题。
- 未经测试，不要声称功能已正常工作。
