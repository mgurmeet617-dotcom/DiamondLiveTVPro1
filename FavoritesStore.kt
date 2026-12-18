package com.diamond.livetv

import android.content.Context

class FavoritesStore(context: Context) {
    private val prefs = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)

    fun contains(url: String): Boolean =
        prefs.getStringSet(KEY, emptySet())?.contains(url) == true

    fun toggle(url: String): Boolean {
        val set = prefs.getStringSet(KEY, emptySet())?.toMutableSet() ?: mutableSetOf()
        val added = if (!set.add(url)) {
            set.remove(url)
            false
        } else {
            true
        }
        prefs.edit().putStringSet(KEY, set).apply()
        return added
    }

    fun all(): Set<String> = prefs.getStringSet(KEY, emptySet())?.toSet() ?: emptySet()

    companion object {
        private const val KEY = "urls"
    }
}
