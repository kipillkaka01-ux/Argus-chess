package com.argus.engine

import com.argus.analysis.EngineLine
import com.argus.analysis.PositionEval
import com.argus.analysis.Score
import java.io.BufferedWriter
import java.io.Closeable
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Глубина анализа: настройки «Быстро / Баланс / Глубоко». */
enum class AnalysisDepth(val ru: String, val depth: Int, val maxMs: Long) {
    FAST("Быстро", 12, 900),
    BALANCED("Баланс", 16, 2500),
    DEEP("Глубоко", 21, 9000)
}

/** Обёртка над программой Stockfish по протоколу UCI. */
class Stockfish(private val path: String, private val threads: Int, private val hashMb: Int) : Closeable {

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private val lines = LinkedBlockingQueue<String>()
    private var multiPv = 1
    @Volatile private var dead = false

    val isAlive get() = process?.isAlive == true && !dead

    fun start() {
        val p = ProcessBuilder(path).redirectErrorStream(true).start()
        process = p
        writer = p.outputStream.bufferedWriter()
        Thread({
            try {
                p.inputStream.bufferedReader().useLines { seq -> seq.forEach { lines.put(it) } }
            } catch (_: Exception) {
            }
            dead = true
            lines.put(EOF)
        }, "stockfish-reader").apply { isDaemon = true }.start()
        send("uci")
        waitFor("uciok", 15_000) ?: throw IllegalStateException("Stockfish не отвечает")
        send("setoption name Threads value $threads")
        send("setoption name Hash value $hashMb")
        send("setoption name MultiPV value 1")
        multiPv = 1
        ready()
    }

    private fun send(cmd: String) {
        val w = writer ?: throw IllegalStateException("Движок не запущен")
        w.write(cmd)
        w.write("\n")
        w.flush()
    }

    private fun waitFor(prefix: String, timeoutMs: Long): String? {
        val end = System.currentTimeMillis() + timeoutMs
        while (true) {
            val left = end - System.currentTimeMillis()
            if (left <= 0) return null
            val l = lines.poll(left, TimeUnit.MILLISECONDS) ?: return null
            if (l == EOF) throw IllegalStateException("Stockfish закрылся")
            if (l.startsWith(prefix)) return l
        }
    }

    private fun ready() {
        send("isready")
        waitFor("readyok", 15_000) ?: throw IllegalStateException("Stockfish не готов")
    }

    fun newGame() {
        send("ucinewgame")
        ready()
    }

    private fun setMultiPv(n: Int) {
        if (n != multiPv) {
            send("setoption name MultiPV value $n")
            multiPv = n
        }
    }

    /**
     * Анализ позиции до глубины depth (не дольше maxMs).
     * onUpdate вызывается по мере углубления (для «живого» анализа).
     * isCancelled — прервать анализ досрочно.
     */
    fun analyze(
        fen: String,
        depth: Int?,
        multi: Int,
        maxMs: Long,
        onUpdate: ((PositionEval) -> Unit)? = null,
        isCancelled: () -> Boolean = { false }
    ): PositionEval {
        lines.clear()
        setMultiPv(multi)
        val whiteToMove = fen.split(' ').getOrNull(1) != "b"
        send("position fen $fen")
        send(if (depth != null) "go depth $depth" else "go infinite")
        val start = System.currentTimeMillis()
        val best = HashMap<Int, EngineLine>()
        var curDepth = 0
        var stopped = false
        var lastUpdate = 0L
        while (true) {
            val elapsed = System.currentTimeMillis() - start
            if (!stopped && (elapsed > maxMs || isCancelled())) {
                send("stop"); stopped = true
            }
            val l = lines.poll(50, TimeUnit.MILLISECONDS) ?: continue
            if (l == EOF) throw IllegalStateException("Stockfish закрылся")
            if (l.startsWith("bestmove")) break
            if (!l.startsWith("info") || !l.contains(" pv ")) continue
            val info = parseInfo(l, whiteToMove) ?: continue
            if (info.first == 1 && info.second.depth > curDepth) curDepth = info.second.depth
            best[info.first] = info.second.line
            if (onUpdate != null && info.first == multi && System.currentTimeMillis() - lastUpdate > 250) {
                lastUpdate = System.currentTimeMillis()
                onUpdate(PositionEval(best.toSortedMap().values.toList(), curDepth))
            }
        }
        val res = PositionEval(best.toSortedMap().values.toList(), curDepth)
        onUpdate?.invoke(res)
        return res
    }

    private class Info(val depth: Int, val line: EngineLine)

    private fun parseInfo(l: String, whiteToMove: Boolean): Pair<Int, Info>? {
        val t = l.split(' ')
        var depth = 0
        var multipv = 1
        var cp: Int? = null
        var mate: Int? = null
        var pv: List<String> = emptyList()
        var i = 0
        while (i < t.size) {
            when (t[i]) {
                "depth" -> depth = t.getOrNull(i + 1)?.toIntOrNull() ?: 0
                "multipv" -> multipv = t.getOrNull(i + 1)?.toIntOrNull() ?: 1
                "score" -> {
                    when (t.getOrNull(i + 1)) {
                        "cp" -> cp = t.getOrNull(i + 2)?.toIntOrNull()
                        "mate" -> mate = t.getOrNull(i + 2)?.toIntOrNull()
                    }
                    if (t.getOrNull(i + 3) == "lowerbound" || t.getOrNull(i + 3) == "upperbound") return null
                }
                "pv" -> { pv = t.subList(i + 1, t.size); break }
            }
            i++
        }
        if (pv.isEmpty() || (cp == null && mate == null)) return null
        val sign = if (whiteToMove) 1 else -1
        val score = if (mate != null) {
            if (mate == 0) Score(cp = sign * -Score.MATED_CP) else Score(mate = sign * mate)
        } else Score(cp = sign * cp!!)
        return multipv to Info(depth, EngineLine(score, pv))
    }

    override fun close() {
        try { send("quit") } catch (_: Exception) {}
        try { process?.destroy() } catch (_: Exception) {}
        process = null
        writer = null
    }

    companion object {
        private const val EOF = "\u0000EOF"
    }
}
