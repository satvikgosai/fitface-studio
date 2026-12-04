package dev.fitface.studio.core.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.fitface.studio.core.model.AppRelease
import dev.fitface.studio.core.model.AppVersion
import dev.fitface.studio.core.model.PublishedNotes
import dev.fitface.studio.core.model.WhatsNew
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.whatsNewPreferences by preferencesDataStore(
    name = "whats_new",
    // Read at every start-up by the menu above every screen: an unreadable file starts again
    // empty, which at worst shows the notes once more, rather than stopping the app opening.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

private val LastShownKey = stringPreferencesKey("last_shown_version")

/** The version the cached notes belong to: set by every feed read, notes or not. */
private val NotesVersionKey = stringPreferencesKey("notes_version")
private val NotesDateKey = stringPreferencesKey("notes_date")
private val NotesTextKey = stringPreferencesKey("notes_text")

/**
 * "What's new": this build's own notes, from its release page.
 *
 * Nothing here touches the network. The update checks read the release feed anyway, and hand
 * it to [remember], which keeps the installed version's notes in private preferences. They
 * are fetched once after an update (`AppUpdater.checkDaily` checks straight away while
 * [needsNotes]) and refreshed by each daily check, so a correction made on the release page
 * reaches the app. When to show them is decided by [WhatsNew.decide].
 */
@Singleton
class WhatsNewRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val installed: AppVersion? by lazy { AppVersion.parse(context.installedIdentity()?.versionName) }

    /**
     * Whether this install replaced an earlier one. The two times are equal on a fresh
     * install and only `lastUpdateTime` moves on an update.
     */
    private val isUpdate: Boolean by lazy {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.lastUpdateTime > info.firstInstallTime
        }.getOrDefault(false)
    }

    /** What is stored, or nothing while the file cannot be read. */
    private val stored: Flow<Preferences> = context.whatsNewPreferences.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }

    /** This build's notes once a check has cached them; null until then, and for a build with none. */
    val notes: Flow<PublishedNotes?> = stored.map(::cachedNotes)

    /** The notes to show once after an update, as soon as they are cached; null otherwise. */
    val atStartup: Flow<PublishedNotes?> = stored.map { stored ->
        val notes = cachedNotes(stored)
        val action = WhatsNew.decide(installed, AppVersion.parse(stored[LastShownKey]), isUpdate, notes != null)
        notes.takeIf { action == WhatsNew.Action.Show }
    }

    /** Records this version at start-up when there is nothing to show for it: a fresh install, a downgrade. */
    suspend fun settle() {
        val lastShown = AppVersion.parse(stored.first()[LastShownKey])
        if (WhatsNew.decide(installed, lastShown, isUpdate, hasNotes = false) == WhatsNew.Action.Record) markShown()
    }

    /**
     * Records this build's version as shown, so start-up does not show it again. A write that
     * fails leaves the notes to show once more, which is all it costs.
     */
    suspend fun markShown() {
        val version = installed ?: return
        try {
            context.whatsNewPreferences.edit { it[LastShownKey] = version.raw }
        } catch (_: IOException) {
        }
    }

    /** Whether the feed has not been read since this version was installed. */
    suspend fun needsNotes(): Boolean {
        val version = installed ?: return false
        val looked = AppVersion.parse(stored.first()[NotesVersionKey])
        return looked == null || looked.compareTo(version) != 0
    }

    /**
     * Keeps the installed version's notes from a feed just read, or that it has none — a
     * local build, or a release with no notes — so [needsNotes] does not fetch again for it.
     */
    suspend fun remember(releases: List<AppRelease>) {
        val version = installed ?: return
        val notes = releases.firstOrNull { it.version.compareTo(version) == 0 }?.notes
        context.whatsNewPreferences.edit { stored ->
            stored[NotesVersionKey] = version.raw
            if (notes == null) {
                stored.remove(NotesTextKey)
                stored.remove(NotesDateKey)
            } else {
                stored[NotesTextKey] = notes.text
                val date = notes.date
                if (date == null) stored.remove(NotesDateKey) else stored[NotesDateKey] = date
            }
        }
    }

    /** The cached notes, if they are this build's: the cache from before an update is not. */
    private fun cachedNotes(stored: Preferences): PublishedNotes? {
        val version = installed ?: return null
        val cached = AppVersion.parse(stored[NotesVersionKey]) ?: return null
        if (cached.compareTo(version) != 0) return null
        val text = stored[NotesTextKey]?.takeIf { it.isNotBlank() } ?: return null
        return PublishedNotes(version, stored[NotesDateKey], text)
    }
}
