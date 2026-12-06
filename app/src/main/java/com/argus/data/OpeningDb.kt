package com.argus.data

import android.content.Context
import com.argus.chess.Openings
import java.io.File

/** Загружает большую базу дебютов lichess (папка assets/openings, файлы a.tsv … e.tsv) с кэшем позиций. */
object OpeningDb {
    @Volatile private var loaded = false

    fun ensureLoaded(ctx: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                val text = StringBuilder()
                for (f in listOf("a", "b", "c", "d", "e")) {
                    try {
                        ctx.assets.open("openings/$f.tsv").bufferedReader().use { text.append(it.readText()).append('\n') }
                    } catch (_: Exception) {
                    }
                }
                val lines = Openings.parseTsv(text.toString())
                if (lines.isNotEmpty()) {
                    val cacheFile = File(ctx.filesDir, "book_cache_v1_${lines.size}.tsv")
                    val cached = readCache(cacheFile)
                    val map = Openings.install(lines, cached)
                    if (cached == null) writeCache(cacheFile, map)
                }
            } catch (_: Exception) {
            }
            loaded = true
        }
    }

    private fun readCache(f: File): Map<String, Pair<String, Int>>? {
        if (!f.exists()) return null
        return try {
            val m = HashMap<String, Pair<String, Int>>()
            f.forEachLine { l ->
                val c = l.split('\t')
                if (c.size == 3) m[c[0]] = c[1] to (c[2].toIntOrNull() ?: 99)
            }
            m.ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun writeCache(f: File, map: Map<String, Pair<String, Int>>) {
        try {
            f.parentFile?.listFiles()?.filter { it.name.startsWith("book_cache_") }?.forEach { it.delete() }
            f.bufferedWriter().use { w ->
                for ((k, v) in map) { w.write(k); w.write("\t"); w.write(v.first); w.write("\t"); w.write(v.second.toString()); w.write("\n") }
            }
        } catch (_: Exception) {
        }
    }
}
