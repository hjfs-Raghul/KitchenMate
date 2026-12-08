package com.provincy.grocery.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.common.Qty
import com.provincy.grocery.core.common.QtyUnit
import com.provincy.grocery.core.common.toCsv
import com.provincy.grocery.core.ui.AmountField
import com.provincy.grocery.core.ui.ChipRow
import com.provincy.grocery.core.ui.MultiChipRow
import com.provincy.grocery.data.local.AgeCategory
import com.provincy.grocery.data.local.FamilyMember
import com.provincy.grocery.data.local.StockSource
import com.provincy.grocery.data.local.TxType
import com.provincy.grocery.data.local.UserProfile
import com.provincy.grocery.domain.inventory.CommonItem
import com.provincy.grocery.domain.inventory.CommonItems
import com.provincy.grocery.domain.recommendations.DietRules
import com.provincy.grocery.feature.family.CuisineOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private class PendingMember(val name: String, val age: AgeCategory)

private class PantryEntry(val item: CommonItem) {
    var amount by mutableStateOf("")
    var unit by mutableStateOf(
        when (item.family) { com.provincy.grocery.core.common.UnitFamily.MASS -> QtyUnit.KG; com.provincy.grocery.core.common.UnitFamily.VOLUME -> QtyUnit.L; com.provincy.grocery.core.common.UnitFamily.COUNT -> QtyUnit.PIECE }
    )
}

/** Three short steps: household, family members, optional pantry. Everything can be skipped or changed later. */
@Composable
fun OnboardingScreen(container: AppContainer, onFinished: () -> Unit) {
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var household by rememberSaveable { mutableStateOf("") }
    var cuisines by remember { mutableStateOf(setOf<String>()) }
    var diets by remember { mutableStateOf(setOf<String>()) }
    val members = remember { mutableStateListOf<PendingMember>() }
    var newName by remember { mutableStateOf("") }
    var newAge by remember { mutableStateOf(AgeCategory.ADULT) }
    val entries = remember { mutableStateListOf<PantryEntry>() }
    var saving by remember { mutableStateOf(false) }

    fun finish(withPantry: Boolean) {
        if (saving) return
        saving = true
        scope.launch {
            container.seed()
            container.family.saveProfile(UserProfile(householdName = household.trim(), cuisines = cuisines.toList().toCsv(), dietary = diets.toList().toCsv()))
            members.forEach { container.family.saveMember(FamilyMember(name = it.name, ageCategory = it.age)) }
            if (withPantry) {
                val cats = container.inventory.categories.first()
                entries.forEach { e ->
                    val catId = cats.firstOrNull { it.name == e.item.category }?.id ?: cats.first().id
                    val qty = Qty.parse(e.amount, e.unit) ?: 0L
                    if (qty > 0) {
                        val id = container.inventory.createItem(e.item.name, catId, e.item.family, e.unit)
                        container.inventory.addStock(id, qty, Dates.today(), null, null, StockSource.OPENING, TxType.OPENING_STOCK, "Opening stock")
                    }
                }
            }
            container.settings.setOnboardingDone(true)
            onFinished()
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.step_of, step + 1, 3), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp))
            when (step) {
                0 -> {
                    Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp))
                    Text(stringResource(R.string.welcome_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
                    OutlinedTextField(household, { household = it }, label = { Text(stringResource(R.string.household_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.preferred_cuisines), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                    MultiChipRow(CuisineOptions, cuisines) { c -> cuisines = if (c in cuisines) cuisines - c else cuisines + c }
                    Text(stringResource(R.string.household_diet), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                    MultiChipRow(DietRules.options, diets) { d -> diets = if (d in diets) diets - d else diets + d }
                }
                1 -> {
                    Text(stringResource(R.string.who_lives_here), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp))
                    Text(stringResource(R.string.who_lives_here_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
                    members.forEachIndexed { i, m ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(m.name + " · " + m.age.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = { members.removeAt(i) }) { Icon(Icons.Filled.Close, stringResource(R.string.remove)) }
                        }
                    }
                    OutlinedTextField(newName, { newName = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ChipRow(AgeCategory.entries.toList(), newAge, { it.label + " " + it.range }) { newAge = it }
                    OutlinedButton(enabled = newName.isNotBlank(), onClick = { members += PendingMember(newName.trim(), newAge); newName = "" }, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.add_member)) }
                    Text(stringResource(R.string.members_count, members.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
                }
                else -> {
                    Text(stringResource(R.string.whats_in_pantry), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp))
                    Text(stringResource(R.string.whats_in_pantry_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
                    val common = CommonItems.all.filter { it.category in listOf("Grains & Pulses", "Vegetables & Fruit", "Dairy & Eggs", "Spices & Essentials", "Oils & Sauces") }.take(24)
                    MultiChipRow(common.map { it.name }, entries.map { it.item.name }.toSet()) { n ->
                        val existing = entries.firstOrNull { it.item.name == n }
                        if (existing != null) entries.remove(existing) else common.firstOrNull { it.name == n }?.let { entries += PantryEntry(it) }
                    }
                    entries.forEach { e ->
                        AmountField(e.item.name, e.amount, { e.amount = it }, e.item.family, e.unit, Modifier.padding(top = 8.dp)) { e.unit = it }
                    }
                    if (entries.isNotEmpty()) Text(stringResource(R.string.enter_amounts_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) TextButton(onClick = { step-- }) { Text(stringResource(R.string.back)) }
                Row(Modifier.weight(1f)) {}
                if (step < 2) {
                    Button(onClick = { step++ }) { Text(stringResource(R.string.next)) }
                } else {
                    TextButton(enabled = !saving, onClick = { finish(false) }) { Text(stringResource(R.string.skip_for_now)) }
                    Button(enabled = !saving, onClick = { finish(true) }) { Text(stringResource(R.string.finish)) }
                }
            }
        }
    }
}
