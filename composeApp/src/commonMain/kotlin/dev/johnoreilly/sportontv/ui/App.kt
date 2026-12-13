package dev.johnoreilly.sportontv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.johnoreilly.sportontv.data.Sport
import dev.johnoreilly.sportontv.data.TvListing
import dev.johnoreilly.sportontv.data.isOnAt
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Instant

@Composable
fun App(pullToRefresh: Boolean = true) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        val viewModel = koinViewModel<ListingsViewModel>()
        val state by viewModel.uiState.collectAsState()
        ListingsScreen(
            state = state,
            onDaySelected = viewModel::selectDay,
            onCountrySelected = viewModel::selectCountry,
            onSportToggled = viewModel::toggleSport,
            onRefresh = viewModel::refresh,
            pullToRefresh = pullToRefresh,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListingsScreen(
    state: ListingsUiState,
    onDaySelected: (LocalDate) -> Unit,
    onCountrySelected: (String) -> Unit,
    onSportToggled: (String) -> Unit,
    onRefresh: () -> Unit,
    pullToRefresh: Boolean = true,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sport on TV") },
                actions = {
                    CountryDropdown(state.country, onCountrySelected)
                    TextButton(onClick = onRefresh, enabled = !state.isLoading) { Text("Refresh") }
                },
            )
        },
    ) { padding ->
        // On a wide desktop window, a full-width list is hard to scan.
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                ChipRow(state.days, { dayLabel(it, state.days.first()) }, { it == state.selectedDay }, onDaySelected)
                ChipRow(state.sports, { "${it.emoji} ${it.label}" }, { it.id in state.selectedSports }, { onSportToggled(it.id) })

                Box(Modifier.fillMaxWidth().height(4.dp)) {
                    if (state.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                }

                val content: @Composable () -> Unit = {
                    when {
                        state.listings.isNotEmpty() -> Listings(state)
                        state.isLoading -> Unit
                        state.loadFailed -> EmptyState("Couldn't load listings.", action = "Try again", onAction = onRefresh)
                        state.selectedSports.isEmpty() -> EmptyState("Pick a sport to see what's on.")
                        else -> EmptyState(
                            "Nothing on ${dayPhrase(state.selectedDay, state.days.first())} for " +
                                state.sports.filter { it.id in state.selectedSports }
                                    .joinToString { it.label.lowercase() } + ".",
                        )
                    }
                }
                if (pullToRefresh) {
                    PullToRefreshBox(
                        isRefreshing = state.isLoading && state.listings.isNotEmpty(),
                        onRefresh = onRefresh,
                        // Without clipping, the resting indicator's shadow shows below the chips.
                        modifier = Modifier.fillMaxSize().clipToBounds(),
                    ) { content() }
                } else {
                    // With a TV remote, scrolling a focused row into view at the top of the list
                    // reads as a pull and leaves the indicator stuck; Refresh is in the top bar.
                    Box(Modifier.fillMaxSize()) { content() }
                }
            }
        }
    }
}

@Composable
private fun Listings(state: ListingsUiState) {
    val (onNow, later) = state.listings.partition { it.isOnAt(state.now) }
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    val onToggle = { id: String -> expanded = if (id in expanded) expanded - id else expanded + id }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onNow.isNotEmpty()) {
            section("On now", onNow, state.now, state.sports, expanded, onToggle)
            if (later.isNotEmpty()) section("Later", later, state.now, state.sports, expanded, onToggle)
        } else {
            section(null, later, state.now, state.sports, expanded, onToggle)
        }
    }
}

private fun LazyListScope.section(
    title: String?,
    listings: List<TvListing>,
    now: Instant,
    sports: List<Sport>,
    expanded: Set<String>,
    onToggle: (String) -> Unit,
) {
    if (title != null) {
        item(key = "header-$title") {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
        }
    }
    items(listings, key = TvListing::id) {
        ListingCard(
            listing = it,
            sport = sports.firstOrNull { sport -> sport.id == it.sport },
            isLive = it.isOnAt(now),
            isExpanded = it.id in expanded,
            onToggle = { onToggle(it.id) },
        )
    }
}

@Composable
private fun ListingCard(
    listing: TvListing,
    sport: Sport?,
    isLive: Boolean,
    isExpanded: Boolean,
    onToggle: () -> Unit,
) {
    val canExpand = listing.description != null
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .then(
                if (canExpand) {
                    Modifier.clickable(
                        onClickLabel = if (isExpanded) "Hide details" else "Show details",
                        onClick = onToggle,
                    )
                } else {
                    Modifier
                },
            ),
        border = if (isLive) BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Fixed width so every title lines up, whatever the time's digits.
            Column(Modifier.width(56.dp)) {
                Text(localTime(listing.startTime), style = MaterialTheme.typography.titleMedium)
                if (isLive) {
                    LiveBadge()
                } else {
                    Text(
                        "to ${localTime(listing.endTime)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    listing.event,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(sport?.emoji, listing.competition ?: sport?.label ?: listing.sport).joinToString(" "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    listing.channel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (isExpanded && listing.description != null) {
                    Text(
                        "${localTime(listing.startTime)} – ${localTime(listing.endTime)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(listing.description, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (canExpand) {
                Text(
                    if (isExpanded) "▴" else "▾",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LiveBadge() {
    Row(
        modifier = Modifier.padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.error, CircleShape))
        Text(
            "LIVE",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun EmptyState(message: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun CountryDropdown(selected: String, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text("$selected ▾") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Countries.forEach { country ->
                DropdownMenuItem(
                    text = { Text(country) },
                    onClick = {
                        expanded = false
                        if (country != selected) onSelected(country)
                    },
                )
            }
        }
    }
}

@Composable
private fun <T> ChipRow(
    items: List<T>,
    label: (T) -> String,
    isSelected: (T) -> Boolean,
    onClick: (T) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items) { item ->
            FilterChip(
                selected = isSelected(item),
                onClick = { onClick(item) },
                label = { Text(label(item)) },
            )
        }
    }
}

private fun localTime(instant: Instant): String {
    val time = instant.toLocalDateTime(TimeZone.currentSystemDefault()).time
    return "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"
}

private fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.plus(DatePeriod(days = 1)) -> "Tomorrow"
    else -> "${day.dayOfWeek.shortName()} ${day.day}"
}

/** For sentences: "today", "tomorrow", "on Mon 14". */
private fun dayPhrase(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "today"
    today.plus(DatePeriod(days = 1)) -> "tomorrow"
    else -> "on ${dayLabel(day, today)}"
}

private fun DayOfWeek.shortName(): String = name.take(3).lowercase().replaceFirstChar(Char::uppercase)
