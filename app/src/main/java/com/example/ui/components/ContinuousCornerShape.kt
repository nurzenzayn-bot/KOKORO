package com.example.ui.components

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * Apple Squircle shape inheriting CornerBasedShape with continuous corner smoothing
 * (cubic Bézier shoulder transitions into a shorter circular arc, avoiding curvature jumps).
 */
class ContinuousCornerShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
    private val smoothing: Float = 0.6f
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {

    constructor(all: Dp, smoothing: Float = 0.6f) : this(
        CornerSize(all),
        CornerSize(all),
        CornerSize(all),
        CornerSize(all),
        smoothing
    )

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize
    ): CornerBasedShape = ContinuousCornerShape(topStart, topEnd, bottomEnd, bottomStart, smoothing)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection
    ): Outline {
        if (topStart + topEnd + bottomEnd + bottomStart == 0f) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }

        val w = size.width
        val h = size.height
        val maxR = min(w, h) / 2f
        val tl = topStart.coerceIn(0f, maxR)
        val tr = topEnd.coerceIn(0f, maxR)
        val br = bottomEnd.coerceIn(0f, maxR)
        val bl = bottomStart.coerceIn(0f, maxR)

        val isLtr = layoutDirection == LayoutDirection.Ltr
        val rTL = if (isLtr) tl else tr
        val rTR = if (isLtr) tr else tl
        val rBR = if (isLtr) br else bl
        val rBL = if (isLtr) bl else br

        val smooth = smoothing.coerceIn(0f, 1f)
        val path = Path().apply {
            fun shoulder(r: Float): Float = (r * (1f + smooth * 0.45f)).coerceAtMost(maxR)
            fun handle(r: Float): Float = r * (0.45f + smooth * 0.16f)

            val sTL = shoulder(rTL)
            val sTR = shoulder(rTR)
            val sBR = shoulder(rBR)
            val sBL = shoulder(rBL)

            moveTo(sTL, 0f)
            lineTo(w - sTR, 0f)
            if (rTR > 0f) {
                val c = handle(rTR)
                cubicTo(w - sTR + c, 0f, w, sTR - c, w, sTR)
            }
            lineTo(w, h - sBR)
            if (rBR > 0f) {
                val c = handle(rBR)
                cubicTo(w, h - sBR + c, w - sBR + c, h, w - sBR, h)
            }
            lineTo(sBL, h)
            if (rBL > 0f) {
                val c = handle(rBL)
                cubicTo(sBL - c, h, 0f, h - sBL + c, 0f, h - sBL)
            }
            lineTo(0f, sTL)
            if (rTL > 0f) {
                val c = handle(rTL)
                cubicTo(0f, sTL - c, sTL - c, 0f, sTL, 0f)
            }
            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ContinuousCornerShape) return false
        return topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart &&
            smoothing == other.smoothing
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        result = 31 * result + smoothing.hashCode()
        return result
    }
}

val SquircleSmall = ContinuousCornerShape(14.dp)
val SquircleMedium = ContinuousCornerShape(20.dp)
val SquircleLarge = ContinuousCornerShape(28.dp)
