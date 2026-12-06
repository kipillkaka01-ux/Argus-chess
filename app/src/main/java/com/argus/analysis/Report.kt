package com.argus.analysis

import kotlin.math.roundToInt

/** Сведения о партии (откуда, кто играл, результат). */
data class GameMeta(
    val id: String,
    /** "chess.com", "lichess", "pgn", "position" */
    val source: String,
    val white: String,
    val black: String,
    val whiteElo: Int?,
    val blackElo: Int?,
    /** "1-0", "0-1", "1/2-1/2", "*" */
    val result: String,
    /** bullet / blitz / rapid / daily / classical / "" */
    val timeClass: String,
    val endTime: Long,
    /** true — я играл белыми, false — чёрными, null — не моя партия */
    val myWhite: Boolean?,
    val url: String,
    val pgn: String,
    val openingHeader: String? = null
) {
    val myResult: Int? get() = when {
        myWhite == null -> null
        result == "1/2-1/2" -> 0
        result == "1-0" -> if (myWhite) 1 else -1
        result == "0-1" -> if (myWhite) -1 else 1
        else -> null
    }
    val opponent get() = if (myWhite == false) white else black
    val opponentElo get() = if (myWhite == false) whiteElo else blackElo
    val myElo get() = if (myWhite == false) blackElo else whiteElo
}

data class OpeningStat(
    val name: String,
    val white: Boolean,
    val games: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val avgAccuracy: Double,
    /** Ошибки (ошибка/промах/зевок) в дебютной стадии на партию. */
    val openingErrorsPerGame: Double
) {
    val score get() = if (games == 0) 0.0 else (wins + draws * 0.5) / games * 100
}

data class StudyItem(val title: String, val why: String, val how: String)

data class ProfileReport(
    val games: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val avgAccuracy: Double,
    val accuracyTrend: List<Double>,
    val perGame: Map<MoveClass, Double>,
    val errorsByPhase: Map<Phase, Int>,
    val movesByPhase: Map<Phase, Int>,
    val motifs: Map<Motif, Int>,
    val openingsWhite: List<OpeningStat>,
    val openingsBlack: List<OpeningStat>,
    val plan: List<StudyItem>
) {
    fun errorRate(p: Phase): Double {
        val m = movesByPhase[p] ?: 0
        return if (m == 0) 0.0 else (errorsByPhase[p] ?: 0) * 100.0 / m
    }
}

object Report {

    fun build(items: List<Pair<GameMeta, GameAnalysis>>): ProfileReport? {
        val mine = items.filter { it.first.myWhite != null }.sortedBy { it.first.endTime }
        if (mine.isEmpty()) return null
        val myMoves = mine.flatMap { (meta, an) -> an.moves.filter { it.white == meta.myWhite } }
        val n = mine.size.toDouble()

        val perGame = MoveClass.values().associateWith { c -> myMoves.count { it.cls == c } / n }
        val errorsByPhase = Phase.values().associateWith { ph -> myMoves.count { it.phase == ph && it.cls.isError } }
        val movesByPhase = Phase.values().associateWith { ph -> myMoves.count { it.phase == ph } }
        val motifs = Motif.values().associateWith { mo -> myMoves.count { it.cls.isError && mo in it.motifs } }
        val accs = mine.map { (meta, an) -> if (meta.myWhite == true) an.white.accuracy else an.black.accuracy }

        fun openingStats(white: Boolean): List<OpeningStat> =
            mine.filter { it.first.myWhite == white }
                .groupBy { it.second.openingName ?: it.first.openingHeader ?: "Другое" }
                .map { (name, list) ->
                    val res = list.mapNotNull { it.first.myResult }
                    OpeningStat(
                        name = name, white = white, games = list.size,
                        wins = res.count { it == 1 }, draws = res.count { it == 0 }, losses = res.count { it == -1 },
                        avgAccuracy = list.map { (m, a) -> if (m.myWhite == true) a.white.accuracy else a.black.accuracy }.average(),
                        openingErrorsPerGame = list.sumOf { (m, a) ->
                            a.moves.count { it.white == m.myWhite && it.phase == Phase.OPENING && it.cls.isError }
                        }.toDouble() / list.size
                    )
                }.sortedByDescending { it.games }

        val ow = openingStats(true)
        val ob = openingStats(false)
        val results = mine.mapNotNull { it.first.myResult }
        val report = ProfileReport(
            games = mine.size,
            wins = results.count { it == 1 }, draws = results.count { it == 0 }, losses = results.count { it == -1 },
            avgAccuracy = accs.average(),
            accuracyTrend = accs,
            perGame = perGame,
            errorsByPhase = errorsByPhase,
            movesByPhase = movesByPhase,
            motifs = motifs,
            openingsWhite = ow,
            openingsBlack = ob,
            plan = emptyList()
        )
        return report.copy(plan = plan(report))
    }

    private fun f1(x: Double) = ((x * 10).roundToInt() / 10.0).toString()

    /** План обучения: темы по убыванию важности. */
    fun plan(r: ProfileReport): List<StudyItem> {
        val g = r.games.toDouble()
        val candidates = ArrayList<Pair<Double, StudyItem>>()
        val hanging = r.motifs[Motif.HANGING_PIECE] ?: 0
        if (hanging > 0) candidates += hanging * 3.0 to StudyItem(
            "Не оставлять фигуры под боем",
            "В $hanging случаях фигура осталась без защиты и её просто забрали (≈${f1(hanging / g)} за партию). На твоём уровне это главная причина поражений.",
            "Перед каждым ходом задай себе 2 вопроса: «Что атакует ход соперника?» и «Не останется ли моя фигура без защиты?». Решай задачи из своих ошибок в разделе «Тренировка»."
        )
        val forks = (r.motifs[Motif.ALLOWED_FORK] ?: 0) + (r.motifs[Motif.MISSED_FORK] ?: 0)
        if (forks > 0) candidates += forks * 2.5 to StudyItem(
            "Вилки (двойной удар)",
            "Вилки встречались $forks раз: ты их пропускал(а) у соперника или не видел(а) свои.",
            "Ищи позиции, где конь или ферзь может напасть на две фигуры сразу. Особенно опасен конь рядом с королём и ферзём."
        )
        val captures = r.motifs[Motif.MISSED_CAPTURE] ?: 0
        if (captures > 0) candidates += captures * 2.0 to StudyItem(
            "Забирать то, что отдают",
            "$captures раз соперник оставлял фигуру без защиты, а ты её не забрал(а).",
            "Каждый ход проверяй все взятия: «Какие фигуры соперника можно забрать бесплатно?»"
        )
        val mates = (r.motifs[Motif.ALLOWED_MATE] ?: 0) + (r.motifs[Motif.MISSED_MATE] ?: 0)
        if (mates > 0) candidates += mates * 3.0 to StudyItem(
            "Матовые атаки и защита короля",
            "Мат пропущен $mates раз (свой или соперника).",
            "Выучи базовые маты (линейный, на последней горизонтали, «детский»). Следи за слабыми полями f2/f7 и последней горизонталью."
        )
        val worstOpening = (r.openingsWhite + r.openingsBlack).filter { it.games >= 3 }
            .maxByOrNull { it.losses * 2 + it.openingErrorsPerGame * it.games }
        if (worstOpening != null && (worstOpening.score < 45 || worstOpening.openingErrorsPerGame >= 0.5)) {
            candidates += (worstOpening.losses * 1.5 + worstOpening.openingErrorsPerGame * 4) to StudyItem(
                "Дебют: ${worstOpening.name} (${if (worstOpening.white) "белыми" else "чёрными"})",
                "${worstOpening.games} партий, результат ${f1(worstOpening.score)}%, ошибок в дебюте ${f1(worstOpening.openingErrorsPerGame)} за партию.",
                "Пройди эту линию в «Тренажёре дебютов» 5–10 раз, пока не будешь играть первые ходы на автомате. Главное — идеи: центр, развитие, рокировка."
            )
        }
        val endRate = r.errorRate(Phase.ENDGAME)
        val midRate = r.errorRate(Phase.MIDDLEGAME)
        if ((r.movesByPhase[Phase.ENDGAME] ?: 0) >= 20 && endRate > midRate * 1.2) candidates += endRate * 2 to StudyItem(
            "Эндшпиль",
            "В эндшпиле ты ошибаешься чаще (${f1(endRate)}% ходов против ${f1(midRate)}% в середине партии).",
            "Выучи основы: король — активная фигура, проходная пешка, оппозиция, мат ладьёй."
        )
        val positional = r.motifs[Motif.POSITIONAL] ?: 0
        if (positional > 0) candidates += positional * 1.0 to StudyItem(
            "План и безопасность в спокойных позициях",
            "$positional ошибок без явной тактики: ход просто ухудшал позицию.",
            "Когда нет тактики, улучшай худшую фигуру, занимай центр и не делай лишних ходов пешками перед своим королём."
        )
        if (candidates.isEmpty()) candidates += 1.0 to StudyItem(
            "Закрепить результат",
            "Серьёзных повторяющихся ошибок не найдено.",
            "Разбирай каждую проигранную партию и решай задачи из своих ошибок."
        )
        return candidates.sortedByDescending { it.first }.take(5).map { it.second }
    }
}
