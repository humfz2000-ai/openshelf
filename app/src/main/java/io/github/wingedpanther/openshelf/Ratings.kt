package io.github.wingedpanther.openshelf

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

data class Works(val yes: Int, val no: Int, val brands: List<String>)

internal const val AWAY_MS = 30_000L

internal fun askDue(openedAt: Long, now: Long, voted: Boolean, asked: Boolean): Boolean =
    now - openedAt >= AWAY_MS && !voted && !asked

internal fun brandName(b: String): String = when (b) {
    "tcl", "lg", "hp", "jvc", "rca", "aoc" -> b.uppercase()
    "nvidia" -> "NVIDIA"
    "onn" -> "onn"
    else -> b.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { w -> w.replaceFirstChar { it.titlecase() } }
}

internal fun voteBody(app: String, install: String, works: Boolean, brand: String, model: String, sdk: Int): String =
    JSONObject().put("app", app).put("install", install).put("works", works)
        .put("brand", brand).put("model", model).put("sdk", sdk).toString()

object Ratings {
    private lateinit var file: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var opened: Pair<String, Long>? = null

    val votes = mutableStateMapOf<String, Boolean>()
    var ask by mutableStateOf<App?>(null)
    var on by mutableStateOf(true)
        private set

    fun init(ctx: Context) {
        file = ctx.getSharedPreferences("ratings", Context.MODE_PRIVATE)
        on = file.getBoolean("on", true)
        file.all.forEach { (k, v) -> if (k.startsWith("v.") && v is Boolean) votes[k.removePrefix("v.")] = v }
    }

    val active: Boolean get() = on && Catalog.ratings != null

    fun toggle() {
        on = !on
        file.edit().putBoolean("on", on).apply()
    }

    private fun key(a: App) = a.repo.lowercase()

    fun eligible(a: App): Boolean = active && a.code != null && Catalog.byRepo(a.repo) != null

    fun voted(a: App): Boolean? = votes[key(a)]

    fun opened(a: App) {
        if (!eligible(a)) return
        opened = key(a) to System.currentTimeMillis()
    }

    fun resumed() {
        val (k, at) = opened ?: return
        opened = null
        if (!active || !askDue(at, System.currentTimeMillis(), k in votes, file.getBoolean("a.$k", false))) return
        val app = Catalog.apps.firstOrNull { it.repo.lowercase() == k } ?: return
        file.edit().putBoolean("a.$k", true).apply()
        ask = app
    }

    fun vote(a: App, works: Boolean) {
        val k = key(a)
        if (votes[k] == works) return
        votes[k] = works
        file.edit().putBoolean("v.$k", works).putBoolean("s.$k", false).putBoolean("a.$k", true).apply()
        scope.launch { send(k) }
    }

    fun retry() {
        if (!active) return
        val unsent = votes.keys.filter { !file.getBoolean("s.$it", true) }
        if (unsent.isNotEmpty()) scope.launch { unsent.forEach { send(it) } }
    }

    private fun install(): String = file.getString("id", null) ?: ByteArray(16).also { SecureRandom().nextBytes(it) }
        .joinToString("") { "%02x".format(it) }.also { file.edit().putString("id", it).apply() }

    private fun send(k: String) {
        if (!active) return
        val base = Catalog.ratings ?: return
        val works = votes[k] ?: return
        val body = voteBody(k, install(), works, Build.MANUFACTURER, Build.MODEL, Build.VERSION.SDK_INT).toByteArray()
        runCatching {
            val conn = (URL(base.trimEnd('/') + "/api/vote").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", "OpenShelf (+https://github.com/wingedpanther/openshelf)")
            }
            try {
                conn.outputStream.use { it.write(body) }
                if (conn.responseCode == 200 && votes[k] == works) file.edit().putBoolean("s.$k", true).apply()
            } finally {
                conn.disconnect()
            }
        }
    }

    fun summary(w: Works): String {
        val names = w.brands.map(::brandName)
        val parts = mutableListOf<String>()
        if (w.yes > 0) parts += if (names.isEmpty()) plural(R.plurals.works_on, w.yes, w.yes)
        else plural(R.plurals.works_on_with, w.yes, w.yes, join(names))
        if (w.no > 0) parts += plural(R.plurals.works_not, w.no, w.no)
        return parts.joinToString(" ")
    }

    private fun join(n: List<String>) =
        if (n.size == 1) n[0] else str(R.string.news_and, n.dropLast(1).joinToString(", "), n.last())
}
