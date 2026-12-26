package tir.am.scripts

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Target constant meaning "inject into whatever app is in the foreground"
 * instead of one fixed package.
 */
const val TARGET_ALL_GAMES = "ALL"

data class ScriptCategory(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
)

data class ScriptEntry(
    val id: String,
    val name: String,
    val category: String? = null,
    val target: String = TARGET_ALL_GAMES,
    val enabled: Boolean = true,
    val fileName: String = "",
) {
    val targetAll: Boolean get() = target == TARGET_ALL_GAMES
}

/**
 * On-device store for Frida scripts and their categories. The .js payloads
 * live under filesDir/scripts/<id>.js, the metadata in filesDir/scripts.json.
 */
object Scripts {

    val categories = mutableStateListOf<ScriptCategory>()
    val entries = mutableStateListOf<ScriptEntry>()

    var loaded = mutableStateOf(false)
        private set

    private fun storeFile(context: Context): File = File(context.filesDir, "scripts.json")

    fun dir(context: Context): File = File(context.filesDir, "scripts").apply { mkdirs() }

    fun scriptFile(context: Context, entry: ScriptEntry): File =
        File(dir(context), entry.fileName)

    fun load(context: Context) {
        val f = storeFile(context)
        synchronized(this) {
            categories.clear()
            entries.clear()
            if (f.isFile) {
                runCatching {
                    val root = JSONObject(f.readText())
                    val cats = root.optJSONArray("categories") ?: JSONArray()
                    for (i in 0 until cats.length()) {
                        val c = cats.getJSONObject(i)
                        categories.add(
                            ScriptCategory(
                                id = c.optString("id"),
                                name = c.optString("name"),
                                enabled = c.optBoolean("enabled", true),
                            ),
                        )
                    }
                    val scripts = root.optJSONArray("scripts") ?: JSONArray()
                    for (i in 0 until scripts.length()) {
                        val s = scripts.getJSONObject(i)
                        val entry = ScriptEntry(
                            id = s.optString("id"),
                            name = s.optString("name"),
                            category = if (s.isNull("category")) null else s.optString("category"),
                            target = s.optString("target", TARGET_ALL_GAMES),
                            enabled = s.optBoolean("enabled", true),
                            fileName = s.optString("fileName"),
                        )
                        if (entry.id.isNotEmpty()) entries.add(entry)
                    }
                }
            }
            loaded.value = true
        }
    }

    fun save(context: Context) {
        synchronized(this) {
            val root = JSONObject()
            val cats = JSONArray()
            for (c in categories) {
                cats.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("name", c.name)
                        .put("enabled", c.enabled),
                )
            }
            val scripts = JSONArray()
            for (s in entries) {
                val o = JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("target", s.target)
                    .put("enabled", s.enabled)
                    .put("fileName", s.fileName)
                if (s.category != null) o.put("category", s.category)
                scripts.put(o)
            }
            root.put("categories", cats)
            root.put("scripts", scripts)
            runCatching {
                storeFile(context).writeText(root.toString(2))
            }
        }
    }

    /** Scripts that should actually be running right now. */
    fun effective(): List<ScriptEntry> = entries.filter { e ->
        e.enabled && (e.category == null || categoryEnabled(e.category))
    }

    fun categoryById(id: String?): ScriptCategory? =
        categories.firstOrNull { it.id == id }

    fun categoryEnabled(id: String?): Boolean =
        id == null || (categoryById(id)?.enabled ?: true)

    fun categoryName(id: String?): String =
        categoryById(id)?.name ?: "Uncategorized"

    fun byId(id: String): ScriptEntry? = entries.firstOrNull { it.id == id }

    fun import(
        context: Context,
        displayName: String,
        bytes: ByteArray,
        target: String = TARGET_ALL_GAMES,
        category: String? = null,
    ): ScriptEntry {
        val id = UUID.randomUUID().toString().take(8)
        val entry = ScriptEntry(
            id = id,
            name = displayName.ifBlank { "script-$id" },
            category = category,
            target = target,
            fileName = "$id.js",
        )
        scriptFile(context, entry).writeBytes(bytes)
        synchronized(this) {
            entries.add(entry)
        }
        save(context)
        return entry
    }

    fun update(context: Context, entry: ScriptEntry) {
        synchronized(this) {
            val i = entries.indexOfFirst { it.id == entry.id }
            if (i >= 0) entries[i] = entry else entries.add(entry)
        }
        save(context)
    }

    fun delete(context: Context, entry: ScriptEntry) {
        runCatching { scriptFile(context, entry).delete() }
        synchronized(this) {
            entries.removeAll { it.id == entry.id }
        }
        save(context)
    }

    fun setScriptEnabled(context: Context, id: String, on: Boolean) {
        val e = byId(id) ?: return
        update(context, e.copy(enabled = on))
    }

    fun addCategory(context: Context, name: String): ScriptCategory {
        val cat = ScriptCategory(id = UUID.randomUUID().toString().take(8), name = name)
        synchronized(this) {
            categories.add(cat)
        }
        save(context)
        return cat
    }

    fun renameCategory(context: Context, id: String, name: String) {
        synchronized(this) {
            val i = categories.indexOfFirst { it.id == id }
            if (i >= 0) categories[i] = categories[i].copy(name = name)
        }
        save(context)
    }

    fun deleteCategory(context: Context, id: String) {
        synchronized(this) {
            categories.removeAll { it.id == id }
            // its scripts fall back to uncategorized rather than disappearing
            for (i in entries.indices) {
                if (entries[i].category == id) entries[i] = entries[i].copy(category = null)
            }
        }
        save(context)
    }

    fun setCategoryEnabled(context: Context, id: String, on: Boolean) {
        synchronized(this) {
            val i = categories.indexOfFirst { it.id == id }
            if (i >= 0) categories[i] = categories[i].copy(enabled = on)
        }
        save(context)
    }
}
