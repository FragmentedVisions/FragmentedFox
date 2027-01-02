/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.trackingprotection.adaptive

import androidx.core.net.toUri
import java.util.Locale

/**
 * Local URL cleaner mirroring GhostVision's click-redirect unwrapping and
 * tracking-parameter stripping for copied and shared links.
 */
object GhostUrlCleaner {
    private data class RedirectRule(
        val hosts: Set<String> = emptySet(),
        val hostSuffixes: List<String> = emptyList(),
        val pathPrefix: String,
        val params: List<String>,
    )

    private val CLICK_REDIRECT_RULES = listOf(
        RedirectRule(
            hosts = setOf("l.facebook.com", "lm.facebook.com", "m.facebook.com"),
            pathPrefix = "/l.php",
            params = listOf("u"),
        ),
        RedirectRule(
            hosts = setOf("l.instagram.com"),
            pathPrefix = "/",
            params = listOf("u"),
        ),
        RedirectRule(
            hosts = setOf("out.reddit.com"),
            pathPrefix = "/",
            params = listOf("url"),
        ),
        RedirectRule(
            hosts = setOf("www.google.com", "google.com"),
            pathPrefix = "/url",
            params = listOf("q", "url"),
        ),
        RedirectRule(
            hosts = setOf("www.youtube.com", "youtube.com"),
            pathPrefix = "/redirect",
            params = listOf("q"),
        ),
        RedirectRule(
            hosts = setOf("clicks.trx-hub.com"),
            pathPrefix = "/",
            params = listOf("q"),
        ),
        RedirectRule(
            hosts = setOf("go.skimresources.com", "go.redirectingat.com"),
            pathPrefix = "/",
            params = listOf("url"),
        ),
        RedirectRule(
            hosts = setOf("click.linksynergy.com"),
            pathPrefix = "/",
            params = listOf("murl"),
        ),
        RedirectRule(
            hosts = setOf(
                "www.anrdoezrs.net",
                "www.dpbolvw.net",
                "www.jdoqocy.com",
                "www.kqzyfj.com",
                "www.tkqlhce.com",
            ),
            pathPrefix = "/",
            params = listOf("url"),
        ),
        RedirectRule(
            hosts = setOf("t.umblr.com"),
            pathPrefix = "/redirect",
            params = listOf("z"),
        ),
        RedirectRule(
            hosts = setOf("slack-redir.net"),
            pathPrefix = "/link",
            params = listOf("url"),
        ),
        RedirectRule(
            hosts = setOf("gate.sc"),
            pathPrefix = "/",
            params = listOf("url"),
        ),
        RedirectRule(
            hosts = setOf("vk.com"),
            pathPrefix = "/away.php",
            params = listOf("to"),
        ),
        RedirectRule(
            hosts = setOf("steamcommunity.com"),
            pathPrefix = "/linkfilter",
            params = listOf("u", "url"),
        ),
        RedirectRule(
            hosts = setOf("disq.us"),
            pathPrefix = "/url",
            params = listOf("url"),
        ),
        RedirectRule(
            hostSuffixes = listOf("safelinks.protection.outlook.com"),
            pathPrefix = "/",
            params = listOf("url"),
        ),
    )

    private val EXACT_TRACKING_PARAMS = setOf(
        "fbclid", "gclid", "gbraid", "wbraid", "dclid", "gclsrc", "msclkid", "yclid",
        "mc_cid", "mc_eid", "igshid", "igsh", "s_kwcid", "vero_id", "vero_conv",
        "oly_enc_id", "oly_anon_id", "_hsenc", "_hsmi", "hsctatracking", "mkt_tok",
        "trk_contact", "trk_msg", "trk_module", "trk_sid", "wickedid", "rb_clickid",
        "twclid", "ttclid", "li_fat_id", "sccid", "sclid", "spm", "ref_src", "ref_url",
        "__twitter_impression",
    )

    private val TRACKING_PARAM_PREFIXES = listOf("utm_", "ga_", "pk_", "mtm_", "hsa_")

    private val SI_STRIP_HOSTS = setOf("youtube.com", "youtu.be", "spotify.com")

    /**
     * Unwraps known click-tracker redirects and strips tracking query parameters from [rawUrl].
     * Returns [rawUrl] unchanged if it is not HTTP(S), malformed, or has nothing to clean.
     */
    fun clean(rawUrl: String): String {
        val unwrapped = unwrapRedirect(rawUrl)
        val working = unwrapped ?: rawUrl
        val stripped = stripTrackingParams(working)
        return stripped ?: working
    }

    /**
     * Cleans [rawUrl] when GhostVision and its link-cleaning toggle are enabled,
     * recording the cleaned-link metric and activity entry when the URL changed.
     */
    fun cleanIfEnabled(
        rawUrl: String?,
        blocker: AdaptiveTrackerBlockerController,
        isPrivate: Boolean,
    ): String? {
        if (rawUrl.isNullOrEmpty()) return rawUrl
        val currentState = blocker.state.value
        if (!currentState.enabled || !currentState.stripLinkTrackers) return rawUrl
        val cleaned = clean(rawUrl)
        if (cleaned != rawUrl) {
            blocker.recordExternalLinkCleaned(cleanedUrl = cleaned, isPrivate = isPrivate)
        }
        return cleaned
    }

    private fun unwrapRedirect(rawUrl: String): String? {
        val uri = try {
            rawUrl.toUri()
        } catch (_: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val path = (uri.encodedPath ?: "/").lowercase(Locale.ROOT)

        for (rule in CLICK_REDIRECT_RULES) {
            val exactMatch = host in rule.hosts
            val suffixMatch = rule.hostSuffixes.any { suffix ->
                host == suffix || host.endsWith(".$suffix")
            }
            if (!exactMatch && !suffixMatch) continue
            if (!path.startsWith(rule.pathPrefix)) continue

            for (param in rule.params) {
                val candidate = try {
                    uri.getQueryParameter(param)
                } catch (_: Exception) {
                    null
                } ?: continue
                val target = try {
                    candidate.toUri()
                } catch (_: Exception) {
                    continue
                }
                val targetScheme = target.scheme?.lowercase(Locale.ROOT) ?: continue
                if (targetScheme != "http" && targetScheme != "https") continue
                val userInfo = target.encodedUserInfo
                if (!userInfo.isNullOrEmpty()) continue
                val targetHost = target.host?.lowercase(Locale.ROOT) ?: continue
                if (targetHost.isEmpty() || targetHost == host) continue
                return candidate
            }
        }
        return null
    }

    private fun stripTrackingParams(rawUrl: String): String? {
        val uri = try {
            rawUrl.toUri()
        } catch (_: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val rawQuery = uri.encodedQuery
        if (rawQuery.isNullOrEmpty()) return null

        val names = try {
            uri.queryParameterNames
        } catch (_: Exception) {
            return null
        }
        if (names.isEmpty()) return null

        val lowerNames = names.map { it.lowercase(Locale.ROOT) }.toSet()
        if (
            "oauth_token" in lowerNames ||
            "saml" in lowerNames ||
            "samlrequest" in lowerNames ||
            "samlresponse" in lowerNames ||
            ("code" in lowerNames && "state" in lowerNames)
        ) {
            return null
        }

        val parts = rawQuery.split('&')
        val kept = ArrayList<String>(parts.size)
        var removed = false
        for (part in parts) {
            if (part.isEmpty()) continue
            val eqIndex = part.indexOf('=')
            val rawName = if (eqIndex >= 0) part.substring(0, eqIndex) else part
            val decodedName = try {
                java.net.URLDecoder.decode(rawName, "UTF-8")
            } catch (_: Exception) {
                rawName
            }
            if (isTrackingParam(decodedName, host)) {
                removed = true
            } else {
                kept.add(part)
            }
        }
        if (!removed) return null

        return uri.buildUpon()
            .encodedQuery(if (kept.isEmpty()) null else kept.joinToString("&"))
            .build()
            .toString()
    }

    private fun isTrackingParam(name: String, host: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        if (lower == "si" && isSiHost(host)) return true
        if (lower in EXACT_TRACKING_PARAMS) return true
        return TRACKING_PARAM_PREFIXES.any { lower.startsWith(it) }
    }

    private fun isSiHost(host: String): Boolean =
        SI_STRIP_HOSTS.any { base -> host == base || host.endsWith(".$base") }
}
