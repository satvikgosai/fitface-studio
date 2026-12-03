package dev.fitface.studio.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class FaceActivityRepositoryTest {
    private val directory: File = Files.createTempDirectory("face-activity").toFile()
    private val file = File(directory, "face_activity.preferences_pb")
    private val jobs = mutableListOf<Job>()

    @After
    fun cleanup() = runBlocking {
        jobs.forEach { it.cancelAndJoin() }
        directory.deleteRecursively()
        Unit
    }

    private fun open(): FaceActivityRepositoryImpl {
        val job = Job().also(jobs::add)
        val store = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job),
            produceFile = { file },
        )
        return FaceActivityRepositoryImpl(store)
    }

    @Test
    fun startsEmpty() = runBlocking {
        assertEquals(emptyMap<String, Long>(), open().lastUsed.first())
    }

    @Test
    fun recordsEachFaceSeparately() = runBlocking {
        val activity = open()
        activity.recordUse("00112", 100)
        activity.recordUse("00022", 300)
        assertEquals(mapOf("00112" to 100L, "00022" to 300L), activity.lastUsed.first())
    }

    @Test
    fun anOlderTimeNeverReplacesANewerOne() = runBlocking {
        // A late write carrying an earlier time must not make a face look less recent.
        val activity = open()
        activity.recordUse("00112", 500)
        activity.recordUse("00112", 200)
        assertEquals(mapOf("00112" to 500L), activity.lastUsed.first())
        activity.recordUse("00112", 900)
        assertEquals(mapOf("00112" to 900L), activity.lastUsed.first())
    }

    @Test
    fun aBlankFaceIdIsIgnored() = runBlocking {
        val activity = open()
        activity.recordUse(" ", 100)
        assertEquals(emptyMap<String, Long>(), activity.lastUsed.first())
    }

    @Test
    fun survivesARestart() = runBlocking {
        open().recordUse("00112", 100)
        jobs.removeAt(0).cancelAndJoin()
        assertEquals(mapOf("00112" to 100L), open().lastUsed.first())
    }
}
