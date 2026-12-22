package com.localllm.shared.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.localllm.android.ui.glass.GlassTheme
import java.io.File

@Composable
actual fun LocalFileImage(
    pathOrUri: String,
    contentDescription: String?,
    modifier: Modifier
) {
    val bitmap = key(pathOrUri) {
        produceState<ImageBitmap?>(null) {
            value = DesktopImagePreview.load(File(pathOrUri.removePrefix("file://")))
        }.value
    }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = contentDescription, modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier = modifier.background(GlassTheme.colors.surfaceVariant))
    }
}
