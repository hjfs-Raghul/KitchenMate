package com.provincy.grocery.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.navigation.Routes
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.LocalStatusColors
import com.provincy.grocery.core.ui.StatusBadge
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
    val profileName: String = "",
    val stock: List<ItemStock> = emptyList(),
    val today: List<CookingSession> = emptyList(),
    val suggestions: List<Suggestion> = emptyList(),
    val listCount: Int = 0,
    val loaded: Boolean = false
)

class HomeViewModel(c: AppContainer) : ViewModel() {
    private val base = combine(
        c.inventory.observeStock(), c.cooking.sessions, suggestionsFlow(c), c.shopping.list, c.family.profile
    ) { stock, sessions, sug, list, profile ->
        val start = Dates.startOfTodayMillis()
        HomeState(
            household = profile?.householdName.orEmpty(), stock = stock,
            today = sessions.filter { it.cookedAt >= start && !it.reversed },
            suggestions = sug.filter { !it.excluded && it.availability >= 0.5 }.take(3),
            listCount = list.size, loaded = true
        )
    }
    val state = combine(base, c.settings.settings) { st, set -> st.copy(profileName = set.profileName) }.asState(viewModelScope, HomeState())
}

@Composable
fun HomeScreen(
    container: AppContainer, onOpenItem: (Long) -> Unit, onOpenRecipe: (Long) -> Unit, onTab: (String) -> Unit,
    onRoute: (String) -> Unit, onAddItem: () -> Unit, onProfile: () -> Unit, onSearch: () -> Unit
) {
    val vm = rememberVm { HomeViewModel(container) }
    val s by vm.state.collectAsStateWithLifecycle()
    val colors = LocalStatusColors.current

    val out = s.stock.filter { it.status == StockStatus.OUT }
    val limited = s.stock.filter { it.status == StockStatus.LIMITED }
    val expired = s.stock.filter { it.hasExpired }
    val soon = s.stock.filter { it.expiringSoon && !it.hasExpired }
    val old = s.stock.filter { it.hasOld }
    val attention = (expired + soon + out + limited).distinctBy { it.item.id }

    KmScaffold(
        title = when {
            s.profileName.isNotBlank() -> stringResource(R.string.hello_name, s.profileName)
            s.household.isNotBlank() -> s.household
            else -> stringResource(R.string.app_name)
        },
        actions = {
            IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, stringResource(R.string.search)) }
            IconButton(onClick = onProfile) { Icon(Icons.Filled.AccountCircle, stringResource(R.string.profile), Modifier.size(30.dp)) }
        }
    ) { pad ->
        if (!s.loaded) return@KmScaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (s.household.isNotBlank() && s.profileName.isNotBlank()) item(key = "household") {
                Text(s.household, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (s.stock.isEmpty()) item(key = "empty") {
                HomeCard {
                    Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.home_empty_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onAddItem) { Text(stringResource(R.string.add_item)) }
                        OutlinedButton(onClick = { onTab(Routes.COOK) }) { Text(stringResource(R.string.browse_recipes)) }
                    }
                }
            } else item(key = "tiles") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(s.stock.size.toString(), stringResource(R.string.items_label), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f)) { onTab(Routes.PANTRY) }
                    StatTile((limited.size + out.size).toString(), stringResource(R.string.low_label), colors.low, Modifier.weight(1f)) { onTab(Routes.PANTRY) }
                    StatTile((expired.size + soon.size).toString(), stringResource(R.string.expiry_label), colors.soon, Modifier.weight(1f)) { onTab(Routes.PANTRY) }
                    StatTile(s.today.size.toString(), stringResource(R.string.cooked_label), colors.high, Modifier.weight(1f)) { onRoute(Routes.HISTORY_COOKING) }
                }
            }

            item(key = "quick") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickAction(Icons.Filled.Add, stringResource(R.string.quick_add), Modifier.weight(1f), onAddItem)
                    QuickAction(Icons.Filled.Restaurant, stringResource(R.string.quick_cook), Modifier.weight(1f)) { onTab(Routes.COOK) }
                    QuickAction(Icons.Filled.Receipt, stringResource(R.string.quick_scan), Modifier.weight(1f)) { onRoute(Routes.RECEIPT_SCAN) }
                }
            }

            if (s.stock.isNotEmpty()) item(key = "attention") {
                HomeCard {
                    CardTitle(stringResource(R.string.needs_attention))
                    if (attention.isEmpty()) Text(stringResource(R.string.all_good), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    attention.take(5).forEachIndexed { i, st ->
                        if (i > 0) Hairline()
                        Row(Modifier.fillMaxWidth().clickable { onOpenItem(st.item.id) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(st.item.name, style = MaterialTheme.typography.bodyLarge)
                                when {
                                    st.hasExpired -> Text(stringResource(R.string.expired_on, Dates.format(st.nearestExpiry)), style = MaterialTheme.typography.bodySmall, color = colors.expired)
                                    st.expiringSoon -> Text(stringResource(R.string.expires_on, Dates.format(st.nearestExpiry)), style = MaterialTheme.typography.bodySmall, color = colors.soon)
                                    else -> Text(Qty.format(st.totalMilli, st.item.family), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            StatusBadge(st.status)
                        }
                    }
                    if (attention.size > 5) TextButton(onClick = { onTab(Routes.PANTRY) }) { Text(stringResource(R.string.see_all)) }
                }
            }

            if (old.isNotEmpty()) item(key = "old") {
                HomeCard {
                    CardTitle(stringResource(R.string.older_purchases))
                    old.take(4).forEachIndexed { i, st ->
                        if (i > 0) Hairline()
                        Row(Modifier.fillMaxWidth().clickable { onOpenItem(st.item.id) }.padding(vertical = 10.dp)) {
                            Text(st.item.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(Qty.format(st.totalMilli, st.item.family), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            item(key = "cooking") {
                HomeCard {
                    CardTitle(stringResource(R.string.cooking_today), trailing = { TextButton(onClick = { onRoute(Routes.HISTORY_COOKING) }) { Text(stringResource(R.string.history)) } })
                    if (s.today.isEmpty()) Text(stringResource(R.string.nothing_cooked_today), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else s.today.forEach { Text("• " + it.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 2.dp)) }
                    OutlinedButton(onClick = { onTab(Routes.COOK) }, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.cook_something)) }
                }
            }

            if (s.suggestions.isNotEmpty()) item(key = "suggestions") {
                HomeCard {
                    CardTitle(stringResource(R.string.you_could_cook))
                    s.suggestions.forEachIndexed { i, sg ->
                        if (i > 0) Hairline()
                        Column(Modifier.fillMaxWidth().clickable { onOpenRecipe(sg.recipe.id) }.padding(vertical = 10.dp)) {
                            Text(sg.recipe.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                (sg.reasons.firstOrNull() ?: "") + if (sg.missing.isNotEmpty()) " · " + stringResource(R.string.missing_n, sg.missing.size, sg.missing.take(2).joinToString()) else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "shopping") {
                HomeCard {
                    CardTitle(stringResource(R.string.tab_shopping), trailing = { TextButton(onClick = { onTab(Routes.SHOPPING) }) { Text(stringResource(R.string.open_list)) } })
                    Text(
                        if (s.listCount == 0) stringResource(R.string.list_empty_short) else stringResource(R.string.n_items_on_list, s.listCount),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeCard(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) { Column(Modifier.padding(16.dp)) { content() } }
}

@Composable
private fun CardTitle(text: String, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun StatTile(value: String, label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}
