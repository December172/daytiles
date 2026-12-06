package com.december172.daytiles.ui.planner

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.december172.daytiles.DayTilesApplication
import com.december172.daytiles.R
import com.december172.daytiles.data.StartTab
import com.december172.daytiles.data.ThemeMode
import com.december172.daytiles.data.WeekStart
import com.december172.daytiles.domain.model.Money
import com.december172.daytiles.ui.components.PlannerTopBar
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenWidgets: () -> Unit = {}) {
    val context = LocalContext.current
    val app = context.applicationContext as DayTilesApplication
    val settings = app.settings
    val showLunarDates by settings.showLunarDates.collectAsStateWithLifecycle()
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val weekStart by settings.weekStart.collectAsStateWithLifecycle()
    val startTab by settings.startTab.collectAsStateWithLifecycle()
    val currency by settings.budgetDisplayCurrency.collectAsStateWithLifecycle()
    var themeMenu by remember { mutableStateOf(false) }
    var weekStartMenu by remember { mutableStateOf(false) }
    var startTabMenu by remember { mutableStateOf(false) }
    var currencyMenu by remember { mutableStateOf(false) }
    var showRates by rememberSaveable { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val backupSavedText = stringResource(R.string.backup_saved)
    val backupFailedText = stringResource(R.string.backup_failed)

    val backupLauncher = rememberLauncherForActivityResult(
        CreateDocument("application/vnd.sqlite3"),
    ) { uri ->
        if (uri == null || exporting) return@rememberLauncherForActivityResult
        exporting = true
        scope.launch {
            try {
                app.repository.exportBackup(context, uri)
                snackbar.showSnackbar(backupSavedText)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                snackbar.showSnackbar(backupFailedText)
            } finally {
                exporting = false
            }
        }
    }

    val itemColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)

    Scaffold(
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        topBar = { PlannerTopBar(stringResource(R.string.settings_title), onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.appearance_settings), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Card {
                Box {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.theme_setting)) },
                        trailingContent = { Text(stringResource(themeModeLabel(themeMode))) },
                        colors = itemColors,
                        modifier = Modifier.testTag("theme-mode-setting").clickable { themeMenu = true },
                    )
                    DropdownMenu(themeMenu, { themeMenu = false }) {
                        ThemeMode.entries.forEach { mode ->
                            DropdownMenuItem(text = { Text(stringResource(themeModeLabel(mode))) }, onClick = {
                                settings.setThemeMode(mode)
                                themeMenu = false
                            })
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.dynamic_color_setting)) },
                        supportingContent = { Text(stringResource(R.string.dynamic_color_hint)) },
                        trailingContent = { Switch(checked = dynamicColor, onCheckedChange = null) },
                        colors = itemColors,
                        modifier = Modifier.testTag("dynamic-color-setting")
                            .toggleable(value = dynamicColor, role = Role.Switch, onValueChange = settings::setDynamicColor),
                    )
                }
            }

            Text(stringResource(R.string.calendar_display_settings), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Card {
                Box {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.week_start_setting)) },
                        trailingContent = { Text(stringResource(weekStartLabel(weekStart))) },
                        colors = itemColors,
                        modifier = Modifier.testTag("week-start-setting").clickable { weekStartMenu = true },
                    )
                    DropdownMenu(weekStartMenu, { weekStartMenu = false }) {
                        WeekStart.entries.forEach { option ->
                            DropdownMenuItem(text = { Text(stringResource(weekStartLabel(option))) }, onClick = {
                                settings.setWeekStart(option)
                                weekStartMenu = false
                            })
                        }
                    }
                }
                HorizontalDivider()
                Box {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.default_tab_setting)) },
                        trailingContent = { Text(stringResource(startTabLabel(startTab))) },
                        colors = itemColors,
                        modifier = Modifier.testTag("default-tab-setting").clickable { startTabMenu = true },
                    )
                    DropdownMenu(startTabMenu, { startTabMenu = false }) {
                        StartTab.entries.forEach { tab ->
                            DropdownMenuItem(text = { Text(stringResource(startTabLabel(tab))) }, onClick = {
                                settings.setStartTab(tab)
                                startTabMenu = false
                            })
                        }
                    }
                }
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.show_lunar_dates)) },
                    supportingContent = { Text(stringResource(R.string.show_lunar_dates_hint)) },
                    trailingContent = { Switch(checked = showLunarDates, onCheckedChange = null) },
                    colors = itemColors,
                    modifier = Modifier.testTag("lunar-date-setting")
                        .toggleable(value = showLunarDates, role = Role.Switch, onValueChange = settings::setShowLunarDates),
                )
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.widgets_tab)) },
                    supportingContent = { Text(stringResource(R.string.widgets_hint)) },
                    trailingContent = { Icon(painterResource(R.drawable.ic_planner_chevron_right), null, Modifier.size(20.dp)) },
                    colors = itemColors,
                    modifier = Modifier.clickable(onClick = onOpenWidgets),
                )
            }

            Text(stringResource(R.string.finance_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Card {
                Box {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.budget_display_currency)) },
                        supportingContent = { Text(stringResource(R.string.finance_currency_hint)) },
                        trailingContent = { Text(currency) },
                        colors = itemColors,
                        modifier = Modifier.testTag("budget-display-currency").clickable { currencyMenu = true },
                    )
                    DropdownMenu(currencyMenu, { currencyMenu = false }) {
                        Money.currencies.forEach { code ->
                            DropdownMenuItem(text = { Text(code) }, onClick = {
                                settings.budgetCurrency = code
                                currencyMenu = false
                            })
                        }
                    }
                }
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.exchange_settings)) },
                    supportingContent = { Text(stringResource(R.string.exchange_settings_hint)) },
                    trailingContent = { Icon(painterResource(R.drawable.ic_planner_chevron_right), null, Modifier.size(20.dp)) },
                    colors = itemColors,
                    modifier = Modifier.testTag("open-exchange").clickable { showRates = true },
                )
            }

            Text(stringResource(R.string.data_backup_settings), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Card {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.export_backup)) },
                    supportingContent = { Text(stringResource(R.string.export_backup_hint)) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_planner_backup), null, Modifier.size(24.dp)) },
                    trailingContent = if (exporting) {
                        { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) }
                    } else null,
                    colors = itemColors,
                    modifier = Modifier.testTag("export-backup").clickable(enabled = !exporting) {
                        backupLauncher.launch("daytiles-backup-${LocalDate.now()}.db")
                    },
                )
            }

            Text(stringResource(R.string.settings_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (showRates) ExchangeRateDialog(app.exchangeRates, currency,
        if (currency == "CNY") "USD" else "CNY", onClose = { showRates = false })
}

private fun themeModeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

private fun weekStartLabel(start: WeekStart): Int = when (start) {
    WeekStart.SYSTEM -> R.string.week_start_system
    WeekStart.SUNDAY -> R.string.week_start_sunday
    WeekStart.MONDAY -> R.string.week_start_monday
}

private fun startTabLabel(tab: StartTab): Int = when (tab) {
    StartTab.CALENDAR -> R.string.calendar_tab
    StartTab.TASKS -> R.string.tasks_tab
}
