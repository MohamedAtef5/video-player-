package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CineVaultDatabase
import com.example.data.local.FavoriteEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.VideoEntity
import com.example.data.repository.LibraryRepository
import com.example.data.scanner.MediaStoreScanner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FavoritesTest {

    private lateinit var db: CineVaultDatabase
    private lateinit var repository: LibraryRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, CineVaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LibraryRepository(
            dao = db.dao(),
            scanner = MediaStoreScanner(context),
            preferences = PreferencesRepository(context),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun sampleVideo(id: Long, name: String, uri: String) = VideoEntity(
        id = id,
        contentUri = uri,
        source = VideoEntity.SOURCE_MEDIASTORE,
        displayName = name,
        cleanTitle = name.substringBeforeLast('.'),
        relativePath = "Movies/",
        folderName = "Movies",
        durationMs = 120_000L,
        sizeBytes = 50_000_000L,
        dateAddedSec = 1000L + id,
        width = 1920,
        height = 1080,
        filePath = "/storage/emulated/0/Movies/$name",
        isHiddenFolder = false,
        isPending = false,
        parsedIsEpisode = false,
        parsedSeriesName = null,
        parsedSeriesKey = null,
        parsedSeasonNumber = null,
        parsedEpisodeNumber = null,
        parsedEpisodeTitle = null,
        lastScannedAt = 1000L,
    )

    @Test
    fun `favorites persist across rescans and id changes via contentUri`() = runBlocking {
        val uriA = "content://media/external/video/media/101"
        val uriB = "content://media/external/video/media/102"
        db.dao().replaceVideosForSource(
            VideoEntity.SOURCE_MEDIASTORE,
            listOf(sampleVideo(1L, "Alpha.mp4", uriA), sampleVideo(2L, "Beta.mp4", uriB)),
        )

        assertTrue(db.dao().toggleFavorite(uriA, timestamp = 100L))
        assertTrue(db.dao().toggleFavorite(uriB, timestamp = 200L))

        // Simulate rescan replacing MediaStore rows with different IDs but same contentUris
        db.dao().replaceVideosForSource(
            VideoEntity.SOURCE_MEDIASTORE,
            listOf(sampleVideo(99L, "Alpha.mp4", uriA), sampleVideo(100L, "Beta.mp4", uriB)),
        )

        val snapshot = repository.libraryFlow.first()
        assertEquals(2, snapshot.favorites.size)
        // Newest-favorited first
        assertEquals(uriB, snapshot.favorites[0].contentUri)
        assertEquals(uriA, snapshot.favorites[1].contentUri)
        assertTrue(snapshot.allVideos.all { it.isFavorite })
    }

    @Test
    fun `removing favorite never deletes or hides video from library`() = runBlocking {
        val uri = "content://media/external/video/media/201"
        db.dao().replaceVideosForSource(
            VideoEntity.SOURCE_MEDIASTORE,
            listOf(sampleVideo(10L, "KeepMe.mp4", uri)),
        )

        db.dao().upsertFavorite(FavoriteEntity(contentUri = uri, favoritedAt = 500L))
        repository.removeFavorite(uri)

        val snapshot = repository.libraryFlow.first()
        assertTrue(snapshot.favorites.isEmpty())
        assertEquals(1, snapshot.allVideos.size)
        assertEquals(uri, snapshot.allVideos.first().contentUri)
        assertFalse(snapshot.allVideos.first().isFavorite)
    }
}
