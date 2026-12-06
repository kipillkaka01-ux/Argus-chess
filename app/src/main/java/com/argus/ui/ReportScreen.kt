package com.argus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.argus.analysis.*
import com.argus.service.Batch
import kotlin.math.roundToInt

@Composable
fun ReportTab(vm: AppViewModel) {
    val ctx = LocalContext.current
    val batch by Batch.flow.collectAsStateWithLifecycle()
    var claude by remember { mutableStateOf(false) }
    LaunchedEffect(batch.running, batch.done) { vm.refreshReport() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().background(C.bar).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Отчёт по профилю", fontWeight = FontWeight.Black, fontSize = 22.sp, modifier = Modifier.weight(1f))
            if (vm.report != null) TextButton(onClick = { claude = true }) { Text("В Claude", color = C.green, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ArgusCard {
                val n = vm.repo.settings.reportGames
                if (batch.running) {
                    Text("Идёт разбор партий", fontWeight = FontWeight.Bold)
                    Text(batch.message, color = C.text2, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
                    if (batch.total > 0) LinearProgressIndicator(
                        progress = { batch.done.toFloat() / batch.total },
                        modifier = Modifier.fillMaxWidth(), color = C.green, trackColor = C.cardHi
                    ) else LinearProgressIndicator(Modifier.fillMaxWidth(), color = C.green, trackColor = C.cardHi)
                    Text("Можно закрыть приложение — разбор продолжится, прогресс виден в уведомлении.", color = C.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp))
                    GrayButton("Остановить") { Batch.stop(ctx) }
                } else {
                    Text("Разобрано твоих партий: ${vm.reportGames} из $n", fontWeight = FontWeight.Bold)
                    if (batch.message.isNotBlank()) Text(batch.message, color = C.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(8.dp))
                    GreenButton("Разобрать последние $n партий", Modifier.fillMaxWidth()) { Batch.start(ctx) }
                    Text("Уже разобранные партии пропускаются. На флагмане ~20 сек на партию.", color = C.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
            val r = vm.report
            if (r == null) {
                Text("Отчёт появится, когда будет разобрана хотя бы одна твоя партия.", color = C.text2)
            } else ReportBody(vm, r)
        }
    }
    if (claude) vm.report?.let { r ->
        ClaudeDialog(listOf("Отчёт и план тренировок" to { ClaudePrompts.report(r, vm.repo.settings.chessComUser) }), { claude = false }, ctx)
    }
}

@Composable
private fun StatBox(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(C.cardHi).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Black, fontSize = 22.sp, color = color)
        Text(label, fontSize = 12.sp, color = C.text2)
    }
}

private fun f1(x: Double) = ((x * 10).roundToInt() / 10.0).toString()

@Composable
private fun ReportBody(vm: AppViewModel, r: ProfileReport) {
    ArgusCard {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("${r.wins}", "победы", C.win, Modifier.weight(1f))
            StatBox("${r.draws}", "ничьи", C.draw, Modifier.weight(1f))
            StatBox("${r.losses}", "поражения", C.loss, Modifier.weight(1f))
            StatBox("${r.avgAccuracy.roundToInt()}%", "точность", C.text, Modifier.weight(1f))
        }
        if (r.accuracyTrend.size >= 3) {
            Text("Точность по партиям (старые → новые)", color = C.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            Sparkline(r.accuracyTrend)
        }
    }

    ArgusCard {
        SectionTitle("Что изучать в первую очередь")
        r.plan.forEachIndexed { i, s ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Text("${i + 1}. ${s.title}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = C.green)
                Text(s.why, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                Text(s.how, fontSize = 13.sp, color = C.text2, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        GrayButton("Решать задачи из ошибок") { vm.open(Screen.Puzzles) }
    }

    ArgusCard {
        SectionTitle("Ходы за партию в среднем")
        for (c in listOf(MoveClass.BRILLIANT, MoveClass.GREAT, MoveClass.BEST, MoveClass.INACCURACY, MoveClass.MISTAKE, MoveClass.MISS, MoveClass.BLUNDER)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                ClassBadge(c, 20.dp)
                Text(c.ru, modifier = Modifier.padding(start = 8.dp).weight(1f), fontSize = 14.sp)
                Text(f1(r.perGame[c] ?: 0.0), fontWeight = FontWeight.Bold, color = Color(c.color))
            }
        }
    }

    ArgusCard {
        SectionTitle("Где ты ошибаешься")
        Text("Доля ошибок, промахов и зевков среди твоих ходов", color = C.text2, fontSize = 12.sp)
        val maxRate = Phase.values().maxOf { r.errorRate(it) }.coerceAtLeast(1.0)
        for (ph in Phase.values()) {
            val rate = r.errorRate(ph)
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ph.ru, modifier = Modifier.width(110.dp), fontSize = 14.sp)
                Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(C.cardHi)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((rate / maxRate).toFloat().coerceIn(0.02f, 1f)).background(Color(0xFFFFA459)))
                }
                Text("${f1(rate)}%", modifier = Modifier.width(56.dp).padding(start = 8.dp), fontSize = 13.sp)
            }
        }
        SectionTitle("Типичные ошибки")
        val motifs = r.motifs.entries.filter { it.value > 0 }.sortedByDescending { it.value }
        if (motifs.isEmpty()) Text("Ошибок не найдено", color = C.text2)
        for ((m, c) in motifs) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(m.ru, modifier = Modifier.weight(1f), fontSize = 14.sp)
                Text("$c", fontWeight = FontWeight.Bold)
            }
        }
    }

    OpeningTable("Дебюты белыми", r.openingsWhite)
    OpeningTable("Дебюты чёрными", r.openingsBlack)
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun OpeningTable(title: String, list: List<OpeningStat>) {
    if (list.isEmpty()) return
    ArgusCard {
        SectionTitle(title)
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("Дебют", color = C.text3, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("Партий", color = C.text3, fontSize = 12.sp, modifier = Modifier.width(52.dp))
            Text("+ = −", color = C.text3, fontSize = 12.sp, modifier = Modifier.width(70.dp))
            Text("Точн.", color = C.text3, fontSize = 12.sp, modifier = Modifier.width(44.dp))
        }
        for (o in list.take(8)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(o.name, fontSize = 13.sp, maxLines = 2)
                    if (o.openingErrorsPerGame >= 0.5) Text("часто ошибаешься в дебюте", color = Color(0xFFFFA459), fontSize = 11.sp)
                }
                Text("${o.games}", modifier = Modifier.width(52.dp), fontSize = 13.sp)
                Text("${o.wins} ${o.draws} ${o.losses}", modifier = Modifier.width(70.dp), fontSize = 13.sp,
                    color = if (o.score >= 50) C.win else C.loss)
                Text("${o.avgAccuracy.roundToInt()}%", modifier = Modifier.width(44.dp), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Sparkline(values: List<Double>) {
    Canvas(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(6.dp)).background(C.cardHi)) {
        if (values.size < 2) return@Canvas
        val lo = (values.minOrNull() ?: 0.0) - 5
        val hi = (values.maxOrNull() ?: 100.0) + 5
        fun pt(i: Int) = Offset(size.width * i / (values.size - 1), size.height * (1f - ((values[i] - lo) / (hi - lo)).toFloat()))
        for (i in 1 until values.size) drawLine(C.green, pt(i - 1), pt(i), strokeWidth = 2.dp.toPx())
        // скользящее среднее по 10 партиям
        val k = 10
        if (values.size > k) {
            var prev: Offset? = null
            for (i in k - 1 until values.size) {
                val avg = values.subList(i - k + 1, i + 1).average()
                val p = Offset(size.width * i / (values.size - 1), size.height * (1f - ((avg - lo) / (hi - lo)).toFloat()))
                prev?.let { drawLine(Color.White, it, p, strokeWidth = 2.5.dp.toPx()) }
                prev = p
            }
        }
    }
}
