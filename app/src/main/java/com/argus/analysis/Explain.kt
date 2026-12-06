package com.argus.analysis

import com.argus.chess.*
import kotlin.math.abs

/** Объяснения ходов простыми словами (для рейтинга до 1000, без жаргона). */
object Explain {

    private fun side(white: Boolean) = if (white) "белых" else "чёрных"

    fun build(
        cls: MoveClass,
        before: Position,
        after: Position,
        m: Move,
        best: Move?,
        bestLineSan: List<String>,
        replyLineSan: List<String>,
        motifs: List<Motif>,
        scoreBefore: Score,
        scoreAfter: Score,
        sacSquare: Int?,
        openingName: String?,
        prevWasError: Boolean
    ): String {
        val sb = StringBuilder()
        val bestSan = best?.let { before.san(it) }
        val bestText = if (bestLineSan.isNotEmpty()) Tactics.lineText(before, bestLineSan.take(5)) else null
        val replyText = if (replyLineSan.isNotEmpty()) Tactics.lineText(after, replyLineSan.take(5)) else null

        when (cls) {
            MoveClass.BOOK -> {
                sb.append("Теоретический ход")
                if (openingName != null) sb.append(" — так играют в дебюте «").append(openingName).append("»")
                sb.append(". Здесь ошибиться трудно: ход проверен тысячами партий.")
            }
            MoveClass.BRILLIANT -> {
                val s = sacSquare
                if (s != null) {
                    sb.append("Блестящая жертва! ").append(Tactics.nameNom(Tactics.typeAt(after, s)).replaceFirstChar { it.uppercase() })
                        .append(" на ").append(squareName(s)).append(" остаётся под боем, но брать сопернику невыгодно.")
                } else sb.append("Блестящий ход!")
                if (replyText != null) sb.append(" Лучшее продолжение: ").append(replyText).append('.')
            }
            MoveClass.GREAT -> {
                sb.append("Замечательный ход! Это единственный ход, который удерживает позицию — остальные заметно хуже.")
                Tactics.motifOfMove(before, m)?.let { sb.append(' ').append(it) }
            }
            MoveClass.BEST -> {
                sb.append("Лучший ход в этой позиции.")
                Tactics.motifOfMove(before, m)?.let { sb.append(' ').append(it) }
            }
            MoveClass.EXCELLENT, MoveClass.GOOD -> {
                sb.append(if (cls == MoveClass.EXCELLENT) "Очень хороший ход, почти лучший." else "Нормальный ход.")
                if (bestSan != null) {
                    sb.append(" Чуть сильнее было ").append(bestSan).append('.')
                    Tactics.motifOfMove(before, best)?.let { sb.append(' ').append(it) }
                }
            }
            MoveClass.INACCURACY, MoveClass.MISTAKE, MoveClass.BLUNDER, MoveClass.MISS -> {
                sb.append(
                    when (cls) {
                        MoveClass.INACCURACY -> "Неточность: позиция стала немного хуже."
                        MoveClass.MISTAKE -> "Ошибка: позиция заметно ухудшилась."
                        MoveClass.MISS -> if (prevWasError) "Промах: соперник только что ошибся, а этот ход упускает шанс." else "Промах: здесь был сильный ход, который ты пропустил(а)."
                        else -> "Зевок: после этого хода партия резко поворачивается."
                    }
                )
                sb.append(' ').append(reason(before, after, m, best, motifs, scoreBefore, scoreAfter, bestLineSan, replyLineSan))
                if (bestText != null) sb.append("\nЛучше было: ").append(bestText).append('.')
            }
        }
        return sb.toString()
    }

    private fun reason(
        before: Position, after: Position, m: Move, best: Move?, motifs: List<Motif>,
        scoreBefore: Score, scoreAfter: Score, bestLineSan: List<String>, replyLineSan: List<String>
    ): String {
        val white = before.whiteToMove
        val reply = replyLineSan.firstOrNull()?.let { after.parseSan(it) }
        val parts = ArrayList<String>()
        if (Motif.ALLOWED_MATE in motifs) {
            val n = scoreAfter.mate?.let { abs(it) }
            parts.add("Теперь у соперника есть мат" + (if (n != null) " в $n ход" + ending(n) else "") +
                (if (replyLineSan.isNotEmpty()) ": " + Tactics.lineText(after, replyLineSan.take(6)) else "") + ".")
        }
        if (Motif.MISSED_MATE in motifs) {
            val n = scoreBefore.mate?.let { abs(it) }
            parts.add("Здесь можно было поставить мат" + (if (n != null) " в $n ход" + ending(n) else "") + ".")
        }
        if (Motif.HANGING_PIECE in motifs && reply != null) {
            val t = after.capturedType(reply)
            val movedPiece = reply.to == m.to
            parts.add(
                (if (movedPiece) "Фигура пошла под бой" else "Под боем осталась фигура на ${squareName(reply.to)}") +
                    " — соперник просто забирает ${Tactics.nameAcc(t)} ходом ${replyLineSan.first()}."
            )
        }
        if (Motif.ALLOWED_FORK in motifs && reply != null) {
            val ar = after.play(reply)
            val targets = Tactics.forkTargets(ar, reply.to)
            parts.add("Соперник отвечает вилкой ${replyLineSan.first()}: ${Tactics.nameNom(Tactics.typeAt(ar, reply.to))} нападает сразу на ${Tactics.targetsText(ar, targets)}.")
        }
        if (Motif.MISSED_CAPTURE in motifs && best != null) {
            val t = before.capturedType(best)
            parts.add("Можно было забрать ${Tactics.nameAcc(t)} на ${squareName(best.to)} ходом ${before.san(best)} — фигура была без защиты.")
        }
        if (Motif.MISSED_FORK in motifs && best != null) {
            val bp = before.play(best)
            val targets = Tactics.forkTargets(bp, best.to)
            parts.add("Была вилка ${before.san(best)}: ${Tactics.nameNom(Tactics.typeAt(bp, best.to))} нападал бы сразу на ${Tactics.targetsText(bp, targets)}.")
        }
        if (parts.isEmpty()) {
            parts.add("Оценка изменилась с ${scoreBefore.text()} до ${scoreAfter.text()} (для ${side(white)}).")
            if (best != null) {
                val motif = Tactics.motifOfMove(before, best)
                parts.add("Сильнее ${before.san(best)}" + (if (motif != null) ". $motif" else " — он лучше держит позицию."))
            }
        }
        return parts.joinToString(" ")
    }

    private fun ending(n: Int): String {
        val d = n % 10
        val dd = n % 100
        return when {
            dd in 11..14 -> "ов"
            d == 1 -> ""
            d in 2..4 -> "а"
            else -> "ов"
        }
    }
}
