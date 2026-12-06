package com.argus.data

import com.argus.analysis.*
import org.json.JSONArray
import org.json.JSONObject

/** Сохранение партий и разборов в JSON. */
object JsonCodec {

    private fun JSONObject.optIntOrNull(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
    private fun JSONObject.optStringOrNull(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null

    fun meta(m: GameMeta): JSONObject = JSONObject().apply {
        put("id", m.id); put("source", m.source); put("white", m.white); put("black", m.black)
        put("whiteElo", m.whiteElo ?: JSONObject.NULL); put("blackElo", m.blackElo ?: JSONObject.NULL)
        put("result", m.result); put("timeClass", m.timeClass); put("endTime", m.endTime)
        put("myWhite", m.myWhite ?: JSONObject.NULL); put("url", m.url); put("pgn", m.pgn)
        put("openingHeader", m.openingHeader ?: JSONObject.NULL)
    }

    fun meta(o: JSONObject): GameMeta = GameMeta(
        id = o.getString("id"), source = o.optString("source"), white = o.optString("white"), black = o.optString("black"),
        whiteElo = o.optIntOrNull("whiteElo"), blackElo = o.optIntOrNull("blackElo"),
        result = o.optString("result", "*"), timeClass = o.optString("timeClass"), endTime = o.optLong("endTime"),
        myWhite = if (o.has("myWhite") && !o.isNull("myWhite")) o.getBoolean("myWhite") else null,
        url = o.optString("url"), pgn = o.optString("pgn"), openingHeader = o.optStringOrNull("openingHeader")
    )

    private fun score(s: Score): JSONObject = JSONObject().apply {
        put("cp", s.cp); if (s.mate != null) put("mate", s.mate)
    }

    private fun score(o: JSONObject): Score = Score(o.optInt("cp"), o.optIntOrNull("mate"))

    private fun strings(l: List<String>) = JSONArray().apply { l.forEach { put(it) } }
    private fun strings(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }

    private fun side(s: SideSummary) = JSONObject().apply {
        put("accuracy", s.accuracy); put("rating", s.gameRating)
        put("counts", JSONObject().apply { s.counts.forEach { (k, v) -> put(k.name, v) } })
    }

    private fun side(o: JSONObject): SideSummary {
        val c = o.getJSONObject("counts")
        return SideSummary(o.getDouble("accuracy"), o.getInt("rating"),
            MoveClass.values().associateWith { c.optInt(it.name, 0) })
    }

    fun analysis(a: GameAnalysis): JSONObject = JSONObject().apply {
        put("gameId", a.gameId); put("depth", a.depth); put("version", a.version)
        put("opening", a.openingName ?: JSONObject.NULL)
        a.evals?.let { list ->
            put("evals", JSONArray().apply {
                list.forEach { e ->
                    if (e == null) put(JSONObject.NULL) else put(JSONObject().apply {
                        put("d", e.depth)
                        put("l", JSONArray().apply {
                            e.lines.forEach { l -> put(JSONObject().apply { put("s", score(l.score)); put("pv", l.pv.joinToString(" ")) }) }
                        })
                    })
                }
            })
        }
        put("white", side(a.white)); put("black", side(a.black))
        put("scores", JSONArray().apply { a.scores.forEach { put(score(it)) } })
        put("moves", JSONArray().apply {
            a.moves.forEach { r ->
                put(JSONObject().apply {
                    put("ply", r.ply); put("white", r.white); put("san", r.san); put("uci", r.uci)
                    put("fb", r.fenBefore); put("fa", r.fenAfter)
                    put("sb", score(r.scoreBefore)); put("sa", score(r.scoreAfter))
                    put("bestUci", r.bestUci ?: JSONObject.NULL); put("bestSan", r.bestSan ?: JSONObject.NULL)
                    put("bestLine", strings(r.bestLineSan)); put("reply", strings(r.replyLineSan))
                    put("second", r.secondUci ?: JSONObject.NULL)
                    put("cls", r.cls.name); put("wb", r.winBefore); put("wa", r.winAfter); put("acc", r.accuracy)
                    put("phase", r.phase.name); put("motifs", strings(r.motifs.map { it.name }))
                    put("expl", r.explanation); put("clock", r.clockSec ?: JSONObject.NULL)
                })
            }
        })
    }

    fun analysis(o: JSONObject): GameAnalysis {
        val sc = o.getJSONArray("scores")
        val mv = o.getJSONArray("moves")
        return GameAnalysis(
            gameId = o.getString("gameId"), depth = o.optInt("depth"),
            moves = (0 until mv.length()).map { i ->
                val r = mv.getJSONObject(i)
                MoveRecord(
                    ply = r.getInt("ply"), white = r.getBoolean("white"), san = r.getString("san"), uci = r.getString("uci"),
                    fenBefore = r.getString("fb"), fenAfter = r.getString("fa"),
                    scoreBefore = score(r.getJSONObject("sb")), scoreAfter = score(r.getJSONObject("sa")),
                    bestUci = r.optStringOrNull("bestUci"), bestSan = r.optStringOrNull("bestSan"),
                    bestLineSan = strings(r.optJSONArray("bestLine")), replyLineSan = strings(r.optJSONArray("reply")),
                    secondUci = r.optStringOrNull("second"),
                    cls = MoveClass.valueOf(r.getString("cls")), winBefore = r.getDouble("wb"), winAfter = r.getDouble("wa"),
                    accuracy = r.getDouble("acc"), phase = Phase.valueOf(r.getString("phase")),
                    motifs = strings(r.optJSONArray("motifs")).mapNotNull { n -> Motif.values().firstOrNull { it.name == n } },
                    explanation = r.optString("expl"), clockSec = r.optIntOrNull("clock")
                )
            },
            scores = (0 until sc.length()).map { score(sc.getJSONObject(it)) },
            white = side(o.getJSONObject("white")), black = side(o.getJSONObject("black")),
            openingName = o.optStringOrNull("opening"), version = o.optInt("version", 0),
            evals = o.optJSONArray("evals")?.let { arr ->
                (0 until arr.length()).map { i ->
                    if (arr.isNull(i)) null else {
                        val e = arr.getJSONObject(i)
                        val ls = e.getJSONArray("l")
                        PositionEval((0 until ls.length()).map { k ->
                            val l = ls.getJSONObject(k)
                            EngineLine(score(l.getJSONObject("s")), l.optString("pv").split(' ').filter { it.isNotBlank() })
                        }, e.optInt("d"))
                    }
                }
            }
        )
    }
}
