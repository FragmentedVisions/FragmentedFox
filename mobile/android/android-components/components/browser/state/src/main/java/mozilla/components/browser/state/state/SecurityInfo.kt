/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.browser.state.state

import java.security.cert.X509Certificate

/**
 * Security status of the connection for a `Session`.
 */
sealed class SecurityInfo {
    /**
     * Domain for which the SSL certificate used for the connection was issued.
     */
    open val host: String = ""

    /**
     * Name of the certificate authority who issued the SSL certificate used for the connection.
     */
    open val issuer: String = ""

    /**
     * SSL certificate used for the connection.
     */
    open val certificate: X509Certificate? = null

    /**
     * Whether the connection is secure or not.
     */
    val isSecure: Boolean = this is Secure

    open val hasMixedContent: Boolean = false

    open val hasActiveMixedContent: Boolean = false

    open val isException: Boolean = false

    open val isBlocked: Boolean = false

    /**
     * Connection is secured with a valid SSL certificate.
     */
    data class Secure(
        override val host: String = "",
        override val issuer: String = "",
        override val certificate: X509Certificate? = null,
        override val hasMixedContent: Boolean = false,
        override val isException: Boolean = false,
        override val hasActiveMixedContent: Boolean = false,
    ) : SecurityInfo()

    /**
     * Connection is is not secure. SSL certificate is missing or not valid.
     */
    data class Insecure(
        override val host: String = "",
        override val issuer: String = "",
        override val certificate: X509Certificate? = null,
        override val hasMixedContent: Boolean = false,
        override val isException: Boolean = false,
        override val isBlocked: Boolean = false,
        override val hasActiveMixedContent: Boolean = false,
    ) : SecurityInfo()

    /**
     * Security details of the current connection are not yet known.
     * This is the default state, transient until the needed details are loaded.
     */
    data object Unknown : SecurityInfo()

    companion object {
        /**
         * Helper factory of `SecurityInfo` instances.
         *
         * @param isSecure true if the tab is currently pointed to a URL with
         * a valid SSL certificate, otherwise false.
         * @param host domain for which the certificate was issued.
         * @param issuer name of the certificate authority who issued the SSL certificate.
         * @param certificate the certificate in question.
         * @param hasMixedContent true if mixed content was loaded or blocked.
         * @param isException true if a certificate security exception applies.
         * @param isBlocked true if access was blocked for security reasons.
         * @param hasActiveMixedContent true if active mixed content was loaded.
         *
         * @return an instance of `SecurityInfo`
         */
        fun from(
            isSecure: Boolean = false,
            host: String = "",
            issuer: String = "",
            certificate: X509Certificate? = null,
            hasMixedContent: Boolean = false,
            isException: Boolean = false,
            isBlocked: Boolean = false,
            hasActiveMixedContent: Boolean = false,
        ) = when (isSecure) {
            true -> Secure(host, issuer, certificate, hasMixedContent, isException, hasActiveMixedContent)
            false -> Insecure(host, issuer, certificate, hasMixedContent, isException, isBlocked, hasActiveMixedContent)
        }
    }
}
