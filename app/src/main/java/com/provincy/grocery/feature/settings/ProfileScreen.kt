package com.provincy.grocery.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.navigation.Routes
import com.provincy.grocery.core.ui.Hairline
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.core.ui.SectionTitle
import com.provincy.grocery.data.repository.AppSettings
import kotlinx.coroutines.launch

/** Profile: who is using the app, plus the doors to family, history and settings. */
@Composable
fun ProfileScreen(container: AppContainer, onBack: () -> Unit, onRoute: (String) -> Unit) {
    val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val profile by container.family.profile.collectAsStateWithLifecycle(null)
    val members by container.family.members.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var name by remember(settings.profileName) { mutableStateOf(settings.profileName) }
    val dirty = name.trim() != settings.profileName

    KmScaffold(title = stringResource(R.string.profile), onBack = onBack) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    Text(
                        (settings.profileName.ifBlank { profile?.householdName.orEmpty() }.firstOrNull()?.uppercase() ?: "K"),
                        style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text(settings.profileName.ifBlank { stringResource(R.string.app_name) }, style = MaterialTheme.typography.titleLarge)
                    val household = profile?.householdName.orEmpty()
                    if (household.isNotBlank()) Text(household, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            OutlinedTextField(
                name, { name = it.take(60) }, label = { Text(stringResource(R.string.your_name)) }, singleLine = true,
                supportingText = { Text(stringResource(R.string.your_name_hint)) },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            )
            if (dirty) Button(onClick = { scope.launch { container.settings.setProfileName(name) } }, modifier = Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.save)) }

            SectionTitle(stringResource(R.string.household))
            ProfileRow(Icons.Filled.Groups, stringResource(R.string.family_members), stringResource(R.string.family_members_desc) + if (members.isNotEmpty()) " · ${members.size}" else "") { onRoute(Routes.FAMILY) }

            SectionTitle(stringResource(R.string.history_section))
            ProfileRow(Icons.Filled.Restaurant, stringResource(R.string.cooking_history), null) { onRoute(Routes.HISTORY_COOKING) }
            ProfileRow(Icons.Filled.Receipt, stringResource(R.string.shopping_history_row), null) { onRoute(Routes.HISTORY_SHOPPING) }
            ProfileRow(Icons.Filled.Inventory2, stringResource(R.string.stock_history_row), null) { onRoute(Routes.HISTORY_STOCK) }

            SectionTitle(stringResource(R.string.settings))
            ProfileRow(Icons.Filled.Settings, stringResource(R.string.settings), stringResource(R.string.settings_desc)) { onRoute(Routes.SETTINGS) }
        }
    }
}

@Composable
private fun ProfileRow(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Hairline()
}
