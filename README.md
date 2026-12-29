# Screen Lock Log

English | [简体中文](README.zh-CN.md)

<img src="docs/screenshot.png" alt="Screen Lock Log screenshot" width="320" />

You really can use this app to roughly estimate your sleep time.

Reads Android's lock / unlock records and shows the last 7 days on a timeline of when the device was locked and unlocked, making it easy to review your routine and sleep hours.

## What it does

- **Last 7 days timeline**: joins each day into one flow, newest first, with cross-day locks kept intact
- **Long-lock highlight**: lock periods over 2 hours are marked with a light background to help estimate sleep time
- **Interval filter**: the toolbar funnel offers 5 min / 10 min / 30 min / 1 h / 2 h / 4 h / 8 h
- **Hide short intervals**: intervals shorter than 30 minutes are hidden by default and can be changed in Settings
- **Older days**: read lock sessions are kept on-device for 120 days, so they remain visible after the system log rotates
- **Automatic update check**: checks for new versions on startup, or manually; the package is verified before installation

## Languages

English · 简体中文 · Español · Français · Deutsch · 日本語 · Português (Brasil) · Русский

Use the language icon in the toolbar to switch at any time, or follow the system language.

## Requirements

- Android 14 or later
- Usage access permission; no root and no accessibility service required

## Download and install

Download from [GitHub Releases](https://github.com/tiny-andr/Screen-lock-screen-monitoring/releases/latest):

`ScreenLockMonitor-v<version>-android-universal.apk`

- Supports both arm64 (armv8) and armv7 devices
- Installing over an existing version keeps local records and settings
- In-app updates require allowing the app to install unknown apps

## First use

1. Open the app and tap "Grant access"
2. Settings → Apps → Special app access → Usage access → Screen Lock Log → Allow
3. Return to the app to see the last 7 days of records

## Privacy

- No data is uploaded
- Network access is used only for update checks: fetching and downloading packages from GitHub Releases
- Only lock time and unlock time are recorded, stored in private app storage for 120 days
- No unrelated permissions such as contacts, location, or camera
