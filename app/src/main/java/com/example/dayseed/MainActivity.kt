package com.example.dayseed

import com.example.dayseed.ui.screens.FIRST_RUN_DONE_SETTING
import com.example.dayseed.ui.screens.FirstRunFlow
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.platform.testTag
import com.example.dayseed.ui.components.CollectedMomentsDetailSheet
import com.example.dayseed.ui.components.DaypartBackgroundLayer
import com.example.dayseed.ui.components.LivingGroveScreen
import com.example.dayseed.ui.screens.CreateEditHabitScreen
import com.example.dayseed.ui.screens.DayDetailScreen
import com.example.dayseed.ui.screens.HabitDetailScreen
import com.example.dayseed.ui.screens.HabitsScreen
import com.example.dayseed.ui.screens.HistoryScreen
import com.example.dayseed.ui.screens.InsightsScreen
import com.example.dayseed.ui.screens.JournalEditorDialog
import com.example.dayseed.ui.screens.RecordSessionSheet
import com.example.dayseed.ui.screens.SettingsScreen
import com.example.dayseed.ui.screens.TodayScreen
import com.example.dayseed.ui.theme.DayseedTheme
import com.example.dayseed.ui.theme.LocalDayseedLiveTime
import com.example.dayseed.ui.theme.ThemeModeOption
import com.example.dayseed.ui.theme.resolveDayseedArtworkBlend
import kotlinx.coroutines.delay
import java.time.LocalTime

class MainActivity : ComponentActivity() {
    private val viewModel: DayseedViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val appSettings by viewModel.appSettings.collectAsState()
            val themeMode = remember(appSettings) {
                ThemeModeOption.fromSetting(appSettings["theme_mode"]?.valueText)
            }
            val reducedMotion = remember(appSettings) {
                viewModel.isReducedMotionEnabled()
            }
            val liveLocalTime by produceState(initialValue = viewModel.repository.clock.nowLocalTime()) {
                while (true) {
                    delay(30_000L)
                    value = viewModel.repository.clock.nowLocalTime()
                }
            }
            DayseedTheme(
                themeMode = themeMode,
                localTime = liveLocalTime,
                reducedMotion = reducedMotion
            ) {
                DayseedApp(
                    viewModel = viewModel,
                    liveLocalTime = liveLocalTime,
                    showFirstRunFlow = true
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }
}

@Composable
fun DayseedApp(
    viewModel: DayseedViewModel,
    liveLocalTime: LocalTime = viewModel.repository.clock.nowLocalTime(),
    showFirstRunFlow: Boolean = false
) {
    val selectedTab by viewModel.selectedTab.collectAsState()
    val currentSecondaryRoute by viewModel.currentSecondaryRoute.collectAsState()
    val isAddHabitOpen by viewModel.isAddHabitOpen.collectAsState()
    val editingHabit by viewModel.editingHabit.collectAsState()
    val isJournalOpen by viewModel.isJournalEditorOpen.collectAsState()
    val editingJournal by viewModel.editingJournalEntry.collectAsState()
    val editingDraftId by viewModel.editingJournalDraftId.collectAsState()
    val journalEditorDate by viewModel.journalEditorDate.collectAsState()
    val journalInitialLinkedHabitId by viewModel.journalInitialLinkedHabitId.collectAsState()
    val journalInitialPromptId by viewModel.journalInitialPromptId.collectAsState()
    val lastJournalSaveError by viewModel.lastJournalSaveError.collectAsState()
    val habits by viewModel.habits.collectAsState()
    val habitEntries by viewModel.habitEntries.collectAsState()
    val habitVersions by viewModel.habitVersions.collectAsState()
    val streakRuns by viewModel.streakRuns.collectAsState()
    val growthMetrics by viewModel.growthMetrics.collectAsState()
    val drafts by viewModel.journalDrafts.collectAsState()
    val userMessage by viewModel.userMessage.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()

    val themeMode = remember(appSettings) {
        ThemeModeOption.fromSetting(appSettings["theme_mode"]?.valueText)
    }
    // Keep the notification styling in step with the saved theme (also after a restore or update).
    val styleContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(themeMode) {
        runCatching { com.example.dayseed.data.NotificationStyle.rememberTheme(styleContext, themeMode) }
    }
    // First launch: ask once for permission to show notifications (Android 13+). After that, Android's own
    // notification settings are the control (D-248).
    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { _ -> }
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                styleContext, android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            val alreadyAsked = viewModel.repository.getSettingString("notification_permission_asked", "false") == "true"
            // A brand-new install asks inside the first-run flow instead, with an explanation first.
            val firstRunPending = viewModel.repository.getSettingString(FIRST_RUN_DONE_SETTING, "false") != "true" &&
                viewModel.habits.value.isEmpty() &&
                viewModel.repository.getSettingString("onboarding_completed", "false") != "true"
            if (!granted && !alreadyAsked && !(showFirstRunFlow && firstRunPending)) {
                viewModel.repository.setSetting("notification_permission_asked", "ENUM", "true")
                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val reducedMotion = remember(appSettings) {
        viewModel.isReducedMotionEnabled()
    }
    val isSystemDark = isSystemInDarkTheme()
    val artworkBlend = remember(themeMode, isSystemDark, liveLocalTime) {
        resolveDayseedArtworkBlend(themeMode, isSystemDark, liveLocalTime)
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearUserMessage()
        }
    }

    // BackHandler for secondary routes, dialogs, and non-Today primary tabs
    val shouldInterceptBack = currentSecondaryRoute != null ||
        isJournalOpen ||
        isAddHabitOpen ||
        selectedTab != NavTab.TODAY
    if (shouldInterceptBack) {
        BackHandler {
            viewModel.navigateBack()
        }
    }

    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    val firstRunDone = appSettings[FIRST_RUN_DONE_SETTING]?.valueText.equals("true", ignoreCase = true)
    val onboardingDone = appSettings["onboarding_completed"]?.valueText.equals("true", ignoreCase = true)
    if (showFirstRunFlow && !firstRunDone && !onboardingDone && habits.isEmpty()) {
        FirstRunFlow(
            viewModel = viewModel,
            currentThemeMode = themeMode,
            onRestoreBackup = {
                viewModel.repository.setSettingSync(FIRST_RUN_DONE_SETTING, "BOOL", "true")
                viewModel.markColdLaunchSceneShown()
                viewModel.selectTab(NavTab.SETTINGS)
            },
            onFinished = { startHabit ->
                viewModel.repository.setSettingSync(FIRST_RUN_DONE_SETTING, "BOOL", "true")
                viewModel.repository.setSettingSync("onboarding_completed", "BOOL", "true")
                viewModel.markColdLaunchSceneShown()
                if (startHabit) viewModel.openCreateEditHabit(null)
            }
        )
        return
    }

    CompositionLocalProvider(LocalDayseedLiveTime provides liveLocalTime) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isImeVisible && currentSecondaryRoute == null) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        NavigationBarItem(
                            selected = selectedTab == NavTab.TODAY && currentSecondaryRoute == null,
                            onClick = {
                                viewModel.markColdLaunchSceneShown()
                                viewModel.selectTab(NavTab.TODAY)
                            },
                            icon = { Icon(Icons.Default.Spa, contentDescription = "Today") },
                            label = { NavLabel("Today") },
                            modifier = Modifier.testTag("nav_today"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )

                        NavigationBarItem(
                            selected = selectedTab == NavTab.HABITS && currentSecondaryRoute == null,
                            onClick = {
                                viewModel.markColdLaunchSceneShown()
                                viewModel.selectTab(NavTab.HABITS)
                            },
                            icon = { Icon(Icons.Default.Checklist, contentDescription = "Habits") },
                            label = { NavLabel("Habits") },
                            modifier = Modifier.testTag("nav_habits"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )

                        NavigationBarItem(
                            selected = selectedTab == NavTab.JOURNAL && currentSecondaryRoute == null,
                            onClick = {
                                viewModel.markColdLaunchSceneShown()
                                viewModel.selectTab(NavTab.JOURNAL)
                            },
                            icon = { Icon(Icons.Default.Book, contentDescription = "Journal") },
                            label = { NavLabel("Journal") },
                            modifier = Modifier.testTag("nav_journal"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )

                        NavigationBarItem(
                            selected = selectedTab == NavTab.INSIGHTS && currentSecondaryRoute == null,
                            onClick = {
                                viewModel.markColdLaunchSceneShown()
                                viewModel.selectTab(NavTab.INSIGHTS)
                            },
                            icon = { Icon(Icons.Default.Eco, contentDescription = "Insights") },
                            label = { NavLabel("Insights") },
                            modifier = Modifier.testTag("nav_insights"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )

                        NavigationBarItem(
                            selected = selectedTab == NavTab.SETTINGS && currentSecondaryRoute == null,
                            onClick = {
                                viewModel.markColdLaunchSceneShown()
                                viewModel.selectTab(NavTab.SETTINGS)
                            },
                            icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                            label = { NavLabel("Settings") },
                            modifier = Modifier.testTag("nav_settings"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
            ) {
                DaypartBackgroundLayer(
                    artworkBlend = artworkBlend,
                    reducedMotion = reducedMotion,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("shared_daypart_background_layer")
                )

                when (val route = currentSecondaryRoute) {
                is SecondaryRoute.HabitDetail -> {
                    HabitDetailScreen(
                        viewModel = viewModel,
                        habitId = route.habitId,
                        selectedLocalDate = route.selectedDate.toString(),
                        onSelectDate = { newDate ->
                            viewModel.selectDetailDate(route.habitId, newDate)
                        },
                        onOpenRecordSession = { hId, dateStr, entryId ->
                            viewModel.openRecordSession(hId, dateStr, entryId)
                        },
                        onOpenEditHabit = { hId ->
                            val targetHabit = habits.find { it.habitId == hId }
                            if (targetHabit != null) {
                                viewModel.openEditHabit(targetHabit)
                            }
                        },
                        onOpenLivingGrove = { hId ->
                            viewModel.openLivingGrove(hId)
                        },
                        onNavigateBack = { viewModel.navigateBack() }
                    )
                }

                is SecondaryRoute.CreateEditHabit -> {
                    CreateEditHabitScreen(
                        viewModel = viewModel,
                        habitId = route.habitId,
                        onNavigateBack = { viewModel.navigateBack() }
                    )
                }

                is SecondaryRoute.RecordSession -> {
                    RecordSessionSheet(
                        viewModel = viewModel,
                        habitId = route.habitId,
                        initialLocalDate = route.date.toString(),
                        entryId = route.entryId,
                        onNavigateBack = { viewModel.navigateBack() }
                    )
                }

                is SecondaryRoute.LivingGrove -> {
                    LivingGroveScreen(
                        viewModel = viewModel,
                        initialHabitId = route.selectedHabitId,
                        highlightedRunId = route.highlightedRunId,
                        onBack = { viewModel.navigateBack() }
                    )
                }

                is SecondaryRoute.CollectedMomentsDetail -> {
                    val monthDetail = remember(route.yearMonth, habits, habitVersions, habitEntries) {
                        viewModel.repository.computeCollectedMomentsMonthDetail(route.yearMonth)
                    }
                    CollectedMomentsDetailSheet(
                        metrics = growthMetrics,
                        yearMonth = route.yearMonth,
                        referenceToday = viewModel.repository.clock.todayLocal(),
                        selectedDate = route.selectedDate,
                        monthDetail = monthDetail,
                        onSelectMonth = { newMonth, newDate ->
                            viewModel.selectCollectedMomentsMonth(newMonth, newDate)
                        },
                        onEditSession = { hId, date, entryId ->
                            viewModel.openRecordSession(hId, date, entryId)
                        },
                        onInspectDayDetail = { date ->
                            viewModel.openDayDetail(date)
                        },
                        onBack = { viewModel.navigateBack() }
                    )
                }

                is SecondaryRoute.DayDetail -> {
                    DayDetailScreen(
                        date = route.date,
                        viewModel = viewModel,
                        onBack = { viewModel.navigateBack() }
                    )
                }

                null -> {
                    when (selectedTab) {
                        NavTab.TODAY -> TodayScreen(viewModel = viewModel)
                        NavTab.HABITS -> HabitsScreen(viewModel = viewModel)
                        NavTab.JOURNAL -> HistoryScreen(viewModel = viewModel)
                        NavTab.INSIGHTS -> InsightsScreen(viewModel = viewModel)
                        NavTab.SETTINGS -> SettingsScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }

    if (isJournalOpen) {
        val activeDraft = remember(drafts, editingDraftId, journalEditorDate) {
            if (!editingDraftId.isNullOrBlank()) {
                drafts.find { it.draftId == editingDraftId }
            } else {
                drafts.find {
                    it.localDate == journalEditorDate.toString() && it.sourceContext == "JOURNAL_COMPOSER"
                }
            }
        }
        val initialCursor = remember(activeDraft?.draftId) {
            activeDraft?.draftId?.let { viewModel.repository.getJournalDraftCursorSync(it) }
        }
        JournalEditorDialog(
            initialEntry = editingJournal,
            initialDraft = activeDraft,
            selectedDate = journalEditorDate,
            habits = habits,
            initialLinkedHabitId = journalInitialLinkedHabitId,
            initialPromptId = journalInitialPromptId,
            initialCursorSelection = initialCursor,
            saveErrorMessage = lastJournalSaveError,
            clockNowMs = { viewModel.repository.clock.nowUtcMs() },
            onClearSaveError = { viewModel.clearJournalSaveError() },
            onAutosaveDraft = { draftId, title, body, primaryMood, secondaryMood, promptId, linkedHabitId, date ->
                viewModel.repository.saveJournalDraftSync(
                    draftId = draftId,
                    localDate = date,
                    title = title,
                    body = body,
                    primaryMoodCode = primaryMood,
                    secondaryMoodCode = secondaryMood,
                    promptId = promptId,
                    linkedHabitId = linkedHabitId,
                    sourceContext = activeDraft?.sourceContext ?: "JOURNAL_COMPOSER"
                )
            },
            onSaveDraftCursor = { draftId, start, end ->
                viewModel.repository.saveJournalDraftCursorSync(draftId, start, end)
            },
                onDiscardDraft = { draftId ->
                    viewModel.discardJournalDraft(draftId)
                },
                onDismiss = { viewModel.closeJournalEditor() },
                onSave = { entry, sourceDraftId -> viewModel.saveJournalEntry(entry, sourceDraftId) },
                onDelete = { id -> viewModel.deleteJournalEntry(id) }
            )
        }
    }
}


/**
 * Bottom-navigation label. Material navigation labels must stay on one line, so the label's font scale
 * is capped (at 1.15x) and never wraps mid-word; the icon, active indicator and content description
 * still carry the destination at larger system font sizes.
 */
@Composable
private fun NavLabel(text: String) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, fontScale = minOf(density.fontScale, 1.15f))
    ) {
        // Nav labels stay at 12sp (the Material default for this slot) regardless of the label type roles.
        Text(
            text = text,
            style = LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 16.sp),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
