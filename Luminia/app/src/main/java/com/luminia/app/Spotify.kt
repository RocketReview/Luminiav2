package com.luminia.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Reads PUBLIC info (name + cover) about a Spotify playlist link using Spotify's open oEmbed
 * endpoint. No login or API key needed. Nothing is downloaded: it only reads the title.
 */
object Spotify {
    private val linkRegex =
        Regex("""https?://open\.spotify\.com/(intl-[a-z]+/)?playlist/[A-Za-z0-9]+""")

    fun isPlaylistLink(text: String) = linkRegex.containsMatchIn(text)

    /** Returns Pair(playlistName, coverImageUrl?) */
    suspend fun fetchInfo(text: String): Result<Pair<String, String?>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = linkRegex.find(text)!!.value
            val api = "https://open.spotify.com/oembed?url=" + URLEncoder.encode(clean, "UTF-8")
            val conn = URL(api).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            json.getString("title") to json.optString("thumbnail_url").ifEmpty { null }
        }
    }
}
