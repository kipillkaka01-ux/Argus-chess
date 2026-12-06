package com.argus.analysis

import kotlin.math.abs
import kotlin.math.exp

/** Оценка позиции с точки зрения белых. mate > 0 — белые ставят мат в N ходов, mate < 0 — чёрные. */
data class Score(val cp: Int = 0, val mate: Int? = null) {

    /** Шансы белых на победу, 0..100 (формула lichess). */
    fun winWhite(): Double {
        if (mate != null) return if (mate > 0) 100.0 else 0.0
        if (cp >= MATED_CP) return 100.0
        if (cp <= -MATED_CP) return 0.0
        val c = cp.coerceIn(-1500, 1500)
        return 50 + 50 * (2 / (1 + exp(-0.00368208 * c)) - 1)
    }

    fun winFor(white: Boolean) = if (white) winWhite() else 100 - winWhite()

    /** Оценка для показа: +1.3, −0.4, M3, −M2, Мат. */
    fun text(): String {
        if (mate != null) return if (mate > 0) "M$mate" else "−M${abs(mate)}"
        if (abs(cp) >= MATED_CP) return if (cp > 0) "1-0" else "0-1"
        val v = cp / 100.0
        val s = String.format(java.util.Locale.US, "%.1f", abs(v))
        return when {
            v > 0.04 -> "+$s"
            v < -0.04 -> "−$s"
            else -> "0.0"
        }
    }

    /** Позиция для полосы оценки: 0..1, доля белых. */
    fun barWhite(): Float {
        if (mate != null) return if (mate > 0) 1f else 0f
        if (cp >= MATED_CP) return 1f
        if (cp <= -MATED_CP) return 0f
        return (winWhite() / 100.0).toFloat().coerceIn(0.04f, 0.96f)
    }

    companion object {
        /** Условная оценка уже поставленного мата. */
        const val MATED_CP = 10000
    }
}

/** Одна линия движка: оценка и главный вариант (ходы в UCI). */
data class EngineLine(val score: Score, val pv: List<String>)

/** Результат анализа позиции: лучшие линии (0 — лучшая). */
data class PositionEval(val lines: List<EngineLine>, val depth: Int) {
    val best get() = lines.firstOrNull()
}

enum class MoveClass(val ru: String, val symbol: String, val color: Long, val isGood: Boolean) {
    BRILLIANT("Блестящий", "!!", 0xFF26C2A3, true),
    GREAT("Замечательный", "!", 0xFF749BBF, true),
    BEST("Лучший", "★", 0xFF81B64C, true),
    EXCELLENT("Отличный", "✓", 0xFF96BC4B, true),
    GOOD("Хороший", "✓", 0xFF96AF8B, true),
    BOOK("Теоретический", "≡", 0xFFD5A47D, true),
    INACCURACY("Неточность", "?!", 0xFFF7C045, false),
    MISTAKE("Ошибка", "?", 0xFFFFA459, false),
    MISS("Промах", "✕", 0xFFFF7769, false),
    BLUNDER("Зевок", "??", 0xFFFA412D, false);

    val isError get() = this == MISTAKE || this == MISS || this == BLUNDER
}

enum class Phase(val ru: String) { OPENING("Дебют"), MIDDLEGAME("Миттельшпиль"), ENDGAME("Эндшпиль") }

/** Типичные темы ошибок — для отчёта и задач. */
enum class Motif(val ru: String) {
    HANGING_PIECE("Фигура осталась под боем"),
    ALLOWED_MATE("Пропущена угроза мата"),
    ALLOWED_FORK("Пропущена вилка соперника"),
    MISSED_MATE("Не замечен мат"),
    MISSED_CAPTURE("Не забрана фигура"),
    MISSED_FORK("Не замечена своя вилка"),
    POSITIONAL("Ухудшение позиции")
}

/** Разбор одного хода. */
data class MoveRecord(
    val ply: Int,
    val white: Boolean,
    val san: String,
    val uci: String,
    val fenBefore: String,
    val fenAfter: String,
    val scoreBefore: Score,
    val scoreAfter: Score,
    val bestUci: String?,
    val bestSan: String?,
    /** Лучший вариант в SAN (начиная с лучшего хода). */
    val bestLineSan: List<String>,
    /** Ответ соперника по мнению движка после сыгранного хода (SAN). */
    val replyLineSan: List<String>,
    val secondUci: String?,
    val cls: MoveClass,
    val winBefore: Double,
    val winAfter: Double,
    val accuracy: Double,
    val phase: Phase,
    val motifs: List<Motif>,
    val explanation: String,
    val clockSec: Int?
) {
    val moveNumberText: String get() {
        val n = ply / 2 + 1
        return if (white) "$n." else "$n…"
    }
}

data class SideSummary(
    val accuracy: Double,
    val gameRating: Int,
    val counts: Map<MoveClass, Int>
)

/** Полный разбор партии. */
data class GameAnalysis(
    val gameId: String,
    val depth: Int,
    val moves: List<MoveRecord>,
    /** Оценка каждой позиции (для графика), размер = moves.size + 1. */
    val scores: List<Score>,
    val white: SideSummary,
    val black: SideSummary,
    val openingName: String?,
    val version: Int = VERSION,
    /** Сырые оценки Stockfish по позициям — чтобы пересчитать значки без повторного анализа. */
    val evals: List<PositionEval?>? = null
) {
    /** Версия формулы значков. Меняется при каждой правке классификации. */
    companion object { const val VERSION = Classifier.VERSION }
}
