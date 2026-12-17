package com.dame.pokedex

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

data class Pokemon(val id: Int, val name: String) {
    val image = "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/$id.png"
}

/** Caché en disco: vigencia de 24 h, actualización forzada y respaldo sin conexión. */
class Repo(private val dir: File) {
    var offline = false

    private fun get(path: String, force: Boolean): JSONObject {
        val file = File(dir, path.replace("/", "_").replace("?", "_") + ".json")
        val fresh = System.currentTimeMillis() - file.lastModified() < 86_400_000
        if (file.exists() && fresh && !force) return JSONObject(file.readText())
        return try {
            val c = URL("https://pokeapi.co/api/v2/$path").openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            val text = c.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(text)
            file.writeText(text)
            offline = false
            json
        } catch (e: Exception) {
            if (!file.exists()) throw e
            offline = true
            JSONObject(file.readText())
        }
    }

    private fun names(path: String, key: String, force: Boolean, inner: String? = null): List<Pair<String, String>> {
        val a = get(path, force).getJSONArray(key)
        return (0 until a.length()).map {
            var o = a.getJSONObject(it)
            if (inner != null) o = o.getJSONObject(inner)
            o.getString("name") to o.getString("url")
        }
    }

    private fun pokemon(p: Pair<String, String>) = Pokemon(p.second.trimEnd('/').substringAfterLast('/').toInt(), p.first)

    fun all(force: Boolean) = names("pokemon?limit=1025", "results", force).map(::pokemon)
    fun types(force: Boolean) = names("type", "results", force).map { it.first }
        .filter { it != "unknown" && it != "stellar" }
    fun idsOfType(type: String) = names("type/$type", "pokemon", false, "pokemon").map { pokemon(it).id }.toSet()

    fun detail(id: Int): String {
        val j = get("pokemon/$id", false)
        val t = j.getJSONArray("types")
        val types = (0 until t.length()).joinToString { t.getJSONObject(it).getJSONObject("type").getString("name") }
        return "Tipo: $types\nAltura: ${j.getInt("height") / 10.0} m\nPeso: ${j.getInt("weight") / 10.0} kg"
    }
}
