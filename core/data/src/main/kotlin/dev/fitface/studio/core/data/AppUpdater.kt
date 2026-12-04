package dev.fitface.studio.core.data

import android.content.Context
import android.content.Intent
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.fitface.studio.core.model.AppRelease
import dev.fitface.studio.core.model.AppUpdateState
import dev.fitface.studio.core.model.AppVersion
import dev.fitface.studio.core.model.DiagnosticsLog
import dev.fitface.studio.core.model.DownloadProgress
import dev.fitface.studio.core.model.UpdateBlocker
import dev.fitface.studio.core.model.UpdateNotice
import dev.fitface.studio.core.model.UpdateSchedule
import dev.fitface.studio.core.model.WatchFaceException
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Context.updatePreferences by preferencesDataStore(
    name = "app_update",
    // When the last check ran and what it found: an unreadable file starts again empty, which
    // only brings the next daily check forward, rather than failing every check.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

private val LastCheckKey = longPreferencesKey("last_check_millis")
private val NewestKey = stringPreferencesKey("newest_version")
private val SeenKey = stringPreferencesKey("seen_version")

/**
 * Whether a newer build has been published, and getting it installed.
 *
 * A concrete `@Singleton` with a `StateFlow` and no interface behind it, exactly as
 * `Fit3DirectInstaller` is: its only consumer is the app shell, nothing fakes it, and
 * every decision worth testing has been lifted out into pure code — `AppVersion`,
 * `GitHubReleaseFeed`, `isTrustedUpdateHost`, `signingVerdict`.
 *
 * **It owns its own scope, and that is the point.** The APK is 36 MiB, and the menu that
 * starts the download is in both top bars, so a download begun in the library has to
 * survive opening a face in the editor. In a `viewModelScope` it would be cancelled the
 * moment the nav entry it belonged to went away.
 *
 * One thing runs on its own: [checkDaily], at most once a day when the app opens, which
 * reads the same feed for the menu ([notice]) and never moves the dialog's [state]. Every
 * read of the feed also hands it to [WhatsNewRepository], which keeps the installed
 * version's notes from it.
 * Anything more — a download, an install — waits for someone to tap *Check for update*.
 * A day apart keeps the app well inside GitHub's unauthenticated rate limit.
 */
@Singleton
// The constructor is internal because the three collaborators are: they are this
// module's own plumbing, and only `AppUpdater` itself is reached from outside.
class AppUpdater @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val downloads: UpdateDownloads,
    private val installer: UpdateInstaller,
    private val diagnostics: DiagnosticsLog,
    private val whatsNew: WhatsNewRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val mutableState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = mutableState.asStateFlow()

    private val mutableNotice = MutableStateFlow<UpdateNotice?>(null)

    /** A newer release found by either check, for the app menu; null when there is none. */
    val notice: StateFlow<UpdateNotice?> = mutableNotice.asStateFlow()

    /**
     * The system's install confirmation, for an Activity to launch.
     *
     * A separate channel rather than a field on [AppUpdateState] because an `Intent` is an
     * Android type and the state lives in `:core:model`, which is framework-free — and
     * because it is an event: replaying it after a rotation would reopen the system
     * installer over and over.
     */
    private val mutableConfirmations = MutableSharedFlow<Intent>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val confirmations: Flow<Intent> = mutableConfirmations.asSharedFlow()

    private val workLock = Any()
    private var work: Job? = null
    private var workGeneration = 0L

    /**
     * `0.1.1 (17)` for the running build, which is what the About dialog shows.
     *
     * The same reader `DiagnosticsReporter` uses for the report's `app=` line, so the
     * dialog and the report cannot disagree about what is installed.
     */
    fun installedVersion(): String = context.installedVersionLabel()

    /** Whether "install unknown apps" is on. Read fresh; it can be revoked at any moment. */
    fun canInstallPackages(): Boolean = installer.canInstallPackages()

    fun installPermissionIntent(): Intent? = installer.installPermissionIntent()

    /**
     * Re-reads the install permission and moves the state on if it has been granted.
     *
     * Called when the reader comes back from the Settings screen this flow sent them to.
     * Without it the dialog kept saying "Android needs your permission" after they had
     * just given it, because the verdict was baked in when the check ran — so the only way
     * forward was to close the dialog and start again.
     *
     * Deliberately no network: this recomputes one boolean against the release already
     * found, rather than fetching the feed a second time for a question that has nothing
     * to do with it.
     */
    fun recheckInstallPermission() {
        val permitted = installer.canInstallPackages()
        mutableState.value = when (val current = mutableState.value) {
            is AppUpdateState.Available -> current.copy(installBlockedUpFront = !permitted)
            // Downloaded, then refused for the permission alone. Now that it is granted
            // the file on disk is installable as it stands.
            is AppUpdateState.Blocked ->
                if (permitted && current.blocker == UpdateBlocker.INSTALL_NOT_PERMITTED) {
                    AppUpdateState.ReadyToInstall(current.release)
                } else {
                    current
                }
            else -> current
        }
    }

    fun check() = start(AppUpdateState.Checking, { !it.isBusy }) { generation ->
        val installed = requireNotNull(context.installedIdentity()) {
            "the package manager cannot describe this app"
        }
        val current = AppVersion.parse(installed.versionName)
        val releases = withContext(Dispatchers.IO) { GitHubReleaseFeed.parse(downloads.fetchFeed()) }
        val newest = GitHubReleaseFeed.newest(releases)
        // Kept only if it is the release about to be offered. Keeping "the newest release"
        // outright would keep the 36 MiB file for ever once its update was installed:
        // newest would then equal installed, and the sweep would spare the very file it
        // exists to remove.
        val offered = newest?.takeIf { candidate -> current != null && candidate.version > current }
        currentCoroutineContext().ensureActive()
        // The dialog is about to offer this, so the menu's dot has done its job. The entry
        // keeps saying "Update available" until it is installed. Only bookkeeping: a write
        // that fails is logged, and the dialog still says what the feed held.
        try {
            remember(newest?.version, current, seen = offered?.version)
            whatsNew.remember(releases)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            diagnostics.warn(TAG, "update check could not record what it found", error.message)
        }
        downloads.forgetStale(keep = offered)
        diagnostics.info(
            TAG,
            "update check installed=${installed.versionName} newest=${newest?.version?.raw}",
        )
        publish(generation, when {
            // Not "up to date". The feed answered and held nothing this app could use,
            // which is what a renamed asset or a re-shaped response looks like — and
            // reporting that as current would leave a reader told they were on the newest
            // build for as long as the mistake lasted.
            newest == null -> AppUpdateState.Failed(
                "No published build could be found to compare against.",
                "the release feed carried no usable release",
            )
            current == null -> AppUpdateState.Failed(
                "This app could not read its own version, so there is nothing to compare.",
                "unparseable installed versionName=${installed.versionName}",
            )
            newest.version > current -> offer(newest, installed.label)
            // Equal, or the installed build is ahead of anything published — a local
            // build. Never offer the older one: it cannot install over this and the only
            // way through deletes every saved project.
            else -> AppUpdateState.UpToDate(installed.label)
        })
    }

    /**
     * Checks the feed for the menu's dot, if the last check is a day old, and otherwise
     * shows what that check found. Quiet: a failure is logged and the dot stays as it was,
     * and the dialog's [state] is never touched, so this cannot interrupt a check, download
     * or install someone started.
     */
    fun checkDaily() {
        scope.launch {
            try {
                val installed = AppVersion.parse(context.installedIdentity()?.versionName) ?: return@launch
                val stored = context.updatePreferences.data.first()
                // Straight away, not a day later, after an update: the new version's notes
                // are in the same feed, and "What's new" waits for them.
                val due = UpdateSchedule.isDue(stored[LastCheckKey], System.currentTimeMillis()) ||
                    whatsNew.needsNotes()
                val newest = if (due) {
                    val releases = GitHubReleaseFeed.parse(downloads.fetchFeed())
                    GitHubReleaseFeed.newest(releases)?.version.also { found ->
                        diagnostics.info(TAG, "daily update check installed=${installed.raw} newest=${found?.raw}")
                        remember(found, installed, seen = null)
                        whatsNew.remember(releases)
                    }
                } else {
                    AppVersion.parse(stored[NewestKey])
                }
                mutableNotice.value = UpdateSchedule.notice(newest, installed, AppVersion.parse(stored[SeenKey]))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                diagnostics.warn(
                    TAG,
                    "daily update check failed",
                    (error as? WatchFaceException)?.technicalDetail ?: error.message,
                )
            }
        }
    }

    /**
     * Records what a check found and when, and updates [notice]. [seen] is the version the
     * dialog is offering, if it is offering one.
     */
    private suspend fun remember(newest: AppVersion?, installed: AppVersion?, seen: AppVersion?) {
        val preferences = context.updatePreferences.edit { stored ->
            stored[LastCheckKey] = System.currentTimeMillis()
            if (newest == null) stored.remove(NewestKey) else stored[NewestKey] = newest.raw
            if (seen != null) stored[SeenKey] = seen.raw
        }
        mutableNotice.value = UpdateSchedule.notice(newest, installed, AppVersion.parse(preferences[SeenKey]))
    }

    /**
     * The offer for [release]: **Download**, or straight to **Install** when an earlier visit
     * to this dialog already downloaded it. Without that, reopening the dialog offered the
     * download again, and tapping it flashed the download screen while the finished file
     * was found and checked.
     */
    // Internal for AppUpdaterTest; nothing outside this class calls it.
    internal suspend fun offer(release: AppRelease, installedLabel: String): AppUpdateState {
        if (!downloads.isComplete(release)) {
            return AppUpdateState.Available(
                release = release,
                installedVersion = installedLabel,
                installBlockedUpFront = !installer.canInstallPackages(),
            )
        }
        val blocker = withContext(Dispatchers.IO) { inspect(release, downloads.fileFor(release).absolutePath) }
        return when {
            blocker != null -> AppUpdateState.Blocked(release, blocker)
            // The same refusal install() would reach, with the same way out: the permission
            // screen, after which recheckInstallPermission() offers Install.
            !installer.canInstallPackages() -> AppUpdateState.Blocked(release, UpdateBlocker.INSTALL_NOT_PERMITTED)
            else -> AppUpdateState.ReadyToInstall(release)
        }
    }

    fun download() {
        val offered = mutableState.value as? AppUpdateState.Available ?: return
        val release = offered.release
        start(
            AppUpdateState.Downloading(release, DownloadProgress(0, release.assetBytes)),
            { it == offered },
        ) { generation ->
            val hasRoom = downloads.hasRoomFor(release)
            currentCoroutineContext().ensureActive()
            if (!hasRoom) {
                publish(generation, AppUpdateState.Blocked(release, UpdateBlocker.NOT_ENOUGH_SPACE))
                return@start
            }
            // Whole percentages only. Reported per read, a 36 MiB download emits about
            // 4,600 times, and every one of those is a state change the whole dialog
            // recomposes on.
            var lastPercent = -1
            val job = currentCoroutineContext()[Job]
            val file = withContext(Dispatchers.IO) {
                downloads.download(release) { progress ->
                    // The loop this arrives from is blocking, so a cancel can land between
                    // two reads and one more callback can follow it. Unguarded, that write
                    // put `Downloading` straight back over the state `cancel()` had just
                    // restored — so the dialog went on counting up after you cancelled it.
                    if (job?.isActive != true) return@download
                    val percent = (progress.fraction * 100).toInt()
                    if (percent != lastPercent) {
                        lastPercent = percent
                        publish(generation, AppUpdateState.Downloading(release, progress))
                    }
                }
            }
            val blocker = inspect(release, file.absolutePath)
            currentCoroutineContext().ensureActive()
            publish(generation, if (blocker == null) {
                AppUpdateState.ReadyToInstall(release)
            } else {
                AppUpdateState.Blocked(release, blocker)
            })
        }
    }

    fun install() {
        val ready = mutableState.value as? AppUpdateState.ReadyToInstall ?: return
        val release = ready.release
        start(AppUpdateState.Installing(release), { it == ready }) { generation ->
            val file = downloads.fileFor(release)
            // Re-checked here and not only at the offer: the setting is a switch a reader
            // can turn back off while the download is running.
            val permitted = installer.canInstallPackages()
            currentCoroutineContext().ensureActive()
            if (!permitted) {
                publish(generation, AppUpdateState.Blocked(release, UpdateBlocker.INSTALL_NOT_PERMITTED))
                return@start
            }
            when (val outcome = installer.install(file) { confirmation ->
                synchronized(workLock) {
                    if (generation == workGeneration) mutableConfirmations.tryEmit(confirmation)
                }
            }) {
                is InstallOutcome.Succeeded -> {
                    // Rarely reached: the package manager stops this process as it
                    // replaces it, so the usual end of a successful update is no state at
                    // all.
                    publish(generation, AppUpdateState.UpToDate(release.version.raw))
                }
                is InstallOutcome.Cancelled ->
                    publish(generation, AppUpdateState.ReadyToInstall(release))
                is InstallOutcome.Failed -> {
                    diagnostics.error(TAG, "the installer refused the update", outcome.detail)
                    publish(generation, AppUpdateState.Failed(outcome.message, outcome.detail))
                }
            }
        }
    }

    /**
     * Stops whatever is running and goes back to the last resting point.
     *
     * A cancelled download leaves no `.tmp` behind — the streaming write deletes it on
     * the way out of any failure, cancellation included.
     */
    fun cancel() {
        synchronized(workLock) {
            workGeneration++
            work?.cancel()
            work = null
            mutableState.value = when (val current = mutableState.value) {
                is AppUpdateState.Downloading -> AppUpdateState.Available(
                    release = current.release,
                    installedVersion = context.installedVersionLabel(),
                    // Re-read rather than defaulted: cancelling back to the offer should not
                    // quietly tell someone installs are allowed when they are not.
                    installBlockedUpFront = !installer.canInstallPackages(),
                )
                is AppUpdateState.Installing -> AppUpdateState.ReadyToInstall(current.release)
                else -> AppUpdateState.Idle
            }
        }
    }

    /**
     * Closing the dialog. Deliberately does **not** cancel a download: the state is
     * process-wide, so reopening the menu drops the reader back into "Downloading 45%"
     * rather than starting again. Cancelling is its own button.
     */
    fun dismiss() {
        if (!mutableState.value.isBusy) mutableState.value = AppUpdateState.Idle
    }

    private fun inspect(release: AppRelease, path: String): UpdateBlocker? {
        val installed = context.installedIdentity() ?: return null
        val archive = context.archiveIdentity(File(path))
        if (archive == null) {
            diagnostics.warn(TAG, "the downloaded update could not be read as a package")
            return null
        }
        if (archive.packageName != installed.packageName) {
            diagnostics.warn(TAG, "downloaded package is ${archive.packageName}")
            return UpdateBlocker.SIGNATURE_DIFFERS
        }
        // The feed carries no version code, so this is the first and last place a re-cut
        // tag or a republished asset can be caught.
        if (archive.versionCode <= installed.versionCode) return UpdateBlocker.NOT_NEWER
        return when (signingVerdict(installed.signerDigests, archive.signerDigests)) {
            SigningVerdict.INCOMPATIBLE -> UpdateBlocker.SIGNATURE_DIFFERS
            // Not a refusal. The package manager is the real gate, and blocking on this
            // code's own failed read would make the feature unusable for no gain.
            SigningVerdict.UNKNOWN -> {
                diagnostics.warn(TAG, "could not compare signing keys for ${release.tag}")
                null
            }
            SigningVerdict.COMPATIBLE -> null
        }
    }

    /**
     * Runs one piece of work at a time, turning anything thrown into a shown sentence and
     * a recorded reason.
     *
     * The guard is the same one a transfer uses: without it, tapping the menu in the
     * library and again in the editor starts two downloads of the same 36 MiB.
     */
    private fun start(
        initial: AppUpdateState,
        allowed: (AppUpdateState) -> Boolean,
        block: suspend (Long) -> Unit,
    ) {
        synchronized(workLock) {
            if (!allowed(mutableState.value)) return
            val generation = ++workGeneration
            // Reserve the phase before Dispatchers.IO can schedule the worker. The dialog
            // and a second tap now see the same in-flight attempt immediately.
            mutableState.value = initial
            work = scope.launch {
                try {
                    block(generation)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    val detail = (error as? WatchFaceException)?.technicalDetail ?: error.message
                    diagnostics.error(TAG, "update failed: ${error.message}", detail, error)
                    publish(generation, AppUpdateState.Failed(
                        message = (error as? WatchFaceException)?.userMessage
                            ?: "The update could not be checked. Try again.",
                        detail = detail,
                    ))
                }
            }
        }
    }

    private fun publish(generation: Long, next: AppUpdateState) {
        synchronized(workLock) {
            if (generation == workGeneration) mutableState.value = next
        }
    }

    private companion object {
        const val TAG = "AppUpdater"
    }
}
