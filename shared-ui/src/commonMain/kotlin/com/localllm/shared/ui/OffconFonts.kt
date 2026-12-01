package com.localllm.shared.ui

import androidx.compose.ui.text.font.FontFamily

/**
 * Platform-provided bundled typography (Pretendard + JetBrains Mono).
 * Never loads fonts from external CDNs.
 */
expect object OffconFonts {
    val sans: FontFamily
    val mono: FontFamily
}
