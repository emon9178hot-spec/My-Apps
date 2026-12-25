package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.BackgroundPhotoState

@Composable
fun AppBackgroundContainer(
    backgroundState: BackgroundPhotoState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val photoFile = backgroundState.photoFile
    val bgColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        if (photoFile != null) {
            val imageRequest = remember(photoFile.absolutePath, backgroundState.photoVersion) {
                ImageRequest.Builder(context)
                    .data(photoFile)
                    .setParameter("v", backgroundState.photoVersion, memoryCacheKey = null)
                    .crossfade(true)
                    .build()
            }

            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backgroundState.blurDp > 0.2f) {
                Modifier.blur(backgroundState.blurDp.dp)
            } else {
                Modifier
            }

            AsyncImage(
                model = imageRequest,
                contentDescription = "অ্যাপ ব্যাকগ্রাউন্ড ছবি",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
            )

            // Smooth translucent scrim so every Bengali headline, card, and label stays crystal clear
            val baseAlpha = backgroundState.overlayOpacity
            val topAlpha = (baseAlpha + 0.06f).coerceAtMost(0.96f)
            val bottomAlpha = (baseAlpha + 0.08f).coerceAtMost(0.97f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                bgColor.copy(alpha = topAlpha),
                                bgColor.copy(alpha = baseAlpha),
                                bgColor.copy(alpha = bottomAlpha)
                            )
                        )
                    )
            )
        }

        content()
    }
}
