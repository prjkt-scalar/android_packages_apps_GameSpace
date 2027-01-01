/*
 * SPDX-FileCopyrightText: Project Scalar
 * SPDX-License-Identifier: Apache-2.0
 */
package org.scalar.gamespace.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/** The frame rate of the last minute as one line. */
class FpsGraphView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val path = Path()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(android.R.color.white)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.6f * density
    }
    private val base = Paint().apply {
        color = 0x24ffffff
        strokeWidth = density
    }

    var values: List<Float> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val bottom = height - density
        canvas.drawLine(0f, bottom, width.toFloat(), bottom, base)
        if (values.size < 2) return

        // Half of the best rate is the floor, so that a drop stays easy to see
        val top = maxOf(values.max(), 1f)
        val low = top / 2
        val inset = line.strokeWidth
        val step = width / (POINTS - 1f)
        val start = width - step * (values.size - 1)
        path.rewind()
        values.forEachIndexed { i, fps ->
            val part = (fps.coerceAtLeast(low) - low) / (top - low)
            val y = inset + (bottom - 2 * inset) * (1 - part)
            if (i == 0) path.moveTo(start, y) else path.lineTo(start + step * i, y)
        }
        canvas.drawPath(path, line)
    }

    companion object {
        const val POINTS = 60
    }
}
