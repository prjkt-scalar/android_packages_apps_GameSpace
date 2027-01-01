/*
 * SPDX-FileCopyrightText: Project Scalar
 * SPDX-License-Identifier: Apache-2.0
 */
package org.scalar.gamespace.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View

/** Draws every game icon in the same shape. The selected one gets a ring. */
class GameIconView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val clip = Path()
    private val tile = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xff2b2d31.toInt() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(android.R.color.white)
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    var icon: Drawable? = null
        set(value) {
            field = value
            invalidate()
        }

    override fun setSelected(selected: Boolean) {
        super.setSelected(selected)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val icon = icon ?: return
        val gap = if (isSelected) 5 * density else 0f
        val size = minOf(width, height) - 2 * gap
        val left = (width - size) / 2
        val top = (height - size) / 2
        val radius = size * CORNER

        clip.rewind()
        clip.addRoundRect(left, top, left + size, top + size, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        if (icon is AdaptiveIconDrawable) {
            // The layers reach past the visible part of the icon
            val extra = size * AdaptiveIconDrawable.getExtraInsetFraction()
            listOfNotNull(icon.background, icon.foreground)
                .forEach { it.draw(canvas, left - extra, top - extra, size + 2 * extra) }
        } else {
            canvas.drawPaint(tile)
            val inner = size * LEGACY_SCALE
            icon.draw(canvas, left + (size - inner) / 2, top + (size - inner) / 2, inner)
        }
        canvas.restore()

        if (isSelected) {
            val half = ring.strokeWidth / 2
            canvas.drawRoundRect(
                left - gap + half, top - gap + half,
                left + size + gap - half, top + size + gap - half,
                radius + gap - half, radius + gap - half, ring
            )
        }
    }

    private fun Drawable.draw(canvas: Canvas, x: Float, y: Float, size: Float) {
        setBounds(x.toInt(), y.toInt(), (x + size).toInt(), (y + size).toInt())
        draw(canvas)
    }

    private companion object {
        const val CORNER = 0.3f
        const val LEGACY_SCALE = 0.72f
    }
}
