package com.example.dayseed.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.dayseed.DayseedViewModel
import com.example.dayseed.data.AutoBackupManager
import com.example.dayseed.data.NotificationStyle
import com.example.dayseed.ui.components.DayseedOpeningBrandLockup
import com.example.dayseed.ui.components.DayseedPrimaryButton
import com.example.dayseed.ui.components.DayseedSecondaryButton
import com.example.dayseed.ui.components.DayseedShapes
import com.example.dayseed.ui.components.DayseedSpacing
import com.example.dayseed.ui.components.dayseedHeading
import com.example.dayseed.ui.theme.ThemeModeOption
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

/** Settings key holding the optional first name used in the Today greeting (kept on the device). */
const val DISPLAY_NAME_SETTING = "display_name"

/** Set once the first-run flow has been finished or skipped. */
const val FIRST_RUN_DONE_SETTING = "first_run_flow_done"

/** Longest name accepted; keeps the greeting on one or two lines. */
const val DISPLAY_NAME_MAX_LENGTH = 30

/** Trims, collapses inner spaces and limits the length. Returns "" when nothing usable is left. */
fun cleanDisplayName(raw: String): String =
    raw.trim().replace(Regex("\\s+"), " ").take(DISPLAY_NAME_MAX_LENGTH).trim()

/** The week start suggested from the phone's region, limited to the three choices Dayseed offers. */
fun localeWeekStartSuggestion(locale: Locale = Locale.getDefault()): DayOfWeek {
    val first = WeekFields.of(locale).firstDayOfWeek
    return if (first == DayOfWeek.SUNDAY || first == DayOfWeek.SATURDAY) first else DayOfWeek.MONDAY
}

private enum class FirstRunStep { WELCOME, THEME, WEEK, REMINDERS, AUTO_BACKUP, TOUR }

private val SETUP_STEPS = listOf(FirstRunStep.WELCOME, FirstRunStep.THEME, FirstRunStep.WEEK, FirstRunStep.REMINDERS, FirstRunStep.AUTO_BACKUP)

/**
 * First-launch flow: name (optional), appearance, week start, reminders, then a short skippable tour.
 * Every answer is saved as it is given and can be changed later in Settings.
 *
 * @param onFinished called once when the flow ends (finished or skipped); [startFirstHabit] is true
 *   when the person chose to plant a habit straight away.
 */
@Composable
fun FirstRunFlow(
    viewModel: DayseedViewModel,
    currentThemeMode: ThemeModeOption,
    onRestoreBackup: () -> Unit,
    onFinished: (startFirstHabit: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val stepIndex by viewModel.firstRunStep.collectAsState()
    fun setStep(i: Int) = viewModel.setFirstRunStep(i.coerceIn(0, FirstRunStep.entries.size - 1))
    var nameText by rememberSaveable { mutableStateOf("") }
    var weekStart by rememberSaveable { mutableStateOf(localeWeekStartSuggestion().name) }
    var reminderNote by rememberSaveable { mutableStateOf<String?>(null) }
    val steps = FirstRunStep.entries
    val step = steps[stepIndex]

    fun saveName() {
        val cleaned = cleanDisplayName(nameText)
        if (cleaned.isNotEmpty()) viewModel.repository.setSettingSync(DISPLAY_NAME_SETTING, "STRING", cleaned)
    }
    fun saveWeekStart() {
        viewModel.repository.setSettingSync("week_start", "ENUM", weekStart)
    }
    fun finish(startHabit: Boolean) {
        saveName(); saveWeekStart()
        onFinished(startHabit)
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        reminderNote = if (granted) "Reminders are on." else "Reminders are off. You can turn them on later in Settings."
    }

    BackHandler(enabled = stepIndex > 0) { setStep(stepIndex - 1) }

    // A plain Box does not set the text colour, which left unstyled text dark-on-dark in dark mode.
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground
    ) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("first_run_flow")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DayseedSpacing.ScreenHorizontal, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StepDots(current = stepIndex, total = steps.size, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { finish(false) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("first_run_skip_btn")
                ) { Text(if (step in SETUP_STEPS) "Skip setup" else "Skip tour") }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = DayseedSpacing.ScreenHorizontal, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (step) {
                    FirstRunStep.WELCOME -> {
                        DayseedOpeningBrandLockup(
                            emblemSize = 64.dp, showMotto = false,
                            modifier = Modifier.fillMaxWidth()
                        )
                        StepTitle("Welcome", "Evergrove is a calm, private place for your habits and moments. Everything stays on this phone.")
                        OutlinedTextField(
                            value = nameText,
                            onValueChange = { nameText = it.take(DISPLAY_NAME_MAX_LENGTH) },
                            label = { Text("What should we call you? (optional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { saveName(); setStep(stepIndex + 1) }),
                            modifier = Modifier.fillMaxWidth().testTag("first_run_name_input")
                        )
                        Text(
                            "Used only for your greeting. You can change or remove it in Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onRestoreBackup,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("first_run_restore_btn")
                        ) { Text("Moving from another phone? Restore a backup") }
                    }
                    FirstRunStep.THEME -> {
                        StepTitle("Choose your look", "Pick how Evergrove looks. It changes right away, and Settings has more options.")
                        val choices = listOf(
                            ThemeModeOption.BOTANICAL_SYSTEM to "Soft colours and artwork that follow the time of day. Recommended.",
                            ThemeModeOption.LIGHT to "Plain and bright.",
                            ThemeModeOption.DARK to "Plain and dark, easy on the eyes at night.",
                            ThemeModeOption.SYSTEM to "Match your phone's light or dark setting."
                        )
                        choices.forEach { (mode, caption) ->
                            ChoiceCard(
                                leading = { ThemeSwatch(mode) },
                                title = if (mode == ThemeModeOption.BOTANICAL_SYSTEM) "Time of day" else mode.label,
                                caption = caption,
                                selected = currentThemeMode == mode,
                                tag = "first_run_theme_${mode.settingValue.lowercase()}",
                                onSelect = {
                                    viewModel.repository.setSettingSync("theme_mode", "ENUM", mode.settingValue)
                                    runCatching { NotificationStyle.rememberTheme(context, mode) }
                                }
                            )
                        }
                    }
                    FirstRunStep.WEEK -> {
                        StepTitle("When does your week start?", "Weekly goals and the weekly view begin on this day.")
                        listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY).forEach { day ->
                            ChoiceCard(
                                title = day.name.lowercase().replaceFirstChar { it.uppercase() },
                                caption = null,
                                selected = weekStart == day.name,
                                tag = "first_run_week_${day.name.lowercase()}",
                                onSelect = { weekStart = day.name }
                            )
                        }
                    }
                    FirstRunStep.REMINDERS -> {
                        StepTitle("Gentle reminders?", "Evergrove can nudge you about the habits you choose, at times you pick for each habit. Nothing is sent anywhere; it all happens on this phone.")
                        val granted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                            context, Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        val note = reminderNote ?: if (granted) "Reminders are on." else null
                        note?.let {
                            Text(
                                it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("first_run_reminder_status")
                            )
                        }
                        if (!granted && note == null) {
                            DayseedPrimaryButton(
                                text = "Turn on reminders",
                                onClick = {
                                    viewModel.repository.setSettingSync("notification_permission_asked", "ENUM", "true")
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                modifier = Modifier.fillMaxWidth().testTag("first_run_reminders_allow_btn")
                            )
                        }
                    }
                    FirstRunStep.AUTO_BACKUP -> {
                        StepTitle("Keep a safety copy?", "Evergrove can save a backup file into a folder you choose, about once a day, whenever you open the app. You can skip this and back up by hand later in Settings.")
                        val settings by viewModel.appSettings.collectAsState()
                        AutoBackupControls(
                            viewModel = viewModel,
                            enabled = settings[AutoBackupManager.KEY_ENABLED]?.valueText == "true",
                            folderUri = settings[AutoBackupManager.KEY_FOLDER]?.valueText.orEmpty(),
                            status = settings[AutoBackupManager.KEY_LAST_STATUS]?.valueText.orEmpty(),
                            showBackUpNow = false
                        )
                    }
                    FirstRunStep.TOUR -> {
                        StepTitle("How Evergrove works", "Three things to know. You can read this again any time in Settings.")
                        TourList()
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DayseedSpacing.ScreenHorizontal, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (stepIndex > 0) {
                    DayseedSecondaryButton(
                        text = "Back", onClick = { setStep(stepIndex - 1) },
                        modifier = Modifier.testTag("first_run_back_btn")
                    )
                }
                if (step == FirstRunStep.TOUR) {
                    DayseedPrimaryButton(
                        text = "Plant a habit", icon = Icons.Default.Add,
                        onClick = { finish(true) },
                        modifier = Modifier.weight(1f).testTag("first_run_finish_btn")
                    )
                } else {
                    DayseedPrimaryButton(
                        text = if (step == FirstRunStep.REMINDERS || step == FirstRunStep.AUTO_BACKUP) "Continue" else "Next",
                        onClick = {
                            if (step == FirstRunStep.WELCOME) saveName()
                            if (step == FirstRunStep.WEEK) saveWeekStart()
                            setStep(stepIndex + 1)
                        },
                        modifier = Modifier.weight(1f).testTag("first_run_next_btn")
                    )
                }
            }
        }
    }
    }
}

/** The three tour cards on their own, for Settings > How Dayseed works. */
@Composable
fun HowDayseedWorksPanel() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.testTag("how_dayseed_works_panel")) {
        Text("How Evergrove works", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.dayseedHeading())
        TourList()
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StepTitle(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.dayseedHeading()
        )
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StepDots(current: Int, total: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.semantics { contentDescription = "Step ${current + 1} of $total" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(total) { i ->
            Box(
                modifier = Modifier
                    .size(width = if (i == current) 22.dp else 8.dp, height = 8.dp)
                    .clip(CircleShape)
                    .background(
                        if (i == current) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    )
            )
        }
    }
}

@Composable
private fun ChoiceCard(title: String, caption: String?, selected: Boolean, tag: String, onSelect: () -> Unit, leading: (@Composable () -> Unit)? = null) {
    Card(
        shape = DayseedShapes.Card,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leading != null) {
                leading()
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (caption != null) {
                    Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** The three tour points in one compact card so they fit a small screen without scrolling. */
@Composable
private fun TourList() {
    val items = listOf(
        Triple(Icons.Default.Add, "Tap + to log", "Once you have a habit, tap + on its row to mark it done or add an amount. An Undo appears for a few seconds."),
        Triple(Icons.Default.Eco, "Streaks grow your Grove", "Keep a habit going and a little tree grows. Rest days never punish you."),
        Triple(Icons.Default.Book, "Note how it felt", "Add a short journal note with a mood from the Journal tab. Tap a mood there to see the days you felt it.")
    )
    Card(
        shape = DayseedShapes.Card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("tour_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            items.forEachIndexed { i, (icon, title, body) ->
                Row(modifier = Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.dayseedHeading())
                        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (i < items.lastIndex) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
        }
    }
}

/** A small picture of what each appearance looks like, so the choice is seen and not only read. */
@Composable
private fun ThemeSwatch(mode: ThemeModeOption) {
    val light = androidx.compose.ui.graphics.Color(0xFFF7F5EE)
    val dark = androidx.compose.ui.graphics.Color(0xFF16201A)
    val green = androidx.compose.ui.graphics.Color(0xFF286143)
    val mint = androidx.compose.ui.graphics.Color(0xFF8FC9A3)
    val sky = androidx.compose.ui.graphics.Color(0xFFDDEBE0)
    val brush = when (mode) {
        ThemeModeOption.LIGHT -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(light, light))
        ThemeModeOption.DARK -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(dark, dark))
        ThemeModeOption.SYSTEM -> androidx.compose.ui.graphics.Brush.linearGradient(0.5f to light, 0.5f to dark)
        else -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(sky, light, androidx.compose.ui.graphics.Color(0xFFE9DFC8), dark))
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .background(brush)
            .androidx_border(),
        contentAlignment = Alignment.BottomEnd
    ) {
        Box(
            modifier = Modifier
                .padding(6.dp)
                .size(14.dp)
                .clip(CircleShape)
                .background(if (mode == ThemeModeOption.DARK) mint else green)
        )
    }
}

private fun Modifier.androidx_border(): Modifier = this.then(
    Modifier.border(1.dp, androidx.compose.ui.graphics.Color(0x33000000), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
)

/** Switch, folder and status for automatic backup; shared by the first-run flow and Settings. */
@Composable
fun AutoBackupControls(
    viewModel: DayseedViewModel,
    enabled: Boolean,
    folderUri: String,
    status: String,
    showBackUpNow: Boolean
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.enableAutoBackup(uri.toString())
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("auto_backup_controls")) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Back up automatically", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(
                checked = enabled,
                onCheckedChange = { on ->
                    if (!on) viewModel.disableAutoBackup()
                    else if (folderUri.isBlank()) picker.launch(null)
                    else viewModel.enableAutoBackup(folderUri)
                },
                modifier = Modifier.testTag("auto_backup_switch")
            )
        }
        Text(
            "Folder: ${AutoBackupManager.folderLabel(folderUri.ifBlank { null })}",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("auto_backup_folder_text")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DayseedSecondaryButton(
                text = if (folderUri.isBlank()) "Choose folder" else "Change folder",
                onClick = { picker.launch(null) },
                modifier = Modifier.testTag("auto_backup_choose_btn")
            )
            if (showBackUpNow && folderUri.isNotBlank()) {
                DayseedSecondaryButton(text = "Back up now", onClick = { viewModel.backUpNow() }, modifier = Modifier.testTag("auto_backup_now_btn"))
            }
        }
        if (status.isNotBlank()) {
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("auto_backup_status_text"))
        }
        Text(
            "Backup files are readable copies of your habits and journal. Choose a folder only you can open.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
