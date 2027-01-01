/*
 * Copyright (C) 2021 Chaldeaprjkt
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.scalar.gamespace.widget

import android.content.Context
import android.os.PowerManager
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import org.scalar.gamespace.R
import org.scalar.gamespace.data.UserGame
import org.scalar.gamespace.utils.batteryLevel
import org.scalar.gamespace.utils.di.ServiceViewEntryPoint
import org.scalar.gamespace.utils.dp
import org.scalar.gamespace.utils.entryPointOf
import kotlin.math.roundToInt

class PanelView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    interface Actions {
        fun onScreenshot()
        fun onRecord()
        fun onFpsToggled()
        fun onMore()
    }

    private val deps by lazy { context.entryPointOf<ServiceViewEntryPoint>() }
    private val appSettings by lazy { deps.appSettings() }
    private val powerManager by lazy { context.getSystemService(PowerManager::class.java) }

    private val fps by lazy { findViewById<TextView>(R.id.panel_fps) }
    private val temp by lazy { findViewById<TextView>(R.id.panel_temp) }
    private val timeLeft by lazy { findViewById<TextView>(R.id.panel_time_left) }
    private val battery by lazy { findViewById<TextView>(R.id.panel_battery) }
    private val graph by lazy { findViewById<FpsGraphView>(R.id.panel_graph) }
    private val mode by lazy { findViewById<ModeSelector>(R.id.panel_mode) }

    private var ticks = 0
    private val refresh = object : Runnable {
        override fun run() {
            updateStats()
            if (ticks++ % BATTERY_TICKS == 0) updateBattery()
            postDelayed(this, REFRESH_MS)
        }
    }

    var relativeY = 0
    var actions: Actions? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.panel_view, this, true)
        isClickable = true
        isFocusable = true

        mode.onModeSelected = {
            deps.gameModeUtils().setActiveGameMode(deps.systemSettings(), it)
        }
        findViewById<View>(R.id.tile_screenshot).setOnClickListener { actions?.onScreenshot() }
        findViewById<View>(R.id.tile_record).setOnClickListener { actions?.onRecord() }
        findViewById<View>(R.id.tile_more).setOnClickListener { actions?.onMore() }
        bindToggle(R.id.tile_silence, { appSettings.autoDndEnabled }) {
            deps.dndController().setEnabled(it)
        }
        bindToggle(R.id.tile_gestures, { appSettings.lockGesture }) {
            appSettings.lockGesture = it
            deps.screenUtils().lockGesture = it
        }
        bindToggle(R.id.tile_brightness, { appSettings.noAutoBrightness }) {
            deps.gameSession().setBrightnessLocked(it)
        }
        bindToggle(R.id.tile_awake, { appSettings.stayAwake }) {
            appSettings.stayAwake = it
            deps.screenUtils().stayAwake = it
        }
        bindToggle(R.id.tile_fps, { appSettings.showFps }) {
            appSettings.showFps = it
            actions?.onFpsToggled()
        }
    }

    private fun bindToggle(id: Int, current: () -> Boolean, apply: (Boolean) -> Unit) {
        findViewById<View>(id).apply {
            isSelected = current()
            setOnClickListener {
                isSelected = !isSelected
                apply(isSelected)
            }
        }
    }

    fun setRecordingAvailable(available: Boolean) {
        findViewById<View>(R.id.tile_record).apply {
            isEnabled = available
            alpha = if (available) 1f else 0.4f
        }
    }

    fun setRecording(recording: Boolean) {
        findViewById<View>(R.id.tile_record).isSelected = recording
    }

    private fun bindGame(game: UserGame?) {
        val info = game?.let {
            runCatching { context.packageManager.getApplicationInfo(it.packageName, 0) }.getOrNull()
        }
        findViewById<GameIconView>(R.id.panel_game_icon).apply {
            isVisible = info != null
            icon = info?.loadUnbadgedIcon(context.packageManager)
        }
        findViewById<TextView>(R.id.panel_game_name).text =
            info?.loadLabel(context.packageManager) ?: context.getString(R.string.settings_title)
        game?.let { mode.mode = it.mode }
    }

    private fun updateStats() {
        val samples = deps.sessionRecorder().recent(FpsGraphView.POINTS)
        val last = samples.lastOrNull()
        val none = context.getString(R.string.no_value)
        fps.text = last?.fps?.takeIf { it > 0f }?.roundToInt()?.toString() ?: none
        temp.text = last?.battTemp?.takeIf { it.isFinite() }
            ?.let { context.getString(R.string.degrees, it.roundToInt()) } ?: none
        graph.values = samples.map { it.fps }.dropWhile { it <= 0f }
    }

    private fun updateBattery() {
        battery.text = context.getString(R.string.percent, context.batteryLevel)
        timeLeft.text = powerManager.batteryDischargePrediction?.toMinutes()
            ?.let { "%d:%02d".format(it / 60, it % 60) } ?: context.getString(R.string.no_value)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        bindGame(deps.gameModeUtils().activeGame)
        applyRelativeLocation()
        ticks = 0
        refresh.run()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(refresh)
        super.onDetachedFromWindow()
    }

    private fun applyRelativeLocation() {
        doOnLayout {
            val safeArea = rootWindowInsets.getInsets(WindowInsets.Type.systemBars())
            val minY = safeArea.top + 12.dp
            val maxY = (parent as View).height - safeArea.bottom - height - 12.dp
            y = relativeY.coerceIn(minOf(minY, maxY), maxOf(minY, maxY)).toFloat()
        }
    }

    private companion object {
        const val REFRESH_MS = 1000L
        const val BATTERY_TICKS = 30
    }
}
