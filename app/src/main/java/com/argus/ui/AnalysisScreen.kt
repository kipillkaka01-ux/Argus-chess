package com.argus.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.argus.analysis.Tactics
import com.argus.chess.*

// ======================= Доска анализа =======================

@Composable
fun AnalysisScreen(vm: AppViewModel, st: AnalysisState) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        BackBar("Анализ позиции", { vm.back() }) {
            TextButton(onClick = { copyText(ctx, st.position.toFen()); toast(ctx, "FEN скопирован") }) { Text("FEN", color = C.green) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val pos = st.position
            val ev = st.eval
            val bestArrow = ev?.best?.pv?.firstOrNull()?.let { pos.parseUci(it) }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(4.dp)) {
            val boardSize = maxWidth - 22.dp
            Row(Modifier.fillMaxWidth().height(boardSize)) {
                EvalBar(if (st.engineOn) ev?.best?.score else null, st.flipped, Modifier.padding(end = 4.dp))
                ChessBoard(
                    position = pos,
                    modifier = Modifier.size(boardSize),
                    flipped = st.flipped,
                    lastMove = st.lastMove,
                    selected = st.selected,
                    targets = st.selected?.let { s -> pos.legalMoves().filter { it.from == s }.map { it.to } } ?: emptyList(),
                    arrows = if (st.engineOn && bestArrow != null) listOf(Arrow(bestArrow.from, bestArrow.to, C.arrowBest)) else emptyList(),
                    onTap = { sq ->
                        val sel = st.selected
                        if (sel != null && pos.legalMoves().any { it.from == sel && it.to == sq }) vm.analysisMove(st, sel, sq)
                        else st.selected = if (pos[sq] != 0 && (pos[sq] > 0) == pos.whiteToMove) sq else null
                    },
                    onDrag = { f, t -> vm.analysisMove(st, f, t) }
                )
            }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GrayButton("◀ Назад", Modifier.weight(1f), enabled = st.history.isNotEmpty()) { vm.analysisUndo(st) }
                GrayButton("⇅", Modifier.weight(0.6f)) { st.flipped = !st.flipped }
                GrayButton(if (st.engineOn) "Движок: вкл" else "Движок: выкл", Modifier.weight(1.2f)) {
                    st.engineOn = !st.engineOn
                    if (st.engineOn) vm.runEngine(st) else { st.job?.cancel(); st.eval = null }
                }
            }
            Column(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(12.dp)).background(C.card).padding(12.dp)) {
                when {
                    pos.isCheckmate() -> Text("Мат!", fontWeight = FontWeight.Bold)
                    pos.isStalemate() -> Text("Пат — ничья.", fontWeight = FontWeight.Bold)
                    !st.engineOn -> Text("Движок выключен", color = C.text2)
                    ev == null || ev.lines.isEmpty() -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = C.green, strokeWidth = 2.dp)
                        Text("  Stockfish думает…", color = C.text2)
                    }
                    else -> {
                        val e = ev!!
                        Text("Глубина ${e.depth}", color = C.text3, fontSize = 12.sp)
                        for (line in e.lines) {
                            val sans = Tactics.lineSan(pos, line.pv, 10)
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                                Text(line.score.text(), fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                    modifier = Modifier.width(56.dp).clip(RoundedCornerShape(4.dp))
                                        .background(if (line.score.winWhite() >= 50) Color.White else Color(0xFF1E1D1B)).padding(horizontal = 4.dp, vertical = 2.dp),
                                    color = if (line.score.winWhite() >= 50) Color(0xFF1E1D1B) else Color.White)
                                Text(fig(Pgn.movesText(pos.toFen(), sans)), fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp), maxLines = 2)
                            }
                        }
                    }
                }
            }
            ExplorerPanel(vm, st)
            if (st.sans.isNotEmpty()) {
                val startFen = (st.history.firstOrNull() ?: pos).toFen()
                Text(fig(Pgn.movesText(startFen, st.sans)), color = C.text2, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
}

@Composable
private fun ExplorerPanel(vm: AppViewModel, st: AnalysisState) {
    val hasToken = vm.repo.settings.lichessToken.isNotBlank()
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(C.card).padding(12.dp)) {
        Text("База партий lichess (рейтинг 1000–1800)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        val ex = st.explorer
        when {
            !hasToken -> Text("Чтобы видеть, как часто играют каждый ход и с каким результатом, добавь токен lichess: Настройки → База партий lichess.",
                color = C.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            st.position.fullmove > 25 -> Text("База показывает только дебют и начало миттельшпиля.", color = C.text2, fontSize = 12.sp)
            st.explorerError != null -> Text(st.explorerError ?: "", color = Color(0xFFFF7769), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            ex == null -> Text("Загружаю…", color = C.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            ex.moves.isEmpty() -> Text("Таких партий в базе нет.", color = C.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            else -> {
                ex.opening?.let { Text(com.argus.chess.OpeningNames.ru(it), color = C.green, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp)) }
                for (m in ex.moves) {
                    val t = m.total.coerceAtLeast(1)
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            st.position.parseUci(m.uci)?.let { mv -> vm.analysisMove(st, mv.from, mv.to) }
                        }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(fig(m.san), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.width(56.dp))
                        Text("${m.total * 100 / ex.total.coerceAtLeast(1)}%", fontSize = 12.sp, color = C.text2, modifier = Modifier.width(40.dp))
                        Row(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(3.dp))) {
                            if (m.white > 0) Box(Modifier.weight(m.white.toFloat() / t).fillMaxHeight().background(Color(0xFFF0F0F0)))
                            if (m.draws > 0) Box(Modifier.weight(m.draws.toFloat() / t).fillMaxHeight().background(Color(0xFF8B8987)))
                            if (m.black > 0) Box(Modifier.weight(m.black.toFloat() / t).fillMaxHeight().background(Color(0xFF1E1D1B)))
                        }
                        Text(compact(m.total), fontSize = 11.sp, color = C.text3, modifier = Modifier.width(48.dp).padding(start = 6.dp))
                    }
                }
                Text("Полоска: победы белых · ничьи · победы чёрных. Нажми на ход, чтобы сыграть его.", color = C.text3, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

private fun compact(n: Int): String = when {
    n >= 1_000_000 -> "${n / 1_000_000}M"
    n >= 1000 -> "${n / 1000}k"
    else -> "$n"
}

// ======================= Редактор позиции =======================


@Composable
fun EditorScreen(vm: AppViewModel, e: EditorState) {
    val pieces = piecePainters()
    Column(Modifier.fillMaxSize()) {
        BackBar("Расставить позицию", { vm.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val pos = Position(e.board.toIntArray(), e.whiteToMove, 0, -1, 0, 1)
            ChessBoard(
                position = pos,
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                onTap = { sq ->
                    val cur = e.board[sq]
                    e.board[sq] = if (cur == e.piece) 0 else e.piece
                }
            )
            Text("Выбери фигуру и нажимай на клетки. Повторное нажатие убирает фигуру.", color = C.text2, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp))
            for (white in listOf(true, false)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (t in KING downTo PAWN) {
                        val code = if (white) t else -t
                        val sel = e.piece == code
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp))
                                .background(if (sel) C.green else C.cardHi)
                                .clickable { e.piece = code },
                            contentAlignment = Alignment.Center
                        ) {
                            pieces[code]?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize().padding(4.dp)) }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GrayButton("Очистить", Modifier.weight(1f)) { for (i in 0 until 64) e.board[i] = 0 }
                GrayButton("Начальная", Modifier.weight(1f)) {
                    val b = Position.start().board
                    for (i in 0 until 64) e.board[i] = b[i]
                    e.castling = 15
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ход:", modifier = Modifier.padding(end = 8.dp))
                FilterChip(selected = e.whiteToMove, onClick = { e.whiteToMove = true }, label = { Text("белых") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = C.green, selectedLabelColor = Color.White))
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = !e.whiteToMove, onClick = { e.whiteToMove = false }, label = { Text("чёрных") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = C.green, selectedLabelColor = Color.White))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to "Б: O-O", 2 to "Б: O-O-O", 4 to "Ч: O-O", 8 to "Ч: O-O-O").forEach { (bit, label) ->
                    val on = e.castling and bit != 0
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).border(1.dp, if (on) C.green else C.cardHi, RoundedCornerShape(8.dp))
                            .clickable { e.castling = e.castling xor bit }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(label, fontSize = 12.sp, color = if (on) C.green else C.text3) }
                }
            }
            e.error?.let { Text(it, color = Color(0xFFFF7769), modifier = Modifier.padding(12.dp)) }
            GreenButton("Анализировать", Modifier.fillMaxWidth().padding(12.dp)) {
                vm.editorFen(e)?.let { fen ->
                    vm.back()
                    vm.open(Screen.Analysis(fen))
                }
            }
        }
    }
}
