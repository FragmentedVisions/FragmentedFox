/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.service.digitalassetlinks.local

import androidx.core.net.toUri
import mozilla.components.concept.fetch.Client
import mozilla.components.concept.fetch.Headers.Names.CONTENT_TYPE
import mozilla.components.concept.fetch.Headers.Values.CONTENT_TYPE_APPLICATION_JSON
import mozilla.components.concept.fetch.Request
import mozilla.components.concept.fetch.Response
import mozilla.components.service.digitalassetlinks.AssetDescriptor
import mozilla.components.service.digitalassetlinks.IncludeStatement
import mozilla.components.service.digitalassetlinks.Relation
import mozilla.components.service.digitalassetlinks.Statement
import mozilla.components.service.digitalassetlinks.StatementListFetcher
import mozilla.components.service.digitalassetlinks.StatementResult
import mozilla.components.service.digitalassetlinks.TIMEOUT
import mozilla.components.service.digitalassetlinks.ext.safeFetch
import mozilla.components.support.ktx.android.org.json.asSequence
import mozilla.components.support.ktx.kotlin.sanitizeURL
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Builds a list of statements by sending HTTP requests to the given website.
 */
class StatementApi(private val httpClient: Client) : StatementListFetcher {

    /**
     * Lazily list all the statements in the given [source] website.
     * If include statements are present, they will be resolved lazily.
     */
    override fun listStatements(source: AssetDescriptor.Web): Sequence<Statement> {
        val url = source.site.toUri().buildUpon()
            .path("/.well-known/assetlinks.json")
            .build()
            .toString()
        return getWebsiteStatementList(url, seenSoFar = mutableSetOf(), depth = 0)
    }

    /**
     * Recursively download all the website statements.
     * @param assetLinksUrl URL to download.
     * @param seenSoFar URLs that have been downloaded already.
     * Used to prevent infinite loops.
     */
    private fun getWebsiteStatementList(
        assetLinksUrl: String,
        seenSoFar: MutableSet<String>,
        depth: Int,
    ): Sequence<Statement> {
        val sanitizedUrl = assetLinksUrl.sanitizeURL()
        if (!sanitizedUrl.toUri().scheme.equals("https", ignoreCase = true)) {
            return emptySequence()
        }
        if (depth > MAX_INCLUDE_DEPTH || seenSoFar.size >= MAX_FETCHED_URLS || sanitizedUrl in seenSoFar) {
            return emptySequence()
        }
        seenSoFar.add(sanitizedUrl)

        val request = Request(
            url = sanitizedUrl,
            method = Request.Method.GET,
            connectTimeout = TIMEOUT,
            readTimeout = TIMEOUT,
            redirect = Request.Redirect.MANUAL,
            cookiePolicy = Request.CookiePolicy.OMIT,
            private = true,
        )
        val response = httpClient.safeFetch(request)?.let { res ->
            val contentTypes = res.headers.getAll(CONTENT_TYPE)
            if (contentTypes.any { it.contains(CONTENT_TYPE_APPLICATION_JSON, ignoreCase = true) }) {
                res
            } else {
                res.close()
                null
            }
        }

        val statements = response?.let { parseStatementResponse(response) }.orEmpty()
        return sequence<Statement> {
            val includeStatements = mutableListOf<IncludeStatement>()
            // Yield all statements that have already been downloaded
            statements.forEach { statement ->
                when (statement) {
                    is Statement -> yield(statement)
                    is IncludeStatement -> includeStatements.add(statement)
                }
            }
            if (depth < MAX_INCLUDE_DEPTH) {
                yieldAll(
                    includeStatements.asSequence().flatMap {
                        getWebsiteStatementList(it.include, seenSoFar, depth + 1)
                    },
                )
            }
        }
    }

    /**
     * Parse the JSON [Response] returned by the website.
     */
    private fun parseStatementResponse(response: Response): List<StatementResult> {
        val responseBody = response.use { response.body.string() }
        return try {
            val responseJson = JSONArray(responseBody)
            parseStatementListJson(responseJson)
        } catch (e: JSONException) {
            emptyList()
        }
    }

    private fun parseStatementListJson(json: JSONArray): List<StatementResult> {
        return (0 until json.length()).asSequence()
            .flatMap { i ->
                try {
                    parseStatementJson(json.getJSONObject(i))
                } catch (_: JSONException) {
                    emptySequence()
                }
            }
            .toList()
    }

    private fun parseStatementJson(json: JSONObject): Sequence<StatementResult> {
        val include = json.optString("include")
        if (include.isNotEmpty()) {
            return sequenceOf(IncludeStatement(include))
        }

        val relationTypes = Relation.entries.toTypedArray()
        val relations = json.getJSONArray("relation")
            .asSequence { i -> getString(i) }
            .mapNotNull { relation -> relationTypes.find { relation == it.kindAndDetail } }

        return relations.flatMap { relation ->
            val target = json.getJSONObject("target")
            val assets = when (target.getString("namespace")) {
                "web" -> sequenceOf(
                    AssetDescriptor.Web(site = target.getString("site")),
                )
                "android_app" -> {
                    val packageName = target.getString("package_name")
                    target.getJSONArray("sha256_cert_fingerprints")
                        .asSequence { i -> getString(i) }
                        .map { fingerprint -> AssetDescriptor.Android(packageName, fingerprint) }
                }
                else -> emptySequence()
            }

            assets.map { asset -> Statement(relation, asset) }
        }
    }

    companion object {
        private const val MAX_INCLUDE_DEPTH = 1
        private const val MAX_FETCHED_URLS = 10
    }
}
