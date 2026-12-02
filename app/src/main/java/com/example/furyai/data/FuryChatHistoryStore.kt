package com.example.furyai.data

import android.content.Context
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.UUID

data class FuryChatHistoryLoadResult(
    val conversations: List<FuryChatConversation>,
    val warning: String? = null
)

@Serializable
private data class StoredChatMessage(
    val conversationId: String,
    val message: FuryChatMessage
)

/**
 * Encrypted, app-private chat history. Files live under files/furyAi/history;
 * each message is an append-only encrypted record so writes cannot overwrite
 * another message or leave a partially updated conversation file.
 */
object FuryChatHistoryStore {
    const val DIRECTORY_PATH = "furyAi/history"
    private const val FILE_SUFFIX = ".enc"
    private const val REDACTED_MESSAGE =
        "This message was omitted from history because it may contain private information."
    private val idPattern = Regex("""[0-9a-fA-F-]{36}""")
    private val longToken = Regex("""\b[A-Za-z0-9_-]{32,}\b""")
    private val json = Json { ignoreUnknownKeys = true }

    fun historySafeMessage(message: FuryChatMessage): FuryChatMessage =
        if (SavedSkillStore.isGoalSafe(message.text) && !longToken.containsMatchIn(message.text)) {
            message
        } else {
            message.copy(text = REDACTED_MESSAGE)
        }

    fun upsert(
        conversations: List<FuryChatConversation>,
        conversationId: String,
        message: FuryChatMessage
    ): List<FuryChatConversation> {
        val existing = conversations.firstOrNull { it.id == conversationId }
        val safeMessage = historySafeMessage(message)
        if (existing?.messages?.any { it.id == safeMessage.id } == true) return conversations

        val messages = existing?.messages.orEmpty() + safeMessage
        val firstUserMessage = messages.firstOrNull { it.fromUser }?.text
        val title = firstUserMessage?.take(MAX_TITLE_LENGTH) ?: "New conversation"
        val conversation = FuryChatConversation(
            id = conversationId,
            title = title,
            createdAt = existing?.createdAt ?: message.timestampEpochMillis,
            updatedAt = maxOf(existing?.updatedAt ?: 0L, message.timestampEpochMillis),
            messages = messages
        )
        return merge(conversations.filterNot { it.id == conversationId }, listOf(conversation))
    }

    fun merge(
        current: List<FuryChatConversation>,
        loaded: List<FuryChatConversation>
    ): List<FuryChatConversation> {
        return (loaded + current)
            .groupBy { it.id }
            .map { (_, versions) -> versions.maxBy { it.updatedAt } }
            .sortedByDescending { it.updatedAt }
    }

    fun load(context: Context): FuryChatHistoryLoadResult {
        val directory = historyDirectory(context)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Unable to create chat history directory")
        }
        if (!directory.isDirectory) throw IOException("Chat history path is not a directory")

        val records = mutableListOf<StoredChatMessage>()
        var unreadableFiles = 0
        val files = directory.listFiles()
            ?: throw IOException("Unable to read chat history directory")
        files.filter { it.isFile && it.name.endsWith(FILE_SUFFIX) }
            .forEach { file ->
                try {
                    val content = encryptedFile(context, file).openFileInput()
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                    val record = json.decodeFromString<StoredChatMessage>(content)
                    if (isValidId(record.conversationId)) {
                        records.add(record.copy(message = historySafeMessage(record.message)))
                    } else {
                        unreadableFiles++
                    }
                } catch (_: Exception) {
                    unreadableFiles++
                }
            }

        val conversations = records
            .groupBy { it.conversationId }
            .map { (id, entries) ->
                val messages = entries.map { it.message }
                    .distinctBy { it.id }
                    .sortedWith(compareBy<FuryChatMessage> { it.timestampEpochMillis }.thenBy { it.id })
                val title = messages.firstOrNull { it.fromUser }
                    ?.text
                    ?.take(MAX_TITLE_LENGTH)
                    ?: "New conversation"
                FuryChatConversation(
                    id = id,
                    title = title,
                    createdAt = messages.firstOrNull()?.timestampEpochMillis ?: 0L,
                    updatedAt = messages.lastOrNull()?.timestampEpochMillis ?: 0L,
                    messages = messages
                )
            }
            .sortedByDescending { it.updatedAt }

        return FuryChatHistoryLoadResult(
            conversations = conversations,
            warning = if (unreadableFiles > 0) {
                "Some saved messages could not be opened."
            } else {
                null
            }
        )
    }

    fun append(context: Context, conversationId: String, message: FuryChatMessage) {
        require(isValidId(conversationId)) { "Invalid chat history identifier" }
        val directory = historyDirectory(context)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Unable to create chat history directory")
        }
        if (!directory.isDirectory) throw IOException("Chat history path is not a directory")

        val file = File(directory, "$conversationId-${UUID.randomUUID()}$FILE_SUFFIX")
        val encrypted = encryptedFile(context, file)
        val record = StoredChatMessage(conversationId, historySafeMessage(message))
        encrypted.openFileOutput().use {
            it.write(json.encodeToString(record).toByteArray(Charsets.UTF_8))
        }
    }

    private fun historyDirectory(context: Context): File =
        File(context.applicationContext.filesDir, DIRECTORY_PATH)

    private fun encryptedFile(context: Context, file: File): EncryptedFile {
        val appContext = context.applicationContext
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedFile.Builder(
            appContext,
            file,
            masterKey,
            EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
        ).build()
    }

    private fun isValidId(id: String): Boolean =
        idPattern.matches(id) && runCatching { UUID.fromString(id) }.isSuccess

    private const val MAX_TITLE_LENGTH = 72
}
