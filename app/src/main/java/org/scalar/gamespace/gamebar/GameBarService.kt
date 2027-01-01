/*
 * Copyright (C) 2021 Chaldeaprjkt
 * Copyright (C) 2022-2024 crDroid Android Project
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
package org.scalar.gamespace.gamebar

import android.app.Service
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Binder
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.*
import com.android.systemui.screenrecord.IRecordingCallback
import dagger.hilt.android.AndroidEntryPoint
import org.scalar.gamespace.R
import org.scalar.gamespace.data.AppSettings
import org.scalar.gamespace.data.SessionRecorder
import org.scalar.gamespace.settings.PerAppSettingsActivity
import org.scalar.gamespace.utils.*
import org.scalar.gamespace.widget.MenuSwitcher
import org.scalar.gamespace.widget.PanelView
import javax.inject.Inject

@AndroidEntryPoint(Service::class)
class GameBarService : Hilt_GameBarService() {

    @Inject lateinit var appSettings: AppSettings
    @Inject lateinit var screenUtils: ScreenUtils
    @Inject lateinit var danmakuService: DanmakuService
    @Inject lateinit var gameModeUtils: GameModeUtils
    @Inject lateinit var sessionRecorder: SessionRecorder

    private val wm by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private val inflater by lazy { LayoutInflater.from(this) }

    private var halfWidth = 0
    private var safeHeight = 0
    private var safeArea = 0

    private val barLayoutParam = WindowManager.LayoutParams(
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        width = WindowManager.LayoutParams.WRAP_CONTENT
        height = WindowManager.LayoutParams.WRAP_CONTENT
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        preferMinimalPostProcessing = true
        gravity = Gravity.TOP
    }

    private val panelLayoutParam = WindowManager.LayoutParams(
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        width = WindowManager.LayoutParams.MATCH_PARENT
        height = WindowManager.LayoutParams.MATCH_PARENT
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        gravity = Gravity.CENTER_VERTICAL
    }

    private lateinit var rootBarView: View
    private lateinit var barView: LinearLayout
    private lateinit var menuSwitcher: MenuSwitcher
    private lateinit var rootPanelView: LinearLayout
    private lateinit var panelView: PanelView

    private val binder = GameBarBinder()
    private val firstPaint = Runnable { initActions() }
    private var shouldClose = false
    private var isGameStarting = false

    private var showPanel = false
        set(value) {
            field = value
            if (value) {
                if (!::rootPanelView.isInitialized) {
                    setupPanelView()
                }
                if (!rootPanelView.isAttachedToWindow) {
                    placePanel()
                    wm.addView(rootPanelView, panelLayoutParam)
                    rootPanelView.fadeIn()
                }
                rootBarView.isVisible = false
            } else {
                rootBarView.fadeIn()
                if (safeAttached(::rootPanelView.isInitialized, rootPanelView)) {
                    rootPanelView.fadeOut {
                        rootPanelView.visibility = View.INVISIBLE
                        handler.postDelayed({
                            runCatching {
                                wm.removeView(rootPanelView)
                            }.onFailure { it.printStackTrace() }
                        }, 50)
                    }
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        val frame = FrameLayout(this)
        rootBarView = inflater.inflate(R.layout.window_util, frame, false)
        barView = rootBarView.findViewById(R.id.container_bar)
        menuSwitcher = rootBarView.findViewById(R.id.action_menu_switcher)
        applyOpacity()
        updateScreenMetrics()
        danmakuService.init()
    }

    private fun updateScreenMetrics() {
        val bounds = wm.maximumWindowMetrics.bounds
        halfWidth = bounds.width() / 2
        safeArea = statusbarHeight + 4.dp
        safeHeight = bounds.height() - safeArea
    }

    private fun applyOpacity() {
        val alphaValue = appSettings.menuOpacity / 100f
        barView.alpha = alphaValue
        menuSwitcher.alpha = alphaValue
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> onGameLeave()
            ACTION_START -> onGameStart()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent) = binder

    inner class GameBarBinder : Binder() {
        fun getService() = this@GameBarService
    }

    override fun onDestroy() {
        onGameLeave()
        danmakuService.destroy()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateScreenMetrics()
        if (!rootBarView.isVisible) {
            handler.removeCallbacks(firstPaint)
            handler.postDelayed({
                firstPaint.run()
                dockHandle()
            }, 100)
        } else {
            dockHandle()
        }
        danmakuService.updateConfiguration(newConfig)
    }

    fun onGameStart() {
        if (isGameStarting) return
        isGameStarting = true

        handler.post {
            if (!::rootBarView.isInitialized) return@post
            if (safeAttached(::rootBarView.isInitialized, rootBarView)) {
                isGameStarting = false
                return@post
            }

            shouldClose = false
            rootBarView.isVisible = false
            rootBarView.alpha = 0f
            wm.addView(rootBarView, barLayoutParam)
            handler.postDelayed(firstPaint, 500)
            isGameStarting = false
        }
    }

    fun onGameLeave() {
        shouldClose = true
        sessionRecorder.onFps = null
        handler.removeCallbacksAndMessages(null)

        runCatching {
            if (safeAttached(::rootPanelView.isInitialized, rootPanelView)) {
                wm.removeViewImmediate(rootPanelView)
            }
        }

        runCatching {
            if (safeAttached(::rootBarView.isInitialized, rootBarView)) {
                wm.removeViewImmediate(rootBarView)
            }
        }

        stopForeground(true)
        stopSelf()
    }

    private fun updateLayout(update: WindowManager.LayoutParams.() -> Unit = {}) {
        barLayoutParam.update()
        if (rootBarView.isAttachedToWindow) {
            wm.updateViewLayout(rootBarView, barLayoutParam)
        }
    }

    private fun initActions() {
        if (shouldClose) return
        rootBarView.fadeIn()
        barLayoutParam.x = appSettings.x
        barLayoutParam.y = appSettings.y
        dockHandle()
        bindHandle()
        sessionRecorder.onFps = menuSwitcher::onFps
    }

    private fun updateBackground() {
        barView.setBackgroundResource(
            when {
                menuSwitcher.isDragged -> R.drawable.bar_normal
                barLayoutParam.x < 0 -> R.drawable.bar_collapsed_start
                else -> R.drawable.bar_collapsed_end
            }
        )
    }

    private fun dockHandle() {
        barLayoutParam.x = if (barLayoutParam.x < 0) -halfWidth else halfWidth
        barLayoutParam.y = barLayoutParam.y.coerceIn(safeArea, safeHeight)
        updateBackground()
        menuSwitcher.update(barLayoutParam.x)
        updateLayout()
    }

    private fun setupPanelView() {
        rootPanelView = inflater.inflate(R.layout.window_panel, FrameLayout(this), false) as LinearLayout
        rootPanelView.alpha = 0f
        rootPanelView.visibility = View.INVISIBLE
        rootPanelView.setOnClickListener { showPanel = false }

        panelView = rootPanelView.findViewById(R.id.panel_view)
        panelView.alpha = appSettings.menuOpacity / 100f
        panelView.actions = panelActions
        bindRecorder()
    }

    private fun placePanel() {
        rootPanelView.gravity = if (barLayoutParam.x < 0) Gravity.START else Gravity.END
        rootPanelView.setPadding(14.dp, 0, 14.dp, 0)
        panelView.relativeY = barLayoutParam.y
    }

    private val panelActions = object : PanelView.Actions {
        override fun onScreenshot() {
            showPanel = false
            takeShot()
        }

        override fun onRecord() {
            val recorder = screenUtils.recorder ?: return
            if (recorder.isStarting) return
            if (recorder.isRecording) recorder.stopRecording() else recorder.startRecording()
            showPanel = false
        }

        override fun onFpsToggled() = menuSwitcher.update(barLayoutParam.x)

        override fun onMore() {
            val game = gameModeUtils.activeGame ?: return
            showPanel = false
            startActivity(
                Intent(this@GameBarService, PerAppSettingsActivity::class.java)
                    .putExtra(PerAppSettingsActivity.EXTRA_PACKAGE, game.packageName)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun takeShot() {
        // Wait for the panel to fade out, and keep the handle out of the picture too
        updateLayout { alpha = 0f }
        val afterShot = { updateLayout { alpha = 1f } }
        handler.postDelayed({
            runCatching {
                screenUtils.takeScreenshot { afterShot() }
            }.onFailure {
                it.printStackTrace()
                afterShot()
            }
        }, 400)
    }

    private fun bindHandle() {
        menuSwitcher.setOnClickListener { showPanel = true }
        menuSwitcher.registerDraggableTouchListener(
            initPoint = { Point(barLayoutParam.x, barLayoutParam.y) },
            listener = { x, y ->
                menuSwitcher.isDragged = true
                updateLayout {
                    this.x = x
                    this.y = y
                }
                updateBackground()
            },
            onComplete = {
                menuSwitcher.isDragged = false
                dockHandle()
                appSettings.x = barLayoutParam.x
                appSettings.y = barLayoutParam.y
            }
        )
    }

    private fun bindRecorder() {
        val recorder = screenUtils.recorder
        panelView.setRecordingAvailable(recorder != null)
        recorder?.addRecordingCallback(object : IRecordingCallback.Stub() {
            override fun onRecordingStart() {
                handler.post { panelView.setRecording(true) }
            }

            override fun onRecordingEnd() {
                handler.post { panelView.setRecording(false) }
            }
        })
    }

    fun View.fadeIn(duration: Long = 300L) {
        if (!isVisible || alpha < 1f) {
            alpha = 0f
            isVisible = true
            animate().alpha(1f).setDuration(duration).start()
        }
    }

    fun View.fadeOut(duration: Long = 300L, endAction: () -> Unit = {}) {
        if (isVisible && alpha > 0f) {
            animate().alpha(0f).setDuration(duration).withEndAction(endAction).start()
        } else {
            endAction()
        }
    }
    
    fun <T : View> safeAttached(initialized: Boolean, view: T): Boolean {
        if (!initialized) {
            return false
        }
        return view.isAttachedToWindow
    }

    companion object {
        const val TAG = "GameBar"
        const val ACTION_START = "GameBar.ACTION_START"
        const val ACTION_STOP = "GameBar.ACTION_STOP"
    }
}
