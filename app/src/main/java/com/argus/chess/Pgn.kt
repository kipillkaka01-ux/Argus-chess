package com.argus.chess

/** Партия, разобранная из PGN. */
class ParsedGame(
    val headers: Map<String, String>,
    val startFen: String,
    /** Позиции: positions[0] — начальная, positions[i+1] — после хода i. */
    val positions: List<Position>,
    val moves: List<Move>,
    val sans: List<String>,
    /** Оставшееся время на часах после хода (сек), если есть [%clk]. */
    val clocks: List<Int?>
) {
    val white get() = headers["White"] ?: "Белые"
    val black get() = headers["Black"] ?: "Чёрные"
    val result get() = headers["Result"] ?: "*"
}

object Pgn {

    /** Делит текст с несколькими партиями на отдельные PGN. */
    fun splitGames(text: String): List<String> {
        val games = ArrayList<String>()
        val cur = StringBuilder()
        var seenMoves = false
        for (line in text.replace("\r", "").lines()) {
            val t = line.trim()
            if (t.startsWith("[") && seenMoves) {
                if (cur.isNotBlank()) games.add(cur.toString())
                cur.clear(); seenMoves = false
            }
            if (t.isNotEmpty() && !t.startsWith("[")) seenMoves = true
            cur.append(line).append('\n')
        }
        if (cur.isNotBlank()) games.add(cur.toString())
        return games
    }

    private val headerRe = Regex("^\\[(\\w+)\\s+\"(.*)\"\\]\\s*$")
    private val clkRe = Regex("\\[%clk\\s+(\\d+):(\\d+):(\\d+(?:\\.\\d+)?)\\]")

    fun parse(pgn: String): ParsedGame {
        val headers = LinkedHashMap<String, String>()
        val body = StringBuilder()
        for (line in pgn.replace("\r", "").lines()) {
            val t = line.trim()
            val m = headerRe.matchEntire(t)
            if (m != null) headers[m.groupValues[1]] = m.groupValues[2].replace("\\\"", "\"")
            else if (!t.startsWith("%")) body.append(t).append(' ')
        }
        val fen = headers["FEN"]?.takeIf { headers["SetUp"] != "0" && it.isNotBlank() } ?: Position.START_FEN
        var pos = Position.fromFen(fen)
        val positions = arrayListOf(pos)
        val moves = ArrayList<Move>()
        val sans = ArrayList<String>()
        val clocks = ArrayList<Int?>()

        val text = body.toString()
        var i = 0
        var depth = 0 // вложенность вариантов ( )
        val token = StringBuilder()

        fun flush() {
            if (token.isEmpty()) return
            var tk = token.toString()
            token.clear()
            if (depth > 0) return
            // номер хода "12." или "12..." (может быть приклеен к ходу: "12.e4")
            tk = tk.replace(Regex("^\\d+\\.+"), "")
            if (tk.isEmpty() || tk.startsWith("$")) return
            if (tk == "1-0" || tk == "0-1" || tk == "1/2-1/2" || tk == "*") return
            val mv = pos.parseSan(tk) ?: throw IllegalArgumentException("Не удалось прочитать ход «$tk» (ход ${moves.size / 2 + 1})")
            sans.add(pos.san(mv))
            pos = pos.play(mv)
            moves.add(mv)
            positions.add(pos)
            clocks.add(null)
        }

        while (i < text.length) {
            val c = text[i]
            when {
                c == '{' -> {
                    flush()
                    val end = text.indexOf('}', i + 1).let { if (it < 0) text.length else it }
                    val comment = text.substring(i + 1, end)
                    if (depth == 0 && clocks.isNotEmpty()) {
                        clkRe.find(comment)?.let { m ->
                            val h = m.groupValues[1].toInt()
                            val mi = m.groupValues[2].toInt()
                            val s = m.groupValues[3].toDouble()
                            clocks[clocks.size - 1] = h * 3600 + mi * 60 + s.toInt()
                        }
                    }
                    i = end + 1
                    continue
                }
                c == ';' -> {
                    flush()
                    val end = text.indexOf('\n', i).let { if (it < 0) text.length else it }
                    i = end + 1
                    continue
                }
                c == '(' -> { flush(); depth++ }
                c == ')' -> { flush(); if (depth > 0) depth-- }
                c.isWhitespace() -> flush()
                else -> token.append(c)
            }
            i++
        }
        flush()
        return ParsedGame(headers, fen, positions, moves, sans, clocks)
    }

    /** Собирает PGN из позиции и списка ходов (для экспорта и запросов в Claude). */
    fun build(headers: Map<String, String>, startFen: String, sans: List<String>): String = buildString {
        for ((k, v) in headers) append("[").append(k).append(" \"").append(v.replace("\"", "'")).append("\"]\n")
        append('\n')
        append(movesText(startFen, sans))
        append(' ').append(headers["Result"] ?: "*")
        append('\n')
    }

    fun movesText(startFen: String, sans: List<String>): String {
        val start = Position.fromFen(startFen)
        var num = start.fullmove
        var white = start.whiteToMove
        val sb = StringBuilder()
        for ((idx, s) in sans.withIndex()) {
            if (white) sb.append(num).append(". ")
            else if (idx == 0) sb.append(num).append("... ")
            sb.append(s).append(' ')
            if (!white) num++
            white = !white
        }
        return sb.toString().trim()
    }
}
