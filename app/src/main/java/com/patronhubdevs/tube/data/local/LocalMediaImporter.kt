package com.patronhubdevs.tube.data.local

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.patronhubdevs.tube.core.TimeSource
import com.patronhubdevs.tube.core.playback.GuardResult
import com.patronhubdevs.tube.core.playback.IndependentMediaGuard
import com.patronhubdevs.tube.data.db.LocalMediaEntity
import com.patronhubdevs.tube.data.db.MediaOrigin
import com.patronhubdevs.tube.data.repo.LibraryRepository
import com.patronhubdevs.tube.nativecore.CoreEngine
import com.patronhubdevs.tube.nativecore.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface ImportResult {
    data class Imported(val id: Long) : ImportResult
    data class AlreadyInLibrary(val id: Long) : ImportResult
    data class Rejected(val reason: String) : ImportResult
}

/**
 * Imports user-selected documents (Storage Access Framework) as independent media.
 * - Takes a persistable read grant (no storage permission needed).
 * - Reads at most 512 header bytes and asks rust/tube-core whether they are a media container.
 * - Runs the IndependentMediaGuard (refuses YouTube hosts, unsafe schemes).
 */
class LocalMediaImporter(
    private val context: Context,
    private val library: LibraryRepository,
    private val engine: CoreEngine,
    private val guard: IndependentMediaGuard,
    private val time: TimeSource = TimeSource.System,
) {
    private val resolver: ContentResolver get() = context.contentResolver

    suspend fun importDocument(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return@withContext ImportResult.Rejected("Only files chosen with the system picker can be added.")
        library.localMediaByUri(uri.toString())?.let { return@withContext ImportResult.AlreadyInLibrary(it.id) }

        val header: ByteArray = (
            try {
                resolver.openInputStream(uri)?.use { input -> input.readNBytesCompat(512) }
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
            ) ?: return@withContext ImportResult.Rejected("The file could not be read.")

        val kind = engine.sniffMedia(header)
        if (!engine.isAvailable) return@withContext ImportResult.Rejected("Media validation is unavailable in this build.")
        if (!kind.isPlayable) return@withContext ImportResult.Rejected("This file is not a supported audio or video format.")

        val (name, size) = queryNameAndSize(uri)
        when (val g = guard.check(uri.toString(), name)) {
            is GuardResult.Rejected -> return@withContext ImportResult.Rejected("This item can't be played by the independent player (${g.reason}).")
            is GuardResult.Accepted -> Unit
        }
        takePersistableRead(uri)
        val mime = resolver.getType(uri)
        val id = library.insertLocalMedia(
            LocalMediaEntity(
                uri = uri.toString(),
                displayName = name,
                mimeType = mime,
                sizeBytes = size,
                mediaKindCode = kind.code,
                isVideo = kind.isVideoContainer || mime?.startsWith("video/") == true,
                origin = MediaOrigin.LOCAL_DOCUMENT,
                addedAt = time.nowMillis(),
            ),
        )
        ImportResult.Imported(id)
    }

    /**
     * Adds an HTTPS stream the user states they are authorized to play (own server, licensed or
     * public-domain source). YouTube-owned hosts are refused by the guard.
     */
    suspend fun addAuthorizedRemote(url: String, title: String, userAttestsAuthorization: Boolean): ImportResult {
        if (!userAttestsAuthorization) return ImportResult.Rejected("Please confirm you are authorized to play this media.")
        val clean = url.trim()
        library.localMediaByUri(clean)?.let { return ImportResult.AlreadyInLibrary(it.id) }
        return when (val g = guard.check(clean, title.ifBlank { "Untitled stream" })) {
            is GuardResult.Rejected -> ImportResult.Rejected(
                when (g.reason) {
                    GuardResult.Reason.YOUTUBE_CONTENT -> "YouTube content can only be played with the official YouTube player."
                    GuardResult.Reason.CLEARTEXT -> "Only secure (https) links are allowed."
                    else -> "This link can't be added (${g.reason})."
                },
            )
            is GuardResult.Accepted -> ImportResult.Imported(
                library.insertLocalMedia(
                    LocalMediaEntity(
                        uri = clean,
                        displayName = g.media.title,
                        mimeType = null,
                        sizeBytes = null,
                        mediaKindCode = MediaKind.Unknown.code,
                        isVideo = true,
                        origin = MediaOrigin.AUTHORIZED_REMOTE,
                        addedAt = time.nowMillis(),
                    ),
                ),
            )
        }
    }

    /** Attaches an SRT/VTT subtitle document to a media item. */
    suspend fun attachSubtitle(mediaId: Long, uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return@withContext ImportResult.Rejected("Choose the subtitle file with the system picker.")
        val (name, _) = queryNameAndSize(uri)
        val lower = name.lowercase()
        val mime = when {
            lower.endsWith(".srt") -> "application/x-subrip"
            lower.endsWith(".vtt") -> "text/vtt"
            else -> return@withContext ImportResult.Rejected("Only .srt and .vtt subtitle files are supported.")
        }
        takePersistableRead(uri)
        library.setSubtitle(mediaId, uri.toString(), mime)
        ImportResult.Imported(mediaId)
    }

    fun releasePersistedGrant(uriString: String) {
        runCatching { resolver.releasePersistableUriPermission(Uri.parse(uriString), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private fun takePersistableRead(uri: Uri) {
        runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private fun queryNameAndSize(uri: Uri): Pair<String, Long?> {
        var name: String? = null
        var size: Long? = null
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        }
        return (name?.take(200)?.ifBlank { null } ?: "Untitled media") to size
    }
}

private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val buf = ByteArray(max)
    var total = 0
    while (total < max) {
        val n = read(buf, total, max - total)
        if (n < 0) break
        total += n
    }
    return buf.copyOf(total)
}
