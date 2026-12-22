package com.localllm.desktop

import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.localllm.android.engine.McpApprovalGate
import com.localllm.android.engine.McpToolCall
import com.localllm.android.ui.glass.GCard
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.McpApprovalDetails
import com.localllm.shared.core.SharedLanguage
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class McpApprovalSnapshotTest {
    @Test fun renderApprovalContentsWithoutOpeningANativeDialog() = runBlocking {
        val gate = McpApprovalGate()
        val call = McpToolCall("save_note", """{"path":"notes.txt","overwrite":true,"text":"Remember the meeting"}""")
        val decision = async(start = CoroutineStart.UNDISPATCHED) { gate.request(call, "https://mcp.example") }
        val request = checkNotNull(gate.pending.value)
        val scene = ImageComposeScene(400, 320, density = Density(1f), coroutineContext = coroutineContext) {
            GlassTheme {
                GCard {
                    Column(Modifier.padding(24.dp)) {
                        GText(SharedI18n.getFor(SharedLanguage.KO, SharedTextKey.MCP_APPROVAL_TITLE), style = GlassTheme.type.titleMedium)
                        McpApprovalDetails(request, call.name, Modifier.padding(top = 12.dp).heightIn(max = 240.dp))
                    }
                }
            }
        }
        try {
            val png = checkNotNull(scene.render().encodeToData(EncodedImageFormat.PNG)).bytes
            val file = File("build/visual-snapshots/mcp_approval.png")
            file.parentFile.mkdirs()
            file.writeBytes(png)
            assertTrue(png.size > 2_000)
        } finally {
            scene.close()
            gate.cancel()
            decision.await()
        }
    }
}
