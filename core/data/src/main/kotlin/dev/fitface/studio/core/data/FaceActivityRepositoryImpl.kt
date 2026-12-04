package dev.fitface.studio.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.fitface.studio.core.model.FaceActivityRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.faceActivityPreferences by preferencesDataStore(
    name = "face_activity",
    // A record of what was used recently is worth nothing next to a library that opens:
    // an unreadable file starts again empty rather than throwing into every screen.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

private const val KeyPrefix = "face:"

/**
 * When each catalogue face was last used in a way no project records, kept in private
 * preferences rather than the projects database, so recording a use needs no schema change.
 *
 * One `long` per face, keyed `face:<faceId>`. Only ever moves forward: a late write carrying
 * an older time cannot make a face look less recent than it is.
 */
@Singleton
class FaceActivityRepositoryImpl internal constructor(
    private val store: DataStore<Preferences>,
) : FaceActivityRepository {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context.faceActivityPreferences)

    override val lastUsed: Flow<Map<String, Long>> = store.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { stored ->
            stored.asMap().entries.mapNotNull { (key, value) ->
                val faceId = key.name.removePrefix(KeyPrefix)
                if (faceId == key.name || faceId.isEmpty() || value !is Long) null else faceId to value
            }.toMap()
        }

    override suspend fun recordUse(faceId: String, atEpochMillis: Long) {
        if (faceId.isBlank()) return
        val key = longPreferencesKey("$KeyPrefix$faceId")
        store.edit { stored ->
            if ((stored[key] ?: Long.MIN_VALUE) < atEpochMillis) stored[key] = atEpochMillis
        }
    }
}
