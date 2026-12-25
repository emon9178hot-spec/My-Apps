package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val PREFS_NAME = "app_background_prefs"
private const val KEY_PHOTO_VERSION = "photo_version"
private const val KEY_OVERLAY_OPACITY = "overlay_opacity"
private const val KEY_BLUR_DP = "blur_dp"
private const val BACKGROUND_FILE_NAME = "user_background.jpg"

const val DEFAULT_OVERLAY_OPACITY = 0.78f
const val DEFAULT_BLUR_DP = 2f

data class BackgroundPhotoState(
    val photoFile: File? = null,
    val photoVersion: Long = 0L,
    val overlayOpacity: Float = DEFAULT_OVERLAY_OPACITY,
    val blurDp: Float = DEFAULT_BLUR_DP
)

class BackgroundPhotoManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val targetFile = File(appContext.filesDir, BACKGROUND_FILE_NAME)

    private val _state = MutableStateFlow(loadCurrentState())
    val state: StateFlow<BackgroundPhotoState> = _state.asStateFlow()

    private fun loadCurrentState(): BackgroundPhotoState {
        val file = if (targetFile.exists() && targetFile.length() > 0L) targetFile else null
        return BackgroundPhotoState(
            photoFile = file,
            photoVersion = prefs.getLong(KEY_PHOTO_VERSION, 0L),
            overlayOpacity = prefs.getFloat(KEY_OVERLAY_OPACITY, DEFAULT_OVERLAY_OPACITY)
                .coerceIn(0.45f, 0.94f),
            blurDp = prefs.getFloat(KEY_BLUR_DP, DEFAULT_BLUR_DP)
                .coerceIn(0f, 16f)
        )
    }

    suspend fun saveBackgroundPhoto(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val tempFile = File(appContext.filesDir, "${BACKGROUND_FILE_NAME}.tmp")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("নির্বাচিত ছবিটি পড়া যায়নি।")

            if (!tempFile.exists() || tempFile.length() <= 0L) {
                tempFile.delete()
                throw IllegalStateException("ছবির ফাইলটি খালি।")
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val newVersion = System.currentTimeMillis()
            prefs.edit().putLong(KEY_PHOTO_VERSION, newVersion).apply()
            _state.value = _state.value.copy(
                photoFile = targetFile,
                photoVersion = newVersion
            )
        }
    }

    fun updateOverlayOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.45f, 0.94f)
        prefs.edit().putFloat(KEY_OVERLAY_OPACITY, clamped).apply()
        _state.value = _state.value.copy(overlayOpacity = clamped)
    }

    fun updateBlurDp(blurDp: Float) {
        val clamped = blurDp.coerceIn(0f, 16f)
        prefs.edit().putFloat(KEY_BLUR_DP, clamped).apply()
        _state.value = _state.value.copy(blurDp = clamped)
    }

    fun clearBackgroundPhoto() {
        if (targetFile.exists()) {
            targetFile.delete()
        }
        val newVersion = System.currentTimeMillis()
        prefs.edit().putLong(KEY_PHOTO_VERSION, newVersion).apply()
        _state.value = _state.value.copy(
            photoFile = null,
            photoVersion = newVersion
        )
    }
}
