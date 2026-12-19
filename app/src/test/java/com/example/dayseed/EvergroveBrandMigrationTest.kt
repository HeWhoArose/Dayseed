package com.example.dayseed

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.dayseed.data.AutoBackupManager
import com.example.dayseed.data.DayseedDatabaseHelper
import com.example.dayseed.data.DayseedRepository
import com.example.dayseed.data.Habit
import com.example.dayseed.data.NotificationStyle
import com.example.dayseed.data.ReminderNotifier
import com.example.dayseed.data.ScheduleKind
import com.example.dayseed.data.TargetPeriod
import com.example.dayseed.data.TestDayseedClock
import com.example.dayseed.data.TrackingMode
import com.example.dayseed.ui.components.DAYSEED_BRAND_NAME
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * Evergrove brand migration (D-252). The visible name changes; every technical identifier that stored data,
 * backups, scheduled reminders or an installed copy depend on must stay exactly as it was.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EvergroveBrandMigrationTest {
    private lateinit var context: Context
    private val dbNames = mutableListOf<String>()

    @Before
    fun setUp() { context = ApplicationProvider.getApplicationContext() }

    @After
    fun tearDown() { dbNames.forEach { context.deleteDatabase(it) } }

    private fun repo(): DayseedRepository {
        val db = "evergrove_${System.nanoTime()}.db"; dbNames.add(db); context.deleteDatabase(db)
        val clock = TestDayseedClock(
            currentLocalDate = LocalDate.of(2026, 12, 19), currentLocalTime = LocalTime.of(9, 0),
            currentUtcMs = LocalDate.of(2026, 12, 19).atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        return DayseedRepository(context, clock = clock, databaseName = db)
    }

    @Test
    fun visibleBrandIsEvergrove() {
        assertEquals("Evergrove", context.getString(R.string.app_name))
        assertEquals("Evergrove", DAYSEED_BRAND_NAME)
        val reminderLook = NotificationStyle.lookFor(com.example.dayseed.ui.theme.ThemeModeOption.LIGHT, false, LocalTime.of(10, 0))
        assertTrue(reminderLook.greeting.isNotBlank())
    }

    @Test
    fun technicalIdentifiersArePreserved() {
        assertEquals("com.aistudio.dayseed.wkqmfl", BuildConfig.APPLICATION_ID)
        assertEquals("dayseed.db", DayseedDatabaseHelper.DATABASE_NAME)
        assertEquals(4, DayseedDatabaseHelper.DATABASE_VERSION)
        // Existing notification channel and scheduled alarms must keep working after an update.
        assertEquals("dayseed_reminders_v2", ReminderNotifier.CHANNEL_ID)
    }

    @Test
    fun backupFormatIsUnchangedSoOldAndNewFilesRestoreEachOther() {
        val source = repo()
        source.saveHabitSync(
            Habit(habitId = "h1", name = "Read", description = "", trackingMode = TrackingMode.QUANTITY, unitCode = "pages",
                targetPeriod = TargetPeriod.DAY, targetValue = 10, scheduleKind = ScheduleKind.DAILY, colorHex = "#2E6F40"),
            effectiveDateOverride = LocalDate.of(2026, 12, 1)
        )
        val json = source.exportPortableBackupSync(null)
        val root = JSONObject(json)
        assertEquals("backup_kind keeps the original marker", "dayseed_portable_backup", root.getString("backup_kind"))
        assertEquals(3, root.getInt("format_version"))

        val target = repo()
        target.restorePortableBackupSync(json, "REPLACE", null)
        assertEquals(listOf("Read"), target.loadHabitsSync().map { it.name })
    }

    @Test
    fun automaticBackupFilesUseTheNewNameAndStillPruneOldOnes() {
        assertEquals("evergrove-backup-2026-12-19.json", AutoBackupManager.fileNameFor(LocalDate.of(2026, 12, 19)))
        val names = listOf(
            "dayseed-backup-2026-12-10.json", "dayseed-backup-2026-12-11.json", "dayseed-backup-2026-12-12.json",
            "dayseed-backup-2026-12-13.json", "dayseed-backup-2026-12-14.json", "dayseed-backup-2026-12-15.json",
            "evergrove-backup-2026-12-16.json", "evergrove-backup-2026-12-17.json", "evergrove-backup-2026-12-18.json",
            "holiday-photo.jpg"
        )
        // Nine of our files, keep seven: the two oldest (both old-brand) go, the photo is never touched.
        assertEquals(
            listOf("dayseed-backup-2026-12-11.json", "dayseed-backup-2026-12-10.json"),
            AutoBackupManager.namesToDelete(names)
        )
    }

    @Test
    fun noVisibleDayseedTextRemainsInTheApp() {
        // Guard: any string literal in the app code that still says "Dayseed" is either user-visible text that
        // was missed, or a stored-data matcher that must stay (only the database cleanup helper).
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.exists() }
        val literal = Regex("\"(?:[^\"\\\\\\n]|\\\\.)*\"")
        val offenders = root.walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "DayseedDatabaseHelper.kt" }
            .flatMap { f -> f.readLines().asSequence().flatMap { line -> literal.findAll(line).map { it.value } }
                .filter { Regex("(?<![A-Za-z_.])Dayseed(?![A-Za-z])").containsMatchIn(it) }.map { "${f.name}: $it" } }
            .toList()
        assertTrue("Visible 'Dayseed' text remains: $offenders", offenders.isEmpty())
        val strings = File(root.parentFile.parentFile, "main/res/values/strings.xml").readText()
        assertFalse("strings.xml still names Dayseed", strings.contains("Dayseed"))
    }
}
