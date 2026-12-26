package com.example.spool.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spool.data.MediaItemEntity
import com.example.spool.data.PlaylistSummary
import com.example.spool.data.TextNormalizer
import com.example.spool.domain.PlaylistOrder
import com.example.spool.ui.theme.Ember
import com.example.spool.ui.theme.Ink

private fun songsLabel(count: Int) = if (count == 1) "1 song" else "$count songs"

@Composable
fun NewPlaylistButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, Ember)
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = Ember)
        Spacer(Modifier.width(8.dp))
        Text("New playlist", color = Ember)
    }
}

@Composable
fun PlaylistRow(playlist: PlaylistSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val cover = playlist.coverUri
        if (cover != null) {
            MediaThumb(
                uri = cover,
                seed = playlist.name,
                isVideo = false,
                modifier = Modifier.size(52.dp),
                corner = 12.dp,
                sizePx = 200
            )
        } else {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Ember.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = Ember)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                playlist.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                songsLabel(playlist.songCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PlaylistHeader(
    playlist: PlaylistSummary,
    onBack: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Column(Modifier.weight(1f)) {
            Text(
                playlist.name,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                songsLabel(playlist.songCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "Playlist options")
            }
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                shape = RoundedCornerShape(18.dp),
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ) {
                DropdownMenuItem(
                    text = { Text("Rename") },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, tint = Ember) },
                    onClick = {
                        menu = false
                        onRename()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete playlist", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menu = false
                        onDelete()
                    }
                )
            }
        }
    }
}

/** Play in order, shuffle, and add songs. */
@Composable
fun PlaylistButtons(
    hasSongs: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onAdd: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onPlay,
            enabled = hasSongs,
            colors = ButtonDefaults.buttonColors(containerColor = Ember, contentColor = Ink),
            modifier = Modifier.weight(1f)
        ) { Text("Play") }
        OutlinedButton(
            onClick = onShuffle,
            enabled = hasSongs,
            border = BorderStroke(1.dp, if (hasSongs) Ember else MaterialTheme.colorScheme.outline),
            modifier = Modifier.weight(1f)
        ) { Text("Shuffle", color = if (hasSongs) Ember else Color.Unspecified) }
        OutlinedButton(
            onClick = onAdd,
            border = BorderStroke(1.dp, Ember),
            modifier = Modifier.weight(1f)
        ) { Text("Add songs", color = Ember) }
    }
}

@Composable
fun NamePlaylistDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    val clean = PlaylistOrder.cleanName(text)
    val save = {
        if (clean.isNotEmpty()) {
            onConfirm(clean)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title, style = MaterialTheme.typography.headlineMedium) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(60) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                label = { Text("Name") },
                placeholder = { Text("Late night, Gym, Road trip…") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Ember,
                    focusedLabelColor = Ember,
                    cursorColor = Ember
                )
            )
        },
        confirmButton = {
            TextButton(enabled = clean.isNotEmpty(), onClick = { save() }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** From a song's ⋮ menu: tick the playlists it belongs in, or make a new one. */
@Composable
fun AddToPlaylistDialog(item: MediaItemEntity, vm: MusicViewModel, onDismiss: () -> Unit) {
    val playlists by vm.playlists.collectAsState()
    val memberOf by remember(item.uri) { vm.playlistsContaining(item.uri) }
        .collectAsState(initial = emptyList())
    var creating by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Add to playlist", style = MaterialTheme.typography.headlineMedium) },
        text = {
            Column {
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(playlists, key = { it.id }) { playlist ->
                        val inside = playlist.id in memberOf
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (inside) vm.removeFromPlaylist(playlist.id, item.uri)
                                    else vm.addToPlaylist(playlist.id, listOf(item.uri))
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                if (inside) {
                                    Icon(Icons.Filled.Check, contentDescription = "In playlist", tint = Ember)
                                }
                            }
                            Text(
                                playlist.name,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (inside) Ember else Color.Unspecified
                            )
                            Text(
                                songsLabel(playlist.songCount),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { creating = true }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = Ember)
                            Text("New playlist", color = Ember)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )

    if (creating) {
        NamePlaylistDialog(
            title = "New playlist",
            initial = "",
            confirmLabel = "Create",
            onDismiss = { creating = false },
            onConfirm = { name ->
                vm.createPlaylist(name, alsoAdd = item.uri)
                onDismiss()
            }
        )
    }
}

/** Tick many songs at once and add them to a playlist. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongPickerSheet(
    playlistName: String,
    songs: List<MediaItemEntity>,
    alreadyIn: Set<String>,
    onAdd: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    val needle = remember(query) { TextNormalizer.normalize(query) }
    val shown = remember(songs, alreadyIn, needle) {
        songs.filter { it.uri !in alreadyIn && (needle.isEmpty() || it.searchKey.contains(needle)) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier
                .fillMaxHeight(0.9f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                "Add songs to “$playlistName”",
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                placeholder = { Text("Search your songs") },
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Ember,
                    cursorColor = Ember
                )
            )
            LazyColumn(Modifier.weight(1f)) {
                if (shown.isEmpty()) {
                    item {
                        Text(
                            if (songs.isEmpty()) "No songs found." else "No songs to add.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                items(shown, key = { it.uri }) { song ->
                    val ticked = song.uri in picked
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (ticked) picked.remove(song.uri) else picked.add(song.uri)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = ticked,
                            onCheckedChange = {
                                if (ticked) picked.remove(song.uri) else picked.add(song.uri)
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = Ember,
                                checkmarkColor = Ink
                            )
                        )
                        MediaThumb(
                            uri = song.uri,
                            seed = song.artist,
                            isVideo = false,
                            modifier = Modifier.size(40.dp),
                            corner = 8.dp,
                            sizePx = 120
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                song.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                song.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Button(
                onClick = {
                    onAdd(picked.toList())
                    onDismiss()
                },
                enabled = picked.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = Ember, contentColor = Ink),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            ) {
                Text(if (picked.isEmpty()) "Pick songs" else "Add ${songsLabel(picked.size)}")
            }
        }
    }
}