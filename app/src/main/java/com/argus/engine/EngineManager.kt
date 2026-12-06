package com.argus.engine

import android.content.Context
import com.argus.analysis.Classifier
import com.argus.analysis.GameAnalysis
import com.argus.analysis.PositionEval
import com.argus.chess.ParsedGame
import com.argus.data.OpeningDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext

/**
 * Движок Stockfish.
 * - use { } — один многопоточный движок для «живого» анализа и проверки ходов.
 * - analyzeGame — разбор партии на нескольких ОДНОПОТОЧНЫХ движках: каждую позицию считает
 *   один движок с чистой памятью, поэтому одна и та же партия всегда даёт одинаковый результат
 *   (многопоточный Stockfish от прогона к прогону даёт немного разные оценки).
 * Есть два менеджера — для экрана и для фонового отчёта, чтобы они не мешали друг другу.
 */
class EngineManager(private val context: Context, private val threads: Int, private val workers: Int) {

    private var engine: Stockfish? = null
    private val mutex = Mutex()
    private val pool = ArrayList<Stockfish>()
    private val poolMutex = Mutex()

    val binary: File get() = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")

    private fun newEngine(threads: Int, hashMb: Int): Stockfish {
        if (!binary.exists()) throw IllegalStateException(
            "Движок Stockfish не найден в приложении. Пересобери APK по инструкции (файл libstockfish.so)."
        )
        return Stockfish(binary.absolutePath, threads, hashMb).also { it.start() }
    }

    private fun get(): Stockfish {
        engine?.let { if (it.isAlive) return it }
        engine?.close()
        return newEngine(threads, 64).also { engine = it }
    }

    private fun getPool(): List<Stockfish> {
        for (i in pool.indices.reversed()) if (!pool[i].isAlive) { pool[i].close(); pool.removeAt(i) }
        while (pool.size < workers) pool.add(newEngine(1, 16))
        return pool
    }

    suspend fun <T> use(block: suspend (Stockfish) -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock { block(get()) }
    }

    /** Полный анализ партии. progress(сделано, всего). */
    suspend fun analyzeGame(
        game: ParsedGame,
        id: String,
        level: AnalysisDepth,
        progress: (Int, Int) -> Unit
    ): GameAnalysis = withContext(Dispatchers.IO) {
        poolMutex.withLock {
            OpeningDb.ensureLoaded(context)
            val engines = getPool()
            val positions = game.positions
            val total = positions.size
            val evals = arrayOfNulls<PositionEval>(total)
            val done = AtomicInteger(0)
            // однопоточный движок считает медленнее — даём больше времени, чтобы глубина всегда достигалась
            val maxMs = level.maxMs * 6
            coroutineScope {
                engines.forEachIndexed { w, sf ->
                    launch(Dispatchers.IO) {
                        var i = w
                        while (i < total) {
                            coroutineContext.ensureActive()
                            val p = positions[i]
                            if (!p.isGameOver()) {
                                sf.newGame() // чистая память — результат не зависит от порядка позиций
                                evals[i] = sf.analyze(p.toFen(), level.depth, 2, maxMs)
                            }
                            progress(done.incrementAndGet(), total)
                            i += engines.size
                        }
                    }
                }
            }
            Classifier.analyze(id, level.depth, positions, game.moves, evals.toList(), game.clocks, game.headers)
        }
    }

    fun close() {
        engine?.close()
        engine = null
        pool.forEach { it.close() }
        pool.clear()
    }

    companion object {
        @Volatile private var ui: EngineManager? = null
        @Volatile private var batch: EngineManager? = null

        private fun cores() = Runtime.getRuntime().availableProcessors()

        fun ui(ctx: Context): EngineManager = ui ?: synchronized(this) {
            ui ?: EngineManager(ctx.applicationContext, (cores() / 2).coerceIn(1, 4), (cores() / 2).coerceIn(1, 3)).also { ui = it }
        }

        fun batch(ctx: Context): EngineManager = batch ?: synchronized(this) {
            batch ?: EngineManager(ctx.applicationContext, (cores() / 2 - 1).coerceIn(1, 3), (cores() / 2 - 1).coerceIn(1, 2)).also { batch = it }
        }
    }
}
