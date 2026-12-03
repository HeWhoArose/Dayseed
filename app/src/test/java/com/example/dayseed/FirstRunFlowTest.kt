package com.example.dayseed

import android.app.Application
import android.content.Context
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ApplicationProvider
import com.example.dayseed.data.DayseedRepository
import com.example.dayseed.data.Habit
import com.example.dayseed.data.ScheduleKind
import com.example.dayseed.data.TargetPeriod
import com.example.dayseed.data.TestDayseedClock
import com.example.dayseed.data.TrackingMode
import com.example.dayseed.ui.screens.cleanDisplayName
import com.example.dayseed.ui.screens.localeWeekStartSuggestion
import com.example.dayseed.ui.theme.greetingFor
import com.example.dayseed.ui.theme.BotanicalDaypart
import com.example.dayseed.data.WeekBoundaryHelper
import java.time.DayOfWeek
import java.util.Locale
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import com.example.dayseed.ui.theme.DayseedTheme
import com.example.dayseed.ui.theme.ThemeModeOption
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * First-run flow (name, appearance, week start, reminders, tour). Robolectric semantics checks; not a device run.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FirstRunFlowTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var context: Context
    private lateinit var application: Application
    private lateinit var clock: TestDayseedClock
    private val dbNames = mutableListOf<String>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        application = context as Application
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        clock = TestDayseedClock(
            currentLocalDate = LocalDate.of(2026, 11, 14),
            currentLocalTime = LocalTime.of(9, 30),
            currentUtcMs = LocalDate.of(2026, 11, 14).atTime(9, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        )
    }

    @After
    fun tearDown() {
        dbNames.forEach { context.deleteDatabase(it) }
    }

    private fun findComposeView(v: View): androidx.compose.ui.platform.ComposeView? {
        if (v is androidx.compose.ui.platform.ComposeView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findComposeView(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun findRoot(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findRoot(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun pump(activity: ComponentActivity, recompose: Boolean) {
        if (recompose) findComposeView(activity.window.decorView)?.disposeComposition()
        repeat(2) {
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(80))
            val d = activity.resources.displayMetrics.density
            val w = (360 * d).toInt(); val h = (900 * d).toInt()
            val decor = activity.window.decorView
            decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, w, h)
        }
    }

    private fun node(activity: ComponentActivity, tag: String): SemanticsNode? {
        val root = findRoot(activity.window.decorView) ?: return null
        fun walk(n: SemanticsNode): SemanticsNode? {
            if (n.config.getOrNull(SemanticsProperties.TestTag) == tag) return n
            for (c in n.children) walk(c)?.let { return it }
            return null
        }
        return walk(root.semanticsOwner.unmergedRootSemanticsNode)
    }

    private fun click(activity: ComponentActivity, tag: String) {
        val n = node(activity, tag) ?: error("No node $tag")
        n.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
        pump(activity, recompose = false)
    }

    private fun texts(activity: ComponentActivity): List<String> {
        val root = findRoot(activity.window.decorView) ?: return emptyList()
        val out = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.let { l -> out.add(l.joinToString(" ") { it.text }) }
            n.children.forEach { walk(it) }
        }
        walk(root.semanticsOwner.unmergedRootSemanticsNode)
        return out
    }

    private fun launch(prep: (DayseedRepository) -> Unit = {}): Pair<ComponentActivity, DayseedRepository> {
        val db = "firstrun_${System.nanoTime()}.db"; dbNames.add(db); context.deleteDatabase(db)
        val repo = DayseedRepository(context, clock = clock, databaseName = db)
        prep(repo)
        val vm = DayseedViewModel(application, customRepository = repo, ioDispatcher = Dispatchers.Unconfined)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            DayseedTheme(themeMode = ThemeModeOption.LIGHT, localTime = LocalTime.of(9, 30), reducedMotion = true) {
                DayseedApp(viewModel = vm, liveLocalTime = LocalTime.of(9, 30), showFirstRunFlow = true)
            }
        }
        pump(activity, recompose = false)
        return activity to repo
    }

    @Test
    fun helpers_cleanNameLimitWeekStartAndGreeting() {
        assertEquals("Sam Lee", cleanDisplayName("  Sam   Lee "))
        assertEquals("", cleanDisplayName("   "))
        assertEquals(30, cleanDisplayName("x".repeat(80)).length)
        assertEquals(DayOfWeek.SATURDAY, WeekBoundaryHelper.parseSetting("saturday"))
        assertEquals(DayOfWeek.SUNDAY, WeekBoundaryHelper.parseSetting("7"))
        assertEquals(DayOfWeek.MONDAY, WeekBoundaryHelper.parseSetting("nonsense"))
        assertEquals(DayOfWeek.SUNDAY, localeWeekStartSuggestion(Locale.US))
        assertEquals(DayOfWeek.MONDAY, localeWeekStartSuggestion(Locale.UK))
        assertEquals("Good morning", greetingFor(BotanicalDaypart.MORNING))
        assertEquals("Good morning, Sam", greetingFor(BotanicalDaypart.MORNING, "Sam"))
        assertEquals("Good evening", greetingFor(BotanicalDaypart.NIGHT, "", java.time.LocalTime.of(19, 30)))
        assertEquals("Good night", greetingFor(BotanicalDaypart.NIGHT, "", java.time.LocalTime.of(20, 0)))
        val d1 = java.time.LocalDate.of(2026, 11, 14); val d2 = d1.plusDays(1)
        val b = com.example.dayseed.data.ProgressBand.HALFWAY
        assertTrue(setOf(b.quoteForDate(d1), b.quoteForDate(d2)) == setOf(b.encouragementQuote, b.motivationQuote))
        assertEquals(b.quoteForDate(d1), b.quoteForDate(d1))
        val am = com.example.dayseed.data.AutoBackupManager
        val day = 24L * 3600 * 1000
        assertTrue(am.isDue(true, "content://x", null, 1000))
        assertFalse(am.isDue(true, "content://x", 1000, 1000 + day - 1))
        assertTrue(am.isDue(true, "content://x", 1000, 1000 + day))
        assertFalse(am.isDue(false, "content://x", null, 1000))
        assertFalse(am.isDue(true, "", null, 1000))
        val names = (1..10).map { "dayseed-backup-2026-11-%02d.json".format(it) } + "holiday-photo.jpg"
        assertEquals(listOf("dayseed-backup-2026-11-03.json", "dayseed-backup-2026-11-02.json", "dayseed-backup-2026-11-01.json"), am.namesToDelete(names))
        assertEquals("Good morning", greetingFor(BotanicalDaypart.MORNING, "  "))
    }

    @Test
    fun fullFlow_savesNameThemeWeekStartAndFinishesIntoToday() {
        val (activity, repo) = launch()
        assertNotNull("The flow shows on a fresh install", node(activity, "first_run_flow"))
        val setText = node(activity, "first_run_name_input")!!.config.getOrNull(SemanticsActions.SetText)!!.action!!
        setText.invoke(AnnotatedString("  Sam   Lee "))
        pump(activity, false)
        click(activity, "first_run_next_btn")                       // -> appearance
        click(activity, "first_run_theme_dark")
        assertEquals("DARK", repo.getSettingString("theme_mode", ""))
        click(activity, "first_run_next_btn")                       // -> week start
        click(activity, "first_run_week_saturday")
        click(activity, "first_run_next_btn")                       // -> reminders
        assertNotNull(node(activity, "first_run_back_btn"))
        click(activity, "first_run_next_btn")                       // -> safety copy
        assertNotNull(node(activity, "auto_backup_controls"))
        assertEquals("Off until a folder is chosen", "false", repo.getSettingString("auto_backup_enabled", "false"))
        click(activity, "first_run_next_btn")                       // -> tour 1
        click(activity, "first_run_next_btn")                       // -> tour 2
        click(activity, "first_run_next_btn")                       // -> tour 3
        assertNotNull("Last step offers planting the first habit", node(activity, "first_run_finish_btn"))
        click(activity, "first_run_finish_btn")
        assertEquals("Sam Lee", repo.getSettingString("display_name", ""))
        assertEquals("SATURDAY", repo.getSettingString("week_start", ""))
        assertEquals("true", repo.getSettingString("first_run_flow_done", ""))
        assertEquals("true", repo.getSettingString("onboarding_completed", ""))
        assertNull("The flow is gone afterwards", node(activity, "first_run_flow"))
    }

    @Test
    fun todayGreetsBySavedName() {
        val (activity, _) = launch { r ->
            r.setSettingSync("display_name", "STRING", "Sam Lee")
            r.setSettingSync("first_run_flow_done", "BOOL", "true")
        }
        pump(activity, recompose = true)
        assertTrue("Greeting: ${texts(activity)}", texts(activity).any { it == "Good morning, Sam Lee" })
    }

    @Test
    fun skip_savesNothingPersonalButEndsTheFlow() {
        val (activity, repo) = launch()
        click(activity, "first_run_skip_btn")
        assertEquals("", repo.getSettingString("display_name", ""))
        assertEquals("true", repo.getSettingString("first_run_flow_done", ""))
        assertNull(node(activity, "first_run_flow"))
        assertTrue("Today greeting has no name", texts(activity).none { it.contains(",") && it.startsWith("Good") })
    }

    @Test
    fun existingUserWithHabitsNeverSeesTheFlow() {
        val db = "firstrun_existing_${System.nanoTime()}.db"; dbNames.add(db); context.deleteDatabase(db)
        val repo = DayseedRepository(context, clock = clock, databaseName = db)
        repo.saveHabitSync(
            Habit(habitId = "h1", name = "Read", description = "", trackingMode = TrackingMode.QUANTITY, unitCode = "pages",
                targetPeriod = TargetPeriod.DAY, targetValue = 10, scheduleKind = ScheduleKind.DAILY, colorHex = "#2E6F40"),
            effectiveDateOverride = clock.todayLocal().minusDays(5)
        )
        val vm = DayseedViewModel(application, customRepository = repo, ioDispatcher = Dispatchers.Unconfined)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            DayseedTheme(themeMode = ThemeModeOption.LIGHT, localTime = LocalTime.of(9, 30), reducedMotion = true) {
                DayseedApp(viewModel = vm, liveLocalTime = LocalTime.of(9, 30), showFirstRunFlow = true)
            }
        }
        pump(activity, false)
        assertNull(node(activity, "first_run_flow"))
        assertFalse(repo.getSettingString("first_run_flow_done", "false") == "true")
    }
}
