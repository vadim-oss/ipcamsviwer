package ua.vadimoss.ipcamsviewer.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import ua.vadimoss.ipcamsviewer.domain.model.AppSettings
import ua.vadimoss.ipcamsviewer.domain.model.Camera
import ua.vadimoss.ipcamsviewer.domain.model.CameraLayoutMode
import ua.vadimoss.ipcamsviewer.domain.model.GridMode
import ua.vadimoss.ipcamsviewer.domain.model.StreamProviderType
import ua.vadimoss.ipcamsviewer.domain.repository.CameraRepository
import ua.vadimoss.ipcamsviewer.domain.repository.SettingsRepository

private val Context.appDataStore by preferencesDataStore(name = "ip_cams_viewer")

// Local store for cameras and app settings.
class AppPreferencesStore(
    context: Context,
) : CameraRepository, SettingsRepository {
    private val dataStore = context.applicationContext.appDataStore

    override val cameras: Flow<List<Camera>> =
        dataStore.data.map { preferences ->
            decodeCameras(preferences[CAMERAS_JSON].orEmpty())
        }

    override val settings: Flow<AppSettings> =
        dataStore.data.map { preferences ->
            AppSettings(
                gridMode = GridMode.fromCells(preferences[GRID_MODE] ?: GridMode.FOUR.cells),
                rtspOverTcp = preferences[RTSP_OVER_TCP] ?: true,
                autoStartEnabled = preferences[AUTO_START] ?: false,
                networkCachingMs = preferences[NETWORK_CACHING_MS] ?: 1_000,
            )
        }

    override suspend fun upsert(camera: Camera): Camera {
        var savedCamera = camera
        dataStore.edit { preferences ->
            val current = decodeCameras(preferences[CAMERAS_JSON].orEmpty())
            // Local id, enough for first offline version.
            val nextId = (current.maxOfOrNull { it.id } ?: 0L) + 1L
            savedCamera = if (camera.id == NEW_CAMERA_ID) camera.copy(id = nextId) else camera
            preferences[CAMERAS_JSON] = encodeCameras(
                current
                    .filterNot { it.id == savedCamera.id }
                    .plus(savedCamera)
                    .sortedBy { it.id },
            )
        }
        return savedCamera
    }

    override suspend fun delete(cameraId: Long) {
        dataStore.edit { preferences ->
            val current = decodeCameras(preferences[CAMERAS_JSON].orEmpty())
            preferences[CAMERAS_JSON] = encodeCameras(current.filterNot { it.id == cameraId })
        }
    }

    override suspend fun setGridMode(gridMode: GridMode) {
        dataStore.edit { it[GRID_MODE] = gridMode.cells }
    }

    override suspend fun setRtspOverTcp(enabled: Boolean) {
        dataStore.edit { it[RTSP_OVER_TCP] = enabled }
    }

    override suspend fun setAutoStartEnabled(enabled: Boolean) {
        dataStore.edit { it[AUTO_START] = enabled }
    }

    private fun encodeCameras(cameras: List<Camera>): String {
        // JSON keeps schema easy for future backup.
        val array = JSONArray()
        cameras.forEach { camera ->
            array.put(
                JSONObject()
                    .put("id", camera.id)
                    .put("name", camera.name)
                    .put("providerType", camera.providerType.name)
                    .put("streamUrl", camera.streamUrl)
                    .put("username", camera.username)
                    .put("passwordRef", camera.passwordRef)
                    .put("enabled", camera.enabled)
                    .put("layoutMode", camera.layoutMode.name),
            )
        }
        return array.toString()
    }

    private fun decodeCameras(json: String): List<Camera> {
        if (json.isBlank()) return emptyList()
        // Bad local JSON should not crash app start.
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(
                        Camera(
                            id = item.getLong("id"),
                            name = item.getString("name"),
                            providerType = StreamProviderType.valueOf(item.getString("providerType")),
                            streamUrl = item.getString("streamUrl"),
                            username = item.optString("username").takeIf { it.isNotBlank() },
                            passwordRef = item.optString("passwordRef").takeIf { it.isNotBlank() },
                            enabled = item.optBoolean("enabled", true),
                            layoutMode = item.optString("layoutMode")
                                .takeIf { it.isNotBlank() }
                                ?.let { runCatching { CameraLayoutMode.valueOf(it) }.getOrNull() }
                                ?: CameraLayoutMode.AUTO,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val NEW_CAMERA_ID = 0L

        val CAMERAS_JSON = stringPreferencesKey("cameras_json")
        val GRID_MODE = intPreferencesKey("grid_mode")
        val RTSP_OVER_TCP = booleanPreferencesKey("rtsp_over_tcp")
        val AUTO_START = booleanPreferencesKey("auto_start")
        val NETWORK_CACHING_MS = intPreferencesKey("network_caching_ms")
    }
}

