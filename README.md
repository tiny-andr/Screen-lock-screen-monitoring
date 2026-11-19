# 锁屏记录 ScreenLockMonitor

读取 Android 系统使用情况（UsageStats）日志里的锁屏 / 解锁事件，按天展示「什么时候被锁定、什么时候被解锁」。
原生 Material 3 界面，深色模式与动态取色自动跟随系统。

- 运行环境：Android 14+（目标 Android 16 / API 36）
- 云编译：GitHub Actions（推送到 main 自动出 `app-debug.apk`）
- 权限：只需「使用情况访问权限」特殊权限，无 root、无无障碍、无联网

## 实现原理

系统把 `KEYGUARD_SHOWN`（锁屏）与 `KEYGUARD_HIDDEN`（解锁）事件写入使用情况日志，
`UsageStatsManager.queryEvents()` 可按时间区间读回这些事件。
应用把相邻的「锁屏 → 解锁」配对成一段锁屏区间，按天分组并统计次数、总时长与最长一次。

- 默认视图是**时间线**；工具栏漏斗可按 5 分钟 / 10 分钟 / 30 分钟 / 1 小时 / 2 小时 / 4 小时 / 8 小时筛出长间隔
- 设置里默认勾选「隐藏间隔小于 30 分钟的记录」（只作用于时间线）
- 有两种视图：
  - **按天**：只查选中那天（[当天零点 - 24h, 次日零点)），列出当天每次「锁定 → 解锁」
  - **时间线**：把最近 7 天连成一条流水（最新在最上面），跨日的锁屏不再被午夜截断；超过 2 小时的锁屏用浅色底高亮，便于推测作息
- 若某天完全没有 keyguard 事件（部分 ROM 会省略），退回用 `SCREEN_NON_INTERACTIVE` / `SCREEN_INTERACTIVE` 推断，并标注「推断」
- 系统日志通常只保留最近几天，更早的日期会显示为空

## 构建

推送到 `main` 触发 `.github/workflows/build.yml`，产物为 `app-debug.apk`（Actions 页面或 artifact 下载）。

本地构建（需要 JDK 17 + Android SDK 36）：

```bash
gradle assembleDebug
```

## 签名

仓库里的 `app/keystore-debug.jks` 是调试级固定密钥（别名 `androiddebugkey`，口令 `android`），
让每次云编译产物签名一致、可以直接覆盖安装。仅用于自用，不要拿去发布。

## 首次使用

1. 打开应用，点「去授权」
2. 设置 → 应用 → 特殊应用权限 → 使用情况访问权限 → 锁屏记录 → 允许
3. 返回应用即可看到最近 7 天的记录，右上角日历图标可选历史日期

## 说明

- 应用不申请 INTERNET 权限，不写任何文件，数据只存在于系统日志中，界面直接读取
- 锁屏时长统计按「锁屏事件到解锁事件」的间隔计算，跨日的区间只统计当天部分
