# ZenSpaceFocus
禅定空间专注 App（Kotlin + Jetpack Compose）

---

# 禅静空间（v2.0.0）— 原生离线 Android 专注 App

以参考前端 `禅静空间`（深青夜山视觉体系与雾间山谷背景 `zen_valley_dawn.webp`）为界面基底，用 **Kotlin + Jetpack Compose + Room + DataStore + AccessibilityService + Shizuku + DeviceAdmin** 重构并补齐全部系统权限与防逃逸链路。纯本地离线运行，**不申请 `INTERNET` 权限**，针对 **vivo（OriginOS / Android 16）** 做专项适配。

## 构建与运行

1. 解压后用 **Android Studio（Ladybug 2024.2 或更新版本）** 或本地 Gradle 打开根目录 `ZenSpaceFocus`。
2. 确保本地已配置 JDK 17 与 Android SDK 35（`minSdk = 31`，`targetSdk = 35`）。
3. 等待 Gradle Sync 完成，直接编译安装到 vivo 真机或 Android 12–16 模拟器。

## v2.0.0 重构亮点

- **深青夜山视觉迁移**：完整还原 `--zen-bg`（`#071718`）、毛玻璃卡片、`#C8FBE4 -> #73C9AD` 渐变刻度盘与实图 `res/drawable-nodpi/zen_valley_dawn.webp`。
- **8 项权限真实状态与分级守护**：将前端原本置灰的「不可用」能力全部接通原生系统状态（无障碍实时绑定检测、Shizuku UserService、设备管理器 `force-lock`、勿扰访问、悬浮窗、通知、精确闹钟、忽略电池优化），首页顶部实时显示守护等级（`满血强锁` / `标准守护` / `缺少核心守护`）。
- **防假阳性无障碍掉线告警**：`FocusAccessibilityService` 维护 `isServiceBound` 真实生命周期标记；当系统开关仍开但 vivo 后台已解绑回收时，准确标记为「疑似掉线」，并在专注期间每 5 秒巡检播放 `alert_accessibility_lost.ogg` 提示音。
- **多策略 Shizuku 状态栏锁定**：`ZenShellUserService` 优先执行 `cmd statusbar disable-for-setup true`，失败时自动回退 `cmd statusbar send-disable-flag expand statusbar`，解锁与服务销毁时对称还原。
- **夜间自动超禅（00:25 提醒 / 00:30–07:00 锁定）**：`00:25–07:00` 窗口内开关自动锁定且禁止手动覆盖正在运行的超禅会话。
- **离线自然氛围声（CC0）**：内置 7 首无缝循环自然音与脑波（麦田、海浪、夏夜、雨声、森林、壁炉、10Hz Alpha 波）及 1 首掉线告警音，存于 `app/src/main/res/raw/`。

## 版本

- v2.0.4：勿扰模式放行媒体声音、闹钟和来电，并在专注结束后完整还原原来的勿扰规则；另修复 AIDL 编译问题。
