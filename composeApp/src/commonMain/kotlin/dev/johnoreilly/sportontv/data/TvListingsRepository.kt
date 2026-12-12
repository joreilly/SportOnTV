package dev.johnoreilly.sportontv.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

data class TvListing(
    val id: String,
    val event: String,
    /** A [Sport.id]. */
    val sport: String,
    /** Every channel showing it, comma-separated. */
    val channel: String,
    val startTime: Instant,
    val endTime: Instant,
    val competition: String? = null,
    /** What the programme is about, from Sky's guide. */
    val description: String? = null,
)

fun TvListing.isOnAt(instant: Instant): Boolean = instant >= startTime && instant < endTime

/** The sports on offer, and the listings in all of them. */
data class Guide(val sports: List<Sport>, val listings: List<TvListing>)

interface TvListingsRepository {
    /** Live sport in every sport on [region]'s channels ("ie" or "uk") on [date]. */
    suspend fun guide(date: LocalDate, region: String, forceRefresh: Boolean = false): Guide
}

class GuideRepository(private val api: GuideApi) : TvListingsRepository {
    // So switching sports or back to a day already seen doesn't wait on the network.
    private val cache = mutableMapOf<Pair<LocalDate, String>, Guide>()
    private val cacheMutex = Mutex()

    override suspend fun guide(date: LocalDate, region: String, forceRefresh: Boolean): Guide {
        val key = date to region
        if (!forceRefresh) {
            cacheMutex.withLock { cache[key] }?.let { return it }
        }
        val response = api.liveSport(date, region)
        val guide = Guide(response.sports, response.programmes.mapNotNull { it.toListing() })
        cacheMutex.withLock { cache[key] = guide }
        return guide
    }
}

internal fun GuideProgrammeDto.toListing(): TvListing? {
    return TvListing(
        id = id,
        event = title,
        sport = sport,
        channel = channels.joinToString(", ").ifEmpty { return null },
        startTime = runCatching { Instant.parse(start) }.getOrNull() ?: return null,
        endTime = runCatching { Instant.parse(end) }.getOrNull() ?: return null,
        competition = competition,
        description = description?.takeIf { it.isNotBlank() },
    )
}
