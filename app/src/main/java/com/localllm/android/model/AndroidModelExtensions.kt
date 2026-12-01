package com.localllm.android.model

import androidx.annotation.StringRes
import com.localllm.android.R

/** Android resource id mapping for [ReasoningEffortTier]. */
val ReasoningEffortTier.labelRes: Int
    @StringRes get() = when (this) {
        ReasoningEffortTier.LOW -> R.string.gen_effort_low
        ReasoningEffortTier.MEDIUM -> R.string.gen_effort_medium
        ReasoningEffortTier.HIGH -> R.string.gen_effort_high
        ReasoningEffortTier.MAX -> R.string.gen_effort_max
    }
