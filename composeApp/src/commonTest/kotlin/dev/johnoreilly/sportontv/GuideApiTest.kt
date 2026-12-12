package dev.johnoreilly.sportontv

import dev.johnoreilly.sportontv.data.GuideApi
import dev.johnoreilly.sportontv.data.GuideException
import dev.johnoreilly.sportontv.data.GuideRepository
import dev.johnoreilly.sportontv.data.Sport
import dev.johnoreilly.sportontv.data.TvListing
import dev.johnoreilly.sportontv.data.isOnAt
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

internal const val SAMPLE_GUIDE = """
{"sports":[{"id":"Soccer","label":"Football","emoji":"⚽","selectedByDefault":true},
{"id":"Golf","label":"Golf","emoji":"⛳","selectedByDefault":false}],
"programmes":[{"id":"E1","title":"Man City v Chelsea","competition":"SNF","sport":"Soccer",
"description":"City welcome Chelsea to the Etihad.",
"start":"2026-12-12T17:00:00.000Z","end":"2026-12-12T19:45:00.000Z",
"channels":["Sky Sports Main Event","Sky Sports Premier League"]},
{"id":"E2","title":"No channels","sport":"Rugby","start":"2026-12-12T15:00:00.000Z",
"end":"2026-12-12T17:00:00.000Z","channels":[]}]}
"""

class GuideApiTest {
    private val date = LocalDate(2026, 12, 12)
    private val requests = mutableListOf<HttpRequestData>()

    private fun repository(body: String = SAMPLE_GUIDE, status: HttpStatusCode = HttpStatusCode.OK): GuideRepository {
        val client = HttpClient(MockEngine { request ->
            requests += request
            respond(body, status)
        })
        return GuideRepository(GuideApi(client, "https://proxy.example/"))
    }

    @Test
    fun requestsDayAndRegionFromProxy() = runTest {
        repository().guide(date, "uk").listings

        assertEquals("https://proxy.example/epg?d=2026-12-12&r=uk", requests.single().url.toString())
    }

    @Test
    fun mapsProgrammeWithChannelsJoined() = runTest {
        val listing = repository().guide(date, "ie").listings.first()

        assertEquals("Man City v Chelsea", listing.event)
        assertEquals("Soccer", listing.sport)
        assertEquals("Sky Sports Main Event, Sky Sports Premier League", listing.channel)
        assertEquals("SNF", listing.competition)
        assertEquals("City welcome Chelsea to the Etihad.", listing.description)
        assertEquals(Instant.parse("2026-12-12T17:00:00Z"), listing.startTime)
        assertEquals(Instant.parse("2026-12-12T19:45:00Z"), listing.endTime)
    }

    @Test
    fun returnsTheSportsOnOffer() = runTest {
        val sports = repository().guide(date, "ie").sports

        assertEquals(listOf("Soccer", "Golf"), sports.map { it.id })
        assertEquals(Sport("Soccer", "Football", "⚽", selectedByDefault = true), sports.first())
    }

    @Test
    fun oldResponseWithoutSportsStillParses() = runTest {
        val guide = repository("""{"programmes":[]}""").guide(date, "ie")

        assertTrue(guide.sports.isEmpty())
    }

    @Test
    fun leavesOutProgrammeWithNoChannels() = runTest {
        assertEquals(listOf("E1"), repository().guide(date, "ie").listings.map { it.id })
    }

    @Test
    fun errorStatusIsAnError() = runTest {
        val repository = repository("Upstream error", HttpStatusCode.BadGateway)

        assertFailsWith<GuideException> { repository.guide(date, "ie") }
    }

    @Test
    fun repeatQueryIsServedFromCacheUnlessForced() = runTest {
        val repository = repository()

        repository.guide(date, "ie")
        repository.guide(date, "ie")
        assertEquals(1, requests.size)

        repository.guide(date, "uk")
        assertEquals(2, requests.size)

        repository.guide(date, "ie", forceRefresh = true)
        assertEquals(3, requests.size)
    }

    @Test
    fun onNowIsFromStartUntilEnd() {
        val listing = TvListing(
            id = "1",
            event = "Stoke v West Brom",
            sport = "Soccer",
            channel = "Sky Sports+",
            startTime = Instant.parse("2026-12-12T11:30:00Z"),
            endTime = Instant.parse("2026-12-12T14:30:00Z"),
        )

        assertTrue(listing.isOnAt(Instant.parse("2026-12-12T11:30:00Z")))
        assertTrue(listing.isOnAt(Instant.parse("2026-12-12T14:29:00Z")))
        assertFalse(listing.isOnAt(Instant.parse("2026-12-12T14:30:00Z")))
        assertFalse(listing.isOnAt(Instant.parse("2026-12-12T11:29:00Z")))
    }
}
