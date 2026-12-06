package com.argus.analysis

import com.argus.chess.Pgn
import kotlin.math.roundToInt

/** Готовые запросы для приложения Claude (кнопка «В Claude»). */
object ClaudePrompts {

    private const val LEVEL = "Мой рейтинг на chess.com ниже 1000. Объясняй просто, без шахматного жаргона, " +
        "коротко и по делу. Отвечай на русском."

    private fun colorRu(white: Boolean) = if (white) "белые" else "чёрные"

    fun move(meta: GameMeta?, an: GameAnalysis, rec: MoveRecord): String = buildString {
        appendLine("Разбери один ход из моей шахматной партии. $LEVEL")
        appendLine()
        meta?.myWhite?.let { appendLine("Я играл(а): ${colorRu(it)}.") }
        appendLine("Позиция перед ходом (FEN): ${rec.fenBefore}")
        appendLine("Ходят: ${colorRu(rec.white)}. Сыгран ход: ${rec.moveNumberText} ${rec.san}")
        appendLine("Оценка приложения: ${rec.cls.ru}. Оценка позиции до хода: ${rec.scoreBefore.text()}, после: ${rec.scoreAfter.text()} (плюс — лучше белым).")
        if (rec.bestSan != null) appendLine("Лучший ход по Stockfish: ${rec.bestSan}. Лучший вариант: ${rec.bestLineSan.take(8).joinToString(" ")}")
        if (rec.replyLineSan.isNotEmpty()) appendLine("Ответ соперника по движку после сыгранного хода: ${rec.replyLineSan.take(6).joinToString(" ")}")
        appendLine()
        appendLine("Ход партии до этого момента: ${movesUpTo(an, rec.ply)}")
        appendLine()
        appendLine("Объясни:")
        appendLine("1. Чем хорош или плох сыгранный ход — что конкретно он меняет.")
        appendLine("2. Идею лучшего хода простыми словами.")
        appendLine("3. Одно правило, которое стоит запомнить, чтобы в следующий раз найти правильный ход.")
    }

    fun game(meta: GameMeta?, an: GameAnalysis, pgn: String): String = buildString {
        appendLine("Разбери мою шахматную партию целиком. $LEVEL")
        appendLine()
        meta?.myWhite?.let { appendLine("Я играл(а): ${colorRu(it)}. Соперник: ${meta.opponent}${meta.opponentElo?.let { " ($it)" } ?: ""}.") }
        an.openingName?.let { appendLine("Дебют: $it") }
        appendLine("Точность (Stockfish): белые ${an.white.accuracy.roundToInt()}%, чёрные ${an.black.accuracy.roundToInt()}%.")
        appendLine()
        appendLine("PGN:")
        appendLine(pgn.trim())
        appendLine()
        val key = an.moves.filter { !it.cls.isGood || it.cls == MoveClass.BRILLIANT || it.cls == MoveClass.GREAT }
            .filter { it.cls != MoveClass.INACCURACY || meta?.myWhite == null || it.white == meta.myWhite }
        if (key.isNotEmpty()) {
            appendLine("Ключевые моменты по движку:")
            for (r in key.take(25)) {
                append("- ${r.moveNumberText} ${r.san} — ${r.cls.ru} (${r.scoreBefore.text()} → ${r.scoreAfter.text()})")
                if (r.bestSan != null && r.bestSan != r.san) append(", лучше было ${r.bestSan}")
                appendLine()
            }
            appendLine()
        }
        appendLine("Сделай разбор:")
        appendLine("1. Как прошёл дебют и где я отошёл от хорошей игры.")
        appendLine("2. 3 главных момента партии: что случилось и как надо было играть.")
        appendLine("3. Почему партия закончилась именно так.")
        appendLine("4. 3 конкретных урока на будущее.")
    }

    fun report(r: ProfileReport, username: String?): String = buildString {
        appendLine("Составь мне план тренировок по шахматам на 2 недели. $LEVEL")
        appendLine()
        username?.let { appendLine("Мой ник: $it") }
        appendLine("Проанализировано партий: ${r.games}. Победы/ничьи/поражения: ${r.wins}/${r.draws}/${r.losses}.")
        appendLine("Средняя точность: ${r.avgAccuracy.roundToInt()}%.")
        appendLine("За партию в среднем: зевков ${f1(r.perGame[MoveClass.BLUNDER])}, ошибок ${f1(r.perGame[MoveClass.MISTAKE])}, промахов ${f1(r.perGame[MoveClass.MISS])}, неточностей ${f1(r.perGame[MoveClass.INACCURACY])}.")
        appendLine("Доля ошибок по стадиям: дебют ${f1(r.errorRate(Phase.OPENING))}%, миттельшпиль ${f1(r.errorRate(Phase.MIDDLEGAME))}%, эндшпиль ${f1(r.errorRate(Phase.ENDGAME))}%.")
        appendLine()
        appendLine("Типичные ошибки:")
        for ((m, c) in r.motifs.entries.sortedByDescending { it.value }) if (c > 0) appendLine("- ${m.ru}: $c")
        appendLine()
        appendLine("Дебюты белыми:")
        for (o in r.openingsWhite.take(6)) appendLine("- ${o.name}: ${o.games} партий, +${o.wins} =${o.draws} −${o.losses}, точность ${o.avgAccuracy.roundToInt()}%")
        appendLine("Дебюты чёрными:")
        for (o in r.openingsBlack.take(6)) appendLine("- ${o.name}: ${o.games} партий, +${o.wins} =${o.draws} −${o.losses}, точность ${o.avgAccuracy.roundToInt()}%")
        appendLine()
        appendLine("Что приложение советует изучать:")
        for (s in r.plan) appendLine("- ${s.title}: ${s.why}")
        appendLine()
        appendLine("Сделай: 1) честный вывод, что мешает мне расти; 2) план на 14 дней по 20–30 минут в день; 3) какие дебюты оставить, а какие сменить (и на что, простое для моего уровня).")
    }

    private fun f1(x: Double?) = (((x ?: 0.0) * 10).roundToInt() / 10.0).toString()

    private fun movesUpTo(an: GameAnalysis, ply: Int): String {
        val first = an.moves.firstOrNull() ?: return ""
        return Pgn.movesText(first.fenBefore, an.moves.take(ply + 1).map { it.san })
    }

    /** Инструкция для проекта в Claude (вставляется в «Инструкции проекта»). */
    const val PROJECT_INSTRUCTIONS = """Ты — мой личный шахматный тренер. Мой рейтинг на chess.com ниже 1000 (ник zdorovya), на lichess — lulumbabocharumba1.

Как со мной работать:
- Отвечай по-русски, простыми словами, без шахматного жаргона. Если без термина не обойтись (вилка, связка), коротко объясни его.
- Я присылаю запросы из своего приложения Argus: в них есть позиция (FEN) или партия (PGN) и оценки Stockfish. Оценкам движка доверяй больше, чем своему расчёту: не придумывай варианты, которых нет в данных, а если считаешь сам — предупреди.
- Объясняй идею, а не только ходы: что угрожает, что защищает, какой план.
- В конце каждого разбора давай 1–3 правила, которые помогут мне не повторять ошибку.
- Помни мои слабые места из прошлых разборов в этом проекте и напоминай о них, если они повторяются.
- Не хвали без причины и не пиши длинно: по делу, с примерами из моей партии."""
}
