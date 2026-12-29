package com.zenkit.screenrecorder

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zenkit.screenrecorder.domain.launch.AppLaunchAction
import com.zenkit.screenrecorder.recorder.RecorderViewModel
import com.zenkit.screenrecorder.ui.ScreenRecorderRoute
import com.zenkit.screenrecorder.ui.theme.ScreenRecorderTheme

class MainActivity : ComponentActivity() {

    /** 桌面快捷方式等外部入口带来的动作，由界面消费后清空。 */
    private val launchAction = mutableStateOf<AppLaunchAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            launchAction.value = AppLaunchAction.fromAction(intent?.action)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            ScreenRecorderTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    ScreenRecorderApp(
                        launchAction = launchAction.value,
                        onLaunchHandled = { launchAction.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchAction.value = AppLaunchAction.fromAction(intent.action)
    }
}

@Composable
private fun ScreenRecorderApp(
    launchAction: AppLaunchAction?,
    onLaunchHandled: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as ScreenRecorderApplication
    val viewModel: RecorderViewModel = viewModel(
        factory = viewModelFactory {
            initializer { RecorderViewModel(app.container.settingsRepository, app.container.recordingLibrary) }
        },
    )
    ScreenRecorderRoute(
        viewModel = viewModel,
        launchAction = launchAction,
        onLaunchHandled = onLaunchHandled,
    )
}
