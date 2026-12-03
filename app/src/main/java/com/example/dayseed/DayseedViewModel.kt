package com.example.dayseed

import android.app.Application
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.dayseed.data.ConflictResolution
import com.example.dayseed.data.DailyOutcome
import com.example.dayseed.data.DayseedRepository
import com.example.dayseed.data.EffortLevel
import com.example.dayseed.data.GroveTreeState
import com.example.dayseed.data.Habit
import com.example.dayseed.data.HabitConfigEffectivePolicy
import com.example.dayseed.data.HabitConfigurationLockedTodayException
import com.example.dayseed.data.HabitDurationKind
import com.example.dayseed.data.HabitLifecycleState
import com.example.dayseed.data.HabitStreakRun
import com.example.dayseed.data.HabitVersion
import com.example.dayseed.data.JournalEntry
import com.example.dayseed.data.LongestActiveStreakSelection
import com.example.dayseed.data.TrackingMode
import com.example.dayseed.ui.theme.ThemeModeOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

enum class NavTab {
    TODAY,
    HABITS,
    JOURNAL,
    INSIGHTS,
    SETTINGS
}

enum class HabitsFilterState(val label: String, val lifecycleState: HabitLifecycleState?) {
    ALL("All", null),
    ACTIVE("Active", HabitLifecycleState.ACTIVE),
    PAUSED("Paused", HabitLifecycleState.PAUSED),
    COMPLETED("Completed", HabitLifecycleState.COMPLETED),
    ENDED("Ended", HabitLifecycleState.ENDED),
    ARCHIVED("Archived", HabitLifecycleState.ARCHIVED)
}

sealed class SecondaryRoute(
    open val originTab: NavTab,
    open val parentRoute: SecondaryRoute?
) {
    data class HabitDetail(
        val habitId: String,
        val selectedDate: LocalDate,
        override val originTab: NavTab,
        override val parentRoute: SecondaryRoute? = null
    ) : SecondaryRoute(originTab, parentRoute)

    data class CreateEditHabit(
        val habitId: String?,
        override val originTab: NavTab,
        override val parentRoute: SecondaryRoute? = null
    ) : SecondaryRoute(originTab, parentRoute)

    data class RecordSession(
        val habitId: String,
        val date: LocalDate,
        val entryId: String? = null,
        override val originTab: NavTab,
        override val parentRoute: SecondaryRoute? = null
    ) : SecondaryRoute(originTab, parentRoute)

    data class LivingGrove(
        val selectedHabitId: String? = null,
        val highlightedRunId: String? = null,
        override val originTab: NavTab,
        override val parentRoute: SecondaryRoute? = null
    ) : SecondaryRoute(originTab, parentRoute)

    data class CollectedMomentsDetail(
        val yearMonth: YearMonth,
        val selectedDate: LocalDate? = null,
        override val originTab: NavTab,
        override val parentRoute: SecondaryRoute? = null
    ) : SecondaryRoute(originTab, parentRoute)

    data class DayDetail(
        val date: LocalDate,
        override val originTab: NavTab,
        override val parentRoute: SecondaryRoute? = null
    ) : SecondaryRoute(originTab, parentRoute)
}

class DayseedViewModel @JvmOverloads constructor(
    application: Application,
    customRepository: DayseedRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : AndroidViewModel(application) {
    val repository = customRepository ?: DayseedRepository(application)

    /**
     * True while a habit save launched from [saveHabit] is still executing.
     * The Create/Edit screen Save button can be tapped faster than an
     * asynchronous save completes; without this guard a double-tap would
     * enqueue two saves (the synchronous pre-R3 implementation could not,
     * because it blocked the main thread). Both the check-and-set in
     * [saveHabit] and the clear happen on the main dispatcher, so the guard
     * is race-free. Exposed for the UI and tests.
     */
    private val _isSaveInFlight = MutableStateFlow(false)
    val isSaveInFlight: StateFlow<Boolean> = _isSaveInFlight.asStateFlow()

    val habits = repository.habits
    val habitVersions = repository.habitVersions
    val habitEntries = repository.habitEntries
    val habitDayOutcomes = repository.habitDayOutcomes
    val habitDateNotes = repository.habitDateNotes
    val habitDateExceptions = repository.habitDateExceptions
    val habitStreakRuns = repository.habitStreakRuns
    val streakRuns = repository.habitStreakRuns
    val weekStartHistory = repository.weekStartHistory
    val habitSummaries = repository.habitSummaries
    val journalEntries = repository.journalEntries
    val journalDrafts = repository.journalDrafts
    val appSettings = repository.appSettings
    val comebackInfo = repository.comebackInfo
    val growthMetrics = repository.growthMetrics
    val restoreConflicts = repository.restoreConflicts
    val activeUndoToken = repository.activeUndoToken

    // Primary 5-Destination Navigation State (§4.1)
    private val _selectedTab = MutableStateFlow(NavTab.TODAY)
    val selectedTab: StateFlow<NavTab> = _selectedTab.asStateFlow()

    private val _tabHistoryStack = MutableStateFlow<List<NavTab>>(emptyList())
    val tabHistoryStack: StateFlow<List<NavTab>> = _tabHistoryStack.asStateFlow()

    // Secondary Navigation Stack (§4.2 & §4.3)
    private val _secondaryRouteStack = MutableStateFlow<List<SecondaryRoute>>(emptyList())
    val secondaryRouteStack: StateFlow<List<SecondaryRoute>> = _secondaryRouteStack.asStateFlow()

    private val _currentSecondaryRoute = MutableStateFlow<SecondaryRoute?>(null)
    val currentSecondaryRoute: StateFlow<SecondaryRoute?> = _currentSecondaryRoute.asStateFlow()

    // Preserved Screen Context State (§4.3)
    private val _selectedHistoryDate = MutableStateFlow(repository.clock.todayLocal())
    val selectedHistoryDate: StateFlow<LocalDate> = _selectedHistoryDate.asStateFlow()
    val selectedDate: StateFlow<LocalDate> = _selectedHistoryDate.asStateFlow()

    private val _selectedHabitId = MutableStateFlow<String?>(null)
    val selectedHabitId: StateFlow<String?> = _selectedHabitId.asStateFlow()

    private val _selectedEntryId = MutableStateFlow<String?>(null)
    val selectedEntryId: StateFlow<String?> = _selectedEntryId.asStateFlow()

    private val _habitsFilterState = MutableStateFlow(HabitsFilterState.ALL)
    val habitsFilterState: StateFlow<HabitsFilterState> = _habitsFilterState.asStateFlow()
    val habitsFilter: StateFlow<HabitsFilterState> = _habitsFilterState.asStateFlow()

    private val _habitsSearchQuery = MutableStateFlow("")
    val habitsSearchQuery: StateFlow<String> = _habitsSearchQuery.asStateFlow()

    private val _journalSearchQuery = MutableStateFlow("")
    val journalSearchQuery: StateFlow<String> = _journalSearchQuery.asStateFlow()

    private val _journalSelectedMoodFilter = MutableStateFlow<String?>(null)
    val journalSelectedMoodFilter: StateFlow<String?> = _journalSelectedMoodFilter.asStateFlow()
    val journalMoodFilter: StateFlow<String?> = _journalSelectedMoodFilter.asStateFlow()

    private val _todayNotScheduledExpanded = MutableStateFlow(false)
    val todayNotScheduledExpanded: StateFlow<Boolean> = _todayNotScheduledExpanded.asStateFlow()

    /** Which first-run step is showing; held here so it survives the screen being rebuilt. */
    private val _firstRunStep = MutableStateFlow(0)
    val firstRunStep: StateFlow<Int> = _firstRunStep.asStateFlow()
    fun setFirstRunStep(step: Int) { _firstRunStep.value = step }

    private val _onboardingSetupExpanded = MutableStateFlow(false)
    val onboardingSetupExpanded: StateFlow<Boolean> = _onboardingSetupExpanded.asStateFlow()

    // Cold-launch opening scene flag: shown at most once per ViewModel session, never replayed on tab switches.
    private val _hasShownColdLaunchScene = MutableStateFlow(false)
    val hasShownColdLaunchScene: StateFlow<Boolean> = _hasShownColdLaunchScene.asStateFlow()

    fun markColdLaunchSceneShown() {
        _hasShownColdLaunchScene.value = true
    }

    private val _scrollPositions = MutableStateFlow<Map<String, Pair<Int, Int>>>(emptyMap())
    val scrollPositions: StateFlow<Map<String, Pair<Int, Int>>> = _scrollPositions.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private val _lastSaveError = MutableStateFlow<String?>(null)
    val lastSaveError: StateFlow<String?> = _lastSaveError.asStateFlow()
    val lastErrorMessage: StateFlow<String?>
        get() = lastSaveError

    private val _lastJournalSaveError = MutableStateFlow<String?>(null)
    val lastJournalSaveError: StateFlow<String?> = _lastJournalSaveError.asStateFlow()

    // Compatibility & Dialog States
    private val _editingHabit = MutableStateFlow<Habit?>(null)
    val editingHabit: StateFlow<Habit?> = _editingHabit.asStateFlow()

    private val _isAddHabitOpen = MutableStateFlow(false)
    val isAddHabitOpen: StateFlow<Boolean> = _isAddHabitOpen.asStateFlow()

    private val _isJournalEditorOpen = MutableStateFlow(false)
    val isJournalEditorOpen: StateFlow<Boolean> = _isJournalEditorOpen.asStateFlow()

    private val _editingJournalEntry = MutableStateFlow<JournalEntry?>(null)
    val editingJournalEntry: StateFlow<JournalEntry?> = _editingJournalEntry.asStateFlow()

    private val _editingJournalDraftId = MutableStateFlow<String?>(null)
    val editingJournalDraftId: StateFlow<String?> = _editingJournalDraftId.asStateFlow()

    private val _journalEditorDate = MutableStateFlow(repository.clock.todayLocal())
    val journalEditorDate: StateFlow<LocalDate> = _journalEditorDate.asStateFlow()

    private val _journalInitialLinkedHabitId = MutableStateFlow<String?>(null)
    val journalInitialLinkedHabitId: StateFlow<String?> = _journalInitialLinkedHabitId.asStateFlow()

    private val _journalInitialPromptId = MutableStateFlow<String?>(null)
    val journalInitialPromptId: StateFlow<String?> = _journalInitialPromptId.asStateFlow()

    // Quick-action idempotency guard (§5.1)
    private var lastQuickActionSignature: String? = null
    private var lastQuickActionAtUtcMs: Long = Long.MIN_VALUE
    private var lastQuickActionIdempotencyKey: String? = null

    fun saveScrollPosition(destinationKey: String, index: Int, offset: Int) {
        _scrollPositions.value = _scrollPositions.value.toMutableMap().apply {
            put(destinationKey, index to offset)
        }
    }

    fun getScrollPosition(destinationKey: String): Pair<Int, Int> {
        return _scrollPositions.value[destinationKey] ?: (0 to 0)
    }

    // =========================================================================
    // NAVIGATION & BACK STACK (§4.1–§4.3)
    // =========================================================================

    private val _pendingSettingsFocus = MutableStateFlow<String?>(null)
    /** One-shot request for Settings to open a section on arrival (for example "JOURNAL_EXPORT"). */
    val pendingSettingsFocus: StateFlow<String?> = _pendingSettingsFocus.asStateFlow()

    fun openJournalExportInSettings() {
        _pendingSettingsFocus.value = "JOURNAL_EXPORT"
        selectTab(NavTab.SETTINGS)
    }

    fun consumePendingSettingsFocus() {
        _pendingSettingsFocus.value = null
    }

    fun selectTab(tab: NavTab) {
        val currentTab = _selectedTab.value
        if (_secondaryRouteStack.value.isNotEmpty()) {
            _secondaryRouteStack.value = emptyList()
            _currentSecondaryRoute.value = null
            _isAddHabitOpen.value = false
            _editingHabit.value = null
        }
        if (currentTab != tab) {
            _tabHistoryStack.value = (_tabHistoryStack.value.filter { it != tab } + currentTab).takeLast(5)
            _selectedTab.value = tab
        }
    }

    private fun pushSecondaryRoute(route: SecondaryRoute) {
        val updated = _secondaryRouteStack.value + route
        _secondaryRouteStack.value = updated
        _currentSecondaryRoute.value = route
    }

    fun openHabitDetail(habitId: String, date: LocalDate = _selectedHistoryDate.value) {
        _selectedHabitId.value = habitId
        _selectedHistoryDate.value = date
        val parent = _secondaryRouteStack.value.lastOrNull()
        pushSecondaryRoute(
            SecondaryRoute.HabitDetail(
                habitId = habitId,
                selectedDate = date,
                originTab = _selectedTab.value,
                parentRoute = parent
            )
        )
    }

    fun openHabitDetail(habitId: String, localDateStr: String) {
        val parsed = runCatching { LocalDate.parse(localDateStr) }.getOrElse { _selectedHistoryDate.value }
        openHabitDetail(habitId, parsed)
    }

    fun selectDetailDate(habitId: String, localDateStr: String) {
        val parsed = runCatching { LocalDate.parse(localDateStr) }.getOrElse { _selectedHistoryDate.value }
        selectHistoryDate(parsed)
    }

    fun openCreateEditHabit(habitId: String? = null) {
        _lastSaveError.value = null
        val habit = habitId?.let { id -> _habitsOrNull(id) }
        _editingHabit.value = habit
        _selectedHabitId.value = habitId ?: _selectedHabitId.value
        _isAddHabitOpen.value = true
        val parent = _secondaryRouteStack.value.lastOrNull()
        pushSecondaryRoute(
            SecondaryRoute.CreateEditHabit(
                habitId = habitId,
                originTab = _selectedTab.value,
                parentRoute = parent
            )
        )
    }

    fun openRecordSession(
        habitId: String,
        date: LocalDate = _selectedHistoryDate.value,
        entryId: String? = null
    ) {
        _selectedHabitId.value = habitId
        _selectedHistoryDate.value = date
        _selectedEntryId.value = entryId
        val parent = _secondaryRouteStack.value.lastOrNull()
        pushSecondaryRoute(
            SecondaryRoute.RecordSession(
                habitId = habitId,
                date = date,
                entryId = entryId,
                originTab = _selectedTab.value,
                parentRoute = parent
            )
        )
    }

    fun openRecordSession(
        habitId: String,
        localDateStr: String,
        entryId: String? = null
    ) {
        val parsed = runCatching { LocalDate.parse(localDateStr) }.getOrElse { _selectedHistoryDate.value }
        openRecordSession(habitId, parsed, entryId)
    }

    fun openLivingGrove(
        selectedHabitId: String? = null,
        highlightedRunId: String? = null
    ) {
        if (selectedHabitId != null) {
            _selectedHabitId.value = selectedHabitId
        }
        val parent = _secondaryRouteStack.value.lastOrNull()
        pushSecondaryRoute(
            SecondaryRoute.LivingGrove(
                selectedHabitId = selectedHabitId,
                highlightedRunId = highlightedRunId,
                originTab = _selectedTab.value,
                parentRoute = parent
            )
        )
    }

    fun openCollectedMomentsDetail(
        yearMonth: YearMonth = YearMonth.from(repository.clock.todayLocal()),
        selectedDate: LocalDate? = null
    ) {
        if (selectedDate != null) {
            _selectedHistoryDate.value = selectedDate
        }
        val parent = _secondaryRouteStack.value.lastOrNull()
        pushSecondaryRoute(
            SecondaryRoute.CollectedMomentsDetail(
                yearMonth = yearMonth,
                selectedDate = selectedDate,
                originTab = _selectedTab.value,
                parentRoute = parent
            )
        )
    }

    fun selectCollectedMomentsMonth(
        yearMonth: YearMonth,
        selectedDate: LocalDate? = null
    ) {
        if (selectedDate != null) {
            _selectedHistoryDate.value = selectedDate
        }
        val top = _currentSecondaryRoute.value
        if (top is SecondaryRoute.CollectedMomentsDetail) {
            val updatedTop = top.copy(yearMonth = yearMonth, selectedDate = selectedDate)
            _secondaryRouteStack.value = _secondaryRouteStack.value.dropLast(1) + updatedTop
            _currentSecondaryRoute.value = updatedTop
        } else {
            openCollectedMomentsDetail(yearMonth, selectedDate)
        }
    }

    fun openDayDetail(date: LocalDate = _selectedHistoryDate.value) {
        _selectedHistoryDate.value = date
        val top = _currentSecondaryRoute.value
        if (top is SecondaryRoute.DayDetail) {
            val updatedTop = top.copy(date = date)
            _secondaryRouteStack.value = _secondaryRouteStack.value.dropLast(1) + updatedTop
            _currentSecondaryRoute.value = updatedTop
        } else {
            pushSecondaryRoute(
                SecondaryRoute.DayDetail(
                    date = date,
                    originTab = _selectedTab.value,
                    parentRoute = top
                )
            )
        }
    }

    /**
     * Handles both system Back and top-bar Back consistently (§4.3):
     * 1. Closes open Journal Editor dialog if active.
     * 2. Pops the top SecondaryRoute and restores the exact parent route or origin tab + context state.
     * 3. Otherwise pops tab history or returns to Today.
     */
    fun navigateBack(): Boolean {
        if (_isJournalEditorOpen.value) {
            closeJournalEditor()
            return true
        }
        val stack = _secondaryRouteStack.value
        if (stack.isNotEmpty()) {
            val popped = stack.last()
            val remaining = stack.dropLast(1)
            _secondaryRouteStack.value = remaining
            val newTop = remaining.lastOrNull()
            _currentSecondaryRoute.value = newTop

            if (popped is SecondaryRoute.CreateEditHabit) {
                _editingHabit.value = null
                _isAddHabitOpen.value = false
            }
            if (popped is SecondaryRoute.RecordSession) {
                _selectedEntryId.value = null
            }

            when (newTop) {
                is SecondaryRoute.HabitDetail -> {
                    _selectedHabitId.value = newTop.habitId
                    _selectedHistoryDate.value = newTop.selectedDate
                    _selectedTab.value = newTop.originTab
                }
                is SecondaryRoute.CreateEditHabit -> {
                    _editingHabit.value = newTop.habitId?.let { _habitsOrNull(it) }
                    _isAddHabitOpen.value = true
                    _selectedTab.value = newTop.originTab
                }
                is SecondaryRoute.RecordSession -> {
                    _selectedHabitId.value = newTop.habitId
                    _selectedHistoryDate.value = newTop.date
                    _selectedEntryId.value = newTop.entryId
                    _selectedTab.value = newTop.originTab
                }
                is SecondaryRoute.LivingGrove -> {
                    if (newTop.selectedHabitId != null) {
                        _selectedHabitId.value = newTop.selectedHabitId
                    }
                    _selectedTab.value = newTop.originTab
                }
                is SecondaryRoute.CollectedMomentsDetail -> {
                    if (newTop.selectedDate != null) {
                        _selectedHistoryDate.value = newTop.selectedDate
                    }
                    _selectedTab.value = newTop.originTab
                }
                is SecondaryRoute.DayDetail -> {
                    _selectedHistoryDate.value = newTop.date
                    _selectedTab.value = newTop.originTab
                }
                null -> {
                    _selectedTab.value = popped.originTab
                }
            }
            return true
        }

        if (_isAddHabitOpen.value) {
            closeAddEditHabit()
            return true
        }

        val tabHistory = _tabHistoryStack.value
        if (tabHistory.isNotEmpty()) {
            val prevTab = tabHistory.last()
            _tabHistoryStack.value = tabHistory.dropLast(1)
            _selectedTab.value = prevTab
            return true
        }

        if (_selectedTab.value != NavTab.TODAY) {
            _selectedTab.value = NavTab.TODAY
            return true
        }

        return false
    }

    private fun _habitsOrNull(habitId: String): Habit? {
        return habits.value.find { it.habitId == habitId }
    }

    fun selectHistoryDate(date: LocalDate) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.evaluateScheduledHabitEndingsSync()
            }
        }
        _selectedHistoryDate.value = date
        val top = _currentSecondaryRoute.value
        if (top is SecondaryRoute.HabitDetail) {
            val updatedTop = top.copy(selectedDate = date)
            _secondaryRouteStack.value = _secondaryRouteStack.value.dropLast(1) + updatedTop
            _currentSecondaryRoute.value = updatedTop
        } else if (top is SecondaryRoute.DayDetail) {
            val updatedTop = top.copy(date = date)
            _secondaryRouteStack.value = _secondaryRouteStack.value.dropLast(1) + updatedTop
            _currentSecondaryRoute.value = updatedTop
        }
    }

    fun selectDate(date: LocalDate) = selectHistoryDate(date)

    fun onAppResumed() {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.evaluateScheduledHabitEndingsSync()
                runCatching { com.example.dayseed.data.AutoBackupManager.runIfDue(getApplication(), repository) }
            }
        }
    }

    /** Remembers the chosen backup folder, turns automatic backup on and makes the first backup. */
    fun enableAutoBackup(folderUri: String) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.setSettingSync(com.example.dayseed.data.AutoBackupManager.KEY_FOLDER, "STRING", folderUri)
                repository.setSettingSync(com.example.dayseed.data.AutoBackupManager.KEY_ENABLED, "BOOL", "true")
                _userMessage.value = com.example.dayseed.data.AutoBackupManager.backUpNow(getApplication(), repository)
            }
        }
    }

    fun disableAutoBackup() {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.setSettingSync(com.example.dayseed.data.AutoBackupManager.KEY_ENABLED, "BOOL", "false")
            }
        }
    }

    fun backUpNow() {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                _userMessage.value = com.example.dayseed.data.AutoBackupManager.backUpNow(getApplication(), repository)
            }
        }
    }

    fun setHabitsFilter(filter: HabitsFilterState) {
        _habitsFilterState.value = filter
    }

    fun setHabitsSearchQuery(query: String) {
        _habitsSearchQuery.value = query
    }

    fun setJournalSearchQuery(query: String) {
        _journalSearchQuery.value = query
    }

    fun setJournalMoodFilter(moodCode: String?) {
        _journalSelectedMoodFilter.value = moodCode
    }

    fun setTodayNotScheduledExpanded(expanded: Boolean) {
        _todayNotScheduledExpanded.value = expanded
    }

    fun setOnboardingSetupExpanded(expanded: Boolean) {
        _onboardingSetupExpanded.value = expanded
    }

    fun selectLongestActiveRun(): LongestActiveStreakSelection? {
        return repository.selectLongestActiveRun()
    }

    fun dismissComeback() {
        repository.dismissComeback()
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    fun clearSaveError() {
        _lastSaveError.value = null
    }

    fun clearJournalSaveError() {
        _lastJournalSaveError.value = null
    }

    // =========================================================================
    // HABIT LOGGING, SESSION MANAGEMENT, REORDERING & UNDO (§5–§9)
    // =========================================================================

    fun logHabit(
        habit: Habit,
        date: LocalDate = repository.clock.todayLocal(),
        outcome: DailyOutcome = DailyOutcome.COMPLETED,
        effortLevel: EffortLevel = EffortLevel.STANDARD,
        note: String = "",
        idempotencyKey: String? = null
    ) {
        viewModelScope.launch {
            // The idempotency-key resolution runs before the first suspension point so
            // rapid duplicate taps (see the 350ms window) are serialised on the main
            // dispatcher exactly as they were with the synchronous implementation.
            val nowMs = repository.clock.nowUtcMs()
            val sig = "OUTCOME:${habit.habitId}:$date:${outcome.name}:${effortLevel.name}:$note"
            val resolvedKey = if (idempotencyKey != null) {
                idempotencyKey
            } else if (sig == lastQuickActionSignature &&
                lastQuickActionIdempotencyKey != null &&
                (nowMs - lastQuickActionAtUtcMs) in 0..350L
            ) {
                // Rapid duplicate tap within 350ms reuses exact idempotency key from the first tap
                lastQuickActionIdempotencyKey!!
            } else {
                val newKey = "quick_outcome_${habit.habitId}_${date}_${nowMs}_${UUID.randomUUID()}"
                lastQuickActionSignature = sig
                lastQuickActionAtUtcMs = nowMs
                lastQuickActionIdempotencyKey = newKey
                newKey
            }

            withContext(ioDispatcher) {
                val govVer = repository.getGoverningHabitVersion(habit.habitId, date)
                val mode = (govVer?.trackingMode ?: habit.currentVersion?.trackingMode ?: habit.trackingMode).canonical()

                try {
                    if (mode == TrackingMode.COMPLETION_ONLY || effortLevel == EffortLevel.STANDARD) {
                        repository.logHabitDayOutcome(
                            habitId = habit.habitId,
                            date = date,
                            outcomeKind = "COMPLETED",
                            effortLevel = null,
                            note = note.takeIf { it.isNotBlank() },
                            idempotencyKey = resolvedKey
                        )
                        _userMessage.value = "✓ ${habit.name}: Completed"
                    } else {
                        val eff = when (effortLevel) {
                            EffortLevel.TINY -> "TINY"
                            EffortLevel.EXTRA -> "EXTRA"
                            else -> "USUAL"
                        }
                        repository.logHabitDayOutcome(
                            habitId = habit.habitId,
                            date = date,
                            outcomeKind = "EFFORT_LOGGED",
                            effortLevel = eff,
                            note = note.takeIf { it.isNotBlank() },
                            idempotencyKey = resolvedKey
                        )
                        _userMessage.value = "${effortLevel.symbol()} ${habit.name}: ${effortLevel.displayName()} recorded"
                    }
                } catch (e: Exception) {
                    _userMessage.value = e.message ?: "Unable to record activity"
                }
            }
        }
    }

    fun logHabitQuantityOrDuration(
        habit: Habit,
        valueUnits: Int,
        date: LocalDate = repository.clock.todayLocal(),
        entryNote: String? = null,
        idempotencyKey: String? = null
    ) {
        viewModelScope.launch {
            // Idempotency-key resolution before the first suspension point (see logHabit).
            val nowMs = repository.clock.nowUtcMs()
            val sig = "ENTRY:${habit.habitId}:$date:$valueUnits:${entryNote.orEmpty()}"
            val resolvedKey = if (idempotencyKey != null) {
                idempotencyKey
            } else if (sig == lastQuickActionSignature &&
                lastQuickActionIdempotencyKey != null &&
                (nowMs - lastQuickActionAtUtcMs) in 0..350L
            ) {
                lastQuickActionIdempotencyKey!!
            } else {
                val newKey = "quick_entry_${habit.habitId}_${date}_${valueUnits}_${nowMs}_${UUID.randomUUID()}"
                lastQuickActionSignature = sig
                lastQuickActionAtUtcMs = nowMs
                lastQuickActionIdempotencyKey = newKey
                newKey
            }

            withContext(ioDispatcher) {
                try {
                    repository.logHabitEntry(
                        habitId = habit.habitId,
                        date = date,
                        valueUnits = valueUnits,
                        entryNote = entryNote,
                        idempotencyKey = resolvedKey
                    )
                    val unitLabel = habit.unitCode ?: "units"
                    _userMessage.value = if (valueUnits == 0) {
                        "Logged 0 $unitLabel for ${habit.name} (honest check-in)"
                    } else {
                        "Added +$valueUnits $unitLabel for ${habit.name}"
                    }
                } catch (e: Exception) {
                    _userMessage.value = e.message ?: "Unable to log session"
                }
            }
        }
    }

    fun updateHabitEntry(entryId: String, newValueUnits: Int, newEntryNote: String?) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                try {
                    repository.updateHabitEntry(entryId, newValueUnits, newEntryNote)
                    _userMessage.value = "Session updated"
                } catch (e: Exception) {
                    _userMessage.value = e.message ?: "Unable to update session"
                }
            }
        }
    }

    fun deleteHabitEntry(entryId: String) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                val token = repository.deleteHabitEntryWithUndo(entryId)
                if (token != null) {
                    _userMessage.value = "Session deleted"
                }
            }
        }
    }

    fun deleteHabitEntryWithUndo(entryId: String) {
        deleteHabitEntry(entryId)
    }

    fun saveHabitDateNote(habitId: String, date: LocalDate, body: String) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.saveHabitDateNote(habitId, date, body)
                _userMessage.value = "Habit note saved"
            }
        }
    }

    fun triggerUndo() {
        val token = activeUndoToken.value ?: return
        viewModelScope.launch {
            withContext(ioDispatcher) {
                val ok = repository.executeUndo(token)
                _userMessage.value = if (ok) "Action undone" else "Undo window expired or record changed"
            }
        }
    }

    fun executeUndo() = triggerUndo()

    fun refreshAllSync() {
        runBlocking {
            repository.refreshAll()
        }
    }

    fun removeRecord(habitId: String, date: LocalDate) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.removeRecord(habitId, date)
                _userMessage.value = "Record reset"
            }
        }
    }

    fun openAddHabit() {
        openCreateEditHabit(null)
    }

    fun openEditHabit(habit: Habit) {
        openCreateEditHabit(habit.habitId)
    }

    fun closeAddEditHabit() {
        _lastSaveError.value = null
        _editingHabit.value = null
        _isAddHabitOpen.value = false
        if (_currentSecondaryRoute.value is SecondaryRoute.CreateEditHabit) {
            navigateBack()
        }
    }

    fun takeRestDayToday(habit: Habit, note: String? = null) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                try {
                    repository.setRestDayException(habit.habitId, repository.clock.todayLocal(), note)
                    _userMessage.value = "Rest day taken for ${habit.name} (streak held)"
                } catch (e: Exception) {
                    _userMessage.value = e.message ?: "Unable to take a rest day today"
                }
            }
        }
    }

    fun clearRestDayToday(habit: Habit) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.clearRestDayException(habit.habitId, repository.clock.todayLocal())
                _userMessage.value = "Rest day cleared for ${habit.name}"
            }
        }
    }

    /**
     * Fire-and-forget habit save for UI call sites. The saved [HabitVersion]
     * is not returned (callers observe save outcomes via [lastSaveError],
     * [userMessage] and the post-save navigation performed by
     * [closeAddEditHabit]); tests that need the saved version call
     * [saveHabitAsync] directly. Duplicate submissions while a save is
     * already executing are dropped (the pre-R3 synchronous implementation
     * blocked the main thread and made double-taps impossible).
     */
    fun saveHabit(
        habit: Habit,
        applyTodayWhenLogged: Boolean = true,
        policy: HabitConfigEffectivePolicy? = null
    ) {
        if (_isSaveInFlight.value) return
        _isSaveInFlight.value = true
        if (repository.habits.value.none { it.habitId == habit.habitId }) {
            markSaplingEntryAnimationPending(habit.habitId)
        }
        viewModelScope.launch {
            try {
                saveHabitAsync(habit, applyTodayWhenLogged, policy)
            } finally {
                _isSaveInFlight.value = false
            }
        }
    }

    /**
     * Suspend variant of [saveHabit]: performs the save off the main thread
     * and returns the saved version, or null when the save was rejected
     * (rejection reason in [lastSaveError]). UI navigation on success is
     * performed by [closeAddEditHabit] exactly as before.
     */
    suspend fun saveHabitAsync(
        habit: Habit,
        applyTodayWhenLogged: Boolean = true,
        policy: HabitConfigEffectivePolicy? = null
    ): HabitVersion? {
        _lastSaveError.value = null
        val isNewHabit = repository.habits.value.none { it.habitId == habit.habitId }
        if (isNewHabit) {
            markSaplingEntryAnimationPending(habit.habitId)
        }
        return withContext(ioDispatcher) {
            try {
                val savedVer = repository.saveHabit(
                    habit = habit,
                    applyTodayWhenLogged = applyTodayWhenLogged,
                    policy = policy
                )
                closeAddEditHabit()
                // Choosing a reminder time is the person's request for reminders (D-246): switch the global
                // reminders on so the reminder they just set can actually arrive.
                val turnedRemindersOn = habit.reminderMode == "AT_TIME" &&
                    !com.example.dayseed.data.ReminderScheduler.isGlobalRemindersEnabled(repository)
                if (turnedRemindersOn) repository.setRemindersEnabledSync(true)
                _userMessage.value = "Habit saved (effective ${savedVer.effectiveFromLocalDate})" +
                    if (turnedRemindersOn) " · reminders turned on" else ""
                savedVer
            } catch (e: Exception) {
                if (isNewHabit) {
                    consumeSaplingEntryAnimation(habit.habitId)
                }
                val msg = e.message ?: "Unable to save habit"
                _lastSaveError.value = msg
                _userMessage.value = msg
                null
            }
        }
    }

    fun reorderHabit(habitId: String, moveUp: Boolean) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.reorderHabit(habitId, moveUp)
            }
        }
    }

    fun toggleHabitArchive(habitId: String, archived: Boolean) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.toggleHabitArchive(habitId, archived)
                _userMessage.value = if (archived) "Habit archived" else "Habit restored"
            }
        }
    }

    fun updateHabitLifecycle(habitId: String, state: HabitLifecycleState) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.updateHabitLifecycle(habitId, state)
                val stateWord = when (state) {
                    HabitLifecycleState.ACTIVE -> "active"
                    HabitLifecycleState.PAUSED -> "paused"
                    HabitLifecycleState.COMPLETED -> "completed"
                    HabitLifecycleState.ENDED -> "ended"
                    HabitLifecycleState.ARCHIVED -> "archived"
                }
                _userMessage.value = "Habit marked as $stateWord"
            }
        }
    }

    fun updateHabitEndDate(
        habitId: String,
        durationKind: HabitDurationKind,
        durationValue: Int? = null,
        specificEndDate: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        _lastSaveError.value = null
        viewModelScope.launch {
            val ok = withContext(ioDispatcher) {
                try {
                    val updated = repository.updateHabitEndDate(
                        habitId = habitId,
                        durationKind = durationKind,
                        durationValue = durationValue,
                        specificEndDate = specificEndDate
                    )
                    _userMessage.value = when {
                        updated.lifecycleState == HabitLifecycleState.COMPLETED ->
                            "Habit completed on ${updated.actualEndLocalDate ?: updated.scheduledEndLocalDate}"
                        updated.scheduledEndLocalDate != null ->
                            "Scheduled end date set to ${updated.scheduledEndLocalDate}"
                        else ->
                            "End date removed — habit is now ongoing"
                    }
                    true
                } catch (e: Exception) {
                    val msg = e.message ?: "Unable to update habit end date"
                    _lastSaveError.value = msg
                    _userMessage.value = msg
                    false
                }
            }
            if (ok) onSuccess()
        }
    }

    fun clearHabitEndDate(habitId: String, onSuccess: () -> Unit = {}) {
        _lastSaveError.value = null
        viewModelScope.launch {
            val ok = withContext(ioDispatcher) {
                try {
                    repository.clearHabitEndDate(habitId)
                    _userMessage.value = "End date removed — habit is now ongoing"
                    true
                } catch (e: Exception) {
                    val msg = e.message ?: "Unable to remove end date"
                    _lastSaveError.value = msg
                    _userMessage.value = msg
                    false
                }
            }
            if (ok) onSuccess()
        }
    }

    fun endHabitImmediately(
        habitId: String,
        markAsCompleted: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        _lastSaveError.value = null
        viewModelScope.launch {
            val ok = withContext(ioDispatcher) {
                try {
                    repository.endHabitImmediately(habitId, markAsCompleted)
                    _userMessage.value = if (markAsCompleted) {
                        "Habit marked as completed"
                    } else {
                        "Habit ended"
                    }
                    true
                } catch (e: Exception) {
                    val msg = e.message ?: "Unable to end habit"
                    _lastSaveError.value = msg
                    _userMessage.value = msg
                    false
                }
            }
            if (ok) onSuccess()
        }
    }

    fun deleteHabit(habitId: String) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.deleteHabitPermanently(habitId)
            }
            val filteredStack = _secondaryRouteStack.value.filterNot { route ->
                (route is SecondaryRoute.CreateEditHabit && route.habitId == habitId) ||
                    (route is SecondaryRoute.HabitDetail && route.habitId == habitId)
            }
            _secondaryRouteStack.value = filteredStack
            _currentSecondaryRoute.value = filteredStack.lastOrNull()
            if (_editingHabit.value?.habitId == habitId) {
                _editingHabit.value = null
            }
            if (_currentSecondaryRoute.value !is SecondaryRoute.CreateEditHabit) {
                _isAddHabitOpen.value = false
            }
            _lastSaveError.value = null
            _userMessage.value = "Habit permanently deleted"
        }
    }

    // =========================================================================
    // LIVING GROVE ONE-SHOT DORMANT TRANSITION & REDUCED MOTION (§10.2, §11.2)
    // =========================================================================

    fun getAcknowledgedTerminalRunIds(): Set<String> {
        val raw = repository.getSettingString("acknowledged_terminal_run_ids", "")
        if (raw.isBlank()) return emptySet()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun unacknowledgedDormantRuns(habitId: String? = null): List<HabitStreakRun> {
        val ack = getAcknowledgedTerminalRunIds()
        return habitStreakRuns.value.filter { run ->
            !run.isActive &&
                run.qualifiedForGrove &&
                run.treeState == GroveTreeState.DORMANT_TREE &&
                (habitId == null || run.habitId == habitId) &&
                !ack.contains(run.runId)
        }
    }

    fun getUnacknowledgedDormantRunForHabit(habitId: String): HabitStreakRun? {
        return unacknowledgedDormantRuns(habitId).firstOrNull()
    }

    fun acknowledgeDormantRun(runId: String) {
        val updated = getAcknowledgedTerminalRunIds() + runId
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.setSetting("acknowledged_terminal_run_ids", "STRING", updated.joinToString(","))
            }
        }
    }

    fun acknowledgeDormantTransition(runId: String) = acknowledgeDormantRun(runId)

    private val _touchedGrovePlantId = MutableStateFlow<String?>(null)
    val touchedGrovePlantId: StateFlow<String?> = _touchedGrovePlantId.asStateFlow()

    fun setTouchedGrovePlantId(plantId: String?) {
        _touchedGrovePlantId.value = plantId
    }

    private val _newlyCreatedSaplingHabitIds = MutableStateFlow<Set<String>>(emptySet())
    val newlyCreatedSaplingHabitIds: StateFlow<Set<String>> = _newlyCreatedSaplingHabitIds.asStateFlow()

    fun markSaplingEntryAnimationPending(habitId: String) {
        _newlyCreatedSaplingHabitIds.value = _newlyCreatedSaplingHabitIds.value + habitId
    }

    fun consumeSaplingEntryAnimation(habitId: String) {
        _newlyCreatedSaplingHabitIds.value = _newlyCreatedSaplingHabitIds.value - habitId
    }

    fun isSystemReducedMotionActive(): Boolean {
        return try {
            val scale = Settings.Global.getFloat(
                getApplication<Application>().contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }

    fun isReducedMotionEnabled(): Boolean {
        val appSetting = repository.getSettingString("reduced_motion_enabled", "false")
        if (appSetting.equals("true", ignoreCase = true) || appSetting == "1") {
            return true
        }
        return isSystemReducedMotionActive()
    }

    fun setReducedMotionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.setSetting("reduced_motion_enabled", "BOOL", if (enabled) "true" else "false")
                _userMessage.value = if (enabled) "Reduced motion enabled" else "Reduced motion disabled"
            }
        }
    }

    // =========================================================================
    // JOURNAL & SETTINGS OPERATIONS
    // =========================================================================

    fun openJournalEditor(
        entry: JournalEntry? = null,
        forDate: LocalDate = repository.clock.todayLocal(),
        linkedHabitId: String? = null,
        promptId: String? = null,
        draftId: String? = null
    ) {
        _lastJournalSaveError.value = null
        _editingJournalEntry.value = entry
        _editingJournalDraftId.value = draftId
        _journalEditorDate.value = entry?.date ?: forDate
        _journalInitialLinkedHabitId.value = entry?.linkedHabitId ?: linkedHabitId
        _journalInitialPromptId.value = entry?.promptId ?: promptId
        _isJournalEditorOpen.value = true
    }

    fun closeJournalEditor() {
        _lastJournalSaveError.value = null
        _editingJournalEntry.value = null
        _editingJournalDraftId.value = null
        _journalInitialLinkedHabitId.value = null
        _journalInitialPromptId.value = null
        _isJournalEditorOpen.value = false
    }

    fun saveJournalEntry(entry: JournalEntry, sourceDraftId: String? = null) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                _lastJournalSaveError.value = null
                try {
                    if (!sourceDraftId.isNullOrBlank() && _editingJournalEntry.value == null) {
                        val existingDraft = repository.journalDrafts.value.find { it.draftId == sourceDraftId }
                        if (existingDraft != null && existingDraft.intendedJournalEntryId == null) {
                            repository.saveJournalDraft(
                                draftId = sourceDraftId,
                                localDate = entry.date,
                                title = entry.title?.trim()?.ifBlank { null },
                                body = entry.body.trim(),
                                primaryMoodCode = entry.primaryMoodCode,
                                secondaryMoodCode = entry.secondaryMoodCode,
                                promptId = entry.promptId,
                                linkedHabitId = entry.linkedHabitId,
                                sourceContext = existingDraft.sourceContext
                            )
                        } else if (existingDraft == null && !repository.wasDraftRecentlyPromoted(sourceDraftId)) {
                            repository.saveJournalDraft(
                                draftId = sourceDraftId,
                                localDate = entry.date,
                                title = entry.title?.trim()?.ifBlank { null },
                                body = entry.body.trim(),
                                primaryMoodCode = entry.primaryMoodCode,
                                secondaryMoodCode = entry.secondaryMoodCode,
                                promptId = entry.promptId,
                                linkedHabitId = entry.linkedHabitId,
                                sourceContext = "JOURNAL_COMPOSER"
                            )
                        }
                        repository.promoteDraftToJournalEntry(sourceDraftId)
                            ?: throw IllegalStateException("Unable to save entry — your draft is safely preserved. Tap Save to retry.")
                    } else {
                        repository.saveJournalEntrySync(entry, sourceDraftIdToRemove = sourceDraftId)
                    }
                    closeJournalEditor()
                    _userMessage.value = "Daily reflection saved ✍️"
                } catch (e: Throwable) {
                    val msg = e.message ?: "Unable to save entry — your draft is safely preserved. Tap Save to retry."
                    _lastJournalSaveError.value = msg
                }
            }
        }
    }

    fun discardJournalDraft(draftId: String) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.deleteJournalDraft(draftId)
                closeJournalEditor()
                _userMessage.value = "Draft discarded"
            }
        }
    }

    fun deleteJournalEntry(id: String) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.deleteJournalEntry(id)
                closeJournalEditor()
                _userMessage.value = "Reflection deleted"
            }
        }
    }

    fun setThemeMode(mode: ThemeModeOption) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.setSetting("theme_mode", "ENUM", mode.settingValue)
                // Reminders are posted by the alarm receiver without the database, so they read this copy (D-245).
                runCatching { com.example.dayseed.data.NotificationStyle.rememberTheme(getApplication(), mode) }
                _userMessage.value = "Theme set to ${mode.label}"
            }
        }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.setRemindersEnabledSync(enabled)
                _userMessage.value = if (enabled) "Reminders are on" else "Reminders are off"
            }
        }
    }

    fun setWeeklyReflectionsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.setSettingSync("weekly_reflections_enabled", "ENUM", if (enabled) "true" else "false")
            }
        }
    }

    fun setEncouragementTipsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.setSettingSync("encouragement_tips_enabled", "ENUM", if (enabled) "true" else "false")
            }
        }
    }

    fun setWeekStart(dayOfWeek: DayOfWeek) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                val entry = repository.setWeekStart(dayOfWeek)
                _userMessage.value = "Week start set to ${dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }} (effective ${entry.effectiveFromLocalDate})"
            }
        }
    }

    fun setQuietHours(startLocal: String, endLocal: String) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.setSetting("quiet_hours_start", "TIME_LOCAL", startLocal)
                repository.setSetting("quiet_hours_end", "TIME_LOCAL", endLocal)
                _userMessage.value = "Quiet hours updated ($startLocal – $endLocal)"
            }
        }
    }

    fun resolveConflict(conflictId: String, resolution: ConflictResolution) {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.resolveRestoreConflict(conflictId, resolution)
                _userMessage.value = "Conflict resolved (${resolution.name})"
            }
        }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            withContext(ioDispatcher) {
                repository.deleteAllData()
                _userMessage.value = "All local data deleted"
            }
        }
    }
}
