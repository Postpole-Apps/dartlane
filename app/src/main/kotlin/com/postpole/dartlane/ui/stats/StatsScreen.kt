package com.postpole.dartlane.ui.stats

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.postpole.dartlane.R
import java.text.DateFormat
import java.util.Date

@Composable
fun StatsScreen(onBack: () -> Unit, viewModel: StatsViewModel = hiltViewModel()) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    StatsContent(state = state, onBack = onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatsContent(state: StatsUiState, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stats_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            when (state) {
                StatsUiState.Loading -> Unit
                StatsUiState.Empty -> Text(
                    stringResource(R.string.stats_empty),
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
                is StatsUiState.Content -> {
                    state.main?.let { TrackSection(R.string.stats_section_main, it) }
                    state.expert?.let { TrackSection(R.string.stats_section_expert, it) }
                }
            }
        }
    }
}

@Composable
private fun TrackSection(titleRes: Int, stats: TrackStats) {
    Text(
        stringResource(titleRes),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp)
            .semantics { heading() },
    )
    StatRow(pluralStringResource(R.plurals.stats_levels_cleared, stats.cleared, stats.cleared))
    StatRow(pluralStringResource(R.plurals.stats_clean_clears, stats.clean, stats.clean))
    StatRow(pluralStringResource(R.plurals.stats_total_bumps, stats.totalBumps, stats.totalBumps))
    stats.firstClearAt?.let { at ->
        val locale = LocalConfiguration.current.locales[0]
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(at))
        StatRow(stringResource(R.string.stats_first_clear, date))
    }
}

@Composable
private fun StatRow(text: String) {
    ListItem(headlineContent = { Text(text) })
}
