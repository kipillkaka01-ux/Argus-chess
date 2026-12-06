package com.argus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.argus.chess.Openings
import com.argus.chess.Pgn
import com.argus.chess.Position

// ======================= Задачи из ошибок =======================

@Composable
fun PuzzleScreen(vm: AppViewModel, ps: PuzzleState) {
    val pz = ps.current
    Column(Modifier.fillMaxSize()) {
        BackBar(if (pz != null) "Задача ${ps.index + 1} из ${ps.list.size}" else "Задачи", { vm.back() })
        if (pz == null) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Задач пока нет. Разбери свои партии — каждая ошибка станет задачей.", color = C.text2)
            }
            return@Column
        }
        val rs = ps.retry ?: return@Column
        val rec = pz.record
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text("Найди лучший ход за ${if (rec.white) "белых" else "чёрных"}", fontWeight = FontWeight.Black, fontSize = 18.sp)
                Text(
                    "Партия против ${pz.meta.opponent}, ход ${rec.moveNumberText.trimEnd('.', '…')}. В партии было ${fig(rec.san)} — ${rec.cls.ru.lowercase()}.",
                    color = C.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp)
                )
            }
            val pos = rs.position
            ChessBoard(
                position = pos,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                flipped = !rec.white,
                selected = rs.selected,
                targets = rs.selected?.let { s -> pos.legalMoves().filter { it.from == s }.map { it.to } } ?: emptyList(),
                arrows = if (rs.revealed && rs.verdict != Verdict.BEST && rs.verdict != Verdict.GOOD)
                    listOfNotNull(rec.bestUci?.let { Position.fromFen(rec.fenBefore).parseUci(it) }?.let { Arrow(it.from, it.to, C.arrowBest) })
                else emptyList(),
                onTap = { sq -> puzzleTap(vm, rs, sq) { vm.markSolved(pz.id) } },
                onDrag = { f, t -> rs.selected = null; vm.tryMove(rs, f, t) { vm.markSolved(pz.id) } }
            )
            RetryPanel(vm, rs, onExit = null, onNext = if (ps.index + 1 < ps.list.size) ({ vm.nextPuzzle(ps) }) else null)
        }
    }
}

private fun puzzleTap(vm: AppViewModel, rs: RetryState, sq: Int, onSolved: () -> Unit) {
    val p = rs.position
    val sel = rs.selected
    if (sel != null && p.legalMoves().any { it.from == sel && it.to == sq }) {
        rs.selected = null
        vm.tryMove(rs, sel, sq, onSolved)
        return
    }
    rs.selected = if (p[sq] != 0 && (p[sq] > 0) == p.whiteToMove) sq else null
}

// ======================= Тренажёр дебютов =======================

@Composable
fun OpeningListScreen(vm: AppViewModel) {
    val lines = remember(vm.dbReady) { Openings.trainerLines() }
    val mine = vm.myOpenings
    var query by remember { mutableStateOf("") }
    val ordered = remember(lines, mine, query) {
        val q = query.trim().lowercase()
        lines.withIndex()
            .filter { (_, l) -> q.isEmpty() || l.name.lowercase().contains(q) }
            .sortedByDescending { (_, l) -> mine[l.name]?.let { it.first + it.second } ?: 0 }
    }
    Column(Modifier.fillMaxSize()) {
        BackBar("Тренажёр дебютов", { vm.back() })
        OutlinedTextField(
            query, { query = it }, singleLine = true,
            placeholder = { Text("Поиск: сицилианская, лондонская, Najdorf…") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
        )
        Text("Линий в базе: ${lines.size}" + if (!vm.dbReady) " (база ещё загружается)" else "", color = C.text3, fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp))
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ordered, key = { it.index }) { (idx, line) ->
                val cnt = mine[line.name]
                ArgusCard {
                    Text(line.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(fig(Pgn.movesText(Position.START_FEN, line.sans)), color = C.text2, fontSize = 12.sp, maxLines = 2,
                        modifier = Modifier.padding(top = 2.dp))
                    if (cnt != null) Text("В твоих партиях: белыми ${cnt.first}, чёрными ${cnt.second}", color = C.green, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GrayButton("За белых", Modifier.weight(1f)) { vm.open(Screen.Trainer(idx, true)) }
                        GrayButton("За чёрных", Modifier.weight(1f)) { vm.open(Screen.Trainer(idx, false)) }
                    }
                }
            }
        }
    }
}

@Composable
fun TrainerScreen(vm: AppViewModel, t: TrainerState) {
    Column(Modifier.fillMaxSize()) {
        BackBar(t.line.name, { vm.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val total = t.line.sans.size
            Text("Ход ${minOf(t.plies, total)} из $total · ошибок: ${t.mistakes}", color = C.text2, fontSize = 13.sp,
                modifier = Modifier.padding(12.dp))
            val pos = t.position
            ChessBoard(
                position = pos,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                flipped = !t.asWhite,
                lastMove = t.lastMove,
                selected = t.selected,
                targets = t.selected?.let { s -> pos.legalMoves().filter { it.from == s }.map { it.to } } ?: emptyList(),
                arrows = listOfNotNull(t.hint?.let { Arrow(it.from, it.to, C.arrowBest) }),
                onTap = { sq ->
                    val sel = t.selected
                    if (sel != null && pos.legalMoves().any { it.from == sel && it.to == sq }) {
                        t.selected = null; vm.trainerMove(t, sel, sq)
                    } else t.selected = if (pos[sq] != 0 && (pos[sq] > 0) == pos.whiteToMove) sq else null
                },
                onDrag = { f, to -> t.selected = null; vm.trainerMove(t, f, to) }
            )
            Column(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(12.dp)).background(C.card).padding(14.dp)) {
                Text(t.message, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(fig(Pgn.movesText(Position.START_FEN, t.line.sans.take(t.plies))), color = C.text2, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!t.finished) GrayButton("Подсказка", Modifier.weight(1f)) {
                        val san = t.line.sans.getOrNull(t.plies)
                        t.hint = san?.let { t.position.parseSan(it) }
                    }
                    GreenButton("Заново", Modifier.weight(1f)) { vm.restartTrainer(t) }
                }
            }
        }
    }
}
