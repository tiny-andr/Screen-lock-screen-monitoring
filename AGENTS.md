# AGENTS.md — ScreenLockMonitor

Android 应用「锁屏记录 / ScreenLockMonitor」：读取系统 UsageStats 中的锁屏 / 解锁事件，按天与时间线展示，并把锁屏时段保存在本机 SQLite 用于回看。

## 项目结构

- `app/src/main/java/com/tinyandr/locklog/` — Kotlin 源码（`MainActivity`、`data/`、`prefs/`、`ui/`、`update/`、`util/`）
- `app/src/main/res/` — 布局、菜单、图标、主题与 8 种语言资源（默认英文，另有 `values-zh-rCN`、`values-es`、`values-fr`、`values-de`、`values-ja`、`values-pt-rBR`、`values-ru`）
- `app/build.gradle.kts` — 唯一的版本号来源（`versionCode` / `versionName`）与构建配置
- `.github/workflows/build.yml` — 推送到 `main` 或手动触发时构建 release APK 与静态更新清单 `latest.json`
- `scripts/make_manifest.py` — 由最终 APK 生成 `latest.json`（计算 size / sha256，URL 指向同名 GitHub Release）
- `app/keystore-debug.jks` — 仓库自带的调试级固定签名密钥（别名 `androiddebugkey`，口令 `android`），让所有构建签名一致、可直接覆盖安装；仅自用，不能用于商店发布

## 构建与验证

环境要求：JDK 17+、Android SDK 36、Gradle 8.13。

```bash
gradle assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
gradle assembleRelease   # app/build/outputs/apk/release/ScreenLockMonitor-v<versionName>-android-universal.apk
```

- 应用包名 `com.tinyandr.locklog`，`minSdk 34`，`targetSdk / compileSdk 36`，Kotlin + ViewBinding + Material 3。
- `defaultConfig.ndk.abiFilters` 固定为 `arm64-v8a` 与 `armeabi-v7a`，产物是同时支持 armv8 / armv7 的通用 APK。
- 发布产物按 `ScreenLockMonitor-v<versionName>-android-universal.apk` 命名，由 Gradle 输出与 `scripts/make_manifest.py` 双重校验。
- 改动后至少跑一次 `gradle assembleDebug` 或 `gradle assembleRelease` 确认能编译通过；有设备时可用 `adb install -r` 验证。
- 新增文案必须同步更新全部 8 个 `values*/strings.xml`，并保持占位符一致。

## 静态更新

- 固定清单地址：`https://github.com/tiny-andr/Screen-lock-screen-monitoring/releases/latest/download/latest.json`（HTTPS，不轮询 GitHub REST API）。
- 清单字段：`version`、`versionCode`、`notes`、`assets[]`（`platform`、`arch`、`name`、`url`、`size`、`sha256`）；客户端按 `versionCode` 判断更新，按设备 ABI 精确匹配或 `universal` 兜底，缺字段/非法值拒绝。
- 下载到 `cacheDir/updates`，先校验 `size` 与 `sha256`，通过后才用 FileProvider 交给系统安装器；失败删除临时文件。
- 启动检查异步静默，手动「检查更新」失败才提示；支持关闭自动检查、跳过当前版本、稍后再说（同一版本同一进程内不重复弹窗）。
- 发版流程：先上传 APK，再用 `python scripts/make_manifest.py --apk <APK> --output latest.json` 生成清单，最后把 `latest.json` 上传到同一个 Release。

## 约束

- 应用不上传任何数据，联网仅用于读取固定更新清单并下载 APK；不要引入统计、上报或云同步。
- 除「使用情况访问权限」外，仅申请更新所需的 `INTERNET` 与 `REQUEST_INSTALL_PACKAGES`；不要添加 root、无障碍或其它敏感权限。
- 更新清单与下载必须 HTTPS；校验 `size` 与 `sha256` 前不得启动安装器。
- 系统日志是权威来源，本地 SQLite 只补充系统日志已轮转掉的历史记录，保留 120 天。
- 源码、配置和脚本中的注释用英文；README 默认英文（`README.md`），中文版为 `README.zh-CN.md`，改一处需同步另一处。
- 不提交构建产物（`app/build/`、`build/` 已在 `.gitignore`）和临时文件（`.tmp-*`）。
- 版本号只改 `app/build.gradle.kts` 的 `versionCode` / `versionName`，改完同步检查 README 与发布说明。
