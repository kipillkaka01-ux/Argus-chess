package com.argus.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.argus.analysis.MoveClass
import com.argus.analysis.Score

/** Латинские буквы фигур в нотации → значки (Nf3 → ♘f3). */
fun fig(s: String): String = s.replace(Regex("(?<![A-Za-z])([KQRBN])(?=[a-h1-8x])")) {
    when (it.value) { "K" -> "♔"; "Q" -> "♕"; "R" -> "♖"; "B" -> "♗"; else -> "♘" }
}

@Composable
fun ClassBadge(cls: MoveClass, size: Dp = 22.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(cls.color)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            cls.symbol, color = Color.White, fontWeight = FontWeight.Bold,
            fontSize = (size.value * (if (cls.symbol.length > 1) 0.45f else 0.55f)).sp,
            textAlign = TextAlign.Center, maxLines = 1
        )
    }
}

/** Вертикальная полоса оценки (белое снизу, если доска не перевёрнута). */
@Composable
fun EvalBar(score: Score?, flipped: Boolean, modifier: Modifier = Modifier) {
    val w = score?.barWhite() ?: 0.5f
    Box(modifier.width(18.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Color(0xFF403D39))) {
        Column(Modifier.fillMaxSize()) {
            val top = if (flipped) w else 1f - w
            if (top > 0f) Box(Modifier.fillMaxWidth().weight(top).background(if (flipped) Color(0xFFF0F0F0) else Color(0xFF403D39)))
            if (1f - top > 0f) Box(Modifier.fillMaxWidth().weight(1f - top).background(if (flipped) Color(0xFF403D39) else Color(0xFFF0F0F0)))
        }
        val whiteAhead = (score?.winWhite() ?: 50.0) >= 50.0
        val txt = score?.text()?.removePrefix("+")?.removePrefix("−") ?: ""
        val atBottom = whiteAhead != flipped
        Text(
            txt, fontSize = 8.sp, fontWeight = FontWeight.Bold,
            color = if (whiteAhead) Color(0xFF403D39) else Color.White,
            modifier = Modifier.align(if (atBottom) Alignment.BottomCenter else Alignment.TopCenter).padding(vertical = 3.dp),
            maxLines = 1
        )
    }
}

/** График оценки партии. Точки — ошибки. Нажатие переходит к ходу. */
@Composable
fun EvalGraph(scores: List<Score>, classes: List<MoveClass>, current: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Canvas(
        modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF403D39))
            .pointerInput(scores.size) {
                detectTapGestures { off ->
                    if (scores.size > 1) {
                        val i = ((off.x / size.width) * (scores.size - 1) + 0.5f).toInt().coerceIn(0, scores.size - 1)
                        onSelect(i)
                    }
                }
            }
    ) {
        if (scores.size < 2) return@Canvas
        val n = scores.size - 1
        fun x(i: Int) = size.width * i / n
        fun y(sc: Score) = size.height * (1f - sc.winWhite().toFloat() / 100f)
        val path = Path().apply {
            moveTo(0f, size.height)
            for (i in scores.indices) lineTo(x(i), y(scores[i]))
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path, Color(0xFFF0F0F0))
        drawLine(Color(0x55808080), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 1f)
        drawLine(C.green, Offset(x(current), 0f), Offset(x(current), size.height), strokeWidth = 2.dp.toPx())
        for ((i, c) in classes.withIndex()) {
            if (c == MoveClass.BLUNDER || c == MoveClass.MISTAKE || c == MoveClass.MISS || c == MoveClass.BRILLIANT || c == MoveClass.GREAT) {
                drawCircle(Color(c.color), 3.5.dp.toPx(), Offset(x(i + 1), y(scores[i + 1])))
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = C.text, modifier = modifier.padding(top = 12.dp, bottom = 6.dp))
}

@Composable
fun ArgusCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.card).padding(14.dp),
        content = content
    )
}

@Composable
fun GreenButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = C.green, contentColor = Color.White)
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

@Composable
fun GrayButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = C.cardHi, contentColor = Color.White)
    ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center) }
}

fun toast(ctx: Context, text: String) = Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()

fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Argus", text))
}

private const val CLAUDE_PKG = "com.anthropic.claude"

/** Копирует запрос и открывает приложение Claude — чтобы вставить его в чат проекта. */
fun openClaudeWithClipboard(ctx: Context, text: String) {
    copyText(ctx, text)
    val launch = ctx.packageManager.getLaunchIntentForPackage(CLAUDE_PKG)
    try {
        if (launch != null) {
            ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            toast(ctx, "Запрос скопирован. Открой проект «Шахматы» и вставь его в чат.")
        } else {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://claude.ai/new")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            toast(ctx, "Приложение Claude не найдено — открываю сайт. Запрос уже в буфере обмена.")
        }
    } catch (e: ActivityNotFoundException) {
        toast(ctx, "Запрос скопирован в буфер обмена.")
    }
}

/** Отправляет запрос в Claude через «Поделиться» (откроется новый чат). */
fun shareToClaude(ctx: Context, text: String) {
    copyText(ctx, text)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        ctx.startActivity(Intent(send).setPackage(CLAUDE_PKG).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        try {
            ctx.startActivity(Intent.createChooser(send, "Отправить в…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            toast(ctx, "Запрос скопирован в буфер обмена.")
        }
    }
}

/** Окно выбора: что отправить в Claude и как. */
@Composable
fun ClaudeDialog(options: List<Pair<String, () -> String>>, onDismiss: () -> Unit, ctx: Context) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.card,
        title = { Text("Спросить Claude", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Запрос с данными Stockfish будет скопирован. «В проект» — откроет Claude, чтобы вставить запрос в чат проекта. «Новый чат» — отправит сразу.", color = C.text2, fontSize = 13.sp)
                for ((label, build) in options) {
                    Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GreenButton("В проект", Modifier.weight(1f)) { openClaudeWithClipboard(ctx, build()); onDismiss() }
                        GrayButton("Новый чат", Modifier.weight(1f)) { shareToClaude(ctx, build()); onDismiss() }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть", color = C.text2) } }
    )
}

fun resultColor(myResult: Int?): Color = when (myResult) {
    1 -> C.win; -1 -> C.loss; 0 -> C.draw; else -> C.text3
}

fun timeClassRu(tc: String) = when (tc) {
    "bullet" -> "Пуля"; "blitz" -> "Блиц"; "rapid" -> "Рапид"; "daily", "correspondence" -> "Заочные"
    "classical" -> "Классика"; "ultraBullet" -> "Ультрапуля"; else -> ""
}
