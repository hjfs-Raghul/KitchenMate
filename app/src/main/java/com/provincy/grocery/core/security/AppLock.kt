package com.provincy.grocery.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** AES-GCM encryption with a non-exportable key held in the Android Keystore. */
internal object KeystoreCipher {
    private const val ALIAS = "kitchenmate_pin_key"
    private const val PROVIDER = "AndroidKeyStore"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(plain), Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): ByteArray? = runCatching {
        val all = Base64.decode(encoded, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all.copyOfRange(0, 12))) }
        c.doFinal(all, 12, all.size - 12)
    }.getOrNull()
}

/**
 * Stores only a salted PBKDF2 hash of the PIN, and that hash is itself encrypted with a Keystore key.
 * The PIN is never stored or logged in plaintext.
 */
class PinManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("kitchenmate_lock", Context.MODE_PRIVATE)

    fun hasPin(): Boolean = prefs.contains(KEY)

    fun setPin(pin: String) {
        require(pin.length in 4..8 && pin.all { it.isDigit() }) { "PIN must be 4 to 8 digits" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val blob = salt + hash(pin, salt)
        prefs.edit().putString(KEY, KeystoreCipher.encrypt(blob)).apply()
    }

    fun verify(pin: String): Boolean {
        val blob = prefs.getString(KEY, null)?.let { KeystoreCipher.decrypt(it) } ?: return false
        if (blob.size <= 16) return false
        val salt = blob.copyOfRange(0, 16)
        val stored = blob.copyOfRange(16, blob.size)
        return MessageDigest.isEqual(stored, hash(pin, salt))
    }

    fun clear() = prefs.edit().remove(KEY).apply()

    private fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)).encoded

    private companion object { const val KEY = "pin_blob" }
}

/** Holds the lock state. The lock screen is drawn as an overlay, so navigation state survives locking. */
class LockController(private val pins: PinManager) {
    // Starts locked whenever a PIN exists, so protected content is never visible before settings load.
    private val _locked = MutableStateFlow(pins.hasPin())
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private var backgroundedAt = 0L
    private var failures = 0
    private var lockedOutUntil = 0L

    fun initialize(enabled: Boolean) { _locked.value = enabled && pins.hasPin() }
    fun onStopped() { backgroundedAt = System.currentTimeMillis() }

    /** Re-locks when the app returns after a short grace period away (camera and picker round trips stay unlocked). */
    fun onStarted(enabled: Boolean) {
        if (enabled && pins.hasPin() && backgroundedAt > 0 && System.currentTimeMillis() - backgroundedAt > GRACE_MS) _locked.value = true
    }

    fun secondsLockedOut(): Int = ((lockedOutUntil - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0)

    /** Returns true when unlocked. After five wrong attempts further tries are delayed for 30 seconds. */
    fun tryPin(pin: String): Boolean {
        if (secondsLockedOut() > 0) return false
        return if (pins.verify(pin)) { failures = 0; _locked.value = false; true } else {
            failures++
            if (failures >= 5) { failures = 0; lockedOutUntil = System.currentTimeMillis() + 30_000 }
            false
        }
    }

    fun unlockWithBiometric() { failures = 0; _locked.value = false }

    companion object {
        const val GRACE_MS = 20_000L
        fun biometricAvailable(context: Context): Boolean =
            BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }
}
