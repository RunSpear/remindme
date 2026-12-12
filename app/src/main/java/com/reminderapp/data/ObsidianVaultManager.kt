package com.reminderapp.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed class ObsidianNoteResult {
    data class Saved(val line: String) : ObsidianNoteResult()
    data object NotConnected : ObsidianNoteResult()
    data class Error(val reason: String) : ObsidianNoteResult()
}

object ObsidianVaultManager {

    const val INBOX_FILE_NAME = "Inbox.md"
    const val BOT_REMINDERS_FILE_NAME = "Bot-Reminders.md"
    const val MAX_AI_CONTEXT_CHARS = 3_000
    const val MAX_CONTEXT_FILES = 2
    private const val MAX_READ_BYTES = 64 * 1024
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    private val syncMutex = Mutex()

    private val INBOX_TIMESTAMP_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)

    private val REMINDER_DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a", Locale.getDefault())

    fun isConnected(context: Context): Boolean {
        return SettingsStore(context).obsidianTreeUri.isNotBlank()
    }

    fun resolveVaultDisplayName(context: Context, treeUriString: String): String {
        if (treeUriString.isBlank()) return ""
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return ""
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (docId != null) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val queried = runCatching {
                context.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()
            if (!queried.isNullOrBlank()) return queried
            val suffix = docId.substringAfterLast(':', docId).substringAfterLast('/')
            if (suffix.isNotBlank()) return suffix
        }
        return treeUri.lastPathSegment?.substringAfterLast(':') ?: "Obsidian Vault"
    }

    fun listVaultMarkdownFiles(context: Context): List<String> {
        val treeUriString = SettingsStore(context).obsidianTreeUri
        if (treeUriString.isBlank()) return emptyList()
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return emptyList()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val names = mutableListOf<String>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    if (name.isNullOrBlank()) continue
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    if (!name.endsWith(".md", ignoreCase = true)) continue
                    if (name.equals(BOT_REMINDERS_FILE_NAME, ignoreCase = true)) continue
                    names.add(name)
                }
            }
        }
        return names.distinct().sortedBy { it.lowercase(Locale.ROOT) }
    }

    fun formatInboxLine(
        noteText: String,
        timestampMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val stamp = Instant.ofEpochMilli(timestampMs).atZone(zoneId).format(INBOX_TIMESTAMP_FORMATTER)
        val cleanNote = noteText.trim().replace('\n', ' ')
        return "- [$stamp] $cleanNote"
    }

    suspend fun appendInboxNote(
        context: Context,
        noteText: String,
        timestampMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ObsidianNoteResult = withContext(Dispatchers.IO) {
        val settings = SettingsStore(context)
        val treeUriString = settings.obsidianTreeUri
        if (treeUriString.isBlank()) {
            return@withContext ObsidianNoteResult.NotConnected
        }

        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull()
            ?: return@withContext ObsidianNoteResult.Error("Invalid Obsidian vault URI.")

        syncMutex.withLock {
            return@withLock try {
                val targetUri = findOrCreateRootMarkdownFile(
                    context = context,
                    treeUri = treeUri,
                    exactDisplayName = INBOX_FILE_NAME
                ) ?: return@withLock ObsidianNoteResult.Error("Couldn't access or create $INBOX_FILE_NAME.")

                val existing = readTextFromUri(context, targetUri).orEmpty()
                val line = formatInboxLine(noteText, timestampMs, zoneId)
                val updatedContent = buildString {
                    if (existing.isNotEmpty()) {
                        append(existing.trimEnd('\r', '\n'))
                        append('\n')
                    }
                    append(line)
                    append('\n')
                }

                writeTextTruncate(context, targetUri, updatedContent)
                ObsidianNoteResult.Saved(line)
            } catch (e: Exception) {
                ObsidianNoteResult.Error(e.message ?: "Failed writing to $INBOX_FILE_NAME.")
            }
        }
    }

    fun renderBotRemindersMarkdown(
        reminders: List<ReminderEntity>,
        containerNamesById: Map<Long, String>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val active = reminders
            .filter { it.status != ReminderStatus.DONE }
            .sortedBy { it.triggerAtMs }
        val done = reminders
            .filter { it.status == ReminderStatus.DONE }
            .sortedByDescending { it.triggerAtMs }
            .take(15)

        val updatedStamp = Instant.ofEpochMilli(nowMs).atZone(zoneId).format(INBOX_TIMESTAMP_FORMATTER)

        return buildString {
            appendLine("# Active Reminders")
            appendLine()
            if (active.isEmpty()) {
                appendLine("_All clear — no active reminders._")
            } else {
                active.forEach { reminder ->
                    val whenText = Instant.ofEpochMilli(reminder.triggerAtMs)
                        .atZone(zoneId)
                        .format(REMINDER_DATE_FORMATTER)
                    val safeTitle = sanitizeReminderTitle(reminder.title)
                    val spaceTag = sanitizeTag(containerNamesById[reminder.containerId] ?: "Main")
                    val urgentSuffix = if (reminder.isUrgentNag) " 🔥" else ""
                    val snoozedSuffix = if (reminder.status == ReminderStatus.SNOOZED) " *(snoozed)*" else ""
                    appendLine("- [ ] $safeTitle — *$whenText* #$spaceTag$urgentSuffix$snoozedSuffix")
                }
            }

            if (done.isNotEmpty()) {
                appendLine()
                appendLine("## Recently Completed")
                appendLine()
                done.forEach { reminder ->
                    val safeTitle = sanitizeReminderTitle(reminder.title)
                    val spaceTag = sanitizeTag(containerNamesById[reminder.containerId] ?: "Main")
                    appendLine("- [x] $safeTitle #$spaceTag")
                }
            }

            appendLine()
            appendLine("---")
            appendLine("Updated: $updatedStamp")
        }
    }

    suspend fun syncBotRemindersIfEnabled(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val settings = SettingsStore(appContext)
        val treeUriString = settings.obsidianTreeUri
        if (treeUriString.isBlank() || !settings.obsidianAutoSyncReminders) {
            return@withContext
        }
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return@withContext

        syncMutex.withLock {
            runCatching {
                val db = AppDatabase.getInstance(appContext)
                val allReminders = db.reminderDao().getAllSnapshot()
                val containerNames = db.chatContainerDao().getAll().associate { it.id to it.name }
                val markdown = renderBotRemindersMarkdown(
                    reminders = allReminders,
                    containerNamesById = containerNames
                )
                val targetUri = findOrCreateRootMarkdownFile(
                    context = appContext,
                    treeUri = treeUri,
                    exactDisplayName = BOT_REMINDERS_FILE_NAME
                ) ?: return@runCatching
                writeTextTruncate(appContext, targetUri, markdown)
            }
        }
    }

    fun readSelectedContextMarkdown(
        context: Context,
        maxChars: Int = MAX_AI_CONTEXT_CHARS
    ): String? {
        val settings = SettingsStore(context)
        val treeUriString = settings.obsidianTreeUri
        val selectedNames = settings.obsidianContextFileNames
            .take(MAX_CONTEXT_FILES)
        if (treeUriString.isBlank() || selectedNames.isEmpty()) return null

        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return null
        val combined = buildString {
            for (name in selectedNames) {
                val fileUri = findChildUriByExactName(context, treeUri, name) ?: continue
                val content = readTextFromUri(context, fileUri)?.trim().orEmpty()
                if (content.isNotEmpty()) {
                    appendLine("### $name")
                    appendLine(content)
                    appendLine()
                }
            }
        }.trim()

        if (combined.isEmpty()) return null
        return if (combined.length > maxChars) {
            combined.take(maxChars - 1) + "…"
        } else {
            combined
        }
    }

    private fun findOrCreateRootMarkdownFile(
        context: Context,
        treeUri: Uri,
        exactDisplayName: String
    ): Uri? {
        findChildUriByExactName(context, treeUri, exactDisplayName)?.let { return it }

        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return null
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        return runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                rootDocUri,
                "text/markdown",
                exactDisplayName
            )
        }.getOrNull()
    }

    private fun findChildUriByExactName(
        context: Context,
        treeUri: Uri,
        exactDisplayName: String
    ): Uri? {
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return null
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )

        var caseInsensitiveFallbackId: String? = null
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) else null
                    val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                    if (docId.isNullOrBlank() || name.isNullOrBlank()) continue
                    if (name == exactDisplayName) {
                        return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    }
                    if (caseInsensitiveFallbackId == null && name.equals(exactDisplayName, ignoreCase = true)) {
                        caseInsensitiveFallbackId = docId
                    }
                }
            }
        }
        return caseInsensitiveFallbackId?.let {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, it)
        }
    }

    private fun readTextFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var totalRead = 0
                while (totalRead < MAX_READ_BYTES) {
                    val toRead = minOf(buffer.size, MAX_READ_BYTES - totalRead)
                    val n = stream.read(buffer, 0, toRead)
                    if (n == -1) break
                    out.write(buffer, 0, n)
                    totalRead += n
                }
                String(out.toByteArray(), Charsets.UTF_8)
            }
        }.getOrNull()
    }

    private fun writeTextTruncate(context: Context, uri: Uri, content: String) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
            stream.write(content.toByteArray(Charsets.UTF_8))
            stream.flush()
        } ?: error("Unable to open output stream in 'wt' mode.")
    }

    private fun sanitizeReminderTitle(rawTitle: String): String {
        return rawTitle
            .replace("\u0000", "")
            .replace('\r', ' ')
            .replace('\n', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .ifEmpty { "Reminder" }
    }

    private fun sanitizeTag(rawName: String): String {
        val cleaned = rawName.trim().replace(Regex("""\s+"""), "-").replace(Regex("""[^\w\-/]"""), "")
        return cleaned.ifEmpty { "Main" }
    }
}
