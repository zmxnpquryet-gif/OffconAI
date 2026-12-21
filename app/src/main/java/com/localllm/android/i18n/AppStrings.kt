package com.localllm.android.i18n

import android.content.res.Resources
import com.localllm.android.R
import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey

/**
 * Global Android string provider that also bridges [SharedI18n] to Android resources
 * so `:shared-core` and `:shared-ui` resolve localized strings from Android XML resources.
 */
object AppStrings {
    @Volatile
    private var res: Resources? = null

    fun attach(resources: Resources) {
        res = resources
        SharedI18n.platformResolver = { key, args ->
            val id = mapKeyToResId(key)
            if (id != 0) {
                if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
            } else {
                null
            }
        }
    }

    operator fun get(id: Int): String = res?.getString(id) ?: ""

    fun get(id: Int, vararg args: Any?): String = res?.getString(id, *args) ?: ""

    private fun mapKeyToResId(key: SharedTextKey): Int = when (key) {
        SharedTextKey.CLOSE -> R.string.close
        SharedTextKey.COPY -> R.string.copy
        SharedTextKey.COPIED -> R.string.copied
        SharedTextKey.CANCEL -> R.string.cancel
        SharedTextKey.DELETE -> R.string.delete
        SharedTextKey.SAVE -> R.string.save
        SharedTextKey.REASONING_DESC -> R.string.chat_reasoning_desc
        SharedTextKey.REASONING_PROCESSING -> R.string.chat_reasoning_processing
        SharedTextKey.REASONING_COMPLETE -> R.string.chat_reasoning_complete
        SharedTextKey.REASONING_EXPAND -> R.string.chat_reasoning_expand
        SharedTextKey.REASONING_COLLAPSE -> R.string.chat_reasoning_collapse
        SharedTextKey.ARTIFACT_TITLE -> R.string.chat_artifact_title
        SharedTextKey.ARTIFACT_LINES -> R.string.chat_artifact_lines
        SharedTextKey.ARTIFACT_EXPAND -> R.string.chat_artifact_expand
        SharedTextKey.ARTIFACT_COLLAPSE -> R.string.chat_artifact_collapse
        SharedTextKey.EFFORT_LOW -> R.string.gen_effort_low
        SharedTextKey.EFFORT_MEDIUM -> R.string.gen_effort_medium
        SharedTextKey.EFFORT_HIGH -> R.string.gen_effort_high
        SharedTextKey.EFFORT_MAX -> R.string.gen_effort_max
        SharedTextKey.EFFORT_LOW_DESC -> R.string.gen_effort_low_desc
        SharedTextKey.EFFORT_MEDIUM_DESC -> R.string.gen_effort_medium_desc
        SharedTextKey.EFFORT_HIGH_DESC -> R.string.gen_effort_high_desc
        SharedTextKey.EFFORT_MAX_DESC -> R.string.gen_effort_max_desc
        SharedTextKey.REASONING_EFFORT_TITLE -> R.string.reasoning_effort_title
        SharedTextKey.SYS_PROMPT -> R.string.sys_prompt
        SharedTextKey.SYS_DOC_HEADER -> R.string.sys_doc_header
        SharedTextKey.SYS_CTX_HEADER -> R.string.sys_ctx_header
        SharedTextKey.SYS_REASONING_LOW -> R.string.sys_reasoning_low
        SharedTextKey.SYS_REASONING_DEEP -> R.string.sys_reasoning_deep
        SharedTextKey.SYS_REASONING_MAX -> R.string.sys_reasoning_max
        SharedTextKey.SYS_THINK -> R.string.sys_think
        else -> 0
    }
}
