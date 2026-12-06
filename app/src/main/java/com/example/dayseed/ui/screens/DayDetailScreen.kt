package com.example.dayseed.ui.screens

import com.example.dayseed.ui.components.DayseedStatusPill
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.example.dayseed.ui.components.friendlyDate
import com.example.dayseed.ui.components.dayseedHeading
import androidx.compose.ui.semantics.Role
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dayseed.DayseedViewModel
import com.example.dayseed.data.DayDetailHabitItem
import com.example.dayseed.data.DayRecordState
import com.example.dayseed.data.HonestCalendarDateState
import com.example.dayseed.data.ProgressBand
import com.example.dayseed.data.JournalDraft
import com.example.dayseed.data.JournalEntry
import com.example.dayseed.data.MoodCatalog
import com.example.dayseed.data.TargetPeriod
import com.example.dayseed.data.TrackingMode
import com.example.dayseed.data.UnitFormatter
import java.math.BigInteger
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayDetailScreen(
    date: LocalDate,
    viewModel: DayseedViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val habits by viewModel.habits.collectAsState()
    val habitVersions by viewModel.habitVersions.collectAsState()
    val habitEntries by viewModel.habitEntries.collectAsState()
    val habitDayOutcomes by viewModel.habitDayOutcomes.collectAsState()
    val habitDateNotes by viewModel.habitDateNotes.collectAsState()
    val habitDateExceptions by viewModel.habitDateExceptions.collectAsState()
    val journalEntries by viewModel.journalEntries.collectAsState()
    val journalDrafts by viewModel.journalDrafts.collectAsState()

    val referenceToday = viewModel.repository.clock.todayLocal()
    val summary = remember(
        date,
        referenceToday,
        habits,
        habitVersions,
        habitEntries,
        habitDayOutcomes,
        habitDateNotes,
        habitDateExceptions,
        journalEntries,
        journalDrafts
    ) {
        viewModel.repository.computeDayDetailSummary(date, referenceToday)
    }

    val fullDateFmt = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.getDefault())

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("day_detail_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("day_detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back"
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = friendlyDate(summary.date, referenceToday),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("day_detail_date_title")
                    )
                    val dayKind = when {
                        summary.isToday -> "Today"
                        summary.isFutureDate -> "Future Date (Scheduled Preview)"
                        summary.isNeutralTransitionGap -> "Week-Start Transition Day"
                        else -> ""
                    }
                    if (dayKind.isNotEmpty()) Text(
                        text = when {
                            summary.isToday -> "Today"
                            summary.isFutureDate -> "Future Date (Scheduled Preview)"
                            summary.isNeutralTransitionGap -> "Week-Start Transition Day"
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row {
                    IconButton(
                        onClick = { viewModel.selectHistoryDate(date.minusDays(1)) },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("day_detail_prev_day")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous day"
                        )
                    }
                    IconButton(
                        onClick = { viewModel.selectHistoryDate(date.plusDays(1)) },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("day_detail_next_day")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next day"
                        )
                    }
                }
            }
        }

        // Mood & Collected Moments Banner
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("day_detail_overview_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column {
                            Text(
                                text = "Mood",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val moodText = if (summary.primaryMood != null) {
                                val sec = summary.secondaryMood?.let { " + ${it.symbol} ${it.label}" }.orEmpty()
                                "${summary.primaryMood.symbol} ${summary.primaryMood.label}$sec"
                            } else {
                                "No mood recorded"
                            }
                            Text(
                                text = moodText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("day_detail_mood_summary")
                            )
                        }
                        if (summary.collectedMomentsSummary != null) {
                            DayseedStatusPill(
                                text = "⏳ ${summary.collectedMomentsSummary.formattedTotalDuration} timed",
                                modifier = Modifier.testTag("day_detail_duration_badge")
                            )
                        }
                    }
                }
            }
        }

        // Habits Section
        item {
            Text(
                text = "Habits",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (summary.habitItems.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("day_detail_no_habits_card"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "No habits were active or recorded on this date.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(summary.habitItems, key = { it.habit.habitId }) { item ->
                DayDetailHabitCard(
                    item = item,
                    date = summary.date,
                    isFutureDate = summary.isFutureDate,
                    onRecordOrEditSession = { entryId ->
                        viewModel.openRecordSession(item.habit.habitId, summary.date, entryId)
                    },
                    onOpenHabitDetail = {
                        viewModel.openHabitDetail(item.habit.habitId, summary.date)
                    }
                )
            }
        }

        // Journal Reflections Section
        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Journal (${summary.journalEntries.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterVertically).dayseedHeading()
                )
                OutlinedButton(
                    onClick = { viewModel.openJournalEditor(entry = null, forDate = summary.date) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("day_detail_new_journal_button")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Write", maxLines = 1, softWrap = false)
                }
            }
        }

        if (summary.unsavedDrafts.isNotEmpty()) {
            items(summary.unsavedDrafts, key = { it.draftId }) { draft ->
                DayDetailDraftCard(
                    draft = draft,
                    onResumeDraft = {
                        viewModel.openJournalEditor(
                            entry = null,
                            forDate = summary.date,
                            linkedHabitId = draft.linkedHabitId,
                            promptId = draft.promptId,
                            draftId = draft.draftId
                        )
                    }
                )
            }
        }

        if (summary.journalEntries.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("day_detail_no_journals_card"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "No journal entries for ${friendlyDate(summary.date, referenceToday)}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(summary.journalEntries, key = { it.journalEntryId }) { entry ->
                DayDetailJournalEntryCard(
                    entry = entry,
                    onEdit = { viewModel.openJournalEditor(entry = entry, forDate = summary.date) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun DayDetailHabitCard(
    item: DayDetailHabitItem,
    date: LocalDate,
    isFutureDate: Boolean,
    onRecordOrEditSession: (String?) -> Unit,
    onOpenHabitDetail: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("day_detail_habit_${item.habit.habitId}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(role = Role.Button) { onOpenHabitDetail() }
                ) {
                    Text(
                        text = item.effectiveVersion.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${item.honestState.nonColorIndicator} ${item.honestState.displayLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = when (item.honestState) {
                            HonestCalendarDateState.COMPLETED_TARGET_MET -> MaterialTheme.colorScheme.primary
                            HonestCalendarDateState.MISSED_SCHEDULED_DATE -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("day_detail_habit_state_${item.habit.habitId}")
                    )
                }

                if (!isFutureDate && (!item.effectiveVersion.lifecycleState.isTerminal || item.entries.isNotEmpty() || item.outcomes.isNotEmpty())) {
                    OutlinedButton(
                        onClick = { onRecordOrEditSession(null) },
                        modifier = Modifier.testTag("day_detail_log_session_${item.habit.habitId}")
                    ) {
                        Text(if (item.entries.isNotEmpty()) "Add more" else "Log")
                    }
                }
            }

            if (!isFutureDate) {
                if (item.effectiveVersion.targetPeriod == TargetPeriod.WEEK) {
                    val rawUnit = item.effectiveVersion.unitCode?.ifBlank { "units" } ?: "units"
                    val cleanContributionUnitLabel = when (item.effectiveVersion.trackingMode.canonical()) {
                        TrackingMode.QUANTITY, TrackingMode.DURATION -> UnitFormatter.cleanUnitCode(rawUnit)
                        else -> if (item.totalUnits == BigInteger.ONE) "day" else "days"
                    }
                    val formattedSelectedContribution = when (item.effectiveVersion.trackingMode.canonical()) {
                        TrackingMode.QUANTITY, TrackingMode.DURATION -> {
                            if (UnitFormatter.extractScale(rawUnit) > 0 || UnitFormatter.isCurrencyUnit(rawUnit)) {
                                UnitFormatter.formatValueWithUnitBig(item.totalUnits, rawUnit)
                            } else {
                                "${item.totalUnits} $cleanContributionUnitLabel"
                            }
                        }
                        else -> "${item.totalUnits} $cleanContributionUnitLabel"
                    }
                    val recordedEffort = item.outcomes.firstOrNull()?.effortLevel
                    val contributionText = when {
                        item.dayRecordState == DayRecordState.EXPLICIT_ZERO ->
                            "Selected date contribution: 0 $cleanContributionUnitLabel (explicit 0 check-in)"
                        item.effectiveVersion.trackingMode.canonical() in listOf(TrackingMode.EFFORT_AWARE, TrackingMode.EFFORT_LEVELS) &&
                            item.outcomes.isNotEmpty() && item.totalUnits == BigInteger.ZERO ->
                            "Selected date contribution: 0 $cleanContributionUnitLabel (${recordedEffort ?: "TINY"} effort recorded)"
                        else ->
                            "Selected date contribution: $formattedSelectedContribution"
                    }
                    Text(
                        text = contributionText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("day_detail_habit_band_${item.habit.habitId}")
                    )

                    if (item.weekProgressSummary != null) {
                        Text(
                            text = item.weekProgressSummary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("day_detail_habit_week_summary_${item.habit.habitId}")
                        )
                    }
                } else {
                    val rawUnitLabel = item.effectiveVersion.unitCode ?: "sessions"
                    val ratioText = if (UnitFormatter.extractScale(rawUnitLabel) > 0 || UnitFormatter.isCurrencyUnit(rawUnitLabel)) {
                        UnitFormatter.formatProgressRatioBig(item.totalUnits, item.targetUnits, rawUnitLabel)
                    } else {
                        "${item.totalUnits} / ${item.targetUnits} ${UnitFormatter.cleanUnitCode(rawUnitLabel)}"
                    }
                    Text(
                        // The state line above already says "Done" when the goal is met; do not say it twice.
                        text = if (item.progressBand == ProgressBand.GOAL_MET && item.honestState == HonestCalendarDateState.COMPLETED_TARGET_MET) ratioText
                        else "$ratioText • ${item.progressBand.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("day_detail_habit_band_${item.habit.habitId}")
                    )
                }
            }

            if (item.restDayException != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "⏸ Rest Day${item.restDayException.note?.let { ": $it" }.orEmpty()}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            item.entries.forEach { entry ->
                val rawUnit = item.effectiveVersion.unitCode ?: "units"
                val cleanUnit = UnitFormatter.cleanUnitCode(rawUnit)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { onRecordOrEditSession(entry.entryId) }
                        .testTag("day_detail_entry_${entry.entryId}"),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (entry.valueUnits == 0) {
                                    "0 $cleanUnit logged (explicit check-in)"
                                } else if (UnitFormatter.extractScale(rawUnit) > 0 || UnitFormatter.isCurrencyUnit(rawUnit)) {
                                    UnitFormatter.formatValueWithUnit(entry.valueUnits, rawUnit)
                                } else {
                                    "${entry.valueUnits} $cleanUnit"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            if (!entry.entryNote.isNullOrBlank()) {
                                Text(
                                    text = entry.entryNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit session",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // A plain "Completed" outcome repeats the status line above, so only effort records get their own chip.
            item.outcomes.filter { it.outcomeKind == "EFFORT_LOGGED" }.forEach { outcome ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = if (outcome.outcomeKind == "EFFORT_LOGGED") {
                            "Effort recorded: ${outcome.effortLevel ?: "USUAL"}"
                        } else {
                            "✓ Completed on ${friendlyDate(date)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            item.dateNotes.forEach { note ->
                if (note.body.isNotBlank()) {
                    Text(
                        text = "Note: ${note.body}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("day_detail_note_${note.noteId}")
                    )
                }
            }
        }
    }
}

@Composable
private fun DayDetailDraftCard(
    draft: JournalDraft,
    onResumeDraft: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onResumeDraft() }
            .testTag("day_detail_draft_${draft.draftId}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Unsaved Draft • Tap to resume",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            if (!draft.title.isNullOrBlank()) {
                Text(
                    text = draft.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = draft.body.ifBlank { "(Empty draft body)" },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DayDetailJournalEntryCard(
    entry: JournalEntry,
    onEdit: () -> Unit
) {
    val primaryMood = MoodCatalog.findByCode(entry.primaryMoodCode)
    val secondaryMood = MoodCatalog.findByCode(entry.secondaryMoodCode)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onEdit() }
            .testTag("day_detail_journal_${entry.journalEntryId}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.title?.takeIf { it.isNotBlank() } ?: "Reflection",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (primaryMood != null) {
                    val moodBadge = buildString {
                        append("${primaryMood.symbol} ${primaryMood.label}")
                        if (secondaryMood != null) {
                            append(" • ${secondaryMood.symbol} ${secondaryMood.label}")
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = moodBadge,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Text(
                text = entry.body,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
