package com.example.data.scanner

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.VideoEntity
import com.example.data.parser.EpisodeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class FolderScanOutcome(
    val videos: List<VideoEntity>,
    val exceptions: List<String>,
)

class FolderTreeScanner(private val context: Context) {

    companion object {
        private const val TAG = "FolderTreeScanner"
        private const val MAX_METADATA_PROBES = 120
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm",
            "m4v", "3gp", "3gpp", "ts", "mts", "m2ts", "mpg", "mpeg", "ogv", "vob", "divx",
        )
    }

    suspend fun scanFolders(
        treeUriStrings: List<String>,
        onProgress: (scannedCount: Int) -> Unit = {},
    ): FolderScanOutcome = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val found = linkedMapOf<String, VideoEntity>()
        val exceptions = mutableListOf<String>()
        var metadataProbes = 0

        for (uriString in treeUriStrings) {
            val treeUri = runCatching { Uri.parse(uriString) }.getOrNull() ?: continue
            try {
                val root = DocumentFile.fromTreeUri(context, treeUri)
                if (root == null || !root.exists()) {
                    val msg = "Folder tree not accessible or removed: $uriString"
                    Log.w(TAG, msg)
                    exceptions.add(msg)
                    continue
                }
                val rootName = root.name?.takeIf { it.isNotBlank() } ?: "Folder"
                walkTree(
                    dir = root,
                    relativePath = "$rootName/",
                    folderName = rootName,
                    now = now,
                    found = found,
                    exceptions = exceptions,
                    visitedDirs = mutableSetOf(),
                    depth = 0,
                    onProgress = onProgress,
                    probeMetadata = { uri ->
                        if (metadataProbes < MAX_METADATA_PROBES) {
                            metadataProbes++
                            readVideoMetadata(uri)
                        } else {
                            Triple(0L, 0, 0)
                        }
                    },
                )
            } catch (e: Exception) {
                val msg = "Folder scan failed for $uriString: ${e.javaClass.simpleName}: ${e.message}"
                Log.e(TAG, msg, e)
                exceptions.add(msg)
            }
        }

        Log.i(TAG, "FolderTreeScanner finished: ${found.size} video(s) from ${treeUriStrings.size} folder(s), ${exceptions.size} error(s)")
        FolderScanOutcome(
            videos = found.values.sortedByDescending { it.dateAddedSec },
            exceptions = exceptions,
        )
    }

    private fun walkTree(
        dir: DocumentFile,
        relativePath: String,
        folderName: String,
        now: Long,
        found: MutableMap<String, VideoEntity>,
        exceptions: MutableList<String>,
        visitedDirs: MutableSet<String>,
        depth: Int,
        onProgress: (Int) -> Unit,
        probeMetadata: (Uri) -> Triple<Long, Int, Int>,
    ) {
        if (depth > 12) return
        val dirKey = runCatching { dir.uri.toString() }.getOrNull() ?: return
        if (!visitedDirs.add(dirKey)) return

        val children = try {
            dir.listFiles()
        } catch (e: Exception) {
            val msg = "listFiles failed in $relativePath: ${e.javaClass.simpleName}: ${e.message}"
            Log.e(TAG, msg, e)
            exceptions.add(msg)
            return
        }

        for (doc in children) {
            try {
                if (doc.isDirectory) {
                    val childName = doc.name?.takeIf { it.isNotBlank() } ?: "Subfolder"
                    walkTree(
                        dir = doc,
                        relativePath = "$relativePath$childName/",
                        folderName = childName,
                        now = now,
                        found = found,
                        exceptions = exceptions,
                        visitedDirs = visitedDirs,
                        depth = depth + 1,
                        onProgress = onProgress,
                        probeMetadata = probeMetadata,
                    )
                } else if (doc.isFile) {
                    val name = doc.name ?: continue
                    val mime = doc.type
                    if (!isVideoFile(name, mime)) continue

                    val docUri = doc.uri
                    val uriStr = docUri.toString()
                    if (found.containsKey(uriStr)) continue

                    val sizeBytes = doc.length().coerceAtLeast(0L)
                    val lastModSec = (doc.lastModified() / 1000L).coerceAtLeast(0L)
                    val (durationMs, width, height) = probeMetadata(docUri)
                    val parsed = EpisodeParser.parse(name)
                    val isHidden = relativePath.split('/').any { it.startsWith('.') && it.length > 1 }
                    val stableId = stableNegativeId(uriStr)

                    found[uriStr] = VideoEntity(
                        id = stableId,
                        contentUri = uriStr,
                        source = VideoEntity.SOURCE_FOLDER,
                        displayName = name,
                        cleanTitle = if (parsed.isEpisode) {
                            parsed.seriesName ?: parsed.displayTitle
                        } else {
                            parsed.displayTitle
                        },
                        relativePath = relativePath,
                        folderName = folderName,
                        durationMs = durationMs,
                        sizeBytes = sizeBytes,
                        dateAddedSec = lastModSec,
                        width = width,
                        height = height,
                        filePath = "",
                        isHiddenFolder = isHidden,
                        isPending = false,
                        parsedIsEpisode = parsed.isEpisode,
                        parsedSeriesName = parsed.seriesName,
                        parsedSeriesKey = parsed.seriesNormalizedKey,
                        parsedSeasonNumber = parsed.seasonNumber,
                        parsedEpisodeNumber = parsed.episodeNumber,
                        parsedEpisodeTitle = parsed.episodeTitle,
                        lastScannedAt = now,
                    )
                    if (found.size % 10 == 0) {
                        onProgress(found.size)
                    }
                }
            } catch (e: Exception) {
                val msg = "Skipped entry in $relativePath: ${e.javaClass.simpleName}: ${e.message}"
                Log.w(TAG, msg)
                exceptions.add(msg)
            }
        }
    }

    private fun isVideoFile(name: String, mimeType: String?): Boolean {
        if (mimeType != null && mimeType.lowercase(Locale.ROOT).startsWith("video/")) {
            return true
        }
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in VIDEO_EXTENSIONS
    }

    private fun readVideoMetadata(uri: Uri): Triple<Long, Int, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            Triple(duration.coerceAtLeast(0L), width.coerceAtLeast(0), height.coerceAtLeast(0))
        } catch (_: Exception) {
            Triple(0L, 0, 0)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun stableNegativeId(uri: String): Long {
        var hash = -0x340d631b7bdddcdbL // FNV-1a 64-bit offset basis
        for (ch in uri) {
            hash = hash xor ch.code.toLong()
            hash *= 0x100000001b3L
        }
        // Keep ID strictly negative so it never collides with positive MediaStore _ID values
        return if (hash == Long.MIN_VALUE) -1L else -kotlin.math.abs(hash).coerceAtLeast(1L)
    }
}
