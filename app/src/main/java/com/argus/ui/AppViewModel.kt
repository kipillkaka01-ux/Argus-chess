package com.argus.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.argus.analysis.*
import com.argus.chess.*
import com.argus.data.ExplorerResult
import com.argus.data.LichessExplorer
import com.argus.data.OpeningDb
import com.argus.data.Repo
import com.argus.engine.AnalysisDepth
import com.argus.engine.EngineManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

sealed class Screen {
    data object Home : Screen()
    data class Review(val gameId: String) : Screen()
    data object Puzzles : Screen()
    data object Openings : Screen()
    data class Trainer(val lineIndex: Int, val asWhite: Boolean) : Screen()
    data class Analysis(val fen: String) : Screen()
    data object Editor : Screen()
}

/** Итог проверки хода в режимах «Попробуй ещё раз» и «Задачи». */
enum class Verdict { BEST, GOOD, WRONG }

class ReviewState(val meta: GameMeta?, val game: ParsedGame) {
    var analysis by mutableStateOf<GameAnalysis?>(null)
    var analyzing by mutableStateOf(false)
    var progress by mutableStateOf(0f)
    var error by mutableStateOf<String?>(null)
    /** Номер позиции: 0 — начальная, i — после i-го хода. */
    var ply by mutableIntStateOf(0)
    var flipped by mutableStateOf(meta?.myWhite == false)
    var showWhy by mutableStateOf(false)
    var showBest by mutableStateOf(false)
    var retry by mutableStateOf<RetryState?>(null)
    var job: Job? = null
    val maxPly get() = game.moves.size
}

class RetryState(val record: MoveRecord) {
    var position by mutableStateOf(Position.fromFen(record.fenBefore))
    var selected by mutableStateOf<Int?>(null)
    var message by mutableStateOf("Найди ход лучше, чем ${fig(record.san)}")
    var verdict by mutableStateOf<Verdict?>(null)
    var checking by mutableStateOf(false)
    var tries by mutableIntStateOf(0)
    var revealed by mutableStateOf(false)
}

class Puzzle(val id: String, val meta: GameMeta, val record: MoveRecord)

class PuzzleState(val list: List<Puzzle>) {
    var index by mutableIntStateOf(0)
    var retry by mutableStateOf<RetryState?>(list.firstOrNull()?.let { RetryState(it.record) })
    val current get() = list.getOrNull(index)
}

class TrainerState(val line: Openings.Line, val asWhite: Boolean) {
    var plies by mutableIntStateOf(0)
    var position by mutableStateOf(Position.start())
    var lastMove by mutableStateOf<Pair<Int, Int>?>(null)
    var selected by mutableStateOf<Int?>(null)
    var message by mutableStateOf("")
    var mistakes by mutableIntStateOf(0)
    var hint by mutableStateOf<Move?>(null)
    val finished get() = plies >= line.sans.size
}

class AnalysisState(start: Position) {
    var position by mutableStateOf(start)
    val history = mutableStateListOf<Position>()
    val sans = mutableStateListOf<String>()
    var lastMove by mutableStateOf<Pair<Int, Int>?>(null)
    var selected by mutableStateOf<Int?>(null)
    var eval by mutableStateOf<PositionEval?>(null)
    var explorer by mutableStateOf<ExplorerResult?>(null)
    var explorerError by mutableStateOf<String?>(null)
    var explorerJob: Job? = null
    var engineOn by mutableStateOf(true)
    var flipped by mutableStateOf(!start.whiteToMove)
    var job: Job? = null
}

class EditorState {
    val board = mutableStateListOf<Int>().apply { addAll(Position.start().board.toList()) }
    var piece by mutableIntStateOf(1)
    var whiteToMove by mutableStateOf(true)
    var castling by mutableIntStateOf(15)
    var error by mutableStateOf<String?>(null)
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val repo = Repo.get(app)
    private val engine get() = EngineManager.ui(getApplication())

    val stack = mutableStateListOf<Screen>(Screen.Home)
    var tab by mutableIntStateOf(0)

    var syncing by mutableStateOf(false)
    var syncMessage by mutableStateOf<String?>(null)

    var review by mutableStateOf<ReviewState?>(null)
    var puzzles by mutableStateOf<PuzzleState?>(null)
    var trainer by mutableStateOf<TrainerState?>(null)
    var analysis by mutableStateOf<AnalysisState?>(null)
    var editor by mutableStateOf<EditorState?>(null)

    var report by mutableStateOf<ProfileReport?>(null)
    var reportGames by mutableIntStateOf(0)
    var puzzleTotal by mutableIntStateOf(0)

    /** Совет «учи дебют» по последней партии. */
    var lastLesson by mutableStateOf<Pair<GameMeta, OpeningLesson>?>(null)

    /** Мои дебюты по партиям: название → (белыми, чёрными). */
    var myOpenings by mutableStateOf<Map<String, Pair<Int, Int>>>(emptyMap())
    var dbReady by mutableStateOf(false)

    init {
        viewModelScope.launch(Dispatchers.Default) {
            OpeningDb.ensureLoaded(getApplication())
            dbReady = true
        }
        sync()
        refreshReport()
    }

    // ---------- навигация ----------

    fun open(s: Screen) {
        stack.add(s)
        when (s) {
            is Screen.Review -> openGame(s.gameId)
            is Screen.Puzzles -> buildPuzzles()
            is Screen.Trainer -> startTrainer(s.lineIndex, s.asWhite)
            is Screen.Analysis -> startAnalysis(s.fen)
            is Screen.Editor -> editor = EditorState()
            else -> {}
        }
    }

    fun back(): Boolean {
        if (stack.size > 1) {
            val top = stack.removeAt(stack.lastIndex)
            when (top) {
                is Screen.Review -> { review?.job?.cancel(); review = null }
                is Screen.Analysis -> { analysis?.job?.cancel(); analysis = null }
                is Screen.Trainer -> trainer = null
                is Screen.Puzzles -> puzzles = null
                else -> {}
            }
            // вернулись к разбору — ничего не пересоздаём
            return true
        }
        if (tab != 0) { tab = 0; return true }
        return false
    }

    // ---------- синхронизация ----------

    fun sync() {
        if (syncing) return
        syncing = true
        viewModelScope.launch {
            val (n, err) = repo.sync()
            syncing = false
            checkLatestGame()
            syncMessage = when {
                err != null && n == 0 -> err
                err != null -> "Новых партий: $n\n$err"
                n > 0 -> "Новых партий: $n"
                else -> null
            }
        }
    }

    // ---------- совет по дебюту после партии ----------

    /** Разбирает последнюю мою партию (если ещё не разобрана) и ищет ошибки в дебюте. */
    fun checkLatestGame() {
        viewModelScope.launch {
            val meta = repo.games.value.firstOrNull { it.myWhite != null } ?: return@launch
            if (meta.id in repo.settings.dismissedLessons) return@launch
            val saved = withContext(Dispatchers.IO) { repo.analysis(meta.id) }
            val a = saved ?: try {
                val parsed = withContext(Dispatchers.Default) { Pgn.parse(meta.pgn) }
                val res = EngineManager.batch(getApplication()).analyzeGame(parsed, meta.id, AnalysisDepth.FAST) { _, _ -> }
                withContext(Dispatchers.IO) { repo.saveAnalysis(res) }
                refreshReport()
                res
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch
            }
            val lesson = OpeningCoach.find(a, meta.myWhite) ?: return@launch
            lastLesson = meta to lesson
        }
    }

    fun dismissLesson() {
        val l = lastLesson ?: return
        repo.settings.dismissedLessons = repo.settings.dismissedLessons + l.first.id
        lastLesson = null
    }

    fun trainLesson(l: OpeningLesson) {
        val idx = l.lineIndex ?: return
        open(Screen.Trainer(idx, l.asWhite))
    }

    // ---------- разбор партии ----------

    private fun openGame(id: String) {
        val meta = repo.game(id) ?: run { stack.removeAt(stack.lastIndex); return }
        val parsed = try { Pgn.parse(meta.pgn) } catch (e: Exception) {
            syncMessage = "Не удалось прочитать партию: ${e.message}"; stack.removeAt(stack.lastIndex); return
        }
        val st = ReviewState(meta, parsed)
        review = st
        val saved = repo.analysis(id)
        if (saved != null && saved.moves.size == parsed.moves.size) st.analysis = saved
        else analyzeGame(st)
    }

    fun analyzeGame(st: ReviewState) {
        st.job?.cancel()
        st.analyzing = true
        st.error = null
        st.job = viewModelScope.launch {
            try {
                val id = st.meta?.id ?: "temp"
                val a = engine.analyzeGame(st.game, id, repo.settings.depth) { done, total ->
                    st.progress = done.toFloat() / total
                }
                if (st.meta != null) withContext(Dispatchers.IO) { repo.saveAnalysis(a) }
                st.analysis = a
                refreshReport()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                st.error = e.message ?: "Ошибка анализа"
            } finally {
                st.analyzing = false
            }
        }
    }

    fun reanalyze(st: ReviewState) {
        st.meta?.let { repo.forgetAnalysis(it.id) }
        st.analysis = null
        st.ply = 0
        st.retry = null
        analyzeGame(st)
    }

    fun recordAt(st: ReviewState): MoveRecord? = if (st.ply > 0) st.analysis?.moves?.getOrNull(st.ply - 1) else null

    fun startRetry(st: ReviewState) {
        val rec = recordAt(st) ?: return
        st.retry = RetryState(rec)
    }

    /** Проверка хода игрока: лучший, тоже хороший или нет. */
    fun tryMove(rs: RetryState, from: Int, to: Int, onSolved: () -> Unit = {}) {
        if (rs.checking || rs.verdict == Verdict.BEST || rs.verdict == Verdict.GOOD) return
        val p = rs.position
        val legal = p.legalMoves().filter { it.from == from && it.to == to }
        val m = legal.firstOrNull { it.promo == 0 || it.promo == QUEEN } ?: return
        val rec = rs.record
        rs.tries++
        if (m.uci() == rec.bestUci) {
            rs.verdict = Verdict.BEST
            rs.message = "Верно! ${fig(p.san(m))} — лучший ход."
            rs.position = p.play(m)
            onSolved()
            return
        }
        if (m.uci() == rec.uci) {
            rs.message = "Это ход из партии — он был слабее. Попробуй другой."
            rs.verdict = Verdict.WRONG
            return
        }
        rs.checking = true
        rs.message = "Проверяю ход…"
        viewModelScope.launch {
            try {
                val after = p.play(m)
                val win = if (after.isCheckmate()) 100.0 else {
                    val ev = engine.use { it.analyze(after.toFen(), 12, 1, 1200) }
                    (ev.best?.score ?: Score(0)).winFor(rec.white)
                }
                val loss = rec.winBefore - win
                if (loss < 4) {
                    rs.verdict = Verdict.GOOD
                    rs.message = "Тоже сильный ход: ${fig(p.san(m))}! Движок предлагал ${fig(rec.bestSan ?: "")}."
                    rs.position = after
                    onSolved()
                } else {
                    rs.verdict = Verdict.WRONG
                    rs.message = "${fig(p.san(m))} — не то. Попробуй ещё раз."
                }
            } catch (e: Exception) {
                rs.message = "Не удалось проверить: ${e.message}"
            } finally {
                rs.checking = false
            }
        }
    }

    // ---------- задачи из ошибок ----------

    private fun buildPuzzles() {
        val solved = repo.settings.solvedPuzzles
        val list = repo.analyzedMine(500).flatMap { (meta, a) ->
            a.moves.filter { it.white == meta.myWhite && it.cls.isError && it.bestUci != null }
                .map { Puzzle(meta.id + "#" + it.ply, meta, it) }
        }
        val ordered = list.filter { it.id !in solved } + list.filter { it.id in solved }
        puzzles = PuzzleState(ordered)
    }

    fun markSolved(id: String) {
        repo.settings.solvedPuzzles = repo.settings.solvedPuzzles + id
    }

    fun nextPuzzle(ps: PuzzleState) {
        if (ps.index + 1 < ps.list.size) {
            ps.index++
            ps.retry = RetryState(ps.list[ps.index].record)
        }
    }

    // ---------- тренажёр дебютов ----------

    private fun startTrainer(lineIndex: Int, asWhite: Boolean) {
        val line = Openings.trainerLines().getOrNull(lineIndex) ?: return
        val t = TrainerState(line, asWhite)
        t.message = if (asWhite) "Ты играешь белыми. Твой ход." else "Ты играешь чёрными. Соперник начинает."
        trainer = t
        autoPlay(t)
    }

    private fun moveAt(t: TrainerState, ply: Int): Move? {
        val san = t.line.sans.getOrNull(ply) ?: return null
        return t.position.parseSan(san)
    }

    private fun autoPlay(t: TrainerState) {
        viewModelScope.launch {
            while (!t.finished && t.position.whiteToMove != t.asWhite) {
                delay(450)
                if (trainer !== t) return@launch
                val m = moveAt(t, t.plies) ?: break
                t.position = t.position.play(m)
                t.lastMove = m.from to m.to
                t.plies++
            }
            if (t.finished) t.message = "Линия пройдена! Ошибок: ${t.mistakes}." + if (t.mistakes == 0) " Отлично!" else " Повтори ещё раз."
            else if (t.plies > 0 || !t.asWhite) t.message = "Твой ход."
        }
    }

    fun trainerMove(t: TrainerState, from: Int, to: Int) {
        if (t.finished || t.position.whiteToMove != t.asWhite) return
        val expected = moveAt(t, t.plies) ?: return
        val legal = t.position.legalMoves().filter { it.from == from && it.to == to }
        val m = legal.firstOrNull { it.promo == 0 || it.promo == QUEEN } ?: return
        if (m == expected) {
            t.position = t.position.play(m)
            t.lastMove = m.from to m.to
            t.plies++
            t.hint = null
            t.message = "Верно!"
            autoPlay(t)
        } else {
            t.mistakes++
            val book = Openings.isBook(t.position.play(m))
            t.message = if (book) "${fig(t.position.san(m))} — тоже теория, но в этой линии играют ${fig(t.position.san(expected))}."
            else "${fig(t.position.san(m))} — не по теории. Правильно: ${fig(t.position.san(expected))}."
            t.hint = expected
        }
    }

    fun restartTrainer(t: TrainerState) {
        val idx = Openings.trainerLines().indexOf(t.line)
        startTrainer(idx, t.asWhite)
    }

    /** Дебюты из моих партий — их показываем первыми в тренажёре. */
    fun myOpeningCounts(): Map<String, Pair<Int, Int>> {
        val res = HashMap<String, Pair<Int, Int>>()
        for ((meta, a) in repo.analyzedMine(300)) {
            val name = a.openingName ?: continue
            val (w, b) = res[name] ?: (0 to 0)
            res[name] = if (meta.myWhite == true) (w + 1) to b else w to (b + 1)
        }
        return res
    }

    // ---------- свободный анализ позиции ----------

    private fun startAnalysis(fen: String) {
        val p = try { Position.fromFen(fen) } catch (e: Exception) { Position.start() }
        val st = AnalysisState(p)
        analysis = st
        runEngine(st)
    }

    private val explorerCache = HashMap<String, ExplorerResult>()

    fun loadExplorer(st: AnalysisState) {
        st.explorerJob?.cancel()
        val token = repo.settings.lichessToken
        val pos = st.position
        if (token.isBlank() || pos.fullmove > 25) { st.explorer = null; st.explorerError = null; return }
        val fen = pos.toFen()
        explorerCache[fen]?.let { st.explorer = it; st.explorerError = null; return }
        st.explorerJob = viewModelScope.launch {
            delay(300)
            try {
                val r = withContext(Dispatchers.IO) { LichessExplorer.query(fen, token) }
                explorerCache[fen] = r
                if (st.position === pos) { st.explorer = r; st.explorerError = null }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (st.position === pos) { st.explorer = null; st.explorerError = e.message ?: "База lichess недоступна" }
            }
        }
    }

    fun runEngine(st: AnalysisState) {
        loadExplorer(st)
        st.job?.cancel()
        st.eval = null
        if (!st.engineOn || st.position.isGameOver()) return
        val fen = st.position.toFen()
        st.job = viewModelScope.launch {
            val job = coroutineContext[Job]
            try {
                engine.use { sf ->
                    sf.analyze(fen, null, 3, 60_000, onUpdate = { ev -> if (job?.isActive == true) st.eval = ev },
                        isCancelled = { job?.isActive != true })
                }
            } catch (_: Exception) {
            }
        }
    }

    fun analysisMove(st: AnalysisState, from: Int, to: Int) {
        val legal = st.position.legalMoves().filter { it.from == from && it.to == to }
        val m = legal.firstOrNull { it.promo == 0 || it.promo == QUEEN } ?: return
        st.history.add(st.position)
        st.sans.add(st.position.san(m))
        st.position = st.position.play(m)
        st.lastMove = m.from to m.to
        st.selected = null
        runEngine(st)
    }

    fun analysisUndo(st: AnalysisState) {
        if (st.history.isEmpty()) return
        st.position = st.history.removeAt(st.history.lastIndex)
        st.sans.removeAt(st.sans.lastIndex)
        st.lastMove = null
        runEngine(st)
    }

    fun editorFen(e: EditorState): String? {
        val b = e.board.toIntArray()
        if (b.count { it == KING } != 1 || b.count { it == -KING } != 1) { e.error = "Нужно ровно по одному королю каждого цвета"; return null }
        for (s in 0 until 64) if (kotlin.math.abs(b[s]) == PAWN && (rankOf(s) == 0 || rankOf(s) == 7)) {
            e.error = "Пешка не может стоять на 1-й или 8-й горизонтали"; return null
        }
        val p = Position(b, e.whiteToMove, e.castling, -1, 0, 1)
        val fen = Position.fromFen(p.toFen()).toFen()
        val check = Position.fromFen(fen)
        val oppKing = check.kingSquare(!check.whiteToMove)
        if (check.isAttacked(oppKing, check.whiteToMove)) { e.error = "Король стороны, которая не ходит, под шахом"; return null }
        e.error = null
        return fen
    }

    // ---------- отчёт ----------

    fun refreshReport() {
        viewModelScope.launch(Dispatchers.Default) {
            val items = repo.analyzedMine(repo.settings.reportGames)
            report = Report.build(items)
            reportGames = items.size
            myOpenings = myOpeningCounts()
            puzzleTotal = repo.analyzedMine(500).sumOf { (meta, a) ->
                a.moves.count { it.white == meta.myWhite && it.cls.isError && it.bestUci != null }
            }
        }
    }

    // ---------- импорт из «Поделиться» ----------

    fun importText(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        viewModelScope.launch {
            try {
                // FEN
                if (Regex("^[pnbrqkPNBRQK1-8/]+\\s+[wb]\\b.*").matches(t)) {
                    open(Screen.Analysis(t)); return@launch
                }
                // PGN
                if (t.contains("1.") || t.contains("[Event")) {
                    val id = withContext(Dispatchers.IO) { repo.addPgn(t) }
                    open(Screen.Review(id)); return@launch
                }
                // Ссылка на партию lichess
                Regex("lichess\\.org/([A-Za-z0-9]{8})").find(t)?.let { m ->
                    val id = m.groupValues[1]
                    repo.games.value.firstOrNull { it.id == "li:$id" }?.let { open(Screen.Review(it.id)); return@launch }
                    val pgn = withContext(Dispatchers.IO) { download("https://lichess.org/game/export/$id?clocks=true") }
                    val gid = withContext(Dispatchers.IO) { repo.addPgn(pgn) }
                    open(Screen.Review(gid)); return@launch
                }
                // Ссылка на партию chess.com — ищем среди загруженных партий
                Regex("chess\\.com/(?:game/)?(?:live|daily)/(?:game/)?(\\d+)").find(t)?.let { m ->
                    val num = m.groupValues[1]
                    var g = repo.games.value.firstOrNull { it.url.endsWith("/$num") }
                    if (g == null) { repo.sync(); g = repo.games.value.firstOrNull { it.url.endsWith("/$num") } }
                    if (g != null) open(Screen.Review(g.id))
                    else syncMessage = "Партия не найдена среди партий игрока ${repo.settings.chessComUser}. Скопируй PGN партии и вставь через «Вставить PGN»."
                    return@launch
                }
                syncMessage = "Не понял, что это. Поделись PGN, FEN или ссылкой на партию."
            } catch (e: Exception) {
                syncMessage = "Не удалось открыть: ${e.message}"
            }
        }
    }

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/x-chess-pgn")
        c.connectTimeout = 15000; c.readTimeout = 30000
        return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    fun addPgn(text: String): Boolean = try {
        val id = repo.addPgn(text)
        open(Screen.Review(id)); true
    } catch (e: Exception) {
        syncMessage = "Не удалось прочитать PGN: ${e.message}"; false
    }

    override fun onCleared() {
        super.onCleared()
        EngineManager.ui(getApplication()).close()
    }
}
