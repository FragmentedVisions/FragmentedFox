/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.search.suggestions

import mozilla.components.browser.state.search.SearchEngine
import mozilla.components.browser.state.state.selectedOrDefaultSearchEngine
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.feature.search.ext.buildSuggestionsURL
import mozilla.components.feature.search.ext.canProvideSearchSuggestions
import mozilla.components.support.base.log.logger.Logger
import org.json.JSONException
import java.io.IOException

/**
 * Async function responsible for taking a URL and returning the results
 */
typealias SearchSuggestionFetcher = suspend (url: String) -> String?

/**
 *  Provides an interface to get search suggestions from a given SearchEngine.
 */
class SearchSuggestionClient {
    private val fetcher: SearchSuggestionFetcher
    private val logger = Logger("SearchSuggestionClient")

    val store: BrowserStore?
    private val private: Boolean
    var searchEngine: SearchEngine? = null
        private set

    internal constructor(
        store: BrowserStore?,
        searchEngine: SearchEngine?,
        fetcher: SearchSuggestionFetcher,
        private: Boolean = false,
    ) {
        this.store = store
        this.searchEngine = searchEngine
        this.fetcher = fetcher
        this.private = private
    }

    constructor(searchEngine: SearchEngine, fetcher: SearchSuggestionFetcher) :
        this(null, searchEngine, fetcher)

    constructor(
        store: BrowserStore,
        fetcher: SearchSuggestionFetcher,
        private: Boolean = false,
    ) : this(store, null, fetcher, private)

    /**
     * Exception types for errors caught while getting a list of suggestions
     */
    class FetchException : Exception("There was a problem fetching suggestions")
    class ResponseParserException : Exception("There was a problem parsing the suggestion response")

    /**
     * Gets search suggestions for a given query
     */
    suspend fun getSuggestions(query: String): List<String>? {
        val searchEngine = searchEngine ?: run {
            requireNotNull(store)

            val resolved = store.state.search.selectedOrDefaultSearchEngine(private = private)
            if (resolved == null) {
                logger.warn("No default search engine for fetching suggestions")
                return emptyList()
            } else {
                resolved
            }
        }

        if (!searchEngine.canProvideSearchSuggestions) {
            // This search engine doesn't support suggestions. Let's only return a default suggestion
            // for the entered text.
            return emptyList()
        }

        val suggestionsURL = searchEngine.buildSuggestionsURL(query)

        val parser = selectResponseParser(searchEngine)

        val suggestionResults = try {
            suggestionsURL?.let { fetcher(it) }
        } catch (_: IOException) {
            throw FetchException()
        }

        return try {
            suggestionResults?.let(parser)
        } catch (_: JSONException) {
            throw ResponseParserException()
        }
    }
}
