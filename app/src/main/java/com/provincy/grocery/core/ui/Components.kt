package com.provincy.grocery.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import com.provincy.grocery.R
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.domain.inventory.ExpiryState
import com.provincy.grocery.domain.inventory.StockStatus
import androidx.compose.ui.graphics.Color
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KmScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    snackbar: SnackbarHostState? = null,
    actions: @Composable () -> Unit = {},
    floating: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = { actions() },
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        snackbarHost = { snackbar?.let { SnackbarHost(it) } },
        floatingActionButton = floating,
        content = content
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun Hairline() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
fun StatusDot(color: Color, size: Dp = 9.dp) = Box(Modifier.size(size).background(color, CircleShape))

@Composable
fun statusColor(status: StockStatus): Color {
    val c = LocalStatusColors.current
    return when (status) { StockStatus.PLENTY -> c.high; StockStatus.SUFFICIENT -> c.medium; StockStatus.LIMITED -> c.low; StockStatus.OUT -> c.out }
}

/** Small coloured pill for a stock status. Nothing is drawn when the status is unknown. */
@Composable
fun StatusBadge(status: StockStatus?, modifier: Modifier = Modifier) {
    if (status == null) return
    val color = statusColor(status)
    Text(
        status.label, style = MaterialTheme.typography.labelMedium, color = color,
        modifier = modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp)
    )
}

/** Badge that opens a small menu so the user can say what the current quantity means. */
@Composable
fun StatusBadgeMenu(status: StockStatus?, enabled: Boolean, onPick: (StockStatus) -> Unit) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box {
        if (status != null) StatusBadge(status, Modifier.clickable(enabled = enabled && status != StockStatus.OUT) { open = true })
        else if (enabled) Text(
            stringResource(R.string.set_status), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { open = true }.padding(horizontal = 6.dp, vertical = 3.dp)
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(StockStatus.LIMITED, StockStatus.SUFFICIENT, StockStatus.PLENTY).forEach { st ->
                DropdownMenuItem(text = { Text(st.label) }, onClick = { open = false; onPick(st) })
            }
        }
    }
}

@Composable
fun StatusLabel(status: StockStatus?) = StatusBadge(status)

@Composable
fun expiryColor(state: ExpiryState): Color {
    val c = LocalStatusColors.current
    return when (state) { ExpiryState.EXPIRED -> c.expired; ExpiryState.SOON -> c.soon; else -> MaterialTheme.colorScheme.onSurfaceVariant }
}

@Composable
fun Tag(text: String, color: Color) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = color,
        modifier = Modifier.padding(end = 6.dp)
    )
}

@Composable
fun EmptyState(title: String, body: String? = null, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.size(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (action != null) { Spacer(Modifier.size(14.dp)); action() }
    }
}

@Composable
fun ConfirmDialog(
    title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
    dismissLabel: String = stringResource(R.string.cancel)
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipRow(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) }) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiChipRow(options: List<String>, selected: Set<String>, onToggle: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { o -> FilterChip(selected = o in selected, onClick = { onToggle(o) }, label = { Text(o) }) }
    }
}

/** Quick quantity choices (250 g, 500 g, ...) for people without a kitchen scale. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickQuantityRow(family: UnitFamily, onPick: (Long) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        com.provincy.grocery.core.common.Qty.quickChoices(family).forEach { (label, milli) ->
            androidx.compose.material3.AssistChip(onClick = { onPick(milli) }, label = { Text(label) })
        }
    }
}

@Composable
fun UnitPicker(family: UnitFamily, selected: QtyUnit, cooking: Boolean = false, onSelect: (QtyUnit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(selected.label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (if (cooking) QtyUnit.forCooking(family) else QtyUnit.of(family)).forEach { u -> DropdownMenuItem(text = { Text(u.label) }, onClick = { onSelect(u); open = false }) }
        }
    }
}

/** Text amount plus unit selector. Parsing to milli units happens in the caller via Qty.parse. */
@Composable
fun AmountField(
    label: String, value: String, onValue: (String) -> Unit, family: UnitFamily,
    unit: QtyUnit, modifier: Modifier = Modifier, cooking: Boolean = false, onUnit: (QtyUnit) -> Unit
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = value, onValueChange = onValue, label = { Text(label) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f)
        )
        UnitPicker(family, unit, cooking, onUnit)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, epochDay: Long?, onChange: (Long?) -> Unit, clearable: Boolean = false, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    if (epochDay == null) {
        // Nothing chosen yet: one clear call to action instead of an empty value.
        OutlinedButton(onClick = { open = true }, modifier = modifier.fillMaxWidth()) {
            Icon(Icons.Filled.CalendarMonth, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.add_date, label))
        }
    } else {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Dates.format(epochDay), style = MaterialTheme.typography.bodyLarge)
            }
            TextButton(onClick = { open = true }) { Text(stringResource(R.string.edit)) }
            if (clearable) TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.clear)) }
        }
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (epochDay ?: Dates.today()) * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()) }
                    open = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } }
        ) { DatePicker(state = state) }
    }
}

@Composable
fun LabeledSwitchRow(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun FullScreenMessage(text: String) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

fun String.initial(): String = trim().firstOrNull()?.uppercase() ?: "?"

/** Read-only text field that opens a menu of choices. Stable APIs only. */
@Composable
fun DropdownField(label: String, value: String, options: List<String>, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value, onValueChange = {}, readOnly = true, singleLine = true, label = { Text(label) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) }, modifier = Modifier.fillMaxWidth()
        )
        Box(Modifier.matchParentSize().clickable { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onSelect(o) }) }
        }
    }
}
