package dev.omakey.app.keyboard.testing

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences

/**
 * The only thing every `*Preferences` class takes a [Context] for is
 * `applicationContext.getSharedPreferences(name, MODE_PRIVATE)` (through `PreferenceStore`). This
 * answers exactly that, with in-memory files, so they can be built in a plain JVM test. Anything
 * else asked of it returns the stub default (app's `isReturnDefaultValues`), which is why a class
 * that starts needing more from its Context should get its own fake, not more of this one.
 */
class TestContext : ContextWrapper(null) {
    private val files = HashMap<String, InMemorySharedPreferences>()

    override fun getApplicationContext(): Context = this

    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
        files.getOrPut(name.orEmpty()) { InMemorySharedPreferences() }
}

/** `SharedPreferences` over a map. Listeners are told synchronously on apply/commit, as Android
 * does for writes on the main thread. Listeners are held strongly (Android holds them weakly). */
class InMemorySharedPreferences : SharedPreferences {
    private val values = LinkedHashMap<String, Any?>()
    private val listeners = LinkedHashSet<SharedPreferences.OnSharedPreferenceChangeListener>()

    override fun getAll(): MutableMap<String, *> = LinkedHashMap(values)
    override fun getString(key: String?, defValue: String?): String? = values[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (values[key] as? Set<String>)?.toMutableSet() ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = values[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = values[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = values[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = values.containsKey(key)

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        listeners += listener
    }

    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        listeners -= listener
    }

    private inner class Editor : SharedPreferences.Editor {
        private val puts = LinkedHashMap<String, Any?>()
        private val removes = LinkedHashSet<String>()
        private var clear = false

        override fun putString(key: String, value: String?) = apply { puts[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?) = apply { puts[key] = values?.toSet() }
        override fun putInt(key: String, value: Int) = apply { puts[key] = value }
        override fun putLong(key: String, value: Long) = apply { puts[key] = value }
        override fun putFloat(key: String, value: Float) = apply { puts[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { puts[key] = value }
        override fun remove(key: String) = apply { removes += key }
        override fun clear() = apply { clear = true }

        override fun commit(): Boolean {
            val changed = LinkedHashSet<String>()
            if (clear) { changed += values.keys; values.clear() }
            for (key in removes) if (values.remove(key) != null || key in changed) changed += key
            for ((key, value) in puts) {
                if (value == null) values.remove(key) else values[key] = value
                changed += key
            }
            for (key in changed) for (listener in listeners.toList()) listener.onSharedPreferenceChanged(this@InMemorySharedPreferences, key)
            return true
        }

        override fun apply() { commit() }
    }
}
