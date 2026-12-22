package com.localllm.shared.core

import com.localllm.android.engine.GenerationChunk
import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.Conversation
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.android.model.MessageRole
import com.localllm.shared.core.crypto.AesGcmCipher
import com.localllm.shared.core.data.EncryptedConversationStore
import com.localllm.shared.core.engine.EngineChatMessage
import com.localllm.shared.core.engine.SharedLlmEngine
import com.localllm.shared.core.engine.SharedModelFileValidator
import com.localllm.shared.core.server.SharedOllamaApiServer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SharedCoreModulesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `aes gcm cipher roundtrips plaintext with reloaded key`() {
        val key1 = AesGcmCipher.generateKey()
        val key2 = AesGcmCipher.keyFromBytes(key1.encoded)
        assertEquals(key1.encoded.toList(), key2.encoded.toList())

        val secret = "안녕하세요 OffconAI 🔐 secret token"
        val enc = AesGcmCipher.encrypt(secret, key1)
        assertFalse(enc.contains("secret token"))
        assertEquals(secret, AesGcmCipher.decrypt(enc, key2))
        assertEquals(secret, AesGcmCipher.decryptEnvelope(enc, key2))
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            AesGcmCipher.decryptEnvelope(secret, key2)
        }
    }

    @Test
    fun `desktop attachments round trip in the original encrypted column`() {
        val db = File(tempFolder.root, "attachments.db")
        val key = AesGcmCipher.generateKey()
        val files = listOf("one.txt", "secret-second-file.txt").map {
            ChatAttachment("/local/$it", "text/plain", it, false)
        }
        val original = ChatMessage(
            conversationId = "chat", role = MessageRole.USER, content = "summary",
            timestamp = 100, attachment = files.first()
        )
        EncryptedConversationStore(db, key).use { store ->
            store.upsertConversation(Conversation(id = "chat"))
            store.upsertMessage(original)
            store.upsertMessage(original.copy(id = "multiple", timestamp = 101, additionalAttachments = files.drop(1)))
        }
        assertFalse(db.readBytes().toString(Charsets.ISO_8859_1).contains(files.last().fileName))
        EncryptedConversationStore(db, key).use { store ->
            val messages = store.listMessages("chat")
            assertEquals(original, messages.first())
            assertEquals(files, messages.last().attachments)
        }
    }

    @Test
    fun `encrypted sqlite conversation store persists and encrypts across reopens`() {
        val dbFile = File(tempFolder.root, "chat.db")
        val key = AesGcmCipher.generateKey()

        EncryptedConversationStore(dbFile, key).use { store ->
            val conv = Conversation(id = "c1", title = "비밀 대화", modelId = "qwen3.5")
            store.upsertConversation(conv)
            store.upsertMessage(
                ChatMessage(
                    id = "m1",
                    conversationId = "c1",
                    role = MessageRole.USER,
                    content = "Private question about budget",
                    timestamp = 100L
                )
            )
            store.upsertMessage(
                ChatMessage(
                    id = "m2",
                    conversationId = "c1",
                    role = MessageRole.ASSISTANT,
                    content = "Private answer",
                    reasoning = "Thinking secretly",
                    timestamp = 200L,
                    tps = 42.5f
                )
            )
        }

        // Raw database bytes must not contain plaintext message content.
        val rawText = dbFile.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(rawText.contains("Private question about budget"))
        assertFalse(rawText.contains("Thinking secretly"))

        EncryptedConversationStore(dbFile, key).use { reopened ->
            val convs = reopened.listConversations()
            assertEquals(1, convs.size)
            assertEquals("비밀 대화", convs.first().title)

            val msgs = reopened.listMessages("c1")
            assertEquals(2, msgs.size)
            assertEquals("Private question about budget", msgs[0].content)
            assertEquals("Thinking secretly", msgs[1].reasoning)
            assertEquals(42.5f, msgs[1].tps, 0.01f)

            reopened.renameConversation("c1", "새 제목")
            assertEquals("새 제목", reopened.listConversations().first().title)

            reopened.deleteConversation("c1")
            assertTrue(reopened.listConversations().isEmpty())
            assertTrue(reopened.listMessages("c1").isEmpty())
        }
    }

    @Test
    fun `shared i18n has non-blank translations for all keys in EN KO ZH`() {
        for (lang in SharedLanguage.entries) {
            for (key in SharedTextKey.entries) {
                val value = SharedI18n.getFor(lang, key, 10)
                assertTrue("Missing $lang:$key", value.isNotBlank())
            }
        }
    }

    @Test
    fun `gguf validator checks magic header and sha256`() {
        val valid = File(tempFolder.root, "ok.gguf")
        valid.writeBytes(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()) + ByteArray(32))
        val invalid = File(tempFolder.root, "bad.gguf")
        invalid.writeBytes(ByteArray(32) { 1 })

        assertTrue(SharedModelFileValidator.isValidGgufFile(valid))
        assertFalse(SharedModelFileValidator.isValidGgufFile(invalid))
        val hash = SharedModelFileValidator.sha256Hex(valid)
        assertEquals(64, hash.length)
        assertTrue(SharedModelFileValidator.verifySha256(valid, hash))
        assertFalse(SharedModelFileValidator.verifySha256(valid, "0".repeat(64)))
    }

    @Test
    fun `shared ollama api server enforces bearer auth and serves chat completions`() {
        val fakeModel = LlmModel(
            id = "test-model",
            name = "Test Model",
            repoId = "local/test",
            fileName = "test.gguf",
            sizeBytes = 1024L
        )
        val fakeEngine = object : SharedLlmEngine {
            override val activeModel: LlmModel = fakeModel
            override val isModelLoaded: Boolean = true
            override suspend fun loadModel(model: LlmModel, settings: GenerationSettings) = "ok"
            override suspend fun unloadModel() {}
            override fun stopGeneration() {}
            override fun generateStream(
                messages: List<EngineChatMessage>,
                settings: GenerationSettings,
                imagePaths: List<String>,
                maxTokens: Int?
            ): Flow<GenerationChunk> = flow {
                emit(GenerationChunk("Hello", false, "", "Hello", 25f, 100f, 1, false))
                emit(GenerationChunk(" local!", false, "", "Hello local!", 25f, 100f, 2, true))
            }
        }

        val server = SharedOllamaApiServer(
            engine = fakeEngine,
            listModels = { listOf(fakeModel) },
            getSettings = { GenerationSettings() },
            apiKey = "test_secret_key"
        )
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            server.start(host = "0.0.0.0", port = 0)
        }
        assertFalse(server.isRunning)
        server.start(host = "127.0.0.1", port = 0)
        try {
            val client = OkHttpClient()
            val base = "http://127.0.0.1:${server.boundPort}"

            // Unauthorized request must be rejected with 401.
            client.newCall(Request.Builder().url("$base/v1/models").build()).execute().use { resp ->
                assertEquals(401, resp.code)
            }

            // Authorized /v1/models succeeds.
            client.newCall(
                Request.Builder().url("$base/v1/models").header("Authorization", "Bearer test_secret_key").build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(resp.body!!.string().contains("test-model"))
            }

            // Authorized /v1/chat/completions succeeds.
            val reqBody = """{"model":"test-model","messages":[{"role":"user","content":"hi"}],"stream":false}"""
                .toRequestBody("application/json".toMediaType())
            client.newCall(
                Request.Builder()
                    .url("$base/v1/chat/completions")
                    .header("Authorization", "Bearer test_secret_key")
                    .post(reqBody)
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(resp.body!!.string().contains("Hello local!"))
            }
        } finally {
            server.stop()
        }
    }
}
