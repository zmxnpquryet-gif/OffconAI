package com.localllm.shared.core.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.Conversation
import com.localllm.android.model.MessageRole
import com.localllm.shared.core.crypto.AesGcmCipher
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.crypto.SecretKey

/**
 * Pure-JVM encrypted SQLite conversation & message persistence built on
 * [BundledSQLiteDriver] (Room 2.7 SQLite driver) and AES-256-GCM ([AesGcmCipher]).
 * Guarantees desktop conversations survive restarts while keeping message content encrypted at rest.
 */
class EncryptedConversationStore(
    dbFile: File,
    private val key: SecretKey
) : AutoCloseable {

    private val lock = Any()
    private val connection: SQLiteConnection

    init {
        dbFile.parentFile?.mkdirs()
        connection = BundledSQLiteDriver().open(dbFile.absolutePath)
        initSchema()
    }

    private fun initSchema() = synchronized(lock) {
        exec(
            """
            CREATE TABLE IF NOT EXISTS conversations (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                model_id TEXT NOT NULL,
                system_prompt TEXT NOT NULL
            )
            """.trimIndent()
        )
        exec(
            """
            CREATE TABLE IF NOT EXISTS messages (
                id TEXT PRIMARY KEY NOT NULL,
                conversation_id TEXT NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                reasoning TEXT,
                timestamp INTEGER NOT NULL,
                tps REAL NOT NULL,
                prompt_speed REAL NOT NULL,
                context_tokens INTEGER NOT NULL,
                attachment_json TEXT,
                FOREIGN KEY(conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        runCatching { exec("ALTER TABLE messages ADD COLUMN attachment_json TEXT") }
        exec("CREATE INDEX IF NOT EXISTS idx_messages_conv ON messages(conversation_id, timestamp)")
    }

    fun upsertConversation(conversation: Conversation) = synchronized(lock) {
        connection.prepare(
            """
            INSERT INTO conversations (id, title, created_at, updated_at, model_id, system_prompt)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
                title = excluded.title,
                updated_at = excluded.updated_at,
                model_id = excluded.model_id,
                system_prompt = excluded.system_prompt
            """.trimIndent()
        ).use { stmt ->
            stmt.bindText(1, conversation.id)
            stmt.bindText(2, AesGcmCipher.encrypt(conversation.title, key))
            stmt.bindLong(3, conversation.createdAt)
            stmt.bindLong(4, conversation.updatedAt)
            stmt.bindText(5, conversation.modelId)
            stmt.bindText(6, AesGcmCipher.encrypt(conversation.systemPrompt, key))
            stmt.step()
        }
    }

    fun listConversations(): List<Conversation> = synchronized(lock) {
        val out = mutableListOf<Conversation>()
        connection.prepare(
            "SELECT id, title, created_at, updated_at, model_id, system_prompt FROM conversations ORDER BY updated_at DESC"
        ).use { stmt ->
            while (stmt.step()) {
                out += Conversation(
                    id = stmt.getText(0),
                    title = AesGcmCipher.decrypt(stmt.getText(1), key),
                    createdAt = stmt.getLong(2),
                    updatedAt = stmt.getLong(3),
                    modelId = stmt.getText(4),
                    systemPrompt = AesGcmCipher.decrypt(stmt.getText(5), key)
                )
            }
        }
        out
    }

    fun renameConversation(id: String, newTitle: String, updatedAt: Long = System.currentTimeMillis()) = synchronized(lock) {
        connection.prepare("UPDATE conversations SET title = ?, updated_at = ? WHERE id = ?").use { stmt ->
            stmt.bindText(1, AesGcmCipher.encrypt(newTitle, key))
            stmt.bindLong(2, updatedAt)
            stmt.bindText(3, id)
            stmt.step()
        }
    }

    fun deleteConversation(id: String) = synchronized(lock) {
        connection.prepare("DELETE FROM messages WHERE conversation_id = ?").use { stmt ->
            stmt.bindText(1, id)
            stmt.step()
        }
        connection.prepare("DELETE FROM conversations WHERE id = ?").use { stmt ->
            stmt.bindText(1, id)
            stmt.step()
        }
    }

    fun upsertMessage(message: ChatMessage) = synchronized(lock) {
        connection.prepare(
            """
            INSERT INTO messages (id, conversation_id, role, content, reasoning, timestamp, tps, prompt_speed, context_tokens, attachment_json)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
                content = excluded.content,
                reasoning = excluded.reasoning,
                tps = excluded.tps,
                prompt_speed = excluded.prompt_speed,
                context_tokens = excluded.context_tokens,
                attachment_json = excluded.attachment_json
            """.trimIndent()
        ).use { stmt ->
            stmt.bindText(1, message.id)
            stmt.bindText(2, message.conversationId)
            stmt.bindText(3, message.role.name)
            stmt.bindText(4, AesGcmCipher.encrypt(message.content, key))
            val reasoning = message.reasoning
            if (reasoning != null) stmt.bindText(5, AesGcmCipher.encrypt(reasoning, key)) else stmt.bindNull(5)
            stmt.bindLong(6, message.timestamp)
            stmt.bindDouble(7, message.tps.toDouble())
            stmt.bindDouble(8, message.promptSpeed.toDouble())
            stmt.bindLong(9, message.contextTokens.toLong())
            val encodedAtt = encodeAttachments(message.attachments)
            if (encodedAtt != null) stmt.bindText(10, AesGcmCipher.encrypt(encodedAtt, key)) else stmt.bindNull(10)
            stmt.step()
        }
    }

    fun listMessages(conversationId: String): List<ChatMessage> = synchronized(lock) {
        val out = mutableListOf<ChatMessage>()
        connection.prepare(
            """
            SELECT id, conversation_id, role, content, reasoning, timestamp, tps, prompt_speed, context_tokens, attachment_json
            FROM messages WHERE conversation_id = ? ORDER BY timestamp ASC
            """.trimIndent()
        ).use { stmt ->
            stmt.bindText(1, conversationId)
            while (stmt.step()) {
                val attachments = if (stmt.isNull(9)) emptyList() else runCatching {
                    decodeAttachments(AesGcmCipher.decrypt(stmt.getText(9), key))
                }.getOrDefault(emptyList())
                out += ChatMessage(
                    id = stmt.getText(0),
                    conversationId = stmt.getText(1),
                    role = runCatching { MessageRole.valueOf(stmt.getText(2)) }.getOrDefault(MessageRole.ASSISTANT),
                    content = AesGcmCipher.decrypt(stmt.getText(3), key),
                    reasoning = if (stmt.isNull(4)) null else AesGcmCipher.decrypt(stmt.getText(4), key),
                    timestamp = stmt.getLong(5),
                    tps = stmt.getDouble(6).toFloat(),
                    promptSpeed = stmt.getDouble(7).toFloat(),
                    contextTokens = stmt.getLong(8).toInt(),
                    attachment = attachments.firstOrNull(),
                    additionalAttachments = attachments.drop(1)
                )
            }
        }
        out
    }

    // Keep the original object at the root so older releases can still read the first file.
    private fun encodeAttachments(files: List<ChatAttachment>): String? {
        val root = encodeAttachment(files.firstOrNull() ?: return null)
        if (files.size > 1) {
            val extra = JSONArray()
            files.drop(1).forEach { extra.put(encodeAttachment(it)) }
            root.put("additional", extra)
        }
        return root.toString()
    }

    private fun encodeAttachment(att: ChatAttachment): JSONObject = JSONObject()
        .put("uri", att.uriString)
        .put("mime", att.mimeType)
        .put("name", att.fileName)
        .put("img", att.isImage)

    private fun decodeAttachments(raw: String): List<ChatAttachment> = buildList {
        val root = JSONObject(raw)
        add(decodeAttachment(root))
        val extra = root.optJSONArray("additional") ?: return@buildList
        for (i in 0 until extra.length()) extra.optJSONObject(i)?.let { add(decodeAttachment(it)) }
    }

    private fun decodeAttachment(obj: JSONObject): ChatAttachment {
        return ChatAttachment(
            uriString = obj.optString("uri"),
            mimeType = obj.optString("mime", "application/octet-stream"),
            fileName = obj.optString("name"),
            isImage = obj.optBoolean("img", false)
        )
    }

    fun deleteMessagesFrom(conversationId: String, fromTimestamp: Long) = synchronized(lock) {
        connection.prepare("DELETE FROM messages WHERE conversation_id = ? AND timestamp >= ?").use { stmt ->
            stmt.bindText(1, conversationId)
            stmt.bindLong(2, fromTimestamp)
            stmt.step()
        }
    }

    private fun exec(sql: String) {
        connection.prepare(sql).use { it.step() }
    }

    override fun close() = synchronized(lock) {
        connection.close()
    }
}
