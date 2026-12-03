package com.example.service

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object BiometricHelper {
    fun canAuthenticate(activity: FragmentActivity): Boolean {
        return runCatching {
            val manager = BiometricManager.from(activity)
            val res = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            res == BiometricManager.BIOMETRIC_SUCCESS
        }.onFailure { err ->
            CrashLogger.recordError(activity, "BiometricHelper", "Biometric capability check failed", err)
        }.getOrDefault(false)
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        runCatching {
            val executor = ContextCompat.getMainExecutor(activity)
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }
            }
            val prompt = BiometricPrompt(activity, executor, callback)
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButtonText(negativeButtonText)
                .build()
            prompt.authenticate(info)
        }.onFailure { err ->
            CrashLogger.recordError(activity, "BiometricHelper", "Biometric prompt failed", err)
            onError(err.localizedMessage ?: "Biometric unavailable")
        }
    }
}
