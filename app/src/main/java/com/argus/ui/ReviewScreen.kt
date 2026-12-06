package com.argus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.argus.analysis.*
import com.argus.chess.Pgn
import com.argus.chess.Position
import kotlin.math.roundToInt

@Composable
fun BackBar(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().background(C.bar).padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onBack) { Text("←", fontSize = 22.sp, color = C.text) }
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        action?.invoke()
    }
}

@Composable
private fun PlayerBar(name: String, elo: Int?, white: Boolean, accuracy: Double?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(RoundedCornerShape(4.dp)).background(if (white) Color.White else Color(0xFF1E1D1B)))
        Text(name, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp), maxLines = 1)
        elo?.let { Text(" ($it)", color = C.text2, fontSize = 14.sp) }
        Spacer(Modifier.weight(1f))
        accuracy?.let {
            Text("${it.roundToInt()}%", fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (white) Color.White else Color(0xFF1E1D1B))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                color = if (white) Color(0xFF1E1D1B) else Color.White)
        }
    }
}

@Composable
fun ReviewScreen(vm: AppViewModel, st: ReviewState) {
    val ctx = LocalContext.current
    val a = st.analysis
    var claude by remember { mutableStateOf(false) }
    val showArrowSetting = vm.repo.settings.showBestArrow

    Column(Modifier.fillMaxSize()) {
        BackBar("Разбор партии", { vm.back() }) {
            if (a != null) TextButton(onClick = { claude = true }) { Text("В Claude", color = C.green, fontWeight = FontWeight.Bold) }
        }
        if (st.analyzing) {
            Column(Modifier.fillMaxWidth().background(C.card).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("Stockfish разбирает партию… ${(st.progress * 100).roundToInt()}%", fontSize = 13.sp, color = C.text2)
                LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = C.green, trackColor = C.cardHi)
            }
        }
        st.error?.let {
            Column(Modifier.fillMaxWidth().background(C.card).padding(12.dp)) {
                Text(it, color = Color(0xFFFF7769))
                GrayButton("Повторить") { vm.analyzeGame(st) }
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val meta = st.meta
            val topWhite = st.flipped
            val topName = if (topWhite) st.game.white else st.game.black
            val botName = if (topWhite) st.game.black else st.game.white
            val topElo = if (topWhite) meta?.whiteElo else meta?.blackElo
            val botElo = if (topWhite) meta?.blackElo else meta?.whiteElo
            PlayerBar(topName, topElo, topWhite, a?.let { if (topWhite) it.white.accuracy else it.black.accuracy })

            val retry = st.retry
            val rec = vm.recordAt(st)
            val showBefore = retry == null && st.showBest && rec != null
            val pos: Position = when {
                retry != null -> retry.position
                showBefore -> Position.fromFen(rec!!.fenBefore)
                else -> st.game.positions[st.ply]
            }
            val arrows = ArrayList<Arrow>()
            var badge: Pair<Int, MoveClass>? = null
            var last: Pair<Int, Int>? = null
            if (retry == null && rec != null) {
                if (showBefore) {
                    rec.bestUci?.let { b -> Position.fromFen(rec.fenBefore).parseUci(b)?.let { arrows.add(Arrow(it.from, it.to, C.arrowBest)) } }
                    if (rec.bestUci != rec.uci) Position.fromFen(rec.fenBefore).parseUci(rec.uci)?.let { arrows.add(Arrow(it.from, it.to, C.arrowPlayed)) }
                } else {
                    val m = st.game.moves[st.ply - 1]
                    last = m.from to m.to
                    badge = m.to to rec.cls
                    // стрелка лучшего хода для слабых ходов
                    if (showArrowSetting && !rec.cls.isGood && rec.bestUci != null) {
                        Position.fromFen(rec.fenBefore).parseUci(rec.bestUci)?.let { arrows.add(Arrow(it.from, it.to, C.arrowBest)) }
                    }
                }
            } else if (retry == null && st.ply > 0) {
                val m = st.game.moves[st.ply - 1]
                last = m.from to m.to
            }

            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            val boardSize = maxWidth - 22.dp
            Row(Modifier.fillMaxWidth().height(boardSize)) {
                val sc = if (retry != null) null else a?.scores?.getOrNull(if (showBefore) st.ply - 1 else st.ply)
                EvalBar(sc, st.flipped, Modifier.padding(end = 4.dp))
                ChessBoard(
                    position = pos,
                    modifier = Modifier.size(boardSize),
                    flipped = st.flipped,
                    lastMove = last,
                    arrows = arrows,
                    badge = badge,
                    selected = retry?.selected,
                    targets = retry?.selected?.let { s -> pos.legalMoves().filter { it.from == s }.map { it.to } } ?: emptyList(),
                    onTap = if (retry != null) { sq -> retryTap(vm, retry, sq) } else null,
                    onDrag = if (retry != null) { f, t -> retry.selected = null; vm.tryMove(retry, f, t) } else null
                )
            }
            }
            PlayerBar(botName, botElo, !topWhite, a?.let { if (!topWhite) it.white.accuracy else it.black.accuracy })

            if (retry != null) RetryPanel(vm, retry, onExit = { st.retry = null })
            else if (a != null) {
                val lesson = remember(a) { OpeningCoach.find(a, st.meta?.myWhite) }
                if (st.ply == 0) {
                    lesson?.let { l ->
                        LessonCard(l, "Учи дебют", onTrain = { vm.trainLesson(l) }, onShow = { st.ply = l.error.ply + 1 }, onClose = null)
                    }
                    SummaryPanel(st, a, onReanalyze = { vm.reanalyze(st) }) { st.ply = 1 }
                } else rec?.let { r ->
                    CoachPanel(vm, st, r)
                    if (lesson != null && lesson.error.ply == r.ply && lesson.lineIndex != null) {
                        LessonCard(lesson, "Это ошибка в дебюте", onTrain = { vm.trainLesson(lesson) }, onShow = null, onClose = null)
                    }
                }
            }

            Controls(vm, st)
            if (a != null) {
                EvalGraph(a.scores, a.moves.map { it.cls }, st.ply, { st.ply = it; st.showWhy = false; st.showBest = false },
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
            MoveStrip(st)
            Spacer(Modifier.height(16.dp))
        }
    }

    if (claude && a != null) {
        val rec = vm.recordAt(st)
        val opts = ArrayList<Pair<String, () -> String>>()
        if (rec != null) opts += "Этот ход: ${fig(rec.moveNumberText + " " + rec.san)}" to { ClaudePrompts.move(st.meta, a, rec) }
        opts += "Вся партия" to {
            val h = st.game.headers.filterKeys { it in setOf("Event", "Date", "White", "Black", "Result", "WhiteElo", "BlackElo", "TimeControl", "ECO") }
            ClaudePrompts.game(st.meta, a, Pgn.build(h, st.game.startFen, st.game.sans))
        }
        ClaudeDialog(opts, { claude = false }, ctx)
    }
}

/** Карточка «Учи дебют»: где ошибка и какую линию пройти в тренажёре. */
@Composable
fun LessonCard(lesson: OpeningLesson, title: String, onTrain: () -> Unit, onShow: (() -> Unit)?, onClose: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(12.dp))
            .background(C.card).border(1.5.dp, Color(0xFFD5A47D), RoundedCornerShape(12.dp)).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ClassBadge(MoveClass.BOOK, 24.dp)
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp).weight(1f))
            onClose?.let { TextButton(onClick = it) { Text("✕", color = C.text3) } }
        }
        Text(fig(lesson.text()), fontSize = 14.sp, color = C.text, modifier = Modifier.padding(top = 6.dp), lineHeight = 20.sp)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (lesson.lineIndex != null) GreenButton("Учить дебют", Modifier.weight(1f), onClick = onTrain)
            onShow?.let { GrayButton("Показать ход", Modifier.weight(1f), onClick = it) }
        }
    }
}

private fun retryTap(vm: AppViewModel, rs: RetryState, sq: Int) {
    val p = rs.position
    val sel = rs.selected
    if (sel != null && p.legalMoves().any { it.from == sel && it.to == sq }) {
        rs.selected = null
        vm.tryMove(rs, sel, sq)
        return
    }
    rs.selected = if (p[sq] != 0 && (p[sq] > 0) == p.whiteToMove) sq else null
}

@Composable
fun RetryPanel(vm: AppViewModel, rs: RetryState, onExit: (() -> Unit)?, onNext: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(C.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (rs.verdict) {
                Verdict.BEST -> ClassBadge(MoveClass.BEST, 26.dp)
                Verdict.GOOD -> ClassBadge(MoveClass.EXCELLENT, 26.dp)
                Verdict.WRONG -> ClassBadge(MoveClass.MISTAKE, 26.dp)
                null -> {}
            }
            Text(rs.message, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp).weight(1f))
            if (rs.checking) CircularProgressIndicator(Modifier.size(18.dp), color = C.green, strokeWidth = 2.dp)
        }
        if (rs.revealed) {
            Text(fig(rs.record.explanation), color = C.text2, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val solved = rs.verdict == Verdict.BEST || rs.verdict == Verdict.GOOD
            if (!solved && !rs.revealed) GrayButton("Показать ответ", Modifier.weight(1f)) {
                rs.revealed = true
                rs.message = "Правильный ход: ${fig(rs.record.bestSan ?: "?")}"
            }
            if (solved && !rs.revealed) GrayButton("Почему?", Modifier.weight(1f)) { rs.revealed = true }
            onNext?.let { GreenButton("Дальше", Modifier.weight(1f)) { it() } }
            onExit?.let { GrayButton("Выйти", Modifier.weight(1f)) { it() } }
        }
    }
}

@Composable
private fun SummaryPanel(st: ReviewState, a: GameAnalysis, onReanalyze: (() -> Unit)? = null, onStart: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(C.card).padding(14.dp)) {
        Text("Обзор партии", fontWeight = FontWeight.Black, fontSize = 18.sp)
        a.openingName?.let { Text(it, color = C.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp)) }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Spacer(Modifier.weight(1f))
            Text(st.game.white, modifier = Modifier.width(90.dp), textAlign = TextAlign.Center, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(st.game.black, modifier = Modifier.width(90.dp), textAlign = TextAlign.Center, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Точность", modifier = Modifier.weight(1f), color = C.text2)
            Text("${a.white.accuracy.roundToInt()}", modifier = Modifier.width(90.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Black, fontSize = 22.sp)
            Text("${a.black.accuracy.roundToInt()}", modifier = Modifier.width(90.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Black, fontSize = 22.sp)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text("Рейтинг игры ≈", modifier = Modifier.weight(1f), color = C.text2)
            Text("${a.white.gameRating}", modifier = Modifier.width(90.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
            Text("${a.black.gameRating}", modifier = Modifier.width(90.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = C.cardHi)
        for (c in MoveClass.values()) {
            val w = a.white.counts[c] ?: 0
            val b = a.black.counts[c] ?: 0
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(c.ru, modifier = Modifier.weight(1f), fontSize = 14.sp, color = Color(c.color))
                Text("$w", modifier = Modifier.width(70.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Color(c.color))
                ClassBadge(c, 20.dp)
                Text("$b", modifier = Modifier.width(70.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Color(c.color))
            }
        }
        GreenButton("Начать разбор", Modifier.fillMaxWidth().padding(top = 10.dp), onClick = onStart)
        onReanalyze?.let { GrayButton("Разобрать заново", Modifier.fillMaxWidth().padding(top = 6.dp), onClick = it) }
    }
}

@Composable
private fun CoachPanel(vm: AppViewModel, st: ReviewState, rec: MoveRecord) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(C.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ClassBadge(rec.cls, 28.dp)
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text("${fig(rec.moveNumberText + " " + rec.san)} — ${rec.cls.ru.lowercase()}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(rec.cls.color))
                if (!rec.cls.isGood && rec.bestSan != null) Text("Лучше: ${fig(rec.bestSan)}", color = C.text2, fontSize = 13.sp)
            }
            Text(rec.scoreAfter.text(), fontWeight = FontWeight.Bold, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (rec.scoreAfter.winWhite() >= 50) Color.White else Color(0xFF1E1D1B)).padding(horizontal = 8.dp, vertical = 3.dp),
                color = if (rec.scoreAfter.winWhite() >= 50) Color(0xFF1E1D1B) else Color.White)
        }
        if (st.showWhy) {
            Text(fig(rec.explanation), fontSize = 14.sp, color = C.text, modifier = Modifier.padding(top = 10.dp), lineHeight = 20.sp)
            if (rec.bestLineSan.size > 1) Text("Вариант движка: ${fig(Pgn.movesText(rec.fenBefore, rec.bestLineSan.take(8)))}",
                fontSize = 12.sp, color = C.text3, modifier = Modifier.padding(top = 6.dp))
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GrayButton(if (st.showWhy) "Скрыть" else "Почему?", Modifier.weight(1f)) { st.showWhy = !st.showWhy }
            if (rec.bestUci != null && rec.bestUci != rec.uci)
                GrayButton(if (st.showBest) "К партии" else "Лучший ход", Modifier.weight(1f)) { st.showBest = !st.showBest }
            if (!rec.cls.isGood) GreenButton("Ещё раз", Modifier.weight(1f)) { vm.startRetry(st) }
        }
    }
}

@Composable
private fun Controls(vm: AppViewModel, st: ReviewState) {
    fun go(p: Int) {
        st.ply = p.coerceIn(0, st.maxPly); st.showWhy = false; st.showBest = false; st.retry = null
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GrayButton("⏮", Modifier.weight(1f)) { go(0) }
        GrayButton("◀", Modifier.weight(1.4f)) { go(st.ply - 1) }
        GrayButton("▶", Modifier.weight(1.4f)) { go(st.ply + 1) }
        GrayButton("⏭", Modifier.weight(1f)) { go(st.maxPly) }
        GrayButton("⇅", Modifier.weight(1f)) { st.flipped = !st.flipped }
    }
    val a = st.analysis
    if (a != null) {
        val mine = st.meta?.myWhite
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GrayButton("Следующая ошибка ⚑", Modifier.weight(1f)) {
                val next = a.moves.firstOrNull { it.ply + 1 > st.ply && it.cls.isError && (mine == null || it.white == mine) }
                    ?: a.moves.firstOrNull { it.cls.isError && (mine == null || it.white == mine) }
                if (next != null) go(next.ply + 1)
            }
            GrayButton("Анализ позиции", Modifier.weight(1f)) {
                vm.open(Screen.Analysis(st.game.positions[st.ply].toFen()))
            }
        }
    }
}

@Composable
private fun MoveStrip(st: ReviewState) {
    val listState = rememberLazyListState()
    LaunchedEffect(st.ply) { if (st.ply > 0) listState.animateScrollToItem((st.ply - 3).coerceAtLeast(0)) }
    val moves = st.game.sans
    val recs = st.analysis?.moves
    val start = st.game.positions[0]
    LazyRow(state = listState, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(moves) { i, san ->
            val white = if (start.whiteToMove) i % 2 == 0 else i % 2 == 1
            val num = start.fullmove + (if (start.whiteToMove) i / 2 else (i + 1) / 2)
            val label = if (white) "$num. $san" else if (i == 0) "$num… $san" else san
            val cls = recs?.getOrNull(i)?.cls
            val current = st.ply == i + 1
            Row(
                Modifier.clip(RoundedCornerShape(6.dp)).background(if (current) C.cardHi else Color.Transparent)
                    .clickable { st.ply = i + 1; st.showWhy = false; st.showBest = false; st.retry = null }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (cls != null && cls != MoveClass.BOOK && cls != MoveClass.EXCELLENT && cls != MoveClass.GOOD) {
                    ClassBadge(cls, 16.dp); Spacer(Modifier.width(3.dp))
                }
                Text(fig(label), fontSize = 14.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                    color = if (cls != null && !cls.isGood) Color(cls.color) else C.text)
            }
        }
    }
}
