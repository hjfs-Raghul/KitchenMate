package com.provincy.grocery.feature.family

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.csvList
import com.provincy.grocery.core.common.toCsv
import com.provincy.grocery.core.ui.ChipRow
import com.provincy.grocery.core.ui.ConfirmDialog
import com.provincy.grocery.core.ui.DropdownField
import com.provincy.grocery.core.ui.EmptyState
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.MultiChipRow
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.data.local.AgeCategory
import com.provincy.grocery.data.local.FamilyMember
import com.provincy.grocery.data.local.UserProfile
import com.provincy.grocery.domain.recommendations.DietRules
import kotlinx.coroutines.launch

/** Common cuisines offered as quick choices; users can type others. */
val GenderOptions = listOf("Female", "Male", "Other", "Prefer not to say")
val CuisineOptions = listOf("Indian", "South Indian", "North Indian", "Chinese", "Italian", "Continental", "Middle Eastern", "Mexican", "Thai")

@Composable
fun FamilyScreen(container: AppContainer, onBack: () -> Unit, onEditMember: (Long) -> Unit) {
    val members by container.family.members.collectAsStateWithLifecycle(emptyList())
    val profile by container.family.profile.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<FamilyMember?>(null) }
    var household by remember(profile) { mutableStateOf(profile?.householdName.orEmpty()) }
    var cuisines by remember(profile) { mutableStateOf(profile?.cuisines?.csvList().orEmpty().toSet()) }
    var diets by remember(profile) { mutableStateOf(profile?.dietary?.csvList().orEmpty().toSet()) }
    var extraCuisine by remember { mutableStateOf("") }

    fun saveProfile(h: String = household, c: Set<String> = cuisines, d: Set<String> = diets) {
        scope.launch { container.family.saveProfile(UserProfile(householdName = h.trim(), cuisines = c.toList().toCsv(), dietary = d.toList().toCsv())) }
    }

    KmScaffold(
        title = stringResource(R.string.family), onBack = onBack,
        actions = { IconButton(onClick = { onEditMember(0) }) { Icon(Icons.Filled.Add, stringResource(R.string.add_member)) } }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.household_members, members.size), style = MaterialTheme.typography.titleMedium)
            if (members.isEmpty()) EmptyState(stringResource(R.string.no_members), stringResource(R.string.no_members_body))
            members.forEach { m ->
                Row(Modifier.fillMaxWidth().clickable { onEditMember(m.id) }.padding(vertical = 12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.bodyLarge)
                        val extra = listOf(m.restrictions, m.allergies.takeIf { it.isNotBlank() }?.let { "Allergic: $it" }).filter { !it.isNullOrBlank() }.joinToString(" · ")
                        Text(m.ageCategory.label + " (" + m.ageCategory.range + ")" + if (extra.isNotBlank()) " · $extra" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { deleting = m }) { Text(stringResource(R.string.remove)) }
                }
                Hairline()
            }

            SectionTitle(stringResource(R.string.household_preferences))
            OutlinedTextField(household, { household = it }, label = { Text(stringResource(R.string.household_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.preferred_cuisines), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
            MultiChipRow((CuisineOptions + cuisines).distinct(), cuisines) { c -> cuisines = if (c in cuisines) cuisines - c else cuisines + c }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                OutlinedTextField(extraCuisine, { extraCuisine = it }, label = { Text(stringResource(R.string.other_cuisine)) }, singleLine = true, modifier = Modifier.weight(1f))
                TextButton(enabled = extraCuisine.isNotBlank(), onClick = { cuisines = cuisines + extraCuisine.trim(); extraCuisine = "" }) { Text(stringResource(R.string.add)) }
            }
            Text(stringResource(R.string.household_diet), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
            MultiChipRow(DietRules.options, diets) { d -> diets = if (d in diets) diets - d else diets + d }
            Text(stringResource(R.string.diet_hard_rule), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            Button(onClick = { saveProfile() }, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) { Text(stringResource(R.string.save)) }
        }
    }

    deleting?.let { m ->
        ConfirmDialog(
            title = stringResource(R.string.remove_member), text = stringResource(R.string.remove_member_body, m.name),
            confirmLabel = stringResource(R.string.remove), onDismiss = { deleting = null },
            onConfirm = { scope.launch { container.family.deleteMember(m.id); deleting = null } }
        )
    }
}

@Composable
fun MemberEditScreen(container: AppContainer, memberId: Long, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(memberId == 0L) }
    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf(AgeCategory.ADULT) }
    var gender by remember { mutableStateOf("") }
    var food by remember { mutableStateOf("") }
    var cuisine by remember { mutableStateOf("") }
    var restrictions by remember { mutableStateOf(setOf<String>()) }
    var allergies by remember { mutableStateOf("") }

    LaunchedEffect(memberId) {
        if (memberId != 0L) container.family.member(memberId)?.let { m ->
            name = m.name; age = m.ageCategory; gender = m.gender; food = m.foodPreference; cuisine = m.cuisinePreference
            restrictions = m.restrictions.csvList().toSet(); allergies = m.allergies; loaded = true
        }
    }

    KmScaffold(title = stringResource(if (memberId == 0L) R.string.add_member else R.string.edit_member), onBack = onBack) { pad ->
        if (!loaded) return@KmScaffold
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.age_category), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            ChipRow(AgeCategory.entries.toList(), age, { it.label + " " + it.range }) { age = it }
            DropdownField(stringResource(R.string.gender_optional), gender, GenderOptions) { gender = it }
            OutlinedTextField(food, { food = it }, label = { Text(stringResource(R.string.food_preference_optional)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(cuisine, { cuisine = it }, label = { Text(stringResource(R.string.cuisine_preference_optional)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.dietary_restrictions), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            MultiChipRow(DietRules.options, restrictions) { r -> restrictions = if (r in restrictions) restrictions - r else restrictions + r }
            OutlinedTextField(allergies, { allergies = it }, label = { Text(stringResource(R.string.allergies_hint)) }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.diet_hard_rule), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    scope.launch {
                        container.family.saveMember(
                            FamilyMember(
                                id = memberId, name = name.trim(), ageCategory = age, gender = gender.trim(), foodPreference = food.trim(),
                                cuisinePreference = cuisine.trim(), restrictions = restrictions.toList().toCsv(), allergies = allergies.csvList().toCsv()
                            )
                        )
                        onBack()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
            ) { Text(stringResource(R.string.save)) }
        }
    }
}
