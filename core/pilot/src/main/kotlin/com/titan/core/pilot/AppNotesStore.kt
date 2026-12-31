package com.titan.core.pilot

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Per-app instructions adapted from Freefall's `app_notes.py` (MIT).
 * Sent to the AI ONLY when that specific app is in the foreground.
 * Never disables safety confirmations. Capped at 10 apps, 5 notes per app.
 */
class AppNotesStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "titan_app_notes.json")

    @Synchronized
    fun getAll(): Map<String, List<String>> {
        if (!file.exists()) return emptyMap()
        return runCatching {
            val root = JSONObject(file.readText())
            val out = linkedMapOf<String, List<String>>()
            root.keys().forEach { app ->
                val arr = root.optJSONArray(app) ?: return@forEach
                val list = (0 until arr.length()).mapNotNull { i ->
                    arr.optString(i).trim().takeIf { it.isNotEmpty() }
                }.take(MAX_NOTES_PER_APP)
                if (list.isNotEmpty()) out[app] = list
            }
            out
        }.getOrDefault(emptyMap())
    }

    @Synchronized
    fun getNotesFor(appPackageOrLabel: String): List<String> {
        val all = getAll()
        val key = all.keys.firstOrNull { it.equals(appPackageOrLabel, ignoreCase = true) }
            ?: all.keys.firstOrNull { appPackageOrLabel.contains(it, ignoreCase = true) }
            ?: return emptyList()
        return all[key].orEmpty()
    }

    @Synchronized
    fun addNote(appName: String, note: String): Result<Unit> {
        val cleanApp = appName.trim()
        val cleanNote = note.trim().take(240)
        if (cleanApp.isEmpty() || cleanNote.isEmpty()) return Result.failure(IllegalArgumentException("App and note cannot be empty."))
        val current = getAll().toMutableMap()
        val existing = current.entries.firstOrNull { it.key.equals(cleanApp, ignoreCase = true) }?.key ?: cleanApp
        if (existing !in current && current.size >= MAX_APPS) {
            return Result.failure(IllegalStateException("Maximum $MAX_APPS apps reached. Remove one first."))
        }
        val list = current[existing].orEmpty().toMutableList()
        if (list.size >= MAX_NOTES_PER_APP) {
            return Result.failure(IllegalStateException("Maximum $MAX_NOTES_PER_APP notes for $existing."))
        }
        list.add(cleanNote)
        current[existing] = list
        save(current)
        return Result.success(Unit)
    }

    @Synchronized
    fun removeNote(appName: String, index: Int) {
        val current = getAll().toMutableMap()
        val key = current.keys.firstOrNull { it.equals(appName, ignoreCase = true) } ?: return
        val list = current[key].orEmpty().toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            if (list.isEmpty()) current.remove(key) else current[key] = list
            save(current)
        }
    }

    @Synchronized
    fun clearAll() {
        runCatching { file.delete() }
    }

    private fun save(map: Map<String, List<String>>) {
        val root = JSONObject()
        map.forEach { (app, notes) ->
            val arr = JSONArray()
            notes.forEach { arr.put(it) }
            root.put(app, arr)
        }
        file.writeText(root.toString(2))
    }

    companion object {
        const val MAX_APPS = 10
        const val MAX_NOTES_PER_APP = 5
    }
}
