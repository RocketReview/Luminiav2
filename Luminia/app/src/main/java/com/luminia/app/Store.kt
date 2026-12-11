package com.luminia.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A playlist. Right now playlists only hold a name + cover (no songs are ever downloaded). */
data class Playlist(
    val id: String,
    val name: String,
    val coverUrl: String?,
    val sourceLink: String?
)

/** Tiny local storage for playlists and look-and-feel settings. */
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("luminia", Context.MODE_PRIVATE)

    fun loadPlaylists(): List<Playlist> {
        val arr = JSONArray(sp.getString("playlists", "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Playlist(
                o.getString("id"),
                o.getString("name"),
                o.optString("cover").ifEmpty { null },
                o.optString("source").ifEmpty { null }
            )
        }
    }

    fun savePlaylists(list: List<Playlist>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id); put("name", it.name)
                put("cover", it.coverUrl ?: ""); put("source", it.sourceLink ?: "")
            })
        }
        sp.edit().putString("playlists", arr.toString()).apply()
    }

    var bgUri: String?
        get() = sp.getString("bgUri", null)
        set(v) { sp.edit().putString("bgUri", v).apply() }

    var bgType: String
        get() = sp.getString("bgType", "none") ?: "none"
        set(v) { sp.edit().putString("bgType", v).apply() }

    var dim: Float
        get() = sp.getFloat("dim", 0.35f)
        set(v) { sp.edit().putFloat("dim", v).apply() }

    var accent: Int
        get() = sp.getInt("accent", 0)
        set(v) { sp.edit().putInt("accent", v).apply() }
}
