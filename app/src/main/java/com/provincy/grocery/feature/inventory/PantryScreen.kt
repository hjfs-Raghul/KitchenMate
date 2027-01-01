package com.provincy.grocery.feature.inventory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.ui.EmptyState
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LocalStatusColors
import com.provincy.grocery.core.ui.StatusBadgeMenu
import com.provincy.grocery.core.ui.Tag
import com.provincy.grocery.core.ui.asState
import com.provincy.grocery.core.ui.rememberVm
import com.provincy.grocery.data.local.GroceryCategory
import com.provincy.grocery.domain.inventory.ItemStock
import com.provincy.grocery.domain.inventory.StockStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class PantryViewModel(c: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")
    val category = MutableStateFlow<Long?>(null)
    val status = MutableStateFlow<StockStatus?>(null)
    val categories = c.inventory.categories.asState(viewModelScope, emptyList())
    val allCount = c.inventory.observeStock().asState(viewModelScope, emptyList())

    val items = combine(c.inventory.observeStock(), query, category, status) { all, q, cat, st ->
        all.filter { s ->
            (q.isBlank() || s.item.name.contains(q.trim(), ignoreCase = true)) &&
                (cat == null || s.item.categoryId == cat) && (st == null || s.status == st)
        }
    }.asState(viewModelScope, emptyList())
}

@Composable
fun PantryScreen(container: AppContainer, onOpenItem: (Long) -> Unit, onAddItem: () -> Unit, onBulkAdd: () -> Unit) {
    val vm = rememberVm { PantryViewModel(container) }
    val items by vm.items.collectAsStateWithLifecycle()
    val total by vm.allCount.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val cat by vm.category.collectAsStateWithLifecycle()
    val st by vm.status.collectAsStateWithLifecycle()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // A request from Home (for example "show Limited"): apply it once, clearing other filters so the list is not empty by accident.
    val requested by container.pantryStatusRequest.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(requested) {
        requested?.let { vm.status.value = it; vm.category.value = null; vm.query.value = ""; container.pantryStatusRequest.value = null }
    }

    KmScaffold(
        title = stringResource(R.string.tab_pantry),
        floating = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.ExtendedFloatingActionButton(
                    onClick = onBulkAdd, containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    icon = { Icon(Icons.Filled.Add, null) }, text = { Text(stringResource(R.string.add_several)) }
                )
                FloatingActionButton(onClick = onAddItem) { Icon(Icons.Filled.Add, stringResource(R.string.add_item)) }
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(
                value = query, onValueChange = { vm.query.value = it }, singleLine = true,
                placeholder = { Text(stringResource(R.string.search_pantry)) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = cat == null, onClick = { vm.category.value = null }, label = { Text(stringResource(R.string.all)) }) }
                items(cats, key = { it.id }) { c: GroceryCategory ->
                    FilterChip(selected = cat == c.id, onClick = { vm.category.value = if (cat == c.id) null else c.id }, label = { Text(c.name) })
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StockStatus.entries.toList()) { s ->
                    FilterChip(selected = st == s, onClick = { vm.status.value = if (st == s) null else s }, label = { Text(s.label) })
                }
            }
            if (items.isEmpty()) {
                if (total.isEmpty()) EmptyState(stringResource(R.string.pantry_empty_title), stringResource(R.string.pantry_empty_body))
                else EmptyState(stringResource(R.string.no_matches))
            } else LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(items, key = { it.item.id }) { s -> PantryRow(s, onClick = { onOpenItem(s.item.id) }, onMark = { st -> if (st != s.status) scope.launch { container.inventory.markStatus(s.item.id, st) } }); Hairline() }
            }
        }
    }
}

@Composable
fun PantryRow(s: ItemStock, onClick: () -> Unit, onMark: (StockStatus) -> Unit = {}) {
    val colors = LocalStatusColors.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.item.name, style = MaterialTheme.typography.bodyLarge)
            Row {
                Text(s.category?.name.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.padding(top = 2.dp)) {
                if (s.hasExpired) Tag(stringResource(R.string.tag_expired), colors.expired)
                else if (s.expiringSoon) Tag(stringResource(R.string.tag_expiring_soon), colors.soon)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(Qty.format(s.totalMilli, s.item.family), style = MaterialTheme.typography.titleSmall)
            StatusBadgeMenu(s.status, enabled = s.totalMilli > 0, onPick = onMark)
        }
    }
}
