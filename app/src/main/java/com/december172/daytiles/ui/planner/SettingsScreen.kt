package com.december172.daytiles.ui.planner

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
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
import com.december172.daytiles.data.local.BackupDestinationNotEmptyException
import com.december172.daytiles.data.local.BackupImportMode
import com.december172.daytiles.domain.model.Money
import com.december172.daytiles.ui.components.PlannerTopBar
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as DayTilesApplication
    val settings = app.settings
    val showLunarDates by settings.showLunarDates.collectAsStateWithLifecycle()
    val currency by settings.budgetDisplayCurrency.collectAsStateWithLifecycle()
    var currencyMenu by remember { mutableStateOf(false) }
    var showRates by rememberSaveable { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var pendingBackup by rememberSaveable { mutableStateOf<Uri?>(null) }
    var importMode by rememberSaveable { mutableStateOf(BackupImportMode.EXPENSES) }
    val backupBusy = exporting || importing
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val backupSavedText = stringResource(R.string.backup_saved)
    val backupFailedText = stringResource(R.string.backup_failed)

    val backupLauncher = rememberLauncherForActivityResult(
        CreateDocument("application/vnd.sqlite3"),
    ) { uri ->
        if (uri == null || exporting || importing) return@rememberLauncherForActivityResult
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

    val importLauncher = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null && !exporting && !importing) {
            importMode = BackupImportMode.EXPENSES
            pendingBackup = uri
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
            Text(stringResource(R.string.calendar_display_settings), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Card {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.show_lunar_dates)) },
                    supportingContent = { Text(stringResource(R.string.show_lunar_dates_hint)) },
                    trailingContent = { Switch(checked = showLunarDates, onCheckedChange = null) },
                    colors = itemColors,
                    modifier = Modifier.testTag("lunar-date-setting")
                        .toggleable(value = showLunarDates, role = Role.Switch, onValueChange = settings::setShowLunarDates),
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
                    modifier = Modifier.testTag("export-backup").clickable(enabled = !backupBusy) {
                        backupLauncher.launch("daytiles-backup-${LocalDate.now()}.db")
                    },
                )
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.import_backup)) },
                    supportingContent = { Text(stringResource(R.string.import_backup_hint)) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_planner_backup), null, Modifier.size(24.dp)) },
                    trailingContent = if (importing) {
                        { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) }
                    } else null,
                    colors = itemColors,
                    modifier = Modifier.testTag("import-backup").clickable(enabled = !backupBusy) {
                        // Document providers may report .db files as generic binary files.
                        importLauncher.launch(arrayOf("*/*"))
                    },
                )
            }

            Text(stringResource(R.string.settings_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    pendingBackup?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingBackup = null },
            title = { Text(stringResource(R.string.import_backup)) },
            text = {
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BackupImportChoice(
                        stringResource(R.string.import_backup_expenses),
                        stringResource(R.string.import_backup_expenses_hint),
                        importMode == BackupImportMode.EXPENSES,
                    ) { importMode = BackupImportMode.EXPENSES }
                    BackupImportChoice(
                        stringResource(R.string.import_backup_full),
                        stringResource(R.string.import_backup_full_hint),
                        importMode == BackupImportMode.FULL,
                    ) { importMode = BackupImportMode.FULL }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val mode = importMode
                    pendingBackup = null
                    importing = true
                    scope.launch {
                        try {
                            val result = app.repository.importBackup(context, uri, mode)
                            val message = when (mode) {
                                BackupImportMode.EXPENSES -> context.getString(
                                    R.string.import_backup_expenses_done, result.added, result.skipped,
                                )
                                BackupImportMode.FULL -> context.getString(R.string.import_backup_full_done, result.added)
                            }
                            snackbar.showSnackbar(message)
                        } catch (error: Exception) {
                            if (error is CancellationException) throw error
                            val message = if (error is BackupDestinationNotEmptyException) {
                                R.string.import_backup_not_empty
                            } else {
                                R.string.import_backup_failed
                            }
                            snackbar.showSnackbar(context.getString(message))
                        } finally {
                            importing = false
                        }
                    }
                }, modifier = Modifier.testTag("confirm-backup-import")) {
                    Text(stringResource(R.string.import_backup_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBackup = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (showRates) ExchangeRateDialog(app.exchangeRates, currency,
        if (currency == "CNY") "USD" else "CNY", onClose = { showRates = false })
}

@Composable
private fun BackupImportChoice(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected, onClick = null)
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall)
        }
    }
}
