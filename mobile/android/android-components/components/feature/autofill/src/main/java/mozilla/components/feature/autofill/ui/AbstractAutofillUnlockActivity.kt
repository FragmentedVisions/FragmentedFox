/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.autofill.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Parcel
import android.service.autofill.FillResponse
import android.view.WindowManager
import android.view.autofill.AutofillManager
import android.widget.inline.InlinePresentationSpec
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.feature.autofill.AutofillConfiguration
import mozilla.components.feature.autofill.authenticator.Authenticator
import mozilla.components.feature.autofill.authenticator.createAuthenticator
import mozilla.components.feature.autofill.facts.emitAutofillLock
import mozilla.components.feature.autofill.handler.FillRequestHandler
import mozilla.components.feature.autofill.handler.MAX_LOGINS
import mozilla.components.feature.autofill.structure.ParsedStructure
import mozilla.components.support.utils.ext.getParcelableExtraCompat

/**
 * Activity responsible for unlocking the autofill service by asking the user to verify with a
 * fingerprint or alternative device unlocking mechanism.
 */
abstract class AbstractAutofillUnlockActivity : FragmentActivity() {
    abstract val configuration: AutofillConfiguration

    private var parsedStructure: ParsedStructure? = null
    private var imeSpec: InlinePresentationSpec? = null
    private var maxSuggestionCount: Int = MAX_LOGINS
    private val fillHandler by lazy { FillRequestHandler(context = applicationContext, configuration) }
    private val authenticator: Authenticator? by lazy { createAuthenticator(this, configuration) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        val rawBytes = intent.getByteArrayExtra(EXTRA_PARSED_STRUCTURE)
        if (rawBytes == null) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        val structure = with(Parcel.obtain()) {
            try {
                unmarshall(rawBytes, 0, rawBytes.size)
                setDataPosition(0)
                ParsedStructure(this)
            } catch (_: RuntimeException) {
                null
            } finally {
                recycle()
            }
        }
        if (structure == null || structure.packageName.isBlank()) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        parsedStructure = structure
        imeSpec = intent.getImeSpec()
        maxSuggestionCount = intent.getIntExtra(EXTRA_MAX_SUGGESTION_COUNT, MAX_LOGINS)

        val currentAuthenticator = authenticator
        if (currentAuthenticator == null) {
            // If no authenticator is available then we just bail here. Instead we should ask the user to
            // enroll, or show an error message instead.
            // https://github.com/mozilla-mobile/android-components/issues/9756
            setResult(RESULT_CANCELED)
            finish()
        } else if (savedInstanceState == null) {
            currentAuthenticator.prompt(this, PromptCallback())
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        authenticator?.onActivityResult(requestCode, resultCode)
    }

    internal inner class PromptCallback : Authenticator.Callback {
        override fun onAuthenticationError() {
            emitAutofillLock(unlocked = false)

            setResult(RESULT_CANCELED)
            finish()
        }

        override fun onAuthenticationSucceeded() {
            configuration.lock.unlock()
            val structure = parsedStructure
            if (structure == null) {
                emitAutofillLock(unlocked = true)
                setResult(RESULT_CANCELED)
                finish()
                return
            }

            val spec = imeSpec
            val maxSuggestions = maxSuggestionCount
            lifecycleScope.launch(Dispatchers.IO) {
                val result: FillResponse? = try {
                    val builder = fillHandler.handle(structure, forceUnlock = true, maxSuggestions)
                    builder.build(this@AbstractAutofillUnlockActivity, configuration, spec)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }

                withContext(Dispatchers.Main) {
                    if (isFinishing || isDestroyed) {
                        return@withContext
                    }
                    emitAutofillLock(unlocked = true)
                    if (result == null) {
                        setResult(RESULT_CANCELED)
                    } else {
                        val replyIntent = Intent().apply {
                            putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, result)
                        }
                        setResult(RESULT_OK, replyIntent)
                    }
                    finish()
                }
            }
        }

        override fun onAuthenticationFailed() = Unit
    }

    companion object {
        const val EXTRA_PARSED_STRUCTURE = "parsed_structure"
        const val EXTRA_IME_SPEC = "ime_spec"
        const val EXTRA_MAX_SUGGESTION_COUNT = "max_suggestion_count"
    }
}

internal fun Intent.getImeSpec(): InlinePresentationSpec? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        getParcelableExtraCompat(
            AbstractAutofillUnlockActivity.EXTRA_IME_SPEC,
            InlinePresentationSpec::class.java,
        )
    } else {
        null
    }
}
