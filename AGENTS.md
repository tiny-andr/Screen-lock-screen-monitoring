# AGENTS.md — ScreenLockMonitor

Android 应用「锁屏记录 / ScreenLockMonitor」：读取系统 UsageStats 中的锁屏 / 解锁事件，按天与时间线展示，并把锁屏时段保存在本机 SQLite 用于回看。

## 项目结构

- `app/src/main/java/com/tinyandr/locklog/` — Kotlin 源码（`MainActivity`、`data/`、`prefs/`、`ui/`、`util/`）
- `app/src/main/res/` — 布局、菜单、图标、主题与字符串资源
- `app/build.gradle.kts` — 唯一的版本号来源（`versionCode` / `versionName`）与构建配置
- `.github/workflows/build.yml` — 推送到 `main` 或手动触发时在 Actions 上构建 `app-debug.apk`
- `app/keystore-debug.jks` — 仓库自带的调试级固定签名密钥（别名 `androiddebugkey`，口令 `android`），让所有构建签名一致、可直接覆盖安装；仅自用，不能用于商店发布

## 构建与验证

环境要求：JDK 17+、Android SDK 36、Gradle 8.13。

```bash
gradle assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
gradle assembleRelease   # app/build/outputs/apk/release/app-release.apk
```

- 应用包名 `com.tinyandr.locklog`，`minSdk 34`，`targetSdk / compileSdk 36`，Kotlin + ViewBinding + Material 3。
- `defaultConfig.ndk.abiFilters` 固定为 `arm64-v8a` 与 `armeabi-v7a`，产物是同时支持 armv8 / armv7 的通用 APK。
- 发布产物按 `ScreenLockMonitor-v<versionName>-android-universal.apk` 命名。
- 改动后至少跑一次 `gradle assembleDebug` 或 `gradle assembleRelease` 确认能编译通过；有设备时可用 `adb install -r` 验证。

## 约束

- 应用不申请 `INTERNET` 权限，数据只保存在本机私有目录；不要引入联网、上报或云同步能力。
- 只申请「使用情况访问权限」这一项特殊权限；不要添加 root、无障碍或其它敏感权限。
- 系统日志是权威来源，本地 SQLite 只补充系统日志已轮转掉的历史记录，保留 120 天。
- 源码、配置和脚本中的注释用英文；面向用户的文案与文档用中文。
- 不提交构建产物（`app/build/`、`build/` 已在 `.gitignore`）和临时文件（`.tmp-*`）。
- 版本号只改 `app/build.gradle.kts` 的 `versionCode` / `versionName`，改完同步检查 README 与发布说明。
