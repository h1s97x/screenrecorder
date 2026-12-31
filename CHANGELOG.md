# Changelog

All notable changes to ScreenRecorder will be documented in this file.

The format is based on Keep a Changelog.

## [0.0.6] - 2027-01-01

### Added

- CNB 流水线补齐：`main.push` 的 `build-and-test` 与新增的 `main.pull_request` 的 `pull-request-check` 均运行 `:app:testDebugUnitTest`、`:app:assembleDebug`、`:app:ktlintCheck`、`:app:koverXmlReportDebug`、`:app:koverVerifyDebug`；PR 作业不引用密钥、不同步 GitHub，`sync-to-github` 仍只在 `main.push` 执行。
- Kover 覆盖率（插件 0.9.11，Apache-2.0，未新增运行时依赖）与行覆盖率门槛：`app/build.gradle.kts` 为 debug 变体配置 `minBound(7)`，`:app:koverVerifyDebug` 纳入推送与 PR 两条作业。
- README 新增「CI 与覆盖率」章节；`docs/ENGINEERING.md` 同步流水线、门槛与分包未覆盖说明；`TODO.md` 同步已完成与未验证项。

### Changed

- 重新采集 debug 变体 JVM 单测（32 个测试类 306 项）覆盖率基线：行 645 / 5638（11.44%）、指令 4988 / 48827（10.22%）、分支 451 / 2928（15.40%）、方法 203 / 704（28.84%）、类 87 / 181（48.07%）；门槛 7% 按行覆盖率基线留约 4.4 个百分点余量。
- 本轮仅工程化与文档调整，未改业务代码。

## [0.0.5] - 2026-12-31

### Added

- 音频打断自动暂停（默认开，设置页「其他」分组）：录制中麦克风被系统静音（来电、语音助手或其他应用占用麦克风，Android 10+ 通过 `AudioManager.AudioRecordingCallback` 的 `isClientSilenced` 且音源为麦克风判定）或耳机拔出（`ACTION_AUDIO_BECOMING_NOISY`）时自动暂停并冻结计时，麦克风解除静音后仅自动恢复由麦克风静音触发的暂停；手动 / 息屏 / 耳机拔出暂停不被自动恢复。新增纯逻辑 `AudioInterruptionPolicy` 与 `AudioInterruptionPolicyTest` 5 项，设置新增持久化项 `interruption_pause`，`RecordingSettingsCodecTest` 与 `RecorderViewModelTest` 各补 1 项。
- 「我的录屏」按文件名搜索与排序：顶部新增搜索框（不区分大小写、可清除、显示命中计数与无结果空态）与排序胶囊（最新 / 最早 / 名称 / 大小 / 时长），非默认排序时改为平铺列表；关键词与排序在列表刷新后保留，全选 / 删除只作用于可见结果。新增纯逻辑 `LibraryQuery` / `LibrarySortOrder` / `LibraryQueryPolicy` 与 `LibraryQueryTest` 8 项，`RecorderViewModelTest` 补 1 项。
- 「我的录屏」首尾裁剪另存副本：卡片新增「裁剪」胶囊，弹窗内用 `RangeSlider` 选择保留区间（至少 1 秒）并显示裁剪后时长，确认后另存为 `<原名>_裁剪.mp4` 副本（重名自动追加序号），原录屏保持不变；基于 `MediaExtractor` + `MediaMuxer` 重封装指定区间的视频 / 音频样本，不转码，起点对齐到请求位置之前最近的关键帧。新增纯逻辑 `VideoTrimPolicy` 与 `VideoTrimPolicyTest` 8 项，`RecorderViewModelTest` 补 6 项，新增 `AndroidVideoTrimmer` 与 `TrimDialog`。
- 新增 `AppIcon.SEARCH` 与 `AppIcon.TRIM` 图标；补充中英文文案。

### Changed

- 单元测试增至 32 个测试类共 306 项（本轮新增 30 项），`:app:testDebugUnitTest`、`:app:assembleDebug` 与 `:app:ktlintCheck` 通过。
- 音频打断自动暂停依赖系统回调与 ROM，裁剪不重新编码（起点对齐关键帧、不支持中间删除 / 转 GIF / 压缩），限制见 README / TODO；三项功能均未上机验证。
- README / TODO / `docs/MANUAL_VERIFICATION.md`（新增第 32–34 节）与 `docs/ENGINEERING.md` 同步更新。

## [0.0.4] - 2026-12-31

### Added

- 录制中切换清晰度 / 帧率 / 码率：录制或暂停中设置页画质档位可编辑，修改后立即封口当前分段并按新参数启动新分段；清晰度按原始内容尺寸重新换算（支持升档与降档），帧率 / 码率直接应用，音频开关、屏幕密度与麦克风降噪保持不变；选择无变化或参数非法时不触发重建，重建空档期内的连续切换只保留最后一次选择，并在新分段启动后与 Android 14+ 内容尺寸变化合并补做一次重建。新增纯逻辑 `RecordingQualityPolicy` 与 `RecordingQualityPolicyTest` 10 项，服务新增 `ACTION_UPDATE_QUALITY` / `updateQuality` 并维护原始内容尺寸 `sourceWidth / sourceHeight`。
- 麦克风降噪开关：设置页「声音」分组新增「麦克风降噪」（默认开启，持久化键 `mic_noise_suppression`）；开启录制麦克风时在设备支持的情况下为麦克风音频会话启用系统 `NoiseSuppressor` 与 `AcousticEchoCanceler`，创建或启用失败静默忽略，音频初始化失败与录制结束时释放音效。新增纯逻辑 `MicrophoneEffectPolicy` 与 `MicrophoneEffectPolicyTest` 5 项，`RecordingSettingsCodecTest` 与 `RecordingConfigResolverTest` 各补 1 项。

### Changed

- 设置页录制中提示改为「录制中仅可调整画质」，并在修改清晰度 / 帧率 / 码率时说明将按新参数另存为新的分段（同步英文文案）。
- 单元测试增至 29 个测试类共 276 项（本轮新增 17 项），`:app:testDebugUnitTest`、`:app:assembleDebug` 与 `:app:ktlintCheck` 通过。
- 前置摄像头画中画与点击动作可视化仍未实现（方案与限制见 README / TODO）；录制中画质切换产生的分段与旋转 / 内容尺寸变化分段同样各自独立保存，不合并为单文件。
- README / TODO / `docs/MANUAL_VERIFICATION.md`（新增第 30–31 节）与 `docs/ENGINEERING.md` 同步更新。

## [0.0.3] - 2026-12-31

### Added

- 视频编码器能力预检与自动降档：启动视频编码器前读取设备 H.264 `MediaCodecInfo.VideoCapabilities`（最大宽高、宽高对齐、帧率与码率范围，并用 `areSizeAndRateSupported` 校验组合）；超限时等比缩小并向下对齐宽高、优先降低帧率（60→30→24→15）、仍不支持时逐级缩小尺寸，码率夹取到编码器支持范围；能力满足时保持所选参数不变。新增 `EncoderCapabilityPolicy` / `VideoEncoderCapability` / `AndroidVideoEncoderCapability` 与 `VideoEncoderCapabilityTest` 8 项。
- 保存结果画质自动降档警示：`SavedRecording` 改为 `warnings` 列表并新增 `RecordingWarning.VIDEO_ADJUSTED`，画质被编码器降档时在已保存卡片显示中英文警示条。
- 音频失败警示细化：区分缺少录音权限（`AudioCaptureOutcome.FAILED_PERMISSION`，由 `SecurityException` 识别）、声音通道未能启动或被占用 / 音源不支持（`FAILED_START`）、录制中途声音中断（`ENDED_EARLY`），保存卡片分别显示对应中英文警示条；`RecordingWarningTest` 扩至 11 项。
- Android 14+ 单个应用录制内容尺寸变化适配：注册 `MediaProjection.Callback.onCapturedContentResize`，被录内容尺寸变化时按新内容尺寸与当前清晰度档位重建编码器并分段保存；新增纯逻辑 `CaptureResizePolicy` 与 `CaptureResizePolicyTest` 8 项；服务把旋转重建泛化为 `startSegmentRebuild(nextConfig)`，重建期间收到的新尺寸在新分段启动后补做校正；首页在投屏授权通过时把清晰度档位一并传给服务。

### Changed

- 单元测试增至 27 个测试类共 259 项（本轮新增 21 项），`:app:testDebugUnitTest`、`:app:assembleDebug` 与 `:app:ktlintCheck` 通过。
- 前置摄像头画中画与点击动作可视化本轮仍未实现（方案与限制见 README / TODO），设置页无对应开关；通知栏声音按钮仍受系统 3 按钮限制只提供单个声音静音按钮。
- README / TODO / `docs/MANUAL_VERIFICATION.md`（新增第 27–29 节）与 `docs/ENGINEERING.md` 同步更新。

## [0.0.2] - 2026-12-30

### Added

- Android 14/15 MediaProjection 生命周期合规：明确「用户授权 → 立即以 `mediaProjection`（及按需 `microphone`）类型启动前台服务并展示录屏通知 → 获取 `MediaProjection` → 创建虚拟屏前注册 `MediaProjection.Callback`」顺序；系统撤销投影（用户从系统状态栏 / 系统界面停止投屏）时按 `ProjectionLifecyclePolicy` 分支把已录内容尽量保存并收尾，手动停止保存中忽略重复回调，无会话时仅清理前台状态；`releaseProjection` 区分系统撤销与主动停止避免重复收尾，`onDestroy` 确保退出前台、移除常驻通知并清理会话标记，旋转重建协程在销毁后不再挂回新引擎；`START_NOT_STICKY` 注明投影令牌不可复用、不自动重建。新增 `ProjectionLifecyclePolicyTest` 5 项。
- 录制中断后的恢复与状态处理：新增 `RecordingSession` / `RecordingSessionCodec` 与 `SharedPrefsRecordingSessionStore`，服务开始录制与旋转重建成功后持久化进行中会话标记，正常保存 / 启动失败 / 重建失败 / 服务销毁后清除；进程被回收或崩溃后下次冷启动删除未封口缓存视频、取消残留常驻通知，并在首页提示「上次录屏未正常结束，请重新录制」（新增 `RecordingError.INTERRUPTED` 与中英文文案）。新增 `RecordingSessionCodecTest` 5 项。
- 通知声音按钮按音源选择并同步静音状态：新增 `NotificationAudioTogglePolicy`，系统通知操作区最多 3 个按钮，声音按钮优先指向系统声音、未开启时回退麦克风、两路都关则不显示；文案区分「静音 / 恢复系统音」与「静音 / 恢复麦克风」；服务把两路音源可用 / 静音状态统一传给通知，录制 / 暂停 / 音轨切换后通知与浮窗一致；新增 `cancelOngoing` 供中断恢复清理残留通知。`MicMutePolicyTest` 补充通知音源选择 1 项。
- 系统声音与麦克风独立开关：设置改为「录制系统声音」（AudioPlaybackCapture，Android 10+）与「录制麦克风声音」两个独立开关，可同时开启；两路 `AudioRecord`（系统立体声 + 麦克风单声道）经 `AudioMixer` 混成一路 48kHz 立体声 AAC 音轨，单路增益叠加并限幅；录制中可在浮窗 / 首页 / 通知分别静音或恢复已开启的声源（静音段写入静音 PCM 保持时间线连续），暂停与旋转重建保持状态；保留旧版 `audio_mode` 读取并迁移为双开关；Android 10 以下自动关闭系统声音开关、麦克风仍独立可用；新增 `AudioMixerTest` 9 项并更新配置 / 设置 / 编码 / 静音 / 旋转 / ViewModel 单测。
- 息屏暂停 / 亮屏恢复与超时自动结束：设置页「其他」新增「息屏暂停录制」（默认开启）；熄屏时自动暂停（仅非手动暂停时）、亮屏自动恢复（仅恢复由息屏触发的暂停），熄屏暂停持续超过 6 分钟自动停止并保存；服务动态注册 `ACTION_SCREEN_OFF / ACTION_SCREEN_ON` 广播并在计时循环中检查超时；新增 `ScreenOffPolicy` 与 `ScreenOffPolicyTest` 5 项单测。
- 录制控制浮窗与隐私保护说明：设置页「其他」新增「录制控制浮窗」（默认开启，需「显示在其他应用上层」权限，附授权引导）；录制中在屏幕顶部显示「正在录屏… + 计时」以及系统声音、麦克风、暂停 / 继续、停止四个按钮，按钮状态与可用性随录制实时刷新；浮窗使用 `FLAG_SECURE` 避免自身进入成片（ROM 相关）；设置页新增「录屏隐私保护」说明，如实告知第三方 MediaProjection 无法从成片中隐藏状态栏、通知与其他应用内容。
- 设置页对齐 ColorOS 录屏：录制设置按「画面 / 声音 / 其他」分组，展示清晰度、帧率（附越高越流畅但更耗电提示）、码率、视频编码（H.264，固定展示）、系统声音 / 麦克风双开关、录制控制浮窗、息屏暂停与倒计时；首页参数摘要同步显示双音频组合；中英文文案同步更新。

- 录制中麦克风静音开关：选择麦克风声源录制时，首页主卡片新增麦克风静音 / 恢复圆形按钮，通知栏提供「静音 / 取消静音」操作，一键切换且不中断录制；静音状态写入界面状态与通知，旋转重建后保持静音；新增中英文界面与通知文案。
- 录制引擎支持麦克风静音：选择麦克风声源时可在录制中一键静音 / 恢复，静音期间读到的 PCM 置零后继续送入 AAC 编码器，保持音频时间戳连续与音画同步且不中断录制；新增 `MicMutePolicy` 与 `MicMutePolicyTest` 6 项单测。
- 录制中旋转屏幕自动重建编码器：监听屏幕方向变化（`DisplayListener` 与 `onConfigurationChanged`），检测到横竖屏切换后封口并静默保存当前分段，再用同一 MediaProjection 按互换后的宽高启动新分段，避免画面拉伸 / 黑边；旋转前、后各保存为独立 MP4（不合并为单文件），新分段启动失败时保留已保存分段并提示；新增 `RecordingRotation` 与 `RecordingRotationTest` 8 项单测。
- 支持暂停 / 继续录制：首页主卡片新增「暂停 / 继续」辅助按钮与「已暂停」状态胶囊，通知栏常驻通知新增「暂停 / 继续」操作；暂停期间画面帧与 PCM 丢弃、计时冻结，恢复后成片时间线连续、不含暂停时段；暂停状态同步到桌面小组件与快捷设置磁贴（磁贴 / 小组件点击仍为停止并保存）。
- 录制引擎支持暂停 / 继续：暂停期间画面帧按时间线丢弃、恢复后扣除暂停时长，音频 PCM 丢弃不推进音频帧，成片时间线连续；新增 `PauseTimeline`（9 项）与 `ActiveTimeTracker`（9 项）单测。
- 录制倒计时新增「0 秒（关闭）」档位：投屏授权通过后不再显示倒计时遮罩，直接开始录制；默认仍为 3 秒，设置与旧版本数据兼容。
- 应用内播放器倍速：播放弹窗新增倍速按钮，循环切换 1x / 1.5x / 2x，通过 `MediaPlayer.playbackParams` 实时变速（不支持的设备自动忽略）。
- 「我的录屏」单条删除：卡片新增「删除」胶囊，点击弹出确认弹窗（显示文件名）并复用批量删除流程（Android 11+ 走系统确认，旧版本直接删除，删除后刷新列表并提示）；操作胶囊改用 `FlowRow` 在窄屏 / 多列网格下自动换行，新增 `AppIcon.DELETE` 垃圾桶图标。
- 横屏 / 平板自适应布局：可用宽度 ≥ 600dp 时首页改为左右双栏（左栏录制主卡片与录屏库入口，右栏录制参数与使用引导）并限制内容区最大宽度；「我的录屏」改为 2 列（≥ 960dp 为 3 列）网格并限制最大宽度；应用内播放器弹窗限制最大宽度、高度不足时可滚动；新增 `AdaptiveLayout` 与 `AdaptiveLayoutTest` 3 项。
- 桌面小组件：新增 `ScreenRecorderWidgetProvider` 与 2×2 小组件布局（浅 / 深色配色），显示当前录制状态并提供主按钮——空闲时点击打开应用进入录屏流程，录制中点击直接停止并保存；`ScreenRecorderApplication` 监听录制状态自动刷新桌面上的全部小组件。
- 英文界面：新增 `values-en/strings.xml` 覆盖全部界面文案、通知、快捷方式与快捷设置磁贴，系统语言为英文时自动切换；录屏库分组标题（今天 / 昨天）与日期格式随语言本地化（英文 Today / Yesterday、MMM d / MMM d, yyyy），单测新增英文分组用例 1 项。
- 「我的录屏」应用内播放器：点击卡片或「播放」改为在应用内弹窗播放（系统 `VideoView` + `MediaController`，自动开始、可拖动进度与暂停 / 继续），弹窗标题显示文件名、时长与大小；播放失败给出提示，并可一键改用系统播放器打开。
- Android 14+ 部分屏幕（单个应用）录制：投屏授权改用 `MediaProjectionConfig.createConfigForUserChoice()`，系统授权弹窗可选择「整个屏幕」或「单个应用」；Android 13 及以下保持整屏录制，授权引导文案同步更新。
- 桌面快捷方式与快捷设置磁贴：长按应用图标可直接选择「开始录屏」（打开应用并自动进入录屏流程）或「我的录屏」快捷方式；通知栏快捷设置中可添加「开始录屏」磁贴，录制中点击立即停止并保存，未录制时点击打开应用进入录屏流程，磁贴状态与标签随录制状态实时变化；新增 `AppLaunchAction` 统一解析外部启动动作，`MainActivity` 支持 `onNewIntent` 转发，单测新增 `AppLaunchActionTest` 3 项。
- 倒计时时长可选：录制参数新增「倒计时」档位（3 秒 / 5 秒 / 10 秒，默认 3 秒），持久化到设置并在倒计时遮罩与录制启动前生效；「开始录屏」提示文案改为通用描述。
- 「我的录屏」多选批量删除：新增管理模式（顶栏「管理」进入，卡片点击勾选、全选 / 取消全选、已选计数、底部「删除所选」按钮与二次确认弹窗）；Android 11+ 通过 `MediaStore.createDeleteRequest` 弹出系统删除确认后执行，Android 10 及以下与旧版目录文件直接删除并触发 `MediaScanner`；删除后自动刷新列表并提示删除数量 / 失败 / 已取消；领域层新增 `LibrarySelection` 与 `LibraryDeleteResult`，单测新增 `LibrarySelectionTest` 5 项。
- 「我的录屏」重命名：录屏卡片新增「重命名」操作，弹窗内编辑名称（自动补全 `.mp4`、去除重复扩展名、校验空名称 / 超长 / 非法字符，与现有录屏重名时自动追加序号）；Android 10+ 通过 MediaStore 更新 `DISPLAY_NAME`，Android 9 及以下直接重命名文件并触发 `MediaScanner`，完成后刷新列表并提示结果；录屏库查询不再依赖 `录屏_` 前缀，改为按 `Movies/ScreenRecorder` 专用目录识别，重命名后仍可见；领域层新增 `RecordingRename` 与 `LibraryRenameResult`，单测新增 `RecordingRenameTest` 6 项。

### Changed

- 前置摄像头画中画（小窗叠加）本轮仍不实现，但在 README / TODO 写明可行方案与限制：需 `CAMERA` 权限与 `FOREGROUND_SERVICE_CAMERA`，Camera2 取帧 + MediaProjection 屏幕纹理经 OpenGL ES 合成到 MediaCodec 输入 Surface，相机失败回退无小窗；因改动编码输入链路、稳定性风险高且无法在纯代码 / 无真机条件下验证，不牺牲现有录制稳定性。
- 通知栏声音控制说明对齐实现：两路同开时通知只提供单个声音静音按钮（系统音优先），分别切换两路需在浮窗 / 首页操作；README / TODO / 验收清单同步更新。
- 单元测试增至 25 个测试类共 238 项（新增 `RecordingSessionCodecTest` 5 项、`ProjectionLifecyclePolicyTest` 5 项，`MicMutePolicyTest` 补充 1 项），`:app:testDebugUnitTest`、`:app:assembleDebug` 与 `:app:ktlintCheck` 通过。

### Fixed

- 文件大小四舍五入到 `1024.0 KB` / `1024.0 MB` 时未进位（如 1 MB 差 1 字节显示为 `1024.0 KB`）；现在自动升一级显示为 `1.0 MB`。
- 录屏库读取 / 删除 / 重命名被新的刷新取消时，`runCatching` 会把协程取消当成普通异常，可能把过期错误写回列表或误触发失败回调；现在通过 `runLibraryTask` 重新抛出 `CancellationException`（新增 `LibraryTaskTest` 4 项）。
- 音频初始化中途失败（编码器配置 / 启动录音抛异常）会泄漏已创建的 AudioRecord / MediaCodec 并长期占用麦克风；现在统一捕获异常并释放已创建资源后降级为无声录制。
- Android 9 及以下「我的录屏」扫描目录时单个文件生成 FileProvider Uri 失败会拖垮整个列表；现在逐文件容错并跳过异常项。
- 无进行中录制时收到重复停止指令（如系统重新投递 Intent）会误报「录制过短 / 保存失败」；现在直接清理进行中状态并结束服务，不弹错误提示。
- 外部入口（桌面快捷方式 / 小组件 / 快捷设置磁贴）在录制中或倒计时中触发「开始录屏」时会误操作主按钮，导致停止正在进行的录制或无效点击；现在仅在空闲且无倒计时时自动开始（新增 `ScreenRecorderControllerTest` 8 项）。
- 权限永久拒绝状态未持久化：应用重启后会把已永久拒绝的权限误判为首次申请，点击授权按钮没有任何反应；现在把已申请权限记录持久化到 SharedPreferences，并抽出 `PermissionRequestMemo` 判定逻辑（8 项单测）。

## [0.0.1] - 2026-12-29

### 变更

- 套件统一发布：版本号统一为 `0.0.1`（`VERSION_NAME=0.0.1`，`VERSION_CODE=1`），与 ZenKit 其余 App 对齐。
- 包名 / `applicationId` 未改动，功能与代码逻辑无变更。

## 0.2.0 — ColorOS 风格前端升级与我的录屏

### Added

- 视觉与动效底座（ColorOS 风格第二批升级）：独立 `RecorderPalette` tonal 调色板（浅色暖灰底 `#EEF1F6` + 纯白卡片、深色近黑底 `#0E1014` + 深灰卡片，补齐 surfaceAlt / surfaceHigh / accentSoft / dangerSoft / hairline / pageGlow 层次并映射到 Material 3 色板）；`RecorderMotion` 动效令牌（快捷 160 / 中速 260 / 慢速 380 / 强调 520ms、标准与强调贝塞尔、按压回弹与弹入弹簧、55ms 错峰步长）；通用组件 `StaggerReveal` 错峰入场、`ShimmerBox` 扫光加载占位、`EmptyState` 双层圆环空态、`RoundIconButton`、`CircleActionButton` 加载态与基于 View 系统常量的 `RecorderHaptics`；补充返回 / 箭头 / 播放 / 录屏库 / 警示 / 刷新 6 个 Canvas 图标；冷启动窗口底色对齐新背景。
- 录屏库领域模型 `RecordingLibrary.kt`：`LibraryRecording` 元数据、`RecordingSection` 分组、`RecordingLibrary` 数据源接口、`RecordingLibraryGrouper` 按自然日分组（今天 / 昨天 / M月d日 / yyyy年M月d日）并按保存时间倒序；`RecordingNaming` 抽出 `FILE_PREFIX` 常量；单测新增 `RecordingLibraryTest` 8 项。
- 录屏库数据源 `MediaStoreRecordingLibrary`：Android 10+ 按 `Movies/ScreenRecorder/` 目录与 `录屏_` 前缀查询 MediaStore（文件名 / 大小 / 时长 / 拍摄时间 / 宽高，ID 即内容 Uri）；Android 9 及以下列出公共目录并经 FileProvider 生成 Uri；查询异常返回 `LibraryLoadError.QUERY_FAILED`；接入 `AppContainer`。
- 首页与「我的录屏」视觉升级：首页各区块（标题、主视觉卡片、已保存卡片、录屏入口、参数、授权引导）按 55ms 步长错峰入场；录制中主视觉卡片底色渐进染成强调色，状态胶囊 / 提示 / 计时与描边统一走动效令牌，保存阶段主按钮显示加载圈；新增「我的录屏」入口卡片与页面（顶部返回 / 刷新与录屏计数、扫光骨架屏加载态、双层圆环空态与「开始录屏」、错误重试、按自然日分组的录屏卡片带缩略图 / 时长角标 / 大小与分辨率、播放与分享胶囊按钮、页面淡入横移缩放过渡、系统返回键回首页）；Android 10+ 用 `ContentResolver.loadThumbnail` 与 12 MB 内存缓存生成缩略图，Android 9 及以下显示占位图标；`RecorderViewModel` 暴露录屏库状态并在进入页面与保存新录屏后刷新；`RecordingSharer` 新增按 Uri 分享与系统播放器播放。

### Changed

- 启动图标接入 `zenkit-app-icons-v2` 的 `screenrecorder` 正式资产（朱砂橙 #D95534，显示器边框 + 录制圆点 + 底座）：432×432 自适应前景 / 背景 PNG、五档密度 `ic_launcher.png` / `ic_launcher_round.png` 兜底与 `mipmap-anydpi-v26` 配置，移除原矢量前景与背景色；图标包未提供 monochrome 层，未接入 API 33+ 主题图标。

### Fixed

- 音频降级无声时无任何提示：`AndroidScreenRecorder` 记录音轨采集结果 `AudioCaptureOutcome`（未请求 / 正常 / 启动失败 / 录制中途中断），`ScreenRecordingService` 在保存成功后经 `audioWarningFor()` 映射为 `RecordingWarning.AUDIO_FAILED` 并写入 `SavedRecording.warning`，已保存卡片新增警示条「本次未能采集到声音，已保存为无声视频」；新增 `RecordingWarningTest` 6 项。

## 0.1.0 — MVP 全中文录屏机

### Added

- Android 原生单模块工程骨架：Kotlin 2.4.21 + Jetpack Compose + Material 3，AGP 9.4.1（内置 Kotlin）/ Gradle 9.8.2，包名 `com.zenkit.screenrecorder`，`minSdk 26` / `targetSdk 36` / `compileSdk 37`；接入共享库 `zenkit-common`；不声明 `INTERNET` 权限。
- 纯 Kotlin 领域层 `domain/recording`：`RecordingPresets`（分辨率 原始 / 1080P / 720P / 480P、帧率 24 / 30 / 60、码率 4 / 8 / 16 Mbps、声音来源 系统内录 / 麦克风 / 静音；`VideoSizeCalculator` 按短边等比缩放、不放大、偶数对齐；`AudioModePolicy` 按 SDK 版本降级；`RecordingConfigResolver` 解析最终录制参数）、`RecordingSettings`（模型 + Codec + Repository 接口）、`RecordingFormatter`（时长 / 大小 / 码率 / 每分钟预估 / 中文日期）、`RecordingNaming`（`录屏_yyyyMMdd_HHmmss.mp4` 与同名去重）、`Countdown`（3 秒倒计时进度与剩余秒数）。
- 录屏引擎 `AndroidScreenRecorder`：`MediaProjection` + `VirtualDisplay` + `MediaCodec`（H.264 Surface 输入，VBR，1 秒关键帧）+ `AudioRecord`（Android 10+ `AudioPlaybackCapture` 系统内录 48kHz 立体声；或麦克风 48kHz 单声道）+ `MediaCodec` AAC-LC 128kbps + 共享 `MediaMuxer` 合流 MP4；音频失败自动降级为仅视频。
- 前台服务 `ScreenRecordingService`：`foregroundServiceType="mediaProjection|microphone"`，Android 14+ 先 `startForeground` 再 `getMediaProjection` 并注册回调；常驻通知（渠道 `screen_recording`）显示已录时长并提供「停止并保存」动作，点击通知返回应用；录制期间持有 `PARTIAL_WAKE_LOCK`（最长 6 小时）；`ScreenRecorderController`（`StateFlow`）同步服务与界面状态。
- 保存与分享：临时文件写 `cacheDir`；停止后经 `AndroidMediaStoreVideoSaver` 保存到相册 `Movies/ScreenRecorder/`（Android 10+ MediaStore `IS_PENDING` 写入并按同名追加 ` (2)` 去重；Android 9 及以下直接写公共目录 + `MediaScanner` + `FileProvider`）；不足 1 秒不保存；保存完成通知（渠道 `recording_result`）带系统分享面板入口；应用内「录屏已保存」卡片显示文件名、时长、大小、时间并提供分享。
- 中文界面：标题 + 「纯本地」标签；主视觉卡片（状态胶囊、格式标签、等宽计时、提示、圆形主操作按钮、参数摘要）；录制参数卡片（四组档位胶囊、录制中锁定、预估大小）；权限与投屏授权引导卡片（投屏授权可「知道了」关闭，麦克风 / 通知 / 存储按需展示，永久拒绝跳系统设置，从设置返回自动刷新）；已保存卡片；Snackbar 中文提示（权限缺失、已取消、已保存、分享失败、启动失败 / 保存失败 / 录制过短）。
- 视觉与动效：浅色 / 深色 tonal 色板（蓝色主色 `#3D6BFF`、录制红色 `#E5484D` / `#FF6B6F`）、大圆角卡片、页面渐变背景、Canvas 手绘图标；页面入场淡入上移、按钮按压缩放、录制中按钮脉冲光晕与胶囊呼吸圆点、计时与描边颜色过渡、已保存卡片展开收起、倒计时遮罩与数字弹跳动画、触感反馈。
- 占位图标：简洁矢量 Adaptive Icon（`drawable/ic_launcher_foreground.xml` + `mipmap-anydpi-v26/ic_launcher(.xml/_round.xml)` + 浅色 / 深色背景色）与单色通知小图标 `drawable/ic_notification.xml`；`zenkit-app-icons-v2` 暂无 `screenrecorder`，待正式图标到位后替换。
- 设置持久化：`SharedPrefsRecordingSettings`（`screen_recorder_prefs`）保存分辨率、帧率、码率、声音来源与投屏引导关闭状态。
- 单元测试：领域层 6 个测试类共 33 项，全部通过。
- 中文文档：`README.md`、`CHANGELOG.md`、`TODO.md` 与 `LICENSE`（Apache License 2.0）。

### Fixed

- 录屏 MP4 时长异常：`VirtualDisplay` 首帧时间戳为系统开机时长，此前直接写入 `MediaMuxer` 导致容器时长与 `MediaStore` 时长变成数小时；`AndroidScreenRecorder` 现为视频轨、音频轨各记首帧 PTS 为基准归零并在 `cleanup()` 重置。模拟器实测 11.8 秒录制在容器与 `MediaStore` 中均为 11.76 秒 / 11762 ms，保存卡片显示 `00:11 · 771.2 KB`。
- 修复后重新通过 33 项单元测试与 `:app:assembleDebug`，并在模拟器（Android 16 / API 36）完成「授权 → 倒计时 → 录制 → 停止保存 → 已保存卡片」与深色模式实测。
