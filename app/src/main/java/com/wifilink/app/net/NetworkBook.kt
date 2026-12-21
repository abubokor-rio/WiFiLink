package com.wifilink.app.net

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A private, password-free notebook of networks added through this app. */
class NetworkBook(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("wifi_link_notebook", Context.MODE_PRIVATE)

    fun all(): List<SavedNetwork> = ensureLoaded().toList()

    fun remember(spec: NetworkSpec) {
        val items = ensureLoaded()
        items.removeAll { it.name == spec.name && it.protection == spec.protection }
        items.add(SavedNetwork(spec.name, spec.protection, spec.concealed, System.currentTimeMillis()))
        persist(items)
    }

    fun forget(entry: SavedNetwork) = forget(entry.name, entry.protection)

    fun forget(name: String, protection: Protection) {
        val items = ensureLoaded()
        if (items.removeAll { it.name == name && it.protection == protection }) {
            persist(items)
        }
    }

    fun wipe() {
        cache = mutableListOf()
        prefs.edit().remove(KEY).apply()
    }

    private fun ensureLoaded(): MutableList<SavedNetwork> {
        cache?.let { return it }
        val stored = prefs.getString(KEY, null) ?: run {
            val empty = mutableListOf<SavedNetwork>()
            cache = empty
            return empty
        }
        val array = try {
            JSONArray(stored)
        } catch (_: Exception) {
            val empty = mutableListOf<SavedNetwork>()
            cache = empty
            return empty
        }
        val result = ArrayList<SavedNetwork>(array.length())
        for (i in 0 until array.length()) {
            try {
                val o = array.getJSONObject(i)
                result.add(
                    SavedNetwork(
                        name = o.getString("n"),
                        protection = Protection.valueOf(o.getString("p")),
                        concealed = o.optBoolean("c", false),
                        addedAt = o.optLong("a", 0L)
                    )
                )
            } catch (_: Exception) {
                // One bad row should not hide the rest.
            }
        }
        cache = result
        return result
    }

    private fun persist(items: MutableList<SavedNetwork>) {
        cache = items
        val array = JSONArray()
        for (item in items) {
            array.put(
                JSONObject()
                    .put("n", item.name)
                    .put("p", item.protection.name)
                    .put("c", item.concealed)
                    .put("a", item.addedAt)
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "entries_v1"

        /**
         * Shared by every NetworkBook instance in the process.
         *
         * MainActivity and ManualActivity each create their own instance; a
         * per-instance cache meant the write in ManualActivity was invisible to
         * the list on the home screen. One shared cache keeps both in sync.
         */
        private var cache: MutableList<SavedNetwork>? = null
    }
}
