/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.logins.ui

import android.app.KeyguardManager
import android.content.DialogInterface
import android.content.Intent
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.fragment.app.FragmentActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import mozilla.components.ui.widgets.withCenterAlignedButtons
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.ext.secure
import org.mozilla.fenix.settings.biometric.BiometricPromptFeature

/**
 * Allows handling of biometric authentication with compose.
 */
interface BiometricAuthenticationUtils {
    /**
     * Checks if the appropriate SDK version and hardware capabilities are met to use the feature.
     *
     * @param activity The base activity.
     */
    fun canUseBiometricAuthentication(activity: FragmentActivity): Boolean

    /**
     * Prompts the biometric authentication dialog, adapted to be called from a composable context.
     * @param title The title of the authentication prompt.
     * @param activity The base activity.
     * @param onAuthSuccess Callback triggered when biometric authentication succeeds.
     * @param onAuthFailure Callback triggered when biometric authentication fails.
     */
    fun showBiometricPromptForCompose(
        title: String,
        activity: FragmentActivity,
        onAuthSuccess: () -> Unit,
        onAuthFailure: () -> Unit,
    )

    /**
     * Checks if the user has a secure lock screen.
     * @param activity The base activity.
     */
    fun canUsePinVerification(activity: FragmentActivity): Boolean

    /**
     * Prompts a warning dialog, in case the user hasn't set a secure lock.
     * @param activity The base activity.
     * @param onAuthSuccess Callback triggered when the user chooses to continue without a pin.
     * @param onAuthFailure Callback triggered when the user cancels or navigates to security settings.
     */
    fun showPinWarningPrompt(
        activity: FragmentActivity,
        onAuthSuccess: () -> Unit,
        onAuthFailure: () -> Unit = {},
    )
}

/**
 * Default implementation of [BiometricAuthenticationUtils].
 */
object DefaultBiometricUtils : BiometricAuthenticationUtils {
    override fun canUseBiometricAuthentication(activity: FragmentActivity): Boolean {
        val biometricManager = BiometricManager.from(activity)
        return BiometricPromptFeature.canUseFeature(biometricManager)
    }

    override fun showBiometricPromptForCompose(
        title: String,
        activity: FragmentActivity,
        onAuthSuccess: () -> Unit,
        onAuthFailure: () -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)

        val biometricPrompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onAuthFailure()
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onAuthSuccess()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    override fun canUsePinVerification(activity: FragmentActivity): Boolean {
        val manager = activity.getSystemService<KeyguardManager>()
        return manager?.isKeyguardSecure == true
    }

    /**
     * Builds an intent to be used for starting an activity that will display the pin verification dialog.
     * @param title The title of the pin verification prompt.
     * @param activity The base activity.
     */
    @Suppress("Deprecation")
    fun getConfirmDeviceCredentialIntent(title: String, activity: FragmentActivity): Intent? {
        val manager = activity.getSystemService<KeyguardManager>()
        if (manager != null) {
            val confirmDeviceCredentialIntent = manager.createConfirmDeviceCredentialIntent(
                activity.resources.getString(R.string.logins_biometric_prompt_message_pin),
                title,
            )
            return confirmDeviceCredentialIntent
        } else {
            return null
        }
    }

    override fun showPinWarningPrompt(
        activity: FragmentActivity,
        onAuthSuccess: () -> Unit,
        onAuthFailure: () -> Unit,
    ) {
        if (activity.components.settings.shouldShowSecurityPinWarning) {
            showPinDialogWarning(activity, onAuthSuccess, onAuthFailure)
        } else {
            onAuthSuccess()
        }
    }
}

private fun showPinDialogWarning(
    activity: FragmentActivity,
    onIgnorePinWarning: () -> Unit,
    onCancel: () -> Unit,
) {
    MaterialAlertDialogBuilder(activity).apply {
        setTitle(context.resources.getString(R.string.logins_warning_dialog_title_2))
        setMessage(
            context.resources.getString(R.string.logins_warning_dialog_message_2),
        )

        setNegativeButton(
            context.resources.getString(R.string.logins_warning_dialog_later),
        ) { _: DialogInterface, _ ->
            onIgnorePinWarning()
        }

        setPositiveButton(
            context.resources.getString(R.string.logins_warning_dialog_set_up_now),
        ) { it: DialogInterface, _ ->
            it.dismiss()
            onCancel()
            val intent = Intent(Settings.ACTION_SECURITY_SETTINGS)
            context.startActivity(intent)
        }

        setOnCancelListener {
            onCancel()
        }
    }.create().withCenterAlignedButtons().apply {
        show()
        secure(activity)
    }
    activity.components.settings.incrementSecureWarningCount()
}
