package com.december172.daytiles.ui.day

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.december172.daytiles.R
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Calendar

@Composable
fun TaskQuickEntryPopup(date: LocalDate, onDismiss: () -> Unit) {
    val viewModel: DayEditorViewModel = viewModel(key = "new-task-$date", factory = DayEditorViewModel.factory(date))
    var dateEpoch by rememberSaveable { mutableLongStateOf(date.toEpochDay()) }
    val selectedDate = LocalDate.ofEpochDay(dateEpoch)
    var title by rememberSaveable { mutableStateOf("") }
    var details by rememberSaveable { mutableStateOf("") }
    var tags by rememberSaveable { mutableStateOf("") }
    var reminderAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var showTags by rememberSaveable { mutableStateOf(false) }
    var priorityMenu by remember { mutableStateOf(false) }
    var importance by rememberSaveable { mutableIntStateOf(0) }
    var urgency by rememberSaveable { mutableIntStateOf(0) }
    var prioritySet by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }

    fun save(reminder: Long?) {
        if (saving || title.isBlank()) return
        saving = true
        viewModel.saveTask(null, title, details, tags, reminder, emptyList(), importance, urgency, prioritySet, selectedDate) {
            keyboard?.hide()
            onDismiss()
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(RequestPermission()) { granted -> save(if (granted) reminderAt else null) }

    fun triggerSave() {
        if (title.isBlank() || saving) return
        if (reminderAt != null && Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            save(reminderAt)
        }
    }

    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
    val priorityLabel = when {
        !prioritySet -> stringResource(R.string.task_priority)
        importance == 1 && urgency == 1 -> stringResource(R.string.quadrant_do_short)
        importance == 1 -> stringResource(R.string.quadrant_schedule_short)
        urgency == 1 -> stringResource(R.string.quadrant_delegate_short)
        else -> stringResource(R.string.quadrant_eliminate_short)
    }
    Box(Modifier.fillMaxSize().imePadding().semantics { testTagsAsResourceId = true }) {
        Box(Modifier.matchParentSize().clickable(enabled = !saving, onClick = onDismiss))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()) {
            Surface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()).testTag("quick-task-scroll").padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.new_task), style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("quick-task-title"),
                        label = { Text(stringResource(R.string.add_task_placeholder)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { triggerSave() }),
                        enabled = !saving,
                    )
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it },
                        modifier = Modifier.fillMaxWidth().testTag("quick-task-details"),
                        label = { Text(stringResource(R.string.task_details)) },
                        maxLines = 4,
                        enabled = !saving,
                    )
                    if (showTags) {
                        OutlinedTextField(
                            value = tags,
                            onValueChange = { tags = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.task_tags)) },
                            singleLine = true,
                            supportingText = { Text(stringResource(R.string.task_tags_hint)) },
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AssistChip(
                            onClick = {
                                DatePickerDialog(context, { _, y, m, d ->
                                    dateEpoch = LocalDate.of(y, m + 1, d).toEpochDay()
                                }, selectedDate.year, selectedDate.monthValue - 1, selectedDate.dayOfMonth).show()
                            },
                            label = { Text(selectedDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_planner_event), null, Modifier.size(18.dp)) },
                        )
                        AssistChip(
                            onClick = {
                                val calendar = Calendar.getInstance().apply {
                                    timeInMillis = reminderAt ?: selectedDate.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                                    if (reminderAt == null && selectedDate == LocalDate.now()) timeInMillis = System.currentTimeMillis() + 3_600_000
                                }
                                TimePickerDialog(context, { _, hour, minute ->
                                    calendar.set(Calendar.HOUR_OF_DAY, hour); calendar.set(Calendar.MINUTE, minute)
                                    calendar.set(Calendar.SECOND, 0); calendar.set(Calendar.MILLISECOND, 0)
                                    reminderAt = calendar.timeInMillis
                                }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show()
                            },
                            label = {
                                Text(
                                    reminderAt?.let { java.text.SimpleDateFormat("HH:mm", locale).format(java.util.Date(it)) }
                                        ?: stringResource(R.string.set_reminder),
                                )
                            },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_planner_bell), null, Modifier.size(18.dp)) },
                            trailingIcon = if (reminderAt != null) {
                                {
                                    Icon(
                                        painterResource(R.drawable.ic_planner_close),
                                        stringResource(R.string.remove_reminder),
                                        Modifier.size(16.dp).clickable { reminderAt = null },
                                    )
                                }
                            } else null,
                        )
                        Box {
                            AssistChip(
                                onClick = { priorityMenu = true },
                                label = { Text(priorityLabel) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_fluent_apps_list_24_regular), null, Modifier.size(18.dp)) },
                            )
                            DropdownMenu(expanded = priorityMenu, onDismissRequest = { priorityMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.none)) },
                                    onClick = { prioritySet = false; priorityMenu = false },
                                )
                                listOf(
                                    Triple(1, 1, R.string.quadrant_do),
                                    Triple(1, 0, R.string.quadrant_schedule),
                                    Triple(0, 1, R.string.quadrant_delegate),
                                    Triple(0, 0, R.string.quadrant_eliminate),
                                ).forEach { (imp, urg, label) ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(label)) },
                                        onClick = { importance = imp; urgency = urg; prioritySet = true; priorityMenu = false },
                                    )
                                }
                            }
                        }
                        FilterChip(
                            selected = showTags || tags.isNotBlank(),
                            onClick = { showTags = !showTags },
                            label = { Text(stringResource(R.string.task_tags)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_fluent_tag_24_regular), null, Modifier.size(18.dp)) },
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = { triggerSave() },
                            enabled = title.isNotBlank() && !saving,
                            modifier = Modifier.testTag("quick-task-save"),
                        ) {
                            Icon(painterResource(R.drawable.ic_planner_check), null, Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text(stringResource(R.string.save))
                        }
                    }
                }
            }
        }
    }
}
