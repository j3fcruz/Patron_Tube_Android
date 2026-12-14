package com.patronhubdevs.tube

import android.content.pm.PackageManager
import android.security.NetworkSecurityPolicy
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.patronhubdevs.tube.core.playback.GuardResult
import com.patronhubdevs.tube.core.playback.IndependentMediaGuard
import com.patronhubdevs.tube.core.retention.RetentionPolicy
import com.patronhubdevs.tube.data.auth.KeystoreCipher
import com.patronhubdevs.tube.data.db.BookmarkEntity
import com.patronhubdevs.tube.data.db.LocalMediaEntity
import com.patronhubdevs.tube.data.db.MediaOrigin
import com.patronhubdevs.tube.data.db.RecentItemEntity
import com.patronhubdevs.tube.data.db.RecentKind
import com.patronhubdevs.tube.data.db.TubeDatabase
import com.patronhubdevs.tube.data.repo.LibraryRepository
import com.patronhubdevs.tube.nativecore.MediaKind
import com.patronhubdevs.tube.nativecore.NativeCoreEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

@RunWith(AndroidJUnit4::class)
class NativeCoreOnDeviceTest {
    @Test
    fun rustLibraryLoadsAndWorksOnDevice() {
        val engine = NativeCoreEngine()
        assertTrue("libtube_core.so must be packaged", engine.isAvailable)
        assertEquals("dQw4w9WgXcQ", engine.extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertTrue(engine.isYouTubeHost("www.youtube.com"))
        assertEquals(253L, engine.parseDurationSeconds("PT4M13S"))
        assertEquals(MediaKind.Unknown, engine.sniffMedia(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        val guard = IndependentMediaGuard(engine)
        assertTrue(guard.check("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "x") is GuardResult.Rejected)
    }
}

@RunWith(AndroidJUnit4::class)
class KeystoreCipherTest {
    private val cipher = KeystoreCipher("phd_tube_test_key")
    @After fun cleanup() = cipher.deleteKey()

    @Test
    fun roundTripAndTamperDetection() {
        val pt = "profile".toByteArray()
        val blob = cipher.encrypt(pt)
        assertFalse(blob.copyOfRange(13, blob.size).contentEquals(pt))
        assertArrayEquals(pt, cipher.decrypt(blob))
        val tampered = blob.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertNull(cipher.decrypt(tampered))
        assertNull(cipher.decrypt(byteArrayOf(9, 9, 9)))
    }

    @Test
    fun ivIsRandomPerEncryption() {
        assertFalse(cipher.encrypt(byteArrayOf(1)).contentEquals(cipher.encrypt(byteArrayOf(1))))
    }
}

@RunWith(AndroidJUnit4::class)
class LibraryDatabaseTest {
    private lateinit var db: TubeDatabase
    private lateinit var repo: LibraryRepository
    private var now = TimeUnit.DAYS.toMillis(100)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TubeDatabase::class.java).build()
        val engine = NativeCoreEngine()
        repo = LibraryRepository(db, engine, IndependentMediaGuard(engine), RetentionPolicy { now }) { now }
    }

    @After fun tearDown() = db.close()

    @Test
    fun retentionStripsExpiredYouTubeMetadataButKeepsBookmark() = runTest {
        val old = now - TimeUnit.DAYS.toMillis(31)
        db.bookmarks().insert(BookmarkEntity("dQw4w9WgXcQ", "t", "c", "https://i.ytimg.com/x.jpg", old, old))
        db.recentItems().upsert(RecentItemEntity("YOUTUBE_VIDEO:dQw4w9WgXcQ", RecentKind.YOUTUBE_VIDEO, "dQw4w9WgXcQ", "t", null, old, old))
        db.recentItems().upsert(RecentItemEntity("LOCAL_MEDIA:1", RecentKind.LOCAL_MEDIA, "1", "mine", null, null, old))
        val r = repo.applyRetention()
        assertEquals(1, r.bookmarksStripped)
        assertEquals(1, r.recentsDeleted)
        val b = db.bookmarks().all().first().single()
        assertNull(b.title); assertNull(b.thumbnailUrl); assertEquals("dQw4w9WgXcQ", b.videoId)
        assertEquals(listOf(RecentKind.LOCAL_MEDIA), db.recentItems().recent().first().map { it.kind })
    }

    @Test
    fun searchHistoryDeduplicatesCaseInsensitively() = runTest {
        repo.recordSearch("Kotlin  Compose")
        now += 1
        repo.recordSearch(" kotlin compose ")
        val h = db.searchHistory().recent().first()
        assertEquals(1, h.size)
        assertEquals("kotlin compose", h.single().queryText)
    }

    @Test
    fun deletingMediaCascadesToPlaylistsAndPositions() = runTest {
        val id = db.localMedia().insert(LocalMediaEntity(uri = "content://x/1", displayName = "a", mimeType = null, sizeBytes = null, mediaKindCode = 1, isVideo = true, origin = MediaOrigin.LOCAL_DOCUMENT, addedAt = now))
        val pl = repo.createLocalPlaylist("p")
        repo.addToLocalPlaylist(pl, id)
        repo.savePosition(id, 60_000, 600_000)
        assertEquals(1, db.localPlaylists().items(pl).first().size)
        repo.deleteLocalMedia(id)
        assertEquals(0, db.localPlaylists().items(pl).first().size)
        assertNull(db.playbackPositions().get(id))
    }

    @Test
    fun youTubeUrlStoredInLibraryIsRejectedAtPlayTime() = runTest {
        val id = db.localMedia().insert(LocalMediaEntity(uri = "https://www.youtube.com/watch?v=dQw4w9WgXcQ", displayName = "bad", mimeType = null, sizeBytes = null, mediaKindCode = 0, isVideo = true, origin = MediaOrigin.AUTHORIZED_REMOTE, addedAt = now))
        val entity = db.localMedia().byId(id)!!
        assertTrue(repo.toPlayable(entity) is GuardResult.Rejected)
    }
}

@RunWith(AndroidJUnit4::class)
class ReleaseSecurityPostureTest {
    @Test
    fun cleartextTrafficIsNotPermitted() {
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted)
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("www.googleapis.com"))
    }

    @Test
    fun onlyExpectedComponentsAreExported() {
        val pm = context.packageManager
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS or PackageManager.GET_RECEIVERS)
        val exported = buildList {
            info.activities?.filter { it.exported }?.forEach { add(it.name) }
            info.services?.filter { it.exported }?.forEach { add(it.name) }
            info.providers?.filter { it.exported }?.forEach { add(it.name) }
            info.receivers?.filter { it.exported && it.permission == null }?.forEach { add(it.name) }
        }.filter { it.startsWith("com.patronhubdevs") }
        assertEquals(
            setOf("com.patronhubdevs.tube.MainActivity", "com.patronhubdevs.tube.playback.independent.IndependentPlaybackService"),
            exported.toSet(),
        )
    }

    @Test
    fun backupIsDisabledAndNoDangerousPermissions() {
        val app = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertEquals(0, app.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP)
        val perms = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        listOf("android.permission.READ_EXTERNAL_STORAGE", "android.permission.READ_MEDIA_VIDEO", "android.permission.ACCESS_FINE_LOCATION", "android.permission.GET_ACCOUNTS", "android.permission.READ_CONTACTS")
            .forEach { assertFalse("unexpected permission $it", it in perms) }
    }
}
