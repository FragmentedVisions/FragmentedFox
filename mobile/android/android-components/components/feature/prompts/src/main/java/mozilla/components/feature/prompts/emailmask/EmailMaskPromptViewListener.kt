/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.prompts.emailmask

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.browser.state.action.ContentAction
import mozilla.components.browser.state.selector.findCustomTabOrSelectedTab
import mozilla.components.browser.state.selector.findTabOrCustomTabOrSelectedTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.prompt.PromptRequest
import mozilla.components.concept.storage.Login
import mozilla.components.concept.storage.LoginHint
import mozilla.components.feature.prompts.concept.EmailMaskPromptView
import mozilla.components.feature.prompts.consumePromptFrom
import mozilla.components.support.base.log.logger.Logger

/**
 * Displays a [EmailMaskPromptBarView] for a site after receiving a [PromptRequest.EmailMaskPrompt]
 * when a user clicks into an email field on a registration form, they will see a suggestion for an email mask
 * that can be used for filling in the password field.
 *
 * @property browserStore The [BrowserStore] this feature should subscribe to.
 * @property emailMaskBar The view where the email mask prompt will be inflated.
 * @property emailMaskDelegate Delegate that handles side effects when the user interacts with the email mask prompt.
 * @property sessionId This is the id of the session which requested the prompt.
 */
internal class EmailMaskPromptViewListener(
    private val browserStore: BrowserStore,
    private val emailMaskBar: EmailMaskPromptView,
    private val emailMaskDelegate: EmailMaskDelegate,
    private var sessionId: String? = null,
) : EmailMaskPromptView.Listener {
    private val logger = Logger("EmailMaskPromptViewListener")

    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var maskFetchJob: Job? = null
    var logins: List<Login>? = null

    init {
        emailMaskBar.emailMaskPromptListener = this
    }

    internal fun stop() {
        maskFetchJob?.cancel()
        maskFetchJob = null
    }

    internal fun handleEmailMaskRequest(logins: List<Login>?) {
        this.logins = logins
        emailMaskBar.showPrompt()
    }

    /**
     * Dismisses the current email mask prompt.
     *
     * @param promptRequest The specific prompt to dismiss. When provided, only that prompt is
     * consumed, avoiding accidentally dismissing a concurrently added [PromptRequest.SelectLoginPrompt].
     * @param consumeRequest Whether to invoke onDismiss and dispatch ConsumePromptRequestAction.
     */
    @Suppress("TooGenericExceptionCaught")
    fun dismissCurrentEmailMaskPrompt(
        promptRequest: PromptRequest.SelectLoginPrompt? = null,
        consumeRequest: Boolean = true,
    ) {
        try {
            if (promptRequest != null) {
                if (consumeRequest) {
                    promptRequest.onDismiss()
                    browserStore.state.findTabOrCustomTabOrSelectedTab(sessionId)?.id?.let { tabId ->
                        browserStore.dispatch(
                            ContentAction.ConsumePromptRequestAction(tabId, promptRequest),
                        )
                    }
                }
                emailMaskBar.hidePrompt()
                return
            }

            if (consumeRequest) {
                browserStore.consumePromptFrom<PromptRequest.SelectLoginPrompt>(sessionId) {
                    it.onDismiss()
                }
            }
        } catch (e: RuntimeException) {
            logger.error("Can't dismiss this prompt", e)
        }
        emailMaskBar.hidePrompt()
    }

    override fun shouldShowEmailMaskCfr() = emailMaskDelegate.shouldShowEmailMaskCfr()

    override fun onEmailMaskCfrDismissed() {
        emailMaskDelegate.onEmailMaskCfrDismissed()
    }

    override fun onEmailMaskPromptClick() {
        if (maskFetchJob?.isActive == true) {
            return
        }

        maskFetchJob = scope.launch {
            // Explicitly switch to the IO thread here to avoid blocking the main thread and causing UI slowdowns.
            val emailMask = withContext(Dispatchers.IO) {
                val tab = browserStore.state.findCustomTabOrSelectedTab(sessionId)
                val tabUrl = tab?.content?.url
                if (tabUrl == null) {
                    logger.error("Selected tab URL was null")
                    null
                } else {
                    emailMaskDelegate.onEmailMaskClick(if (tab.content.private) "" else tabUrl)
                }
            } ?: return@launch

            val emailMaskTemplateLogin = logins?.firstOrNull { it.hint == LoginHint.EMAIL_MASK }
                ?: run {
                    dismissCurrentEmailMaskPrompt()
                    return@launch
                }

            val emailMaskLogin = emailMaskTemplateLogin.copy(username = emailMask)

            browserStore.consumePromptFrom<PromptRequest.SelectLoginPrompt>(sessionId) {
                it.onConfirm(emailMaskLogin)
            }

            emailMaskBar.hidePrompt()
        }
    }
}
