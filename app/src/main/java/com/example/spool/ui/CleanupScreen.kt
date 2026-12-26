package com.example.spool.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spool.data.MediaItemEntity
import com.example.spool.data.Prefs
import com.example.spool.domain.Habits
import com.example.spool.ui.theme.Ember
import com.example.spool.ui.theme.Ink

private data class ReviewRow(
    val item: MediaItemEntity,
    val detail: String,
    val urgent: Boolean,
    val markedByDefault: Boolean
)

/** The card on Songs that leads to the clean-up screen. */
@Composable
fun CleanupBanner(due: Int, toReview: Int, onOpen: () -> Unit) {
    val text = buildString {
        if (due > 0) append(if (due == 1) "1 song due for deletion" else "$due songs due for deletion")
        if (due > 0 && toReview > 0) append(" · ")
        if (toReview > 0) append("$toReview to review")
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Ember.copy(alpha = 0.12f))
            .clickable(onClick = onOpen)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = Ember)
        Column(Modifier.weight(1f)) {
            Text("Clean-up suggestions", style = MaterialTheme.typography.titleMedium)
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text("Review", style = MaterialTheme.typography.labelLarge, color = Ember)
    }
}

@Composable
fun CleanupScreen(vm: MusicViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by vm.cleanup.collectAsState()
    var tab by rememberSaveable { mutableStateOf(0) } // 0 = to delete, 1 = rarely played
    // A ticked box means "delete this". Songs that are due start ticked.
    val marked = remember { mutableStateMapOf<String, Boolean>() }
    val now = System.currentTimeMillis()

    LaunchedEffect(Unit) { vm.refreshCleanup() }
    BackHandler { onBack() }

    val rows = if (tab == 0) {
        state.skipped.map { s ->
            val due = Habits.isDue(s.firstSkipAt, now)
            val days = Habits.daysLeft(s.firstSkipAt, now)
            val when_ = when {
                due -> "Due for deletion"
                days == 1 -> "1 day left"
                else -> "$days days left"
            }
            ReviewRow(s.item, "$when_ · skipped ${s.skips}×", urgent = due, markedByDefault = due)
        }
    } else {
        state.rare.map { r ->
            ReviewRow(
                r.item,
                if (r.plays == 0) "Not played in ${Habits.RARE_DAYS} days"
                else "Played once in ${Habits.RARE_DAYS} days",
                urgent = false,
                markedByDefault = false
            )
        }
    }
    val chosen = rows.filter { marked[it.item.uri] ?: it.markedByDefault }.map { it.item }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Clean up", style = MaterialTheme.typography.headlineMedium)
        }

        Row(
            Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                0 to "To delete (${state.skipped.size})",
                1 to "Rarely played (${state.rare.size})"
            ).forEach { (index, label) ->
                FilterChip(
                    selected = tab == index,
                    onClick = { tab = index },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Ember.copy(alpha = 0.18f),
                        selectedLabelColor = Ember
                    )
                )
            }
        }

        Text(
            if (tab == 0) {
                "Songs you skipped early. They're listed for deletion ${Habits.SKIP_DELETE_DAYS} " +
                        "days after the first skip. Playing one through or hearting it takes it off " +
                        "this list, and Keep protects it. Nothing is deleted until you confirm."
            } else {
                "Songs you've played once or never in the last ${Habits.RARE_DAYS} days. " +
                        "Keep what you still want, and tick the rest to delete."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
        )

        if (rows.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                val watched = ((now - Prefs.trackingSince(context)) / Habits.DAY_MS).toInt()
                Text(
                    when {
                        tab == 0 -> "Nothing here. Songs you skip early will show up here."
                        watched < Habits.RARE_DAYS ->
                            "Cue has been learning what you play for $watched days. " +
                                    "Suggestions start after ${Habits.RARE_DAYS} days of listening."
                        else -> "No rarely played songs right now."
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(rows, key = { it.item.uri }) { row ->
                    val isMarked = marked[row.item.uri] ?: row.markedByDefault
                    ReviewItemRow(
                        row = row,
                        marked = isMarked,
                        onToggle = { marked[row.item.uri] = !isMarked },
                        onKeep = { vm.keepSongs(listOf(row.item.uri)) }
                    )
                }
            }
        }

        // Delete bar
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = { vm.trashSongs(chosen) },
                enabled = chosen.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Ink
                ),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Delete ${chosen.size} selected") }
            Text(
                "They go to the trash, and you can restore them for about 30 days.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun ReviewItemRow(
    row: ReviewRow,
    marked: Boolean,
    onToggle: () -> Unit,
    onKeep: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Checkbox(
            checked = marked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.error,
                checkmarkColor = Ink
            )
        )
        MediaThumb(
            uri = row.item.uri,
            seed = row.item.artist,
            isVideo = false,
            modifier = Modifier.size(44.dp),
            corner = 10.dp,
            sizePx = 160
        )
        Column(Modifier.weight(1f)) {
            Text(
                row.item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                row.item.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                row.detail,
                style = MaterialTheme.typography.labelMedium,
                color = if (row.urgent) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onKeep) { Text("Keep") }
    }
}