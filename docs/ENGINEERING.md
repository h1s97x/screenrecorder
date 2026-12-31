# 工程化基线（ZenKit ScreenRecorder）

更新于 2027-01-01。记录本仓 CI、测试、覆盖率与静态检查的现状。

构建环境：Gradle `9.8.2`、AGP `9.4.1`、Kotlin `2.4.21`、JVM `17`。

## CI（CNB）

`.cnb.yml` 在 `main.push` 下包含 `build-and-test` 与 `sync-to-github`，在 `main.pull_request` 下包含 `pull-request-check`：

- `main.push`：`build-and-test` 运行单测、构建 debug APK、ktlint 检查、Kover XML 报告与覆盖率门槛验证；全部通过后由 `sync-to-github` 同步到 GitHub 同名仓库（`target_url` 为 `https://github.com/h1s97x/screenrecorder.git`，凭据来自密钥仓库 `secret-env`）。
- `main.pull_request`：PR 创建、重新打开或源分支推送时触发 `pull-request-check`，运行同样的单测、构建、ktlint 与覆盖率检查；不引用密钥仓库、不同步 GitHub。
- 构建环境：`ci/android.Dockerfile`（`eclipse-temurin:17-jdk-jammy` + Android cmdline-tools + `platforms;android-37.0`、`build-tools;36.0.0`、`platform-tools`），由 CNB 的 `docker.build` 构建并缓存。
- 公共库：通过 JitPack 坐标 `com.github.h1s97x:common:v0.1.0` 解析（首次需要联网），`settings.gradle.kts` 将 JitPack 仓库放在首位，避免其他镜像源抢先解析 `com.github.h1s97x` 坐标；本地如需源码联调，仍可通过 `-PzenkitCommonPath=<zenkit-common 目录>` 走 composite build。
- 命令（`build-and-test` 与 `pull-request-check` 相同）：

  ```bash
  chmod +x ./gradlew
  ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:ktlintCheck \
    :app:koverXmlReportDebug :app:koverVerifyDebug \
    --no-daemon --console=plain
  ```

- Gradle 缓存：声明 `gradle:/root/.gradle:copy-on-write` 数据卷。

## 本地基线（2027-01-01，0.0.6）

- `:app:testDebugUnitTest`：32 个测试类、306 项单元测试全部通过（0 失败 / 0 错误 / 0 跳过）。
- `:app:assembleDebug`：构建成功，产物 `app/build/outputs/apk/debug/app-debug.apk`。
- `:app:ktlintCheck`：主源码、单测源码与 Kotlin 脚本均通过，0 项告警。
- `:app:koverVerifyDebug`：通过行覆盖率不低于 7% 的门槛校验（已本地验证门槛调至 99 时任务报 `Rule 'line-coverage' violated` 并失败）。
- 本地命令：`./gradlew :app:testDebugUnitTest :app:assembleDebug :app:ktlintCheck :app:koverXmlReportDebug :app:koverVerifyDebug`（本地源码联调追加 `-PzenkitCommonPath=<zenkit-common 目录>`；未运行 `gradlew --stop`）。

## 覆盖率（Kover）

- 已接入 Kover Gradle 插件 `0.9.11`（`org.jetbrains.kotlinx.kover`，Apache-2.0）：版本写在 `gradle/libs.versions.toml`，根 `build.gradle.kts` 声明 `apply false`，`app/build.gradle.kts` 应用插件；未新增运行时依赖。
- 首次解析需要联网，之后可复用 Gradle 缓存；已验证与当前 Gradle `9.8.2` / Kotlin `2.4.21` / AGP `9.4.1` 兼容。
- 最低门槛：`app/build.gradle.kts` 中为 `debug` 变体配置 Kover `verify` 规则 `minBound(7)`（默认 `CoverageUnit.LINE`、`AggregationType.COVERED_PERCENTAGE`），即 `:app` debug 变体行覆盖率不得低于 7%；低于门槛时 `:app:koverVerifyDebug` 失败。该任务已纳入 CNB 的 `main.push` 与 `main.pull_request` 流水线。
- 生成报告：

  ```bash
  ./gradlew :app:koverHtmlReportDebug :app:koverXmlReportDebug
  ```

  报告位置：`app/build/reports/kover/htmlDebug/index.html`、`app/build/reports/kover/reportDebug.xml`（JaCoCo 兼容格式）。报告与验证任务会自动触发该构建变体的单元测试。
- 基线（2027-01-01，0.0.6，`:app` debug 变体，32 个测试类 306 项 JVM 单元测试；此前 2026-12-30 的 166 项旧基线为行 7.99% / 303 / 3790）：

  | 指标 | 已覆盖 / 总数 | 覆盖率 |
  | --- | --- | --- |
| 行（LINE） | 645 / 5638 | 11.44% |
| 指令（INSTRUCTION） | 4988 / 48827 | 10.22% |
| 分支（BRANCH） | 451 / 2928 | 15.40% |
| 方法（METHOD） | 203 / 704 | 28.84% |
| 类（CLASS） | 87 / 181 | 48.07% |

- 说明：当前只统计本地 JVM 单元测试（不含 `androidTest` / 真机插桩测试），统计范围包含 Compose UI、依赖 `Context` / `MediaStore` / `MediaProjection` 的实现与 `BuildConfig` 等。行覆盖率门槛 7% 按当前 11.44% 基线设置，留出约 4.4 个百分点波动余量，用于防止覆盖率回退；剩余未覆盖行主要集中在 Compose 界面（`ui` 0.2%、`ui/theme` 0%）、依赖 `Context` / `MediaStore` / `MediaCodec` / `MediaProjection` 的数据层实现（`data` 0.1%）与录制服务 / 通知 / 浮窗（`recorder` 9.6%，其中 `RecorderViewModel` 与控制器 / 状态类已覆盖，主要是 `ScreenRecordingService`、`ScreenRecordingNotifier`、`RecordingOverlayWindow`），以及根包的 `Application` / `MainActivity` / `AppContainer` 装配代码（0%），纯 JVM 单测无法触达；纯逻辑的 `domain` 包覆盖率为 99.2%（518 / 522 行，其中 `domain/recording` 99.2%、`domain/launch` 100%）。如需继续提升需引入 Robolectric 或仪器化测试。

## 静态检查（ktlint）

- 已接入 ktlint Gradle 插件 `15.0.1`（`org.jlleitschuh.gradle.ktlint`，使用插件默认 ktlint `1.5.0`）：版本写在 `gradle/libs.versions.toml`，根 `build.gradle.kts` 声明 `apply false`，`app/build.gradle.kts` 应用插件；未额外接入 detekt。
- 配置（根 `.editorconfig`）：采用 `ktlint_code_style = intellij_idea` 对齐现有写法；`ktlint_function_naming_ignore_when_annotated_with = Composable` 允许 Compose 组件首字母大写；关闭当前代码未遵循的规则：`argument-list-wrapping`、`class-signature`、`comment-wrapping`、`condition-wrapping`、`function-signature`、`multiline-if-else`、`statement-wrapping`、`trailing-comma-on-declaration-site`、`filename`。`filename` 因 `Permissions.kt` 内含 `RecorderPermissions`、`ScreenRecorderMotion.kt` 顶层声明命名而关闭；其余规则全部启用。
- 为通过检查只做了不改变语义的格式化修正：主源码：`ScreenRecordingNotifier.kt` 改为表达式函数体，`AppIcons.kt` 枚举项改为逐行，`MediaStoreRecordingLibrary.kt`、`RecorderViewModel.kt`、`LibraryScreen.kt`、`ScreenRecorderScreen.kt` 调整 import 排序，移除 5 个未使用 import。
- 当前基线：`./gradlew :app:ktlintCheck` **0 项告警**；`build-and-test` 与 `pull-request-check` 均已纳入。
- 后续可逐步开启上述关闭的规则并在 CI 中收紧，不建议使用 `ignoreFailures` 掩盖新告警。
