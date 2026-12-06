package com.argus.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.vectorResource
import com.argus.R
import com.argus.chess.BISHOP
import com.argus.chess.KING
import com.argus.chess.KNIGHT
import com.argus.chess.PAWN
import com.argus.chess.QUEEN
import com.argus.chess.ROOK
import com.argus.analysis.MoveClass
import com.argus.chess.Position
import com.argus.chess.fileOf
import com.argus.chess.rankOf
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Arrow(val from: Int, val to: Int, val color: Color)

/** Векторные фигуры Argus (res/drawable/piece_*.xml): код фигуры → картинка. */
@Composable
fun piecePainters(): Map<Int, Painter> {
    val ids = linkedMapOf(
        PAWN to R.drawable.piece_wp, KNIGHT to R.drawable.piece_wn, BISHOP to R.drawable.piece_wb,
        ROOK to R.drawable.piece_wr, QUEEN to R.drawable.piece_wq, KING to R.drawable.piece_wk,
        -PAWN to R.drawable.piece_bp, -KNIGHT to R.drawable.piece_bn, -BISHOP to R.drawable.piece_bb,
        -ROOK to R.drawable.piece_br, -QUEEN to R.drawable.piece_bq, -KING to R.drawable.piece_bk
    )
    val res = LinkedHashMap<Int, Painter>()
    for ((code, id) in ids) res[code] = rememberVectorPainter(ImageVector.vectorResource(id))
    return res
}


private fun squareAt(off: Offset, width: Float, flipped: Boolean): Int? {
    val s = width / 8f
    val col = (off.x / s).toInt()
    val row = (off.y / s).toInt()
    if (col !in 0..7 || row !in 0..7) return null
    val file = if (flipped) 7 - col else col
    val rank = if (flipped) row else 7 - row
    return rank * 8 + file
}

/** Шахматная доска: зелёные клетки как на chess.com, стрелки, значок класса хода, тап и перетаскивание. */
@Composable
fun ChessBoard(
    position: Position,
    modifier: Modifier = Modifier,
    flipped: Boolean = false,
    lastMove: Pair<Int, Int>? = null,
    arrows: List<Arrow> = emptyList(),
    badge: Pair<Int, MoveClass>? = null,
    selected: Int? = null,
    targets: List<Int> = emptyList(),
    onTap: ((Int) -> Unit)? = null,
    onDrag: ((Int, Int) -> Unit)? = null
) {
    val tapCb by rememberUpdatedState(onTap)
    val dragCb by rememberUpdatedState(onDrag)
    val pos by rememberUpdatedState(position)
    var dragFrom by remember { mutableStateOf<Int?>(null) }
    var dragPoint by remember { mutableStateOf(Offset.Zero) }

    val pieces = piecePainters()
    val coord = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD } }
    val badgeText = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; color = android.graphics.Color.WHITE } }

    var m = modifier.aspectRatio(1f)
    if (onTap != null) m = m.pointerInput(flipped) {
        detectTapGestures { off -> squareAt(off, size.width.toFloat(), flipped)?.let { tapCb?.invoke(it) } }
    }
    if (onDrag != null) m = m.pointerInput(flipped) {
        detectDragGestures(
            onDragStart = { off ->
                val s = squareAt(off, size.width.toFloat(), flipped)
                val p = pos
                if (s != null && p[s] != 0 && (p[s] > 0) == p.whiteToMove) {
                    dragFrom = s; dragPoint = off
                }
            },
            onDrag = { change, amount ->
                if (dragFrom != null) {
                    change.consume(); dragPoint += amount
                }
            },
            onDragEnd = {
                val f = dragFrom
                val t = squareAt(dragPoint, size.width.toFloat(), flipped)
                dragFrom = null
                if (f != null && t != null && f != t) dragCb?.invoke(f, t)
            },
            onDragCancel = { dragFrom = null }
        )
    }

    Canvas(m) {
        val s = size.width / 8f
        fun topLeft(sq: Int): Offset {
            val f = fileOf(sq); val r = rankOf(sq)
            val x = (if (flipped) 7 - f else f) * s
            val y = (if (flipped) r else 7 - r) * s
            return Offset(x, y)
        }
        fun center(sq: Int) = topLeft(sq) + Offset(s / 2, s / 2)

        // клетки
        for (sq in 0 until 64) {
            val dark = (fileOf(sq) + rankOf(sq)) % 2 == 0
            drawRect(if (dark) C.darkSq else C.lightSq, topLeft(sq), Size(s, s))
        }
        lastMove?.let { (a, b) ->
            drawRect(C.lastMove, topLeft(a), Size(s, s))
            drawRect(C.lastMove, topLeft(b), Size(s, s))
        }
        selected?.let { drawRect(C.selected, topLeft(it), Size(s, s)) }

        // координаты
        coord.textSize = s * 0.2f
        drawIntoCanvas { cv ->
            for (i in 0..7) {
                val rankSq = if (flipped) 7 - i else i // клетка в левом столбце
                val leftFile = if (flipped) 7 else 0
                val sqL = rankSq * 8 + leftFile
                val tl = topLeft(sqL)
                coord.color = (if ((fileOf(sqL) + rankOf(sqL)) % 2 == 0) C.lightSq else C.darkSq).toArgb()
                cv.nativeCanvas.drawText(('1' + rankOf(sqL)).toString(), tl.x + s * 0.06f, tl.y + s * 0.24f, coord)
                val bottomRank = if (flipped) 7 else 0
                val sqB = bottomRank * 8 + i
                val tb = topLeft(sqB)
                coord.color = (if ((fileOf(sqB) + rankOf(sqB)) % 2 == 0) C.lightSq else C.darkSq).toArgb()
                cv.nativeCanvas.drawText(('a' + fileOf(sqB)).toString(), tb.x + s * 0.80f, tb.y + s * 0.94f, coord)
            }
        }

        // точки возможных ходов
        for (t in targets) {
            val c = center(t)
            if (position[t] != 0) drawCircle(Color(0x33000000), s * 0.46f, c, style = Stroke(width = s * 0.08f))
            else drawCircle(Color(0x33000000), s * 0.16f, c)
        }

        // фигуры
        for (sq in 0 until 64) {
            val p = position[sq]
            if (p == 0 || sq == dragFrom) continue
            val tl = topLeft(sq)
            pieces[p]?.let { drawPieceImage(it, tl.x, tl.y, s) }
        }

        // стрелки
        for (a in arrows) drawArrow(center(a.from), center(a.to), s, a.color)

        // значок класса хода (как на chess.com — в углу клетки)
        badge?.let { (sq, cls) ->
            val tl = topLeft(sq)
            val r = s * 0.2f
            val c = Offset(tl.x + s - r * 0.75f, tl.y + r * 0.75f)
            drawCircle(Color.White, r + s * 0.025f, c)
            drawCircle(Color(cls.color), r, c)
            badgeText.textSize = r * (if (cls.symbol.length > 1) 1.0f else 1.25f)
            val fm = badgeText.fontMetrics
            drawIntoCanvas { it.nativeCanvas.drawText(cls.symbol, c.x, c.y - (fm.ascent + fm.descent) / 2, badgeText) }
        }

        // перетаскиваемая фигура
        dragFrom?.let { from ->
            val p = position[from]
            val big = s * 1.15f
            if (p != 0) pieces[p]?.let { drawPieceImage(it, dragPoint.x - big / 2, dragPoint.y - s * 0.3f - big / 2, big) }
        }
    }
}

private fun DrawScope.drawPieceImage(painter: Painter, left: Float, top: Float, size: Float) {
    translate(left, top) {
        with(painter) { draw(Size(size, size)) }
    }
}

private fun DrawScope.drawArrow(from: Offset, to: Offset, s: Float, color: Color) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val len = sqrt(dx * dx + dy * dy)
    if (len < 1f) return
    val ux = dx / len
    val uy = dy / len
    val head = s * 0.42f
    val end = Offset(to.x - ux * s * 0.12f, to.y - uy * s * 0.12f)
    val shaftEnd = Offset(end.x - ux * head * 0.8f, end.y - uy * head * 0.8f)
    drawLine(color, from, shaftEnd, strokeWidth = s * 0.17f, cap = StrokeCap.Butt)
    val ang = atan2(uy, ux)
    val left = Offset(end.x - head * cos(ang - 0.5f), end.y - head * sin(ang - 0.5f))
    val right = Offset(end.x - head * cos(ang + 0.5f), end.y - head * sin(ang + 0.5f))
    val path = Path().apply {
        moveTo(end.x, end.y); lineTo(left.x, left.y); lineTo(right.x, right.y); close()
    }
    drawPath(path, color)
}
