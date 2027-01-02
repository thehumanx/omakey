package dev.omakey.app.languages

import android.content.Context
import android.util.Log
import dev.omakey.app.BuildConfig
import dev.omakey.core.locale.KeyboardLocale
import dev.omakey.core.locale.LocalePreferences
import dev.omakey.core.locale.LocaleRegistry
import dev.omakey.core.pack.PackDownloader
import dev.omakey.core.pack.PackIndex
import dev.omakey.core.pack.PackIndexEntry
import dev.omakey.core.pack.PackInstaller
import dev.omakey.core.pack.PackManifest
import dev.omakey.core.pack.PackLoader
import dev.omakey.core.pack.PackUpdates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * The app's one [LocaleRegistry], plus installing and removing language packs (AGENTS.md §66
 * Phase 7).
 *
 * Process-wide rather than per component: Settings and the IME service run in the same process, so
 * a pack installed from Settings is registered in the registry the open keyboard is already
 * observing, and appears there without a restart.
 *
 * Installed packs are loaded once, on first use. A pack that no longer loads (a format this build
 * doesn't read, corrupted storage) is skipped and logged rather than allowed to break the keyboard.
 */
class LanguagePacks private constructor(context: Context) {

    private val root = File(context.filesDir, "languages")
    private val installer = PackInstaller(root, BuildConfig.VERSION_CODE)
    private val downloader = PackDownloader()
    private val cache = File(context.cacheDir, "language-downloads")

    val registry = LocaleRegistry()

    /** The pack index this app was built with, and the one fetched since, if any ([PackUpdates]). */
    private val published = runCatching { context.assets.open(PackUpdates.ASSET).use { it.readBytes().decodeToString() } }
        .map(PackUpdates::parse).getOrDefault(emptyList())
    @Volatile private var fetched: List<PackIndexEntry> = emptyList()

    private val _updates = MutableStateFlow<List<PackIndexEntry>>(emptyList())

    /** Installed packs with a newer version, whether the language is on or off. */
    val updates: StateFlow<List<PackIndexEntry>> = _updates

    private fun refreshUpdates() {
        _updates.value = PackUpdates.waiting(published + fetched, installedVersions(), BuildConfig.VERSION_CODE)
    }

    init {
        installer.cleanUp()
        val failures = mutableMapOf<String, String>()
        for (locale in installer.installed(failures)) {
            try {
                registry.register(locale)
            } catch (e: IllegalArgumentException) {
                failures[locale.id] = e.message ?: "invalid"
            }
        }
        failures.forEach { (id, reason) -> Log.w(TAG, "Skipping language pack $id: $reason") }
        refreshUpdates()
    }

    /** The signed index of downloadable packs. Network; call off the main thread. */
    fun fetchIndex(): PackIndex = downloader.fetchIndex().also {
        fetched = it.packs
        refreshUpdates()
    }

    /** Installs the newest version of [known]'s pack: the list is fetched first, since [known] may
     * be from when this app was built. Only on the user's tap. Network; call off the main thread. */
    fun update(known: PackIndexEntry, preferences: LocalePreferences, onProgress: (Float) -> Unit): KeyboardLocale {
        fetchIndex()
        return downloadAndInstall(updates.value.firstOrNull { it.id == known.id } ?: known, preferences, onProgress)
    }

    fun installedVersions(): Map<String, String> = installer.installedVersions()

    /** Manifest of an installed pack — its licence and sources, for Settings. */
    fun manifestOf(id: String): PackManifest? =
        runCatching { PackLoader.readManifest(File(root, id)) }.getOrNull()

    /** Downloads, verifies and installs [entry], then registers and enables its language.
     * Network and disk; call off the main thread. */
    fun downloadAndInstall(entry: PackIndexEntry, preferences: LocalePreferences, onProgress: (Float) -> Unit): KeyboardLocale {
        val zip = File(cache, entry.file)
        try {
            downloader.download(entry, zip, onProgress)
            return installAndEnable(zip, entry.sha256, preferences)
        } finally {
            zip.delete()
        }
    }

    /** Installs a pack the user picked from storage. There is no signed checksum to hold it to, so
     * it gets every structural check but not the integrity one — which is why Settings asks first. */
    fun installFromFile(zip: File, preferences: LocalePreferences): KeyboardLocale = installAndEnable(zip, null, preferences)

    fun uninstall(id: String, preferences: LocalePreferences) {
        preferences.setEnabled(preferences.settings.value.enabledIds - id)
        registry.unregister(id)
        installer.uninstall(id)
        refreshUpdates()
    }

    private fun installAndEnable(zip: File, sha256: String?, preferences: LocalePreferences): KeyboardLocale {
        val before = installedVersions().keys
        val locale = installer.install(zip, sha256)
        registry.register(locale)
        refreshUpdates()
        // Downloading a language is a clear enough statement of intent to switch it on. Updating
        // one that is switched off is not.
        val enabled = preferences.settings.value.enabledIds
        if (locale.id !in enabled && locale.id !in before) preferences.setEnabled(enabled + locale.id)
        return locale
    }

    companion object {
        private const val TAG = "LanguagePacks"

        @Volatile private var instance: LanguagePacks? = null

        fun get(context: Context): LanguagePacks =
            instance ?: synchronized(this) { instance ?: LanguagePacks(context.applicationContext).also { instance = it } }
    }
}
