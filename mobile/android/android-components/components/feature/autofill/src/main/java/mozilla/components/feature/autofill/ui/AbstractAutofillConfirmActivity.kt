/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.autofill.ui

import android.app.Dialog
import android.app.assist.AssistStructure
import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.service.autofill.Dataset
import android.view.WindowManager
import android.view.autofill.AutofillManager
import android.widget.inline.InlinePresentationSpec
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.feature.autofill.AutofillConfiguration
import mozilla.components.feature.autofill.R
import mozilla.components.feature.autofill.facts.emitAutofillConfirmationFact
import mozilla.components.feature.autofill.handler.EXTRA_LOGIN_ID
import mozilla.components.feature.autofill.handler.FillRequestHandler
import mozilla.components.feature.autofill.structure.RawStructure
import mozilla.components.feature.autofill.structure.toRawStructure
import mozilla.components.support.utils.ext.getParcelableExtraCompat
import mozilla.components.ui.widgets.withCenterAlignedButtons

/**
 * Activity responsible for asking the user to confirm before autofilling a third-party app. It is
 * shown in situations where the authenticity of an application could not be confirmed automatically
 * with "Digital Asset Links".
 */
abstract class AbstractAutofillConfirmActivity : FragmentActivity() {
    abstract val configuration: AutofillConfiguration

    private var rawStructure: RawStructure? = null
    private var loginId: String? = null
    private var imeSpec: InlinePresentationSpec? = null
    private val fillHandler by lazy { FillRequestHandler(context = applicationContext, configuration) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        if (!configuration.lock.keepUnlocked()) {
            cancel()
            return
        }

        val structure: AssistStructure? = intent.getParcelableExtraCompat(
            AutofillManager.EXTRA_ASSIST_STRUCTURE,
            AssistStructure::class.java,
        )
        val extraLoginId = intent.getStringExtra(EXTRA_LOGIN_ID)
        if (extraLoginId == null || structure == null) {
            cancel()
            return
        }
        rawStructure = structure.toRawStructure()
        loginId = extraLoginId
        imeSpec = intent.getImeSpec()

        if (savedInstanceState == null) {
            val fragment = AutofillConfirmFragment()
            fragment.show(supportFragmentManager, "confirm_fragment")
        }
    }

    /**
     * Confirms the autofill request and returns the credentials to the autofill framework.
     */
    internal fun confirm() {
        if (!configuration.lock.keepUnlocked()) {
            cancel()
            return
        }
        val structure = rawStructure
        val targetLoginId = loginId
        if (structure == null || targetLoginId == null) {
            cancel()
            return
        }

        val spec = imeSpec
        lifecycleScope.launch(Dispatchers.IO) {
            val result: Dataset? = try {
                val builder = fillHandler.handleConfirmation(structure, targetLoginId)
                builder?.build(this@AbstractAutofillConfirmActivity, configuration, spec)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

            withContext(Dispatchers.Main) {
                if (isFinishing || isDestroyed) {
                    return@withContext
                }
                if (result == null) {
                    emitAutofillConfirmationFact(confirmed = false)
                    setResult(RESULT_CANCELED)
                } else {
                    val replyIntent = Intent().apply {
                        putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, result)
                    }
                    emitAutofillConfirmationFact(confirmed = true)
                    setResult(RESULT_OK, replyIntent)
                }
                finish()
            }
        }
    }

    /**
     * Cancels the autofill request.
     */
    internal fun cancel() {
        emitAutofillConfirmationFact(confirmed = false)

        setResult(RESULT_CANCELED)
        finish()
    }
}

internal class AutofillConfirmFragment : DialogFragment() {
    private val configuration: AutofillConfiguration
        get() = getConfirmActivity().configuration
    private var hasResponded = false

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(
                getString(R.string.mozac_feature_autofill_confirmation_title),
            )
            .setMessage(
                getString(R.string.mozac_feature_autofill_confirmation_authenticity, configuration.applicationName),
            )
            .setPositiveButton(R.string.mozac_feature_autofill_confirmation_yes) { _, _ -> confirmRequest() }
            .setNegativeButton(R.string.mozac_feature_autofill_confirmation_no) { _, _ -> cancelRequest() }
            .create()
            .withCenterAlignedButtons()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        cancelRequest()
    }

    private fun confirmRequest() {
        if (hasResponded) return
        hasResponded = true
        getConfirmActivity()
            .confirm()
    }

    private fun cancelRequest() {
        if (hasResponded) return
        hasResponded = true
        getConfirmActivity()
            .cancel()
    }

    private fun getConfirmActivity(): AbstractAutofillConfirmActivity {
        return requireActivity() as AbstractAutofillConfirmActivity
    }
}
