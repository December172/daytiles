package com.december172.daytiles.ui.planner

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.december172.daytiles.DayTilesApplication
import com.december172.daytiles.R
import com.december172.daytiles.data.local.TaskEntity
import com.december172.daytiles.data.resolve
import com.december172.daytiles.ui.components.PlannerBottomBar
import com.december172.daytiles.ui.components.PlannerTopBar
import com.december172.daytiles.widget.FocusTimerService
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PlannerArea(
    route: String,
    onNavigatePrimary: (String) -> Unit = {},
    onOpenDay: (LocalDate) -> Unit = {},
    onEditTask: (TaskEntity) -> Unit = {},
    onOpenRoute: (String) -> Unit = {},
    onBack: () -> Unit,
) {
    when (route) {
        "goals" -> GoalsScreen(onNavigatePrimary)
        "quadrants" -> QuadrantsScreen(onBack, onEditTask)
        "week" -> WeekScreen(onNavigatePrimary, onOpenDay, onEditTask)
        "courses", "course_scheduler" -> CoursesScreen(onBack)
        "focus" -> FocusScreen(onBack)
        "settings" -> SettingsScreen(onBack, onOpenWidgets = { onOpenRoute("widgets") })
        "help" -> InfoScreen(onBack)
        "tags" -> TagsScreen(onBack, onEditTask)
    }
}

@Composable
private fun PlannerScaffold(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(topBar = { PlannerTopBar(title, onBack, actions) }, bottomBar = bottomBar) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun GoalsScreen(onNavigatePrimary: (String) -> Unit) {
    val app = LocalContext.current.applicationContext as DayTilesApplication
    val repo = app.repository
    val weekStartPref by app.settings.weekStart.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val firstDayOfWeek = remember(weekStartPref, locale) { weekStartPref.resolve(locale) }
    val today = LocalDate.now()
    var selectedEpoch by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val selectedDate = LocalDate.ofEpochDay(selectedEpoch)
    val weekStart = remember(selectedDate, firstDayOfWeek) {
        selectedDate.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
    }
    var weekly by rememberSaveable { mutableStateOf(false) }
    var target by remember { mutableIntStateOf(3) }
    var savedTarget by remember { mutableStateOf<Int?>(null) }
    var dailyGoalTarget by remember { mutableStateOf<Int?>(null) }
    var showEditor by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val start = if (weekly) weekStart else selectedDate
    val end = if (weekly) weekStart.plusDays(6) else selectedDate
    val weekTasks by remember(weekStart) {
        repo.observeTasksBetween(weekStart, weekStart.plusDays(6))
    }.collectAsStateWithLifecycle(emptyList())
    val tasks = remember(weekTasks, weekly, selectedDate) {
        if (weekly) weekTasks else weekTasks.filter { it.date == selectedDate }
    }
    val completed = tasks.count { it.isCompleted }

    LaunchedEffect(start, weekly, weekStart) {
        savedTarget = repo.goal(if (weekly) "WEEK" else "DAY", start)?.targetCount
        dailyGoalTarget = repo.goal("DAY", selectedDate)?.targetCount ?: 3
        target = savedTarget ?: if (weekly) 10 else 3
    }

    val monthHeader = remember(weekStart, locale) {
        weekStart.format(DateTimeFormatter.ofPattern(if (locale.language == "zh") "yyyy年M月" else "MMMM yyyy", locale))
    }

    Scaffold(
        topBar = {
            PlannerTopBar(stringResource(R.string.target_tab), onBack = null) {
                TextButton(onClick = { selectedEpoch = today.toEpochDay() }) {
                    Text(stringResource(R.string.today))
                }
            }
        },
        bottomBar = { PlannerBottomBar("goals", onNavigatePrimary) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showEditor = true }) {
                Icon(painterResource(R.drawable.ic_planner_add), stringResource(R.string.goal_target))
            }
        },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selectedEpoch = selectedDate.minusWeeks(1).toEpochDay() }) {
                    Icon(painterResource(R.drawable.ic_planner_chevron_left), stringResource(R.string.previous_week))
                }
                Text(monthHeader, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { selectedEpoch = selectedDate.plusWeeks(1).toEpochDay() }) {
                    Icon(painterResource(R.drawable.ic_planner_chevron_right), stringResource(R.string.next_week))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                (0L..6L).forEach { offset ->
                    val date = weekStart.plusDays(offset)
                    val dayDone = weekTasks.count { it.date == date && it.isCompleted }
                    val dayTotal = maxOf(dailyGoalTarget ?: 3, weekTasks.count { it.date == date }.coerceAtLeast(1))
                    val dayProgress = (dayDone.toFloat() / dayTotal).coerceIn(0f, 1f)
                    val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
                    Column(
                        Modifier.weight(1f).clickable { selectedEpoch = date.toEpochDay(); weekly = false }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isWeekend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                progress = { dayProgress },
                                modifier = Modifier.fillMaxSize(),
                                strokeWidth = 2.5.dp,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                            Box(
                                Modifier.size(28.dp)
                                    .then(if (date == selectedDate) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (date == selectedDate) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!weekly, { weekly = false }, label = { Text(stringResource(R.string.daily_goal)) })
                FilterChip(weekly, { weekly = true }, label = { Text(stringResource(R.string.weekly_goal)) })
            }
            val goal = savedTarget
            if (goal == null) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(bottom = 72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_fluent_target_24_regular), null, Modifier.size(88.dp), tint = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(18.dp))
                    Text(stringResource(R.string.no_goal), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.add_goal_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(16.dp))
                    FilledTonalButton(onClick = { showEditor = true }) {
                        Icon(painterResource(R.drawable.ic_planner_add), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.set_goal))
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    onClick = { target = goal; showEditor = true },
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(if (weekly) R.string.weekly_goal else R.string.daily_goal), style = MaterialTheme.typography.titleMedium)
                        Text(pluralStringResource(R.plurals.goal_progress, goal, completed, goal), style = MaterialTheme.typography.headlineSmall)
                        LinearProgressIndicator(progress = { (completed.toFloat() / goal).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        Text(stringResource(R.string.goal_punchcard, completed / goal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    if (showEditor) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(stringResource(R.string.goals_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!weekly, { weekly = false }, label = { Text(stringResource(R.string.daily_goal)) })
                        FilterChip(weekly, { weekly = true }, label = { Text(stringResource(R.string.weekly_goal)) })
                    }
                    Text(stringResource(R.string.goal_target))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { target = (target - 1).coerceAtLeast(1) }) {
                            Icon(painterResource(R.drawable.ic_planner_minus), null, Modifier.size(18.dp))
                        }
                        Text(target.toString(), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
                        FilledTonalIconButton(onClick = { target++ }) {
                            Icon(painterResource(R.drawable.ic_planner_add), null, Modifier.size(18.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repo.saveGoal(if (weekly) "WEEK" else "DAY", start, target)
                        savedTarget = target
                        showEditor = false
                    }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun QuadrantsScreen(onBack: () -> Unit, onEditTask: (TaskEntity) -> Unit) {
    val repo = (LocalContext.current.applicationContext as DayTilesApplication).repository
    val today = LocalDate.now()
    val tasks by repo.observeTasksBetween(today.minusDays(30), today.plusDays(365)).collectAsStateWithLifecycle(emptyList())
    val openTasks = remember(tasks) { tasks.filter { !it.isCompleted } }
    val scope = rememberCoroutineScope()
    val quadrantMeta = listOf(
        Triple(R.string.quadrant_do_short, R.string.quadrant_do, MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer),
        Triple(R.string.quadrant_schedule_short, R.string.quadrant_schedule, MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer),
        Triple(R.string.quadrant_delegate_short, R.string.quadrant_delegate, MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer),
        Triple(R.string.quadrant_eliminate_short, R.string.quadrant_eliminate, MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurface),
    )
    var assigningTask by remember { mutableStateOf<TaskEntity?>(null) }

    Scaffold(topBar = { PlannerTopBar(stringResource(R.string.quadrants_title), onBack) }) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.quadrants_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            // 2×2 Eisenhower matrix grid
            (0..1).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    (0..1).forEach { col ->
                        val q = row * 2 + col
                        val (shortTitle, _, colors) = quadrantMeta[q]
                        val (bg, fg) = colors
                        val groupImportance = 1 - q / 2
                        val groupUrgency = 1 - q % 2
                        val group = openTasks.filter { it.prioritySet && it.importance == groupImportance && it.urgency == groupUrgency }
                        Surface(
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 160.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = bg,
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${stringResource(shortTitle)} · ${group.size}", style = MaterialTheme.typography.titleSmall, color = fg)
                                if (group.isEmpty()) {
                                    Text(stringResource(R.string.no_tasks), style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.7f))
                                } else {
                                    group.forEach { task ->
                                        Surface(
                                            onClick = { assigningTask = task },
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        ) {
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(task.title, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Unsorted tasks tray for direct triage
            val unsorted = openTasks.filter { !it.prioritySet }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${stringResource(R.string.unsorted_tasks)} · ${unsorted.size}", style = MaterialTheme.typography.titleSmall)
                    if (unsorted.isEmpty()) {
                        Text(stringResource(R.string.no_tasks), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        unsorted.forEach { task ->
                            Row(
                                Modifier.fillMaxWidth().clickable { assigningTask = task }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(task.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { assigningTask = task }) {
                                    Text(stringResource(R.string.move_next_quadrant))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    assigningTask?.let { task ->
        AlertDialog(
            onDismissRequest = { assigningTask = null },
            title = { Text(task.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    quadrantMeta.forEachIndexed { q, (_, fullLabel, _) ->
                        TextButton(
                            onClick = {
                                scope.launch { repo.setTaskPriority(task, 1 - q / 2, 1 - q % 2) }
                                assigningTask = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(fullLabel), Modifier.fillMaxWidth(), textAlign = TextAlign.Start) }
                    }
                    if (task.prioritySet) {
                        TextButton(
                            onClick = {
                                scope.launch { repo.clearTaskPriority(task) }
                                assigningTask = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.none), Modifier.fillMaxWidth(), textAlign = TextAlign.Start) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { val target = task; assigningTask = null; onEditTask(target) }) {
                    Text(stringResource(R.string.edit_task))
                }
            },
            dismissButton = {
                TextButton(onClick = { assigningTask = null }) { Text(stringResource(R.string.close)) }
            },
        )
    }
}

@Composable
private fun WeekScreen(
    onNavigatePrimary: (String) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onEditTask: (TaskEntity) -> Unit,
) {
    val app = LocalContext.current.applicationContext as DayTilesApplication
    val repo = app.repository
    val weekStartPref by app.settings.weekStart.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val haptic = LocalHapticFeedback.current
    val firstDayOfWeek = remember(weekStartPref, locale) { weekStartPref.resolve(locale) }
    val today = LocalDate.now()
    var anchorEpoch by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val weekStart = remember(anchorEpoch, firstDayOfWeek) {
        LocalDate.ofEpochDay(anchorEpoch).with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
    }
    val weekEnd = weekStart.plusDays(6)
    val tasks by remember(weekStart) { repo.observeTasksBetween(weekStart, weekEnd) }.collectAsStateWithLifecycle(emptyList())
    val journalsFlow = remember(weekStart) {
        kotlinx.coroutines.flow.combine(
            (0L..6L).map { offset -> repo.observeJournals(weekStart.plusDays(offset)) },
        ) { lists ->
            lists.mapNotNull { it.firstOrNull() }.associate { it.date to it.content }
        }
    }
    val journals by journalsFlow.collectAsStateWithLifecycle(emptyMap())
    val scope = rememberCoroutineScope()
    val shortRangeFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }

    Scaffold(
        topBar = {
            PlannerTopBar(stringResource(R.string.week_title), onBack = null) {
                TextButton(onClick = { anchorEpoch = today.toEpochDay() }) {
                    Text(stringResource(R.string.today))
                }
            }
        },
        bottomBar = { PlannerBottomBar("week", onNavigatePrimary) },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { anchorEpoch = weekStart.minusWeeks(1).toEpochDay() }) {
                    Icon(painterResource(R.drawable.ic_planner_chevron_left), stringResource(R.string.previous_week))
                }
                Text(
                    stringResource(R.string.course_week_range, weekStart.format(shortRangeFormat), weekEnd.format(shortRangeFormat)),
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall,
                )
                IconButton(onClick = { anchorEpoch = weekStart.plusWeeks(1).toEpochDay() }) {
                    Icon(painterResource(R.drawable.ic_planner_chevron_right), stringResource(R.string.next_week))
                }
            }
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items((0L..6L).toList(), key = { weekStart.plusDays(it).toEpochDay() }) { offset ->
                    val date = weekStart.plusDays(offset)
                    val isToday = date == today
                    val dayTasks = tasks.filter { it.date == date }
                    val journal = journals[date]?.takeIf(String::isNotBlank)
                    val isEmpty = dayTasks.isEmpty() && journal == null
                    val dayHeader = "${date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} ${date.dayOfMonth}"

                    OutlinedCard(
                        onClick = { onOpenDay(date) },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(
                            if (isToday) 1.6.dp else 1.dp,
                            if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = if (isToday) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
                        ),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = if (isEmpty) 10.dp else 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    dayHeader,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isToday) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                        Text(
                                            stringResource(R.string.today),
                                            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                } else if (isEmpty) {
                                    Text(
                                        stringResource(R.string.no_tasks),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (dayTasks.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                dayTasks.forEach { task ->
                                    Row(
                                        Modifier.fillMaxWidth().clickable { onEditTask(task) }.padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = task.isCompleted,
                                            onCheckedChange = { done ->
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                scope.launch { repo.setTaskCompleted(task, done) }
                                            },
                                        )
                                        Text(
                                            task.title,
                                            Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyMedium,
                                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                                            color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            if (journal != null) {
                                Spacer(Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                ) {
                                    Text(
                                        journal,
                                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun FocusScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = (context.applicationContext as DayTilesApplication).repository
    var openTasks by remember { mutableStateOf(emptyList<TaskEntity>()) }
    var linkedTask by remember { mutableStateOf<TaskEntity?>(null) }
    var taskMenuExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { openTasks = repository.allOpenTasks() }
    val preferences = remember { context.getSharedPreferences("focus_clock", Context.MODE_PRIVATE) }
    var workMinutes by remember { mutableIntStateOf(preferences.getInt("work", 25)) }
    var breakMinutes by remember { mutableIntStateOf(preferences.getInt("break", 5)) }
    var endAt by remember { mutableLongStateOf(preferences.getLong("end_at", 0L)) }
    var pausedRemaining by remember { mutableLongStateOf(preferences.getLong("remaining", 0L)) }
    var remaining by remember { mutableLongStateOf(0L) }
    var phase by remember { mutableStateOf(preferences.getString(FocusTimerService.KEY_PHASE, FocusTimerService.PHASE_WORK) ?: FocusTimerService.PHASE_WORK) }

    fun startFocus() {
        workMinutes = workMinutes.coerceIn(5, 120)
        preferences.edit {
            putInt("work", workMinutes)
            putInt("break", breakMinutes)
        }
        endAt = System.currentTimeMillis() + workMinutes * 60_000L
        pausedRemaining = 0
        phase = FocusTimerService.PHASE_WORK
        context.startForegroundService(
            Intent(context, FocusTimerService::class.java).setAction(FocusTimerService.ACTION_START)
                .putExtra(FocusTimerService.EXTRA_WORK, workMinutes * 60_000L)
                .putExtra(FocusTimerService.EXTRA_BREAK, breakMinutes * 60_000L)
                .putExtra(FocusTimerService.EXTRA_TASK_TITLE, linkedTask?.title)
                .putExtra(FocusTimerService.EXTRA_TASK_ID, linkedTask?.id ?: 0L),
        )
    }

    val focusNotificationPermission = rememberLauncherForActivityResult(RequestPermission()) { startFocus() }

    LaunchedEffect(endAt, pausedRemaining) {
        while (endAt > 0) {
            remaining = (endAt - System.currentTimeMillis()).coerceAtLeast(0)
            if (remaining == 0L) {
                val nextEnd = preferences.getLong(FocusTimerService.KEY_END, 0L)
                if (nextEnd > System.currentTimeMillis()) {
                    phase = preferences.getString(FocusTimerService.KEY_PHASE, FocusTimerService.PHASE_BREAK) ?: FocusTimerService.PHASE_BREAK
                    endAt = nextEnd
                } else {
                    endAt = 0
                    remaining = 0
                }
            } else {
                delay(1000)
            }
        }
        if (pausedRemaining > 0) remaining = pausedRemaining
    }

    val isIdle = endAt == 0L && pausedRemaining == 0L
    val isRunning = endAt > 0L
    val totalPhaseMillis = (if (phase == FocusTimerService.PHASE_BREAK) breakMinutes else workMinutes) * 60_000L
    val displayMillis = if (isIdle) workMinutes * 60_000L else remaining
    val ringProgress = if (isIdle || totalPhaseMillis == 0L) 1f else (displayMillis.toFloat() / totalPhaseMillis).coerceIn(0f, 1f)

    Scaffold(topBar = { PlannerTopBar(stringResource(R.string.focus_title), onBack) }) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.size(230.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { ringProgress },
                    modifier = Modifier.fillMaxSize(),
                    strokeWidth = 10.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(if (!isIdle && phase == FocusTimerService.PHASE_BREAK) R.string.focus_break_phase else R.string.focus_work_phase),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "%02d:%02d".format(displayMillis / 60_000, displayMillis / 1000 % 60),
                        style = MaterialTheme.typography.displayLarge,
                    )
                }
            }

            // State-aware controls: only Start when idle; Pause/Resume + Stop when active
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isIdle) {
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                focusNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else startFocus()
                        },
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_planner_play), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.focus_start))
                    }
                } else {
                    Button(
                        onClick = {
                            if (isRunning) {
                                pausedRemaining = (endAt - System.currentTimeMillis()).coerceAtLeast(0)
                                endAt = 0
                                context.startService(Intent(context, FocusTimerService::class.java).setAction(FocusTimerService.ACTION_PAUSE))
                            } else {
                                endAt = System.currentTimeMillis() + pausedRemaining
                                pausedRemaining = 0
                                context.startService(Intent(context, FocusTimerService::class.java).setAction(FocusTimerService.ACTION_RESUME))
                            }
                        },
                    ) {
                        Icon(painterResource(if (isRunning) R.drawable.ic_planner_pause else R.drawable.ic_planner_play), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (isRunning) R.string.focus_pause else R.string.focus_resume))
                    }
                    OutlinedButton(onClick = {
                        endAt = 0; pausedRemaining = 0; remaining = 0
                        context.startService(Intent(context, FocusTimerService::class.java).setAction(FocusTimerService.ACTION_STOP))
                    }) {
                        Icon(painterResource(R.drawable.ic_planner_stop), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.focus_stop))
                    }
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DurationStepperRow(
                        label = stringResource(R.string.focus_work),
                        value = stringResource(R.string.focus_duration_minutes, workMinutes),
                        enabled = isIdle,
                        onDecrement = { workMinutes = (workMinutes - 5).coerceAtLeast(5) },
                        onIncrement = { workMinutes = (workMinutes + 5).coerceAtMost(120) },
                    )
                    HorizontalDivider()
                    DurationStepperRow(
                        label = stringResource(R.string.focus_break),
                        value = stringResource(R.string.focus_duration_minutes, breakMinutes),
                        enabled = isIdle,
                        onDecrement = { breakMinutes = (breakMinutes - 1).coerceAtLeast(1) },
                        onIncrement = { breakMinutes = (breakMinutes + 1).coerceAtMost(60) },
                    )
                }
            }

            ExposedDropdownMenuBox(
                expanded = taskMenuExpanded,
                onExpandedChange = { taskMenuExpanded = it },
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = linkedTask?.title.orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.focus_link_task)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(taskMenuExpanded) },
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                )
                ExposedDropdownMenu(expanded = taskMenuExpanded, onDismissRequest = { taskMenuExpanded = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.none)) }, onClick = { linkedTask = null; taskMenuExpanded = false })
                    openTasks.forEach { task ->
                        DropdownMenuItem(text = { Text(task.title) }, onClick = { linkedTask = task; taskMenuExpanded = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationStepperRow(
    label: String,
    value: String,
    enabled: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        FilledTonalIconButton(onClick = onDecrement, enabled = enabled, modifier = Modifier.size(36.dp)) {
            Icon(painterResource(R.drawable.ic_planner_minus), null, Modifier.size(18.dp))
        }
        Text(value, Modifier.widthIn(min = 76.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        FilledTonalIconButton(onClick = onIncrement, enabled = enabled, modifier = Modifier.size(36.dp)) {
            Icon(painterResource(R.drawable.ic_planner_add), null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun InfoScreen(onBack: () -> Unit) {
    PlannerScaffold(stringResource(R.string.help_title), onBack) {
        Card(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.help_body),
                Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun TagsScreen(onBack: () -> Unit, onEditTask: (TaskEntity) -> Unit) {
    val repo = (LocalContext.current.applicationContext as DayTilesApplication).repository
    val today = LocalDate.now()
    val tasks by repo.observeTasksBetween(today.minusDays(3650), today.plusDays(3650)).collectAsStateWithLifecycle(emptyList())
    val tags = remember(tasks) {
        tasks.flatMap { it.tags.split(',') }.map(String::trim).filter(String::isNotEmpty).distinct().sorted()
    }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val locale = LocalConfiguration.current.locales[0]
    val scope = rememberCoroutineScope()

    Scaffold(topBar = { PlannerTopBar(stringResource(R.string.tags_title), onBack) }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            if (tags.isEmpty()) {
                FeatureEmptyState(stringResource(R.string.no_tags))
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selected == null,
                        onClick = { selected = null },
                        label = { Text(stringResource(R.string.all_filter)) },
                    )
                    tags.forEach { tag ->
                        FilterChip(
                            selected = selected == tag,
                            onClick = { selected = if (selected == tag) null else tag },
                            label = { Text("#$tag") },
                        )
                    }
                }
                val filtered = tasks.filter { task ->
                    val parsed = task.tags.split(',').map(String::trim).filter(String::isNotEmpty)
                    if (selected == null) parsed.isNotEmpty() else selected in parsed
                }
                LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = TaskEntity::id) { task ->
                        OutlinedCard(onClick = { onEditTask(task) }, modifier = Modifier.fillMaxWidth()) {
                            ListItem(
                                headlineContent = {
                                    Text(task.title, textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null)
                                },
                                supportingContent = {
                                    Text(task.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)))
                                },
                                leadingContent = {
                                    Checkbox(task.isCompleted, { done -> scope.launch { repo.setTaskCompleted(task, done) } })
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
