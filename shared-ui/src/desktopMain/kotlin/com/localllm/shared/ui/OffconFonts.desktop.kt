package com.localllm.shared.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

actual object OffconFonts {
    actual val sans: FontFamily by lazy {
        FontFamily(
            Font("fonts/Pretendard-Regular.otf", weight = FontWeight.Normal),
            Font("fonts/Pretendard-Medium.otf", weight = FontWeight.Medium),
            Font("fonts/Pretendard-SemiBold.otf", weight = FontWeight.SemiBold),
            Font("fonts/Pretendard-Bold.otf", weight = FontWeight.Bold)
        )
    }

    actual val mono: FontFamily by lazy {
        FontFamily(
            Font("fonts/JetBrainsMono-Regular.ttf", weight = FontWeight.Normal),
            Font("fonts/JetBrainsMono-Medium.ttf", weight = FontWeight.Medium)
        )
    }
}
