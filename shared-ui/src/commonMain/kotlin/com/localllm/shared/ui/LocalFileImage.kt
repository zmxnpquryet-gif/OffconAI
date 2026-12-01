package com.localllm.shared.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Platform-neutral local-file image renderer (never fetches remote URLs).
 * Android delegates to Coil/local URI; Desktop decodes local files via Skia.
 */
@Composable
expect fun LocalFileImage(
    pathOrUri: String,
    contentDescription: String?,
    modifier: Modifier = Modifier
)
