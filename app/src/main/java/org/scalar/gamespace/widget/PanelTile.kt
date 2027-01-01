/*
 * SPDX-FileCopyrightText: Project Scalar
 * SPDX-License-Identifier: Apache-2.0
 */
package org.scalar.gamespace.widget

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.scalar.gamespace.R

class PanelTile @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        LayoutInflater.from(context).inflate(R.layout.panel_tile, this, true)
        val a = context.obtainStyledAttributes(attrs, R.styleable.PanelTile)
        findViewById<ImageView>(R.id.tile_icon)
            .setImageDrawable(a.getDrawable(R.styleable.PanelTile_android_src))
        findViewById<TextView>(R.id.tile_title).text =
            a.getText(R.styleable.PanelTile_android_text)
        a.recycle()
    }
}
