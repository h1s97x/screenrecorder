# ZenKit 录屏（ZenKit ScreenRecorder）

面向国内使用习惯的 Android 原生录屏应用，全简体中文界面，纯本地运行、不联网（**不声明 `INTERNET` 权限**），无账号、无云同步、无广告、无统计，是对标 OPPO ColorOS 17 系统录屏的国产化替代，也是 ZenKit 中文化工具套件的一员。

> 当前状态：**0.1.0**（MVP；debug APK 可产出；33 项 JVM 单元测试全部通过；启动图标已接入 ZenKit v2 图标包，见「图标」一节；模拟器验证范围见「验证结果」一节）。

## 功能（MVP）

整体为浅色 tonal 卡片式界面：大圆角卡片（24 / 28 / 32dp）、蓝色主色 `#3D6BFF`、录制强调色红色 `#E5484D`（深色 `#FF6B6F`）、页面顶部柔和渐变背景，浅色 / 深色跟随系统。

### 视觉与动效

- **色板与背景**：`ui/theme/ScreenRecorderTheme.kt` 内建浅色 / 深色完整 tonal 色板与字体层级、圆角规范（卡片 24dp、大卡片 28dp、主视觉 32dp、小控件 16dp、胶囊形），页面使用 `tonalPageBrush()` 渐变背景。
- **首页结构**：标题 + 「纯本地」标签；32dp 圆角主视觉卡片（状态胶囊、格式标签、62sp 细体等宽计时、状态提示、圆形主操作按钮、按钮说明、当前参数摘要）；已保存卡片（保存位置、文件名、时长 / 大小 / 时间、分享 / 知道了）；录制参数卡片（分辨率 / 帧率 / 码率 / 声音来源四组胶囊档位 + 预估大小提示，录制中锁定）；权限与投屏授权引导卡片。
- **动效**：页面入场淡入上移；主按钮按下缩放；录制中主按钮外圈脉冲光晕、状态胶囊圆点呼吸、计时数字与卡片描边颜色平滑过渡；状态胶囊文字与提示文案切换使用 `AnimatedContent`；已保存卡片展开 / 收起（淡入 + 上滑 + 展开高度）；倒计时遮罩整屏淡入缩放（88%→100%），每秒数字放大淡入 / 缩小淡出，环形进度每 33ms 刷新；触感反馈（选择档位轻触、开始 / 停止确认）。
- **图标**：全部为 Canvas 手绘（`ui/AppIcons.kt`），不引入 `material-icons-extended`。

### 录屏流程

1. 点击「开始录屏」：按当前设置检查所需权限（见「权限说明」），缺少阻塞权限时请求并在底部 Snackbar 提示；Android 13+ 顺带申请通知权限（被拒绝不阻塞录制）。
2. 呼起系统投屏授权（`MediaProjectionManager.createScreenCaptureIntent()`）；用户取消则提示「已取消录屏」。
3. 授权通过后进入应用内 3 秒倒计时（`CountdownOverlay`，可取消）；倒计时结束调用 `ScreenRecordingService.start(...)` 启动前台服务开始录制，此时可切到任意应用或桌面。
4. 录制中：首页计时跳动、主按钮变为红色「停止并保存」；通知栏常驻通知实时显示已录时长与「停止并保存」动作（`ACTION_STOP`），点击通知回到应用。
5. 停止（应用内按钮或通知动作）：进入「正在保存」，写相册 `Movies/ScreenRecorder/`，成功后弹出带「分享」的通知，并在应用内显示已保存卡片（文件名、时长、大小、时间、分享 / 知道了）。

### 编码管线

- 不使用 `MediaRecorder`（系统内录需要 `AudioRecord` + `AudioPlaybackCapture`），自建 `AndroidScreenRecorder`：
  - 视频：`MediaCodec` H.264（AVC）Surface 输入 + `VirtualDisplay`，VBR，1 秒关键帧间隔，尺寸与帧率来自当前档位。
  - 音频：`AudioRecord`（系统内录：`AudioPlaybackCaptureConfiguration`，API 29+，采集 `USAGE_MEDIA` / `USAGE_GAME` / `USAGE_UNKNOWN`，48kHz 立体声；麦克风：48kHz 单声道）→ `MediaCodec` AAC-LC 128kbps。
  - 合流：视频与音频共用 `MediaMuxer`（MP4），任一路先就绪后等待另一路格式再开始写入。
  - 降级：音频轨初始化或运行失败时自动降级为仅视频，不中断录屏；应用内暂无单独提示（见 `TODO.md`）。
- 临时文件写在应用 `cacheDir`，停止后由 `AndroidMediaStoreVideoSaver` 转存相册并清理；不足 1 秒的录制判定为过短不保存（`RecordingError.TOO_SHORT`）。

### 参数档位

- **分辨率**：原始 / 1080P / 720P / 480P。按屏幕短边等比缩放、不放大（屏幕本身小于目标档位时保持原始尺寸）、宽高向下对齐到偶数。
- **帧率**：24 / 30 / 60 帧（默认 30）。
- **码率**：省空间 4 Mbps / 标准 8 Mbps / 高清 16 Mbps（默认标准）。
- **声音来源**：系统内录 / 麦克风 / 静音（默认系统内录；Android 10 以下自动降级为静音且档位置灰；系统内录与麦克风模式均需 `RECORD_AUDIO` 权限）。
- 参数卡片底部显示「预计 1 分钟约 xx MB · 当前输出 宽×高」；录制中四组档位全部锁定；选择通过 `SharedPreferences`（`screen_recorder_prefs`）持久化。

### 前台服务与通知

- `ScreenRecordingService`：`foregroundServiceType="mediaProjection|microphone"`；Android 14+ 先 `startForeground` 再 `getMediaProjection` 并 `registerCallback`，避免启动崩溃。
- 常驻通知（渠道 `screen_recording`，id 2001，低优先级、静默）显示已录时长并带「停止并保存」按钮，点击通知回到应用；保存完成通知（渠道 `recording_result`，id 2002）带系统分享面板入口。
- 录制期间持有 `PARTIAL_WAKE_LOCK`（最长 6 小时），熄屏、切后台继续录制。
- 服务与界面通过进程内单例 `ScreenRecorderController`（`StateFlow<ScreenRecorderUiState>`）同步状态（IDLE / RECORDING / SAVING、计时、最近保存、错误）。

### 保存与分享

- 保存位置：`Movies/ScreenRecorder/`（Android 10+ 通过 MediaStore `IS_PENDING` 写入，Android 9 及以下直接写公共目录 + `MediaScanner`，分享经 `FileProvider`）。
- 命名：`录屏_yyyyMMdd_HHmmss.mp4`，同名自动追加 ` (2)`、` (3)`…（MediaStore 去重）。
- 应用内分享：`ACTION_SEND`（`video/mp4`）+ `ClipData` 读权限授予 + 系统分享面板；没有可用应用时提示。
- 错误提示：启动失败、保存失败、录制过短（不足 1 秒）均有中文 Snackbar。

### 权限与授权引导

- 引导卡片常驻说明投屏授权：点击「知道了」可持久关闭该行；每次开始录屏系统仍会弹一次投屏授权。
- 按需显示麦克风（当前声音来源需要时）、通知（Android 13+ 未授予时）、存储（Android 9 及以下未授予时）引导行，`RECORD_AUDIO` / `WRITE_EXTERNAL_STORAGE` 未授予时提供「允许」按钮；通知行只做说明与提示（不阻塞录制）。
- 权限被永久拒绝时引导行改为「前往系统设置」，从系统设置返回后自动刷新授权状态。
- 全部就绪时显示「权限已就绪，开始录屏时只需确认系统投屏授权」。

## 技术栈

- Kotlin 2.4.21 + Jetpack Compose + Material 3
- AGP 9.4.1（内置 Kotlin）+ Gradle 9.8.2，JVM 17
- minSdk 26 / targetSdk 36 / compileSdk 37（`androidx.core:core-ktx` 1.19.1 要求）
- 录屏：`MediaProjection` + `VirtualDisplay` + `MediaCodec`（H.264 / AAC-LC）+ `AudioRecord`（`AudioPlaybackCapture`）+ `MediaMuxer`
- 共享设计系统：`com.zenkit:common`（本仓库不修改，通过 `-PzenkitCommonPath` 引用本地源码）
- 依赖原则：除 Compose / AndroidX / `zenkit-common` 外不引入额外三方库；未使用 GMS、Firebase、广告或统计 SDK

## 模块与目录

```text
app/src/main/kotlin/com/zenkit/screenrecorder/
  domain/recording/  纯 Kotlin 业务逻辑：RecordingPresets（分辨率 / 帧率 / 码率 / 声音来源档位、VideoSizeCalculator、
                     AudioModePolicy、RecordingConfig 与 RecordingConfigResolver）、RecordingSettings（设置模型、
                     Codec 编解码、Repository 接口）、RecordingFormatter（时长 / 大小 / 码率 / 预估 / 日期）、
                     RecordingNaming（默认命名与去重）、Countdown（倒计时剩余秒数与进度）
  data/              AndroidScreenRecorder（MediaCodec + AudioRecord + MediaMuxer 录屏引擎，含 ScreenRecorderEngine 接口）、
                     MediaStoreVideoSaver（相册保存）、SharedPrefsRecordingSettings（设置持久化）
  recorder/          ScreenRecordingService（前台服务 + 计时 + 保存流程）、ScreenRecordingNotifier（通知渠道 / 常驻通知 /
                     保存通知 + 分享）、ScreenRecorderController（服务↔界面状态桥）、RecorderViewModel
  ui/                ScreenRecorderScreen（首页）、CountdownOverlay（倒计时遮罩）、Components（ZenCard / 按钮 / 状态胶囊 /
                     档位胶囊 / 引导行 / 按压回弹 / 脉冲相位 / 触感）、AppIcons（Canvas 手绘图标）、Permissions（运行时权限
                     状态与请求）、RecordingSharer（系统分享）、theme/ScreenRecorderTheme（浅色 / 深色色板、字体、圆角、渐变）
  MainActivity.kt / ScreenRecorderApplication.kt / AppContainer.kt
app/src/main/res/    strings.xml（全部中文文案）、主题（浅色 / 深色）、启动图标（ZenKit v2 自适应图标与五档密度兜底）、通知小图标、FileProvider 路径
app/src/test/kotlin/com/zenkit/screenrecorder/domain/recording/
                     VideoSizeCalculatorTest、RecordingConfigResolverTest、RecordingSettingsCodecTest、
                     RecordingFormatterTest、RecordingNamingTest、CountdownTest
```

设计要点：

- `domain/` 不依赖 Android，档位换算、参数解析、设置编解码、命名、格式化与倒计时均可在纯 JVM 上单测；录屏引擎、保存器、设置存储、SDK 版本均以接口 / 参数注入。
- 计时使用单调时钟 `SystemClock.elapsedRealtime()`，倒计时结束到服务启动之间由 `ScreenRecorderController` 桥接。
- 录制开始时按「当时的屏幕尺寸 + 参数」解析并锁定 `RecordingConfig`，随 Intent 传给服务。
- 不引入 `navigation-compose`、Room、Hilt：单页面轻量状态 + 简单 `AppContainer`，减少离线依赖与版本冲突。
- 图标为 Canvas 手绘（不引入 material-icons-extended）；主题自建浅色 / 深色配色（蓝色主色 `#3D6BFF`、录制红色 `#E5484D` / `#FF6B6F`）。

## 构建与测试

环境要求：JDK 17、Android SDK（platform `android-37.0`）。本机 C 盘空间紧张时建议把 Gradle 缓存放在其他盘（如 `F:/gradle`），并搭配本地 `zenkit-common` 源码：

```bash
# 单元测试
GRADLE_USER_HOME=F:/gradle ./gradlew :app:testDebugUnitTest -PzenkitCommonPath=F:/code/h1s97x/zenkit-common

# 构建 debug APK（产物：app/build/outputs/apk/debug/app-debug.apk）
GRADLE_USER_HOME=F:/gradle ./gradlew :app:assembleDebug -PzenkitCommonPath=F:/code/h1s97x/zenkit-common
```

单元测试共 **33 项**（全部通过）：

| 测试类 | 数量 | 覆盖内容 |
| --- | --- | --- |
| `VideoSizeCalculatorTest` | 7 | 按短边等比缩放、不放大、偶数对齐、极小屏幕边界 |
| `RecordingConfigResolverTest` | 7 | 参数解析、声音来源按 SDK 版本降级（API < 29 系统内录→静音）、预估分辨率 |
| `RecordingSettingsCodecTest` | 5 | 设置键值编解码、默认值、非法值回退 |
| `RecordingFormatterTest` | 5 | 时长、文件大小、码率、每分钟预估大小（含 / 不含音频）、中文日期 |
| `RecordingNamingTest` | 5 | 默认命名、同名追加序号、连续跳过已存在文件 |
| `CountdownTest` | 4 | 开始 / 剩余毫秒 / 进度 / 剩余秒数 / 结束判定 |

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `RECORD_AUDIO` | 系统内录（`AudioPlaybackCapture` 要求）或麦克风声音采集，运行时按需申请 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PROJECTION` / `FOREGROUND_SERVICE_MICROPHONE` | 录屏前台服务，保证切后台 / 熄屏继续录制 |
| `POST_NOTIFICATIONS` | Android 13+ 显示录屏常驻通知与保存通知（运行时申请，被拒绝不阻塞录制） |
| `WAKE_LOCK` | 录制期间保持 CPU 唤醒 |
| `WRITE_EXTERNAL_STORAGE`（仅 Android 9 及以下） | 保存到公共 `Movies/ScreenRecorder` 目录；Android 10+ 走 MediaStore 无需此权限 |

**不声明** `INTERNET`、`ACCESS_NETWORK_STATE` 等任何联网权限。

## 图标

启动图标已接入 ZenKit v2 图标包 `screenrecorder`（朱砂橙 #D95534，显示器边框 + 录制圆点 + 底座）：`mipmap-xxxhdpi/ic_launcher_foreground.png` 与 `ic_launcher_background.png` 为 432×432 自适应前景 / 背景层，`mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/` 提供 48–192px 传统 `ic_launcher.png` / `ic_launcher_round.png` 兜底，`mipmap-anydpi-v26/ic_launcher.xml` 与 `ic_launcher_round.xml` 引用 `@mipmap/ic_launcher_background` 与 `@mipmap/ic_launcher_foreground`，`AndroidManifest.xml` 使用 `android:icon="@mipmap/ic_launcher"` 与 `android:roundIcon="@mipmap/ic_launcher_round"`。图标包未提供 monochrome 单色层，未接入 API 33+ 主题图标；通知栏小图标仍为单色矢量 `drawable/ic_notification.xml`。

## 验证结果

- JVM 单元测试：**33 项全部通过**（`VideoSizeCalculatorTest` 7、`RecordingConfigResolverTest` 7、`RecordingSettingsCodecTest` 5、`RecordingFormatterTest` 5、`RecordingNamingTest` 5、`CountdownTest` 4）。
- 构建：`:app:assembleDebug` 成功，产物 `app/build/outputs/apk/debug/app-debug.apk`（11,196,783 字节，约 10.7 MB）。
- 模拟器实测（`emulator-5554`，Android 16 / API 36，1080×2400）：
  - 安装、冷启动；浅色与深色模式首页截图检查（深色由系统 `cmd uimode night yes` 切换后重启应用，卡片、色板、主色正常，测试后已还原）。
  - 用 `adb` 授予通知与麦克风权限后启动，无阻塞权限引导；系统投屏授权弹窗（Android 16 英文弹窗，选择 Share entire screen → Share screen）正常呼起。
  - 3 秒倒计时遮罩（「准备录屏」、环形进度、大数字、取消按钮）截图确认。
  - 录制中：前台服务带 `mediaProjection` 类型运行；常驻通知与状态栏计时同步跳动；应用内红色「正在录屏」态、主按钮变为「停止并保存」、四组档位置灰锁定、引导卡片隐藏。
  - 停止保存两条路径均点通：通知栏「停止并保存」动作（61.6 秒录制）与应用内「停止并保存」按钮（修复后 11.8 秒录制）。
  - 保存结果：文件落在 `/sdcard/Movies/ScreenRecorder/录屏_yyyyMMdd_HHmmss.mp4`；MediaStore 记录 `relative_path=Movies/ScreenRecorder/`、`width=1080`、`height=2400`、修复后 `duration=11762` ms；保存通知带「分享」动作；应用内「录屏已保存」卡片显示文件名、时长、大小、时间与「分享录屏 / 知道了」，底部 Snackbar 提示已保存。
  - MP4 结构自检（逐 box 解析）：时间戳修复后 mvhd 11.76 秒、视频轨 mdhd 11.76 秒（38 帧）；系统内录音轨 5.21 秒（244 帧），短于视频轨，见 `TODO.md`。
- 未实测项见 `TODO.md`「未验证」（麦克风声源实际录制、分享面板点击后的跳转、权限永久拒绝路径、旋转与长时录制、真机与 Android 10 以下）。

## 已知限制与未完成项

见 [`TODO.md`](TODO.md)；其中包含降级项（Android 9 及以下无系统内录等）与未在真机 / 模拟器完整验收的说明。

## 相关文档

- 变更记录：`CHANGELOG.md`
- 待办与降级项：`TODO.md`
- 许可证：`LICENSE`（Apache License 2.0）
