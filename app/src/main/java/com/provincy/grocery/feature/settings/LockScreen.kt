package com.provincy.grocery.feature.settings

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.security.LockController
import com.provincy.grocery.data.repository.AppSettings
import kotlinx.coroutines.delay

/** Full-screen overlay shown while the app is locked. Navigation state underneath is preserved. */
@Composable
fun LockScreen(container: AppContainer, settings: AppSettings, activity: FragmentActivity) {
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var lockedSeconds by remember { mutableStateOf(0) }
    val canBiometric = settings.biometricEnabled && LockController.biometricAvailable(activity)
    val title = stringResource(R.string.unlock_title)
    val usePin = stringResource(R.string.use_pin)
    val tooMany = stringResource(R.string.too_many_attempts)
    val wrong = stringResource(R.string.wrong_pin)

    fun promptBiometric() {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { container.lock.unlockWithBiometric() }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title).setNegativeButtonText(usePin)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).build()
        prompt.authenticate(info)
    }

    LaunchedEffect(Unit) { if (canBiometric) promptBiometric() }
    LaunchedEffect(lockedSeconds) { if (lockedSeconds > 0) { delay(1000); lockedSeconds = container.lock.secondsLockedOut() } }

    fun submit() {
        if (pin.length < 4) return
        if (container.lock.tryPin(pin)) return
        pin = ""
        lockedSeconds = container.lock.secondsLockedOut()
        message = if (lockedSeconds > 0) tooMany else wrong
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(20.dp)) {
                repeat(maxOf(4, pin.length)) { i ->
                    val filled = i < pin.length
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(14.dp).then(
                            if (filled) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                            else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        )
                    )
                }
            }
            Text(
                if (lockedSeconds > 0) stringResource(R.string.try_again_in, lockedSeconds) else message.orEmpty(),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp).height(24.dp)
            )
            Spacer(Modifier.height(12.dp))
            val enabled = lockedSeconds == 0
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9")).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    row.forEach { d -> Key(d, enabled) { if (pin.length < 8) { pin += d; message = null } } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                Key("⌫", enabled) { pin = pin.dropLast(1) }
                Key("0", enabled) { if (pin.length < 8) { pin += "0"; message = null } }
                Key("OK", enabled && pin.length >= 4) { submit() }
            }
            if (canBiometric) TextButton(onClick = { promptBiometric() }, modifier = Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.use_biometric)) }
        }
    }
}

@Composable
private fun Key(label: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(72.dp), shape = CircleShape, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
        Text(label, style = MaterialTheme.typography.titleLarge)
    }
}
