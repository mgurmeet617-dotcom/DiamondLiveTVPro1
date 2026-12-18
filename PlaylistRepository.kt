package com.diamond.livetv

import android.content.Context
import kotlinx.coroutines.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class PlaylistRepository(private val context: Context) {

    data class Source(
        val name: String,
        val url: String,
        val group: String = "General",
        val keywords: List<String>? = null,
        val isDefault: Boolean = false
    )

    private val base = "https://iptv-org.github.io/iptv"

    private val countryList = listOf(
        "India" to "in",
        "United States" to "us",
        "United Kingdom" to "gb",
        "Canada" to "ca",
        "Australia" to "au",
        "United Arab Emirates" to "ae",
        "Saudi Arabia" to "sa",
        "Qatar" to "qa",
        "Kuwait" to "kw",
        "Pakistan" to "pk",
        "Bangladesh" to "bd",
        "Nepal" to "np",
        "Sri Lanka" to "lk",
        "Indonesia" to "id",
        "Malaysia" to "my",
        "Philippines" to "ph",
        "Singapore" to "sg",
        "Thailand" to "th",
        "Vietnam" to "vn",
        "Japan" to "jp",
        "South Korea" to "kr",
        "China" to "cn",
        "Germany" to "de",
        "France" to "fr",
        "Italy" to "it",
        "Spain" to "es",
        "Netherlands" to "nl",
        "Sweden" to "se",
        "Norway" to "no",
        "Denmark" to "dk",
        "Finland" to "fi",
        "Poland" to "pl",
        "Portugal" to "pt",
        "Greece" to "gr",
        "Turkey" to "tr",
        "Russia" to "ru",
        "Ukraine" to "ua",
        "Brazil" to "br",
        "Mexico" to "mx",
        "Argentina" to "ar",
        "South Africa" to "za",
        "Nigeria" to "ng",
        "Kenya" to "ke",
        "Egypt" to "eg",
        "Iran" to "ir",
        "Iraq" to "iq",
        "Israel" to "il",
        "New Zealand" to "nz",
        "Ireland" to "ie",
        "Switzerland" to "ch"
    )

    val sources: List<Source> = buildList {
        add(Source("India", "$base/countries/in.m3u", "Countries", null, true))
        add(Source("Hindi", "$base/languages/hin.m3u", "Languages", null, true))
        add(Source(
            "Hindi Movies", "$base/countries/in.m3u", "Movies",
            listOf("movie", "movies", "cinema", "bollywood", "hindi", "gold", "max", "b4u",
                "shemaroo", "dangal", "manoranjan", "filmy", "ishara", "goldmines", "picture", "entertainment"),
            true
        ))
        add(Source(
            "Hollywood Movies", "$base/categories/movies.m3u", "Movies",
            listOf("movie", "movies", "cinema", "film", "hollywood", "mgm", "starz", "hbo",
                "cinemax", "amc", "tcm", "paramount", "showtime", "universal", "warner", "fox", "cine"),
            true
        ))
        add(Source("News", "$base/categories/news.m3u", "Categories", null, true))
        add(Source("Music", "$base/categories/music.m3u", "Categories", null, true))
        add(Source("Sports", "$base/categories/sports.m3u", "Categories", null, true))
        add(Source("Movies", "$base/categories/movies.m3u", "Categories", null, true))
        add(Source("Radio", "$base/categories/radio.m3u", "Categories", null, true))
        add(Source("Worldwide", "$base/index.m3u", "Global", null, false))
        countryList.forEach { (name, code) ->
            if (name != "India") add(Source(name, "$base/countries/$code.m3u", "Countries", null, false))
        }
    }

    val defaults: List<Source> = sources.filter { it.isDefault }
    val countrySources: List<Source> = sources.filter { it.group == "Countries" }

    fun find(name: String): Source? = sources.firstOrNull { it.name == name }

    private fun cacheFile(url: String): File {
        val safe = url.replace(Regex("[^A-Za-z0-9]"), "_").takeLast(80)
        return File(context.filesDir, "pl_$safe.m3u")
    }

    private fun parseFor(source: Source, text: String): List<Channel> {
        var list = M3uParser.parse(text)
        val kw = source.keywords
        if (kw != null) {
            list = list.filter { c ->
                val hay = (c.name + " " + c.group).lowercase()
                kw.any { hay.contains(it) }
            }
        }
        return list.map { it.copy(source = source.name) }
    }

    fun readCache(source: Source): List<Channel> {
        return try {
            val f = cacheFile(source.url)
            if (f.exists()) parseFor(source, f.readText()) else emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun readDefaultsCache(): List<Channel> =
        defaults.flatMap { readCache(it) }.distinctBy { it.url }

    private fun fetchText(url: String): String? = try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 12000
        conn.readTimeout = 20000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "DiamondLiveTVPro/1.2")
        conn.inputStream.bufferedReader().use { it.readText() }
    } catch (_: Exception) {
        null
    }

    suspend fun loadSource(
        source: Source,
        preferNetwork: Boolean = true,
        onSource: (String, Int) -> Unit = { _, _ -> }
    ): List<Channel> = withContext(Dispatchers.IO) {
        val cachedText = try {
            val f = cacheFile(source.url)
            if (f.exists()) f.readText() else null
        } catch (_: Exception) {
            null
        }
        var text = cachedText
        if (preferNetwork) {
            val net = fetchText(source.url)
            if (net != null && net.contains("#EXTINF", ignoreCase = true)) {
                text = net
                try {
                    cacheFile(source.url).writeText(net)
                } catch (_: Exception) {
                }
            }
        }
        val list = if (text != null) parseFor(source, text) else emptyList()
        withContext(Dispatchers.Main) { onSource(source.name, list.size) }
        list
    }

    suspend fun refreshDefaults(
        onSource: (String, Int) -> Unit = { _, _ -> }
    ): List<Channel> = supervisorScope {
        val defs = defaults
        val urls = defs.map { it.url }.distinct()
        val fetched: Map<String, String?> = urls.map { url ->
            async(Dispatchers.IO) { url to fetchText(url) }
        }.awaitAll().toMap()
        fetched.forEach { (url, text) ->
            if (text != null && text.contains("#EXTINF", ignoreCase = true)) {
                try {
                    cacheFile(url).writeText(text)
                } catch (_: Exception) {
                }
            }
        }
        val combined = mutableListOf<Channel>()
        defs.forEach { s ->
            val text = fetched[s.url]?.takeIf { it.contains("#EXTINF", ignoreCase = true) }
                ?: try {
                    val f = cacheFile(s.url)
                    if (f.exists()) f.readText() else null
                } catch (_: Exception) {
                    null
                }
            val list = if (text != null) parseFor(s, text) else emptyList()
            withContext(Dispatchers.Main) { onSource(s.name, list.size) }
            combined += list
        }
        combined.distinctBy { it.url }
    }
}
