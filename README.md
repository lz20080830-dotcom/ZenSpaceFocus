# 禅定空间 · ZenSpaceFocus（v2.3.0）— 原生离线 Android 专注 App

基于 **Kotlin + Jetpack Compose + Room + DataStore + AccessibilityService + Shizuku + DeviceAdmin** 构建的纯离线原生 Android 专注应用。**不申请 `INTERNET` 权限**，无云端追踪，针对 **vivo（OriginOS / Android 12–16）** 做专项适配与强锁防逃逸优化。

[下载最新版本 APK（GitHub Releases）](https://github.com/lz20080830-dotcom/ZenSpaceFocus/releases)　｜　许可证：[MIT License](./LICENSE)

## 版本核心特性

### v2.3.0｜机械表冠圆盘手感重构与禅意 UI 升级
- **时间圆盘手感全面重构（`DurationDial.kt`）**：独占圆环触控防误抢滑；120Hz 1:1 零延迟跟指 + 低速 0.65x 游标微调阻尼；支持轻点直达、甩动惯性滑行与常用节点（`15 / 25 / 30 / 45 / 60 / 90 / 120 分钟`）柔顺磁吸停靠；Android 12+ 分级线性马达震感（`CLOCK_TICK` / `CONTEXT_CLICK` / `LONG_PRESS`）。
- **首页山谷舞台与专注态打磨**：轻禅（主题青调）与超禅（琥珀金调）色温平滑联动；8/8 满血守护自动收拢为单行状态胶囊；专注进行中页新增 6 秒呼吸进度光环、等宽防抖数字（`tnum`）与资料匣类型统计徽标。

### v2.2.0｜阅读器 / 视频体验打磨与 R8 瘦身 70%
- **视频播放与声景自动互斥**：播放本地视频时自动暂停背景白噪音并在退出后无缝恢复，接入 `AudioAttributes` 音频焦点、拔耳机暂停与横屏沉浸全屏。
- **专注资料匣离线阅读器升级**：TXT 修复 `\r\n` 偏移漂移并支持 UTF-8 / GB18030 / UTF-16 自动识别；EPUB 支持 EPUB 3 `nav.xhtml` 目录与章内进度记忆；PDF 引入 `SafePdfRenderer` 互斥锁与 ±1 页预渲染窗口缓存。
- **清心便签优化与 R8 瘦身**：400ms 防抖落盘防中文输入法跳光标、支持看书/看课顶栏呼出「清心速记」抽屉与自定义解锁门槛；启用 Release R8 代码与资源收缩显著减小安装包体积。

### v2.1.5 – v2.1.6｜专注资料匣、清心便签与无障碍 Shizuku 自愈
- **左滑「清心便签」**：专注倒计时页左滑记录临时想法并在专注结束后自动归档至 Room 专注历史。
- **「专注资料匣」纯离线学习空间**：专注开始前导入本地 **PDF / TXT / EPUB / 视频**，锁定期间仅可离线查看本次传入资料，无网络、无外链跳转。
- **输入法防误杀与防越狱**：识别系统默认输入法窗口放行正常输入，同时持续拦截输入法设置页、皮肤商店、内置浏览器等逃逸入口。
- **无障碍掉线 Shizuku 一键自愈**：内置 `IZenShellService` 与看门狗自动静默拉活机制，并强化服务与广播接收器全链路防崩兜底。

### 基础核心能力（v2.0.0 起）
- **深青夜山视觉体系**：毛玻璃卡片、渐变刻度盘与多套浅色/深色主题方案。
- **8 项权限真实状态与分级守护**：无障碍实时绑定检测、Shizuku UserService 状态栏锁定、设备管理器 `force-lock`、勿扰访问、悬浮窗、通知、精确闹钟与忽略电池优化，首页实时显示守护等级（`满血强锁` / `标准守护` / `缺少核心守护`）。
- **夜间自动超禅**：支持 `00:25` 提醒与夜间锁窗自动守护。
- **纯离线自然氛围声与冥想音乐**：内置多首无缝循环真实录音与脑波（来源授权详见 [AUDIO_CREDITS.md](./AUDIO_CREDITS.md)），存放于 `app/src/main/res/raw/`。

## 构建与运行

1. 克隆本仓库后，使用 **Android Studio（Ladybug 2024.2 或更新版本）** 或本地 Gradle 打开根目录 `ZenSpaceFocus`。
2. 确保本地已配置 **JDK 17** 与 **Android SDK 35**（`minSdk = 31`，`targetSdk = 35`）。
3. 等待 Gradle Sync 完成，直接编译安装到 Android 12–16 真机或模拟器：

```bash
./gradlew assembleDebug
```

> 若需签名发布包，请在项目根目录创建本地 `keystore.properties`（已在 `.gitignore` 忽略，请勿提交密钥文件）。

## 开源许可

本项目代码采用 [MIT License](./LICENSE) 开源；内置音频素材的原始来源与许可协议请参见 [AUDIO_CREDITS.md](./AUDIO_CREDITS.md)。
