package com.example

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.CineVaultDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.repository.LibraryRepository
import com.example.data.scanner.FolderTreeScanner
import com.example.data.scanner.MediaStoreScanner
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class AppContainer(application: Application, previousCrashReport: String?) {
    val database: CineVaultDatabase = CineVaultDatabase.getInstance(application)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(application)
    val scanner: MediaStoreScanner = MediaStoreScanner(application)
    val folderTreeScanner: FolderTreeScanner = FolderTreeScanner(application)
    val libraryRepository: LibraryRepository = LibraryRepository(
        dao = database.dao(),
        scanner = scanner,
        folderScanner = folderTreeScanner,
        preferences = preferencesRepository,
        previousCrashReport = previousCrashReport,
    )
}

class CineVaultApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val crashFile = File(filesDir, CRASH_LOG_FILE)
        val previousCrash = runCatching {
            if (crashFile.exists()) {
                val text = crashFile.readText().trim()
                crashFile.delete()
                text.takeIf { it.isNotBlank() }
            } else {
                null
            }
        }.getOrNull()

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val snippet = "Previous crash (${thread.name}): ${throwable.javaClass.simpleName}: ${throwable.message}\n" +
                    sw.toString().lines().take(12).joinToString("\n")
                crashFile.writeText(snippet)
                Log.e("CineVaultCrash", snippet)
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }

        container = AppContainer(this, previousCrash)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("video_thumbnails"))
                    .maxSizeBytes(150L * 1024L * 1024L) // 150 MB disk cache for fast 1000+ item scrolling
                    .build()
            }
            .crossfade(180)
            .respectCacheHeaders(false)
            .build()
    }

    companion object {
        private const val CRASH_LOG_FILE = "last_crash.txt"
    }
}
