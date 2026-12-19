package com.example.dayseed.ui.screens

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.example.dayseed.data.BackupAndExportManager
import com.example.dayseed.data.BackupCryptoConfig
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Pure settings-display and validation support for the four-section Settings hub (D-212 / D-213).
 * No Compose types here: every function is deterministic, unit-testable JVM logic.
 */
object SettingsSupport {

    data class ReminderAvailability(
        val appPreferenceEnabled: Boolean,
        val runtimePermissionGranted: Boolean,
        val appNotificationsEnabled: Boolean,
        val reminderChannelCreated: Boolean,
        val reminderChannelEnabled: Boolean
    ) {
        val canDeliver: Boolean
            get() = appPreferenceEnabled && runtimePermissionGranted &&
                appNotificationsEnabled && reminderChannelCreated && reminderChannelEnabled
    }

    /** Keeps Dayseed's opt-in separate from each Android-controlled notification gate. */
    fun reminderAvailability(
        appPreferenceEnabled: Boolean,
        runtimePermissionGranted: Boolean,
        appNotificationsEnabled: Boolean,
        reminderChannelCreated: Boolean,
        reminderChannelEnabled: Boolean
    ): ReminderAvailability = ReminderAvailability(
        appPreferenceEnabled = appPreferenceEnabled,
        runtimePermissionGranted = runtimePermissionGranted,
        appNotificationsEnabled = appNotificationsEnabled,
        reminderChannelCreated = reminderChannelCreated,
        reminderChannelEnabled = reminderChannelEnabled
    )

    /**
     * Resolves the actual display name of an SAF document (Android 4.x+ Storage Access
     * Framework) from [ContentResolver.query] on [OpenableColumns.DISPLAY_NAME].
     *
     * Returns null when the provider does not answer, has no such column, or names the
     * document blank — providers are explicitly NOT assumed to behave identically, so every
     * caller must handle null as "name unknown" (the backup/restore flow already validates
     * file content independently of the name).
     */
    fun resolveDocumentDisplayName(contentResolver: ContentResolver, uri: Uri): String? {
        return try {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        val name = cursor.getString(index)
                        name?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            // Any provider failure means the display name is unknown, not that the document
            // is invalid; content-level validation happens separately.
            null
        }
    }

    data class QuietHoursPreset(
        val id: String,
        val label: String,
        val start: String,
        val end: String
    )

    val quietHoursPresets: List<QuietHoursPreset> = listOf(
        QuietHoursPreset("default_21_08", "21:00 – 08:00", "21:00", "08:00"),
        QuietHoursPreset("late_22_07", "22:00 – 07:00", "22:00", "07:00"),
        QuietHoursPreset("night_23_0730", "23:00 – 07:30", "23:00", "07:30"),
        QuietHoursPreset("early_20_0630", "20:00 – 06:30", "20:00", "06:30")
    )

    private val hhMm = Regex("^(\\d{1,2}):(\\d{2})$")
    private val strictHhMm = Regex("^(\\d{2}):(\\d{2})$")
    private val amPmTimeRegex = Regex("^(\\d{1,2}):(\\d{2})\\s*([aApP][mM])$")

    /** Parses a quiet-hours time; returns null when malformed or outside 00:00–23:59. */
    fun parseQuietHours(raw: String): LocalTime? {
        val match = hhMm.matchEntire(raw.trim()) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (hour !in 0..23 || minute !in 0..59) return null
        return LocalTime.of(hour, minute)
    }

    /**
     * Parses a strict two-digit 24-hour time in `HH:mm` format (`00:00`–`23:59`).
     * Rejects single-digit hours (`9:05`, `8:30`) or single-digit minutes (`09:5`) as well as out-of-range values.
     */
    fun parseStrictHhMm(raw: String): LocalTime? {
        val match = strictHhMm.matchEntire(raw.trim()) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (hour !in 0..23 || minute !in 0..59) return null
        return LocalTime.of(hour, minute)
    }

    /**
     * Parses user-entered time supporting both 24-hour (`HH:mm` / `H:mm`) and explicit 12-hour
     * `h:mm AM/PM` (`12:00 AM` -> `00:00`, `12:01 AM` -> `00:01`, `4:00 AM` -> `04:00`,
     * `12:00 PM` -> `12:00`, `4:00 PM` -> `16:00`, `11:59 PM` -> `23:59`).
     *
     * When [fallbackPeriodIsPm] is provided and the user enters a single-digit hour `1..12`
     * without a leading zero or explicit AM/PM suffix (e.g. `"4:00"` while the `PM` chip is
     * selected), applies the selected period so `"4:00"` with `PM` resolves to `16:00` (`4:00 PM`)
     * and `"12:00"` with `AM` resolves to `00:00` (`12:00 AM`).
     */
    fun parseFlexibleLocalTime(raw: String?, fallbackPeriodIsPm: Boolean? = null): LocalTime? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        val amPmMatch = amPmTimeRegex.matchEntire(trimmed)
        if (amPmMatch != null) {
            val hour12 = amPmMatch.groupValues[1].toInt()
            val minute = amPmMatch.groupValues[2].toInt()
            val isPm = amPmMatch.groupValues[3].equals("PM", ignoreCase = true)
            if (hour12 !in 1..12 || minute !in 0..59) return null
            val hour24 = when {
                isPm && hour12 == 12 -> 12
                isPm -> hour12 + 12
                hour12 == 12 -> 0
                else -> hour12
            }
            return LocalTime.of(hour24, minute)
        }

        val parsed = parseQuietHours(trimmed) ?: return null
        if (fallbackPeriodIsPm != null) {
            val hourToken = trimmed.substringBefore(":")
            if (hourToken.length == 1 && parsed.hour in 1..11 && fallbackPeriodIsPm) {
                return parsed.plusHours(12)
            }
        }
        return parsed
    }

    /** Formats a [LocalTime] as explicit 12-hour `h:mm AM/PM` (`12:00 AM`, `4:00 AM`, `12:00 PM`, `4:00 PM`). */
    fun formatTime12Hour(time: LocalTime): String {
        val hour12 = when (val h = time.hour % 12) {
            0 -> 12
            else -> h
        }
        val period = if (time.hour < 12) "AM" else "PM"
        return "%d:%02d %s".format(java.util.Locale.US, hour12, time.minute, period)
    }

    /** Formats a [LocalTime] as canonical two-digit 24-hour `HH:mm` (`00:00`..`23:59`). */
    fun formatTime24Hour(time: LocalTime): String = formatQuietHours(time)

    /**
     * Formats a time string with both 12-hour `AM/PM` and 24-hour `HH:mm` so the user never has
     * to guess whether `"04:00"` / `"4:00"` means morning or afternoon (`ODR-001`):
     * - When [is24HourPreference] is `false` (12-hour clock): `"4:00 AM (04:00)"`, `"4:00 PM (16:00)"`,
     *   `"12:00 AM (00:00)"`, `"12:00 PM (12:00)"`, `"11:59 PM (23:59)"`, `"12:01 AM (00:01)"`.
     * - When [is24HourPreference] is `true` (24-hour clock): `"04:00 (4:00 AM)"`, `"16:00 (4:00 PM)"`,
     *   `"00:00 (12:00 AM)"`, `"12:00 (12:00 PM)"`, `"23:59 (11:59 PM)"`, `"00:01 (12:01 AM)"`.
     */
    /** A plain time for display, in the person's own clock style: "9:30 AM" or "09:30". */
    fun formatPlainTime(raw: String?, is24HourPreference: Boolean = false): String {
        val parsed = parseFlexibleLocalTime(raw) ?: return raw?.trim().orEmpty()
        return if (is24HourPreference) formatTime24Hour(parsed) else formatTime12Hour(parsed)
    }

    fun formatUnambiguousTimeDisplay(raw: String?, is24HourPreference: Boolean = false): String {
        val parsed = parseFlexibleLocalTime(raw) ?: return raw?.trim().orEmpty()
        val t12 = formatTime12Hour(parsed)
        val t24 = formatTime24Hour(parsed)
        return if (is24HourPreference) "$t24 ($t12)" else "$t12 ($t24)"
    }

    /**
     * Switches a time string between AM (`00:00`..`11:59`) and PM (`12:00`..`23:59`) while
     * preserving the 12-hour clock position and minutes, returning canonical 24-hour `"HH:mm"`.
     * Example: `"04:00"` with `toPm = true` -> `"16:00"`; `"16:00"` with `toPm = false` -> `"04:00"`;
     * `"00:00"` (`12:00 AM`) with `toPm = true` -> `"12:00"` (`12:00 PM`).
     */
    fun switchTimeAmPm(raw: String?, toPm: Boolean, fallback: LocalTime = LocalTime.of(9, 0)): String {
        val parsed = parseFlexibleLocalTime(raw) ?: fallback
        val adjusted = when {
            toPm && parsed.hour < 12 -> parsed.plusHours(12)
            !toPm && parsed.hour >= 12 -> parsed.minusHours(12)
            else -> parsed
        }
        return formatQuietHours(adjusted)
    }

    /** Returns true when [raw] resolves to a PM hour (`12:00`..`23:59`). */
    fun isPmTime(raw: String?, fallback: Boolean = false): Boolean {
        val parsed = parseFlexibleLocalTime(raw) ?: return fallback
        return parsed.hour >= 12
    }

    /**
     * Parses a 24-hour or flexible time string into `(hour12, minute, isPm)` where `hour12` is `1..12`.
     */
    fun parseTwentyFourHourToTwelveHour(raw: String?): Triple<Int, Int, Boolean>? {
        val parsed = parseFlexibleLocalTime(raw) ?: return null
        val isPm = parsed.hour >= 12
        val hour12 = when (val h = parsed.hour % 12) {
            0 -> 12
            else -> h
        }
        return Triple(hour12, parsed.minute, isPm)
    }

    /**
     * Converts `(hour12, minute, isPm)` where `hour12` is `1..12` and `minute` is `0..59`
     * into a canonical 24-hour `"HH:mm"` string, or returns `null` if out of range.
     */
    fun formatTwelveHourToTwentyFourHour(hour12: Int, minute: Int, isPm: Boolean): String? {
        if (hour12 !in 1..12 || minute !in 0..59) return null
        val hour24 = when {
            isPm && hour12 == 12 -> 12
            isPm -> hour12 + 12
            hour12 == 12 -> 0
            else -> hour12
        }
        return formatQuietHours(LocalTime.of(hour24, minute))
    }

    /**
     * Returns true if [candidateRaw] falls within the quiet-hours window `[quietStartRaw, quietEndRaw)`.
     */
    fun isTimeWithinQuietHours(
        candidateRaw: String?,
        quietStartRaw: String?,
        quietEndRaw: String?
    ): Boolean {
        val candidate = parseFlexibleLocalTime(candidateRaw) ?: return false
        val startStr = quietStartRaw?.takeIf { it.isNotBlank() } ?: "22:00"
        val endStr = quietEndRaw?.takeIf { it.isNotBlank() } ?: "07:00"
        return com.example.dayseed.data.ReminderEngine.isWithinQuietHours(formatQuietHours(candidate), startStr, endStr)
    }

    /** Returns a short correction message, or null when the input is saveable. */
    fun quietHoursError(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "Enter a time, for example 21:00"
        if (parseFlexibleLocalTime(trimmed) == null) {
            return if (!hhMm.matches(trimmed) && !amPmTimeRegex.matches(trimmed)) {
                "Use 24-hour HH:mm (e.g. 21:00) or 12-hour h:mm AM/PM (e.g. 9:00 PM)"
            } else {
                "Hours run 00–23 (or 1–12 AM/PM) and minutes 00–59"
            }
        }
        return null
    }

    /** Formats a validated time as strict two-digit "HH:mm" for storage. */
    fun formatQuietHours(time: LocalTime): String =
        "%02d:%02d".format(java.util.Locale.US, time.hour, time.minute)

    /**
     * Steps a quiet-hours or reminder time string by [deltaMinutes] (e.g., -30 or +30), wrapping cleanly
     * across midnight. Falls back to [fallback] if [raw] is currently invalid.
     */
    fun stepQuietHours(raw: String, deltaMinutes: Long, fallback: LocalTime = LocalTime.of(21, 0)): String {
        val base = parseFlexibleLocalTime(raw) ?: fallback
        return formatQuietHours(base.plusMinutes(deltaMinutes))
    }

    /**
     * Unambiguous quiet-hours window showing both 12-hour AM/PM and 24-hour HH:mm.
     */
    fun quietHoursUnambiguousSummary(
        start: String?,
        end: String?,
        is24HourPreference: Boolean = false
    ): String {
        val s = start?.takeIf { it.isNotBlank() } ?: "21:00"
        val e = end?.takeIf { it.isNotBlank() } ?: "08:00"
        return "${formatUnambiguousTimeDisplay(s, is24HourPreference)} – ${formatUnambiguousTimeDisplay(e, is24HourPreference)}"
    }

    /**
     * Effective quiet-hours window shown on the hub row. Defaults mirror the delegated
     * planning default (21:00–08:00) so the row always communicates what is actually in force.
     */
    fun quietHoursSummary(start: String?, end: String?): String {
        val startText = start?.trim().takeUnless { it.isNullOrEmpty() } ?: "21:00"
        val endText = end?.trim().takeUnless { it.isNullOrEmpty() } ?: "08:00"
        return "$startText – $endText"
    }

    /** Row summary for paused/archived habits, phrased for people, not for the schema. */
    fun removedHabitsSummary(count: Int): String = when (count) {
        0 -> "None"
        1 -> "1 paused or archived"
        else -> "$count paused or archived"
    }

    fun weekStartSummary(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Monday"
        DayOfWeek.SUNDAY -> "Sunday"
        else -> day.name.lowercase().replaceFirstChar { it.uppercase() }
    }

    /**
     * Plain-language pre-backup / on-device data summary line shown at the top of the
     * unified Data & Backup sub-screen (satisfies docs/26-SCREEN-AND-DATA-CONTRACTS.md).
     */
    fun dataSummaryLine(
        activeHabits: Int,
        pausedHabits: Int,
        checkInCount: Int,
        journalEntryCount: Int
    ): String {
        val habitPart = when {
            activeHabits == 0 && pausedHabits == 0 -> "0 habits"
            pausedHabits == 0 -> "$activeHabits active ${if (activeHabits == 1) "habit" else "habits"}"
            else -> "$activeHabits active · $pausedHabits paused/archived"
        }
        val checkInPart = "$checkInCount ${if (checkInCount == 1) "check-in" else "check-ins"}"
        val journalPart = "$journalEntryCount saved ${if (journalEntryCount == 1) "reflection" else "reflections"}"
        return "$habitPart · $checkInPart · $journalPart"
    }

    /**
     * Validates optional backup password and confirmation.
     * - Empty password is valid (unencrypted portable backup).
     * - If confirmPassword is left blank (e.g. single-field quick entry or existing test), it is allowed.
     * - If confirmPassword is provided and differs from password, returns an error message.
     */
    fun backupPasswordMismatchError(password: String, confirmPassword: String): String? {
        if (password.isBlank() || confirmPassword.isBlank()) return null
        return if (password != confirmPassword) {
            "Passwords do not match yet"
        } else {
            null
        }
    }

    fun isBackupPasswordReady(password: String, confirmPassword: String): Boolean =
        backupPasswordMismatchError(password, confirmPassword) == null

    /**
     * Inspects a pasted backup payload before restoring so the user gets immediate feedback
     * on whether it is a password-protected backup, a plain Dayseed backup, or unrecognised text.
     */
    fun inspectBackupPayloadSummary(rawPayload: String): String? {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            return "Doesn't look like an Evergrove backup file yet (expected JSON starting with '{')."
        }
        return when {
            trimmed.contains("\"dayseed_encrypted_backup_v1\"") ->
                "Password-protected Evergrove backup detected. Enter its password on the previous screen before restoring."
            trimmed.contains("\"habits\"") || trimmed.contains("\"journal_entries\"") || trimmed.contains("\"schema_version\"") ->
                "Evergrove portable backup detected and ready to restore."
            else ->
                "JSON detected, but Evergrove backup fields were not found."
        }
    }

    /**
     * Pre-mutation backup metadata (date, format/schema version, per-category record counts)
     * parsed from the plain (already-decrypted) backup JSON. Returns null when the payload is
     * not parseable Dayseed backup content. Password-protected backups can be resolved by
     * passing the entered password; a wrong password yields null rather than an exception.
     */
    fun inspectBackupMetadata(rawPayload: String, password: String? = null): BackupMetadata? {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val plainJson = if (trimmed.contains("\"${BackupCryptoConfig.ENVELOPE_FORMAT}\"")) {
                BackupAndExportManager.unwrapBackupPayload(trimmed, password)
            } else {
                trimmed
            }
            val root = JSONObject(plainJson)
            if (root.optString("backup_kind") != "dayseed_portable_backup") return null

            val counts = linkedMapOf<String, Int>()
            for (key in BACKUP_COUNT_CATEGORIES) {
                val arr = root.optJSONArray(key)
                if (arr != null) counts[key] = arr.length()
            }

            val exportedUtcMs = if (root.has("exported_at_utc_ms")) root.getLong("exported_at_utc_ms") else null
            val exportedReadable = exportedUtcMs?.let {
                Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime().format(
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                )
            }

            BackupMetadata(
                backupKind = root.optString("backup_kind"),
                formatVersion = root.optInt("format_version", -1),
                sourceSchemaVersion = root.optInt("source_schema_version", -1),
                exportedAtUtcMs = exportedUtcMs,
                exportedAtReadable = exportedReadable,
                isPasswordProtected = rawPayload.trim().contains("\"${BackupCryptoConfig.ENVELOPE_FORMAT}\""),
                categoryCounts = counts
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * One-line readable rendering of [inspectBackupMetadata] for the pre-restore confirmation UI.
     * Never mutates data — purely informational.
     */
    fun backupMetadataLine(metadata: BackupMetadata?): String? {
        if (metadata == null) return null
        val datePart = metadata.exportedAtReadable?.let { " • exported $it" } ?: ""
        val versionPart = "format v${metadata.formatVersion} • schema v${metadata.sourceSchemaVersion}"
        val countsPart = if (metadata.categoryCounts.isEmpty()) {
            ""
        } else {
            " • " + metadata.categoryCounts.entries.joinToString(", ") { (k, v) -> "$v $k" }
        }
        val encryptionPart = if (metadata.isPasswordProtected) " • password-protected" else ""
        return "$versionPart$datePart$countsPart$encryptionPart"
    }
    /** Categories counted by [inspectBackupMetadata]; order follows the portable-backup contract. */
    val BACKUP_COUNT_CATEGORIES: List<String> = listOf(
        "habits",
        "habit_versions",
        "habit_entries",
        "habit_day_outcomes",
        "habit_streak_runs",
        "journal_entries",
        "journal_drafts"
    )

    data class BackupMetadata(
        val backupKind: String,
        val formatVersion: Int,
        val sourceSchemaVersion: Int,
        val exportedAtUtcMs: Long?,
        /** Local-time rendering of [exportedAtUtcMs], e.g. "2026-11-04 10:00"; null when absent. */
        val exportedAtReadable: String?,
        val isPasswordProtected: Boolean,
        val categoryCounts: Map<String, Int>
    )
}
