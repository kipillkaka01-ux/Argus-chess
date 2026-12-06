package com.argus.chess

/**
 * Шахматная позиция и правила игры.
 * Клетки: 0 = a1, 7 = h1, 56 = a8, 63 = h8.
 * Фигуры: >0 белые, <0 чёрные. 1 пешка, 2 конь, 3 слон, 4 ладья, 5 ферзь, 6 король.
 */
const val PAWN = 1
const val KNIGHT = 2
const val BISHOP = 3
const val ROOK = 4
const val QUEEN = 5
const val KING = 6

fun fileOf(sq: Int) = sq and 7
fun rankOf(sq: Int) = sq shr 3
fun sq(file: Int, rank: Int) = rank * 8 + file
fun onBoard(file: Int, rank: Int) = file in 0..7 && rank in 0..7
fun squareName(s: Int): String = "${'a' + fileOf(s)}${'1' + rankOf(s)}"
fun parseSquare(s: String): Int {
    if (s.length != 2) return -1
    val f = s[0] - 'a'
    val r = s[1] - '1'
    return if (onBoard(f, r)) sq(f, r) else -1
}

fun pieceValue(type: Int): Int = when (type) {
    PAWN -> 1; KNIGHT -> 3; BISHOP -> 3; ROOK -> 5; QUEEN -> 9; KING -> 100; else -> 0
}

private val KNIGHT_D = arrayOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)
private val KING_D = arrayOf(1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
private val BISHOP_D = arrayOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
private val ROOK_D = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

data class Move(val from: Int, val to: Int, val promo: Int = 0) {
    fun uci(): String = squareName(from) + squareName(to) + when (promo) {
        QUEEN -> "q"; ROOK -> "r"; BISHOP -> "b"; KNIGHT -> "n"; else -> ""
    }
}

class Position(
    val board: IntArray,
    val whiteToMove: Boolean,
    /** 1 = белые O-O, 2 = белые O-O-O, 4 = чёрные O-O, 8 = чёрные O-O-O */
    val castling: Int,
    /** поле взятия на проходе или -1 */
    val ep: Int,
    val halfmove: Int,
    val fullmove: Int
) {
    operator fun get(s: Int) = board[s]

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        fun start() = fromFen(START_FEN)

        fun fromFen(fen: String): Position {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.isNotEmpty()) { "Пустой FEN" }
            val b = IntArray(64)
            val rows = parts[0].split('/')
            require(rows.size == 8) { "Неверный FEN: нужно 8 рядов" }
            for (i in 0 until 8) {
                val rank = 7 - i
                var file = 0
                for (c in rows[i]) {
                    if (c.isDigit()) file += c - '0'
                    else {
                        require(file < 8) { "Неверный FEN" }
                        val t = when (c.lowercaseChar()) {
                            'p' -> PAWN; 'n' -> KNIGHT; 'b' -> BISHOP; 'r' -> ROOK; 'q' -> QUEEN; 'k' -> KING
                            else -> throw IllegalArgumentException("Неверная фигура в FEN: $c")
                        }
                        b[sq(file, rank)] = if (c.isUpperCase()) t else -t
                        file++
                    }
                }
                require(file == 8) { "Неверный FEN: ряд ${i + 1}" }
            }
            val white = parts.getOrNull(1)?.let { it != "b" } ?: true
            var c = 0
            val cs = parts.getOrNull(2) ?: "-"
            if ('K' in cs) c = c or 1
            if ('Q' in cs) c = c or 2
            if ('k' in cs) c = c or 4
            if ('q' in cs) c = c or 8
            val ep = parts.getOrNull(3)?.let { if (it == "-") -1 else parseSquare(it) } ?: -1
            val hm = parts.getOrNull(4)?.toIntOrNull() ?: 0
            val fm = parts.getOrNull(5)?.toIntOrNull() ?: 1
            val p = Position(b, white, c, ep, hm, fm)
            return p.sanitized()
        }
    }

    /** Убирает права на рокировку, которые не соответствуют расстановке. */
    private fun sanitized(): Position {
        var c = castling
        if (board[4] != KING) c = c and 3.inv()
        if (board[7] != ROOK) c = c and 1.inv()
        if (board[0] != ROOK) c = c and 2.inv()
        if (board[60] != -KING) c = c and 12.inv()
        if (board[63] != -ROOK) c = c and 4.inv()
        if (board[56] != -ROOK) c = c and 8.inv()
        return if (c == castling) this else Position(board, whiteToMove, c, ep, halfmove, fullmove)
    }

    private fun epForFen(): Int {
        if (ep < 0) return -1
        // показываем поле взятия на проходе только если взятие действительно возможно
        return if (legalMoves().any { kotlin.math.abs(board[it.from]) == PAWN && it.to == ep }) ep else -1
    }

    fun toFen(): String = buildString {
        append(boardFen())
        append(if (whiteToMove) " w " else " b ")
        append(castlingString())
        append(' ')
        val e = epForFen()
        append(if (e >= 0) squareName(e) else "-")
        append(' ').append(halfmove).append(' ').append(fullmove)
    }

    /** Ключ позиции без счётчиков ходов: для поиска в дебютной книге и повторений. */
    fun key(): String {
        val e = epForFen()
        return boardFen() + (if (whiteToMove) " w " else " b ") + castlingString() + " " + (if (e >= 0) squareName(e) else "-")
    }

    private fun castlingString(): String {
        val s = buildString {
            if (castling and 1 != 0) append('K')
            if (castling and 2 != 0) append('Q')
            if (castling and 4 != 0) append('k')
            if (castling and 8 != 0) append('q')
        }
        return s.ifEmpty { "-" }
    }

    fun boardFen(): String = buildString {
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val p = board[sq(file, rank)]
                if (p == 0) empty++ else {
                    if (empty > 0) { append(empty); empty = 0 }
                    val ch = "?pnbrqk"[kotlin.math.abs(p)]
                    append(if (p > 0) ch.uppercaseChar() else ch)
                }
            }
            if (empty > 0) append(empty)
            if (rank > 0) append('/')
        }
    }

    fun kingSquare(white: Boolean): Int {
        val k = if (white) KING else -KING
        for (i in 0 until 64) if (board[i] == k) return i
        return -1
    }

    /** Атакована ли клетка s фигурами указанного цвета. */
    fun isAttacked(s: Int, byWhite: Boolean): Boolean = attackers(s, byWhite, stopAtFirst = true).isNotEmpty()

    /** Клетки фигур цвета byWhite, которые бьют клетку s (без учёта связок). */
    fun attackers(s: Int, byWhite: Boolean, stopAtFirst: Boolean = false): List<Int> {
        val res = ArrayList<Int>(4)
        val sign = if (byWhite) 1 else -1
        val f = fileOf(s)
        val r = rankOf(s)
        // пешки
        val pr = if (byWhite) r - 1 else r + 1
        for (df in intArrayOf(-1, 1)) {
            val pf = f + df
            if (onBoard(pf, pr) && board[sq(pf, pr)] == sign * PAWN) {
                res.add(sq(pf, pr)); if (stopAtFirst) return res
            }
        }
        for ((df, dr) in KNIGHT_D) {
            val nf = f + df; val nr = r + dr
            if (onBoard(nf, nr) && board[sq(nf, nr)] == sign * KNIGHT) {
                res.add(sq(nf, nr)); if (stopAtFirst) return res
            }
        }
        for ((df, dr) in KING_D) {
            val nf = f + df; val nr = r + dr
            if (onBoard(nf, nr) && board[sq(nf, nr)] == sign * KING) {
                res.add(sq(nf, nr)); if (stopAtFirst) return res
            }
        }
        for ((df, dr) in BISHOP_D) {
            var nf = f + df; var nr = r + dr
            while (onBoard(nf, nr)) {
                val p = board[sq(nf, nr)]
                if (p != 0) {
                    if (p == sign * BISHOP || p == sign * QUEEN) { res.add(sq(nf, nr)); if (stopAtFirst) return res }
                    break
                }
                nf += df; nr += dr
            }
        }
        for ((df, dr) in ROOK_D) {
            var nf = f + df; var nr = r + dr
            while (onBoard(nf, nr)) {
                val p = board[sq(nf, nr)]
                if (p != 0) {
                    if (p == sign * ROOK || p == sign * QUEEN) { res.add(sq(nf, nr)); if (stopAtFirst) return res }
                    break
                }
                nf += df; nr += dr
            }
        }
        return res
    }

    fun inCheck(): Boolean {
        val k = kingSquare(whiteToMove)
        return k >= 0 && isAttacked(k, !whiteToMove)
    }

    /** Клетки, которые бьёт фигура на клетке s (псевдо-атаки, для поиска вилок). */
    fun attacksFrom(s: Int): List<Int> {
        val p = board[s]
        if (p == 0) return emptyList()
        val t = kotlin.math.abs(p)
        val white = p > 0
        val f = fileOf(s); val r = rankOf(s)
        val res = ArrayList<Int>()
        when (t) {
            PAWN -> {
                val nr = if (white) r + 1 else r - 1
                for (df in intArrayOf(-1, 1)) if (onBoard(f + df, nr)) res.add(sq(f + df, nr))
            }
            KNIGHT -> for ((df, dr) in KNIGHT_D) if (onBoard(f + df, r + dr)) res.add(sq(f + df, r + dr))
            KING -> for ((df, dr) in KING_D) if (onBoard(f + df, r + dr)) res.add(sq(f + df, r + dr))
            else -> {
                val dirs = when (t) { BISHOP -> BISHOP_D.toList(); ROOK -> ROOK_D.toList(); else -> BISHOP_D.toList() + ROOK_D.toList() }
                for ((df, dr) in dirs) {
                    var nf = f + df; var nr = r + dr
                    while (onBoard(nf, nr)) {
                        res.add(sq(nf, nr))
                        if (board[sq(nf, nr)] != 0) break
                        nf += df; nr += dr
                    }
                }
            }
        }
        return res
    }

    private fun pseudoMoves(): List<Move> {
        val moves = ArrayList<Move>(48)
        val sign = if (whiteToMove) 1 else -1
        for (s in 0 until 64) {
            val p = board[s]
            if (p == 0 || (p > 0) != whiteToMove) continue
            val t = kotlin.math.abs(p)
            val f = fileOf(s); val r = rankOf(s)
            when (t) {
                PAWN -> {
                    val dir = sign
                    val nr = r + dir
                    val lastRank = if (whiteToMove) 7 else 0
                    val startRank = if (whiteToMove) 1 else 6
                    fun addPawn(to: Int) {
                        if (rankOf(to) == lastRank) {
                            for (pr in intArrayOf(QUEEN, ROOK, BISHOP, KNIGHT)) moves.add(Move(s, to, pr))
                        } else moves.add(Move(s, to))
                    }
                    if (onBoard(f, nr) && board[sq(f, nr)] == 0) {
                        addPawn(sq(f, nr))
                        val nr2 = r + 2 * dir
                        if (r == startRank && board[sq(f, nr2)] == 0) moves.add(Move(s, sq(f, nr2)))
                    }
                    for (df in intArrayOf(-1, 1)) {
                        val nf = f + df
                        if (!onBoard(nf, nr)) continue
                        val to = sq(nf, nr)
                        val target = board[to]
                        if (target != 0 && (target > 0) != whiteToMove) addPawn(to)
                        else if (to == ep && target == 0) moves.add(Move(s, to))
                    }
                }
                KNIGHT, KING -> {
                    val d = if (t == KNIGHT) KNIGHT_D else KING_D
                    for ((df, dr) in d) {
                        val nf = f + df; val nr = r + dr
                        if (!onBoard(nf, nr)) continue
                        val to = sq(nf, nr)
                        val target = board[to]
                        if (target == 0 || (target > 0) != whiteToMove) moves.add(Move(s, to))
                    }
                    if (t == KING) addCastling(s, moves)
                }
                else -> {
                    val dirs = when (t) { BISHOP -> BISHOP_D.toList(); ROOK -> ROOK_D.toList(); else -> BISHOP_D.toList() + ROOK_D.toList() }
                    for ((df, dr) in dirs) {
                        var nf = f + df; var nr = r + dr
                        while (onBoard(nf, nr)) {
                            val to = sq(nf, nr)
                            val target = board[to]
                            if (target == 0) moves.add(Move(s, to))
                            else {
                                if ((target > 0) != whiteToMove) moves.add(Move(s, to))
                                break
                            }
                            nf += df; nr += dr
                        }
                    }
                }
            }
        }
        return moves
    }

    private fun addCastling(kingSq: Int, moves: MutableList<Move>) {
        val enemyWhite = !whiteToMove
        if (whiteToMove && kingSq == 4) {
            if (castling and 1 != 0 && board[7] == ROOK && board[5] == 0 && board[6] == 0 &&
                !isAttacked(4, enemyWhite) && !isAttacked(5, enemyWhite) && !isAttacked(6, enemyWhite)
            ) moves.add(Move(4, 6))
            if (castling and 2 != 0 && board[0] == ROOK && board[3] == 0 && board[2] == 0 && board[1] == 0 &&
                !isAttacked(4, enemyWhite) && !isAttacked(3, enemyWhite) && !isAttacked(2, enemyWhite)
            ) moves.add(Move(4, 2))
        } else if (!whiteToMove && kingSq == 60) {
            if (castling and 4 != 0 && board[63] == -ROOK && board[61] == 0 && board[62] == 0 &&
                !isAttacked(60, enemyWhite) && !isAttacked(61, enemyWhite) && !isAttacked(62, enemyWhite)
            ) moves.add(Move(60, 62))
            if (castling and 8 != 0 && board[56] == -ROOK && board[59] == 0 && board[58] == 0 && board[57] == 0 &&
                !isAttacked(60, enemyWhite) && !isAttacked(59, enemyWhite) && !isAttacked(58, enemyWhite)
            ) moves.add(Move(60, 58))
        }
    }

    private var legalCache: List<Move>? = null

    fun legalMoves(): List<Move> {
        legalCache?.let { return it }
        val res = pseudoMoves().filter { m ->
            val next = playUnchecked(m)
            val k = next.kingSquare(whiteToMove)
            k < 0 || !next.isAttacked(k, !whiteToMove)
        }
        legalCache = res
        return res
    }

    fun isCheckmate() = legalMoves().isEmpty() && inCheck()
    fun isStalemate() = legalMoves().isEmpty() && !inCheck()
    fun isGameOver() = legalMoves().isEmpty()

    fun isCastle(m: Move) = kotlin.math.abs(board[m.from]) == KING && kotlin.math.abs(fileOf(m.from) - fileOf(m.to)) == 2
    fun isEnPassant(m: Move) = kotlin.math.abs(board[m.from]) == PAWN && m.to == ep && board[m.to] == 0 && fileOf(m.from) != fileOf(m.to)
    fun isCapture(m: Move) = board[m.to] != 0 || isEnPassant(m)
    /** Тип взятой фигуры (0, если взятия нет). */
    fun capturedType(m: Move): Int = if (isEnPassant(m)) PAWN else kotlin.math.abs(board[m.to])

    fun play(m: Move): Position {
        require(legalMoves().contains(m)) { "Нелегальный ход ${m.uci()} в позиции ${toFen()}" }
        return playUnchecked(m)
    }

    private fun playUnchecked(m: Move): Position {
        val b = board.copyOf()
        val p = b[m.from]
        val t = kotlin.math.abs(p)
        var newEp = -1
        var hm = halfmove + 1
        if (t == PAWN || b[m.to] != 0) hm = 0
        if (t == PAWN && m.to == ep && b[m.to] == 0 && fileOf(m.from) != fileOf(m.to)) {
            // взятие на проходе
            val capSq = sq(fileOf(m.to), rankOf(m.from))
            b[capSq] = 0
        }
        b[m.to] = if (m.promo != 0) (if (p > 0) m.promo else -m.promo) else p
        b[m.from] = 0
        if (t == PAWN && kotlin.math.abs(rankOf(m.to) - rankOf(m.from)) == 2) {
            newEp = sq(fileOf(m.from), (rankOf(m.from) + rankOf(m.to)) / 2)
        }
        if (t == KING && kotlin.math.abs(fileOf(m.from) - fileOf(m.to)) == 2) {
            val r = rankOf(m.from)
            if (fileOf(m.to) == 6) { b[sq(5, r)] = b[sq(7, r)]; b[sq(7, r)] = 0 }
            else { b[sq(3, r)] = b[sq(0, r)]; b[sq(0, r)] = 0 }
        }
        var c = castling
        if (m.from == 4 || m.to == 4) c = c and 3.inv()
        if (m.from == 60 || m.to == 60) c = c and 12.inv()
        if (m.from == 7 || m.to == 7) c = c and 1.inv()
        if (m.from == 0 || m.to == 0) c = c and 2.inv()
        if (m.from == 63 || m.to == 63) c = c and 4.inv()
        if (m.from == 56 || m.to == 56) c = c and 8.inv()
        val fm = if (whiteToMove) fullmove else fullmove + 1
        return Position(b, !whiteToMove, c, newEp, hm, fm)
    }

    // ---------- Нотация ----------

    fun san(m: Move): String {
        val p = board[m.from]
        val t = kotlin.math.abs(p)
        val sb = StringBuilder()
        if (isCastle(m)) {
            sb.append(if (fileOf(m.to) == 6) "O-O" else "O-O-O")
        } else if (t == PAWN) {
            if (isCapture(m)) sb.append('a' + fileOf(m.from)).append('x')
            sb.append(squareName(m.to))
            if (m.promo != 0) sb.append('=').append("??NBRQ"[m.promo])
        } else {
            sb.append("??NBRQK"[t])
            val others = legalMoves().filter { it != m && it.to == m.to && board[it.from] == p }
            if (others.isNotEmpty()) {
                val sameFile = others.any { fileOf(it.from) == fileOf(m.from) }
                val sameRank = others.any { rankOf(it.from) == rankOf(m.from) }
                when {
                    !sameFile -> sb.append('a' + fileOf(m.from))
                    !sameRank -> sb.append('1' + rankOf(m.from))
                    else -> sb.append(squareName(m.from))
                }
            }
            if (isCapture(m)) sb.append('x')
            sb.append(squareName(m.to))
        }
        val next = playUnchecked(m)
        if (next.inCheck()) sb.append(if (next.legalMoves().isEmpty()) '#' else '+')
        return sb.toString()
    }

    fun parseUci(u: String): Move? {
        val s = u.trim()
        if (s.length < 4) return null
        val from = parseSquare(s.substring(0, 2))
        val to = parseSquare(s.substring(2, 4))
        if (from < 0 || to < 0) return null
        val promo = if (s.length >= 5) when (s[4].lowercaseChar()) {
            'q' -> QUEEN; 'r' -> ROOK; 'b' -> BISHOP; 'n' -> KNIGHT; else -> 0
        } else 0
        val legal = legalMoves()
        legal.firstOrNull { it.from == from && it.to == to && it.promo == promo }?.let { return it }
        // нестандартная запись рокировки (король берёт ладью: e1h1)
        if (kotlin.math.abs(board[from]) == KING && board[to] != 0 && (board[to] > 0) == (board[from] > 0)) {
            val target = if (fileOf(to) > fileOf(from)) sq(6, rankOf(from)) else sq(2, rankOf(from))
            return legal.firstOrNull { it.from == from && it.to == target }
        }
        return null
    }

    private val sanRegex = Regex("^([NBRQK])?([a-h])?([1-8])?x?([a-h][1-8])(?:=?([NBRQnbrq]))?$")

    fun parseSan(input: String): Move? {
        var s = input.trim()
            .replace("0-0-0", "O-O-O").replace("0-0", "O-O")
            .replace("e.p.", "")
            .trimEnd('+', '#', '!', '?')
            .trim()
        if (s.isEmpty()) return null
        val legal = legalMoves()
        if (s == "O-O" || s == "O-O-O") {
            val toFile = if (s == "O-O") 6 else 2
            return legal.firstOrNull { isCastle(it) && fileOf(it.to) == toFile }
        }
        s = s.replace("-", "").replace(":", "x")
        val mr = sanRegex.matchEntire(s) ?: return parseUci(input)
        val pieceCh = mr.groupValues[1]
        val fromFile = mr.groupValues[2].firstOrNull()?.let { it - 'a' }
        val fromRank = mr.groupValues[3].firstOrNull()?.let { it - '1' }
        val to = parseSquare(mr.groupValues[4])
        val promoCh = mr.groupValues[5].uppercase()
        val type = when (pieceCh) { "N" -> KNIGHT; "B" -> BISHOP; "R" -> ROOK; "Q" -> QUEEN; "K" -> KING; else -> PAWN }
        val promo = when (promoCh) { "Q" -> QUEEN; "R" -> ROOK; "B" -> BISHOP; "N" -> KNIGHT; else -> 0 }
        val candidates = legal.filter { m ->
            kotlin.math.abs(board[m.from]) == type && m.to == to &&
                (fromFile == null || fileOf(m.from) == fromFile) &&
                (fromRank == null || rankOf(m.from) == fromRank) &&
                (type != PAWN || m.promo == (if (promo == 0 && rankOf(to) in intArrayOf(0, 7)) QUEEN else promo))
        }
        if (candidates.size == 1) return candidates[0]
        // "b" может быть и слоном, и пешкой (bxc3) — если не нашли пешку, ничего не делаем
        return null
    }

    /** Сумма материала (без королей и пешек) для определения стадии партии. */
    fun nonPawnMaterial(): Int = board.sumOf { p ->
        val t = kotlin.math.abs(p)
        if (t in KNIGHT..QUEEN) pieceValue(t) else 0
    }

    fun materialBalance(): Int = board.sumOf { p ->
        val t = kotlin.math.abs(p)
        if (t in PAWN..QUEEN) (if (p > 0) pieceValue(t) else -pieceValue(t)) else 0
    }
}
