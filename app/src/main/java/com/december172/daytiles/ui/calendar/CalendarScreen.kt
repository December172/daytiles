package com.december172.daytiles.ui.calendar

import android.app.DatePickerDialog
import android.icu.util.ChineseCalendar
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.december172.daytiles.DayTilesApplication
import com.december172.daytiles.R
import com.december172.daytiles.data.local.StickerAssetKind
import com.december172.daytiles.data.local.TaskEntity
import com.december172.daytiles.data.resolve
import com.december172.daytiles.domain.model.DayContent
import com.december172.daytiles.domain.model.TaskPreview
import com.december172.daytiles.domain.model.parseTaskTags
import com.december172.daytiles.ui.components.PlannerBottomBar
import com.december172.daytiles.ui.day.DayEditorRoute
import com.december172.daytiles.ui.theme.CellLabelStyle
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import kotlin.math.abs

@Composable
fun CalendarRoute(
    onOpenDay: (LocalDate) -> Unit,
    onCreateTask: (LocalDate) -> Unit,
    onEditTask: (TaskEntity) -> Unit,
    onOpenJournal: (LocalDate) -> Unit = onOpenDay,
    initialDate: LocalDate? = null,
    openJournalInitially: Boolean = false,
    openTasksInitially: Boolean = false,
    onNavigatePrimary: (String) -> Unit = {},
    viewModel: CalendarViewModel = viewModel(factory = CalendarViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = (LocalContext.current.applicationContext as DayTilesApplication).settings
    val showLunarDates by settings.showLunarDates.collectAsStateWithLifecycle()
    val weekStart by settings.weekStart.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val firstDayOfWeek = remember(weekStart, locale) { weekStart.resolve(locale) }
    LaunchedEffect(initialDate) {
        initialDate?.let {
            viewModel.selectDateAndShow(it)
            if (openJournalInitially) onOpenJournal(it) else onOpenDay(it)
        }
    }
    var selectedTaskTag by rememberSaveable { mutableStateOf<String?>(null) }
    CalendarScreen(
        uiState = uiState,
        onPreviousMonth = viewModel::showPreviousMonth,
        onNextMonth = viewModel::showNextMonth,
        onToday = viewModel::showToday,
        onDateSelected = viewModel::selectDateAndShow,
        onOpenDay = onOpenDay,
        onCreateTask = onCreateTask,
        onEditTask = onEditTask,
        selectedTab = if (openTasksInitially) CalendarTab.TASKS else CalendarTab.CALENDAR,
        onTaskCompletedChanged = viewModel::setTaskCompleted,
        onDeleteTask = viewModel::deleteTask,
        selectedTaskTag = selectedTaskTag,
        onTaskTagSelected = { selectedTaskTag = it },
        onNavigatePrimary = onNavigatePrimary,
        onMonthSelected = viewModel::showMonth,
        showLunarDates = showLunarDates,
        firstDayOfWeek = firstDayOfWeek,
    )
}

enum class CalendarTab { CALENDAR, TASKS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    uiState: CalendarUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToday: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onCreateTask: (LocalDate) -> Unit,
    onEditTask: (TaskEntity) -> Unit,
    modifier: Modifier = Modifier,
    selectedTab: CalendarTab = CalendarTab.CALENDAR,
    showLunarDates: Boolean = true,
    firstDayOfWeek: DayOfWeek = DayOfWeek.SUNDAY,
    onTaskCompletedChanged: (TaskEntity, Boolean) -> Unit = { _, _ -> },
    onDeleteTask: (TaskEntity) -> Unit = {},
    selectedTaskTag: String? = null,
    onTaskTagSelected: (String?) -> Unit = {},
    onNavigatePrimary: (String) -> Unit = {},
    onMonthSelected: (YearMonth) -> Unit = {},
) {
    val configuration = LocalConfiguration.current
    val locale = configuration.locales[0]
    val wideLayout = configuration.screenWidthDp >= 700
    val haptic = LocalHapticFeedback.current
    val monthLabel = remember(uiState.visibleMonth, locale) {
        uiState.visibleMonth.format(DateTimeFormatter.ofPattern(if (locale.language == "zh") "yyyy年M月" else "MMM yyyy", locale))
    }
    var showMonthPicker by rememberSaveable { mutableStateOf(false) }
    var dayOnly by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val isCalendar = selectedTab == CalendarTab.CALENDAR
    val title = if (!isCalendar && dayOnly) {
        if (uiState.selectedDate == uiState.today) stringResource(R.string.today)
        else uiState.selectedDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    } else monthLabel

    Scaffold(
        modifier = modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                            if (isCalendar || !dayOnly) showMonthPicker = true
                            else DatePickerDialog(context, { _, y, m, d ->
                                onDateSelected(LocalDate.of(y, m + 1, d))
                            }, uiState.selectedDate.year, uiState.selectedDate.monthValue - 1, uiState.selectedDate.dayOfMonth).show()
                        }.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(painterResource(R.drawable.ic_planner_chevron_down), stringResource(R.string.choose_month), Modifier.size(17.dp))
                    }
                },
                actions = {
                    TextButton(onClick = { onToday(); if (!isCalendar) dayOnly = true }) {
                        Text(stringResource(R.string.today))
                    }
                },
            )
        },
        bottomBar = { PlannerBottomBar(if (isCalendar) "calendar" else "tasks", onNavigatePrimary) },
        floatingActionButton = {
            if (!isCalendar) {
                FloatingActionButton(onClick = { onCreateTask(uiState.selectedDate) }) {
                    Icon(painterResource(R.drawable.ic_planner_add), stringResource(R.string.new_task))
                }
            } else {
                SmallFloatingActionButton(
                    onClick = { onCreateTask(uiState.selectedDate) },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(painterResource(R.drawable.ic_planner_add), stringResource(R.string.new_task), Modifier.size(20.dp))
                }
            }
        },
    ) { padding ->
        if (isCalendar) {
            if (wideLayout) {
                Row(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1.25f).fillMaxHeight()) {
                        WeekdayHeader(firstDayOfWeek)
                        MonthGrid(
                            uiState = uiState,
                            onDateSelected = onDateSelected,
                            onOpenDay = onDateSelected,
                            onPreviousMonth = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPreviousMonth() },
                            onNextMonth = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onNextMonth() },
                            showLunarDates = showLunarDates,
                            firstDayOfWeek = firstDayOfWeek,
                            modifier = Modifier.weight(1f).clip(MaterialTheme.shapes.large),
                        )
                    }
                    Surface(
                        modifier = Modifier.weight(0.95f).fillMaxHeight(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        DayEditorRoute(
                            date = uiState.selectedDate,
                            onBack = {},
                            onCreateTask = onCreateTask,
                            onEditTask = onEditTask,
                            onSelectDate = onDateSelected,
                            showCloseButton = false,
                        )
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(padding)) {
                    WeekdayHeader(firstDayOfWeek)
                    MonthGrid(
                        uiState = uiState,
                        onDateSelected = onDateSelected,
                        onOpenDay = onOpenDay,
                        onPreviousMonth = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPreviousMonth() },
                        onNextMonth = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onNextMonth() },
                        showLunarDates = showLunarDates,
                        firstDayOfWeek = firstDayOfWeek,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp).padding(bottom = 8.dp).clip(MaterialTheme.shapes.large),
                    )
                }
            }
        } else {
            TaskOverview(
                tasks = if (dayOnly) uiState.tasks.filter { it.date == uiState.selectedDate } else uiState.tasks,
                today = uiState.today,
                dayOnly = dayOnly,
                onDayOnlyChanged = { dayOnly = it },
                onChooseDate = {
                    DatePickerDialog(context, { _, y, m, d ->
                        onDateSelected(LocalDate.of(y, m + 1, d)); dayOnly = true
                    }, uiState.selectedDate.year, uiState.selectedDate.monthValue - 1, uiState.selectedDate.dayOfMonth).show()
                },
                selectedTag = selectedTaskTag,
                onTagSelected = onTaskTagSelected,
                onTaskCompletedChanged = { task, done ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onTaskCompletedChanged(task, done)
                },
                onDeleteTask = onDeleteTask,
                onEditTask = onEditTask,
                onOpenDay = onOpenDay,
                modifier = Modifier.fillMaxSize().padding(padding),
            )
        }
    }
    if (showMonthPicker) {
        MonthPicker(uiState.visibleMonth, onDismiss = { showMonthPicker = false }, onSelect = {
            onMonthSelected(it); showMonthPicker = false
        })
    }
}

@Composable
internal fun MonthPicker(month: YearMonth, onDismiss: () -> Unit, onSelect: (YearMonth) -> Unit) {
    var year by remember { mutableIntStateOf(month.year) }
    val locale = LocalConfiguration.current.locales[0]
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_month)) },
        text = {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { year-- }) {
                        Icon(painterResource(R.drawable.ic_planner_chevron_left), stringResource(R.string.previous_year))
                    }
                    Text(year.toString(), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { year++ }) {
                        Icon(painterResource(R.drawable.ic_planner_chevron_right), stringResource(R.string.next_year))
                    }
                }
                (1..12).chunked(3).forEach { months ->
                    Row(Modifier.fillMaxWidth()) {
                        months.forEach { number ->
                            val selected = month == YearMonth.of(year, number)
                            Surface(
                                onClick = { onSelect(YearMonth.of(year, number)) },
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.weight(1f).padding(3.dp),
                            ) {
                                Text(YearMonth.of(year, number).month.getDisplayName(TextStyle.SHORT, locale),
                                    Modifier.padding(vertical = 14.dp), textAlign = TextAlign.Center,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

private enum class TaskSection { OVERDUE, TODAY, UPCOMING, DONE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskOverview(
    tasks: List<TaskEntity>,
    today: LocalDate,
    dayOnly: Boolean,
    onDayOnlyChanged: (Boolean) -> Unit,
    onChooseDate: () -> Unit,
    selectedTag: String?,
    onTagSelected: (String?) -> Unit,
    onTaskCompletedChanged: (TaskEntity, Boolean) -> Unit,
    onDeleteTask: (TaskEntity) -> Unit,
    onEditTask: (TaskEntity) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tags = remember(tasks) { tasks.flatMap { parseTaskTags(it.tags) }.distinct().sorted() }
    val filtered = remember(tasks, selectedTag) {
        if (selectedTag == null) tasks else tasks.filter { selectedTag in parseTaskTags(it.tags) }
    }
    val locale = LocalConfiguration.current.locales[0]
    var collapsedDone by rememberSaveable { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                SegmentedButton(
                    selected = !dayOnly,
                    onClick = { onDayOnlyChanged(false) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text(stringResource(R.string.month_tasks), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                SegmentedButton(
                    selected = dayOnly,
                    onClick = { onDayOnlyChanged(true) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text(stringResource(R.string.today), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            IconButton(onClick = onChooseDate) {
                Icon(painterResource(R.drawable.ic_planner_event), stringResource(R.string.choose_date))
            }
        }
        if (tags.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (listOf<String?>(null) + tags).forEach { tag ->
                    val selected = selectedTag == tag
                    FilterChip(
                        selected = selected,
                        onClick = { onTagSelected(tag) },
                        label = { Text(tag ?: stringResource(R.string.all_filter)) },
                        leadingIcon = if (selected) { {
                            Icon(painterResource(R.drawable.ic_planner_check), null, Modifier.size(FilterChipDefaults.IconSize))
                        } } else null,
                    )
                }
            }
        }
        if (filtered.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(bottom = 80.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(R.drawable.ic_fluent_clipboard_task_24_regular), null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(18.dp))
                Text(stringResource(if (selectedTag == null) R.string.empty_schedule_title else R.string.no_tasks_for_tag),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.empty_schedule_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            val sections = remember(filtered, today) {
                filtered.groupBy { task ->
                    when {
                        task.isCompleted -> TaskSection.DONE
                        task.date.isBefore(today) -> TaskSection.OVERDUE
                        task.date == today -> TaskSection.TODAY
                        else -> TaskSection.UPCOMING
                    }
                }
            }
            LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 90.dp)) {
                TaskSection.entries.forEach { section ->
                    val group = sections[section].orEmpty()
                    if (group.isEmpty()) return@forEach
                    val isDoneSection = section == TaskSection.DONE
                    val sectionLabel = when (section) {
                        TaskSection.OVERDUE -> R.string.task_overdue
                        TaskSection.TODAY -> R.string.today
                        TaskSection.UPCOMING -> R.string.task_upcoming
                        TaskSection.DONE -> R.string.task_done
                    }
                    item(key = "section-${section.name}") {
                        Row(
                            Modifier.fillMaxWidth()
                                .then(if (isDoneSection) Modifier.clickable { collapsedDone = !collapsedDone } else Modifier)
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (section == TaskSection.OVERDUE) {
                                Icon(painterResource(R.drawable.ic_planner_warning), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                            }
                            Text(
                                "${stringResource(sectionLabel)} · ${group.size}",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (section == TaskSection.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                            if (isDoneSection) {
                                Icon(
                                    painterResource(if (collapsedDone) R.drawable.ic_planner_chevron_down else R.drawable.ic_planner_chevron_up),
                                    null,
                                    Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (!isDoneSection || !collapsedDone) {
                        items(group.sortedBy { it.date }, key = { it.id }) { task ->
                            TaskListRow(
                                task = task,
                                today = today,
                                locale = locale,
                                showDate = !dayOnly && task.date != today,
                                onToggle = { onTaskCompletedChanged(task, it) },
                                onDelete = { onDeleteTask(task) },
                                onEdit = { onEditTask(task) },
                                onOpenDay = onOpenDay,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskListRow(
    task: TaskEntity,
    today: LocalDate,
    locale: java.util.Locale,
    showDate: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        when (dismissState.currentValue) {
            SwipeToDismissBoxValue.StartToEnd -> {
                onToggle(!task.isCompleted)
                dismissState.reset()
            }
            SwipeToDismissBoxValue.EndToStart -> onDelete()
            SwipeToDismissBoxValue.Settled -> {}
        }
    }
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bg = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.secondaryContainer
                SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                SwipeToDismissBoxValue.Settled -> Color.Transparent
            }
            Box(
                Modifier.fillMaxSize().background(bg).padding(horizontal = 24.dp),
                contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> Icon(painterResource(R.drawable.ic_planner_check), null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    SwipeToDismissBoxValue.EndToStart -> Icon(painterResource(R.drawable.ic_planner_trash), null, tint = MaterialTheme.colorScheme.onErrorContainer)
                    SwipeToDismissBoxValue.Settled -> {}
                }
            }
        },
    ) {
        val isOverdue = !task.isCompleted && task.date.isBefore(today)
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(start = 10.dp, end = 20.dp, top = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                val completionDescription = stringResource(
                    if (task.isCompleted) R.string.todo_uncheck_accessibility else R.string.todo_checkbox_accessibility,
                    task.title,
                )
                Checkbox(
                    checked = task.isCompleted,
                    onCheckedChange = onToggle,
                    modifier = Modifier.semantics { contentDescription = completionDescription },
                )
                Column(Modifier.weight(1f).padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        task.title,
                        style = MaterialTheme.typography.bodyLarge,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                        color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    val metaParts = buildList {
                        if (showDate) add(task.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)))
                        val parsedTags = parseTaskTags(task.tags)
                        if (parsedTags.isNotEmpty()) add(parsedTags.joinToString(" · ") { "#$it" })
                    }
                    if (isOverdue || metaParts.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (isOverdue) {
                                Icon(painterResource(R.drawable.ic_planner_warning), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                            }
                            val labelText = buildList {
                                if (isOverdue) add(stringResource(R.string.task_overdue))
                                addAll(metaParts)
                            }.joinToString(" · ")
                            Text(
                                labelText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = if (showDate) Modifier.clickable { onOpenDay(task.date) } else Modifier,
                            )
                        }
                    }
                    if (task.details.isNotBlank()) {
                        Text(task.details, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekdayHeader(firstDayOfWeek: DayOfWeek) {
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)) {
        (0..6).forEach { offset ->
            val day = firstDayOfWeek.plus(offset.toLong())
            Text(
                day.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                Modifier.weight(1f).align(Alignment.CenterVertically),
                color = if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MonthGrid(
    uiState: CalendarUiState,
    onDateSelected: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    showLunarDates: Boolean,
    firstDayOfWeek: DayOfWeek,
    modifier: Modifier = Modifier,
) {
    val previous by rememberUpdatedState(onPreviousMonth)
    val next by rememberUpdatedState(onNextMonth)
    AnimatedContent(
        targetState = uiState.visibleMonth,
        transitionSpec = {
            val forward = targetState > initialState
            (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn())
                .togetherWith(slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
        },
        modifier = modifier.fillMaxWidth().pointerInput(Unit) {
            var drag = 0f
            detectHorizontalDragGestures(
                onDragStart = { drag = 0f },
                onHorizontalDrag = { _, amount -> drag += amount },
                onDragEnd = {
                    if (abs(drag) > 64.dp.toPx()) {
                        if (drag > 0) previous() else next()
                    }
                },
            )
        },
        label = "MonthTransition",
    ) { month ->
        val weeks = remember(month, firstDayOfWeek) { buildDisplayMonthWeeks(month, firstDayOfWeek) }
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            verticalArrangement = Arrangement.spacedBy(0.5.dp),
        ) {
            weeks.forEach { week ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(0.5.dp)) {
                    week.forEach { date ->
                        DayCell(
                            date = date,
                            content = uiState.contentByDate[date],
                            isToday = date == uiState.today,
                            isSelected = date == uiState.selectedDate,
                            isInMonth = YearMonth.from(date) == month,
                            showLunarDates = showLunarDates,
                            onClick = { if (date == uiState.selectedDate) onOpenDay(date) else onDateSelected(date) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    content: DayContent?,
    isToday: Boolean,
    isSelected: Boolean,
    isInMonth: Boolean,
    showLunarDates: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val description = remember(date, locale) { date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)) }
    val lunarMonths = stringArrayResource(R.array.lunar_month_names)
    val lunarLeapPrefix = stringResource(R.string.lunar_leap_prefix)
    val lunar = remember(date, showLunarDates, locale) {
        if (showLunarDates) lunarLabel(date, lunarMonths, lunarLeapPrefix) else null
    }
    val cellColor = when {
        isSelected -> MaterialTheme.colorScheme.surfaceContainerHigh
        !isInMonth -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surface
    }
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxHeight().semantics { contentDescription = description },
        shape = RoundedCornerShape(0.dp),
        color = cellColor,
        border = if (isSelected) BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().alpha(if (isInMonth || isSelected) 1f else 0.45f)) {
            val fontScale = LocalDensity.current.fontScale
            val headerSpace = (if (lunar != null) 44.dp else 30.dp) * fontScale
            val stickerSpace = if (!content?.stickers.isNullOrEmpty()) 22.dp else 0.dp
            val availableForItems = (maxHeight - headerSpace - stickerSpace).coerceAtLeast(0.dp)

            Column(Modifier.fillMaxSize().padding(top = 3.dp, start = 2.dp, end = 2.dp, bottom = 2.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
                            .then(if (isToday) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            date.dayOfMonth.toString(),
                            Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (lunar != null) {
                        Text(
                            lunar,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Column(Modifier.weight(1f).fillMaxWidth().clipToBounds(), verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
                    content?.let { DayPreview(it, availableForItems, fontScale) }
                }
                content?.stickers?.takeLast(2)?.takeIf { it.isNotEmpty() }?.let { stickers ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        stickers.forEach { sticker ->
                            val label = stringResource(R.string.sticker_accessibility, sticker.displayName)
                            if (sticker.kind == StickerAssetKind.IMAGE) {
                                AsyncImage(File(sticker.source), label, Modifier.size(20.dp), contentScale = ContentScale.Fit)
                            } else {
                                Text(sticker.source, Modifier.semantics { contentDescription = label }, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayPreview(content: DayContent, availableHeight: Dp, fontScale: Float) {
    val rowHeight = 16.dp * fontScale
    val maxSlots = (availableHeight / rowHeight).toInt().coerceIn(1, 5)
    val journalText = content.journal?.text?.takeIf { it.isNotBlank() }
    val reserveJournal = journalText != null && (content.tasks.isEmpty() || maxSlots >= 2)
    val taskSlotBudget = (maxSlots - if (reserveJournal) 1 else 0).coerceAtLeast(if (content.tasks.isNotEmpty()) 1 else 0)
    val totalTasks = content.tasks.size
    val hasOverflow = totalTasks > taskSlotBudget && taskSlotBudget >= 1
    val shownCount = if (hasOverflow && taskSlotBudget >= 2) taskSlotBudget - 1 else minOf(totalTasks, taskSlotBudget)
    val hiddenCount = totalTasks - shownCount

    content.tasks.take(shownCount).forEach { task ->
        val (bg, fg) = taskChipColors(task)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(bg).padding(horizontal = 3.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                task.title,
                style = CellLabelStyle,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                color = fg,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
            )
        }
    }
    if (hiddenCount > 0) {
        Text(
            stringResource(R.string.more_tasks_count, hiddenCount),
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            style = CellLabelStyle,
            maxLines = 1,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (reserveJournal) {
        Text(
            requireNotNull(journalText),
            Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 3.dp, vertical = 1.dp),
            style = CellLabelStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun taskChipColors(task: TaskPreview): Pair<Color, Color> = when {
    task.isCompleted -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    task.prioritySet && task.importance == 1 && task.urgency == 1 ->
        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    task.prioritySet && task.importance == 1 ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    task.prioritySet && task.urgency == 1 ->
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) to MaterialTheme.colorScheme.onPrimaryContainer
}

/** Android's bundled ICU provides offline lunar dates; no calendar service is used. */
private fun lunarLabel(date: LocalDate, months: Array<String>, leapPrefix: String): String {
    val calendar = ChineseCalendar().apply { timeInMillis = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val day = calendar.get(ChineseCalendar.DAY_OF_MONTH)
    if (day == 1) return (if (calendar.get(ChineseCalendar.IS_LEAP_MONTH) == 1) leapPrefix else "") +
        months[calendar.get(ChineseCalendar.MONTH)] + "月"
    return when (day) {
        10 -> "初十"
        20 -> "二十"
        30 -> "三十"
        else -> listOf("初", "十", "廿")[day / 10] + listOf("一", "二", "三", "四", "五", "六", "七", "八", "九")[day % 10 - 1]
    }
}
