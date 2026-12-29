package com.zenkit.screenrecorder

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zenkit.screenrecorder.recorder.RecorderViewModel
import com.zenkit.screenrecorder.ui.ScreenRecorderRoute
import com.zenkit.screenrecorder.ui.theme.ScreenRecorderTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                    ScreenRecorderApp()
                }
            }
        }
    }
}

@Composable
private fun ScreenRecorderApp() {
    val app = LocalContext.current.applicationContext as ScreenRecorderApplication
    val viewModel: RecorderViewModel = viewModel(
        factory = viewModelFactory {
            initializer { RecorderViewModel(app.container.settingsRepository, app.container.recordingLibrary) }
        },
    )
    ScreenRecorderRoute(viewModel = viewModel)
}
