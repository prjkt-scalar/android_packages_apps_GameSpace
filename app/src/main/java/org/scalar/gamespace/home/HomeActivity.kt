/*
 * SPDX-FileCopyrightText: Project Scalar
 * SPDX-License-Identifier: Apache-2.0
 */
package org.scalar.gamespace.home

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.children
import androidx.core.view.isVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.scalar.gamespace.R
import org.scalar.gamespace.data.Game
import org.scalar.gamespace.preferences.appselector.AppSelectorActivity
import org.scalar.gamespace.settings.PerAppSettingsActivity
import org.scalar.gamespace.settings.PerAppSettingsFragment
import org.scalar.gamespace.settings.SettingsActivity
import org.scalar.gamespace.utils.batteryLevel
import org.scalar.gamespace.utils.di.ServiceViewEntryPoint
import org.scalar.gamespace.utils.dp
import org.scalar.gamespace.utils.entryPointOf
import org.scalar.gamespace.widget.GameIconView
import org.scalar.gamespace.widget.ModeSelector

class HomeActivity : ComponentActivity() {

    private val deps by lazy { entryPointOf<ServiceViewEntryPoint>() }
    private val library by lazy { deps.gameLibrary() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loadJob: Job? = null
    private var backdropJob: Job? = null

    private var games = emptyList<Game>()
    private var selected: String? = null

    private val rail by lazy { findViewById<LinearLayout>(R.id.home_games) }
    private val backdrop by lazy { findViewById<ImageView>(R.id.home_backdrop) }
    private val mode by lazy { findViewById<ModeSelector>(R.id.home_mode) }

    private val addGame = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        result.data?.getStringExtra(AppSelectorActivity.EXTRA_APP)?.let {
            library.add(it)
            selected = it
            load()
        }
    }

    private val gameSettings = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        result.data?.getStringExtra(PerAppSettingsFragment.PREF_UNREGISTER)?.let {
            library.remove(it)
            load()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)
        selected = savedInstanceState?.getString(KEY_SELECTED)

        window.setDecorFitsSystemWindows(false)
        window.insetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
        findViewById<View>(R.id.home_content).setOnApplyWindowInsetsListener { view, insets ->
            val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
            view.setPadding(cutout.left, 0, cutout.right, 0)
            insets
        }
        findViewById<View>(R.id.home_scrim).background = createScrim()

        mode.onModeSelected = { value ->
            current()?.let { game ->
                library.setMode(game.packageName, value)
                games = games.map { if (it === game) it.copy(mode = value) else it }
            }
        }
        val settings = deps.appSettings()
        bindToggle(R.id.home_silence, settings::autoDndEnabled)
        bindToggle(R.id.home_gestures, settings::lockGesture)
        bindToggle(R.id.home_brightness, settings::noAutoBrightness)
        bindToggle(R.id.home_awake, settings::stayAwake)
        findViewById<View>(R.id.home_more).setOnClickListener { openSettings() }
        findViewById<View>(R.id.home_play).setOnClickListener { play() }
    }

    override fun onResume() {
        super.onResume()
        findViewById<TextView>(R.id.home_battery).text = getString(R.string.percent, batteryLevel)
        load()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SELECTED, selected)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun current() = games.firstOrNull { it.packageName == selected }

    private fun load() {
        loadJob?.cancel()
        loadJob = scope.launch {
            val (loaded, icons) = withContext(Dispatchers.IO) {
                val list = library.load()
                list to list.map { it.info.loadUnbadgedIcon(packageManager) }
            }
            games = loaded
            rail.removeAllViews()
            games.forEachIndexed { i, game ->
                rail.addView(GameIconView(this@HomeActivity).apply {
                    icon = icons[i]
                    tag = game.packageName
                    contentDescription = game.label
                    setOnClickListener { select(game) }
                })
            }
            rail.addView(ImageButton(this@HomeActivity).apply {
                setImageResource(R.drawable.ic_add)
                imageTintList = getColorStateList(android.R.color.white)
                background = null
                contentDescription = getString(R.string.home_add)
                setOnClickListener { openSelector() }
            }, LinearLayout.LayoutParams(48.dp, 48.dp))
            (current() ?: games.firstOrNull())?.let { select(it) } ?: showEmpty()
        }
    }

    private fun select(game: Game) {
        selected = game.packageName
        rail.children.filterIsInstance<GameIconView>().forEach {
            val active = it.tag == selected
            it.isSelected = active
            it.alpha = if (active) 1f else 0.62f
            val size = if (active) 68.dp else 46.dp
            it.layoutParams = LinearLayout.LayoutParams(size, size).apply {
                topMargin = if (active) 4.dp else 9.dp
                bottomMargin = topMargin
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }

        findViewById<TextView>(R.id.home_title).text = game.label
        findViewById<TextView>(R.id.home_summary).text = describe(game)
        val stats = game.summary
        findViewById<View>(R.id.home_stats).isVisible = stats != null
        setStat(R.id.home_fps, stats?.fps?.toString())
        setStat(R.id.home_temp, stats?.maxTemp?.let { getString(R.string.degrees, it) })
        setStat(R.id.home_drain, stats?.drainPerHour?.let { getString(R.string.percent, it) })
        mode.isVisible = true
        mode.mode = game.mode
        findViewById<TextView>(R.id.home_play).setText(R.string.home_play)
        showBackdrop(game.packageName)
    }

    private fun showEmpty() {
        selected = null
        findViewById<TextView>(R.id.home_title).setText(R.string.home_empty_title)
        findViewById<TextView>(R.id.home_summary).setText(R.string.home_empty_summary)
        findViewById<View>(R.id.home_stats).isVisible = false
        mode.isVisible = false
        findViewById<TextView>(R.id.home_play).setText(R.string.home_add)
        backdropJob?.cancel()
        backdrop.setImageDrawable(null)
    }

    private fun setStat(id: Int, value: String?) {
        findViewById<TextView>(id).apply {
            text = value
            (parent as View).isVisible = value != null
        }
    }

    private fun describe(game: Game): String {
        val minutes = (game.playTime / DateUtils.MINUTE_IN_MILLIS).toInt()
        if (minutes == 0) return getString(R.string.home_not_played)
        val time = if (minutes < 60) getString(R.string.home_time_minutes, minutes)
            else getString(R.string.home_time_hours, minutes / 60, minutes % 60)
        val day = DateUtils.getRelativeTimeSpanString(
            game.lastPlayed, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS
        ).toString().lowercase()
        return getString(R.string.home_last_played, time, day)
    }

    private fun showBackdrop(packageName: String) {
        backdropJob?.cancel()
        backdropJob = scope.launch {
            val view = withContext(Dispatchers.IO) { library.lastView(packageName) }
            backdrop.setImageBitmap(view)
            backdrop.alpha = 0f
            backdrop.animate().alpha(1f).setDuration(250)
        }
    }

    private fun bindToggle(id: Int, setting: kotlin.reflect.KMutableProperty0<Boolean>) {
        findViewById<View>(id).apply {
            isSelected = setting.get()
            setOnClickListener {
                isSelected = !isSelected
                setting.set(isSelected)
            }
        }
    }

    private fun play() {
        val game = current() ?: return openSelector()
        packageManager.getLaunchIntentForPackage(game.packageName)?.let { startActivity(it) }
    }

    private fun openSelector() = addGame.launch(Intent(this, AppSelectorActivity::class.java))

    private fun openSettings() {
        val game = current()
            ?: return startActivity(Intent(this, SettingsActivity::class.java))
        gameSettings.launch(
            Intent(this, PerAppSettingsActivity::class.java)
                .putExtra(PerAppSettingsActivity.EXTRA_PACKAGE, game.packageName)
        )
    }

    /** Darkens the left and the bottom, so that the text stays readable on any picture. */
    private fun createScrim() = LayerDrawable(
        arrayOf(
            GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, fade(0.94f, 0.16f, 0.66f)),
            GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, fade(0.62f, 0f, 0.45f)),
        )
    )

    private fun fade(strength: Float, from: Float, to: Float) = IntArray(SCRIM_STEPS) {
        val t = ((it / (SCRIM_STEPS - 1f) - from) / (to - from)).coerceIn(0f, 1f)
        val alpha = strength * (1 - t * t * (3 - 2 * t))
        Color.argb(alpha, 0.03f, 0.035f, 0.043f)
    }

    private companion object {
        const val KEY_SELECTED = "selected"
        const val SCRIM_STEPS = 24
    }
}
