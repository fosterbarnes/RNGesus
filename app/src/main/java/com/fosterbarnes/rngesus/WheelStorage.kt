package com.fosterbarnes.rngesus

import android.content.Context

/** Prefs for spin-the-wheel entries and options. */
object WheelStorage {
    private const val PREFS = "spin_wheel"

    private const val KEY_ENTRIES = "entries"
    private const val KEY_REMOVED = "removed_indices"
    private const val KEY_AUTO_REMOVE = "auto_remove"

    /** Unit separator — never typed by users, safe to join entry strings with. */
    private const val SEP = '\u001F'

    const val MIN_ENTRIES = 2
    const val MAX_ENTRIES = 30
    const val MAX_LABEL_LEN = 40

    data class State(
        val entries: List<String> = emptyList(),
        val removedIndices: Set<Int> = emptySet(),
        val autoRemove: Boolean = false
    ) {
        val activeEntries: List<String>
            get() = entries.filterIndexed { i, _ -> i !in removedIndices }
    }

    fun clampLabel(text: String): String = text.take(MAX_LABEL_LEN)

    fun load(context: Context): State {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ENTRIES, null)
        val entries = raw?.split(SEP)
            ?.map { clampLabel(it) }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        val removed = prefs.getString(KEY_REMOVED, "")
            ?.split(',')
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in entries.indices }
            ?.toSet() ?: emptySet()
        return State(
            entries = entries,
            removedIndices = removed,
            autoRemove = prefs.getBoolean(KEY_AUTO_REMOVE, false)
        )
    }

    fun save(context: Context, state: State) {
        val clamped = state.entries.map { clampLabel(it) }.filter { it.isNotBlank() }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, clamped.joinToString(SEP.toString()))
            .putString(KEY_REMOVED, state.removedIndices.joinToString(","))
            .putBoolean(KEY_AUTO_REMOVE, state.autoRemove)
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }
}
