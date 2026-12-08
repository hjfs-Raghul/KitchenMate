package com.provincy.grocery.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LocalStatusColors
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.core.ui.StatusLabel
import com.provincy.grocery.core.ui.asState
import com.provincy.grocery.core.ui.rememberVm
import com.provincy.grocery.data.local.CookingSession
import com.provincy.grocery.domain.inventory.ItemStock
import com.provincy.grocery.domain.inventory.StockStatus
import com.provincy.grocery.domain.recommendations.Suggestion
import com.provincy.grocery.feature.recipes.suggestionsFlow
import kotlinx.coroutines.flow.combine

data class HomeState(
    val household: String = "",
    val stock: List<ItemStock> = emptyList(),
    val today: List<CookingSession> = emptyList(),
    val suggestions: List<Suggestion> = emptyList(),
    val listCount: Int = 0,
    val loaded: Boolean = false
)

class HomeViewModel(c: AppContainer) : ViewModel() {
    val state = combine(
        c.inventory.observeStock(), c.cooking.sessions, suggestionsFlow(c), c.shopping.list, c.family.profile
    ) { stock, sessions, sug, list, profile ->
        val start = Dates.startOfTodayMillis()
        HomeState(
            household = profile?.householdName.orEmpty(), stock = stock,
            today = sessions.filter { it.cookedAt >= start && !it.reversed },
            suggestions = sug.filter { !it.excluded && it.availability >= 0.5 }.take(3),
            listCount = list.count { !it.checked }, loaded = true
        )
    }.asState(viewModelScope, HomeState())
}

@Composable
fun HomeScreen(
    container: AppContainer, onOpenItem: (Long) -> Unit, onOpenRecipe: (Long) -> Unit, onTab: (String) -> Unit,
    onRoute: (String) -> Unit, onAddItem: () -> Unit, onSettings: () -> Unit
) {
    val vm = rememberVm { HomeViewModel(container) }
    val s by vm.state.collectAsStateWithLifecycle()
    val colors = LocalStatusColors.current

    val out = s.stock.filter { it.status == StockStatus.OUT }
    val low = s.stock.filter { it.status == StockStatus.LOW }
    val expired = s.stock.filter { it.hasExpired }
    val soon = s.stock.filter { it.expiringSoon && !it.hasExpired }
    val old = s.stock.filter { it.hasOld }

    KmScaffold(
        title = if (s.household.isBlank()) stringResource(R.string.app_name) else s.household,
        actions = { IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) } }
    ) { pad ->
        if (!s.loaded) return@KmScaffold
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            if (s.stock.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp)) {
                    Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.home_empty_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onAddItem) { Text(stringResource(R.string.add_item)) }
                        OutlinedButton(onClick = { onTab("cook") }) { Text(stringResource(R.string.browse_recipes)) }
                    }
                }
            } else item {
                Row(Modifier.fillMaxWidth().clickable { onTab("pantry") }.padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stat(s.stock.size.toString(), stringResource(R.string.items_label))
                    Stat(low.size.toString(), stringResource(R.string.low_label), colors.low)
                    Stat(out.size.toString(), stringResource(R.string.out_label), colors.out)
                    Stat((expired.size + soon.size).toString(), stringResource(R.string.expiry_label), colors.soon)
                }
            }

            if (out.isNotEmpty() || low.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.running_low), trailing = { TextButton(onClick = { onTab("shopping") }) { Text(stringResource(R.string.shopping_list)) } }) }
                (out + low).take(5).forEach { st -> item(key = "low" + st.item.id) { StockLine(st) { onOpenItem(st.item.id) } } }
            }
            if (expired.isNotEmpty() || soon.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.expiry_reminders)) }
                (expired + soon).take(5).forEach { st ->
                    item(key = "exp" + st.item.id) {
                        Row(Modifier.fillMaxWidth().clickable { onOpenItem(st.item.id) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(st.item.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(
                                if (st.hasExpired) stringResource(R.string.expired_on, Dates.format(st.nearestExpiry)) else stringResource(R.string.expires_on, Dates.format(st.nearestExpiry)),
                                style = MaterialTheme.typography.bodySmall, color = if (st.hasExpired) colors.expired else colors.soon
                            )
                        }
                        Hairline()
                    }
                }
            }
            if (old.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.older_purchases)) }
                old.take(4).forEach { st -> item(key = "old" + st.item.id) { StockLine(st) { onOpenItem(st.item.id) } } }
            }

            item {
                SectionTitle(stringResource(R.string.cooking_today), trailing = { TextButton(onClick = { onRoute("history/cooking") }) { Text(stringResource(R.string.history)) } })
                if (s.today.isEmpty()) {
                    Text(stringResource(R.string.nothing_cooked_today), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else s.today.forEach { Text("• " + it.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 2.dp)) }
                OutlinedButton(onClick = { onTab("cook") }, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.cook_something)) }
            }
            if (s.suggestions.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.you_could_cook)) }
                s.suggestions.forEach { sg ->
                    item(key = "sg" + sg.recipe.id) {
                        Column(Modifier.fillMaxWidth().clickable { onOpenRecipe(sg.recipe.id) }.padding(vertical = 10.dp)) {
                            Text(sg.recipe.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                (sg.reasons.firstOrNull() ?: "") + if (sg.missing.isNotEmpty()) " · " + stringResource(R.string.missing_n, sg.missing.size, sg.missing.take(2).joinToString()) else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Hairline()
                    }
                }
            }
            item {
                SectionTitle(stringResource(R.string.tab_shopping))
                Text(
                    if (s.listCount == 0) stringResource(R.string.list_empty_short) else stringResource(R.string.n_items_on_list, s.listCount),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(Modifier.padding(top = 4.dp)) {
                    TextButton(onClick = { onTab("shopping") }) { Text(stringResource(R.string.open_list)) }
                    TextButton(onClick = { onRoute("history/shopping") }) { Text(stringResource(R.string.shopping_history)) }
                }
            }
            item {
                SectionTitle(stringResource(R.string.more))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onRoute("history/stock") }) { Text(stringResource(R.string.stock_history)) }
                    TextButton(onClick = { onRoute("family") }) { Text(stringResource(R.string.family)) }
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StockLine(st: ItemStock, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(st.item.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(Qty.format(st.totalMilli, st.item.family), style = MaterialTheme.typography.bodyMedium)
            StatusLabel(st.status)
        }
    }
    Hairline()
}
