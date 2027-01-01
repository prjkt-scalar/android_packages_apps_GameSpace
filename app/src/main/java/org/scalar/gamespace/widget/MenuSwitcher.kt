package org.scalar.gamespace.widget

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import org.scalar.gamespace.R
import org.scalar.gamespace.utils.di.ServiceViewEntryPoint
import org.scalar.gamespace.utils.entryPointOf
import kotlin.math.roundToInt

/** The handle at the edge of the screen. Shows an arrow or the frame rate. */
class MenuSwitcher @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val appSettings by lazy { context.entryPointOf<ServiceViewEntryPoint>().appSettings() }
    private val content: TextView
    private var showFps = false

    var isDragged = false

    init {
        LayoutInflater.from(context).inflate(R.layout.bar_menu_switcher, this, true)
        content = findViewById(R.id.menu_content)
    }

    fun update(location: Int) {
        showFps = appSettings.showFps
        content.text = if (showFps) context.getString(R.string.no_value) else null
        content.setCompoundDrawablesRelativeWithIntrinsicBounds(
            0,
            when {
                showFps -> 0
                location > 0 -> R.drawable.ic_arrow_right
                else -> R.drawable.ic_arrow_left
            }, 0, 0
        )
    }

    fun onFps(fps: Float) {
        if (showFps) content.text = fps.roundToInt().toString()
    }
}
