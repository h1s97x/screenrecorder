# 录屏

面向 Android 的本地录屏应用。全中文界面，支持系统内录与麦克风声音，纯本地运行，不联网、无账号、无广告。

## 主要功能

- 录屏流程：点击「开始录屏」后先确认系统投屏授权，再经过 3 秒倒计时开始录制，结束时点击「停止并保存」。
- 前台服务录制：切到其他应用、回到桌面或熄屏都会继续录制；通知栏常驻显示已录时长，并提供「停止并保存」操作。
- 录制参数（开始前设置，录制中锁定）：
  - 分辨率：原始 / 1080P / 720P / 480P，按屏幕短边等比缩放，不放大。
  - 帧率：24 / 30 / 60 帧，默认 30。
  - 码率：省空间 4 Mbps / 标准 8 Mbps / 高清 16 Mbps，默认标准。
  - 声音来源：系统内录 / 麦克风 / 静音，默认系统内录；同时显示预计每分钟文件大小。
- 编码：H.264 视频 + AAC 音频，封装为 MP4。
- 保存与分享：保存到相册 `Movies/ScreenRecorder/`，文件名为 `录屏_yyyyMMdd_HHmmss.mp4`，同名自动追加序号；保存完成后可调用系统分享。
- 结果与错误提示：保存后显示文件名、时长、大小与时间；启动失败、保存失败、录制不足 1 秒均有中文提示。
- 界面深浅色跟随系统。

## 系统要求

- Android 8.0（API 26）及以上，targetSdk 36。
- 系统内录需要 Android 10 及以上。

## 安装与构建

需要 JDK 17 及以上与 Android SDK（compileSdk 37）。项目依赖本地共享库 zenkit-common，构建前需先将其发布到本地 Maven 仓库，或按项目配置通过 `-PzenkitCommonPath` 传入其路径。

```bash
./gradlew :app:assembleDebug -PzenkitCommonPath=<zenkit-common 路径>
```

Debug APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。

## 权限与隐私

| 权限 | 用途 |
| --- | --- |
| `RECORD_AUDIO` | 系统内录或麦克风声音采集，按需申请 |
| `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PROJECTION`、`FOREGROUND_SERVICE_MICROPHONE` | 录屏前台服务，保证切后台或熄屏继续录制 |
| `POST_NOTIFICATIONS` | Android 13 及以上显示录屏通知与保存通知，拒绝不阻塞录制 |
| `WAKE_LOCK` | 录制期间保持 CPU 唤醒 |
| `WRITE_EXTERNAL_STORAGE`（仅 Android 9 及以下） | 保存到公共相册目录；Android 10 及以上走 MediaStore 无需此权限 |

- 不声明 `INTERNET`、`ACCESS_NETWORK_STATE` 等联网权限。
- 视频只保存在本机相册，不会上传；无账号、无云同步、无广告与统计 SDK。

## 已知限制

- Android 10 以下没有系统内录，声音来源会降级为静音，对应档位在界面置灰。
- 音频轨初始化或录制失败时会自动降级为仅视频，应用内暂不单独提示。
- 不足 1 秒的录制判定为过短，不会保存。
- 仅支持 MP4（H.264 + AAC）一种输出格式。

## 许可证

本项目采用 Apache License 2.0，详见 [LICENSE](LICENSE)。
