package com.pocketcandle.ai

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import kotlin.math.max
import kotlin.math.min

class CandleChartView(context: Context) : View(context) {
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(43,58,79); strokeWidth = dp(1f) }
    private val wickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = dp(2f); strokeCap = Paint.Cap.ROUND }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(143,164,190); textSize = dp(11f); typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
    private var candles: List<CandleCandidate> = emptyList()

    fun setCandles(value: List<CandleCandidate>) { candles = value.toList(); invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(Color.rgb(16,28,45))
        for (i in 1..4) {
            val y = h * i / 5f
            canvas.drawLine(dp(12f), y, w - dp(12f), y, gridPaint)
        }
        if (candles.isEmpty()) {
            textPaint.textSize = dp(13f)
            val msg = "স্ক্রিন সংযুক্ত করলে শনাক্ত ক্যান্ডেল এখানে দেখা যাবে"
            canvas.drawText(msg, dp(16f), h / 2f, textPaint)
            return
        }
        val visible = candles.takeLast(28)
        val minY = visible.minOf { it.top }.toFloat()
        val maxY = visible.maxOf { it.bottom }.toFloat()
        val span = max(1f, maxY - minY)
        val slot = (w - dp(28f)) / visible.size
        visible.forEachIndexed { index, c ->
            val x = dp(14f) + slot * (index + 0.5f)
            val y1 = dp(12f) + (c.top - minY) / span * (h - dp(24f))
            val y2 = dp(12f) + (c.bottom - minY) / span * (h - dp(24f))
            val color = if (c.direction == "GREEN") Color.rgb(35,205,143) else Color.rgb(244,82,94)
            wickPaint.color = color
            bodyPaint.color = color
            canvas.drawLine(x, y1, x, y2, wickPaint)
            val bodyHeight = max(dp(5f), (y2 - y1) * 0.58f)
            canvas.drawRoundRect(x - dp(4f), (y1 + y2) / 2f - bodyHeight / 2f, x + dp(4f), (y1 + y2) / 2f + bodyHeight / 2f, dp(1f), dp(1f), bodyPaint)
        }
        textPaint.textSize = dp(10f)
        canvas.drawText("স্ক্রিন থেকে শনাক্ত · আনুমানিক অবস্থান", dp(12f), h - dp(5f), textPaint)
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density
}
