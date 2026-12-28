package com.example.spool.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.spool.data.MediaItemEntity
import com.example.spool.domain.ClockFormat
import com.example.spool.domain.CutMode
import com.example.spool.domain.CutPlan
import com.example.spool.ui.theme.Ember
import com.example.spool.ui.theme.Ink
import com.example.spool.ui.theme.SpoolGradient
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CutScreen(vm: MusicViewModel, item: MediaItemEntity) {
    val context = LocalContext.current
    val cutState by vm.cutState.collectAsState()
    val running = cutState is CutState.Running

    // The editor has its own small player, so the main one is left alone
    val exo = remember(item.uri) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(item.uri))
                prepare()
                playWhenReady = false
            }
    }
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }

    var duration by remember { mutableLongStateOf(maxOf(item.durationMs, 0L)) }
    var position by remember { mutableLongStateOf(0L) }
    var startMs by remember { mutableLongStateOf(0L) }
    var endMs by remember { mutableLongStateOf(Long.MAX_VALUE) } // "to the end of the file"
    var mode by rememberSaveable { mutableStateOf(CutMode.KEEP) }

    val end = minOf(endMs, duration)
    val start = minOf(startMs, maxOf(0L, end - CutPlan.MIN_GAP_MS))

    // Follows the playhead, and plays the preview the way the result will sound
    LaunchedEffect(exo, mode, start, end) {
        while (true) {
            val d = exo.duration
            if (d > 0L && d != duration) duration = d
            val pos = exo.currentPosition
            position = pos
            if (exo.isPlaying) {
                when (mode) {
                    CutMode.KEEP -> when {
                        pos >= end -> {
                            exo.pause()
                            exo.seekTo(start)
                        }
                        pos < start - 300L -> exo.seekTo(start)
                    }
                    CutMode.REMOVE -> if (pos >= start && pos < end) {
                        if (end >= duration) {
                            exo.pause()
                            exo.seekTo(start)
                        } else {
                            exo.seekTo(end) // skip the part being removed
                        }
                    }
                }
            }
            delay(80)
        }
    }

    fun setStart(value: Long) {
        startMs = value.coerceIn(0L, maxOf(0L, end - CutPlan.MIN_GAP_MS))
        exo.seekTo(startMs)
    }

    fun setEnd(value: Long) {
        endMs = value.coerceIn(minOf(duration, start + CutPlan.MIN_GAP_MS), duration)
        exo.seekTo(endMs)
    }

    fun togglePlay() {
        if (exo.isPlaying) {
            exo.pause()
            return
        }
        val pos = exo.currentPosition
        when (mode) {
            CutMode.KEEP -> if (pos < start || pos >= end) exo.seekTo(start)
            CutMode.REMOVE -> if (pos >= start && pos < end) {
                exo.seekTo(if (end >= duration) 0L else end)
            }
        }
        exo.play()
    }

    val pieces = CutPlan.pieces(mode, start, end, duration)
    val valid = CutPlan.isValid(pieces, duration)
    val kept = CutPlan.keptMs(pieces)

    BackHandler { if (!running) vm.closeCutter() }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (!running) vm.closeCutter() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(Modifier.weight(1f)) {
                Text("Cut / trim", style = MaterialTheme.typography.headlineMedium)
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // The preview: the picture for a video, the cover for a song
        if (item.isVideo) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        this.player = exo
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
            )
        } else {
            Box(
                Modifier.fillMaxWidth().height(170.dp),
                contentAlignment = Alignment.Center
            ) {
                MediaThumb(
                    uri = item.uri,
                    seed = item.artist,
                    isVideo = false,
                    modifier = Modifier.size(150.dp),
                    corner = 24.dp,
                    sizePx = 480
                )
            }
        }

        if (duration <= 0L) {
            Text(
                "Loading…",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp)
            )
        } else {
            val sliderColors = SliderDefaults.colors(
                thumbColor = Ember,
                activeTrackColor = Ember,
                inactiveTrackColor = MaterialTheme.colorScheme.outline
            )

            // Play, the playhead, and "set the handle here"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(SpoolGradient)
                        .clickable { togglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playing) "Pause preview" else "Play preview",
                        tint = Ink
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "${ClockFormat.withTenths(position)} / ${ClockFormat.withTenths(duration)}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        if (mode == CutMode.KEEP) "Preview plays only the part you keep"
                        else "Preview skips the part you remove",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Slider(
                value = position.coerceIn(0L, duration).toFloat(),
                onValueChange = { v ->
                    position = v.toLong()
                    exo.seekTo(position)
                },
                valueRange = 0f..duration.toFloat(),
                colors = sliderColors
            )

            // Keep this part, or remove it
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    CutMode.KEEP to "Keep this part",
                    CutMode.REMOVE to "Remove this part"
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = mode == value,
                        onClick = { mode = value },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Ember.copy(alpha = 0.18f),
                            selectedLabelColor = Ember
                        )
                    )
                }
            }
            Text(
                if (mode == CutMode.KEEP) {
                    "The new file holds only the part between the handles. Use this to trim the start and end."
                } else {
                    "The part between the handles is cut out, and the two sides are joined."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // The two handles
            RangeSlider(
                value = start.toFloat()..end.toFloat(),
                onValueChange = { range ->
                    val s = range.start.toLong()
                    val e = range.endInclusive.toLong()
                    if (s != start) setStart(s) else if (e != end) setEnd(e)
                },
                valueRange = 0f..duration.toFloat(),
                colors = sliderColors
            )
            NudgeRow(
                label = "Start",
                valueMs = start,
                onNudge = { delta -> setStart(start + delta) },
                onHere = { setStart(position) }
            )
            NudgeRow(
                label = "End",
                valueMs = end,
                onNudge = { delta -> setEnd(end + delta) },
                onHere = { setEnd(position) }
            )

            Text(
                when {
                    valid ->
                        "New file: ${ClockFormat.withTenths(kept)} " +
                                "(cuts away ${ClockFormat.withTenths(duration - kept)})"
                    kept >= duration -> "Nothing is cut yet. Move the handles."
                    else -> "Too short. Keep at least one second."
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (valid) Ember else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { vm.startCut(item, pieces, duration) },
                enabled = valid && !running,
                colors = ButtonDefaults.buttonColors(containerColor = Ember, contentColor = Ink),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save as new file") }
            Text(
                "The original isn't changed. The cut copy is saved in " +
                        (if (item.isVideo) "Movies/Cue" else "Music/Cue") +
                        ". Videos can take a few minutes.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // ----- Saving: progress, result, errors -----

    when (val s = cutState) {
        CutState.Idle -> Unit

        is CutState.Running -> {
            KeepAwake()
            AlertDialog(
                onDismissRequest = {},
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Cutting…", style = MaterialTheme.typography.headlineMedium) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (s.progress <= 0.001f) {
                            LinearProgressIndicator(
                                color = Ember,
                                trackColor = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { s.progress },
                                color = Ember,
                                trackColor = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(
                            if (s.progress <= 0.001f) "Starting…" else "${(s.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Keep Cue open until it finishes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = vm::cancelCut) { Text("Cancel") } }
            )
        }

        is CutState.Done -> AlertDialog(
            onDismissRequest = { vm.closeCutter() },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Saved", style = MaterialTheme.typography.headlineMedium) },
            text = {
                Text(
                    "Saved as ${s.fileName} in " +
                            (if (s.isVideo) "Movies/Cue" else "Music/Cue") +
                            ". It will show up in your library shortly. The original is unchanged.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = { TextButton(onClick = { vm.closeCutter() }) { Text("Done") } },
            dismissButton = {
                TextButton(onClick = {
                    vm.delete(item) // asks the system once, and goes to the trash
                    vm.closeCutter()
                }) { Text("Trash original", color = MaterialTheme.colorScheme.error) }
            }
        )

        is CutState.Failed -> AlertDialog(
            onDismissRequest = vm::dismissCutResult,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Couldn't cut", style = MaterialTheme.typography.headlineMedium) },
            text = { Text(s.reason, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = vm::dismissCutResult) { Text("OK") } }
        )
    }
}

/** Move a handle a little, or set it to where the preview is now. */
@Composable
private fun NudgeRow(label: String, valueMs: Long, onNudge: (Long) -> Unit, onHere: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = Ember,
                modifier = Modifier.weight(1f)
            )
            Text(ClockFormat.withTenths(valueMs), style = MaterialTheme.typography.titleMedium)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("−1s" to -1000L, "−0.1s" to -100L, "+0.1s" to 100L, "+1s" to 1000L)
                .forEach { (text, delta) ->
                    TextButton(
                        onClick = { onNudge(delta) },
                        contentPadding = PaddingValues(horizontal = 6.dp)
                    ) { Text(text) }
                }
            OutlinedButton(
                onClick = onHere,
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) { Text("Here") }
        }
    }
}

/** The screen stays on while a cut is being saved. */
@Composable
private fun KeepAwake() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}