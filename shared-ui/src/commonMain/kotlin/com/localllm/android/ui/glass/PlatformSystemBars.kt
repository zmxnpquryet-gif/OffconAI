package com.localllm.android.ui.glass

import androidx.compose.runtime.Composable

/** Synchronizes platform window chrome (e.g., Android status/nav bar icon contrast). */
@Composable
expect fun ApplyPlatformSystemBars(dark: Boolean)
