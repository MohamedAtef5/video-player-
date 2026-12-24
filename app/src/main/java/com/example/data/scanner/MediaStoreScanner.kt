package com.example.data.scanner

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.local.VideoEntity
import com.example.data.parser.EpisodeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ScanProgress(
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val lastRawRowCount: Int = 0,
    val lastScanVolumeCount: Int = 0,
    val hasCompletedInitialScan: Boolean = false,
) {
    val fraction: Float
        get() = if (totalCount <= 0) 0f else (scannedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}

data class QueryDiagnosticResult(
    val label: String,
    val uri: String,
    val selection: String,
    val rowCount: Int?,
    val exceptionMessage: String? = null,
    val usedMinimalProjection: Boolean = false,
)

data class DiagnosticRowSample(
    val source: String,
    val id: Long,
    val name: String,
    val sizeBytes: Long,
    val bucket: String,
    val durationMs: Long,
    val contentUri: String,
)

data class ScanDiagnostics(
    val compileSdk: Int = BuildConfig.COMPILE_SDK,
    val targetSdk: Int = BuildConfig.TARGET_SDK,
    val minSdk: Int = BuildConfig.MIN_SDK,
    val runtimeTargetSdk: Int = 0,
    val runtimeMinSdk: Int = 0,
    val deviceApiLevel: Int = Build.VERSION.SDK_INT,
    val deviceRelease: String = Build.VERSION.RELEASE ?: "",
    val declaredPermissions: List<String> = emptyList(),
    val readMediaVideoState: String = "UNKNOWN",
    val readExternalStorageState: String = "UNKNOWN",
    val readMediaVisualUserSelectedState: String = "UNKNOWN",
    val externalVolumeNames: List<String> = emptyList(),
    val queryResults: List<QueryDiagnosticResult> = emptyList(),
    val sampleRows: List<DiagnosticRowSample> = emptyList(),
    val uniqueVideosReturned: Int = 0,
    val rawVolumeExternalCount: Int? = null,
    val rawVideoExternalCount: Int? = null,
    val rawFilesExternalCount: Int? = null,
    val folderVideosCount: Int = 0,
    val linkedFoldersCount: Int = 0,
    val lastException: String? = null,
    val exceptions: List<String> = emptyList(),
    val lastScanTimestampMs: Long = 0L,
)

data class ScanOutcome(
    val videos: List<VideoEntity>,
    val diagnostics: ScanDiagnostics,
)

class MediaStoreScanner(private val context: Context) {

    companion object {
        private const val TAG = "MediaStoreScanner"
        const val SHORT_VIDEO_THRESHOLD_MS = 15_000L
        private const val MAX_SAMPLE_ROWS = 10
    }

    private fun permissionLabel(permission: String): String {
        val status = ContextCompat.checkSelfPermission(context, permission)
        return if (status == PackageManager.PERMISSION_GRANTED) "GRANTED" else "DENIED ($status)"
    }

    @Suppress("DEPRECATION")
    private fun readDeclaredPermissions(): List<String> {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
                )
            } else {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_PERMISSIONS,
                )
            }
            val perms = info.requestedPermissions?.toList().orEmpty()
            perms.map { p ->
                when (p) {
                    Manifest.permission.READ_EXTERNAL_STORAGE -> "$p (maxSdkVersion=32)"
                    else -> p
                }
            }
        } catch (e: Exception) {
            listOf("ERROR reading manifest permissions: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun fullVideoProjection(): Array<String> {
        val list = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            @Suppress("DEPRECATION")
            MediaStore.Video.Media.DATA,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            list.add(MediaStore.Video.Media.RELATIVE_PATH)
            list.add(MediaStore.Video.Media.IS_PENDING)
        }
        return list.toTypedArray()
    }

    private fun minimalVideoProjection(): Array<String> {
        return arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
        )
    }

    private fun fullFilesProjection(): Array<String> {
        val list = mutableListOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.WIDTH,
            MediaStore.Files.FileColumns.HEIGHT,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Video.VideoColumns.DURATION,
            @Suppress("DEPRECATION")
            MediaStore.Files.FileColumns.DATA,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            list.add(MediaStore.Files.FileColumns.RELATIVE_PATH)
            list.add(MediaStore.Files.FileColumns.IS_PENDING)
        }
        return list.toTypedArray()
    }

    private fun minimalFilesProjection(): Array<String> {
        return arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
        )
    }

    fun buildDiagnosticsHeader(): ScanDiagnostics {
        val appInfo = context.applicationInfo
        val volumes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                MediaStore.getExternalVolumeNames(context).toList().sorted()
            } catch (e: Exception) {
                listOf("ERROR: ${e.javaClass.simpleName}: ${e.message}")
            }
        } else {
            listOf("external (API < 29)")
        }
        return ScanDiagnostics(
            compileSdk = BuildConfig.COMPILE_SDK,
            targetSdk = BuildConfig.TARGET_SDK,
            minSdk = BuildConfig.MIN_SDK,
            runtimeTargetSdk = appInfo.targetSdkVersion,
            runtimeMinSdk = appInfo.minSdkVersion,
            deviceApiLevel = Build.VERSION.SDK_INT,
            deviceRelease = Build.VERSION.RELEASE ?: "",
            declaredPermissions = readDeclaredPermissions(),
            readMediaVideoState = permissionLabel(Manifest.permission.READ_MEDIA_VIDEO),
            readExternalStorageState = permissionLabel(Manifest.permission.READ_EXTERNAL_STORAGE),
            readMediaVisualUserSelectedState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                permissionLabel(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            } else {
                "N/A (API < 34)"
            },
            externalVolumeNames = volumes,
        )
    }

    suspend fun getMediaStoreSignature(): String = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.DATE_ADDED,
        )
        var totalRows = 0
        var maxMod = 0L
        var maxAdded = 0L

        val urisToCheck = mutableListOf(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                MediaStore.getExternalVolumeNames(context).forEach { vol ->
                    urisToCheck.add(MediaStore.Video.Media.getContentUri(vol))
                }
            } catch (e: Exception) {
                Log.e(TAG, "getExternalVolumeNames failed in signature check: ${e.javaClass.simpleName}: ${e.message}", e)
            }
        }

        for (uri in urisToCheck.distinct()) {
            try {
                context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    totalRows += cursor.count
                    val modIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                    val addIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                    while (cursor.moveToNext()) {
                        if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                            val m = cursor.getLong(modIdx)
                            if (m > maxMod) maxMod = m
                        }
                        if (addIdx >= 0 && !cursor.isNull(addIdx)) {
                            val a = cursor.getLong(addIdx)
                            if (a > maxAdded) maxAdded = a
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Signature query failed for $uri: ${e.javaClass.simpleName}: ${e.message}", e)
            }
        }
        "$totalRows:$maxMod:$maxAdded"
    }

    suspend fun scanVideosWithDiagnostics(
        onProgress: (ScanProgress) -> Unit,
    ): ScanOutcome = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val header = buildDiagnosticsHeader()
        val queryResults = mutableListOf<QueryDiagnosticResult>()
        val exceptions = mutableListOf<String>()
        val sampleRows = mutableListOf<DiagnosticRowSample>()
        val uniqueByUri = linkedMapOf<String, VideoEntity>()
        val uniqueById = mutableSetOf<Long>()
        val nomediaCache = mutableMapOf<String, Boolean>()

        val volumeNames = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                MediaStore.getExternalVolumeNames(context).toList().sorted()
            } catch (e: Exception) {
                val msg = "getExternalVolumeNames failed: ${e.javaClass.simpleName}: ${e.message}"
                Log.e(TAG, msg, e)
                exceptions.add(msg)
                emptyList()
            }
        } else {
            emptyList()
        }

        val totalSteps = 2 + (volumeNames.size * 2)
        onProgress(
            ScanProgress(
                isScanning = true,
                scannedCount = 0,
                totalCount = totalSteps,
                lastRawRowCount = 0,
                lastScanVolumeCount = volumeNames.size.coerceAtLeast(1),
                hasCompletedInitialScan = false,
            )
        )

        fun executeQuery(
            label: String,
            uri: Uri,
            selection: String?,
            selectionArgs: Array<String>?,
            primaryProjection: Array<String>,
            fallbackProjection: Array<String>,
            isFilesQuery: Boolean,
        ): Int? {
            var usedMinimal = false
            val selectionDesc = selection ?: "(none — null, null, null)"
            val cursor: Cursor? = try {
                context.contentResolver.query(uri, primaryProjection, selection, selectionArgs, null)
            } catch (e: Exception) {
                val firstErr = "$label [full projection] failed: ${e.javaClass.simpleName}: ${e.message}"
                Log.e(TAG, firstErr, e)
                exceptions.add(firstErr)
                usedMinimal = true
                try {
                    context.contentResolver.query(uri, fallbackProjection, selection, selectionArgs, null)
                } catch (e2: Exception) {
                    val secondErr = "$label [minimal projection] failed: ${e2.javaClass.simpleName}: ${e2.message}"
                    Log.e(TAG, secondErr, e2)
                    exceptions.add(secondErr)
                    queryResults.add(
                        QueryDiagnosticResult(
                            label = label,
                            uri = uri.toString(),
                            selection = selectionDesc,
                            rowCount = null,
                            exceptionMessage = "${e.javaClass.simpleName}: ${e.message} | Retry: ${e2.javaClass.simpleName}: ${e2.message}",
                            usedMinimalProjection = true,
                        )
                    )
                    return null
                }
            }

            if (cursor == null) {
                val err = "$label returned NULL cursor"
                Log.w(TAG, err)
                exceptions.add(err)
                queryResults.add(
                    QueryDiagnosticResult(
                        label = label,
                        uri = uri.toString(),
                        selection = selectionDesc,
                        rowCount = null,
                        exceptionMessage = "Cursor returned null",
                        usedMinimalProjection = usedMinimal,
                    )
                )
                return null
            }

            return try {
                cursor.use { c ->
                    val count = c.count
                    Log.i(TAG, "QUERY [$label] uri=$uri selection=$selectionDesc -> $count row(s) (minimal=$usedMinimal)")

                    val idIdx = c.getColumnIndex(MediaStore.MediaColumns._ID)
                    val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    val dateIdx = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    val durIdx = c.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                    val widthIdx = c.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                    val heightIdx = c.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                    val bucketIdx = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                    @Suppress("DEPRECATION")
                    val dataIdx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val relPathIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                    } else {
                        -1
                    }
                    val pendingIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                    } else {
                        -1
                    }

                    var rowsRead = 0
                    while (c.moveToNext()) {
                        rowsRead++
                        val id = c.getSafeLongOrNull(idIdx) ?: continue
                        // Build playable Video content URI even when discovered via MediaStore.Files
                        val videoUriBase = if (isFilesQuery) {
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        } else {
                            uri
                        }
                        val contentUri = ContentUris.withAppendedId(videoUriBase, id).toString()
                        val filePath = c.getSafeString(dataIdx)
                        val displayName = c.getSafeString(nameIdx)
                            .ifBlank { filePath.substringAfterLast('/', "Video $id") }
                        val sizeBytes = c.getSafeLong(sizeIdx).coerceAtLeast(0L)
                        val dateAddedSec = c.getSafeLong(dateIdx).coerceAtLeast(0L)
                        val durationMs = c.getSafeLong(durIdx).coerceAtLeast(0L)
                        val width = c.getSafeInt(widthIdx).coerceAtLeast(0)
                        val height = c.getSafeInt(heightIdx).coerceAtLeast(0)
                        val isPending = c.getSafeInt(pendingIdx) != 0
                        val relPath = c.getSafeString(relPathIdx)
                            .ifBlank {
                                if (filePath.contains('/')) {
                                    filePath.substringBeforeLast('/') + "/"
                                } else {
                                    "Videos/"
                                }
                            }
                        val bucket = c.getSafeString(bucketIdx)
                            .ifBlank { relPath.trimEnd('/').substringAfterLast('/', "Videos") }
                            .ifBlank { "Videos" }

                        if (sampleRows.size < MAX_SAMPLE_ROWS && sampleRows.none { it.id == id }) {
                            sampleRows.add(
                                DiagnosticRowSample(
                                    source = label,
                                    id = id,
                                    name = displayName,
                                    sizeBytes = sizeBytes,
                                    bucket = bucket,
                                    durationMs = durationMs,
                                    contentUri = contentUri,
                                )
                            )
                        }

                        if (!uniqueById.contains(id) && !uniqueByUri.containsKey(contentUri)) {
                            val isHidden = isPathHidden(relPath, filePath, nomediaCache)
                            val parsed = EpisodeParser.parse(displayName)
                            uniqueById.add(id)
                            uniqueByUri[contentUri] = VideoEntity(
                                id = id,
                                contentUri = contentUri,
                                displayName = displayName,
                                cleanTitle = if (parsed.isEpisode) {
                                    parsed.seriesName ?: parsed.displayTitle
                                } else {
                                    parsed.displayTitle
                                },
                                relativePath = relPath,
                                folderName = bucket,
                                durationMs = durationMs,
                                sizeBytes = sizeBytes,
                                dateAddedSec = dateAddedSec,
                                width = width,
                                height = height,
                                filePath = filePath,
                                isHiddenFolder = isHidden,
                                isPending = isPending,
                                parsedIsEpisode = parsed.isEpisode,
                                parsedSeriesName = parsed.seriesName,
                                parsedSeriesKey = parsed.seriesNormalizedKey,
                                parsedSeasonNumber = parsed.seasonNumber,
                                parsedEpisodeNumber = parsed.episodeNumber,
                                parsedEpisodeTitle = parsed.episodeTitle,
                                lastScannedAt = now,
                            )
                        }
                    }

                    queryResults.add(
                        QueryDiagnosticResult(
                            label = label,
                            uri = uri.toString(),
                            selection = selectionDesc,
                            rowCount = count,
                            exceptionMessage = if (usedMinimal) "Used minimal projection fallback" else null,
                            usedMinimalProjection = usedMinimal,
                        )
                    )
                    count
                }
            } catch (e: Exception) {
                val iterErr = "$label [cursor read] failed: ${e.javaClass.simpleName}: ${e.message}"
                Log.e(TAG, iterErr, e)
                exceptions.add(iterErr)
                queryResults.add(
                    QueryDiagnosticResult(
                        label = label,
                        uri = uri.toString(),
                        selection = selectionDesc,
                        rowCount = null,
                        exceptionMessage = iterErr,
                        usedMinimalProjection = usedMinimal,
                    )
                )
                null
            }
        }

        // 0. Android 10+ primary query requested for Android 17: VOLUME_EXTERNAL with null, null, null
        val rawVolumeExternalCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                executeQuery(
                    label = "Video.Media[VOLUME_EXTERNAL]",
                    uri = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
                    selection = null,
                    selectionArgs = null,
                    primaryProjection = fullVideoProjection(),
                    fallbackProjection = minimalVideoProjection(),
                    isFilesQuery = false,
                )
            } catch (e: Exception) {
                val msg = "getContentUri(VOLUME_EXTERNAL) failed: ${e.javaClass.simpleName}: ${e.message}"
                Log.e(TAG, msg, e)
                exceptions.add(msg)
                queryResults.add(
                    QueryDiagnosticResult(
                        label = "Video.Media[VOLUME_EXTERNAL]",
                        uri = "volume:external",
                        selection = "(none — null, null, null)",
                        rowCount = null,
                        exceptionMessage = msg,
                    )
                )
                null
            }
        } else {
            null
        }

        // 1. Primary raw query: MediaStore.Video.Media.EXTERNAL_CONTENT_URI with null, null, null
        val rawVideoExternalCount = executeQuery(
            label = "Video.Media.EXTERNAL_CONTENT_URI",
            uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            selection = null,
            selectionArgs = null,
            primaryProjection = fullVideoProjection(),
            fallbackProjection = minimalVideoProjection(),
            isFilesQuery = false,
        )

        var step = 1
        onProgress(
            ScanProgress(
                isScanning = true,
                scannedCount = uniqueByUri.size,
                totalCount = maxOf(totalSteps, uniqueByUri.size),
                lastRawRowCount = rawVideoExternalCount ?: 0,
                lastScanVolumeCount = volumeNames.size.coerceAtLeast(1),
                hasCompletedInitialScan = false,
            )
        )

        // 2. MediaStore.Files.getContentUri("external") with MEDIA_TYPE = MEDIA_TYPE_VIDEO
        val rawFilesExternalCount = executeQuery(
            label = "Files(external) MEDIA_TYPE=VIDEO",
            uri = MediaStore.Files.getContentUri("external"),
            selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?",
            selectionArgs = arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()),
            primaryProjection = fullFilesProjection(),
            fallbackProjection = minimalFilesProjection(),
            isFilesQuery = true,
        )
        step++

        // 3. Every volume returned by MediaStore.getExternalVolumeNames(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            for (vol in volumeNames) {
                try {
                    val volVideoUri = MediaStore.Video.Media.getContentUri(vol)
                    executeQuery(
                        label = "Video.Media[$vol]",
                        uri = volVideoUri,
                        selection = null,
                        selectionArgs = null,
                        primaryProjection = fullVideoProjection(),
                        fallbackProjection = minimalVideoProjection(),
                        isFilesQuery = false,
                    )
                } catch (e: Exception) {
                    val msg = "Video.Media.getContentUri($vol) failed: ${e.javaClass.simpleName}: ${e.message}"
                    Log.e(TAG, msg, e)
                    exceptions.add(msg)
                    queryResults.add(
                        QueryDiagnosticResult(
                            label = "Video.Media[$vol]",
                            uri = "volume:$vol",
                            selection = "(none — null, null, null)",
                            rowCount = null,
                            exceptionMessage = msg,
                        )
                    )
                }
                step++

                try {
                    val volFilesUri = MediaStore.Files.getContentUri(vol)
                    executeQuery(
                        label = "Files[$vol] MEDIA_TYPE=VIDEO",
                        uri = volFilesUri,
                        selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?",
                        selectionArgs = arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()),
                        primaryProjection = fullFilesProjection(),
                        fallbackProjection = minimalFilesProjection(),
                        isFilesQuery = true,
                    )
                } catch (e: Exception) {
                    val msg = "Files.getContentUri($vol) failed: ${e.javaClass.simpleName}: ${e.message}"
                    Log.e(TAG, msg, e)
                    exceptions.add(msg)
                    queryResults.add(
                        QueryDiagnosticResult(
                            label = "Files[$vol] MEDIA_TYPE=VIDEO",
                            uri = "volume:$vol",
                            selection = "media_type = VIDEO",
                            rowCount = null,
                            exceptionMessage = msg,
                        )
                    )
                }
                step++
            }
        }

        val finalVideos = uniqueByUri.values.sortedByDescending { it.dateAddedSec }
        val maxRaw = maxOf(
            rawVideoExternalCount ?: 0,
            rawFilesExternalCount ?: 0,
            queryResults.maxOfOrNull { it.rowCount ?: 0 } ?: 0,
            finalVideos.size,
        )

        Log.i(
            TAG,
            "FINAL SCAN RESULT: uniqueVideos=${finalVideos.size}, maxRaw=$maxRaw, " +
                "videoExternal=$rawVideoExternalCount, filesExternal=$rawFilesExternalCount, " +
                "exceptions=${exceptions.size}"
        )

        val diagnostics = header.copy(
            externalVolumeNames = volumeNames.ifEmpty { header.externalVolumeNames },
            queryResults = queryResults,
            sampleRows = sampleRows,
            uniqueVideosReturned = finalVideos.size,
            rawVolumeExternalCount = rawVolumeExternalCount,
            rawVideoExternalCount = rawVideoExternalCount,
            rawFilesExternalCount = rawFilesExternalCount,
            lastException = exceptions.lastOrNull(),
            exceptions = exceptions,
            lastScanTimestampMs = now,
        )

        onProgress(
            ScanProgress(
                isScanning = false,
                scannedCount = finalVideos.size,
                totalCount = finalVideos.size,
                lastRawRowCount = maxRaw,
                lastScanVolumeCount = volumeNames.size.coerceAtLeast(1),
                hasCompletedInitialScan = true,
            )
        )

        ScanOutcome(videos = finalVideos, diagnostics = diagnostics)
    }

    suspend fun scanVideos(onProgress: (ScanProgress) -> Unit): List<VideoEntity> {
        return scanVideosWithDiagnostics(onProgress).videos
    }

    private fun isPathHidden(
        relativePath: String,
        filePath: String,
        nomediaCache: MutableMap<String, Boolean>,
    ): Boolean {
        val checkSegments = "$relativePath/$filePath".split('/')
        if (checkSegments.any { it.startsWith('.') && it.length > 1 }) {
            return true
        }
        if (filePath.isNotBlank()) {
            val parent = runCatching { File(filePath).parentFile }.getOrNull()
            var dir = parent
            var depth = 0
            while (dir != null && depth < 4) {
                val path = dir.absolutePath
                val cached = nomediaCache[path]
                if (cached != null) {
                    if (cached) return true
                } else {
                    val hasNomedia = runCatching {
                        File(dir, ".nomedia").exists()
                    }.getOrDefault(false)
                    nomediaCache[path] = hasNomedia
                    if (hasNomedia) return true
                }
                dir = dir.parentFile
                depth++
            }
        }
        return false
    }

    private fun Cursor.getSafeLongOrNull(index: Int): Long? {
        if (index < 0) return null
        return runCatching { if (isNull(index)) null else getLong(index) }.getOrNull()
    }

    private fun Cursor.getSafeString(index: Int): String {
        if (index < 0) return ""
        return runCatching { if (isNull(index)) "" else getString(index) ?: "" }.getOrDefault("")
    }

    private fun Cursor.getSafeLong(index: Int): Long {
        if (index < 0) return 0L
        return runCatching { if (isNull(index)) 0L else getLong(index) }.getOrDefault(0L)
    }

    private fun Cursor.getSafeInt(index: Int): Int {
        if (index < 0) return 0
        return runCatching { if (isNull(index)) 0 else getInt(index) }.getOrDefault(0)
    }
}
