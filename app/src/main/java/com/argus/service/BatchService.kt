package com.argus.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.argus.chess.Pgn
import com.argus.data.Repo
import com.argus.engine.EngineManager
import com.argus.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Состояние пакетного анализа, которое видит интерфейс. */
data class BatchState(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val message: String = ""
)

object Batch {
    val state = MutableStateFlow(BatchState())
    val flow: StateFlow<BatchState> get() = state

    fun start(ctx: Context) {
        val i = Intent(ctx, BatchService::class.java)
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
    }

    fun stop(ctx: Context) {
        ctx.startService(Intent(ctx, BatchService::class.java).setAction(BatchService.ACTION_STOP))
    }
}

/** Фоновый разбор последних партий для отчёта по профилю. Работает и при выключенном экране. */
class BatchService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            job?.cancel()
            Batch.state.value = Batch.state.value.copy(running = false, message = "Остановлено")
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        val n = notification("Готовлю анализ…", 0, 0)
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTIF_ID, n)
        if (job?.isActive == true) return START_NOT_STICKY

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "argus:batch").apply { acquire(6 * 60 * 60 * 1000L) }

        job = scope.launch {
            val repo = Repo.get(applicationContext)
            val limit = repo.settings.reportGames
            try {
                Batch.state.value = BatchState(true, 0, 0, "Загружаю партии…")
                try { repo.ensureRecent(limit) } catch (e: Exception) {
                    Batch.state.value = Batch.state.value.copy(message = "Не удалось загрузить партии: ${e.message}")
                }
                val todo = repo.games.value.filter { it.myWhite != null }.take(limit)
                    .filter { it.id !in repo.analyzed.value }
                val total = todo.size
                val engine = EngineManager.batch(applicationContext)
                val level = repo.settings.batchDepth
                for ((i, meta) in todo.withIndex()) {
                    if (!isActive) break
                    Batch.state.value = BatchState(true, i, total, "Партия ${i + 1} из $total: ${meta.white} — ${meta.black}")
                    updateNotification("Разбор партий: ${i + 1} из $total", i, total)
                    try {
                        val parsed = Pgn.parse(meta.pgn)
                        val a = engine.analyzeGame(parsed, meta.id, level) { _, _ -> }
                        repo.saveAnalysis(a)
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        // пропускаем нечитаемую партию
                    }
                }
                Batch.state.value = BatchState(false, total, total, if (total == 0) "Все партии уже разобраны" else "Готово: разобрано $total партий")
            } catch (e: kotlinx.coroutines.CancellationException) {
                Batch.state.value = Batch.state.value.copy(running = false, message = "Остановлено")
            } catch (e: Exception) {
                Batch.state.value = BatchState(false, 0, 0, "Ошибка: ${e.message}")
            } finally {
                stopSelfSafely()
            }
        }
        return START_NOT_STICKY
    }

    private fun stopSelfSafely() {
        try { wakeLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        try { wakeLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Анализ партий", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun notification(text: String, done: Int, total: Int): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this)
        return b.setContentTitle("Argus")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .setContentIntent(pi)
            .setProgress(total, done, total == 0)
            .build()
    }

    private fun updateNotification(text: String, done: Int, total: Int) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, notification(text, done, total))
    }

    companion object {
        const val ACTION_STOP = "stop"
        private const val CHANNEL = "batch"
        private const val NOTIF_ID = 7
    }
}
