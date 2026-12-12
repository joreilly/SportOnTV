package dev.johnoreilly.sportontv

import com.russhwolf.settings.MapSettings
import dev.johnoreilly.sportontv.data.Guide
import dev.johnoreilly.sportontv.data.Sport
import dev.johnoreilly.sportontv.data.TvListing
import dev.johnoreilly.sportontv.data.TvListingsRepository
import dev.johnoreilly.sportontv.ui.Countries
import dev.johnoreilly.sportontv.ui.ListingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ListingsViewModelTest {
    private val today = LocalDate(2026, 11, 8)
    private var now = Instant.parse("2026-11-08T00:00:00Z")
    private val clock = object : Clock {
        override fun now() = this@ListingsViewModelTest.now
    }
    private val dispatcher = UnconfinedTestDispatcher()

    private fun listing(event: String, sport: String, hour: Int, hours: Int = 2): TvListing {
        val start = Instant.parse("2026-11-08T${hour.toString().padStart(2, '0')}:00:00Z")
        return TvListing(
            id = event,
            event = event,
            sport = sport,
            channel = "Sky Sports Main Event",
            startTime = start,
            endTime = start + hours.hours,
        )
    }

    private val sample = listOf(
        listing("Leinster v Sale", "Rugby", 17),
        listing("Stoke v West Brom", "Soccer", 11, hours = 3),
        listing("Abu Dhabi GP", "Motorsport", 13),
        listing("Spurs @ Cavaliers", "Basketball", 1),
    )

    private class FakeRepository(
        private val listings: List<TvListing> = emptyList(),
        var fails: Boolean = false,
        var sports: List<Sport> = Sports,
    ) : TvListingsRepository {
        val requests = mutableListOf<Pair<LocalDate, String>>()

        override suspend fun guide(date: LocalDate, region: String, forceRefresh: Boolean): Guide {
            requests += date to region
            if (fails) error("guide down")
            return Guide(sports, listings)
        }
    }

    private companion object {
        val Sports = listOf(
            Sport("Rugby", "Rugby", "🏉", selectedByDefault = true),
            Sport("Soccer", "Football", "⚽", selectedByDefault = true),
            Sport("Motorsport", "Motorsport", "🏎️", selectedByDefault = true),
            Sport("Basketball", "Basketball", "🏀"),
        )
    }

    private fun viewModel(repository: FakeRepository, settings: MapSettings = MapSettings()) =
        ListingsViewModel(repository, today, settings, clock)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun showsDefaultSportsSortedByStartTime() {
        val state = viewModel(FakeRepository(sample)).uiState.value

        assertEquals(listOf("Stoke v West Brom", "Abu Dhabi GP", "Leinster v Sale"), state.listings.map { it.id })
        assertEquals(7, state.days.size)
        assertFalse(state.isLoading)
    }

    @Test
    fun onlyIrelandAndTheUkAreOffered() {
        assertEquals(listOf("Ireland", "United Kingdom"), Countries)
    }

    @Test
    fun requestsTheSelectedCountrysRegion() {
        val repository = FakeRepository(sample)
        val viewModel = viewModel(repository)

        viewModel.selectCountry("United Kingdom")

        assertEquals(listOf(today to "ie", today to "uk"), repository.requests)
    }

    @Test
    fun defaultsToIrelandThenRemembersSelectedCountry() {
        val settings = MapSettings()
        val first = viewModel(FakeRepository(), settings)
        assertEquals("Ireland", first.uiState.value.country)

        first.selectCountry("United Kingdom")

        assertEquals("United Kingdom", viewModel(FakeRepository(), settings).uiState.value.country)
    }

    @Test
    fun countrySavedByEarlierVersionFallsBackToIreland() {
        val settings = MapSettings("sportontv.country" to "Canada")

        assertEquals("Ireland", viewModel(FakeRepository(), settings).uiState.value.country)
    }

    @Test
    fun togglingSportsFiltersWithoutAnotherRequest() {
        val repository = FakeRepository(sample)
        val viewModel = viewModel(repository)

        viewModel.toggleSport("Soccer")
        viewModel.toggleSport("Basketball")

        assertEquals(
            listOf("Spurs @ Cavaliers", "Abu Dhabi GP", "Leinster v Sale"),
            viewModel.uiState.value.listings.map { it.id },
        )
        assertEquals(1, repository.requests.size)
    }

    @Test
    fun sportsAndDefaultSelectionComeFromTheGuide() {
        val state = viewModel(FakeRepository(sample)).uiState.value

        assertEquals(listOf("Rugby", "Soccer", "Motorsport", "Basketball"), state.sports.map { it.id })
        assertEquals(setOf("Rugby", "Soccer", "Motorsport"), state.selectedSports)
    }

    @Test
    fun choiceOfSportsSurvivesReloadAndNewSportsStartUnselected() {
        val repository = FakeRepository(sample)
        val viewModel = viewModel(repository)
        viewModel.toggleSport("Soccer")

        repository.sports = Sports + Sport("Darts", "Darts", "🎯", selectedByDefault = true)
        viewModel.refresh()

        assertEquals(setOf("Rugby", "Motorsport"), viewModel.uiState.value.selectedSports)
        assertEquals("Darts", viewModel.uiState.value.sports.last().id)
    }

    @Test
    fun sportNoLongerOfferedIsDropped() {
        val repository = FakeRepository(sample)
        val viewModel = viewModel(repository)
        viewModel.toggleSport("Basketball")

        repository.sports = Sports.filterNot { it.id == "Basketball" }
        viewModel.refresh()

        assertEquals(setOf("Rugby", "Soccer", "Motorsport"), viewModel.uiState.value.selectedSports)
    }

    @Test
    fun changingDayRequestsThatDay() {
        val repository = FakeRepository(sample)
        val viewModel = viewModel(repository)
        val tomorrow = viewModel.uiState.value.days[1]

        viewModel.selectDay(tomorrow)

        assertEquals(tomorrow to "ie", repository.requests.last())
        assertEquals(tomorrow, viewModel.uiState.value.selectedDay)
    }

    @Test
    fun failureIsReportedWithNoListings() {
        val state = viewModel(FakeRepository(fails = true)).uiState.value

        assertTrue(state.loadFailed)
        assertTrue(state.listings.isEmpty())
        assertFalse(state.isLoading)
    }

    @Test
    fun refreshAfterFailureClearsIt() {
        val repository = FakeRepository(sample, fails = true)
        val viewModel = viewModel(repository)

        repository.fails = false
        viewModel.refresh()

        assertFalse(viewModel.uiState.value.loadFailed)
        assertEquals(3, viewModel.uiState.value.listings.size)
    }

    @Test
    fun finishedProgrammesAreHiddenButOnesStillOnAreShown() {
        // Stoke v West Brom runs 11:00-14:00, so at 13:30 it's still on.
        now = Instant.parse("2026-11-08T13:30:00Z")
        val state = viewModel(FakeRepository(sample)).uiState.value
        assertEquals(listOf("Stoke v West Brom", "Abu Dhabi GP", "Leinster v Sale"), state.listings.map { it.id })

        now = Instant.parse("2026-11-08T15:00:00Z")
        val later = viewModel(FakeRepository(sample)).uiState.value
        assertEquals(listOf("Leinster v Sale"), later.listings.map { it.id })
    }

    @Test
    fun listUpdatesEveryMinuteWithoutReloading() {
        now = Instant.parse("2026-11-08T13:59:30Z")
        val repository = FakeRepository(sample)
        val viewModel = viewModel(repository)
        assertTrue(viewModel.uiState.value.listings.any { it.id == "Stoke v West Brom" })

        now += 1.minutes
        dispatcher.scheduler.advanceTimeBy(1.minutes + 1.seconds)

        assertFalse(viewModel.uiState.value.listings.any { it.id == "Stoke v West Brom" })
        assertEquals(now, viewModel.uiState.value.now)
        assertEquals(1, repository.requests.size)
    }
}
