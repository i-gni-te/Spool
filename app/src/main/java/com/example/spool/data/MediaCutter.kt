package com.example.spool.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.spool.domain.ConversionNames
import com.example.spool.domain.CutRange
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves a cut copy of a song or video. The original is never changed. */
@OptIn(UnstableApi::class)
class MediaCutter(private val context: Context) {

    suspend fun cut(
        item: MediaItemEntity,
        pieces: List<CutRange>,
        durationMs: Long,
        onProgress: (Float) -> Unit
    ): ConversionResult = withContext(Dispatchers.Main) {
        if (pieces.isEmpty()) {
            return@withContext ConversionResult.Failed("Nothing would be left to keep.")
        }
        val video = item.isVideo
        val folder = File(context.cacheDir, "cut").apply { mkdirs() }
        val temp = File(folder, "cut_${System.currentTimeMillis()}." + if (video) "mp4" else "m4a")
        try {
            val error = export(Uri.parse(item.uri), pieces, durationMs, video, temp, onProgress)
            if (error != null) {
                return@withContext ConversionResult.Failed(
                    "The phone couldn't cut this file (${error.errorCodeName})."
                )
            }
            if (!temp.exists() || temp.length() == 0L) {
                return@withContext ConversionResult.Failed("The cut file came out empty.")
            }
            val saved = withContext(Dispatchers.IO) { publish(temp, item, video) }
                ?: return@withContext ConversionResult.Failed("Couldn't save the new file.")
            ConversionResult.Done(saved)
        } finally {
            temp.delete() // also runs if the user cancels
        }
    }

    /** Runs the export, reporting progress. Returns null on success, or the error. */
    @OptIn(ExperimentalApi::class)
    private suspend fun export(
        input: Uri,
        pieces: List<CutRange>,
        durationMs: Long,
        video: Boolean,
        output: File,
        onProgress: (Float) -> Unit
    ): ExportException? = coroutineScope {
        val finished = CompletableDeferred<ExportException?>()

        val transformer = Transformer.Builder(context)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .experimentalSetTrimOptimizationEnabled(video) // quicker trims of video; falls back if unsure
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    finished.complete(null)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    finished.complete(exportException)
                }
            })
            .build()

        // Each piece to keep is a clip of the same file. Pieces are joined in order.
        val items = pieces.map { piece ->
            val clip = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(piece.startMs)
                .setEndPositionMs(
                    if (piece.endMs >= durationMs) C.TIME_END_OF_SOURCE else piece.endMs
                )
                .build()
            val clipped = MediaItem.Builder().setUri(input).setClippingConfiguration(clip).build()
            EditedMediaItem.Builder(clipped).build()
        }
        val sequence = if (video) {
            EditedMediaItemSequence.withAudioAndVideoFrom(items)
        } else {
            EditedMediaItemSequence.withAudioFrom(items)
        }
        transformer.start(Composition.Builder(sequence).build(), output.absolutePath)

        val holder = ProgressHolder()
        val poller = launch {
            while (isActive) {
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(holder.progress / 100f)
                }
                delay(250)
            }
        }
        try {
            finished.await()
        } finally {
            poller.cancel()
            if (!finished.isCompleted) transformer.cancel() // the user cancelled
        }
    }

    /** Copies the finished file into Music/Cue or Movies/Cue. Returns the name the phone gave it. */
    private fun publish(temp: File, item: MediaItemEntity, video: Boolean): String? {
        val artist = item.artist.takeIf { it != MediaScanner.UNKNOWN_ARTIST }
        val name = ConversionNames.outputName(item.title, artist) +
                " (cut)." + if (video) "mp4" else "m4a"
        val resolver = context.contentResolver
        val collection = if (video) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "audio/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (video) "Movies/Cue" else "Music/Cue")
            if (!video) {
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.TITLE, item.title + " (cut)")
                if (artist != null) put(MediaStore.Audio.Media.ARTIST, artist)
            }
            put(MediaStore.MediaColumns.IS_PENDING, 1) // hidden until it is fully written
        }
        val uri = resolver.insert(collection, values) ?: return null

        return try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("no output stream")
            out.use { stream -> temp.inputStream().use { it.copyTo(stream) } }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null
            )
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: name
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) } // no half-written file left behind
            null
        }
    }
}