package ua.vadimoss.ipcamsviewer.presentation.main

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.vadimoss.ipcamsviewer.domain.model.AppSettings
import ua.vadimoss.ipcamsviewer.domain.model.Camera
import ua.vadimoss.ipcamsviewer.domain.model.CameraLayoutMode
import ua.vadimoss.ipcamsviewer.domain.model.GridMode
import ua.vadimoss.ipcamsviewer.domain.model.StreamConnectionResult
import ua.vadimoss.ipcamsviewer.domain.model.StreamState

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val fullscreenCamera = state.fullscreenCameraId?.let { id ->
        state.cameras.firstOrNull { it.id == id }
    }
    val gridLayout = remember(
        state.settings.gridMode,
        state.cameras,
        state.videoMetrics,
        state.pageIndex,
    ) {
        val spans = state.cameras.associate { camera ->
            // Manual mode wins if LibVLC hides stream size.
            val span = StreamLayoutAnalyzer.spanForOverride(camera.layoutMode)
                ?: StreamLayoutAnalyzer.analyze(state.videoMetrics[camera.id])
            camera.id to span
        }
        CameraGridLayoutCalculator.calculate(
            gridMode = state.settings.gridMode,
            cameras = state.cameras,
            spans = spans,
            pageIndex = state.pageIndex,
        )
    }

    // Fullscreen black root, enter TV style.
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Grid mode or one selected camera.
        if (fullscreenCamera != null) {
            CameraTile(
                camera = fullscreenCamera,
                settings = state.settings,
                modifier = Modifier.fillMaxSize(),
                onSingleTap = viewModel::toggleControls,
                onDoubleTap = viewModel::closeCameraFullscreen,
                onVideoMetricsChanged = viewModel::onVideoMetricsChanged,
            )
        } else {
            CameraGrid(
                gridLayout = gridLayout,
                settings = state.settings,
                onSingleTap = viewModel::toggleControls,
                onDoubleTap = { viewModel.showCameraFullscreen(it.id) },
                onVideoMetricsChanged = viewModel::onVideoMetricsChanged,
            )
        }

        // Floating controls after single tap.
        if (state.controlsVisible) {
            QuickControls(
                currentGridMode = state.settings.gridMode,
                pageIndex = gridLayout.pageIndex,
                pageCount = gridLayout.pageCount,
                onGridModeSelected = viewModel::setGridMode,
                onPreviousPage = viewModel::previousPage,
                onNextPage = { viewModel.nextPage(gridLayout.pageCount) },
                onSettingsClick = viewModel::openSettings,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(24.dp),
            )
        }

        SettingsPanel(
            visible = state.controlsVisible,
            cameras = state.cameras,
            settings = state.settings,
            onAddCamera = viewModel::openNewCameraEditor,
            onEditCamera = viewModel::openCameraEditor,
            onRtspOverTcpChanged = viewModel::setRtspOverTcp,
            onAutoStartChanged = viewModel::setAutoStart,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        state.editorCamera?.let { camera ->
            CameraEditorDialog(
                camera = camera,
                connectionResult = state.connectionResult,
                onDismiss = viewModel::closeOverlays,
                onSave = viewModel::saveCamera,
                onDelete = viewModel::deleteCamera,
                onTest = viewModel::testConnection,
            )
        }
    }
}

@Composable
private fun CameraGrid(
    gridLayout: CameraGridLayout,
    settings: AppSettings,
    onSingleTap: () -> Unit,
    onDoubleTap: (Camera) -> Unit,
    onVideoMetricsChanged: (Long, VideoMetrics) -> Unit,
) {
    // Custom layout allows 2-cell streams.
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            gridLayout.items.forEach { item ->
                Box(
                    modifier = Modifier
                        .padding(2.dp)
                        .background(Color(0xFF101010)),
                ) {
                    val camera = item.camera
                    Box(
                        modifier = Modifier
                            .fillMaxSize(),
                    ) {
                        if (camera == null) {
                            EmptyCameraSlot(onClick = onSingleTap)
                        } else {
                            CameraTile(
                                camera = camera,
                                settings = settings,
                                modifier = Modifier.fillMaxSize(),
                                onSingleTap = onSingleTap,
                                onDoubleTap = { onDoubleTap(camera) },
                                onVideoMetricsChanged = onVideoMetricsChanged,
                            )
                        }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val cellWidth = constraints.maxWidth / gridLayout.columns
        val cellHeight = constraints.maxHeight / gridLayout.rows
        val placeables = measurables.mapIndexed { index, measurable ->
            val item = gridLayout.items[index]
            measurable.measure(
                constraints.copy(
                    minWidth = cellWidth * item.columnSpan,
                    maxWidth = cellWidth * item.columnSpan,
                    minHeight = cellHeight * item.rowSpan,
                    maxHeight = cellHeight * item.rowSpan,
                ),
            )
        }

        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                val item = gridLayout.items[index]
                placeable.place(
                    x = item.startColumn * cellWidth,
                    y = item.startRow * cellHeight,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CameraTile(
    camera: Camera,
    settings: AppSettings,
    modifier: Modifier = Modifier,
    onSingleTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onVideoMetricsChanged: (Long, VideoMetrics) -> Unit,
) {
    var streamState by remember(camera.id) { mutableStateOf<StreamState>(StreamState.Connecting) }

    // Single tap show menu, double tap fullscreen.
    Box(
        modifier = modifier
            .combinedClickable(
                onClick = onSingleTap,
                onDoubleClick = onDoubleTap,
            ),
    ) {
        VlcPlayerView(
            camera = camera,
            settings = settings,
            onStateChanged = { streamState = it },
            onVideoMetricsChanged = { onVideoMetricsChanged(camera.id, it) },
            modifier = Modifier.fillMaxSize(),
        )

        CameraLabel(
            cameraName = camera.name.ifBlank { camera.streamUrl },
            streamState = streamState,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EmptyCameraSlot(
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "No camera",
            color = Color.Gray,
        )
    }
}

@Composable
private fun CameraLabel(
    cameraName: String,
    streamState: StreamState,
    modifier: Modifier = Modifier,
) {
    val status = when (streamState) {
        StreamState.Connecting -> "Connecting"
        StreamState.Playing -> "Live"
        StreamState.Reconnecting -> "Reconnecting"
        StreamState.Stopped -> "Stopped"
        is StreamState.Error -> "Error"
    }

    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.65f),
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = cameraName,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = status,
                color = if (streamState == StreamState.Playing) Color(0xFF66BB6A) else Color(0xFFFFCA28),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun QuickControls(
    currentGridMode: GridMode,
    pageIndex: Int,
    pageCount: Int,
    onGridModeSelected: (GridMode) -> Unit,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var gridMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            IconButton(onClick = { gridMenuExpanded = true }) {
                Icon(Icons.Default.ViewModule, contentDescription = "View mode", tint = Color.White)
            }
            DropdownMenu(
                expanded = gridMenuExpanded,
                onDismissRequest = { gridMenuExpanded = false },
            ) {
                GridMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = { Text("${mode.cells} cameras") },
                        onClick = {
                            gridMenuExpanded = false
                            onGridModeSelected(mode)
                        },
                        leadingIcon = {
                            if (mode == currentGridMode) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                            }
                        },
                    )
                }
            }
        }

        if (pageCount > 1) {
            TextButton(
                enabled = pageIndex > 0,
                onClick = onPreviousPage,
            ) {
                Text("Prev", color = Color.White)
            }
            Text(
                text = "${pageIndex + 1}/$pageCount",
                color = Color.White,
            )
            TextButton(
                enabled = pageIndex < pageCount - 1,
                onClick = onNextPage,
            ) {
                Text("Next", color = Color.White)
            }
        }

        IconButton(onClick = onSettingsClick) {
            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White)
        }
    }
}

@Composable
private fun SettingsPanel(
    visible: Boolean,
    cameras: List<Camera>,
    settings: AppSettings,
    onAddCamera: () -> Unit,
    onEditCamera: (Camera) -> Unit,
    onRtspOverTcpChanged: (Boolean) -> Unit,
    onAutoStartChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Settings", style = MaterialTheme.typography.titleLarge)
                Button(onClick = onAddCamera) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add camera")
                }
            }

            Spacer(Modifier.height(12.dp))
            SettingCheckbox(
                label = "RTSP over TCP",
                checked = settings.rtspOverTcp,
                onCheckedChange = onRtspOverTcpChanged,
            )
            SettingCheckbox(
                label = "Autostart after boot",
                checked = settings.autoStartEnabled,
                onCheckedChange = onAutoStartChanged,
            )

            Spacer(Modifier.height(12.dp))
            Text("Cameras", style = MaterialTheme.typography.titleMedium)
            if (cameras.isEmpty()) {
                Text("No cameras added yet", color = Color.Gray)
            } else {
                cameras.forEach { camera ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(camera.name.ifBlank { "Unnamed camera" })
                            Text(camera.streamUrl, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { onEditCamera(camera) }) {
                            Text("Edit")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingCheckbox(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label)
    }
}

@Composable
private fun CameraEditorDialog(
    camera: Camera,
    connectionResult: StreamConnectionResult,
    onDismiss: () -> Unit,
    onSave: (Camera, String?) -> Unit,
    onDelete: (Camera) -> Unit,
    onTest: (Camera, String?) -> Unit,
) {
    var name by remember(camera.id) { mutableStateOf(camera.name) }
    var streamUrl by remember(camera.id) { mutableStateOf(camera.streamUrl) }
    var username by remember(camera.id) { mutableStateOf(camera.username.orEmpty()) }
    var password by remember(camera.id) { mutableStateOf("") }
    var layoutMode by remember(camera.id) { mutableStateOf(camera.layoutMode) }
    var layoutMenuExpanded by remember { mutableStateOf(false) }

    // Draft camera, saved only after Save.
    val editedCamera = camera.copy(
        name = name.trim(),
        streamUrl = streamUrl.trim(),
        username = username.trim().takeIf { it.isNotBlank() },
        layoutMode = layoutMode,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (camera.id == 0L) "Add stream" else "Edit stream") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Camera name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    label = { Text("RTSP URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box {
                    OutlinedTextField(
                        value = layoutMode.label(),
                        onValueChange = {},
                        label = { Text("Grid layout") },
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = { layoutMenuExpanded = true },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    ) {
                        Text("Change")
                    }
                    DropdownMenu(
                        expanded = layoutMenuExpanded,
                        onDismissRequest = { layoutMenuExpanded = false },
                    ) {
                        CameraLayoutMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label()) },
                                onClick = {
                                    layoutMenuExpanded = false
                                    layoutMode = mode
                                },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Login") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                ConnectionStatus(connectionResult)
            }
        },
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    enabled = streamUrl.isNotBlank(),
                    onClick = { onTest(editedCamera, password.takeIf { it.isNotBlank() }) },
                ) {
                    Text("Test")
                }
                Button(
                    enabled = name.isNotBlank() && streamUrl.isNotBlank(),
                    onClick = { onSave(editedCamera, password.takeIf { it.isNotBlank() }) },
                ) {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (camera.id != 0L) {
                    IconButton(onClick = { onDelete(camera) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        },
    )
}

private fun CameraLayoutMode.label(): String =
    when (this) {
        CameraLayoutMode.AUTO -> "Auto"
        CameraLayoutMode.SINGLE -> "1 cell"
        CameraLayoutMode.TALL_TWO_CELLS -> "2 cells vertical"
        CameraLayoutMode.WIDE_TWO_CELLS -> "2 cells horizontal"
    }

@Composable
private fun ConnectionStatus(
    result: StreamConnectionResult,
) {
    when (result) {
        StreamConnectionResult.Idle -> Text("Test stream before saving if needed", color = Color.Gray)
        StreamConnectionResult.Testing -> Text("Testing connection...")
        StreamConnectionResult.Success -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = "Connection Successful",
                tint = Color(0xFF2E7D32),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Connection Successful", color = Color(0xFF2E7D32))
        }
        is StreamConnectionResult.Failure -> Text(result.message, color = Color(0xFFC62828))
    }
}

