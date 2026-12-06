package com.argus.analysis

import com.argus.chess.Openings
import com.argus.chess.Position

/** Совет после партии: где ошибка в дебюте и какую линию учить. */
data class OpeningLesson(
    /** Первая моя ошибка в дебюте. */
    val error: MoveRecord,
    /** Номер линии в Openings.trainerLines() или null, если подходящей линии нет. */
    val lineIndex: Int?,
    val lineName: String?,
    val asWhite: Boolean,
    /** Теоретический ход вместо ошибки (если линия его знает). */
    val theorySan: String?,
    /** Соперник отошёл от теории раньше моей ошибки. */
    val opponentLeftFirst: Boolean
) {
    /** Короткий текст для карточки. */
    fun text(): String = buildString {
        append("Ошибка в дебюте: ").append(error.moveNumberText).append(' ').append(error.san)
            .append(" — ").append(error.cls.ru.lowercase()).append('.')
        when {
            theorySan != null -> append(" По теории здесь играют ").append(theorySan).append('.')
            error.bestSan != null -> append(" Лучше было ").append(error.bestSan).append('.')
        }
        if (lineName != null) {
            if (opponentLeftFirst) append(" Соперник раньше ушёл от теории, но основную линию полезно знать.")
            append(" Выучи «").append(lineName).append("» за ").append(if (asWhite) "белых" else "чёрных").append(" в тренажёре.")
        }
    }
}

object OpeningCoach {

    /** Ход — ошибка именно в дебюте (первые 15 ходов, стадия дебюта). */
    fun isOpeningError(r: MoveRecord): Boolean =
        r.ply < 30 && r.phase == Phase.OPENING &&
            (r.cls.isError || (r.cls == MoveClass.INACCURACY && r.ply < 20))

    private fun norm(s: String) = s.trimEnd('+', '#', '!', '?')

    /**
     * Подбирает линию тренажёра: лучше всего та, что совпадает с партией до ошибки
     * и показывает правильный ход на месте ошибки.
     */
    fun bestLine(gameSans: List<String>, errPly: Int): Triple<Int, Int, String?>? {
        val lines = Openings.trainerLines()
        val g = gameSans.map(::norm)
        var exact: Triple<Int, Int, String?>? = null
        var longest: Triple<Int, Int, String?>? = null
        for ((i, line) in lines.withIndex()) {
            val l = line.sans.map(::norm)
            var k = 0
            while (k < l.size && k < g.size && l[k] == g[k]) k++
            if (k < 2) continue
            if (k == errPly && l.size > errPly && exact == null) exact = Triple(i, k, line.sans[errPly])
            if (longest == null || k > longest.second) longest = Triple(i, k, null)
        }
        return exact ?: longest
    }

    fun find(an: GameAnalysis, myWhite: Boolean?): OpeningLesson? {
        val err = an.moves.firstOrNull { (myWhite == null || it.white == myWhite) && isOpeningError(it) } ?: return null
        val first = an.moves.firstOrNull() ?: return null
        val fromStart = Position.fromFen(first.fenBefore).key() == Position.start().key()
        val pick = if (fromStart) bestLine(an.moves.map { it.san }, err.ply) else null
        val line = pick?.let { Openings.trainerLines()[it.first] }
        return OpeningLesson(
            error = err,
            lineIndex = pick?.first,
            lineName = line?.name,
            asWhite = err.white,
            theorySan = pick?.third,
            opponentLeftFirst = pick != null && pick.second < err.ply
        )
    }
}
