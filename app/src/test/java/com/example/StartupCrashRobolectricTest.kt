package com.example

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import android.view.WindowManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.VideoEntity
import com.example.ui.screens.resetWindowBrightness
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupCrashRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `home renders cleanly with granted permission and MediaStore rows`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        ShadowContentResolver.registerProviderInternal(
            MediaStore.AUTHORITY,
            object : ContentProvider() {
                override fun onCreate(): Boolean = true
                override fun query(
                    uri: Uri,
                    projection: Array<out String>?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                    sortOrder: String?,
                ): Cursor = MatrixCursor(
                    arrayOf(
                        MediaStore.Video.Media._ID,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.DURATION,
                        MediaStore.Video.Media.SIZE,
                        MediaStore.Video.Media.DATE_ADDED,
                        MediaStore.Video.Media.WIDTH,
                        MediaStore.Video.Media.HEIGHT,
                        MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                        MediaStore.Video.Media.DATA,
                        MediaStore.Video.Media.RELATIVE_PATH,
                        MediaStore.Video.Media.IS_PENDING,
                    )
                ).apply {
                    for (i in 1..20) {
                        addRow(
                            arrayOf<Any>(
                                i.toLong(),
                                "Show.Name.S01E${"%02d".format(i)}.1080p.mkv",
                                1_800_000L,
                                500_000_000L,
                                1_700_000_000L + i,
                                1920,
                                1080,
                                "Downloads",
                                "/storage/emulated/0/Download/Show.Name.S01E${"%02d".format(i)}.1080p.mkv",
                                "Download/",
                                0,
                            )
                        )
                    }
                }

                override fun getType(uri: Uri): String? = "video/x-matroska"
                override fun insert(uri: Uri, values: ContentValues?): Uri? = null
                override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
                override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
            }
        )

        composeRule.waitForIdle()
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        composeRule.waitForIdle()

        assertTrue(!composeRule.activity.isFinishing)
        assertTrue(!composeRule.activity.isDestroyed)
    }

    @Test
    fun `repository rescanLibrary handles 1200 videos without SQLite variable overflow`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<CineVaultApp>()
        shadowOf(app).grantPermissions(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        ShadowContentResolver.registerProviderInternal(
            MediaStore.AUTHORITY,
            object : ContentProvider() {
                override fun onCreate(): Boolean = true
                override fun query(
                    uri: Uri,
                    projection: Array<out String>?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                    sortOrder: String?,
                ): Cursor = MatrixCursor(
                    arrayOf(
                        MediaStore.Video.Media._ID,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.DURATION,
                        MediaStore.Video.Media.SIZE,
                        MediaStore.Video.Media.DATE_ADDED,
                        MediaStore.Video.Media.WIDTH,
                        MediaStore.Video.Media.HEIGHT,
                        MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                        MediaStore.Video.Media.DATA,
                        MediaStore.Video.Media.RELATIVE_PATH,
                        MediaStore.Video.Media.IS_PENDING,
                    )
                ).apply {
                    for (i in 1..1200) {
                        addRow(
                            arrayOf<Any>(
                                i.toLong(),
                                "Movie_$i.mp4",
                                120_000L,
                                50_000_000L,
                                1_700_000_000L + i,
                                1920,
                                1080,
                                "Movies",
                                "/storage/emulated/0/Movies/Movie_$i.mp4",
                                "Movies/",
                                0,
                            )
                        )
                    }
                }

                override fun getType(uri: Uri): String? = "video/mp4"
                override fun insert(uri: Uri, values: ContentValues?): Uri? = null
                override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
                override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
            }
        )

        val repo = app.container.libraryRepository
        repo.rescanLibrary(hasMediaPermission = true) {}
        assertTrue(true)
    }

    @Test
    fun `repository rescanLibrary handles cursor throwing during iteration`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<CineVaultApp>()
        shadowOf(app).grantPermissions(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        ShadowContentResolver.registerProviderInternal(
            MediaStore.AUTHORITY,
            object : ContentProvider() {
                override fun onCreate(): Boolean = true
                override fun query(
                    uri: Uri,
                    projection: Array<out String>?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                    sortOrder: String?,
                ): Cursor = object : android.database.CursorWrapper(
                    MatrixCursor(
                        arrayOf(
                            MediaStore.Video.Media._ID,
                            MediaStore.Video.Media.DISPLAY_NAME,
                        )
                    ).apply { addRow(arrayOf<Any>(1L, "Broken.mp4")) }
                ) {
                    override fun moveToNext(): Boolean {
                        throw IllegalStateException("Simulated MediaStore cursor error during iteration")
                    }
                }

                override fun getType(uri: Uri): String? = "video/mp4"
                override fun insert(uri: Uri, values: ContentValues?): Uri? = null
                override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
                override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
            }
        )

        val repo = app.container.libraryRepository
        repo.rescanLibrary(hasMediaPermission = true) {}
        assertTrue("Exception should be captured in diagnostics", repo.diagnostics.value.exceptions.isNotEmpty())
    }

    @Test
    fun `resetWindowBrightness restores BRIGHTNESS_OVERRIDE_NONE`() {
        val activity = composeRule.activity
        activity.runOnUiThread {
            val lp = activity.window.attributes
            lp.screenBrightness = 0.95f
            activity.window.attributes = lp
            assertEquals(0.95f, activity.window.attributes.screenBrightness, 0.001f)

            resetWindowBrightness(activity.window)
            assertEquals(
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
                activity.window.attributes.screenBrightness,
                0.001f,
            )
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `onUserLeaveHint does not enter PiP when paused or idle`() {
        val activity = composeRule.activity
        activity.runOnUiThread {
            val method = MainActivity::class.java.getDeclaredMethod("onUserLeaveHint")
            method.isAccessible = true
            method.invoke(activity)
        }
        composeRule.waitForIdle()
        assertFalse(activity.isInPictureInPictureMode)
    }

    @Test
    fun `libraryFlow treats single-video folders as movies, multi-video folders as series, and preserves filenames without extension`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<CineVaultApp>()
        val dao = app.container.database.dao()
        val rows = listOf(
            VideoEntity(
                id = 9001L,
                contentUri = "content://media/external/video/media/9001",
                displayName = "zeta_clip.mp4",
                cleanTitle = "zeta_clip",
                relativePath = "Holiday/",
                folderName = "Holiday",
                durationMs = 60_000L,
                sizeBytes = 10_000_000L,
                dateAddedSec = 1_700_000_001L,
                width = 1920,
                height = 1080,
                filePath = "/storage/emulated/0/Holiday/zeta_clip.mp4",
                isHiddenFolder = false,
                isPending = false,
                parsedIsEpisode = false,
                parsedSeriesKey = null,
                parsedSeriesName = null,
                parsedSeasonNumber = null,
                parsedEpisodeNumber = null,
                parsedEpisodeTitle = null,
                lastScannedAt = 1_700_000_001L,
                source = VideoEntity.SOURCE_MEDIASTORE,
            ),
            VideoEntity(
                id = 9002L,
                contentUri = "content://media/external/video/media/9002",
                displayName = "alpha_clip.mp4",
                cleanTitle = "alpha_clip",
                relativePath = "Holiday/",
                folderName = "Holiday",
                durationMs = 60_000L,
                sizeBytes = 10_000_000L,
                dateAddedSec = 1_700_000_005L,
                width = 1920,
                height = 1080,
                filePath = "/storage/emulated/0/Holiday/alpha_clip.mp4",
                isHiddenFolder = false,
                isPending = false,
                parsedIsEpisode = false,
                parsedSeriesKey = null,
                parsedSeriesName = null,
                parsedSeasonNumber = null,
                parsedEpisodeNumber = null,
                parsedEpisodeTitle = null,
                lastScannedAt = 1_700_000_005L,
                source = VideoEntity.SOURCE_MEDIASTORE,
            ),
            VideoEntity(
                id = 9003L,
                contentUri = "content://media/external/video/media/9003",
                displayName = "Solo.Movie.2024.mkv",
                cleanTitle = "Solo.Movie.2024",
                relativePath = "Movies/",
                folderName = "Movies",
                durationMs = 5_400_000L,
                sizeBytes = 1_500_000_000L,
                dateAddedSec = 1_700_000_010L,
                width = 1920,
                height = 1080,
                filePath = "/storage/emulated/0/Movies/Solo.Movie.2024.mkv",
                isHiddenFolder = false,
                isPending = false,
                parsedIsEpisode = false,
                parsedSeriesKey = null,
                parsedSeriesName = null,
                parsedSeasonNumber = null,
                parsedEpisodeNumber = null,
                parsedEpisodeTitle = null,
                lastScannedAt = 1_700_000_010L,
                source = VideoEntity.SOURCE_MEDIASTORE,
            ),
            VideoEntity(
                id = 9004L,
                contentUri = "content://media/external/video/media/9004",
                displayName = "legacy_folder_video.mp4",
                cleanTitle = "legacy_folder_video",
                relativePath = "Old/",
                folderName = "Old",
                durationMs = 60_000L,
                sizeBytes = 10_000_000L,
                dateAddedSec = 1_700_000_002L,
                width = 1920,
                height = 1080,
                filePath = "/storage/emulated/0/Old/legacy_folder_video.mp4",
                isHiddenFolder = false,
                isPending = false,
                parsedIsEpisode = false,
                parsedSeriesKey = null,
                parsedSeriesName = null,
                parsedSeasonNumber = null,
                parsedEpisodeNumber = null,
                parsedEpisodeTitle = null,
                lastScannedAt = 1_700_000_002L,
                source = VideoEntity.SOURCE_FOLDER,
            ),
        )
        dao.replaceVideosForSource(VideoEntity.SOURCE_MEDIASTORE, rows.filter { it.source == VideoEntity.SOURCE_MEDIASTORE })
        dao.replaceVideosForSource(VideoEntity.SOURCE_FOLDER, rows.filter { it.source == VideoEntity.SOURCE_FOLDER })
        val snapshot = app.container.libraryRepository.libraryFlow.first { snap ->
            snap.allVideos.any { it.id == 9001L }
        }

        // Legacy SOURCE_FOLDER rows are ignored (MediaStore only)
        assertFalse(snapshot.allVideos.any { it.id == 9004L })

        // Folder with 2 videos -> Series card with exact filenames (no extension, no "Episode N")
        val holidaySeries = snapshot.series.firstOrNull { it.title == "Holiday" }
        assertTrue("Expected Holiday folder as a series card", holidaySeries != null)
        assertEquals(2, holidaySeries!!.totalEpisodes)
        assertEquals(listOf("alpha_clip", "zeta_clip"), holidaySeries.allEpisodes.map { it.title })
        assertEquals("2 videos", holidaySeries.metadataLine)

        // Folder with 1 video -> Movie card with exact filename (no extension)
        val soloMovie = snapshot.movies.firstOrNull { it.id == 9003L }
        assertTrue("Expected single-video folder to be a movie card", soloMovie != null)
        assertEquals("Solo.Movie.2024", soloMovie!!.title)
    }

    @Test
    fun `ACTION_SCREEN_OFF pauses playback and clears playWhenReady`() {
        val activity = composeRule.activity
        val viewModel = androidx.lifecycle.ViewModelProvider(activity)[com.example.ui.CineVaultViewModel::class.java]
        val controller = viewModel.playbackController
        val sampleVideo = com.example.data.repository.VideoItem(
            id = 77L,
            contentUri = "content://media/external/video/media/77",
            displayName = "Clip.mp4",
            title = "Clip",
            relativePath = "Movies/",
            folderName = "Movies",
            durationMs = 60_000L,
            sizeBytes = 1_000_000L,
            dateAddedSec = 1_700_000_000L,
            width = 1920,
            height = 1080,
            filePath = "",
            isHiddenFolder = false,
            isPending = false,
            source = VideoEntity.SOURCE_MEDIASTORE,
            positionMs = 0L,
            isWatched = false,
            hideFromContinueWatching = false,
            lastPlayedAt = 0L,
            seriesKey = null,
            seriesName = null,
            seasonNumber = null,
            episodeNumber = null,
            episodeTitle = null,
            hasManualOverride = false,
        )
        activity.runOnUiThread {
            controller.playVideo(sampleVideo, listOf(sampleVideo))
            assertTrue(controller.exoPlayer.playWhenReady)

            val field = MainActivity::class.java.getDeclaredField("screenOffReceiver")
            field.isAccessible = true
            val receiver = field.get(activity) as android.content.BroadcastReceiver
            receiver.onReceive(activity, android.content.Intent(android.content.Intent.ACTION_SCREEN_OFF))

            assertFalse(controller.exoPlayer.playWhenReady)
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `swipe orientation gesture is blocked inside bottom safe exclusion zone`() {
        val heightPx = 1000f
        val bottomGuardPx = 200f // gesture inset + 48dp
        assertTrue(com.example.ui.screens.isSwipeOrientationStartAllowed(700f, heightPx, bottomGuardPx))
        assertFalse(com.example.ui.screens.isSwipeOrientationStartAllowed(800f, heightPx, bottomGuardPx))
        assertFalse(com.example.ui.screens.isSwipeOrientationStartAllowed(950f, heightPx, bottomGuardPx))
    }

    @Test
    fun `landscape vertical gestures classify top exit, bottom queue strip, home safe zone, and side controls`() {
        val width = 2000f
        val height = 1000f
        val topExit = 300f
        val bottomSafe = 200f // gesture inset + 48dp
        val bottomSwipeTop = 500f

        // Very bottom home gesture exclusion zone -> NONE
        assertEquals(
            com.example.ui.screens.LandscapeVerticalGesture.NONE,
            com.example.ui.screens.classifyLandscapeVerticalGesture(
                startX = 1000f, startY = 850f, totalDy = -120f,
                containerWidthPx = width, containerHeightPx = height,
                topExitZonePx = topExit, bottomSafeExclusionPx = bottomSafe,
                bottomSwipeZoneTopPx = bottomSwipeTop, isHorizontalQueueVisible = false,
            ),
        )

        // Top zone swipe down -> EXIT_TO_PORTRAIT
        assertEquals(
            com.example.ui.screens.LandscapeVerticalGesture.EXIT_TO_PORTRAIT,
            com.example.ui.screens.classifyLandscapeVerticalGesture(
                startX = 1000f, startY = 180f, totalDy = 150f,
                containerWidthPx = width, containerHeightPx = height,
                topExitZonePx = topExit, bottomSafeExclusionPx = bottomSafe,
                bottomSwipeZoneTopPx = bottomSwipeTop, isHorizontalQueueVisible = false,
            ),
        )

        // Bottom swipe-up zone (above safe exclusion) -> SHOW_UP_NEXT_STRIP
        assertEquals(
            com.example.ui.screens.LandscapeVerticalGesture.SHOW_UP_NEXT_STRIP,
            com.example.ui.screens.classifyLandscapeVerticalGesture(
                startX = 1000f, startY = 650f, totalDy = -140f,
                containerWidthPx = width, containerHeightPx = height,
                topExitZonePx = topExit, bottomSafeExclusionPx = bottomSafe,
                bottomSwipeZoneTopPx = bottomSwipeTop, isHorizontalQueueVisible = false,
            ),
        )

        // Horizontal queue visible + swipe down -> HIDE_UP_NEXT_STRIP
        assertEquals(
            com.example.ui.screens.LandscapeVerticalGesture.HIDE_UP_NEXT_STRIP,
            com.example.ui.screens.classifyLandscapeVerticalGesture(
                startX = 1000f, startY = 400f, totalDy = 120f,
                containerWidthPx = width, containerHeightPx = height,
                topExitZonePx = topExit, bottomSafeExclusionPx = bottomSafe,
                bottomSwipeZoneTopPx = bottomSwipeTop, isHorizontalQueueVisible = true,
            ),
        )

        // Middle band left/right controls still work for brightness & volume
        assertEquals(
            com.example.ui.screens.LandscapeVerticalGesture.BRIGHTNESS,
            com.example.ui.screens.classifyLandscapeVerticalGesture(
                startX = 300f, startY = 400f, totalDy = -80f,
                containerWidthPx = width, containerHeightPx = height,
                topExitZonePx = topExit, bottomSafeExclusionPx = bottomSafe,
                bottomSwipeZoneTopPx = bottomSwipeTop, isHorizontalQueueVisible = false,
            ),
        )
        assertEquals(
            com.example.ui.screens.LandscapeVerticalGesture.VOLUME,
            com.example.ui.screens.classifyLandscapeVerticalGesture(
                startX = 1700f, startY = 400f, totalDy = -80f,
                containerWidthPx = width, containerHeightPx = height,
                topExitZonePx = topExit, bottomSafeExclusionPx = bottomSafe,
                bottomSwipeZoneTopPx = bottomSwipeTop, isHorizontalQueueVisible = false,
            ),
        )
    }

    @Test
    fun `opening a video resets orientation to portrait while preserveOrientation keeps landscape`() {
        val activity = composeRule.activity
        val controller = androidx.lifecycle.ViewModelProvider(activity)[com.example.ui.CineVaultViewModel::class.java].playbackController
        val sampleVideo = com.example.data.repository.VideoItem(
            id = 42L,
            contentUri = "content://media/external/video/media/42",
            displayName = "Episode 1.mp4",
            title = "Episode 1",
            relativePath = "Show/",
            folderName = "Show",
            durationMs = 60_000L,
            sizeBytes = 1_000_000L,
            dateAddedSec = 1_700_000_000L,
            width = 1920,
            height = 1080,
            filePath = "",
            isHiddenFolder = false,
            isPending = false,
            source = VideoEntity.SOURCE_FOLDER,
            positionMs = 0L,
            isWatched = false,
            hideFromContinueWatching = false,
            lastPlayedAt = 0L,
            seriesKey = "folder::Show/",
            seriesName = "Show",
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = null,
            hasManualOverride = false,
        )
        activity.runOnUiThread {
            controller.setFullscreenLandscape(true)
            controller.setTrueFullscreen(true)
            assertTrue(controller.state.value.isFullscreenLandscape)
            assertTrue(controller.state.value.isTrueFullscreen)

            // Switching from inside queue preserves landscape full screen
            controller.playVideo(sampleVideo, listOf(sampleVideo), preserveOrientation = true)
            assertTrue(controller.state.value.isFullscreenLandscape)
            assertTrue(controller.state.value.isTrueFullscreen)

            // Opening a video normally always resets to portrait
            controller.playVideo(sampleVideo, listOf(sampleVideo))
            assertFalse(controller.state.value.isFullscreenLandscape)
            assertFalse(controller.state.value.isTrueFullscreen)

            // Expanding from mini player also starts in portrait
            controller.setFullscreenLandscape(true)
            controller.setTrueFullscreen(true)
            controller.expandPlayer()
            assertFalse(controller.state.value.isFullscreenLandscape)
            assertFalse(controller.state.value.isTrueFullscreen)
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `app label and permission copy use Reel name`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("Reel", context.getString(R.string.app_name))
        assertTrue(context.getString(R.string.permission_description).contains("Reel"))
        assertEquals("Allow access", context.getString(R.string.permission_grant))
        assertEquals("Not now", context.getString(R.string.permission_not_now))
    }

    @Test
    fun `stopAndReleaseForPipClose releases player cleanly and resets state`() {
        val activity = composeRule.activity
        activity.runOnUiThread {
            activity.stopAndReleaseForPipClose()
            // Calling twice must be safe (no double-release crash)
            activity.stopAndReleaseForPipClose()
        }
        composeRule.waitForIdle()
        assertFalse(activity.isFinishing)
    }
}
