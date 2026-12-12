package dev.johnoreilly.sportontv.data

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A sport the app offers, as the proxy defines it. */
@Serializable
data class Sport(
    val id: String,
    val label: String,
    val emoji: String,
    /** Shown when the app starts, before the user changes anything. */
    val selectedByDefault: Boolean = false,
)

/** One live sport programme, as served by the proxy's `/epg` route. */
@Serializable
data class GuideProgrammeDto(
    val id: String,
    val title: String,
    val competition: String? = null,
    /** A [Sport.id]. */
    val sport: String,
    val channels: List<String>,
    val description: String? = null,
    /** ISO-8601 instants. */
    val start: String,
    val end: String,
)

@Serializable
data class GuideResponse(
    val sports: List<Sport> = emptyList(),
    val programmes: List<GuideProgrammeDto> = emptyList(),
)

class GuideException(message: String) : Exception(message)

/**
 * The Cloudflare Worker in `proxy/`, which reads Sky's TV guide for a region's channels and serves
 * the live sport on them, cached so every user shares one set of requests to Sky.
 */
class GuideApi(
    private val client: HttpClient,
    proxyUrl: String,
) {
    private val endpoint = "${proxyUrl.trimEnd('/')}/epg"
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Live sport on [region]'s channels ("ie" or "uk") on [date], in that region's time, and the
     * sports the app offers.
     */
    suspend fun liveSport(date: LocalDate, region: String): GuideResponse {
        val response = client.get(endpoint) {
            parameter("d", date.toString())
            parameter("r", region)
        }
        if (!response.status.isSuccess()) {
            throw GuideException("TV guide returned ${response.status.value}")
        }
        return json.decodeFromString<GuideResponse>(response.bodyAsText())
    }
}
