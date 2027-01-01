/*
 * SPDX-FileCopyrightText: 2027 Project Scalar
 * SPDX-License-Identifier: Apache-2.0
 */
package org.scalar.gamespace.gamebar

import android.app.ActivityTaskManager
import android.app.KeyguardManager
import android.app.TaskStackListener
import android.app.WindowConfiguration
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.RemoteException
import android.service.games.CreateGameSessionRequest
import android.service.games.GameService
import android.service.games.GameSession
import android.service.games.GameSessionService
import android.util.Log
import android.view.Display
import org.scalar.gamespace.utils.di.ServiceViewEntryPoint
import org.scalar.gamespace.utils.entryPointOf

/**
 * Starts a session when one of the user's games comes to the front, and ends it when the game
 * leaves or the screen turns off. The system keeps this bound while it is enabled, which is only
 * the case once there is a game in the list.
 */
class GameDetector : GameService() {

    private val settings by lazy { entryPointOf<ServiceViewEntryPoint>().systemSettings() }
    private val powerManager by lazy { getSystemService(PowerManager::class.java) }
    private val keyguardManager by lazy { getSystemService(KeyguardManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private val update = Runnable { update() }

    private var isListening = false
    private var activeGame: String? = null

    private val taskListener = object : TaskStackListener() {
        override fun onTaskFocusChanged(taskId: Int, focused: Boolean) {
            if (focused) scheduleUpdate()
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = scheduleUpdate()
    }

    override fun onConnected() {
        if (isListening) return
        isListening = true
        ActivityTaskManager.getService().registerTaskStackListener(taskListener)
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        update()
    }

    override fun onDisconnected() = release()

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun release() {
        if (!isListening) return
        isListening = false
        ActivityTaskManager.getService().unregisterTaskStackListener(taskListener)
        unregisterReceiver(screenReceiver)
        handler.removeCallbacks(update)
        setActiveGame(null)
    }

    private fun scheduleUpdate() {
        handler.removeCallbacks(update)
        handler.post(update)
    }

    private fun update() {
        if (isListening) setActiveGame(findActiveGame())
    }

    private fun setActiveGame(game: String?) {
        if (game == activeGame) return
        if (activeGame != null) SessionService.stop(this)
        activeGame = game
        if (game != null) SessionService.start(this, game)
    }

    private fun findActiveGame(): String? {
        if (!powerManager.isInteractive || keyguardManager.isKeyguardLocked) return null
        val task = try {
            ActivityTaskManager.getService().focusedRootTaskInfo
        } catch (e: RemoteException) {
            Log.w(TAG, "No focused task", e)
            null
        } ?: return null
        // A floating window over the game does not end the session
        if (task.displayId != Display.DEFAULT_DISPLAY ||
            task.windowingMode == WindowConfiguration.WINDOWING_MODE_FREEFORM
        ) return activeGame
        val packageName = task.topActivity?.packageName ?: return null
        return packageName.takeIf { settings.userGames.any { game -> game.packageName == it } }
    }

    private companion object {
        const val TAG = "GameDetector"
    }
}

/** A [GameService] has to name one. It is never asked for a session, the panel is our own window. */
class GameOverlayService : GameSessionService() {
    override fun onNewSession(request: CreateGameSessionRequest): GameSession =
        object : GameSession() {}
}
