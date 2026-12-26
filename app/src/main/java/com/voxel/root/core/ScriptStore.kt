package com.voxel.root.core

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

const val ALL_GAMES = "ALL"

data class FridaScript(
    val id: String,
    val name: String,
    val target: String = ALL_GAMES,
    val enabled: Boolean = true,
    val fileName: String = "",
) {
    val allGames: Boolean get() = target == ALL_GAMES
}

/** On-device store for Frida scripts. Payloads live under filesDir/frida/. */
object ScriptStore {
    val scripts = mutableStateListOf<FridaScript>()

    private fun indexFile(context: Context): File = File(context.filesDir, "frida_scripts.json")

    fun dir(context: Context): File = File(context.filesDir, "frida").apply { mkdirs() }

    fun payload(context: Context, script: FridaScript): File = File(dir(context), script.fileName)

    fun load(context: Context) {
        val file = indexFile(context)
        synchronized(this) {
            scripts.clear()
            if (!file.isFile) return
            runCatching {
                val root = JSONObject(file.readText())
                val list = root.optJSONArray("scripts") ?: JSONArray()
                for (i in 0 until list.length()) {
                    val item = list.getJSONObject(i)
                    val script = FridaScript(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        target = item.optString("target", ALL_GAMES),
                        enabled = item.optBoolean("enabled", true),
                        fileName = item.optString("fileName"),
                    )
                    if (script.id.isNotEmpty() && script.fileName.isNotEmpty()) scripts.add(script)
                }
            }
        }
    }

    fun save(context: Context) {
        synchronized(this) {
            val list = JSONArray()
            for (s in scripts) {
                list.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("name", s.name)
                        .put("target", s.target)
                        .put("enabled", s.enabled)
                        .put("fileName", s.fileName),
                )
            }
            val root = JSONObject().put("scripts", list)
            runCatching { indexFile(context).writeText(root.toString(2)) }
        }
    }

    fun import(
        context: Context,
        name: String,
        bytes: ByteArray,
        target: String = ALL_GAMES,
    ): FridaScript {
        val id = UUID.randomUUID().toString().take(8)
        val script = FridaScript(
            id = id,
            name = name.ifBlank { "script-$id" },
            target = target,
            fileName = "$id.js",
        )
        payload(context, script).writeBytes(bytes)
        synchronized(this) { scripts.add(script) }
        save(context)
        return script
    }

    fun update(context: Context, script: FridaScript) {
        synchronized(this) {
            val index = scripts.indexOfFirst { it.id == script.id }
            if (index >= 0) scripts[index] = script else scripts.add(script)
        }
        save(context)
    }

    fun remove(context: Context, script: FridaScript) {
        runCatching { payload(context, script).delete() }
        synchronized(this) { scripts.removeAll { it.id == script.id } }
        save(context)
    }

    fun setEnabled(context: Context, id: String, on: Boolean) {
        val script = scripts.firstOrNull { it.id == id } ?: return
        update(context, script.copy(enabled = on))
    }

    fun armed(): List<FridaScript> = scripts.filter { it.enabled }
}

// Made by dup3r
