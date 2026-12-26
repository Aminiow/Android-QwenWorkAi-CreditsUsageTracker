package com.aminio.creditstracker

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * Dependency-free vertical bar chart. Given (label, value) pairs it draws proportional bars with
 * the value on top and a short label beneath. Used for daily/monthly usage and source breakdowns.
 * Shows a hint instead of an empty chart when there is no real data yet.
 */
class BarChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var data: List<Pair<String, Double>> = emptyList()
    private var emptyText: String = "No data yet"

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.brand)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = 22f
        textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textSize = 20f
        textAlign = Paint.Align.CENTER
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = 26f
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    fun setData(values: List<Pair<String, Double>>, empty: String = "No data yet") {
        data = values
        emptyText = empty
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (data.isEmpty()) {
            canvas.drawText(emptyText, width / 2f, height / 2f, hintPaint)
            return
        }
        val w = width.toFloat()
        val h = height.toFloat()
        val topPad = 34f
        val bottomPad = 40f
        val chartH = h - topPad - bottomPad
        val max = data.maxOf { it.second }.let { if (it <= 0.0) 1.0 else it }
        val n = data.size
        val slot = w / n
        val barW = (slot * 0.55f).coerceAtMost(60f)

        for (i in data.indices) {
            val value = data[i].second
            val cx = slot * i + slot / 2f
            val barH = (value / max).toFloat() * chartH
            val top = topPad + (chartH - barH)
            rect.set(cx - barW / 2f, top, cx + barW / 2f, topPad + chartH)
            canvas.drawRoundRect(rect, 6f, 6f, barPaint)
            canvas.drawText(shortNum(value), cx, top - 8f, valuePaint)
            canvas.drawText(data[i].first, cx, h - 14f, textPaint)
        }
    }

    private fun shortNum(v: Double): String =
        if (v >= 1000) String.format(Locale.US, "%.1fk", v / 1000.0)
        else String.format(Locale.US, "%.0f", v)
}
