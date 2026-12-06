package com.argus.data

import com.argus.analysis.GameMeta
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ApiException(message: String) : IOException(message)

private const val UA = "Argus-Android/1.0 (personal chess analysis app)"

private fun httpGet(url: String, accept: String = "application/json"): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15_000
    c.readTimeout = 60_000
    c.setRequestProperty("User-Agent", UA)
    c.setRequestProperty("Accept", accept)
    try {
        val code = c.responseCode
        if (code == 404) throw ApiException("Игрок не найден")
        if (code == 429) throw ApiException("Сайт просит подождать (слишком много запросов). Попробуй через минуту.")
        if (code !in 200..299) throw ApiException("Ошибка сервера: $code")
        return c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")

/** Открытый API chess.com: партии по нику, без пароля. */
object ChessComApi {

    private val drawResults = setOf("agreed", "repetition", "stalemate", "insufficient", "50move", "timevsinsufficient")

    /**
     * Последние партии игрока, новые первыми.
     * stopAt — id уже известных партий: как только встречаем такую, дальше не качаем.
     */
    fun recentGames(user: String, max: Int, stopAt: Set<String> = emptySet()): List<GameMeta> {
        val archives = JSONObject(httpGet("https://api.chess.com/pub/player/${enc(user.lowercase())}/games/archives"))
            .getJSONArray("archives")
        val res = ArrayList<GameMeta>()
        for (ai in archives.length() - 1 downTo 0) {
            val month = JSONObject(httpGet(archives.getString(ai))).getJSONArray("games")
            val list = (0 until month.length()).map { month.getJSONObject(it) }.sortedByDescending { it.optLong("end_time") }
            for (g in list) {
                if (g.optString("rules", "chess") != "chess") continue
                val pgn = g.optString("pgn")
                if (pgn.isBlank()) continue
                val meta = toMeta(g, user)
                if (meta.id in stopAt) return res
                res.add(meta)
                if (res.size >= max) return res
            }
        }
        return res
    }

    private fun toMeta(g: JSONObject, user: String): GameMeta {
        val w = g.getJSONObject("white")
        val b = g.getJSONObject("black")
        val wr = w.optString("result")
        val br = b.optString("result")
        val result = when {
            wr == "win" -> "1-0"
            br == "win" -> "0-1"
            wr in drawResults || br in drawResults -> "1/2-1/2"
            else -> "*"
        }
        val wName = w.optString("username")
        val bName = b.optString("username")
        val myWhite = when {
            wName.equals(user, true) -> true
            bName.equals(user, true) -> false
            else -> null
        }
        val eco = g.optString("eco")
        val openingHeader = Regex("\\[ECOUrl \"[^\"]*/openings/([^\"]+)\"\\]").find(g.optString("pgn"))?.groupValues?.get(1)
            ?.replace('-', ' ')
            ?: eco.substringAfterLast("/openings/", "").replace('-', ' ').ifBlank { null }
        val id = g.optString("uuid").ifBlank { g.optString("url") }
        return GameMeta(
            id = "cc:$id", source = "chess.com", white = wName, black = bName,
            whiteElo = w.optInt("rating").takeIf { it > 0 }, blackElo = b.optInt("rating").takeIf { it > 0 },
            result = result, timeClass = g.optString("time_class"), endTime = g.optLong("end_time") * 1000,
            myWhite = myWhite, url = g.optString("url"), pgn = g.optString("pgn"), openingHeader = openingHeader
        )
    }
}

/** Открытый API lichess. */
object LichessApi {

    fun recentGames(user: String, max: Int, since: Long? = null): List<GameMeta> {
        val url = buildString {
            append("https://lichess.org/api/games/user/").append(enc(user))
            append("?max=").append(max)
            append("&pgnInJson=true&clocks=true&opening=true&moves=true")
            if (since != null) append("&since=").append(since)
        }
        val text = httpGet(url, "application/x-ndjson")
        val res = ArrayList<GameMeta>()
        for (line in text.lines()) {
            if (line.isBlank()) continue
            val g = JSONObject(line)
            if (g.optString("variant", "standard") != "standard") continue
            val status = g.optString("status")
            if (status == "created" || status == "started") continue
            val pgn = g.optString("pgn")
            if (pgn.isBlank()) continue
            val players = g.getJSONObject("players")
            val w = players.getJSONObject("white")
            val b = players.getJSONObject("black")
            val wName = w.optJSONObject("user")?.optString("name") ?: (if (w.has("aiLevel")) "Stockfish ${w.optInt("aiLevel")}" else "Аноним")
            val bName = b.optJSONObject("user")?.optString("name") ?: (if (b.has("aiLevel")) "Stockfish ${b.optInt("aiLevel")}" else "Аноним")
            val result = when (g.optString("winner")) {
                "white" -> "1-0"
                "black" -> "0-1"
                else -> if (status == "aborted" || status == "noStart") "*" else "1/2-1/2"
            }
            if (result == "*") continue
            val myWhite = when {
                wName.equals(user, true) -> true
                bName.equals(user, true) -> false
                else -> null
            }
            res.add(
                GameMeta(
                    id = "li:" + g.getString("id"), source = "lichess", white = wName, black = bName,
                    whiteElo = w.optInt("rating").takeIf { it > 0 }, blackElo = b.optInt("rating").takeIf { it > 0 },
                    result = result, timeClass = g.optString("speed"),
                    endTime = g.optLong("lastMoveAt", g.optLong("createdAt")),
                    myWhite = myWhite, url = "https://lichess.org/" + g.getString("id"), pgn = pgn,
                    openingHeader = g.optJSONObject("opening")?.optString("name")
                )
            )
        }
        return res
    }
}

/** Ход в базе lichess: сколько раз сыгран и с каким результатом. */
data class ExplorerMove(val san: String, val uci: String, val white: Int, val draws: Int, val black: Int) {
    val total get() = white + draws + black
}

data class ExplorerResult(val total: Int, val moves: List<ExplorerMove>, val opening: String?)

/** База партий lichess (opening explorer). Нужен личный токен lichess — без него запросы не принимаются. */
object LichessExplorer {
    fun query(fen: String, token: String): ExplorerResult {
        val url = "https://explorer.lichess.ovh/lichess?variant=standard&fen=" + enc(fen) +
            "&speeds=blitz,rapid,classical&ratings=1000,1200,1400,1600,1800&moves=8&topGames=0&recentGames=0"
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Authorization", "Bearer ${token.trim()}")
        try {
            when (c.responseCode) {
                401, 403 -> throw ApiException("Токен lichess не подошёл. Создай новый в настройках.")
                429 -> throw ApiException("База lichess просит подождать минуту.")
                in 200..299 -> {}
                else -> throw ApiException("База lichess недоступна (${c.responseCode})")
            }
            val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val arr = o.optJSONArray("moves")
            val moves = if (arr == null) emptyList() else (0 until arr.length()).map {
                val m = arr.getJSONObject(it)
                ExplorerMove(m.optString("san"), m.optString("uci"), m.optInt("white"), m.optInt("draws"), m.optInt("black"))
            }
            val total = o.optInt("white") + o.optInt("draws") + o.optInt("black")
            return ExplorerResult(total, moves, o.optJSONObject("opening")?.optString("name"))
        } finally {
            c.disconnect()
        }
    }
}
