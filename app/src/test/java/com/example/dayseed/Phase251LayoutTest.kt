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
 * Whole-UI polish (D-251 follow-up): compact Today card, Habits search toggle, Journal week strip, Stats tiles. Robolectric semantics checks; not a device run.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class Phase251LayoutTest {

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

    private fun pump(activity: ComponentActivity, recompose: Boolean, hDp: Int = 2400) {
        if (recompose) findComposeView(activity.window.decorView)?.disposeComposition()
        repeat(2) {
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(80))
            val d = activity.resources.displayMetrics.density
            val w = (360 * d).toInt(); val h = (hDp * d).toInt()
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

    private fun nodesWithPrefix(activity: ComponentActivity, prefix: String): Int {
        val root = findRoot(activity.window.decorView) ?: return 0
        var n = 0
        fun walk(x: SemanticsNode) {
            if (x.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true) n++
            x.children.forEach { walk(it) }
        }
        walk(root.semanticsOwner.unmergedRootSemanticsNode)
        return n
    }

    private fun launch(tab: NavTab): Triple<ComponentActivity, DayseedRepository, DayseedViewModel> {
        val db = "layout_${System.nanoTime()}.db"; dbNames.add(db); context.deleteDatabase(db)
        val repo = DayseedRepository(context, clock = clock, databaseName = db)
        repo.saveHabitSync(
            Habit(habitId = "h1", name = "Read", description = "", trackingMode = TrackingMode.QUANTITY, unitCode = "pages",
                targetPeriod = TargetPeriod.DAY, targetValue = 10, scheduleKind = ScheduleKind.DAILY, colorHex = "#2E6F40"),
            effectiveDateOverride = clock.todayLocal().minusDays(5)
        )
        val vm = DayseedViewModel(application, customRepository = repo, ioDispatcher = Dispatchers.Unconfined)
        vm.selectTab(tab)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            DayseedTheme(themeMode = ThemeModeOption.LIGHT, localTime = LocalTime.of(9, 30), reducedMotion = true) {
                DayseedApp(viewModel = vm, liveLocalTime = LocalTime.of(9, 30))
            }
        }
        pump(activity, recompose = false)
        return Triple(activity, repo, vm)
    }

    @Test
    fun today_hasOneCompactProgressCardWithFullCalendarLink() {
        val (activity, _, _) = launch(NavTab.TODAY)
        val ratio = node(activity, "today_progress_ratio_text")!!.config.getOrNull(SemanticsProperties.Text)!!.joinToString("") { it.text }
        assertEquals("0 of 1 done today", ratio)
        assertNotNull(node(activity, "today_weekly_calendar_strip_full_calendar_btn"))
        assertTrue("The old two-line card text is gone", texts(activity).none { it == "Today's progress" || it.startsWith("Ready when you are") })
    }

    @Test
    fun habits_searchOpensOnDemandAndRowsAreCompact() {
        val (activity, _, _) = launch(NavTab.HABITS)
        assertNull("Search box is hidden until asked for", node(activity, "habits_search_input"))
        assertNotNull(node(activity, "habits_open_grove_btn"))
        click(activity, "habits_search_toggle_btn")
        assertNotNull("Search opens from the header icon", node(activity, "habits_search_input"))
        assertNotNull(node(activity, "habits_directory_card_h1"))
    }

    @Test
    fun journal_opensAsOneWeekAndExpandsToTheMonth() {
        val (activity, _, _) = launch(NavTab.JOURNAL)
        assertEquals("One week of day cells on first view", 7, nodesWithPrefix(activity, "journal_date_jump_date_"))
        click(activity, "journal_calendar_month_toggle")
        assertTrue("The month view shows the whole month", nodesWithPrefix(activity, "journal_date_jump_date_") >= 28)
        click(activity, "journal_calendar_month_toggle")
        assertEquals(7, nodesWithPrefix(activity, "journal_date_jump_date_"))
    }

    @Test
    fun stats_hidesTilesThatWouldOnlySayZero() {
        val (activity, _, _) = launch(NavTab.INSIGHTS)
        click(activity, "insights_mode_stats")
        pump(activity, recompose = false, hDp = 2401); pump(activity, recompose = false, hDp = 2400); pump(activity, recompose = false, hDp = 2402)
        assertNotNull(node(activity, "overview_daily_opportunities_met"))
        assertNull("No weekly goals exist, so no 0 / 0 tile", node(activity, "overview_weekly_opportunities_met"))
        assertNull("No rest days planned, so no 0 tile", node(activity, "overview_planned_rest_count"))
    }

    @Test
    fun settings_weekStartShowsThreeChipsAndNoDuplicateSheetRow() {
        val (activity, _, _) = launch(NavTab.SETTINGS)
        assertNotNull(node(activity, "week_start_monday_chip"))
        assertNotNull(node(activity, "week_start_saturday_chip"))
        val row = node(activity, "settings_row_week_start")
        assertNotNull(row)
        assertNull("The row is a label, not a second way into a sheet", row!!.config.getOrNull(SemanticsActions.OnClick))
    }
}
