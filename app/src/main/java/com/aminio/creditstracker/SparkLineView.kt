package com.aminio.creditstracker

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/** Minimal line chart of "available" balance over saved snapshots (newest on the right). */
class SparkLineView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var values: List<Double> = emptyList()

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = ContextCompat.getColor(context, R.color.brand)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.brand_soft)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.brand)
    }

    fun setValues(v: List<Double>) {
        values = v
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.size < 2) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ContextCompat.getColor(context, R.color.text_secondary)
                textSize = 28f
            }
            canvas.drawText(
                if (values.isEmpty()) "No saved data yet" else "1 reading — collect more to see a trend",
                12f, height / 2f, p
            )
            return
        }
        val w = width.toFloat()
        val h = height.toFloat()
        val pad = 10f
        val min = values.min()
        val max = values.max()
        val range = (max - min).let { if (it == 0.0) 1.0 else it }
        val stepX = (w - 2 * pad) / (values.size - 1)

        val path = Path()
        val fill = Path()
        for (i in values.indices) {
            val x = pad + i * stepX
            val y = pad + (1f - ((values[i] - min) / range).toFloat()) * (h - 2 * pad)
            if (i == 0) {
                path.moveTo(x, y)
                fill.moveTo(x, h - pad)
                fill.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(pad + (values.size - 1) * stepX, h - pad)
        fill.close()
        canvas.drawPath(fill, fillPaint)
        canvas.drawPath(path, linePaint)

        // last point dot
        val lastX = pad + (values.size - 1) * stepX
        val lastY = pad + (1f - ((values.last() - min) / range).toFloat()) * (h - 2 * pad)
        canvas.drawCircle(lastX, lastY, 7f, dotPaint)
    }
}
