package fr.lisiere.system

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/** Le téléphone a un code, un schéma ou une empreinte. */
fun canLock(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

/** Demande l'empreinte ou le code du téléphone, puis appelle [onDone] ; rien si l'utilisateur renonce. */
fun unlock(activity: Activity, title: String, onDone: () -> Unit) {
    // Le verrouillage du téléphone a été retiré depuis : il n'y a plus rien à demander.
    if (!canLock(activity)) return onDone()
    val builder = BiometricPrompt.Builder(activity).setTitle(title)
    if (Build.VERSION.SDK_INT >= 30) {
        builder.setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
    } else {
        @Suppress("DEPRECATION")
        builder.setDeviceCredentialAllowed(true)
    }
    builder.build().authenticate(
        CancellationSignal(),
        activity.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onDone()
        },
    )
}
