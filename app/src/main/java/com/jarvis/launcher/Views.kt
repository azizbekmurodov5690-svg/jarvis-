package com.jarvis.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.sin

data class AppEntry(
    val label: String,
    val pkg: String,
    val cls: String,
    val icon: Drawable
)

/** Jarvis "ko'zi": aylanuvchi halqalar va pulsatsiya qiluvchi yadro. */
class OrbView(ctx: Context) : View(ctx) {

    /** 0 = tinch, 1 = tinglayapti, 2 = o'ylayapti */
    var mode = 0

    private var phase = 0f
    private var last = 0L
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()

    private fun alpha(col: Int, a: Int) = (col and 0x00FFFFFF) or (a shl 24)

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else (now - last) / 1e9f
        last = now
        val speed = when (mode) {
            1 -> 2.6f
            2 -> 4.5f
            else -> 1f
        }
        phase += dt * speed

        val col = if (mode == 1) 0xFFFFB300.toInt() else 0xFF00E5FF.toInt()
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f * 0.92f
        val d = resources.displayMetrics.density

        // Yadro (nur)
        val pulse = 0.5f + 0.5f * sin(phase * 2.4f)
        val coreR = r * (0.34f + 0.06f * pulse)
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(
            cx, cy, coreR * 2.2f,
            intArrayOf(alpha(col, 230), alpha(col, 70), 0),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, coreR * 2.2f, p)
        p.shader = null
        p.color = 0xFFE6FBFF.toInt()
        c.drawCircle(cx, cy, coreR * 0.55f, p)

        // Halqalar
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND

        p.strokeWidth = 2.5f * d
        p.color = alpha(col, 230)
        arcs(c, cx, cy, r * 0.98f, phase * 30f, 60f, 3)

        p.strokeWidth = 2f * d
        p.color = alpha(col, 190)
        arcs(c, cx, cy, r * 0.78f, -phase * 55f, 90f, 2)

        p.strokeWidth = 1f * d
        p.color = alpha(col, 70)
        c.drawCircle(cx, cy, r * 0.62f, p)

        postInvalidateOnAnimation()
    }

    private fun arcs(c: Canvas, cx: Float, cy: Float, rad: Float, rot: Float, sweep: Float, count: Int) {
        oval.set(cx - rad, cy - rad, cx + rad, cy + rad)
        for (i in 0 until count) {
            c.drawArc(oval, rot + i * 360f / count, sweep, false, p)
        }
    }
}

/** Ilovalar tepasidagi yarim oy (yarim oy) tutqichi. */
class MoonView(ctx: Context) : View(ctx) {

    private val moon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE6FBFF.toInt()
        style = Paint.Style.FILL
    }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x2200E5FF
        style = Paint.Style.FILL
    }
    private val path = Path()
    private val cut = Path()

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) * 0.30f

        c.drawCircle(cx, cy, r * 1.6f, halo)

        path.reset()
        path.addCircle(cx, cy, r, Path.Direction.CW)
        cut.reset()
        cut.addCircle(cx + r * 0.55f, cy - r * 0.2f, r * 0.85f, Path.Direction.CW)
        path.op(cut, Path.Op.DIFFERENCE)
        c.drawPath(path, moon)
    }
}
