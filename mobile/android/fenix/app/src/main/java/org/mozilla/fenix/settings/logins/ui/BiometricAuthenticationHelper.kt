/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.logins.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

/**
 *  The UI host for displaying the Biometric Authentication dialog
 *
 *  @param title The title of the authentication prompt.
 *  @param onAuthSuccess Callback triggered when biometric authentication succeeds.
 *  @param onAuthFailure Callback triggered when biometric authentication fails.
 */
@Composable
internal fun BiometricAuthenticationDialog(
    title: String,
    onAuthSuccess: () -> Unit,
    onAuthFailure: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    if (activity == null) {
        LaunchedEffect(Unit) { onAuthFailure() }
        return
    }

    if (DefaultBiometricUtils.canUseBiometricAuthentication(activity = activity)) {
        ShowBiometricAuthenticationDialog(
            title = title,
            activity = activity,
            onAuthSuccess = onAuthSuccess,
            onAuthFailure = onAuthFailure,
        )
    } else if (DefaultBiometricUtils.canUsePinVerification(activity = activity)) {
        ShowPinVerificationDialog(
            title = title,
            activity = activity,
            onAuthSuccess = onAuthSuccess,
            onAuthFailure = onAuthFailure,
        )
    } else {
        ShowPinWarningDialog(
            activity = activity,
            onAuthSuccess = onAuthSuccess,
            onAuthFailure = onAuthFailure,
        )
    }
}

@Composable
private fun ShowBiometricAuthenticationDialog(
    title: String,
    activity: FragmentActivity,
    onAuthSuccess: () -> Unit,
    onAuthFailure: () -> Unit,
) {
    var hasPrompted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!hasPrompted) {
            hasPrompted = true
            DefaultBiometricUtils.showBiometricPromptForCompose(
                title = title,
                activity = activity,
                onAuthSuccess = onAuthSuccess,
                onAuthFailure = onAuthFailure,
            )
        }
    }
}

@Composable
private fun ShowPinVerificationDialog(
    title: String,
    activity: FragmentActivity,
    onAuthSuccess: () -> Unit,
    onAuthFailure: () -> Unit,
) {
    var hasPrompted by rememberSaveable { mutableStateOf(false) }
    val startForResult =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result: ActivityResult ->
            if (result.resultCode == Activity.RESULT_OK) {
                onAuthSuccess()
            } else {
                onAuthFailure()
            }
        }

    LaunchedEffect(Unit) {
        if (!hasPrompted) {
            hasPrompted = true
            val intent = DefaultBiometricUtils.getConfirmDeviceCredentialIntent(
                title = title,
                activity = activity,
            )
            if (intent != null) {
                startForResult.launch(intent)
            } else {
                onAuthFailure()
            }
        }
    }
}

@Composable
private fun ShowPinWarningDialog(
    activity: FragmentActivity,
    onAuthSuccess: () -> Unit,
    onAuthFailure: () -> Unit,
) {
    var hasPrompted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!hasPrompted) {
            hasPrompted = true
            DefaultBiometricUtils.showPinWarningPrompt(
                activity = activity,
                onAuthSuccess = onAuthSuccess,
                onAuthFailure = onAuthFailure,
            )
        }
    }
}
