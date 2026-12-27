package com.sep.proxy

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.LinearInterpolator

// 0 mati, 1 menghubungkan, 2 tersambung, 3 gagal
class ConnectButton(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }
    var state = 0
        set(v) {
            field = v
            anim.cancel()
            t = 0f
            if (v == 1 || v == 2 || v == 4) {
                anim.duration = if (v != 2) 900L else 1800L
                anim.start()
            }
            contentDescription = label()
            invalidate()
        }

    init { isClickable = true; isFocusable = true; contentDescription = label() }

    private fun label() = when (state) { 0 -> "Sambungkan"; 1 -> "Batalkan"; 4 -> "Memutuskan…"; else -> "Putuskan" }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        val skala = if (pressed) 0.92f else 1f
        animate().scaleX(skala).scaleY(skala).setDuration(120).start()
    }

    override fun onDraw(c: Canvas) {
        val x = width / 2f
        val y = height / 2f
        val r = minOf(x, y) - 12 * d
        val wave = Math.sin(t * Math.PI).toFloat()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 8 * d
        paint.color = Color.parseColor(when (state) { 2 -> "#FFB347"; 3 -> "#CF6A62"; else -> "#3A475A" })
        if (state == 2) paint.alpha = (255 - 140 * wave).toInt()
        c.drawCircle(x, y, if (state == 2) r + 4 * d * wave else r, paint)
        paint.alpha = 255
        if (state == 1 || state == 4) {
            paint.color = Color.parseColor("#FFB347")
            c.drawArc(x - r, y - r, x + r, y + r, t * 360f - 90f, 90f, false, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor(if (state == 2) "#FFB347" else "#1B2430")
        c.drawCircle(x, y, r - 10 * d, paint)
        paint.color = Color.parseColor(if (state == 2) "#1A1206" else "#EEF2F7")
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 17 * d
        paint.typeface = Typeface.DEFAULT_BOLD
        c.drawText(label(), x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
}
