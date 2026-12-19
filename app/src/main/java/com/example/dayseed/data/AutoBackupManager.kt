package com.example.dayseed.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Optional automatic backup into a folder the person chose (Android's folder picker).
 * It runs when the app is opened and at most once a day, keeping the newest [KEEP] files.
 * It never runs unless the person turned it on and picked a folder.
 */
object AutoBackupManager {
    const val KEY_ENABLED = "auto_backup_enabled"
    const val KEY_FOLDER = "auto_backup_folder_uri"
    const val KEY_LAST_MS = "auto_backup_last_utc_ms"
    const val KEY_LAST_STATUS = "auto_backup_last_status"
    const val INTERVAL_MS = 24L * 60 * 60 * 1000
    const val KEEP = 7
    private val FILE_PATTERN = Regex("""(?:evergrove|dayseed)-backup-\d{4}-\d{2}-\d{2}\.json""")

    fun fileNameFor(date: LocalDate): String = "evergrove-backup-$date.json"

    /** True when a backup should run now. */
    fun isDue(enabled: Boolean, folderUri: String?, lastMs: Long?, nowMs: Long): Boolean =
        enabled && !folderUri.isNullOrBlank() && (lastMs == null || nowMs - lastMs >= INTERVAL_MS || nowMs < lastMs)

    /** Names of our own backup files to delete so only the newest [keep] remain. Other files are never touched. */
    fun namesToDelete(existing: List<String>, keep: Int = KEEP): List<String> =
        // Sort by the date in the name, not the whole name, so files from both brand prefixes order correctly.
        existing.filter { FILE_PATTERN.matches(it) }.sortedByDescending { it.substringAfter("-backup-") }.drop(keep)

    /** A short, readable folder label from the picker's address. */
    fun folderLabel(folderUri: String?): String {
        if (folderUri.isNullOrBlank()) return "No folder chosen"
        val id = runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(folderUri)) }.getOrNull() ?: return "Chosen folder"
        return id.substringAfter(':', id).ifBlank { "Device storage" }
    }

    /** Runs a backup if one is due. Returns a short status, or null when nothing was due. */
    fun runIfDue(context: Context, repo: DayseedRepository): String? {
        val enabled = repo.getSettingString(KEY_ENABLED, "false") == "true"
        val folder = repo.getSettingString(KEY_FOLDER, "")
        val last = repo.getSettingString(KEY_LAST_MS, "").toLongOrNull()
        val now = repo.clock.nowUtcMs()
        if (!isDue(enabled, folder, last, now)) return null
        return backUpNow(context, repo)
    }

    /** Writes one backup file now. Returns a short status line and stores it. Never throws. */
    fun backUpNow(context: Context, repo: DayseedRepository): String {
        val folder = repo.getSettingString(KEY_FOLDER, "")
        if (folder.isBlank()) return record(repo, "No folder chosen.", false)
        return try {
            val resolver = context.contentResolver
            val tree = Uri.parse(folder)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val today = Instant.ofEpochMilli(repo.clock.nowUtcMs()).atZone(ZoneId.systemDefault()).toLocalDate()
            val name = fileNameFor(today)
            val children = listChildren(context, tree)
            children.filter { it.first == name }.forEach { runCatching { DocumentsContract.deleteDocument(resolver, it.second) } }
            val created = DocumentsContract.createDocument(resolver, parent, "application/json", name)
                ?: return record(repo, "Could not create the backup file. Choose the folder again.", false)
            val json = repo.exportPortableBackupSync(null)
            resolver.openOutputStream(created, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                ?: return record(repo, "Could not write the backup file.", false)
            val remaining = listChildren(context, tree)
            val doomed = namesToDelete(remaining.map { it.first })
            remaining.filter { it.first in doomed }.forEach { runCatching { DocumentsContract.deleteDocument(resolver, it.second) } }
            record(repo, "Backed up $today.", true)
        } catch (e: Exception) {
            record(repo, "Backup failed. Check the folder is still available.", false)
        }
    }

    private fun record(repo: DayseedRepository, status: String, success: Boolean): String {
        if (success) repo.setSettingSync(KEY_LAST_MS, "STRING", repo.clock.nowUtcMs().toString())
        repo.setSettingSync(KEY_LAST_STATUS, "STRING", status)
        return status
    }

    private fun listChildren(context: Context, tree: Uri): List<Pair<String, Uri>> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val out = mutableListOf<Pair<String, Uri>>()
        context.contentResolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                out.add(c.getString(1) to DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)))
            }
        }
        return out
    }
}
