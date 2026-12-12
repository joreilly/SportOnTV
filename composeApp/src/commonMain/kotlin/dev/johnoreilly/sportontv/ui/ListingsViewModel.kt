package dev.johnoreilly.sportontv.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.russhwolf.settings.Settings
import dev.johnoreilly.sportontv.data.Sport
import dev.johnoreilly.sportontv.data.TvListing
import dev.johnoreilly.sportontv.data.TvListingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private const val IRELAND = "Ireland"

// App-specific, as desktop's default store is shared with every other Java app for this user.
private const val COUNTRY_SETTING = "sportontv.country"

/** The countries the proxy has Sky's TV guide for, with its region code for each. */
private val Regions = mapOf(IRELAND to "ie", "United Kingdom" to "uk")

val Countries = Regions.keys.toList()

data class ListingsUiState(
    val days: List<LocalDate>,
    val selectedDay: LocalDate,
    val country: String,
    /** From the proxy, so it's empty until the first load. */
    val sports: List<Sport> = emptyList(),
    /** [Sport.id]s. */
    val selectedSports: Set<String> = emptySet(),
    val listings: List<TvListing> = emptyList(),
    val loadFailed: Boolean = false,
    val isLoading: Boolean = false,
    /** Updated every minute, so the UI can mark what's on now. */
    val now: Instant = Instant.DISTANT_PAST,
)

class ListingsViewModel(
    private val repository: TvListingsRepository,
    today: LocalDate,
    private val settings: Settings,
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val days = List(DAYS_SHOWN) { today.plus(DatePeriod(days = it)) }

    private val _uiState = MutableStateFlow(
        ListingsUiState(
            days = days,
            selectedDay = today,
            // A country saved by an earlier version may no longer be offered.
            country = settings.getStringOrNull(COUNTRY_SETTING)?.takeIf { it in Countries } ?: IRELAND,
        ),
    )
    val uiState: StateFlow<ListingsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    // Every sport for the current day and country, including what's already finished.
    private var loaded: List<TvListing> = emptyList()

    // Until the user picks, the proxy's defaults apply. After that, their choice stays.
    private var hasChosenSports = false

    init {
        load()
        // Keeps "on now" and the hiding of finished listings current while the app stays open.
        viewModelScope.launch {
            while (true) {
                delay(1.minutes)
                publish()
            }
        }
    }

    fun selectDay(day: LocalDate) = changeAndLoad { copy(selectedDay = day) }

    fun selectCountry(country: String) {
        settings.putString(COUNTRY_SETTING, country)
        changeAndLoad { copy(country = country) }
    }

    // The loaded listings already cover every sport, so this needs no request.
    fun toggleSport(id: String) {
        hasChosenSports = true
        _uiState.update {
            it.copy(selectedSports = if (id in it.selectedSports) it.selectedSports - id else it.selectedSports + id)
        }
        publish()
    }

    fun refresh() = load(forceRefresh = true)

    /** For a different day or country: clears the list so the old one doesn't show while loading. */
    private fun changeAndLoad(change: ListingsUiState.() -> ListingsUiState) {
        loaded = emptyList()
        _uiState.update { it.change().copy(listings = emptyList()) }
        load()
    }

    private fun load(forceRefresh: Boolean = false) {
        loadJob?.cancel()
        val request = _uiState.value
        _uiState.update { it.copy(isLoading = true) }
        loadJob = viewModelScope.launch {
            val region = Regions.getValue(request.country)
            val guide = try {
                repository.guide(request.selectedDay, region, forceRefresh)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (guide != null) loaded = guide.listings.sortedBy(TvListing::startTime)
            _uiState.update { state ->
                if (guide == null) return@update state.copy(loadFailed = true, isLoading = false)
                val ids = guide.sports.mapTo(mutableSetOf()) { it.id }
                state.copy(
                    sports = guide.sports,
                    selectedSports = if (hasChosenSports) {
                        // Drop any sport the proxy no longer offers.
                        state.selectedSports.filterTo(mutableSetOf()) { it in ids }
                    } else {
                        guide.sports.filter { it.selectedByDefault }.mapTo(mutableSetOf()) { it.id }
                    },
                    loadFailed = false,
                    isLoading = false,
                )
            }
            publish()
        }
    }

    // Today's list would otherwise start with everything that's already over.
    private fun publish() {
        val now = clock.now()
        _uiState.update { state ->
            state.copy(listings = loaded.filter { it.sport in state.selectedSports && it.endTime > now }, now = now)
        }
    }

    private companion object {
        const val DAYS_SHOWN = 7
    }
}
