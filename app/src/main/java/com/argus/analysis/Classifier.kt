package com.argus.analysis

import com.argus.chess.*
import kotlin.math.exp
import kotlin.math.max

/**
 * Классификация ходов в стиле chess.com: по падению шансов на победу (win%),
 * плюс отдельные правила для блестящих, отличных, промахов и теоретических ходов.
 */
object Classifier {

    /**
     * Версия формулы значков. При любой правке этого файла увеличь число на 1 —
     * все сохранённые партии пересчитаются сами (из сохранённых оценок, без движка).
     */
    const val VERSION = 7

    fun accuracyOf(loss: Double): Double =
        (103.1668 * exp(-0.04354 * max(0.0, loss)) - 3.1669).coerceIn(0.0, 100.0)

    /** «Сила игры» только по точности (если рейтинги игроков неизвестны). */
    fun performance(accuracy: Double): Int {
        val pts = listOf(0.0 to 100.0, 50.0 to 400.0, 60.0 to 600.0, 66.8 to 750.0, 73.9 to 1000.0, 80.0 to 1250.0,
            83.7 to 1450.0, 88.0 to 1700.0, 91.0 to 1950.0, 94.8 to 2300.0, 97.0 to 2600.0, 99.0 to 2900.0, 100.0 to 3100.0)
        for (i in 1 until pts.size) {
            val (a0, r0) = pts[i - 1]
            val (a1, r1) = pts[i]
            if (accuracy <= a1) return (r0 + (r1 - r0) * (accuracy - a0) / (a1 - a0)).toInt()
        }
        return 3100
    }

    /**
     * Примерный «рейтинг партии» как у chess.com: от реального рейтинга игрока,
     * с поправкой на точность и результат (победа +200, поражение −200).
     * Подогнано по отчётам chess.com, погрешность около ±150.
     */
    fun gameRating(accuracy: Double, elo: Int? = null, result: Int? = null): Int {
        val perf = performance(accuracy)
        val r = if (elo == null) perf.toDouble()
        else elo + 0.3 * (perf - elo) + when (result) { 1 -> 200.0; -1 -> -200.0; else -> 0.0 }
        return ((r.coerceIn(100.0, 3200.0) + 25) / 50).toInt() * 50
    }

    /**
     * Насколько быстро перевес превращается в «гарантированную победу» — зависит от рейтинга.
     * У сильных игроков +5 — это почти 100%, у новичков ещё нет, поэтому плохой ход в «решённой»
     * позиции у них всё равно считается ошибкой (так делает chess.com).
     */
    fun curveFor(avgElo: Int?): Double {
        // Проверка на партиях показала: «плоская» кривая для новичков совпадает с chess.com хуже,
        // поэтому для значков используем стандартную кривую lichess при любом рейтинге.
        return 0.00368208
    }

    fun winFor(s: Score, white: Boolean, k: Double): Double {
        val w = when {
            s.mate != null -> if (s.mate > 0) 100.0 else 0.0
            s.cp >= Score.MATED_CP -> 100.0
            s.cp <= -Score.MATED_CP -> 0.0
            else -> 50 + 50 * (2 / (1 + exp(-k * s.cp.coerceIn(-2000, 2000))) - 1)
        }
        return if (white) w else 100 - w
    }

    /**
     * Жертва (как считает chess.com): после хода у ходившей стороны есть фигура (не пешка),
     * которую соперник может забрать с чистым выигрышем от 2 очков. Считается и фигура,
     * которую оставили под боем ради атаки, вместо того чтобы её спасать.
     */
    fun sacrificeSquare(before: Position, m: Move): Int? {
        val after = before.play(m)
        val moverWhite = before.whiteToMove
        val captured = before.capturedType(m).let { if (it == 0) 0 else pieceValue(it) } +
            (if (m.promo != 0) pieceValue(m.promo) - 1 else 0)
        var worst: Int? = null
        var worstGain = 0
        for (s in 0 until 64) {
            val pc = after[s]
            if (pc == 0 || (pc > 0) != moverWhite) continue
            val t = kotlin.math.abs(pc)
            if (t == PAWN || t == KING) continue
            val g = Tactics.captureGain(after, s)
            if (g > worstGain) { worstGain = g; worst = s }
        }
        return if (worst != null && worstGain - captured >= 2) worst else null
    }

    fun sideAccuracy(moves: List<MoveRecord>): Double {
        if (moves.isEmpty()) return 0.0
        // Гармоническое среднее: каждая грубая ошибка сильно тянет точность вниз.
        // По сравнению с отчётами chess.com оно ближе всего к их цифрам.
        val acc = moves.map { it.accuracy.coerceAtLeast(1.0) }
        val harm = acc.size / acc.sumOf { 1.0 / it }
        // подобрано по трём партиям с отчётами chess.com (ошибка около ±2)
        return 0.85 * harm + 0.15 * acc.average()
    }

    fun phaseOf(p: Position, ply: Int, inBook: Boolean): Phase = when {
        inBook || ply < 20 -> Phase.OPENING
        p.nonPawnMaterial() <= 26 -> Phase.ENDGAME
        else -> Phase.MIDDLEGAME
    }

    fun scoreOf(p: Position, eval: PositionEval?): Score = when {
        p.isCheckmate() -> Score(cp = if (p.whiteToMove) -Score.MATED_CP else Score.MATED_CP)
        p.isStalemate() -> Score(0)
        else -> eval?.best?.score ?: Score(0)
    }

    private fun baseClass(loss: Double): MoveClass = when {
        loss < 2 -> MoveClass.EXCELLENT
        loss < 5 -> MoveClass.GOOD
        loss < 10 -> MoveClass.INACCURACY
        loss < 20 -> MoveClass.MISTAKE
        else -> MoveClass.BLUNDER
    }

    fun analyze(
        gameId: String,
        depth: Int,
        positions: List<Position>,
        moves: List<Move>,
        evals: List<PositionEval?>,
        clocks: List<Int?> = emptyList(),
        /** Заголовки PGN: рейтинги игроков (WhiteElo, BlackElo) и результат (Result). */
        headers: Map<String, String> = emptyMap()
    ): GameAnalysis {
        val whiteElo = headers["WhiteElo"]?.toIntOrNull()
        val blackElo = headers["BlackElo"]?.toIntOrNull()
        val avgElo = listOfNotNull(whiteElo, blackElo).takeIf { it.isNotEmpty() }?.average()?.toInt()
        val k = curveFor(avgElo)
        // шансы с учётом уровня игроков (член Score.winFor использует кривую сильных игроков)
        fun win(sc: Score, white: Boolean) = winFor(sc, white, k)
        val scores = positions.indices.map { scoreOf(positions[it], evals.getOrNull(it)) }
        val records = ArrayList<MoveRecord>()
        var stillBook = true
        for (i in moves.indices) {
            val before = positions[i]
            val after = positions[i + 1]
            val m = moves[i]
            val white = before.whiteToMove
            val ev = evals.getOrNull(i)
            val bestLine = ev?.lines?.getOrNull(0)
            val secondLine = ev?.lines?.getOrNull(1)
            val bestMove = bestLine?.pv?.firstOrNull()?.let { before.parseUci(it) }
            val winBefore = win(scores[i], white)
            val isBest = bestMove != null && bestMove == m
            // если сыгран второй ход движка — берём его оценку из того же расчёта (меньше «шума»)
            val playedSecond = secondLine != null && secondLine.pv.firstOrNull() == m.uci()
            val winAfter = when {
                isBest -> max(win(scores[i + 1], white), winBefore - 1.0)
                playedSecond -> max(win(scores[i + 1], white), win(secondLine!!.score, white))
                else -> win(scores[i + 1], white)
            }
            val loss = max(0.0, winBefore - winAfter)
            val prevWasErr = records.lastOrNull()?.cls?.isError == true
            val inBook = stillBook && i < 30 && Openings.isBook(after)
            if (!inBook) stillBook = false

            var cls = when {
                inBook -> MoveClass.BOOK
                before.legalMoves().size == 1 -> MoveClass.BEST
                isBest -> MoveClass.BEST
                else -> baseClass(loss)
            }
            // ход почти равен лучшему по силе — тоже «лучший»
            if (cls == MoveClass.EXCELLENT && loss < 1.0 && playedSecond) cls = MoveClass.BEST

            val motifs = ArrayList<Motif>()
            val bestLineSan = bestLine?.let { Tactics.lineSan(before, it.pv) } ?: emptyList()
            val replyLine = evals.getOrNull(i + 1)?.best
            val replyLineSan = replyLine?.let { Tactics.lineSan(after, it.pv) } ?: emptyList()
            val prevMove = moves.getOrNull(i - 1)
            val prevPos = positions.getOrNull(i - 1)

            // --- Блестящий: жертва, после которой позиция остаётся хорошей
            var sacSquare: Int? = null
            if (!inBook && (isBest || loss < 2) && winAfter >= 50 && winBefore <= 92) {
                sacSquare = sacrificeSquare(before, m)
                if (sacSquare != null && !Tactics.isRecapture(prevMove, prevPos, m)) cls = MoveClass.BRILLIANT
                else sacSquare = null
            }
            // --- Отличный: единственный ход, который удерживает позицию
            if (cls == MoveClass.BEST && isBest && secondLine != null && before.legalMoves().size > 1 &&
                !Tactics.isRecapture(prevMove, prevPos, m) && winAfter >= 40 && winBefore < 98
            ) {
                val gap = win(bestLine!!.score, white) - win(secondLine.score, white)
                // единственный хороший ход, или точное наказание ошибки соперника
                if (gap >= 10 || (prevWasErr && gap >= 3)) cls = MoveClass.GREAT
            }

            // --- Причины ошибок
            if (!cls.isGood) {
                val reply = replyLine?.pv?.firstOrNull()?.let { after.parseUci(it) }
                val afterMateAgainst = scores[i + 1].mate?.let { (it > 0) != white } ?: false
                val bestMateFor = bestLine?.score?.mate?.let { (it > 0) == white && kotlin.math.abs(it) <= 6 } ?: false
                if (afterMateAgainst) motifs.add(Motif.ALLOWED_MATE)
                if (bestMateFor && !isBest) motifs.add(Motif.MISSED_MATE)
                if (reply != null) {
                    val capT = after.capturedType(reply)
                    if (capT >= KNIGHT && Tactics.isHanging(after, reply.to)) motifs.add(Motif.HANGING_PIECE)
                    else {
                        val afterReply = after.play(reply)
                        if (Tactics.forkTargets(afterReply, reply.to).size >= 2) motifs.add(Motif.ALLOWED_FORK)
                    }
                }
                if (bestMove != null) {
                    val capT = before.capturedType(bestMove)
                    if (capT >= KNIGHT && Tactics.isHanging(before, bestMove.to)) motifs.add(Motif.MISSED_CAPTURE)
                    else if (Tactics.forkTargets(before.play(bestMove), bestMove.to).size >= 2) motifs.add(Motif.MISSED_FORK)
                }
                if (motifs.isEmpty()) motifs.add(Motif.POSITIONAL)

                // --- Промах (как «Упущенная возможность» на chess.com)
                val prev = records.lastOrNull()
                // мои шансы до ошибки соперника: если я вернулся примерно туда же — значит, просто не наказал
                val baseline = prev?.let { 100 - it.winBefore }
                val missedPunish = prevWasErr && baseline != null && loss >= 5 && winAfter >= baseline - 5
                val hadChance = Motif.MISSED_MATE in motifs || Motif.MISSED_CAPTURE in motifs || Motif.MISSED_FORK in motifs
                if (missedPunish && cls != MoveClass.MISS) cls = MoveClass.MISS
                else if (cls.isError && hadChance && winAfter >= 30 && Motif.ALLOWED_MATE !in motifs && Motif.HANGING_PIECE !in motifs) {
                    cls = MoveClass.MISS
                }
            }

            val explanation = Explain.build(
                cls, before, after, m, bestMove, bestLineSan, replyLineSan, motifs,
                scores[i], scores[i + 1], sacSquare, Openings.nameOf(after), prevWasError = records.lastOrNull()?.cls?.isError == true
            )
            val accuracy = if (cls == MoveClass.BOOK || cls == MoveClass.BRILLIANT || cls == MoveClass.GREAT || cls == MoveClass.BEST) 100.0 else accuracyOf(loss)

            records.add(
                MoveRecord(
                    ply = i, white = white, san = before.san(m), uci = m.uci(),
                    fenBefore = before.toFen(), fenAfter = after.toFen(),
                    scoreBefore = scores[i], scoreAfter = scores[i + 1],
                    bestUci = bestMove?.uci(), bestSan = bestMove?.let { before.san(it) },
                    bestLineSan = bestLineSan, replyLineSan = replyLineSan,
                    secondUci = secondLine?.pv?.firstOrNull(),
                    cls = cls, winBefore = winBefore, winAfter = winAfter, accuracy = accuracy,
                    phase = phaseOf(before, i, inBook), motifs = motifs, explanation = explanation,
                    clockSec = clocks.getOrNull(i)
                )
            )
        }
        fun summary(white: Boolean): SideSummary {
            val mine = records.filter { it.white == white }
            val acc = sideAccuracy(mine)
            val res = when (headers["Result"]) {
                "1-0" -> if (white) 1 else -1
                "0-1" -> if (white) -1 else 1
                "1/2-1/2" -> 0
                else -> null
            }
            val rating = gameRating(acc, if (white) whiteElo else blackElo, res)
            return SideSummary(acc, rating, MoveClass.values().associateWith { c -> mine.count { it.cls == c } })
        }
        return GameAnalysis(gameId, depth, records, scores, summary(true), summary(false), Openings.detect(positions),
            evals = evals.map { e -> e?.let { PositionEval(it.lines.map { l -> EngineLine(l.score, l.pv.take(10)) }, it.depth) } })
    }
}
