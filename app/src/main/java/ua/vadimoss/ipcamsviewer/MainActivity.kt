package ua.vadimoss.ipcamsviewer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.ui.Modifier
import ua.vadimoss.ipcamsviewer.presentation.main.MainScreen
import ua.vadimoss.ipcamsviewer.presentation.main.MainViewModel
import ua.vadimoss.ipcamsviewer.system.FullscreenController
import ua.vadimoss.ipcamsviewer.ui.theme.IPCamsViewerTheme

class MainActivity : ComponentActivity() {
    private val fullscreenController = FullscreenController()
    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory(AppContainer.get(this))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        fullscreenController.enter(this)
        setContent {
            IPCamsViewerTheme {
                MainScreen(
                    viewModel = viewModel,
                    modifier = Modifier,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        fullscreenController.enter(this)
    }
}