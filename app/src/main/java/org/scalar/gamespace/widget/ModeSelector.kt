/*
 * SPDX-FileCopyrightText: Project Scalar
 * SPDX-License-Identifier: Apache-2.0
 */
package org.scalar.gamespace.widget

import android.app.GameManager
import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.children
import org.scalar.gamespace.R

class ModeSelector @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    var onModeSelected: ((Int) -> Unit)? = null

    var mode = GameManager.GAME_MODE_STANDARD
        set(value) {
            field = value
            children.forEach { it.isSelected = it.tag == value }
        }

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.ModeSelector)
        val background = a.getResourceId(R.styleable.ModeSelector_modeBackground, 0)
        val color = a.getColorStateList(R.styleable.ModeSelector_modeTextColor)
        val size = a.getDimension(R.styleable.ModeSelector_modeTextSize, 0f)
        val padding = a.getDimensionPixelSize(R.styleable.ModeSelector_modePadding, 0)
        val spacing = a.getDimensionPixelSize(R.styleable.ModeSelector_modeSpacing, 0)
        val fill = a.getBoolean(R.styleable.ModeSelector_modeFill, false)
        a.recycle()

        MODES.forEachIndexed { i, (value, label) ->
            addView(TextView(context, null, 0, R.style.Text_Bold).apply {
                setText(label)
                setTextColor(color)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size)
                setBackgroundResource(background)
                setPadding(padding, 0, padding, 0)
                gravity = Gravity.CENTER
                tag = value
                setOnClickListener {
                    if (mode != value) {
                        mode = value
                        onModeSelected?.invoke(value)
                    }
                }
            }, LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                if (fill) 1f else 0f
            ).apply { if (i > 0) marginStart = spacing })
        }
        mode = GameManager.GAME_MODE_STANDARD
    }

    private companion object {
        val MODES = listOf(
            GameManager.GAME_MODE_BATTERY to R.string.game_mode_battery,
            GameManager.GAME_MODE_STANDARD to R.string.game_mode_standard,
            GameManager.GAME_MODE_PERFORMANCE to R.string.game_mode_performance,
        )
    }
}
