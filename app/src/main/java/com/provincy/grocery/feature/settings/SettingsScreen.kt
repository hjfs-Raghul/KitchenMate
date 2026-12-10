package com.provincy.grocery.feature.settings

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.logging.DevLog
import com.provincy.grocery.core.notifications.ExpiryScheduler
import com.provincy.grocery.core.notifications.MealReminderScheduler
import com.provincy.grocery.data.repository.Meal
import com.provincy.grocery.data.repository.minuteFor
import com.provincy.grocery.core.security.LockController
import com.provincy.grocery.core.ui.ConfirmDialog
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LabeledSwitchRow
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.data.backup.RestoreResult
import com.provincy.grocery.data.repository.AppSettings
import com.provincy.grocery.data.repository.ThemeMode
import kotlinx.coroutines.launch
import java.time.LocalDate

private sealed interface SettingsDialog {
    data object SetPin : SettingsDialog
    data object DisableLock : SettingsDialog
    data object ConfirmReset : SettingsDialog
    data class ConfirmRestore(val uri: Uri) : SettingsDialog
    data class Message(val title: String, val body: String) : SettingsDialog
}

@Composable
fun SettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val s by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    var working by remember { mutableStateOf(false) }
    val biometricOk = remember { LockController.biometricAvailable(context) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch {
            if (granted) { container.settings.setReminders(true); ExpiryScheduler.schedule(context, s.notifyHour) }
            else snack.showSnackbar(context.getString(R.string.notification_permission_denied))
        }
    }

    val mealPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch {
            if (granted) { container.settings.setMealReminders(true); MealReminderScheduler.apply(context, container.settings.current()) }
            else snack.showSnackbar(context.getString(R.string.notification_permission_denied))
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            working = true
            dialog = try { container.backup.export(uri); SettingsDialog.Message(context.getString(R.string.backup_saved), context.getString(R.string.backup_saved_body)) }
            catch (e: Exception) { SettingsDialog.Message(context.getString(R.string.backup_failed), e.message ?: "") }
            working = false
        }
    }
    val logLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val src = DevLog.file()
        if (uri != null && src != null) scope.launch {
            val ok = runCatching { context.contentResolver.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) } } }.isSuccess
            snack.showSnackbar(context.getString(if (ok) R.string.log_saved else R.string.log_save_failed))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) dialog = SettingsDialog.ConfirmRestore(uri)
    }

    KmScaffold(title = stringResource(R.string.settings), onBack = onBack, snackbar = snack) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            SectionTitle(stringResource(R.string.appearance))
            ThemeMode.entries.forEach { mode ->
                Row(Modifier.fillMaxWidth().clickable { scope.launch { container.settings.setTheme(mode) } }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = s.theme == mode, onClick = { scope.launch { container.settings.setTheme(mode) } })
                    Column {
                        Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(when (mode) { ThemeMode.LIGHT -> R.string.theme_light_desc; ThemeMode.DARK -> R.string.theme_dark_desc; ThemeMode.HARVEST -> R.string.theme_harvest_desc }),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Hairline()

            SectionTitle(stringResource(R.string.reminders))
            LabeledSwitchRow(stringResource(R.string.expiry_reminders), stringResource(R.string.expiry_reminders_desc), s.remindersEnabled) { on ->
                scope.launch {
                    if (!on) { container.settings.setReminders(false); ExpiryScheduler.cancel(context) }
                    else if (!ExpiryScheduler.hasPermission(context) && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else { container.settings.setReminders(true); ExpiryScheduler.schedule(context, s.notifyHour) }
                }
            }
            if (s.remindersEnabled) {
                Stepper(stringResource(R.string.days_before_expiry), s.daysBeforeExpiry, 0, 30, "") { scope.launch { container.settings.setDaysBefore(it) } }
                Stepper(stringResource(R.string.days_after_expiry), s.daysAfterExpiry, 0, 30, "") { scope.launch { container.settings.setDaysAfter(it) } }
                Stepper(stringResource(R.string.reminder_hour), s.notifyHour, 0, 23, ":00") { h -> scope.launch { container.settings.setNotifyHour(h); ExpiryScheduler.schedule(context, h) } }
                Text(stringResource(R.string.reminder_once_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Stepper(stringResource(R.string.old_purchase_after), s.oldPurchaseMonths, 1, 36, " " + stringResource(R.string.months)) { scope.launch { container.settings.setOldMonths(it) } }
            Hairline()

            SectionTitle(stringResource(R.string.meal_reminders))
            LabeledSwitchRow(stringResource(R.string.meal_reminders), stringResource(R.string.meal_reminders_desc), s.mealRemindersEnabled) { on ->
                scope.launch {
                    if (!on) { container.settings.setMealReminders(false); MealReminderScheduler.cancelAll(context) }
                    else if (!ExpiryScheduler.hasPermission(context) && Build.VERSION.SDK_INT >= 33) mealPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else { container.settings.setMealReminders(true); MealReminderScheduler.apply(context, container.settings.current()) }
                }
            }
            if (s.mealRemindersEnabled) Meal.entries.forEach { meal ->
                val minute = s.minuteFor(meal)
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(meal.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        android.app.TimePickerDialog(context, { _, h, m ->
                            scope.launch {
                                container.settings.setMealMinute(meal, h * 60 + m)
                                MealReminderScheduler.scheduleNext(context, meal, h * 60 + m)
                            }
                        }, minute / 60, minute % 60, false).show()
                    }) { Text(java.time.LocalTime.of(minute / 60, minute % 60).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))) }
                }
            }
            Hairline()

            SectionTitle(stringResource(R.string.app_lock))
            LabeledSwitchRow(stringResource(R.string.use_app_lock), stringResource(R.string.app_lock_desc), s.lockEnabled) { on ->
                dialog = if (on) SettingsDialog.SetPin else SettingsDialog.DisableLock
            }
            if (s.lockEnabled && biometricOk) {
                LabeledSwitchRow(stringResource(R.string.use_biometric), null, s.biometricEnabled) { on -> scope.launch { container.settings.setLock(true, on) } }
            }
            if (s.lockEnabled) OutlinedButton(onClick = { dialog = SettingsDialog.SetPin }) { Text(stringResource(R.string.change_pin)) }
            Hairline()

            SectionTitle(stringResource(R.string.backup_restore))
            Text(stringResource(R.string.backup_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.padding(top = 8.dp)) {
                OutlinedButton(enabled = !working, onClick = { exportLauncher.launch("kitchenmate-backup-${LocalDate.now()}.json") }) { Text(stringResource(R.string.export_backup)) }
                Row(Modifier.padding(start = 8.dp)) {
                    OutlinedButton(enabled = !working, onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }) { Text(stringResource(R.string.restore_backup)) }
                }
            }
            Hairline()

            SectionTitle(stringResource(R.string.reset_section))
            Text(stringResource(R.string.reset_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(
                enabled = !working, onClick = { dialog = SettingsDialog.ConfirmReset },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error), modifier = Modifier.padding(top = 8.dp)
            ) { Text(stringResource(R.string.clear_all_data)) }
            Hairline()

            SectionTitle(stringResource(R.string.developer_options))
            LabeledSwitchRow(stringResource(R.string.developer_mode), stringResource(R.string.developer_mode_desc), s.developerMode) { on ->
                scope.launch {
                    container.settings.setDeveloperMode(on)
                    DevLog.enabled = on
                    if (on) DevLog.d("Settings", "Developer mode enabled")
                }
            }
            if (s.developerMode || DevLog.file() != null) {
                Row(Modifier.padding(top = 4.dp)) {
                    OutlinedButton(onClick = {
                        if (DevLog.file() == null) scope.launch { snack.showSnackbar(context.getString(R.string.log_empty)) }
                        else logLauncher.launch("kitchenmate-log-${LocalDate.now()}.txt")
                    }) { Text(stringResource(R.string.save_log)) }
                    Row(Modifier.padding(start = 8.dp)) {
                        OutlinedButton(onClick = { DevLog.clear(); scope.launch { snack.showSnackbar(context.getString(R.string.log_cleared)) } }) { Text(stringResource(R.string.clear_log)) }
                    }
                }
            }
            Hairline()

            SectionTitle(stringResource(R.string.about))
            Text(stringResource(R.string.about_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.dietary_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 32.dp))
        }
    }

    when (val d = dialog) {
        SettingsDialog.SetPin -> PinSetupDialog(onDismiss = { dialog = null }) { pin ->
            scope.launch {
                container.pins.setPin(pin)
                container.settings.setLock(true, s.biometricEnabled && biometricOk)
                dialog = null
            }
        }
        SettingsDialog.DisableLock -> PinVerifyDialog(container, onDismiss = { dialog = null }) {
            scope.launch { container.settings.setLock(false, false); container.pins.clear(); dialog = null }
        }
        SettingsDialog.ConfirmReset -> ConfirmDialog(
            title = stringResource(R.string.clear_all_data_title), text = stringResource(R.string.clear_all_data_body),
            confirmLabel = stringResource(R.string.clear_all_data_confirm), onDismiss = { dialog = null },
            // Runs on the app scope: this screen leaves composition as soon as onboarding takes over.
            onConfirm = { dialog = null; container.appScope.launchIo { container.resetAll() } }
        )
        is SettingsDialog.ConfirmRestore -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.restore_backup)) }, text = { Text(stringResource(R.string.restore_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    val uri = d.uri
                    dialog = null
                    scope.launch {
                        working = true
                        dialog = when (val r = container.backup.restore(uri)) {
                            is RestoreResult.Success -> SettingsDialog.Message(context.getString(R.string.restore_done), context.getString(R.string.restore_done_body, r.itemCount, r.batchCount))
                            is RestoreResult.Failure -> SettingsDialog.Message(context.getString(R.string.restore_failed), r.message)
                        }
                        working = false
                    }
                }) { Text(stringResource(R.string.restore)) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.cancel)) } }
        )
        is SettingsDialog.Message -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(d.title) }, text = { Text(d.body) },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.ok)) } }
        )
        null -> Unit
    }
}

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, suffix: String, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        OutlinedButton(enabled = value > min, onClick = { onChange(value - 1) }) { Text("−") }
        Text("$value$suffix", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 12.dp))
        OutlinedButton(enabled = value < max, onClick = { onChange(value + 1) }) { Text("+") }
    }
}

@Composable
private fun PinSetupDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val valid = pin.length in 4..8 && pin == again
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.set_pin)) },
        text = {
            Column {
                Text(stringResource(R.string.pin_rules), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text(stringResource(R.string.pin)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                OutlinedTextField(again, { again = it.filter(Char::isDigit).take(8) }, label = { Text(stringResource(R.string.confirm_pin)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onSet(pin) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun PinVerifyDialog(container: AppContainer, onDismiss: () -> Unit, onVerified: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.enter_pin_to_disable)) },
        text = {
            Column {
                OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8); wrong = false }, label = { Text(stringResource(R.string.pin)) }, singleLine = true, isError = wrong,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
                if (wrong) Text(stringResource(R.string.wrong_pin), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = pin.length >= 4, onClick = { if (container.pins.verify(pin)) onVerified() else wrong = true }) { Text(stringResource(R.string.turn_off)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
