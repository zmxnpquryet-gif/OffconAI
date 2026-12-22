package com.localllm.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.localllm.android.model.Conversation
import com.localllm.android.model.LlmModel
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopUiState
import com.localllm.desktop.ui.DesktopTopHeaderBar
import com.localllm.shared.core.SharedLanguage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopHeaderBarTest {
    @Test fun inspectorRemainsClickableWithLongTitlesAndBothPanesOpen() = runBlocking {
        val state = DesktopUiState(
            conversations = listOf(Conversation(id = "c1", title = "긴 대화 제목 ".repeat(16))),
            activeConversationId = "c1",
            activeModel = LlmModel(
                id = "long", name = "Long model name ".repeat(10), repoId = "sample",
                fileName = "long.gguf", sizeBytes = 1
            ),
            isModelLoaded = true, inspectorOpen = true
        )
        // Center column at the minimum window width with both side panes visible.
        val width = 1180 - 248 - 344 - 2
        for (language in SharedLanguage.entries) {
            var clicked = false
            val scene = ImageComposeScene(width, 44, density = Density(1f), coroutineContext = coroutineContext) {
                GlassTheme {
                    DesktopTopHeaderBar(
                        state, DesktopStrings.of(language), onToggleSidebar = {}, onSwitchEngine = {},
                        onSelectEndpointFormat = {}, onOpenModels = {}, onUnloadModel = {},
                        onOpenCommandPalette = {}, onToggleInspector = { clicked = true }
                    )
                }
            }
            try {
                scene.render().close()
                val target = Offset(width - 38f, 22f)
                scene.sendPointerEvent(PointerEventType.Press, target, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, target, button = PointerButton.Primary)
                scene.render().close()
                assertTrue("Inspector inaccessible in $language", clicked)
            } finally {
                scene.close()
            }
        }
    }
}
