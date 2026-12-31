# TODO

本文件记录 screenrecorder 的降级项、已知限制与后续可做事项；如实标注未完成或未验证的内容。

## 已完成

- [x] CNB 流水线补齐：`main.push` 的 `build-and-test` 与新增的 `main.pull_request` 的 `pull-request-check` 均运行 `:app:testDebugUnitTest`、`:app:assembleDebug`、`:app:ktlintCheck`、`:app:koverXmlReportDebug`、`:app:koverVerifyDebug`；PR 作业不引用密钥、不同步 GitHub，`sync-to-github` 仍只在 `main.push` 执行。
- [x] Kover 行覆盖率门槛与基线重采：`app/build.gradle.kts` 为 debug 变体配置 `minBound(7)`（基线 11.44%，645 / 5638 行，留约 4.4 个百分点余量），`:app:koverVerifyDebug` 纳入 CI（本地已验证门槛调至 99 时任务报 `Rule 'line-coverage' violated` 失败）；重新采集 debug 变体 JVM 单测（32 个测试类 306 项）覆盖率：行 645 / 5638、指令 4988 / 48827（10.22%）、分支 451 / 2928（15.40%）、方法 203 / 704（28.84%）、类 87 / 181（48.07%）；README 新增「CI 与覆盖率」章节，`docs/ENGINEERING.md` 更新流水线、门槛与分包未覆盖说明。
- [x] 「我的录屏」首尾裁剪另存副本：新增纯逻辑 `VideoTrimPolicy`（`TrimRange` / `TrimValidation`：区间校验、边界收敛到至少 1 秒、`_裁剪.mp4` 副本命名）与 `AndroidVideoTrimmer`（`MediaExtractor` 起点 `SEEK_TO_PREVIOUS_SYNC` 对齐关键帧 + `MediaMuxer` 重封装视频 / 音频样本，不转码，临时文件放 cacheDir 并经 `AndroidMediaStoreVideoSaver` 存入相册，失败 / 取消清理临时文件）；`RecordingLibraryAdmin` 新增 `trim`；`RecorderViewModel.trimRecording` 校验区间、按 `RecordingNaming.uniqueName` 生成不重名副本名、成功后刷新列表并回调结果；录屏库卡片新增「裁剪」胶囊与 `TrimDialog`（`RangeSlider` 选起止、显示裁剪后时长、至少 1 秒才可确认）；新增 `VideoTrimPolicyTest` 8 项与 `RecorderViewModelTest` 裁剪 6 项。
- [x] 「我的录屏」按文件名搜索与排序：新增纯逻辑 `LibraryQuery` / `LibrarySortOrder` / `LibraryQueryPolicy`（关键词不区分大小写过滤文件名；最新 / 最早 / 名称 / 大小 / 时长五种排序，均带明确并列兜底）；`LibraryUiState` 增加 `queryKeyword` 与 `sortOrder` 并在刷新后保留，新增 `setLibraryKeyword` / `setLibrarySort`；录屏库顶部新增搜索框（带清除按钮、命中计数与无结果空态）与排序胶囊，非默认排序时改为单段平铺列表；新增 `AppIcon.SEARCH` / `AppIcon.TRIM`；新增 `LibraryQueryTest` 8 项与 `RecorderViewModelTest` 1 项。
- [x] 音频打断自动暂停：新增纯逻辑 `AudioInterruptionPolicy`（麦克风被系统静音且开启麦克风录制、或 `ACTION_AUDIO_BECOMING_NOISY` 耳机拔出时，仅录制中、未暂停、有音频且设置开启才自动暂停；麦克风解除静音只恢复由麦克风静音触发的暂停）；服务动态注册耳机拔出广播与 Android 10+ `AudioManager.AudioRecordingCallback`（`onRecordingConfigChanged` 判定 `isClientSilenced` 且音源为麦克风），暂停 / 恢复复用现有引擎 `pause` / `resume` 并与手动 / 息屏暂停状态分离，停止 / 销毁时注销；设置新增 `interruptionPause`（默认开，键 `interruption_pause`）与「其他」分组开关；新增 `AudioInterruptionPolicyTest` 5 项，`RecordingSettingsCodecTest` 与 `RecorderViewModelTest` 各补 1 项。
- [x] 单元测试增至 32 个测试类共 306 项（本轮新增 `AudioInterruptionPolicyTest` 5 项、`LibraryQueryTest` 8 项、`VideoTrimPolicyTest` 8 项，`RecordingSettingsCodecTest` 补 1 项，`RecorderViewModelTest` 补 8 项；此前 29 类 276 项），`:app:testDebugUnitTest`、`:app:assembleDebug` 与 `:app:ktlintCheck` 通过。
- [x] 录制中切换清晰度 / 帧率 / 码率：新增纯逻辑 `RecordingQualityPolicy`（`RecordingQuality` / `targetConfig`），按原始内容尺寸（`sourceWidth / sourceHeight`）以新清晰度档位重新 `VideoSizeCalculator.resolve` 换算输出尺寸（可升档也可降档），叠加新帧率 / 码率并保留音频开关、屏幕密度与麦克风降噪；选择无变化、参数非法、重建中或停止中返回 null。服务新增 `ACTION_UPDATE_QUALITY` 与 `ScreenRecordingService.updateQuality(...)`，设置页清晰度 / 帧率 / 码率在录制与暂停中可编辑并立即通知服务复用分段重建 `startSegmentRebuild`；重建期间收到的新选择暂存为 `pendingQuality`（只保留最后一次），新分段启动后与 pending resize 合并补做一次重建；`sourceWidth / sourceHeight` 在启动（首页经 `ProjectionGrant` 传入屏幕尺寸）、`onCapturedContentResize` 与屏幕旋转互换时维护；重建失败 / 停止 / 销毁路径清理暂存。新增 `RecordingQualityPolicyTest` 10 项。
- [x] 麦克风降噪开关：新增纯逻辑 `MicrophoneEffectPolicy`（开关、有效音频会话、回声消除 / 噪声抑制可用性 → 启用计划）；设置新增 `micNoiseSuppression`（默认开，键 `mic_noise_suppression`）并由 `RecordingConfigResolver` 透传到 `RecordingConfig`；服务经 `EXTRA_MIC_NOISE_SUPPRESSION` 传递；`AndroidScreenRecorder` 在麦克风 `AudioRecord` 创建后为其音频会话创建并启用 `NoiseSuppressor` / `AcousticEchoCanceler`（任一创建或启用失败静默忽略，不影响录音），音频初始化失败与 `cleanup()` 释放音效；设置页「声音」分组麦克风开关下新增「麦克风降噪」开关。新增 `MicrophoneEffectPolicyTest` 5 项，`RecordingSettingsCodecTest` / `RecordingConfigResolverTest` 各补 1 项。
- [x] 单元测试增至 29 个测试类共 276 项（本轮新增 `RecordingQualityPolicyTest` 10 项、`MicrophoneEffectPolicyTest` 5 项，`RecordingSettingsCodecTest` 与 `RecordingConfigResolverTest` 各补 1 项；此前 27 类 259 项），`:app:testDebugUnitTest`、`:app:assembleDebug` 与 `:app:ktlintCheck` 通过。
- [x] 视频编码器能力预检与自动降档：新增纯逻辑 `EncoderCapabilityPolicy`（`VideoEncoderCapability` / `VideoAdjustment` / `EncoderFitResult`）与 `AndroidVideoEncoderCapability`（读取 `MediaCodecInfo.VideoCapabilities` 的宽高、最大尺寸、宽高对齐、帧率与码率范围，并以 `areSizeAndRateSupported` 校验组合）；`AndroidScreenRecorder` 启动视频编码器前先探测当前设备 H.264 编码器能力，未请求降档时保持原参数不变，超限时按「等比缩小并向下对齐 → 降帧率（60→30→24→15）→ 仍不支持则每轮缩至 0.75 对齐取整」寻找可支持组合，码率夹在编码器支持范围内；编码器接口新增 `videoAdjustments` 记录本次降档项（尺寸 / 帧率 / 码率）。新增 `VideoEncoderCapabilityTest` 8 项。
- [x] 保存结果警示细化：`SavedRecording` 由单个 `warning` 字段改为 `warnings` 列表，新增 `savedWarningsFor` 汇总音频警示与 `RecordingWarning.VIDEO_ADJUSTED`（画质被编码器自动降档）；音轨失败原因细分为三档——`AudioCaptureOutcome.FAILED_PERMISSION`（初始化 / 启动抛 `SecurityException`）显示「未授予录音权限」、`FAILED_START` 显示「声音通道未能启动或被占用」、`ENDED_EARLY` 显示「录制中途声音中断」，首页保存卡片按原因展示对应中英文警示条。更新 `RecordingWarningTest`（11 项）与 `ScreenRecorderControllerTest`。
- [x] Android 14+ 单个应用录制内容尺寸变化适配：新增纯逻辑 `CaptureResizePolicy`（重建中 / 停止中、尺寸无效或换算结果与当前一致时返回 null，否则按新内容尺寸与当前清晰度档位生成目标 `RecordingConfig` 并保留帧率 / 码率 / 音频 / 密度）；服务注册 `MediaProjection.Callback.onCapturedContentResize`（校验当前投影并忽略滞后回调），尺寸变化时复用通用分段重建 `startSegmentRebuild(nextConfig)`（原 `startRotationRebuild` 泛化，屏幕方向监听改传 `RecordingRotation.rotate` 后的配置）；重建期间收到的新尺寸暂存并在新分段启动后补做一次校正，停止 / 失败 / 销毁路径清理暂存；`ScreenRecordingService.start` 新增 `resolution` 参数（`EXTRA_RESOLUTION`）由首页在授权通过时连同 `ProjectionGrant` 传入。新增 `CaptureResizePolicyTest` 8 项。
- [x] 单元测试增至 27 个测试类共 259 项（本轮新增 `VideoEncoderCapabilityTest` 8 项、`CaptureResizePolicyTest` 8 项，`RecordingWarningTest` 扩至 11 项并更新 `ScreenRecorderControllerTest`；此前 25 类 238 项），`:app:testDebugUnitTest`、`:app:assembleDebug` 与 `:app:ktlintCheck` 通过。
- [x] Android 14/15 MediaProjection 生命周期合规：明确「用户授权 → 立即以 `mediaProjection`（及按需 `microphone`）类型 `startForeground` 并展示通知 → `getMediaProjection` → 创建虚拟屏前注册 `MediaProjection.Callback`」顺序；系统撤销投影（用户从系统状态栏 / 系统界面停止投屏）时按 `ProjectionLifecyclePolicy` 分支处理——录制 / 暂停 / 旋转重建中尽量保存已录内容并收尾，手动停止保存中忽略重复回调，无会话时仅清理前台状态；`releaseProjection` 区分「系统已撤销」与「主动停止」避免重复收尾与误判；`onDestroy` 置销毁标记、确保退出前台并移除常驻通知、清理会话标记，旋转重建协程在销毁后不再挂回新引擎；`START_NOT_STICKY` 注释说明投影令牌不可复用、不自动重建。新增 `ProjectionLifecyclePolicy` 与 `ProjectionLifecyclePolicyTest` 5 项。
- [x] 录制中断后的恢复与状态处理：新增 `RecordingSession` / `RecordingSessionCodec`（`v1|startedAtMs|tempFile`，损坏数据返回 null）与 `RecordingSessionStore` / `SharedPrefsRecordingSessionStore`（同步 commit 缩小进程被杀丢失窗口）；服务开始录制与旋转重建成功后写入会话标记，正常保存 / 启动失败 / 重建失败 / 无会话停止 / 服务销毁后清除；`ScreenRecorderApplication.onCreate` 冷启动读取并清除遗留标记，删除未封口缓存视频、取消残留常驻通知，并置 `RecordingError.INTERRUPTED` 在首页提示重新录制；新增中英文文案与错误映射。新增 `RecordingSessionCodecTest` 5 项。
- [x] 通知声音按钮按音源选择并同步静音状态：新增 `NotificationAudioTogglePolicy`（系统通知操作区最多 3 按钮，声音按钮优先系统声音、未开启时回退麦克风、两路都关则不显示），通知文案区分「静音 / 恢复系统音」与「静音 / 恢复麦克风」；服务把系统声音可用 / 静音与麦克风可用 / 静音统一传给通知，录制 / 暂停 / 音轨切换后通知与浮窗状态一致；新增 `cancelOngoing` 供中断恢复清理残留通知。`MicMutePolicyTest` 补充通知音源选择 1 项（覆盖 4 种开关组合）。
- [x] 单元测试增至 25 个测试类共 238 项（本轮新增 `RecordingSessionCodecTest` 5 项、`ProjectionLifecyclePolicyTest` 5 项，`MicMutePolicyTest` 补充通知音源选择 1 项；此前 23 类 227 项），`:app:testDebugUnitTest`、`:app:assembleDebug` 与 `:app:ktlintCheck` 通过。
- [x] 系统声音与麦克风独立开关并可同时录制：`RecordingSettings` 改为 `systemAudio` / `microphone` 两个布尔（保留旧 `audio_mode` 解码并迁移为双开关）；`AudioSourcePolicy` 在 Android 10 以下自动关闭系统声音、麦克风保持独立；双 `AudioRecord`（系统立体声 + 麦克风单声道）经 `AudioMixer` 混成一路 48kHz 立体声 AAC；录制中可通过浮窗 / 首页 / 通知分别静音或恢复已开启的声源，暂停与旋转重建保持状态；`MicMutePolicyTest` 更新并补充 `SystemAudioTogglePolicy`，新增 `AudioMixerTest` 9 项。
- [x] 息屏暂停 / 亮屏恢复与息屏超 6 分钟自动结束：新增 `ScreenOffPolicy`（`AUTO_STOP_AFTER_MS = 6 分钟`）；服务动态注册 `ACTION_SCREEN_OFF / ACTION_SCREEN_ON` 广播，仅自动暂停触发亮屏自动恢复，手动暂停不受影响；计时循环检测息屏暂停超时后自动停止并保存；设置页「其他」可开关（默认开启）；新增 `ScreenOffPolicyTest` 5 项。
- [x] 录制控制浮窗与隐私保护说明：新增 `RecordingOverlayWindow`（`TYPE_APPLICATION_OVERLAY`，`FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_SECURE`），显示「正在录屏… + 计时」与系统声音、麦克风、暂停 / 继续、停止四个按钮；新增 `SYSTEM_ALERT_WINDOW` 权限与设置页授权引导；设置页新增「录屏隐私保护」说明，如实告知第三方 MediaProjection 无法隐藏系统 UI 与通知；前置摄像头画中画、触摸点可视化未实现（见降级项）。
- [x] 设置页对齐 ColorOS 录屏：按「画面 / 声音 / 其他」分组，展示清晰度、帧率（含耗电提示）、码率、视频编码（H.264 固定展示）、系统声音 / 麦克风双开关、录制控制浮窗、息屏暂停、隐私保护说明与倒计时；首页参数摘要同步显示双音频组合并同步中英文文案。
- [x] 单元测试增至 23 个测试类共 227 项（本轮新增 `AudioMixerTest` 9 项、`ScreenOffPolicyTest` 5 项，随双开关 API 更新 7 个既有测试文件；此前 21 类 208 项），`:app:testDebugUnitTest`、`:app:assembleDebug` 与 `:app:ktlintCheck` 通过。
- [x] 录制中麦克风静音：选择麦克风声源时，首页主卡片新增麦克风静音 / 恢复圆形按钮、通知栏常驻通知新增「静音 / 取消静音」操作；静音期间读到的 PCM 置零后继续送入 AAC 编码器，不中断录制且保持音频时间戳连续与音画同步；静音状态写入 `ScreenRecorderUiState.micMuted`，暂停 / 旋转重建保持、停止 / 失败 / 销毁复位；新增 `MicMutePolicy` 与 `MicMutePolicyTest` 6 项、`ScreenRecorderControllerTest` 补充 `micMuted` 用例 1 项，同步中英文界面与通知文案。
- [x] 录制画质设置（分辨率 / 帧率 / 码率档位可选并持久化）核对与补强：档位定义、设置页选择、`RecordingSettingsCodec` + `SharedPrefsRecordingSettings` 持久化与 `RecordingConfigResolver` 解析已在既有版本落地；本轮抽出纯逻辑 `EncoderSpecs`，把 `RecordingConfig` 统一映射为 MediaCodec 视频 / AAC 音频编码器规格（含偶数尺寸与正数校验），并新增 `EncoderSpecsTest` 6 项覆盖全部画质档位组合到编码器参数的传递与旋转后规格有效性。
- [x] 启动图标接入 ZenKit v2 图标包 `screenrecorder`（朱砂橙 #D95534，显示器边框 + 录制圆点 + 底座）：432×432 自适应前景 / 背景 PNG + 五档密度传统图标兜底 + `mipmap-anydpi-v26` 自适应配置；图标包未提供 monochrome 层，未接入 API 33+ 主题图标。
- [x] ColorOS 风格视觉与动效底座：`RecorderPalette` 浅色 / 深色 tonal 调色板与 Material 3 映射、`RecorderMotion` 动效令牌、`StaggerReveal` 错峰入场、`ShimmerBox` 扫光占位、`EmptyState` 双层圆环空态、`RoundIconButton`、`CircleActionButton` 加载态与基于 View 系统常量的触感反馈。
- [x] 首页视觉升级：各区块 55ms 错峰入场、录制中主视觉卡片染色、状态胶囊 / 提示 / 计时与描边统一过渡、保存阶段主按钮加载圈。
- [x] 「我的录屏」页面：按自然日分组展示相册内录屏（缩略图、时长角标、大小、分辨率），支持播放与分享；覆盖加载骨架屏、空态引导、读取失败重试与列表错峰入场；页面间过渡与系统返回。
- [x] 倒计时时长可选：录制参数新增「倒计时」档位（0 / 3 / 5 / 10 秒，默认 3 秒），持久化到设置并在倒计时遮罩前生效；0 秒档位投屏授权通过后直接开始录制，不显示倒计时遮罩。
- [x] 暂停 / 继续录制：首页主卡片新增「暂停 / 继续」辅助按钮与「已暂停」状态胶囊，通知栏常驻通知新增「暂停 / 继续」操作；暂停期间画面帧与 PCM 丢弃、计时冻结，恢复后成片时间线连续；暂停状态同步到桌面小组件与快捷设置磁贴；录制引擎新增 `pause()` / `resume()`，新增 `PauseTimeline`（9 项）与 `ActiveTimeTracker`（9 项）单测。
- [x] 录制中旋转屏幕重建编码器：监听屏幕方向变化（`DisplayListener` 与 `onConfigurationChanged`），横竖屏切换时封口并静默保存当前分段，再用同一 MediaProjection 按互换后的宽高启动新分段，避免画面拉伸 / 黑边；旋转前后各保存为独立 MP4 分段（不合并），新分段启动失败保留已保存分段并提示；新增 `RecordingRotation` 与 `RecordingRotationTest` 8 项单测。
- [x] 单元测试增至 21 个测试类共 208 项（本轮新增 `EncoderSpecsTest` 6 项、`MicMutePolicyTest` 6 项、`ScreenRecorderControllerTest` 补充 `micMuted` 用例 1 项；此前含 `RecordingRotationTest` 8 项、`PauseTimelineTest` 9 项、`ActiveTimeTrackerTest` 9 项、`CountdownTest` 补充 1 项、`ScreenRecorderControllerTest` 补充 2 项），`:app:testDebugUnitTest`、`:app:assembleDebug` 与 `:app:ktlintCheck` 通过。
- [x] 「我的录屏」多选批量删除：管理模式、卡片勾选、全选 / 取消全选、删除所选与二次确认弹窗；Android 11+ 走系统删除确认，Android 10 及以下直接删除，删除后刷新列表并提示结果。
- [x] 「我的录屏」重命名：卡片「重命名」弹窗，自动补全 `.mp4` 并校验空 / 超长 / 非法字符，重名自动追加序号；Android 10+ 更新 MediaStore `DISPLAY_NAME`，Android 9 及以下重命名文件并触发 `MediaScanner`；录屏库改为按专用目录识别录屏，不再依赖 `录屏_` 前缀。
- [x] 音频失败提示：音频轨启动失败或录制中途中断导致保存为无声视频时，已保存卡片显示「本次未能采集到声音」警示条（原先静默降级无提示）。
- [x] 桌面小组件（App Widget）：2×2 小组件展示录制状态，空闲时点击打开应用进入录屏流程，录制中点击停止并保存，录制状态变化时自动刷新。
- [x] 英文界面：`values-en/strings.xml` 覆盖全部界面 / 通知 / 快捷方式 / 磁贴文案，跟随系统语言切换；录屏库分组标签与日期格式本地化（`RecordingLibraryGrouper` 支持传入标签与 `Locale`）。
- [x] 「我的录屏」应用内播放器：点击卡片或「播放」在应用内弹窗播放（`VideoView` + `MediaController`，自动播放、进度拖动、暂停 / 继续），显示文件名 / 时长 / 大小，播放失败可改用系统播放器。
- [x] Android 14+ 部分屏幕（单个应用）录制：投屏授权传入 `MediaProjectionConfig.createConfigForUserChoice()`，系统弹窗可选「整个屏幕」或「单个应用」，Android 13 及以下仍为整屏录制。
- [x] 横屏 / 平板自适应布局：可用宽度 ≥ 600dp 时首页左右双栏、录屏库 2 列（≥ 960dp 为 3 列）网格并限制内容区最大宽度，应用内播放器弹窗限制最大宽度并支持滚动；新增 `AdaptiveLayout` 与 `AdaptiveLayoutTest` 3 项。
- [x] 「我的录屏」单条删除：卡片新增「删除」胶囊与单条确认弹窗（显示文件名），复用批量删除流程；操作胶囊在窄屏 / 多列网格下自动换行，新增 `AppIcon.DELETE` 图标。
- [x] 「我的录屏」应用内播放器倍速：播放弹窗新增倍速按钮，循环切换 1x / 1.5x / 2x，通过 `MediaPlayer.playbackParams` 实时变速，不支持的设备自动忽略。
- [x] 真机 / 模拟器验收步骤整理：新增 `docs/MANUAL_VERIFICATION.md`，把「未验证」清单拆成 15 组可照着操作的验收步骤（含健壮性修复项的验证点），并在 TODO 未验证小节链接。
- [x] 健壮性修复（续）：录屏库异步任务不再把协程取消当成异常（`runLibraryTask` + 5 项单测）；文件大小四舍五入到 1024.0 时自动进位到下一单位。
- [x] 健壮性修复：权限永久拒绝记录持久化到 SharedPreferences（`PermissionRequestMemo` 8 项单测）、外部入口在录制中 / 倒计时中不再误触发停止、无录制时收到停止指令不再误报错误、Android 9 及以下目录扫描逐文件容错、音频初始化中途失败释放已创建的 AudioRecord / MediaCodec。
- [x] 单元测试增至 15 个测试类共 146 项（在 11 个纯逻辑测试类上补齐边界 / 异常 / 空态 / 状态恢复用例，另有 `PermissionRequestMemoTest` 8 项、`ScreenRecorderControllerTest` 8 项、`LibraryTaskTest` 4 项、`RecordingFormatterTest` 文件大小进位 1 项），`:app:testDebugUnitTest` 与 `:app:assembleDebug` 通过。
- [x] 桌面快捷方式与快捷设置磁贴：长按图标快捷方式「开始录屏」/「我的录屏」，快捷设置磁贴显示录制状态并在录制中一键停止、空闲时打开应用进入录屏流程。

## 降级项

- **Android 9 及以下无系统内录**：`AudioPlaybackCapture` 仅 Android 10+ 可用；低版本「录制系统声音」开关自动关闭并置灰，麦克风开关仍可独立开启；两者都关闭时保存为无声视频。
- **系统内录受应用限制**：声明禁止截屏的应用（`FLAG_SECURE`、DRM 音频）可能黑屏或无声，这是 Android 平台限制，无法绕过。
- **音频失败降级为无声（已区分原因提示）**：音频轨初始化或运行失败时自动降级为仅视频以保证录屏不中断；保存结果警示条区分「缺少录音权限（`SecurityException`）」「声音通道未能启动或被占用 / 音源不支持」「录制中途声音中断」三类；设备占用与音源不支持由系统 API 无法进一步区分，统一归为第二类。
- **Android 9 及以下录屏库信息受限**：列表条目通过旧版目录扫描获得，不显示缩略图（占位图标）且时长恒为 0，仅显示文件名与大小；目录内所有 `.mp4` 均会列出（不再要求 `录屏_` 前缀）。
- **无声音预设细化**：系统声音仅采集 `USAGE_MEDIA` / `USAGE_GAME` / `USAGE_UNKNOWN`，不含通话、无障碍等音频；麦克风直接 `AudioRecord` 采集，双路同时开启时按左右声道加法混合并限幅；系统声音轨不做降噪，麦克风可选「麦克风降噪」（默认开，调用系统 `NoiseSuppressor` / `AcousticEchoCanceler`，可用性与实际效果取决于机型，创建 / 启用失败静默忽略）。
- **旋转 / 内容尺寸变化 / 画质切换分段保存（不合并）**：录制中旋转屏幕、被录内容尺寸变化（Android 14+ `onCapturedContentResize`）或在设置页切换清晰度 / 帧率 / 码率时，会封口当前分段并按新尺寸或新参数重建编码器，前后各保存为独立 MP4 文件，不合并为单个文件；不足 1 秒的旧分段会被丢弃；重建期间收到停止指令会等旧分段保存完再收尾（新分段若刚启动会被丢弃）；重建期间收到的新尺寸 / 新画质选择在新分段启动后合并补做一次重建（连续切换只保留最后一次选择）；新分段启动失败时保留已保存分段并提示「旋转后重新开始录制失败」。整屏旋转时 `DisplayListener` 与 `onCapturedContentResize` 可能先后触发，已用重建状态与目标尺寸比对去重，但两者时序（含单应用内容方向与屏幕方向不一致的场景）及画质切换与旋转 / 尺寸变化的叠加时序需真机确认。
- **录制中只能静音 / 恢复已开启的声源**：系统声音与麦克风在开始录制时决定是否采集；录制中的浮窗 / 首页开关只对已开启的声源生效（将对应 PCM 置零后继续送入 AAC 编码器，保持时间线连续），未开启的声源不能中途加入；静音期间仍占用对应录音通道，不释放给其他应用。通知栏受系统 3 按钮限制只提供单个声音静音按钮（优先系统声音、未开启时回退麦克风），两路同时开启时需在浮窗 / 首页分别切换。
- **控制浮窗依赖悬浮窗权限与 ROM**：`TYPE_APPLICATION_OVERLAY` 需要用户授予 `SYSTEM_ALERT_WINDOW`，未授权时浮窗不显示、仅保留通知栏控制；`FLAG_SECURE` 能否让浮窗从成片中消失取决于厂商对 MediaProjection 的处理，需真机确认。
- **录屏隐私保护的系统限制**：第三方 MediaProjection 只能录制整屏（或 Android 14+ 单个应用），会一并录入状态栏、通知、控制中心与其他应用内容，无法隐藏；本应用只通过 `FLAG_SECURE` 尝试排除自己的浮窗，并在设置页说明该限制。
- **前置摄像头画中画未实现（可行方案已明确）**：需要 `CAMERA` 权限与 `FOREGROUND_SERVICE_CAMERA`（服务 `foregroundServiceType` 追加 `camera`）；用 Camera2 把前 / 后摄像头帧渲染到相机 OES 纹理，同时把 MediaProjection 的 VirtualDisplay 输出到屏幕 OES 纹理，再在独立 EGL / OpenGL ES 渲染线程把「整屏画面 + 圆角小窗（可开关 / 拖动 / 切换前后摄 / 缩放 / 镜像 / 旋转）」合成到 MediaCodec 的 `createInputSurface()`，相机打开失败时回退为无小窗录制。该方案改动编码输入链路、稳定性风险高，且无法在纯代码 / 无真机条件下验证，本轮不引入，不能牺牲现有录制稳定性。
- **点击动作可视化未实现**：需要实现并让用户手动在系统「无障碍」设置中开启 `AccessibilityService`（展示触摸位置通常还需悬浮层与 API 34+ 的 `onMotionEvent` 或自绘指示），权限敏感且无法用 JVM 单测验证，未在本轮实现。
- **画质自动降档依赖编码器能力上报**：启动视频编码器前已按 `MediaCodecInfo.VideoCapabilities` 预检并对超限分辨率 / 帧率 / 码率自动降档（先降帧率再缩尺寸，码率夹取），保存结果会提示已自动调整；若厂商编码器能力上报不准或 `configure` 仍失败，则回退为原有「启动失败」提示并结束本次录制。
- **暂停实现方式**：暂停期间不停止 `AudioRecord` 与编码器，而是丢弃画面帧与 PCM 并冻结计时；恢复后按编码器时间戳减去累计暂停时长保持时间线连续。不同芯片编码器的输出时间戳基准与暂停期间行为需真机验证（是否出现音画不同步或关键帧异常）。
- **倒计时在应用内且仅四档**：倒计时遮罩只显示在录屏应用自身页面，倒计时结束才启动服务，用户需在倒计时结束前切到要录制的画面（提示文案已说明）；仅提供 0（关闭）/ 3 / 5 / 10 秒四档，不支持任意秒数。
- **系统内录音轨可能短于视频轨**：模拟器两次实测（61.6 秒与 11.8 秒录制）中，系统内录音轨分别只有 31.6 秒与 5.2 秒；推测模拟器没有持续媒体播放输出时 `AudioPlaybackCapture` 不会持续送数据，真机播放音乐 / 视频时的表现未验。视频轨完整，文件可正常播放。

- **音频打断自动暂停依赖系统回调与 ROM**：仅 Android 10+ 通过 `AudioManager.AudioRecordingCallback` 的 `isClientSilenced` 判定麦克风被静音（仅开启麦克风录制时生效），耳机拔出通过 `ACTION_AUDIO_BECOMING_NOISY` 广播在断开音频输出时暂停；麦克风解除静音只自动恢复由麦克风静音触发的暂停，耳机拔出 / 手动 / 息屏暂停不自动恢复；录制中系统声音是否被同时静音、不同 ROM 的回调时机与蓝牙设备表现需真机验证。
- **首尾裁剪不重新编码**：裁剪通过 `MediaExtractor` + `MediaMuxer` 重封装指定区间的视频 / 音频样本，不转码，起点只能对齐到请求位置之前最近的关键帧（成片可能比所选起点略早开始），结束点为早于结束时间的最后一个样本，至少保留 1 秒；不支持中间删除 / 多段拼接 / 转 GIF / 压缩；Android 9 及以下列表时长恒为 0，不显示裁剪按钮；旋转 / 画质切换产生的分段各自独立，可分别裁剪。

## 未验证（真机 / 模拟器未覆盖）

早期 MVP 阶段在模拟器（Android 16 / API 36）实测过：安装冷启动、浅色 / 深色首页、系统投屏授权、倒计时遮罩、录制中前台服务与通知、通知栏与应用内两种停止保存、保存到相册与已保存卡片、MP4 结构与时长自检（11.8 秒与 61.6 秒两次录制）。

本轮（ColorOS 风格前端升级 + 录屏库 + 音频降级提示）只完成了代码、单元测试与 `assembleDebug` 构建，未上机实测。以下项目仍未验证，仅由代码检查与单测覆盖：
逐项验收步骤见 [docs/MANUAL_VERIFICATION.md](docs/MANUAL_VERIFICATION.md)（按功能分组的操作与预期结果），实测后可在对应小节记录设备与日期。

- 升级后的首页浅色 / 深色实际观感：错峰入场、按压回弹、录制中卡片染色、状态过渡、保存加载圈、触感反馈、窗口底色与页面过渡。
- 「我的录屏」页面全流程：入口跳转与返回、加载骨架屏、空态与「开始录屏」、错误重试、按日分组列表、缩略图加载与内存缓存、点击卡片与胶囊按钮调用系统播放器、分享面板跳转、保存新录屏后自动刷新。
- 音频降级警示条在真实无声录制时的三种文案展示：未授予录音权限（拒绝权限后开始录制）、声音通道被占用 / 音源不支持、录制中途声音中断。
- 编码器能力预检与自动降档：低端机或高分辨率 + 高帧率组合下启动后实际录制尺寸 / 帧率 / 码率回退到编码器支持范围内且能正常录制，保存卡片出现「画质已自动调整」警示条；编码器能力齐全的设备上所选参数保持原样、不出现警示条。
- 录制中切换画质：录制 / 暂停中修改清晰度（升档与降档）、帧率、码率后旧分段自动保存并按新参数启动新分段、成片尺寸与所选档位一致无拉伸、无变化档位不产生多余分段、重建空档期连续切换只按最后一次选择补做一次重建、与旋转 / Android 14+ 内容尺寸变化叠加的时序、重建期间停止保存的行为、新分段启动失败时保留已保存分段并提示。
- CNB 流水线：新增的 `main.pull_request` 的 `pull-request-check` 与 Kover 覆盖率门槛任务尚未在 CNB 上实际触发（本地已验证单测、构建、ktlint、Kover 报告与 `koverVerifyDebug` 门槛通过 / 失败两条路径）；`.cnb.yml` 的 PR 触发配置需推送后由 PR 实测确认。
- 音频打断自动暂停：设置页「其他」开关显示与持久化；录制中来电 / 语音助手 / 其他应用占用麦克风时自动暂停且计时冻结、麦克风恢复后自动继续；拔出耳机自动暂停、重新插入后不自动恢复；关闭设置或不开启麦克风录制时不受影响；已手动 / 息屏暂停时不被打断覆盖；暂停中被系统打断再解除后不误恢复；停止 / 销毁后监听已注销。
- 「我的录屏」搜索与排序：搜索框输入过滤（不区分大小写）、清除按钮、命中计数与无结果空态、全选 / 删除基于过滤结果、刷新后保留关键词与排序；五种排序（最新 / 最早 / 名称 / 大小 / 时长）与并列兜底、非默认排序平铺展示、默认排序恢复按日分组；英文界面文案。
- 「我的录屏」首尾裁剪：卡片「裁剪」胶囊显示条件（时长 ≥ 1 秒）、RangeSlider 拖动与边界收敛、不足 1 秒禁用确认、裁剪后时长提示、确认后另存 `_裁剪.mp4` 副本（重名自动追加序号）、原文件不变、起点对齐最近关键帧的误差、音频轨与原片音画同步、裁剪副本可正常播放 / 分享 / 重命名 / 删除、失败（无视频轨 / 损坏文件）提示「裁剪失败，请重试」且不残留临时文件、裁剪进行中退出页面或取消的清理。
- 麦克风降噪：设置页开关显示与持久化、开启 / 关闭降噪后的实际听感差异（噪声抑制与回声消除是否生效取决于机型）、仅系统声音或双路同开时不受影响、不支持设备静默回退、暂停 / 旋转 / 画质切换重建后新分段仍按设置生效、停止后音效释放不占用麦克风。
- Android 14+ 单个应用录制的 `onCapturedContentResize` 重建：被选应用窗口缩放 / 旋转后自动保存旧分段并按新内容尺寸启动新分段、方向与比例正确无拉伸黑边、清晰度档位仍按短边缩放、重建期间继续缩放或点击停止的表现，以及整屏旋转时 `DisplayListener` 与尺寸回调同时触发是否只重建一次。
- 画质降档警示条在真实降档录制后的展示。
- 倒计时时长档位切换与遮罩实际显示时长（含新增的 0 秒关闭档位：授权后直接开始录制、无倒计时遮罩、设置持久化与旧版本设置兼容）；「我的录屏」管理模式、多选 / 全选、删除确认弹窗、Android 11+ 系统删除确认与旧版文件删除的实际表现。
- 暂停 / 继续录制：首页暂停 / 继续辅助按钮与通知栏操作切换、暂停期间计时冻结与状态胶囊 / 小组件 / 磁贴同步、暂停期间切后台或熄屏、恢复后成片时长与音画同步（不含暂停时段）、暂停中停止保存与暂停中旋转屏幕。
- 系统声音与麦克风独立开关：设置页两开关同时开启 / 单独开启 / 全关的持久化与旧版 `audio_mode` 迁移、Android 10 以下系统声音置灰与麦克风独立可用、双路同时录制成片听感与音画同步、录制中通过浮窗 / 首页 / 通知分别静音与恢复（系统声音与麦克风互不影响）、静音段成片为静音、静音状态下暂停 / 继续与旋转分段保持状态、停止后复位；静音期间对应录音通道仍被占用。
- 录制控制浮窗：设置页授权引导跳转系统「显示在其他应用上层」页面、授权后录制中顶部浮窗显示与计时刷新、四个按钮（系统声音 / 麦克风 / 暂停/继续 / 停止）点击、按钮不可用置灰、未授权时退化为仅通知栏控制、旋转重建后浮窗状态、以及浮窗是否确实未出现在成片中（`FLAG_SECURE` 不同 ROM 表现不同）。
- Android 14/15 投影生命周期与系统撤销：授权后立即启动前台服务并展示通知、`MediaProjection.Callback` 在创建虚拟屏前注册；录制中 / 暂停中 / 旋转重建中从系统状态栏或系统界面停止投屏（系统撤销投影）时已录内容尽量保存并收尾、浮窗与通知同步消失、无残留前台服务；手动停止保存中系统再撤销不重复收尾；切后台 / 熄屏长时录制不被回收；服务被系统销毁时退出前台并移除常驻通知。
- 通知声音按钮与状态同步：仅开系统声音 / 仅开麦克风 / 两路同开 / 全关四种组合下通知声音按钮的指向与文案（系统音优先、否则麦克风、全关不显示）、点击后静音状态与浮窗 / 首页一致、暂停 / 继续与旋转重建后通知文案与计时正确、通知操作区不超过 3 个按钮。
- 录制中断恢复：录制中强杀进程 / 模拟崩溃后重新打开应用，确认未封口缓存视频被清理、残留常驻通知被取消、首页提示「上次录屏未正常结束，请重新录制」；正常停止保存 / 启动失败 / 旋转重建失败后重启不误报中断；旋转重建中途杀进程的遗留文件清理。
- 息屏暂停 / 亮屏恢复 / 6 分钟自动结束：开启设置后熄屏自动暂停且计时冻结、亮屏自动恢复、手动暂停时熄屏不自动恢复、关闭设置后熄屏继续录制、持续息屏超过 6 分钟自动停止并保存（需等待 6 分钟）、息屏暂停期间停止保存或旋转屏幕、来电或系统弹窗打断。
- 隐私保护说明：设置页文案展示；实际录制时状态栏 / 通知 / 控制中心仍会进入成片（平台限制，预期如此）。
- 前置摄像头画中画与点击动作可视化：本轮未实现（画中画可行方案见降级项），设置页无对应开关，无需验收。
- 录制画质档位：分辨率 / 帧率 / 码率各档位切换与杀进程后持久化保留、成片实际分辨率（短边等比缩放且偶数宽高）/ 帧率 / 码率与所选档位一致、超出设备编码器能力的组合按预检自动降档并提示、编码器能力上报异常导致 `configure` 失败时提示「启动失败」。
- 录制中旋转屏幕分段重建：横竖屏切换后自动保存旧分段并启动新分段（相册出现旋转前 / 后两个 MP4）、各段方向与分辨率正确无拉伸黑边、分段时长与缩略图信息、快速连续旋转与重建期间点击停止、暂停中旋转、新分段启动失败时的提示与已保存分段、Android 14+ 单个应用录制旋转表现。
- 「我的录屏」重命名弹窗、输入校验、Android 10+ MediaStore 改名与 Android 9 及以下文件改名后列表刷新；重命名后按专用目录查询的兼容性（含旧版目录中非 `录屏_` 前缀的 mp4 是否被列出）。
- 「我的录屏」单条删除：卡片「删除」胶囊与四个操作胶囊的换行排布、单条确认弹窗文案、Android 11+ 系统删除确认与删除后列表刷新。
- 桌面小组件：添加到桌面的实际显示与深 / 浅色配色、点击开始 / 停止按钮的跳转与刷新、Android 12+ 小组件圆角裁剪、系统桌面重启后状态同步。
- 英文界面：系统切换为英文后的实际排版（长文案换行 / 截断）、分组日期格式、通知与磁贴文案，以及系统语言切换后的界面刷新。
- 横屏 / 平板自适应布局：手机横屏与平板上的首页双栏排布与内容最大宽度、录屏库 2 / 3 列网格与选区操作、播放弹窗最大宽度与滚动，以及旋转屏幕后布局切换的实际观感。
- 「我的录屏」应用内播放器：`VideoView` 自动播放、进度条拖动、暂停 / 继续、弹窗关闭后停止播放、竖屏录屏与不同长宽比画面的留黑显示、播放失败与「用系统播放器打开」跳转。
- 播放器倍速：1x / 1.5x / 2x 切换后的实际播放速度、音调变化与不同机型对 `playbackParams` 的支持情况。
- Android 14+ 单个应用录制：系统授权弹窗选择「单个应用」后，被选应用切后台时的录制表现、窗口尺寸变化时的分段重建与画面方向 / 比例适配（已处理 `onCapturedContentResize`，按新尺寸与当前清晰度档位重建分段）以及内录音频范围。
- 桌面快捷方式（长按图标菜单）与快捷设置磁贴：系统入口是否正常展示、快捷方式冷 / 热启动跳转、磁贴点击打开应用后自动进入录屏流程、录制中磁贴点击停止以及磁贴标签 / 状态刷新。
- 麦克风声源的实际录制（模拟器只验证了系统内录与视频轨）。
- 「分享录屏」按钮与保存通知「分享」动作打开系统分享面板后的实际跳转与接收应用。
- 权限被永久拒绝后的「前往系统设置」路径、通知权限被拒后的降级表现。
- 切后台或熄屏后的长时录制（只测了 11–62 秒的短时录制）与 Doze 模式。
- 真机及国产 ROM 的后台限制（自启动、省电策略、熄屏清理）；Android 14+ `mediaProjection` 前台服务各机型差异。
- Android 10–15 与 Android 9 及以下兼容路径（MediaStore 旧版直写 + `MediaScanner` + `FileProvider`、旧版录屏库扫描、系统内录档位置灰）。

## 功能空白（未做）

- 录制中已可切换清晰度 / 帧率 / 码率（按新参数分段重建，不合并分段，见「已完成」）；声音只能在开始时已开启的声源间静音 / 恢复，不能中途新增声源；暂停 / 继续与双路声音静音已支持（见「已完成」）。
- 录制控制浮窗已支持（见「已完成」）；仍无触摸指示 / 点击动作可视化（需 `AccessibilityService` 授权后自绘触摸点）、前置摄像头画中画（需 `CAMERA` 权限、`FOREGROUND_SERVICE_CAMERA` 与 OpenGL ES 合成到编码器输入 Surface，可行方案见降级项）、系统级隐藏通知 / 状态栏的隐私保护（第三方 MediaProjection 无法实现）。
- 「我的录屏」支持应用内播放（含 1x / 1.5x / 2x 倍速）、系统播放器打开、分享、重命名、首尾裁剪另存副本（不转码，见「已完成」）、按文件名搜索与五种排序、单条删除与多选批量删除；无中间删除 / 多段拼接 / 转 GIF / 压缩。
- 分享依赖系统分享面板与 `FileProvider` / MediaStore Uri，未做直传或社交平台 SDK 集成。
- 界面支持简体中文与英文，暂无其他语言。
- 横屏 / 平板使用统一的自适应双栏 / 多列布局，未针对折叠屏悬停态、分屏小窗与超宽屏做更细的定制。
- 音频打断（麦克风被系统静音 / 耳机拔出）已支持自动暂停（见「已完成」）；更细化的音频焦点申请与来电识别未做；录制中播放声音不静音。
