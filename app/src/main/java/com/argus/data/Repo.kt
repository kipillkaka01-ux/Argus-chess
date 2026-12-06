package com.argus.data

import android.content.Context
import com.argus.analysis.Classifier
import com.argus.analysis.GameAnalysis
import com.argus.analysis.GameMeta
import com.argus.chess.Pgn
import com.argus.chess.Position
import com.argus.engine.AnalysisDepth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

/** Настройки приложения. */
class Settings(ctx: Context) {
    private val sp = ctx.getSharedPreferences("argus", Context.MODE_PRIVATE)

    var chessComUser: String
        get() = sp.getString("cc", "zdorovya") ?: ""
        set(v) = sp.edit().putString("cc", v.trim()).apply()
    var lichessUser: String
        get() = sp.getString("li", "lulumbabocharumba1") ?: ""
        set(v) = sp.edit().putString("li", v.trim()).apply()
    var depth: AnalysisDepth
        get() = AnalysisDepth.values().firstOrNull { it.name == sp.getString("depth", null) } ?: AnalysisDepth.BALANCED
        set(v) = sp.edit().putString("depth", v.name).apply()
    var batchDepth: AnalysisDepth
        get() = AnalysisDepth.values().firstOrNull { it.name == sp.getString("bdepth", null) } ?: AnalysisDepth.FAST
        set(v) = sp.edit().putString("bdepth", v.name).apply()
    var reportGames: Int
        get() = sp.getInt("rgames", 100)
        set(v) = sp.edit().putInt("rgames", v).apply()
    var showBestArrow: Boolean
        get() = sp.getBoolean("arrow", true)
        set(v) = sp.edit().putBoolean("arrow", v).apply()
    var lichessToken: String
        get() = sp.getString("litoken", "") ?: ""
        set(v) = sp.edit().putString("litoken", v.trim()).apply()
    var dismissedLessons: Set<String>
        get() = sp.getStringSet("lessons", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("lessons", v).apply()
    var solvedPuzzles: Set<String>
        get() = sp.getStringSet("solved", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("solved", v).apply()
}

/** Хранилище партий и разборов (файлы JSON во внутренней памяти приложения). */
class Repo private constructor(private val ctx: Context) {

    val settings = Settings(ctx)
    private val gamesFile = File(ctx.filesDir, "games.json")
    private val analysisDir = File(ctx.filesDir, "analysis2").apply {
        mkdirs()
        // разборы старого формата не содержат сырых оценок — удаляем, партии разберутся заново
        File(ctx.filesDir, "analysis").deleteRecursively()
    }

    private val _games = MutableStateFlow<List<GameMeta>>(emptyList())
    val games: StateFlow<List<GameMeta>> = _games

    /** id партий, у которых есть сохранённый разбор. */
    private val _analyzed = MutableStateFlow<Set<String>>(emptySet())
    val analyzed: StateFlow<Set<String>> = _analyzed

    private val cache = HashMap<String, GameAnalysis>()

    init {
        load()
    }

    private fun load() {
        try {
            if (gamesFile.exists()) {
                val arr = JSONArray(gamesFile.readText())
                _games.value = (0 until arr.length()).map { JsonCodec.meta(arr.getJSONObject(it)) }.sortedByDescending { it.endTime }
            }
        } catch (_: Exception) {
            _games.value = emptyList()
        }
        _analyzed.value = analysisDir.listFiles()?.map { it.name.removeSuffix(".json") }?.toSet()
            ?.let { files -> _games.value.map { it.id }.filter { safe(it) in files }.toSet() } ?: emptySet()
    }

    @Synchronized
    private fun saveGames(list: List<GameMeta>) {
        val sorted = list.distinctBy { it.id }.sortedByDescending { it.endTime }
        val arr = JSONArray()
        sorted.forEach { arr.put(JsonCodec.meta(it)) }
        val tmp = File(gamesFile.parentFile, "games.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(gamesFile)
        _games.value = sorted
    }

    fun game(id: String): GameMeta? = _games.value.firstOrNull { it.id == id }

    private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun analysis(id: String): GameAnalysis? {
        synchronized(cache) { cache[id]?.let { return it } }
        val f = File(analysisDir, safe(id) + ".json")
        if (!f.exists()) return null
        return try {
            var a = JsonCodec.analysis(org.json.JSONObject(f.readText()))
            if (a.version != GameAnalysis.VERSION) {
                // формула значков поменялась — пересчитываем из сохранённых оценок, без движка
                val ev = a.evals ?: return null
                val meta = game(id) ?: return null
                val g = Pgn.parse(meta.pgn)
                if (ev.size != g.positions.size) return null
                a = Classifier.analyze(id, a.depth, g.positions, g.moves, ev, g.clocks, g.headers)
                f.writeText(JsonCodec.analysis(a).toString())
            }
            a.also { synchronized(cache) { cache[id] = it } }
        } catch (_: Exception) {
            null
        }
    }

    fun saveAnalysis(a: GameAnalysis) {
        val f = File(analysisDir, safe(a.gameId) + ".json")
        f.writeText(JsonCodec.analysis(a).toString())
        synchronized(cache) { cache[a.gameId] = a }
        _analyzed.value = _analyzed.value + a.gameId
    }

    /** Подтягивает новые партии с chess.com и lichess. Возвращает число новых и текст ошибки. */
    suspend fun sync(maxPerSite: Int = 50): Pair<Int, String?> = withContext(Dispatchers.IO) {
        val known = _games.value.map { it.id }.toSet()
        val fresh = ArrayList<GameMeta>()
        val errors = ArrayList<String>()
        val cc = settings.chessComUser
        if (cc.isNotBlank()) try {
            fresh += ChessComApi.recentGames(cc, maxPerSite, known)
        } catch (e: Exception) {
            errors += "chess.com: ${e.message ?: "нет связи"}"
        }
        val li = settings.lichessUser
        if (li.isNotBlank()) try {
            val since = _games.value.filter { it.source == "lichess" }.maxOfOrNull { it.endTime }?.plus(1)
            fresh += LichessApi.recentGames(li, maxPerSite, since).filter { it.id !in known }
        } catch (e: Exception) {
            errors += "lichess: ${e.message ?: "нет связи"}"
        }
        if (fresh.isNotEmpty()) saveGames(_games.value + fresh)
        fresh.size to errors.joinToString("\n").ifBlank { null }
    }

    /** Догружает chess.com-партии до нужного количества (для отчёта). */
    suspend fun ensureRecent(count: Int) = withContext(Dispatchers.IO) {
        val cc = settings.chessComUser
        val have = _games.value.count { it.source == "chess.com" }
        if (cc.isNotBlank() && have < count) {
            val list = ChessComApi.recentGames(cc, count)
            saveGames(_games.value + list.filter { n -> _games.value.none { it.id == n.id } })
        }
        val li = settings.lichessUser
        val haveLi = _games.value.count { it.source == "lichess" }
        if (li.isNotBlank() && haveLi < count / 2) {
            try {
                val list = LichessApi.recentGames(li, count / 2)
                saveGames(_games.value + list.filter { n -> _games.value.none { it.id == n.id } })
            } catch (_: Exception) {
            }
        }
    }

    /** Добавляет партии из PGN-текста. Возвращает id первой добавленной. */
    fun addPgn(text: String): String {
        val parts = Pgn.splitGames(text).ifEmpty { listOf(text) }
        var firstId: String? = null
        val added = ArrayList<GameMeta>()
        for (pgn in parts) {
            val g = Pgn.parse(pgn)
            if (g.moves.isEmpty()) continue
            val id = "pgn:" + Integer.toHexString(pgn.trim().hashCode()) + "_" + g.moves.size
            val me = listOf(settings.chessComUser, settings.lichessUser).filter { it.isNotBlank() }
            val myWhite = when {
                me.any { it.equals(g.white, true) } -> true
                me.any { it.equals(g.black, true) } -> false
                else -> null
            }
            added += GameMeta(
                id = id, source = "pgn", white = g.white, black = g.black,
                whiteElo = g.headers["WhiteElo"]?.toIntOrNull(), blackElo = g.headers["BlackElo"]?.toIntOrNull(),
                result = g.result, timeClass = "", endTime = System.currentTimeMillis(),
                myWhite = myWhite, url = g.headers["Link"] ?: g.headers["Site"] ?: "", pgn = pgn,
                openingHeader = g.headers["Opening"]
            )
            if (firstId == null) firstId = id
        }
        if (added.isEmpty()) throw IllegalArgumentException("В тексте нет ходов партии")
        saveGames(_games.value + added)
        return firstId!!
    }

    /** Забыть разбор партии (для «Разобрать заново»). */
    fun forgetAnalysis(id: String) {
        File(analysisDir, safe(id) + ".json").delete()
        synchronized(cache) { cache.remove(id) }
        _analyzed.value = _analyzed.value - id
    }

    fun deleteGame(id: String) {
        File(analysisDir, safe(id) + ".json").delete()
        synchronized(cache) { cache.remove(id) }
        _analyzed.value = _analyzed.value - id
        saveGames(_games.value.filter { it.id != id })
    }

    /** Мои партии с разбором — для отчёта и задач. */
    fun analyzedMine(limit: Int): List<Pair<GameMeta, GameAnalysis>> =
        _games.value.filter { it.myWhite != null && it.id in _analyzed.value }
            .take(limit)
            .mapNotNull { m -> analysis(m.id)?.let { m to it } }

    companion object {
        @Volatile private var inst: Repo? = null
        fun get(ctx: Context): Repo = inst ?: synchronized(this) {
            inst ?: Repo(ctx.applicationContext).also { inst = it }
        }
        val START = Position.START_FEN
    }
}
