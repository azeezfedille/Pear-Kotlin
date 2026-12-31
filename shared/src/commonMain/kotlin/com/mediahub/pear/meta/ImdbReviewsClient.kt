package com.mediahub.pear.meta

import com.mediahub.pear.data.PearJson
import com.mediahub.pear.net.Http
import com.mediahub.pear.net.HttpRequest
import com.mediahub.pear.net.attempt
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** One written verdict on the Discover preview, from a critic or a viewer. */
data class ReviewQuote(
    val id: String,
    val author: String,
    val score: String?,
    val text: String,
    /** Only ever http or https. */
    val url: String? = null,
)

private const val ENDPOINT = "https://caching.graphql.imdb.com/"
private const val IMDB_TIMEOUT_MILLIS = 10_000L

private const val CRITICS_QUERY =
    "query(\$id: ID!) { title(id: \$id) { metacritic { reviews(first: 8) { edges { node { reviewer site url score quote { value } } } } } } }"
private const val VIEWERS_QUERY =
    "query(\$id: ID!) { title(id: \$id) { featuredReviews(first: 5) { edges { node { id authorRating spoiler author { nickName } text { originalText { plainText } } } } } } }"

/**
 * Critic quotes (collected by Metacritic) and featured viewer reviews, as IMDb serves them to its own website
 * (spec: `IMDbReviewsClient.swift`). This is not a public API: there is no key and no promise it stays as it is.
 * Any failure just returns an empty list, and the preview hides that section.
 */
class ImdbReviewsClient(private val http: Http) {
    private val lock = Mutex()
    private val criticCache = HashMap<String, List<ReviewQuote>>()
    private val viewerCache = HashMap<String, List<ReviewQuote>>()

    suspend fun critics(imdb: String): List<ReviewQuote> {
        lock.withLock { criticCache[imdb] }?.let { return it }
        val title = fetch(CRITICS_QUERY, imdb, ImdbCriticResponse.serializer())?.data?.title ?: return emptyList()
        val out = title.metacritic?.reviews?.edges.orEmpty().mapIndexedNotNull { index, edge ->
            val c = edge.node
            val text = c.quote?.value?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
            val author = listOfNotNull(c.site, c.reviewer).filter { it.isNotEmpty() }.joinToString(" · ")
            ReviewQuote(
                id = "critic-$index",
                author = author.ifEmpty { "Critic" },
                score = c.score?.let { "$it/100" },
                text = text,
                url = c.url?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) },
            )
        }
        lock.withLock { criticCache[imdb] = out }
        return out
    }

    suspend fun viewers(imdb: String): List<ReviewQuote> {
        lock.withLock { viewerCache[imdb] }?.let { return it }
        val title = fetch(VIEWERS_QUERY, imdb, ImdbViewerResponse.serializer())?.data?.title ?: return emptyList()
        val out = title.featuredReviews?.edges.orEmpty().mapNotNull { edge ->
            val r = edge.node
            val text = r.text?.originalText?.plainText?.takeIf { it.isNotEmpty() }
            if (r.spoiler == true || text == null) return@mapNotNull null
            ReviewQuote(
                id = r.id,
                author = r.author?.nickName ?: "IMDb user",
                score = r.authorRating?.let { "★ $it/10" },
                text = text,
            )
        }
        lock.withLock { viewerCache[imdb] = out }
        return out
    }

    private suspend fun <T> fetch(query: String, imdb: String, serializer: KSerializer<T>): T? {
        if (!imdb.startsWith("tt")) return null
        val body = buildJsonObject {
            put("query", query)
            putJsonObject("variables") { put("id", imdb) }
        }.toString()
        return attempt {
            val reply = http.execute(
                HttpRequest(
                    url = ENDPOINT,
                    method = "POST",
                    headers = mapOf("Content-Type" to "application/json", "x-imdb-client-name" to "imdb-web-next"),
                    body = body,
                    timeoutMillis = IMDB_TIMEOUT_MILLIS,
                ),
            )
            if (reply.status == 200) PearJson.decodeFromString(serializer, reply.text) else null
        }
    }
}

// The two answers, only as deep as they are read.

@Serializable
private class ImdbCriticResponse(val data: Payload? = null) {
    @Serializable
    class Payload(val title: Title? = null)

    @Serializable
    class Title(val metacritic: Metacritic? = null)

    @Serializable
    class Metacritic(val reviews: Reviews? = null)

    @Serializable
    class Reviews(val edges: List<Edge>? = null)

    @Serializable
    class Edge(val node: Critic)

    @Serializable
    class Critic(
        val reviewer: String? = null,
        val site: String? = null,
        val url: String? = null,
        val score: Int? = null,
        val quote: Quote? = null,
    )

    @Serializable
    class Quote(val value: String? = null)
}

@Serializable
private class ImdbViewerResponse(val data: Payload? = null) {
    @Serializable
    class Payload(val title: Title? = null)

    @Serializable
    class Title(val featuredReviews: Reviews? = null)

    @Serializable
    class Reviews(val edges: List<Edge>? = null)

    @Serializable
    class Edge(val node: Review)

    @Serializable
    class Review(
        val id: String,
        val authorRating: Int? = null,
        val spoiler: Boolean? = null,
        val author: Author? = null,
        val text: Body? = null,
    )

    @Serializable
    class Author(val nickName: String? = null)

    @Serializable
    class Body(val originalText: Markdown? = null)

    @Serializable
    class Markdown(val plainText: String? = null)
}
