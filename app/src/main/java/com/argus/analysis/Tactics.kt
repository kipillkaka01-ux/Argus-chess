package com.argus.analysis

import com.argus.chess.*
import kotlin.math.abs

/** Простые тактические проверки для объяснения ходов. */
object Tactics {

    fun nameNom(type: Int) = when (type) {
        PAWN -> "пешка"; KNIGHT -> "конь"; BISHOP -> "слон"; ROOK -> "ладья"; QUEEN -> "ферзь"; KING -> "король"; else -> "фигура"
    }

    fun nameAcc(type: Int) = when (type) {
        PAWN -> "пешку"; KNIGHT -> "коня"; BISHOP -> "слона"; ROOK -> "ладью"; QUEEN -> "ферзя"; KING -> "короля"; else -> "фигуру"
    }

    fun typeAt(p: Position, s: Int) = abs(p[s])

    /**
     * Размен на клетке (SEE): сколько материала выигрывает сторона, которая ходит,
     * если начнёт брать на клетке sq самыми дешёвыми фигурами (может и не брать).
     */
    fun see(p: Position, sq: Int, depth: Int = 0): Int {
        val target = p[sq]
        if (target == 0 || (target > 0) == p.whiteToMove || depth > 12) return 0
        val caps = p.legalMoves().filter { it.to == sq && (it.promo == 0 || it.promo == QUEEN) }
        if (caps.isEmpty()) return 0
        val m = caps.minByOrNull { pieceValue(abs(p[it.from])) }!!
        val gain = pieceValue(abs(target)) - see(p.play(m), sq, depth + 1)
        return kotlin.math.max(0, gain)
    }

    /** Выигрыш соперника, если он начнёт брать фигуру на клетке s (ход передаётся ему при необходимости). */
    fun captureGain(p: Position, s: Int): Int {
        val piece = p[s]
        if (piece == 0 || abs(piece) == KING) return 0
        val ownerWhite = piece > 0
        val q = if (p.whiteToMove == ownerWhite) Position(p.board, !p.whiteToMove, p.castling, -1, p.halfmove, p.fullmove) else p
        return try { see(q, s) } catch (e: Exception) { 0 }
    }

    /** Фигура на клетке s под боем: её можно забрать с выигрышем материала. */
    fun isHanging(p: Position, s: Int): Boolean = captureGain(p, s) > 0

    /** Ценные цели, на которые одновременно нападает фигура с клетки s (для вилок). */
    fun forkTargets(p: Position, s: Int): List<Int> {
        val piece = p[s]
        if (piece == 0) return emptyList()
        val owner = piece > 0
        val myValue = pieceValue(abs(piece))
        val res = ArrayList<Int>()
        for (t in p.attacksFrom(s)) {
            val target = p[t]
            if (target == 0 || (target > 0) == owner) continue
            val tt = abs(target)
            if (tt == KING) { res.add(t); continue }
            if (tt == PAWN) continue
            val defended = p.attackers(t, !owner).isNotEmpty()
            if (pieceValue(tt) > myValue || !defended) res.add(t)
        }
        // вилка опасна, только если нападающую фигуру нельзя сразу выгодно забрать
        if (res.size >= 2 && isHanging(p, s) && res.none { abs(p[it]) == KING }) return emptyList()
        return res
    }

    fun targetsText(p: Position, targets: List<Int>): String =
        targets.joinToString(" и ") { "${nameAcc(typeAt(p, it))} на ${squareName(it)}" }

    /** Список UCI-ходов → SAN (обрывается на первом невозможном ходе). */
    fun lineSan(start: Position, uci: List<String>, max: Int = 8): List<String> {
        var p = start
        val res = ArrayList<String>()
        for (u in uci.take(max)) {
            val m = p.parseUci(u) ?: break
            res.add(p.san(m))
            p = p.play(m)
        }
        return res
    }

    /** Красиво записывает вариант с номерами ходов: "12. Кf3 Фd5 13. ..." */
    fun lineText(start: Position, sans: List<String>): String = Pgn.movesText(start.toFen(), sans)

    /** Короткое описание того, что делает ход (для лучших ходов). */
    fun motifOfMove(p: Position, m: Move): String? {
        val next = p.play(m)
        if (next.isCheckmate()) return "Это мат!"
        val captured = p.capturedType(m)
        val fork = forkTargets(next, m.to)
        val moverType = typeAt(p, m.from)
        return when {
            fork.size >= 2 -> "Вилка: ${nameNom(moverType)} нападает сразу на ${targetsText(next, fork)}."
            m.promo == QUEEN -> "Пешка превращается в ферзя."
            captured >= KNIGHT && isHanging(p, m.to) -> "Забирает незащищённую фигуру: ${nameAcc(captured)} на ${squareName(m.to)}."
            captured != 0 -> "Взятие: ${nameAcc(captured)} на ${squareName(m.to)}."
            next.inCheck() -> "Шах — у соперника мало ответов."
            p.isCastle(m) -> "Рокировка: король в безопасности, ладья включается в игру."
            else -> null
        }
    }

    /** Взятие на клетке, где соперник только что взял (размен, а не жертва). */
    fun isRecapture(prevMove: Move?, prevPos: Position?, m: Move): Boolean =
        prevMove != null && prevPos != null && prevPos.isCapture(prevMove) && prevMove.to == m.to

    /**
     * Жертва: после хода у ходившей стороны есть фигура (не пешка), которую соперник
     * может забрать с чистым выигрышем от 2 очков, и это не простой размен.
     */
    fun sacrificedSquare(before: Position, m: Move): Int? {
        val after = before.play(m)
        val moverWhite = before.whiteToMove
        val captured = before.capturedType(m).let { if (it == 0) 0 else pieceValue(it) } +
            (if (m.promo != 0) pieceValue(m.promo) - 1 else 0)
        var worst: Int? = null
        var worstGain = 0
        for (s in 0 until 64) {
            val pc = after[s]
            if (pc == 0 || (pc > 0) != moverWhite) continue
            val t = abs(pc)
            if (t == PAWN || t == KING) continue
            val g = captureGain(after, s)
            if (g <= 0) continue
            // фигура уже висела до хода и не сдвинулась — это не жертва этим ходом
            if (s != m.to && before[s] == pc && captureGain(before, s) >= g) continue
            if (g > worstGain) { worstGain = g; worst = s }
        }
        if (worst == null) return null
        return if (worstGain - captured >= 2) worst else null
    }
}
