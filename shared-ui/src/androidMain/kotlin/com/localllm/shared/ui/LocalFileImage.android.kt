package com.localllm.shared.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.localllm.android.ui.glass.GlassTheme
import java.io.File

@Composable
actual fun LocalFileImage(
    pathOrUri: String,
    contentDescription: String?,
    modifier: Modifier
) {
    val bitmap = remember(pathOrUri) {
        val file = File(pathOrUri.removePrefix("file://"))
        if (file.isFile) runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
        else null
    }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = contentDescription, modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier = modifier.background(GlassTheme.colors.surfaceVariant))
    }
}
