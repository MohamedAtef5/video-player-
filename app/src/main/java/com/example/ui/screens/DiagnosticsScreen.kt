package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.parser.FormatUtils
import com.example.data.repository.VideoAccessState
import com.example.data.scanner.MediaPermissionHelper
import com.example.data.scanner.ScanDiagnostics
import com.example.ui.theme.CineWatchedGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    diagnostics: ScanDiagnostics,
    isScanning: Boolean,
    visibleVideosCount: Int,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onRunScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("diagnostics_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                )
            }
            Icon(
                imageVector = Icons.Filled.BugReport,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.diagnostics_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onRunScan,
                enabled = !isScanning,
                modifier = Modifier.testTag("diagnostics_refresh_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.rescan_button),
                )
            }
        }

        if (isScanning) {
            LinearProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().height(3.dp),
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().testTag("diagnostics_list"),
        ) {
            // Actions
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = onRunScan,
                        enabled = !isScanning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("diagnostics_scan_now_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (isScanning) "Scanning…" else "Run scan now",
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = { MediaPermissionHelper.openAppPermissionSettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("diagnostics_open_settings"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "App info",
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }

            // Summary strip
            item {
                val permLabel = when (diagnostics.accessState) {
                    VideoAccessState.GRANTED -> "Granted"
                    VideoAccessState.PARTIAL -> "Partial"
                    VideoAccessState.DENIED -> "Denied"
                }
                val zeroReason = if (diagnostics.uniqueVideosReturned == 0) {
                    when {
                        diagnostics.accessState == VideoAccessState.DENIED ->
                            "Video permission is Denied, so MediaStore cannot return videos."
                        diagnostics.accessState == VideoAccessState.PARTIAL ->
                            "Access is Partial and no selected videos matched."
                        !diagnostics.lastException.isNullOrBlank() ->
                            "A query failed: ${diagnostics.lastException}"
                        else ->
                            "MediaStore returned 0 non-pending, non-trashed video rows across all volumes."
                    }
                } else {
                    null
                }
                DiagCard(title = "Summary") {
                    KeyValueRow(
                        "Permission state",
                        permLabel,
                        highlight = diagnostics.accessState == VideoAccessState.GRANTED,
                        isError = diagnostics.accessState == VideoAccessState.DENIED,
                    )
                    KeyValueRow("Unique MediaStore videos", "${diagnostics.uniqueVideosReturned}", highlight = diagnostics.uniqueVideosReturned > 0)
                    KeyValueRow("Visible in library", "$visibleVideosCount", highlight = visibleVideosCount > 0)
                    if (zeroReason != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Why count is zero: $zeroReason",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("diagnostics_zero_reason"),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    KeyValueRow("Last exception", diagnostics.lastException ?: "None", isError = !diagnostics.lastException.isNullOrBlank())
                    val timeLabel = if (diagnostics.lastScanTimestampMs > 0L) {
                        SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date(diagnostics.lastScanTimestampMs))
                    } else {
                        "Not scanned yet"
                    }
                    KeyValueRow("Last scan time", timeLabel)
                }
            }

            // Exceptions section (never swallowed!)
            if (diagnostics.exceptions.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("diagnostics_exceptions_card"),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Exceptions (${diagnostics.exceptions.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            diagnostics.exceptions.forEach { err ->
                                Text(
                                    text = "• $err",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            // SDK Versions
            item {
                DiagCard(title = "SDK Versions") {
                    KeyValueRow("compileSdk", "${diagnostics.compileSdk}")
                    KeyValueRow("targetSdk (BuildConfig)", "${diagnostics.targetSdk}")
                    KeyValueRow("targetSdk (runtime appInfo)", "${diagnostics.runtimeTargetSdk}")
                    KeyValueRow("minSdk (BuildConfig)", "${diagnostics.minSdk}")
                    KeyValueRow("minSdk (runtime appInfo)", "${diagnostics.runtimeMinSdk}")
                    KeyValueRow("Device API level", "${diagnostics.deviceApiLevel} (Android ${diagnostics.deviceRelease})")
                }
            }

            // Runtime permissions (ContextCompat.checkSelfPermission)
            item {
                DiagCard(title = "Runtime Permission State") {
                    KeyValueRow(
                        "READ_MEDIA_VIDEO",
                        diagnostics.readMediaVideoState,
                        highlight = diagnostics.readMediaVideoState == "GRANTED",
                        isError = diagnostics.readMediaVideoState.startsWith("DENIED") && diagnostics.deviceApiLevel >= 33,
                    )
                    KeyValueRow(
                        "READ_EXTERNAL_STORAGE",
                        diagnostics.readExternalStorageState,
                        highlight = diagnostics.readExternalStorageState == "GRANTED",
                        isError = diagnostics.readExternalStorageState.startsWith("DENIED") && diagnostics.deviceApiLevel <= 32,
                    )
                    KeyValueRow(
                        "READ_MEDIA_VISUAL_USER_SELECTED",
                        diagnostics.readMediaVisualUserSelectedState,
                        highlight = diagnostics.readMediaVisualUserSelectedState == "GRANTED",
                    )
                }
            }

            // Declared uses-permission lines from merged manifest
            item {
                DiagCard(title = "Declared <uses-permission> (${diagnostics.declaredPermissions.size})") {
                    if (diagnostics.declaredPermissions.isEmpty()) {
                        Text(
                            text = "None found",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        diagnostics.declaredPermissions.forEach { perm ->
                            Text(
                                text = perm,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            // Volumes and per-volume counts
            item {
                DiagCard(title = "Videos Found Per Volume (${diagnostics.externalVolumeNames.size})") {
                    if (diagnostics.externalVolumeNames.isEmpty()) {
                        Text(
                            text = "No volume names returned",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        diagnostics.externalVolumeNames.forEach { vol ->
                            val count = diagnostics.volumeCounts[vol]
                            KeyValueRow(
                                key = vol,
                                value = count?.let { if (it == 1) "1 video" else "$it videos" } ?: "Not scanned / error",
                                highlight = (count ?: 0) > 0,
                                isError = diagnostics.volumeCounts.containsKey(vol) && count == null,
                            )
                        }
                    }
                }
            }

            // Per-query raw counts
            item {
                DiagCard(title = "MediaStore Query Raw Counts (${diagnostics.queryResults.size})") {
                    if (diagnostics.queryResults.isEmpty()) {
                        Text(
                            text = "No queries executed yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        diagnostics.queryResults.forEachIndexed { idx, result ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = result.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = result.rowCount?.let { "$it rows" } ?: "FAILED",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        result.rowCount == null -> MaterialTheme.colorScheme.error
                                        result.rowCount > 0 -> CineWatchedGreen
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            Text(
                                text = "URI: ${result.uri}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Selection: ${result.selection}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!result.exceptionMessage.isNullOrBlank()) {
                                Text(
                                    text = "Note: ${result.exceptionMessage}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            // First 10 rows returned
            item {
                Text(
                    text = "FIRST 10 ROWS FOUND (${diagnostics.sampleRows.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            if (diagnostics.sampleRows.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "0 rows returned across all MediaStore queries.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(diagnostics.sampleRows, key = { "sample_${it.id}_${it.source}" }) { row ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = row.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Size: ${FormatUtils.formatFileSize(row.sizeBytes)} • Bucket: ${row.bucket} • Duration: ${FormatUtils.formatDuration(row.durationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Source: ${row.source} • ID: ${row.id}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun KeyValueRow(
    key: String,
    value: String,
    highlight: Boolean = false,
    isError: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
    ) {
        Text(
            text = key,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            fontWeight = if (highlight || isError) FontWeight.Bold else FontWeight.Medium,
            color = when {
                isError -> MaterialTheme.colorScheme.error
                highlight -> CineWatchedGreen
                else -> Color.Unspecified
            },
        )
    }
}
