package com.nurababy.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nurababy.app.R
import com.nurababy.app.data.BabyEntity
import com.nurababy.app.data.CareRecordEntity
import com.nurababy.app.data.CareType
import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType
import com.nurababy.app.data.credit.CreditApi
import com.nurababy.app.notification.ReminderScheduler
import com.nurababy.app.notification.ReminderSettings
import com.nurababy.app.notification.SleepTimerNotifier
import com.nurababy.app.prediction.SleepPredictor
import com.nurababy.app.prediction.SleepSuggestion
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.delay

private enum class AppTab(val label: Int) {
    HOME(R.string.tab_today),
    INSIGHTS(R.string.tab_trends),
    PROFILE(R.string.tab_baby)
}

@Composable
fun NuraBabyApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val creditState by viewModel.creditState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableStateOf(AppTab.HOME) }
    var showBabyEditor by remember { mutableStateOf(false) }
    var showSleepEditor by remember { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<SleepRecordEntity?>(null) }
    var careEditorType by remember { mutableStateOf<CareType?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isForeground by remember { mutableStateOf(false) }
    val activeRecord = state.records.firstOrNull { it.endedAt == null }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val reminderSettings = remember { ReminderSettings(context) }
    var reminderEnabled by remember { mutableStateOf(reminderSettings.isEnabled()) }
    var canPostNotifications by remember {
        mutableStateOf(SleepTimerNotifier.canPostNotifications(context))
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> canPostNotifications = granted }
    val requestNotificationPermission = {
        if (!canPostNotifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(activeRecord?.id, canPostNotifications) {
        SleepTimerNotifier.sync(context, activeRecord, state.baby?.name)
    }
    // Doc 17.5: re-arm the "next sleep in 30 minutes" reminder whenever the records or the
    // reminder switch change, so the job always tracks the latest prediction.
    LaunchedEffect(state.records, state.baby?.birthDate, reminderEnabled, isForeground) {
        if (!isForeground) return@LaunchedEffect
        ReminderScheduler.reschedule(context, reminderEnabled)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isForeground = event == Lifecycle.Event.ON_RESUME
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(activeRecord?.id, isForeground) {
        if (!isForeground) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            delay(if (activeRecord != null) 1_000L else 30_000L)
        }
    }
    val messageText = message?.let { stringResource(it.textRes) }
    val undoLabel = stringResource(R.string.undo)
    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        val canUndo = current.undoRecordId != null || current.undoCareId != null
        val result = snackbarHostState.showSnackbar(
            message = messageText ?: return@LaunchedEffect,
            actionLabel = if (canUndo) undoLabel else null,
            duration = if (canUndo) SnackbarDuration.Long else SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            val sleepId = current.undoRecordId
            val careId = current.undoCareId
            when {
                sleepId != null -> viewModel.restoreSleep(sleepId)
                careId != null -> viewModel.restoreCare(careId)
            }
        }
        viewModel.clearMessage()
    }

    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) NuraDarkColorScheme else NuraLightColorScheme
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar {
                    AppTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = {
                                selectedTab = tab
                            },
                            icon = {
                                val icon = when (tab) {
                                    AppTab.HOME -> Icons.Default.Home
                                    AppTab.INSIGHTS -> Icons.Default.Star
                                    AppTab.PROFILE -> Icons.Default.Person
                                }
                                Icon(icon, contentDescription = stringResource(tab.label))
                            },
                            label = { Text(stringResource(tab.label)) }
                        )
                    }
                }
            }
        ) { padding ->
            when {
                state.isLoading -> Column(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) { Text(stringResource(R.string.loading)) }

                state.baby == null -> BabyProfileDialog(
                    baby = null,
                    onDismiss = {},
                    onSave = { name, birthDate -> viewModel.saveBaby(name, birthDate) }
                )

                selectedTab == AppTab.INSIGHTS -> InsightsScreen(
                    modifier = Modifier.padding(padding),
                    baby = checkNotNull(state.baby),
                    records = state.records,
                    careRecords = state.careRecords,
                    now = now,
                    onAdd = { showSleepEditor = true },
                    onEdit = { editingRecord = it },
                    onDelete = { viewModel.deleteSleep(it.id) }
                )

                selectedTab == AppTab.PROFILE -> ProfileScreen(
                    modifier = Modifier.padding(padding),
                    baby = checkNotNull(state.baby),
                    account = account,
                    syncStatus = syncStatus,
                    reminderEnabled = reminderEnabled,
                    notificationsAllowed = canPostNotifications,
                    signInAvailable = viewModel.isSignInAvailable,
                    onSignIn = { viewModel.signIn(context) },
                    onSignOut = { viewModel.signOut() },
                    onSyncNow = { viewModel.syncNow() },
                    onReminderChange = { enabled ->
                        reminderEnabled = enabled
                        reminderSettings.setEnabled(enabled)
                        // Doc 17.5: ask for POST_NOTIFICATIONS when the user turns reminders on,
                        // so the reminder is not silently dropped by the permission check.
                        if (enabled) requestNotificationPermission()
                    },
                    onEdit = { showBabyEditor = true }
                )

                selectedTab == AppTab.HOME -> HomeScreen(
                    modifier = Modifier.padding(padding),
                    baby = checkNotNull(state.baby),
                    records = state.records,
                    careRecords = state.careRecords,
                    activeRecord = activeRecord,
                    now = now,
                    onStartSleep = {
                        requestNotificationPermission()
                        viewModel.startSleep(checkNotNull(state.baby).id)
                    },
                    onEndSleep = { viewModel.endSleep() },
                    onStartNightWake = {
                        requestNotificationPermission()
                        viewModel.startNightWake(checkNotNull(state.baby).id)
                    },
                    onAddManual = { showSleepEditor = true },
                    onAddCare = { careEditorType = it },
                    onDeleteCare = { viewModel.deleteCare(it) },
                    credits = creditState.credits,
                    onOpenAi = {
                        viewModel.refreshCredits()
                        showAiDialog = true
                    }
                )
            }
        }
    }

    if (showBabyEditor && state.baby != null) {
        BabyProfileDialog(
            baby = state.baby,
            onDismiss = { showBabyEditor = false },
            onSave = { name, birthDate ->
                viewModel.saveBaby(name, birthDate)
                showBabyEditor = false
                selectedTab = AppTab.HOME
            }
        )
    }
    if (showSleepEditor) {
        SleepEditorDialog(
            existing = null,
            onDismiss = { showSleepEditor = false },
            onSave = { start, end ->
                viewModel.saveSleep(checkNotNull(state.baby).id, null, start, end)
                showSleepEditor = false
            }
        )
    }
    editingRecord?.let { record ->
        SleepEditorDialog(
            existing = record,
            onDismiss = { editingRecord = null },
            onSave = { start, end ->
                viewModel.saveSleep(record.babyId, record.id, start, end)
                editingRecord = null
            }
        )
    }
    careEditorType?.let { initialType ->
        CareEditorDialog(
            initialType = initialType,
            onDismiss = { careEditorType = null },
            onSave = { type, at, value, unit, note ->
                viewModel.addCare(checkNotNull(state.baby).id, type, at, value, unit, note)
                careEditorType = null
            }
        )
    }
    if (showAiDialog) {
        AiAssistantDialog(
            state = creditState,
            onDismiss = {
                showAiDialog = false
                viewModel.clearAiAnswer()
            },
            onAsk = { question -> viewModel.askAi(question) }
        )
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier,
    baby: BabyEntity,
    records: List<SleepRecordEntity>,
    careRecords: List<CareRecordEntity>,
    activeRecord: SleepRecordEntity?,
    now: Long,
    onStartSleep: () -> Unit,
    onEndSleep: () -> Unit,
    onStartNightWake: () -> Unit,
    onAddManual: () -> Unit,
    onAddCare: (CareType) -> Unit,
    onDeleteCare: (String) -> Unit,
    credits: Int?,
    onOpenAi: () -> Unit
) {
    val suggestion = remember(baby.birthDate, records, now / 60_000L) {
        runCatching {
            SleepPredictor.suggest(
                birthDate = LocalDate.parse(baby.birthDate),
                records = records,
                now = now
            )
        }.getOrNull()
    }
    val todayCare = remember(careRecords, now / 60_000L) {
        careRecordsForDay(careRecords, now.toLocalDate()).sortedByDescending { it.startedAt }
    }
    val todaySleep = remember(records, now / 60_000L) {
        calculateTodaySleep(records, now)
    }
    val todayNapCount = remember(records, now / 60_000L) {
        records.count {
            it.type == SleepType.NAP && it.endedAt != null &&
                it.startedAt.toLocalDate() == now.toLocalDate()
        }
    }
    // Sleep and care records interleaved by start time so the timeline reads chronologically.
    val timelineItems = remember(records, todayCare) {
        val sleeps = records.take(6).map { TimelineEntry.Sleep(it) }
        val cares = todayCare.map { TimelineEntry.Care(it) }
        (sleeps + cares).sortedByDescending { it.startedAt }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(baby.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.baby_age, babyAgeLabel(baby.birthDate)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            CoreStatusCard(
                activeRecord = activeRecord,
                suggestion = suggestion,
                now = now,
                onStartSleep = onStartSleep,
                onEndSleep = onEndSleep,
                onStartNightWake = onStartNightWake,
                onAddManual = onAddManual
            )
        }
        item {
            TodaySummaryCard(todaySleep = todaySleep, napCount = todayNapCount)
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionButton(
                    icon = Icons.Default.LocalDrink,
                    label = stringResource(R.string.quick_feeding),
                    onClick = { onAddCare(CareType.FEEDING) },
                    modifier = Modifier.weight(1f)
                )
                QuickActionButton(
                    icon = Icons.Default.Face,
                    label = stringResource(R.string.quick_care),
                    onClick = { onAddCare(CareType.DIAPER) },
                    modifier = Modifier.weight(1f)
                )
                QuickActionButton(
                    icon = Icons.Default.Add,
                    label = stringResource(R.string.add_sleep),
                    onClick = onAddManual,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            AiAssistantEntryCard(credits = credits, onOpen = onOpenAi)
        }

        item {
            Text(
                stringResource(R.string.today_timeline),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (records.isEmpty() && todayCare.isEmpty()) {
            item { EmptyTimelineHint(onAddManual = onAddManual) }
        } else {
            items(timelineItems, key = { it.key }) { entry ->
                when (entry) {
                    is TimelineEntry.Sleep -> TimelineRow(record = entry.record, now = now)
                    is TimelineEntry.Care -> CareRecordRow(
                        record = entry.record,
                        onDelete = { onDeleteCare(entry.record.id) }
                    )
                }
            }
        }
    }
}

/**
 * The hero card of Home (doc 4.2): how long the baby has been awake, the next sleep window and
 * the single primary action. Everything else on the screen is secondary.
 */
@Composable
private fun CoreStatusCard(
    activeRecord: SleepRecordEntity?,
    suggestion: SleepSuggestion?,
    now: Long,
    onStartSleep: () -> Unit,
    onEndSleep: () -> Unit,
    onStartNightWake: () -> Unit,
    onAddManual: () -> Unit
) {
    val nightAwake = activeRecord?.type == SleepType.NIGHT_WAKE
    val sleeping = activeRecord != null && !nightAwake
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (sleeping || nightAwake) {
                Text(
                    text = stringResource(if (sleeping) R.string.sleeping_now else R.string.awake_at_night),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = formatDuration(now - activeRecord!!.startedAt),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold
                )
            } else {
                val awakeMinutes = suggestion?.awakeMinutes
                if (awakeMinutes != null) {
                    Text(
                        text = stringResource(R.string.awake_for, formatDuration(awakeMinutes * 60_000L)),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = stringResource(R.string.what_now),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                NextSleepLine(suggestion = suggestion, now = now)
            }
            PrimarySleepButton(
                sleeping = sleeping,
                nightAwake = nightAwake,
                onClick = if (sleeping) onEndSleep else onStartSleep
            )
            CoreSecondaryActions(
                sleeping = sleeping,
                onStartNightWake = onStartNightWake,
                onAddManual = onAddManual
            )
        }
    }
}

@Composable
private fun PrimarySleepButton(sleeping: Boolean, nightAwake: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.onPrimary,
            contentColor = MaterialTheme.colorScheme.primary
        )
    ) {
        Text(
            text = stringResource(
                when {
                    sleeping -> R.string.end_sleep
                    nightAwake -> R.string.back_to_sleep
                    else -> R.string.start_sleep
                }
            ),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun CoreSecondaryActions(
    sleeping: Boolean,
    onStartNightWake: () -> Unit,
    onAddManual: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (sleeping) {
            CoreSecondaryButton(R.string.night_wake, onStartNightWake, Modifier.weight(1f))
        }
        CoreSecondaryButton(R.string.add_sleep, onAddManual, Modifier.weight(1f))
    }
}

@Composable
private fun CoreSecondaryButton(label: Int, onClick: () -> Unit, modifier: Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Text(stringResource(label))
    }
}


/** One row of today's timeline: either a sleep record or a care record. */
private sealed interface TimelineEntry {
    val startedAt: Long
    val key: String

    data class Sleep(val record: SleepRecordEntity) : TimelineEntry {
        override val startedAt: Long get() = record.startedAt
        override val key: String get() = "s-${record.id}"
    }

    data class Care(val record: CareRecordEntity) : TimelineEntry {
        override val startedAt: Long get() = record.startedAt
        override val key: String get() = "c-${record.id}"
    }
}

/** Friendly empty state for the timeline: a hint plus a shortcut to add the first record. */
@Composable
private fun EmptyTimelineHint(onAddManual: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.empty_timeline_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.empty_timeline_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onAddManual,
                modifier = Modifier.heightIn(min = 56.dp)
            ) {
                Text(stringResource(R.string.add_sleep))
            }
        }
    }
}

/** Next sleep window plus the countdown that Napper users keep quoting as the core value. */
@Composable
private fun NextSleepLine(suggestion: SleepSuggestion?, now: Long) {
    if (suggestion == null) return
    val earliest = suggestion.earliestStart
    val latest = suggestion.latestStart
    if (earliest == null || latest == null) {
        Text(
            text = stringResource(
                R.string.next_sleep_reference,
                formatDuration(suggestion.wakeWindow.minMinutes * 60_000L),
                formatDuration(suggestion.wakeWindow.maxMinutes * 60_000L)
            ),
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.titleMedium
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.suggestion_window, earliest.toClockTime(), latest.toClockTime()),
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        val remaining = earliest - now
        Text(
            text = when {
                remaining > 0 -> stringResource(R.string.next_sleep_in, formatDuration(remaining))
                now <= latest -> stringResource(R.string.next_sleep_due)
                else -> stringResource(R.string.next_sleep_overdue)
            },
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.titleMedium
        )
        // Progress through the wake window: 0% at the last wake-up, 100% at the latest start.
        val awakeMinutes = suggestion.awakeMinutes ?: 0
        val span = (suggestion.wakeWindow.maxMinutes - suggestion.wakeWindow.minMinutes)
            .coerceAtLeast(1)
        val progress = ((awakeMinutes - suggestion.wakeWindow.minMinutes).toFloat() / span)
            .coerceIn(0f, 1f)
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = MaterialTheme.colorScheme.onPrimary,
            trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.3f)
        )
    }
}

@Composable
private fun TodaySummaryCard(todaySleep: Long, napCount: Int) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Row(
            modifier = Modifier.padding(18.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.today_summary_sleep), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    formatDuration(todaySleep),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.today_summary_naps, napCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** One compact line in today's timeline: time range, type and duration. */
/** Entry point to the AI assistant on Home: one compact row showing the remaining credits. */
@Composable
private fun AiAssistantEntryCard(credits: Int?, onOpen: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.ai_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(R.string.ai_entry),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (credits == null) "" else {
                    if (credits > 0) stringResource(R.string.ai_credits, credits)
                    else stringResource(R.string.ai_credits_none)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/** The AI assistant dialog: one question, one answer, credits shown and charged per answer. */
@Composable
private fun AiAssistantDialog(
    state: CreditState,
    onDismiss: () -> Unit,
    onAsk: (String) -> Unit
) {
    var question by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = state.credits?.let { stringResource(R.string.ai_credits, it) }
                        ?: stringResource(R.string.ai_credits_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.ai_cost_note, CreditApi.AI_ANSWER_COST),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text(stringResource(R.string.ai_ask_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.asking
                )
                if (state.asking) {
                    Text(stringResource(R.string.ai_asking), style = MaterialTheme.typography.bodyMedium)
                }
                state.answer?.let { answer ->
                    Text(answer, style = MaterialTheme.typography.bodyMedium)
                }
                if (state.insufficient) {
                    Text(
                        text = stringResource(R.string.ai_insufficient),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                state.error?.let { error ->
                    Text(
                        text = if (error == "session_expired") {
                            stringResource(R.string.sync_session_expired)
                        } else {
                            stringResource(R.string.ai_error)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    text = stringResource(R.string.ai_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAsk(question)
                    question = ""
                },
                enabled = !state.asking && question.isNotBlank()
            ) { Text(stringResource(R.string.ai_send)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}


@Composable
private fun TimelineRow(record: SleepRecordEntity, now: Long) {
    val end = record.endedAt ?: now
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${record.startedAt.toClockTime()} – ${end.toClockTime()}",
            style = MaterialTheme.typography.bodyMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(
                    when (record.type) {
                        SleepType.NAP -> R.string.sleep_type_nap
                        SleepType.NIGHT_SLEEP -> R.string.sleep_type_night_sleep
                        SleepType.NIGHT_WAKE -> R.string.sleep_type_night_wake
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatDuration(end - record.startedAt),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun SleepRecordCard(
    record: SleepRecordEntity,
    now: Long,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(record.startedAt.toDateLabel(), style = MaterialTheme.typography.labelLarge)
                Text(
                    text = stringResource(record.type.labelRes()),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = if (record.endedAt == null) {
                    "${record.startedAt.toClockTime()} 路 ${stringResource(R.string.in_progress, formatDuration(now - record.startedAt))}"
                } else {
                    "${record.startedAt.toClockTime()} 鈥?${record.endedAt.toClockTime()} 路 " +
                        formatDuration(record.endedAt - record.startedAt)
                },
                style = MaterialTheme.typography.titleMedium
            )
            if (onEdit != null || onDelete != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    onEdit?.let { TextButton(onClick = it) { Text(stringResource(R.string.edit)) } }
                    onDelete?.let { TextButton(onClick = it) { Text(stringResource(R.string.delete)) } }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    modifier: Modifier,
    baby: BabyEntity,
    account: AccountState,
    syncStatus: SyncStatus,
    reminderEnabled: Boolean,
    notificationsAllowed: Boolean,
    signInAvailable: Boolean,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onReminderChange: (Boolean) -> Unit,
    onEdit: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(stringResource(R.string.baby_profile), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(baby.name, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.date_of_birth, formatBirthDate(baby.birthDate)))
                Text(stringResource(R.string.age_label, babyAgeLabel(baby.birthDate)))
            }
        }
        OutlinedButton(
            onClick = onEdit,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Text(stringResource(R.string.edit_profile))
        }
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.account_title),
                    style = MaterialTheme.typography.titleMedium
                )
                if (account.isSignedIn) {
                    Text(
                        text = stringResource(
                            R.string.account_signed_in_as,
                            account.displayName?.takeIf { it.isNotBlank() } ?: account.uid.orEmpty()
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(R.string.account_cloud_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = stringResource(R.string.account_signed_out_note),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        if (account.isSignedIn) {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text(stringResource(R.string.sign_out))
            }
        } else {
            Button(
                onClick = onSignIn,
                enabled = signInAvailable,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text(stringResource(R.string.sign_in_with_google))
            }
            if (!signInAvailable) {
                Text(
                    text = stringResource(R.string.account_sign_in_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SyncCard(
            account = account,
            status = syncStatus,
            onSyncNow = onSyncNow
        )
        ReminderCard(
            enabled = reminderEnabled,
            notificationsAllowed = notificationsAllowed,
            onChange = onReminderChange
        )
        Text(stringResource(R.string.local_storage_note), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SyncCard(
    account: AccountState,
    status: SyncStatus,
    onSyncNow: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.sync_title),
                style = MaterialTheme.typography.titleMedium
            )
            if (!account.isSignedIn) {
                Text(
                    text = stringResource(R.string.sync_sign_in_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }
            Text(
                text = if (status.syncing) {
                    stringResource(R.string.sync_in_progress)
                } else if (status.lastSyncedAt != null) {
                    stringResource(R.string.sync_last_at, formatSyncTime(status.lastSyncedAt))
                } else {
                    stringResource(R.string.sync_never)
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = if (status.pendingCount > 0) {
                    stringResource(R.string.sync_pending_count, status.pendingCount)
                } else {
                    stringResource(R.string.sync_pending_none)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            status.failedReason?.let { reason ->
                Text(
                    text = if (reason == "session_expired") {
                        stringResource(R.string.sync_session_expired)
                    } else {
                        stringResource(R.string.sync_failed, reason)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            OutlinedButton(
                onClick = onSyncNow,
                enabled = !status.syncing,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text(stringResource(R.string.sync_now))
            }
        }
    }
}

/** "Nap reminders" switch (development doc 17.5). */
@Composable
private fun ReminderCard(
    enabled: Boolean,
    notificationsAllowed: Boolean,
    onChange: (Boolean) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.reminder_setting_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.reminder_setting_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = enabled, onCheckedChange = onChange)
            }
            if (enabled && !notificationsAllowed) {
                Text(
                    text = stringResource(R.string.reminder_permission_needed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}


@Composable
private fun BabyProfileDialog(
    baby: BabyEntity?,
    onDismiss: () -> Unit,
    onSave: (String, LocalDate) -> Unit
) {
    var name by remember(baby?.id) { mutableStateOf(baby?.name.orEmpty()) }
    var birthDate by remember(baby?.id) { mutableStateOf(baby?.birthDate ?: LocalDate.now().toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    val futureBirthDate = stringResource(R.string.error_birth_date_in_future)
    val nicknameRequired = stringResource(R.string.error_nickname_required)
    val invalidBirthDate = stringResource(R.string.error_invalid_birth_date)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (baby == null) R.string.create_baby_profile else R.string.edit_baby_profile
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.on_device_setup_note))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text(stringResource(R.string.baby_nickname)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = birthDate,
                    onValueChange = { birthDate = it; error = null },
                    label = { Text(stringResource(R.string.birth_date_format)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    val parsedDate = LocalDate.parse(birthDate)
                    when {
                        parsedDate.isAfter(LocalDate.now()) -> error = futureBirthDate
                        name.trim().isEmpty() -> error = nicknameRequired
                        else -> onSave(name, parsedDate)
                    }
                } catch (_: DateTimeException) {
                    error = invalidBirthDate
                }
            }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            if (baby != null) TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun SleepEditorDialog(
    existing: SleepRecordEntity?,
    onDismiss: () -> Unit,
    onSave: (Long, Long) -> Unit
) {
    val currentTime = remember { System.currentTimeMillis() }
    var startedAt by remember(existing?.id) {
        mutableStateOf((existing?.startedAt ?: currentTime - 60 * 60 * 1_000).toLocalDateTimeInput())
    }
    var endedAt by remember(existing?.id) {
        mutableStateOf((existing?.endedAt ?: currentTime).toLocalDateTimeInput())
    }
    var error by remember { mutableStateOf<String?>(null) }
    val endAfterStart = stringResource(R.string.error_end_before_start)
    val invalidDateTime = stringResource(R.string.error_invalid_datetime)
    val endInFuture = stringResource(R.string.error_end_in_future)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (existing == null) R.string.add_past_sleep else R.string.edit_sleep))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.local_time_format))
                OutlinedTextField(
                    value = startedAt,
                    onValueChange = { startedAt = it; error = null },
                    label = { Text(stringResource(R.string.start_time)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = endedAt,
                    onValueChange = { endedAt = it; error = null },
                    label = { Text(stringResource(R.string.end_time)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    val start = LocalDateTime.parse(startedAt, inputDateTimeFormatter)
                        .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    val end = LocalDateTime.parse(endedAt, inputDateTimeFormatter)
                        .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    if (end <= start) error = endAfterStart
                    else if (end > System.currentTimeMillis()) error = endInFuture
                    else onSave(start, end)
                } catch (_: DateTimeException) {
                    error = invalidDateTime
                }
            }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun NextSleepCard(suggestion: SleepSuggestion) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.suggestion_title),
                style = MaterialTheme.typography.titleMedium
            )
            val earliest = suggestion.earliestStart
            val latest = suggestion.latestStart
            if (earliest != null && latest != null) {
                Text(
                    text = stringResource(
                        R.string.suggestion_window,
                        earliest.toClockTime(),
                        latest.toClockTime()
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            val awakeMinutes = suggestion.awakeMinutes
            Text(
                text = if (awakeMinutes != null) {
                    stringResource(
                        R.string.suggestion_awake,
                        formatDuration(awakeMinutes * 60_000L),
                        formatDuration(suggestion.wakeWindow.minMinutes * 60_000L),
                        formatDuration(suggestion.wakeWindow.maxMinutes * 60_000L)
                    )
                } else {
                    stringResource(
                        R.string.suggestion_window_only,
                        formatDuration(suggestion.wakeWindow.minMinutes * 60_000L),
                        formatDuration(suggestion.wakeWindow.maxMinutes * 60_000L)
                    )
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = stringResource(
                    R.string.suggestion_confidence,
                    stringResource(suggestion.confidence.labelRes())
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = if (suggestion.daysOfData > 0) {
                    stringResource(R.string.suggestion_basis_recent, suggestion.daysOfData)
                } else {
                    stringResource(R.string.suggestion_basis_rules_only)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.suggestion_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
/**
 * Insights tab (doc 4.2): trends with a 7/30 day toggle, a calendar filter entry and the full
 * record list entry. Records + Schedule from the old 5 tab layout are merged here.
 */
@Composable
private fun InsightsScreen(
    modifier: Modifier,
    baby: BabyEntity,
    records: List<SleepRecordEntity>,
    careRecords: List<CareRecordEntity>,
    now: Long,
    onAdd: () -> Unit,
    onEdit: (SleepRecordEntity) -> Unit,
    onDelete: (SleepRecordEntity) -> Unit
) {
    var range by remember { mutableStateOf(TrendRange.WEEK) }
    var showCalendar by remember { mutableStateOf(false) }
    var showAllRecords by remember { mutableStateOf(false) }
    val minuteBucket = now / 60_000L
    val today = remember(minuteBucket) { now.toLocalDate() }
    val summaries = remember(records, range, today, minuteBucket) {
        dailySummaries(records, lastDays(today, range.days), now)
    }
    val totalSleepMinutes = summaries.sumOf { it.sleepMinutes }
    val totalNaps = summaries.sumOf { it.napCount }
    val totalNightWakes = summaries.sumOf { it.nightWakeCount }
    val maxSleep = summaries.maxOfOrNull { it.sleepMinutes }?.coerceAtLeast(1) ?: 1

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp)
    ) {
        item {
            Text(
                stringResource(R.string.tab_trends),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RangeButton(
                    label = stringResource(R.string.trends_range_week),
                    selected = range == TrendRange.WEEK,
                    onClick = { range = TrendRange.WEEK }
                )
                RangeButton(
                    label = stringResource(R.string.trends_range_month),
                    selected = range == TrendRange.MONTH,
                    onClick = { range = TrendRange.MONTH }
                )
            }
        }
        item { TrendSummaryCard(totalSleepMinutes, totalNaps, totalNightWakes) }
        item { TrendChartCard(summaries, maxSleep, range) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showCalendar = !showCalendar },
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                ) { Text(stringResource(R.string.records_calendar)) }
                OutlinedButton(
                    onClick = { showAllRecords = !showAllRecords },
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                ) { Text(stringResource(R.string.records_all)) }
            }
        }
        if (showAllRecords) {
            item {
                OutlinedButton(
                    onClick = onAdd,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) { Text(stringResource(R.string.add_sleep)) }
            }
            items(records, key = { "rec-${it.id}" }) { record ->
                SleepRecordCard(
                    record = record,
                    now = now,
                    onEdit = { onEdit(record) },
                    onDelete = { onDelete(record) }
                )
            }
        }
    }
    if (showCalendar) {
        CalendarDialog(records = records, today = today, onDismiss = { showCalendar = false })
    }
}

@Composable
private fun CalendarDialog(
    records: List<SleepRecordEntity>,
    today: LocalDate,
    onDismiss: () -> Unit
) {
    val markedDays = remember(records) { daysWithRecords(records) }
    var month by remember(today) { mutableStateOf(YearMonth.from(today)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.records_calendar)) },
        text = {
            SleepCalendarCard(
                month = month,
                markedDays = markedDays,
                selectedDay = null,
                onMonthChange = { month = it },
                onDaySelected = {}
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}





@Composable
private fun TrendSummaryCard(totalSleepMinutes: Int, totalNaps: Int, totalNightWakes: Int) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(
                    R.string.trends_total_sleep,
                    formatDuration(totalSleepMinutes * 60_000L)
                ),
                style = MaterialTheme.typography.titleMedium
            )
            Text(stringResource(R.string.trends_nap_count, totalNaps), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.trends_night_wake_count, totalNightWakes),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun TrendChartCard(
    summaries: List<DaySummary>,
    maxSleep: Int,
    range: TrendRange
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.trends_sleep_per_day),
                style = MaterialTheme.typography.titleMedium
            )
            if (summaries.sumOf { it.sleepMinutes } == 0) {
                Text(stringResource(R.string.trends_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (range == TrendRange.WEEK) 6.dp else 2.dp)
                ) {
                    summaries.forEach { summary ->
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.Bottom,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((96f * summary.sleepMinutes / maxSleep).dp.coerceAtLeast(2.dp))
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            if (range == TrendRange.WEEK) {
                                Text(
                                    text = summary.day.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun RangeButton(label: String, selected: Boolean, onClick: () -> Unit) {
    val modifier = Modifier.heightIn(min = 48.dp)
    if (selected) {
        Button(onClick = onClick, modifier = modifier) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(label) }
    }
}

@Composable
private fun CareRecordRow(record: CareRecordEntity, onDelete: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(record.type.labelRes()),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = buildString {
                        append(record.startedAt.toClockTime())
                        val value = record.value
                        if (value != null) {
                            append(" 路 ")
                            append(formatCareValue(value))
                            val unit = record.unit
                            if (!unit.isNullOrBlank()) {
                                append(' ')
                                append(unit)
                            }
                        }
                        val note = record.note
                        if (!note.isNullOrBlank()) {
                            append(" 路 ")
                            append(note)
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
        }
    }
}

@Composable
private fun CareEditorDialog(
    initialType: CareType,
    onDismiss: () -> Unit,
    onSave: (CareType, Long, Double?, String?, String?) -> Unit
) {
    val currentTime = remember { System.currentTimeMillis() }
    var type by remember { mutableStateOf(initialType) }
    var time by remember { mutableStateOf(currentTime.toLocalDateTimeInput()) }
    var value by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(initialType.defaultUnit()) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val timeInFuture = stringResource(R.string.error_care_time_in_future)
    val valueInvalid = stringResource(R.string.error_care_value_invalid)
    val invalidDateTime = stringResource(R.string.error_invalid_datetime)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.care_editor_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CareType.entries.forEach { option ->
                        val select = {
                            if (unit.isBlank() || unit == type.defaultUnit()) {
                                unit = option.defaultUnit()
                            }
                            type = option
                            error = null
                        }
                        if (option == type) {
                            Button(onClick = select) { Text(stringResource(option.labelRes())) }
                        } else {
                            OutlinedButton(onClick = select) { Text(stringResource(option.labelRes())) }
                        }
                    }
                }
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it; error = null },
                    label = { Text(stringResource(R.string.care_time_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it; error = null },
                        label = { Text(stringResource(R.string.care_value_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it; error = null },
                        label = { Text(stringResource(R.string.care_unit_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it; error = null },
                    label = { Text(stringResource(R.string.care_note_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    val parsedTime = LocalDateTime.parse(time, inputDateTimeFormatter)
                        .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    val parsedValue = value.trim().takeIf { it.isNotEmpty() }?.let { text ->
                        text.toDoubleOrNull() ?: throw NumberFormatException()
                    }
                    when {
                        parsedTime > System.currentTimeMillis() -> error = timeInFuture
                        parsedValue != null && parsedValue < 0.0 -> error = valueInvalid
                        else -> onSave(type, parsedTime, parsedValue, unit, note)
                    }
                } catch (_: DateTimeException) {
                    error = invalidDateTime
                } catch (_: NumberFormatException) {
                    error = valueInvalid
                }
            }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
