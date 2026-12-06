package com.argus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.argus.analysis.ClaudePrompts
import com.argus.analysis.GameMeta
import com.argus.engine.AnalysisDepth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(vm: AppViewModel) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (vm.tab) {
                0 -> GamesTab(vm)
                1 -> ReportTab(vm)
                2 -> TrainingTab(vm)
                else -> SettingsTab(vm)
            }
        }
        NavigationBar(containerColor = C.bar) {
            val items = listOf("♞" to "Партии", "▤" to "Отчёт", "✦" to "Тренировка", "≡" to "Настройки")
            items.forEachIndexed { i, (icon, label) ->
                NavigationBarItem(
                    selected = vm.tab == i,
                    onClick = { vm.tab = i },
                    icon = { Text(icon, fontSize = 22.sp) },
                    label = { Text(label, fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = C.green, selectedTextColor = C.green, indicatorColor = C.cardHi,
                        unselectedIconColor = C.text2, unselectedTextColor = C.text2
                    )
                )
            }
        }
    }
}

@Composable
private fun TopTitle(title: String, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().background(C.bar).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontWeight = FontWeight.Black, fontSize = 22.sp, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun MessageCard(text: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(10.dp)).background(C.cardHi).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = onClose) { Text("OK", color = C.green) }
    }
}

// ======================= Партии =======================

@Composable
private fun GamesTab(vm: AppViewModel) {
    val games by vm.repo.games.collectAsStateWithLifecycle()
    val analyzed by vm.repo.analyzed.collectAsStateWithLifecycle()
    var filter by remember { mutableIntStateOf(0) }
    var pgnDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopTitle("Argus") {
            if (vm.syncing) CircularProgressIndicator(Modifier.size(22.dp), color = C.green, strokeWidth = 2.dp)
            else TextButton(onClick = { vm.sync() }) { Text("⟳ Обновить", color = C.green, fontWeight = FontWeight.Bold) }
        }
        vm.syncMessage?.let { MessageCard(it) { vm.syncMessage = null } }
        vm.lastLesson?.let { (meta, lesson) ->
            LessonCard(
                lesson, "Последняя партия против ${meta.opponent}",
                onTrain = { vm.trainLesson(lesson) },
                onShow = { vm.open(Screen.Review(meta.id)) },
                onClose = { vm.dismissLesson() }
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GrayButton("+ Вставить PGN", Modifier.weight(1f)) { pgnDialog = true }
            GrayButton("♟ Расставить позицию", Modifier.weight(1f)) { vm.open(Screen.Editor) }
        }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Все", "chess.com", "lichess", "PGN").forEachIndexed { i, l ->
                FilterChip(
                    selected = filter == i, onClick = { filter = i }, label = { Text(l, fontSize = 13.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = C.green, selectedLabelColor = Color.White)
                )
            }
        }
        val shown = games.filter {
            when (filter) { 1 -> it.source == "chess.com"; 2 -> it.source == "lichess"; 3 -> it.source == "pgn"; else -> true }
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (vm.syncing) "Загружаю партии…" else "Партий пока нет. Проверь ники в «Настройках» и нажми «Обновить».",
                    color = C.text2
                )
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = { it.id }) { g -> GameRow(vm, g, g.id in analyzed) }
            }
        }
    }
    if (pgnDialog) PgnDialog(onDismiss = { pgnDialog = false }) { text -> if (vm.addPgn(text)) pgnDialog = false }
}

private val dateFmt = SimpleDateFormat("d MMM, HH:mm", Locale("ru"))

@Composable
private fun GameRow(vm: AppViewModel, g: GameMeta, analyzed: Boolean) {
    val acc = remember(g.id, analyzed) {
        if (!analyzed || g.myWhite == null) null
        else vm.repo.analysis(g.id)?.let { if (g.myWhite) it.white.accuracy else it.black.accuracy }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.card)
            .clickable { vm.open(Screen.Review(g.id)) }.height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(resultColor(g.myResult)))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
            val title = if (g.myWhite != null) "против ${g.opponent}${g.opponentElo?.let { " ($it)" } ?: ""}"
            else "${g.white} — ${g.black}"
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val color = when (g.myWhite) { true -> "белыми"; false -> "чёрными"; else -> "" }
            val line2 = listOf(timeClassRu(g.timeClass), color, g.source, dateFmt.format(Date(g.endTime))).filter { it.isNotBlank() }.joinToString(" · ")
            Text(line2, color = C.text2, fontSize = 12.sp, maxLines = 1)
            g.openingHeader?.let { Text(it, color = C.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Column(Modifier.padding(end = 12.dp), horizontalAlignment = Alignment.End) {
            Text(
                when (g.myResult) { 1 -> "Победа"; -1 -> "Поражение"; 0 -> "Ничья"; else -> g.result },
                color = resultColor(g.myResult), fontWeight = FontWeight.Bold, fontSize = 13.sp
            )
            if (acc != null) Text("${acc.toInt()}%", color = C.text, fontSize = 13.sp)
            else Text("не разобрана", color = C.text3, fontSize = 11.sp)
        }
    }
}

@Composable
fun PgnDialog(onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.card,
        title = { Text("Вставить PGN") },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().height(220.dp),
                placeholder = { Text("1. e4 e5 2. Nf3 …") }
            )
        },
        confirmButton = { TextButton(onClick = { onOk(text) }, enabled = text.isNotBlank()) { Text("Разобрать", color = C.green) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена", color = C.text2) } }
    )
}

// ======================= Тренировка =======================

@Composable
private fun TrainingTab(vm: AppViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopTitle("Тренировка")
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ArgusCard(Modifier.clickable { vm.open(Screen.Puzzles) }) {
                Text("Задачи из моих ошибок", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(
                    if (vm.puzzleTotal > 0) "${vm.puzzleTotal} позиций, где ты ошибся или упустил выигрыш. Найди ход, который надо было сделать."
                    else "Задач пока нет: разбери несколько своих партий или запусти отчёт по профилю.",
                    color = C.text2, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp)
                )
            }
            ArgusCard(Modifier.clickable { vm.open(Screen.Openings) }) {
                Text("Тренажёр дебютов", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Повторяй основные линии, пока не будешь играть их на автомате. Сначала — дебюты из твоих партий.",
                    color = C.text2, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
            ArgusCard(Modifier.clickable { vm.open(Screen.Analysis(com.argus.chess.Position.START_FEN)) }) {
                Text("Доска анализа", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Двигай фигуры и смотри три лучших варианта Stockfish.", color = C.text2, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

// ======================= Настройки =======================

@Composable
private fun SettingsTab(vm: AppViewModel) {
    val s = vm.repo.settings
    val ctx = LocalContext.current
    var cc by remember { mutableStateOf(s.chessComUser) }
    var li by remember { mutableStateOf(s.lichessUser) }
    var depth by remember { mutableStateOf(s.depth) }
    var bdepth by remember { mutableStateOf(s.batchDepth) }
    var rgames by remember { mutableIntStateOf(s.reportGames) }
    var arrow by remember { mutableStateOf(s.showBestArrow) }
    var token by remember { mutableStateOf(s.lichessToken) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopTitle("Настройки")
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ArgusCard {
                SectionTitle("Аккаунты")
                OutlinedTextField(cc, { cc = it; s.chessComUser = it }, label = { Text("Ник на chess.com") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(li, { li = it; s.lichessUser = it }, label = { Text("Ник на lichess") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                GrayButton("Загрузить партии") { vm.sync(); vm.tab = 0 }
            }
            ArgusCard {
                SectionTitle("Глубина разбора партии")
                DepthPicker(depth) { depth = it; s.depth = it }
                Text("Быстро — ~15–30 сек на партию, Баланс — около минуты, Глубоко — несколько минут.", color = C.text2, fontSize = 12.sp)
                SectionTitle("Глубина для отчёта по профилю")
                DepthPicker(bdepth) { bdepth = it; s.batchDepth = it }
                Text("Для отчёта по многим партиям хватает «Быстро».", color = C.text2, fontSize = 12.sp)
                SectionTitle("Партий в отчёте")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(50, 100).forEach { n ->
                        FilterChip(selected = rgames == n, onClick = { rgames = n; s.reportGames = n }, label = { Text("$n") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = C.green, selectedLabelColor = Color.White))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Показывать стрелку лучшего хода", modifier = Modifier.weight(1f))
                    Switch(arrow, { arrow = it; s.showBestArrow = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.green))
                }
            }
            ArgusCard {
                SectionTitle("База партий lichess")
                Text("Показывает на доске анализа, как часто играют каждый ход и с каким результатом (игроки 1000–1800). Lichess выдаёт базу только по личному токену — это бесплатно.",
                    color = C.text2, fontSize = 13.sp)
                Text("1) Нажми «Создать токен» и войди в lichess. 2) Ничего не отмечай, внизу нажми «Create». 3) Скопируй токен (начинается с lip_) и вставь сюда.",
                    color = C.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(token, { token = it; s.lichessToken = it }, label = { Text("Токен lichess") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                GrayButton("Создать токен") {
                    try {
                        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://lichess.org/account/oauth/token/create?description=Argus")))
                    } catch (_: Exception) { toast(ctx, "Открой lichess.org/account/oauth/token в браузере") }
                }
            }
            ArgusCard {
                SectionTitle("Проект в Claude")
                Text("Создай в Claude проект «Шахматы» и вставь в его инструкции этот текст. Потом кнопка «В Claude → В проект» будет копировать запрос, а ты вставишь его в новый чат проекта.", color = C.text2, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                GrayButton("Скопировать инструкцию проекта") { copyText(ctx, ClaudePrompts.PROJECT_INSTRUCTIONS); toast(ctx, "Инструкция скопирована") }
            }
            ArgusCard {
                SectionTitle("О приложении")
                Text("Argus 1.0. Анализ: Stockfish (GPL v3, stockfishchess.org). Партии: открытые API chess.com и lichess. Значки ходов — собственная приблизительная классификация по образцу chess.com.", color = C.text2, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun DepthPicker(value: AnalysisDepth, onChange: (AnalysisDepth) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AnalysisDepth.values().forEach { d ->
            FilterChip(selected = value == d, onClick = { onChange(d) }, label = { Text(d.ru) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = C.green, selectedLabelColor = Color.White))
        }
    }
}
