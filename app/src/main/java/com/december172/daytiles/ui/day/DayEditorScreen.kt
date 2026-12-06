package com.december172.daytiles.ui.day

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.december172.daytiles.R
import com.december172.daytiles.data.local.StickerAssetEntity
import com.december172.daytiles.data.local.StickerAssetKind
import com.december172.daytiles.data.local.StickerPlacementWithAsset
import com.december172.daytiles.data.local.SubtaskEntity
import com.december172.daytiles.data.local.TaskEntity
import com.december172.daytiles.ui.components.PlannerTopBar
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Calendar
import kotlin.math.abs

@Composable
fun DayEditorRoute(
    date: LocalDate,
    onBack: () -> Unit,
    onCreateTask: (LocalDate) -> Unit = {},
    onEditTask: (TaskEntity) -> Unit = {},
    onSelectDate: ((LocalDate) -> Unit)? = null,
    showCloseButton: Boolean = true,
) {
    val viewModel: DayEditorViewModel = viewModel(
        key = "day-editor-$date",
        factory = DayEditorViewModel.factory(date),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importImageSticker(context, it) }
    }
    DayEditorScreen(
        uiState = uiState,
        onBack = onBack,
        onPreviousDay = onSelectDate?.let { select -> { select(date.minusDays(1)) } },
        onNextDay = onSelectDate?.let { select -> { select(date.plusDays(1)) } },
        showCloseButton = showCloseButton,
        onJournalChanged = viewModel::updateJournal,
        onToggleTask = viewModel::setTaskCompleted,
        onCreateTask = { onCreateTask(date) },
        onEditTask = onEditTask,
        onAddSticker = viewModel::addSticker,
        onAddStickerAsset = viewModel::addStickerAsset,
        onImportImage = { imagePicker.launch(arrayOf("image/png", "image/webp")) },
        onImportRemoteImage = { viewModel.importRemoteImageSticker(context, it) },
        onClearRemoteImageError = viewModel::clearRemoteStickerError,
        onDeleteSticker = viewModel::deleteSticker,
    )
}

private data class TaskDraft(
    val date: LocalDate,
    val title: String,
    val details: String,
    val tags: String,
    val reminderAt: Long?,
    val subtasks: List<String>,
    val importance: Int,
    val urgency: Int,
    val prioritySet: Boolean,
)

@Composable
fun TaskEditorRoute(date: LocalDate, taskId: Long?, onBack: () -> Unit) {
    val viewModel: DayEditorViewModel = viewModel(
        key = "task-editor-$date",
        factory = DayEditorViewModel.factory(date),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var createdTaskId by remember { mutableStateOf<Long?>(null) }
    val effectiveTaskId = taskId ?: createdTaskId
    val task = effectiveTaskId?.let { id -> uiState.tasks.firstOrNull { it.id == id } }
    val subtasks by remember(task?.id) {
        if (task != null) viewModel.observeSubtasks(task.id) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val initialSubtasks by produceState<List<SubtaskEntity>?>(null, task?.id) {
        value = task?.let { viewModel.loadSubtasks(it.id) }
    }
    var importance by remember(task?.id) { mutableIntStateOf(task?.importance ?: 0) }
    var urgency by remember(task?.id) { mutableIntStateOf(task?.urgency ?: 0) }
    var prioritySet by remember(task?.id) { mutableStateOf(task?.prioritySet ?: false) }
    val context = LocalContext.current
    var pendingSave by remember { mutableStateOf<TaskDraft?>(null) }

    fun save(draft: TaskDraft, reminderAt: Long? = draft.reminderAt) {
        viewModel.saveTask(
            task = task,
            title = draft.title,
            details = draft.details,
            tags = draft.tags,
            reminderAt = reminderAt,
            subtasks = draft.subtasks,
            importance = draft.importance,
            urgency = draft.urgency,
            prioritySet = draft.prioritySet,
            taskDate = draft.date,
        ) { savedId ->
            val parentId = task?.id ?: savedId
            if (parentId != null) {
                if (task == null && draft.date == date) createdTaskId = parentId else onBack()
            } else {
                onBack()
            }
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        pendingSave?.let { draft -> save(draft, if (granted) draft.reminderAt else task?.reminderAt) }
        pendingSave = null
    }

    if (effectiveTaskId == null || task != null) {
        TaskEditorScreen(
            date = task?.date ?: date,
            task = task,
            subtasks = subtasks,
            initialSubtasks = initialSubtasks,
            prioritySet = prioritySet,
            importance = importance,
            urgency = urgency,
            onPriorityChanged = { imp, urg, enabled -> importance = imp; urgency = urg; prioritySet = enabled },
            onToggleSubtask = { viewModel.setSubtaskCompleted(it, !it.isCompleted) },
            onBack = onBack,
            onDelete = task?.let { existingTask ->
                { viewModel.deleteTask(existingTask, onBack) }
            },
            onSave = { draft ->
                if (draft.reminderAt != null && Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    pendingSave = draft
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    save(draft)
                }
            },
        )
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskEditorScreen(
    date: LocalDate,
    task: TaskEntity?,
    subtasks: List<SubtaskEntity>,
    initialSubtasks: List<SubtaskEntity>?,
    prioritySet: Boolean,
    importance: Int,
    urgency: Int,
    onPriorityChanged: (Int, Int, Boolean) -> Unit,
    onToggleSubtask: (SubtaskEntity) -> Unit,
    onBack: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (TaskDraft) -> Unit,
) {
    var dateEpoch by rememberSaveable(task?.id) { mutableLongStateOf(date.toEpochDay()) }
    val selectedDate = LocalDate.ofEpochDay(dateEpoch)
    var title by remember(task?.id) { mutableStateOf(task?.title.orEmpty()) }
    var details by remember(task?.id) { mutableStateOf(task?.details.orEmpty()) }
    var tags by remember(task?.id) { mutableStateOf(task?.tags.orEmpty().split(',').filter(String::isNotBlank).joinToString(", ")) }
    var reminderAt by remember(task?.id) { mutableStateOf(task?.reminderAt) }
    var subtaskTitles by remember(task?.id) { mutableStateOf<List<String>?>(null) }
    var newSubtask by remember(task?.id) { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val dateLabel = remember(selectedDate, locale) {
        selectedDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
    }
    LaunchedEffect(initialSubtasks, task?.id) {
        if (subtaskTitles == null && initialSubtasks != null) {
            subtaskTitles = initialSubtasks.map { it.title }
        }
    }

    val priorityOptions = listOf(
        Triple(false, 0 to 0, R.string.none),
        Triple(true, 1 to 1, R.string.quadrant_do_short),
        Triple(true, 1 to 0, R.string.quadrant_schedule_short),
        Triple(true, 0 to 1, R.string.quadrant_delegate_short),
        Triple(true, 0 to 0, R.string.quadrant_eliminate_short),
    )

    Scaffold(modifier = Modifier.imePadding(), topBar = {
        PlannerTopBar(stringResource(if (task == null) R.string.new_task else R.string.edit_task), onBack) {
            TextButton(
                onClick = {
                    onSave(TaskDraft(selectedDate, title, details, tags, reminderAt, subtaskTitles.orEmpty(), importance, urgency, prioritySet))
                },
                enabled = title.isNotBlank(),
            ) { Text(stringResource(R.string.save)) }
            if (onDelete != null) {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(painterResource(R.drawable.ic_planner_more_vert), stringResource(R.string.more_options))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete_task), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_planner_trash), null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menuExpanded = false; confirmDelete = true },
                        )
                    }
                }
            }
        }
    }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.task_title)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium,
            )
            OutlinedTextField(
                value = details,
                onValueChange = { details = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
                label = { Text(stringResource(R.string.task_details)) },
                placeholder = { Text(stringResource(R.string.task_details_hint)) },
                minLines = 3,
            )

            Card {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.choose_date)) },
                    supportingContent = { Text(dateLabel) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_planner_event), null) },
                    trailingContent = { Icon(painterResource(R.drawable.ic_planner_chevron_right), null, Modifier.size(20.dp)) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                    modifier = Modifier.clickable {
                        DatePickerDialog(context, { _, y, m, d ->
                            dateEpoch = LocalDate.of(y, m + 1, d).toEpochDay()
                        }, selectedDate.year, selectedDate.monthValue - 1, selectedDate.dayOfMonth).show()
                    },
                )
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.task_reminders)) },
                    supportingContent = {
                        Text(
                            reminderAt?.let {
                                stringResource(
                                    R.string.reminder_time_value,
                                    java.text.SimpleDateFormat("HH:mm", locale).format(java.util.Date(it)),
                                )
                            } ?: stringResource(R.string.no_reminder),
                        )
                    },
                    leadingContent = { Icon(painterResource(R.drawable.ic_planner_bell), null) },
                    trailingContent = {
                        if (reminderAt != null) {
                            TextButton(onClick = { reminderAt = null }) { Text(stringResource(R.string.remove_reminder)) }
                        } else {
                            Text(stringResource(R.string.set_reminder), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                    modifier = Modifier.clickable {
                        val calendar = Calendar.getInstance().apply {
                            timeInMillis = reminderAt ?: selectedDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                            if (reminderAt == null) {
                                if (selectedDate == LocalDate.now()) {
                                    timeInMillis = System.currentTimeMillis()
                                    add(Calendar.HOUR_OF_DAY, 1)
                                } else {
                                    set(Calendar.HOUR_OF_DAY, 9)
                                    set(Calendar.MINUTE, 0)
                                }
                            }
                        }
                        TimePickerDialog(
                            context,
                            { _, hour, minute ->
                                calendar.set(Calendar.HOUR_OF_DAY, hour)
                                calendar.set(Calendar.MINUTE, minute)
                                reminderAt = calendar.timeInMillis
                            },
                            calendar.get(Calendar.HOUR_OF_DAY),
                            calendar.get(Calendar.MINUTE),
                            true,
                        ).show()
                    },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.task_priority), style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    priorityOptions.forEach { (enabled, pair, labelRes) ->
                        val (imp, urg) = pair
                        val selected = if (!enabled) !prioritySet else (prioritySet && importance == imp && urgency == urg)
                        FilterChip(
                            selected = selected,
                            onClick = { onPriorityChanged(imp, urg, enabled) },
                            label = { Text(stringResource(labelRes)) },
                            leadingIcon = if (selected) { {
                                Icon(painterResource(R.drawable.ic_planner_check), null, Modifier.size(FilterChipDefaults.IconSize))
                            } } else null,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = tags,
                onValueChange = { tags = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.task_tags)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_fluent_tag_24_regular), null) },
                supportingText = { Text(stringResource(R.string.task_tags_hint)) },
                singleLine = true,
            )

            if (task != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.subtasks_progress, subtasks.count { it.isCompleted }, subtasks.size),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    subtasks.forEachIndexed { index, subtask ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = subtask.isCompleted,
                                onCheckedChange = { onToggleSubtask(subtask) },
                            )
                            Text(
                                subtask.title,
                                modifier = Modifier.weight(1f),
                                textDecoration = if (subtask.isCompleted) TextDecoration.LineThrough else null,
                            )
                            IconButton(
                                onClick = {
                                    subtaskTitles = subtaskTitles.orEmpty().toMutableList().also {
                                        val previous = it[index - 1]
                                        it[index - 1] = it[index]
                                        it[index] = previous
                                    }
                                },
                                enabled = index > 0,
                            ) { Icon(painterResource(R.drawable.ic_planner_chevron_up), null, Modifier.size(18.dp)) }
                            IconButton(
                                onClick = {
                                    subtaskTitles = subtaskTitles.orEmpty().toMutableList().also {
                                        val next = it[index + 1]
                                        it[index + 1] = it[index]
                                        it[index] = next
                                    }
                                },
                                enabled = index < (subtaskTitles?.lastIndex ?: -1),
                            ) { Icon(painterResource(R.drawable.ic_planner_chevron_down), null, Modifier.size(18.dp)) }
                            IconButton(onClick = { subtaskTitles = subtaskTitles.orEmpty().toMutableList().also { it.removeAt(index) } }) {
                                Icon(painterResource(R.drawable.ic_planner_close), stringResource(R.string.delete), Modifier.size(18.dp))
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newSubtask,
                        onValueChange = { newSubtask = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.add_subtask)) },
                        trailingIcon = {
                            TextButton(
                                onClick = {
                                    subtaskTitles = subtaskTitles.orEmpty() + newSubtask.trim()
                                    newSubtask = ""
                                },
                                enabled = newSubtask.isNotBlank(),
                            ) { Text(stringResource(R.string.add)) }
                        },
                        singleLine = true,
                    )
                }
            }

            if (onDelete != null) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(painterResource(R.drawable.ic_planner_trash), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.delete_task))
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_task)) },
            text = { Text(stringResource(R.string.delete_task_confirmation)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete?.invoke() }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayEditorPopup(
    date: LocalDate,
    onDismiss: () -> Unit,
    onCreateTask: (LocalDate) -> Unit = {},
    onEditTask: (TaskEntity) -> Unit = {},
) {
    var currentEpoch by rememberSaveable { mutableLongStateOf(date.toEpochDay()) }
    val currentDate = LocalDate.ofEpochDay(currentEpoch)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Box(
            Modifier.fillMaxWidth().fillMaxHeight(0.88f).navigationBarsPadding().pointerInput(Unit) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onHorizontalDrag = { _, amount -> drag += amount },
                    onDragEnd = {
                        if (abs(drag) > 72.dp.toPx()) {
                            currentEpoch += if (drag > 0) -1 else 1
                        }
                    },
                )
            },
        ) {
            DayEditorRoute(
                date = currentDate,
                onBack = onDismiss,
                onCreateTask = onCreateTask,
                onEditTask = onEditTask,
                onSelectDate = { currentEpoch = it.toEpochDay() },
                showCloseButton = true,
            )
        }
    }
}

@Composable
fun JournalQuickEntryPopup(date: LocalDate, onDismiss: () -> Unit) {
    val viewModel: DayEditorViewModel = viewModel(
        key = "journal-quick-entry-$date",
        factory = DayEditorViewModel.factory(date),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150)
        focusRequester.requestFocus()
        keyboard?.show()
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .fillMaxHeight(0.55f),
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
                        .withLocale(LocalConfiguration.current.locales[0])),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(painterResource(R.drawable.ic_planner_close), stringResource(R.string.close))
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = uiState.journalText,
                onValueChange = viewModel::updateJournal,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .focusRequester(focusRequester),
                placeholder = { Text(stringResource(R.string.journal_placeholder)) },
                shape = RoundedCornerShape(16.dp),
            )
        }
    }
}

@Composable
fun DayEditorScreen(
    uiState: DayEditorUiState,
    onBack: () -> Unit,
    onPreviousDay: (() -> Unit)? = null,
    onNextDay: (() -> Unit)? = null,
    showCloseButton: Boolean = true,
    onJournalChanged: (String) -> Unit,
    onToggleTask: (TaskEntity, Boolean) -> Unit = { _, _ -> },
    onCreateTask: () -> Unit = {},
    onEditTask: (TaskEntity) -> Unit = {},
    onAddSticker: (String) -> Unit,
    onAddStickerAsset: (StickerAssetEntity) -> Unit,
    onImportImage: () -> Unit,
    onImportRemoteImage: (String) -> Unit,
    onClearRemoteImageError: () -> Unit,
    onDeleteSticker: (StickerPlacementWithAsset) -> Unit,
) {
    var showStickerPicker by remember { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val haptic = LocalHapticFeedback.current
    val dateTitle = remember(uiState.date, locale) {
        uiState.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showCloseButton) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_planner_close), stringResource(R.string.close))
                }
            }
            if (onPreviousDay != null) {
                IconButton(onClick = onPreviousDay) {
                    Icon(painterResource(R.drawable.ic_planner_chevron_left), stringResource(R.string.previous_day))
                }
            }
            Text(
                text = dateTitle,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (onNextDay != null) {
                IconButton(onClick = onNextDay) {
                    Icon(painterResource(R.drawable.ic_planner_chevron_right), stringResource(R.string.next_day))
                }
            }
        }

        // Tasks section
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.tasks_heading),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(onClick = onCreateTask) {
                        Icon(painterResource(R.drawable.ic_planner_add), null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.add_task_placeholder))
                    }
                }
                if (uiState.tasks.isEmpty()) {
                    Text(
                        stringResource(R.string.no_tasks),
                        modifier = Modifier.padding(bottom = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    uiState.tasks.forEach { task ->
                        val completionDescription = stringResource(
                            if (task.isCompleted) R.string.todo_uncheck_accessibility else R.string.todo_checkbox_accessibility,
                            task.title,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onEditTask(task) }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = task.isCompleted,
                                onCheckedChange = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleTask(task, it)
                                },
                                modifier = Modifier.semantics { contentDescription = completionDescription },
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    task.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                                    color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                )
                                if (task.details.isNotBlank()) {
                                    Text(
                                        task.details,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Journal section (unbounded height so longer notes grow comfortably)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    stringResource(R.string.journal_heading),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = uiState.journalText,
                    onValueChange = onJournalChanged,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    minLines = 5,
                    placeholder = { Text(stringResource(R.string.journal_placeholder)) },
                    shape = RoundedCornerShape(14.dp),
                )
            }
        }

        // Stickers section
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.stickers_heading),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(onClick = { showStickerPicker = true }) {
                        Text(stringResource(R.string.add_sticker))
                    }
                }
                if (uiState.stickers.isEmpty()) {
                    Text(
                        stringResource(R.string.no_stickers),
                        modifier = Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        uiState.stickers.forEach { sticker ->
                            val removeDescription = stringResource(
                                R.string.remove_sticker_accessibility,
                                sticker.displayName,
                            )
                            TextButton(
                                onClick = { onDeleteSticker(sticker) },
                                modifier = Modifier.semantics {
                                    contentDescription = removeDescription
                                },
                            ) {
                                if (sticker.kind == StickerAssetKind.IMAGE) {
                                    AsyncImage(
                                        model = File(sticker.source),
                                        contentDescription = sticker.displayName,
                                        modifier = Modifier.height(32.dp),
                                        contentScale = ContentScale.Fit,
                                    )
                                    Text("  ×")
                                } else {
                                    Text("${sticker.source}  ×")
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showStickerPicker) {
        StickerPickerDialog(
            assets = uiState.stickerAssets,
            onDismiss = { showStickerPicker = false },
            onStickerSelected = { symbol ->
                onAddSticker(symbol)
                showStickerPicker = false
            },
            onAssetSelected = { asset ->
                onAddStickerAsset(asset)
                showStickerPicker = false
            },
            onImportImage = {
                showStickerPicker = false
                onImportImage()
            },
            onImportRemoteImage = onImportRemoteImage,
            onClearRemoteImageError = onClearRemoteImageError,
            remoteStickerState = uiState.remoteStickerState,
        )
    }
}

@Composable
private fun StickerPickerDialog(
    assets: List<StickerAssetEntity>,
    onDismiss: () -> Unit,
    onStickerSelected: (String) -> Unit,
    onAssetSelected: (StickerAssetEntity) -> Unit,
    onImportImage: () -> Unit,
    onImportRemoteImage: (String) -> Unit,
    onClearRemoteImageError: () -> Unit,
    remoteStickerState: RemoteStickerState,
) {
    var customEmoji by remember { mutableStateOf("") }
    var remoteUrl by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_sticker)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                builtInStickers.chunked(5).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        row.forEach { symbol ->
                            TextButton(
                                onClick = { onStickerSelected(symbol) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(symbol, style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                    }
                }
                val imageAssets = assets.filter { it.kind == StickerAssetKind.IMAGE }
                if (imageAssets.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.imported_stickers),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        imageAssets.forEach { asset ->
                            TextButton(onClick = { onAssetSelected(asset) }) {
                                AsyncImage(
                                    model = File(asset.source),
                                    contentDescription = asset.displayName,
                                    modifier = Modifier.height(44.dp),
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        }
                    }
                }
                TextButton(
                    onClick = onImportImage,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.import_sticker_image))
                }
                OutlinedTextField(
                    value = remoteUrl,
                    onValueChange = {
                        remoteUrl = it
                        onClearRemoteImageError()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.remote_sticker_url)) },
                    placeholder = { Text(stringResource(R.string.remote_sticker_url_placeholder)) },
                    singleLine = true,
                    isError = remoteStickerState == RemoteStickerState.ERROR,
                    supportingText = if (remoteStickerState == RemoteStickerState.ERROR) {
                        { Text(stringResource(R.string.remote_sticker_error)) }
                    } else {
                        null
                    },
                )
                TextButton(
                    onClick = { onImportRemoteImage(remoteUrl.trim()) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = remoteUrl.isNotBlank() &&
                        remoteStickerState != RemoteStickerState.DOWNLOADING,
                ) {
                    if (remoteStickerState == RemoteStickerState.DOWNLOADING) {
                        CircularProgressIndicator(modifier = Modifier.height(24.dp))
                    } else {
                        Text(stringResource(R.string.download_remote_sticker))
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = customEmoji,
                    onValueChange = { customEmoji = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.custom_emoji)) },
                    placeholder = { Text(stringResource(R.string.custom_emoji_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onStickerSelected(customEmoji.trim()) },
                enabled = customEmoji.isNotBlank(),
            ) { Text(stringResource(R.string.add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

private val builtInStickers = listOf(
    "☀️", "🌙", "⭐", "✨", "💛",
    "🌸", "🌿", "🍂", "☕", "🎉",
    "📚", "💡", "✅", "🏃", "😴",
)
