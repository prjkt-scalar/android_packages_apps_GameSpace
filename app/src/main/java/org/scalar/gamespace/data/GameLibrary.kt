/*
 * SPDX-FileCopyrightText: Project Scalar
 * SPDX-License-Identifier: Apache-2.0
 */
package org.scalar.gamespace.data

import android.app.ActivityTaskManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.UserHandle
import android.util.Log
import android.window.TaskSnapshotManager
import org.scalar.gamespace.utils.GameModeUtils

data class Game(
    val info: ApplicationInfo,
    val label: String,
    val mode: Int,
    val playTime: Long,
    val lastPlayed: Long,
    val summary: GameSummary?,
) {
    val packageName: String get() = info.packageName
}

class GameLibrary(
    private val context: Context,
    private val systemSettings: SystemSettings,
    private val gameModeUtils: GameModeUtils,
    private val stats: GameStats,
) {

    /** The installed games, the last played one first. */
    fun load(): List<Game> {
        val pm = context.packageManager
        val now = System.currentTimeMillis()
        val usage = context.getSystemService(UsageStatsManager::class.java)
            .queryAndAggregateUsageStats(now - WEEK_MS, now)
        return systemSettings.userGames.mapNotNull { game ->
            val info = try {
                pm.getApplicationInfo(game.packageName, PackageManager.ApplicationInfoFlags.of(0))
            } catch (e: PackageManager.NameNotFoundException) {
                return@mapNotNull null
            }
            val used = usage[game.packageName]
            Game(
                info, info.loadLabel(pm).toString(), game.mode,
                used?.totalTimeInForeground ?: 0L, used?.lastTimeUsed ?: 0L,
                stats.of(game.packageName)
            )
        }.sortedWith(compareByDescending<Game> { it.lastPlayed }.thenBy { it.label.lowercase() })
    }

    /** The picture Recents has of the game, null when there is none. */
    fun lastView(packageName: String): Bitmap? = try {
        ActivityTaskManager.getInstance()
            .getRecentTasks(MAX_TASKS, 0, UserHandle.myUserId())
            .firstOrNull { it.baseIntent.component?.packageName == packageName }
            ?.let {
                TaskSnapshotManager.getInstance()
                    .getTaskSnapshot(it.taskId, TaskSnapshotManager.RESOLUTION_ANY)
            }
            ?.takeIf { it.isRealSnapshot }
            ?.wrapToBitmap()
    } catch (e: Exception) {
        Log.w(TAG, "No snapshot of $packageName", e)
        null
    }

    fun setMode(packageName: String, mode: Int) {
        gameModeUtils.setGameModeFor(packageName, systemSettings, mode)
    }

    fun add(packageName: String) {
        val games = systemSettings.userGames
        if (games.none { it.packageName == packageName }) {
            systemSettings.userGames = games + UserGame(packageName)
        }
        gameModeUtils.setGameCategory(packageName, true)
        gameModeUtils.setIntervention(packageName, GameConfig.ModeBuilder.build())
    }

    fun remove(packageName: String) {
        systemSettings.userGames = systemSettings.userGames.filter { it.packageName != packageName }
        gameModeUtils.setIntervention(packageName, null)
        gameModeUtils.setGameCategory(packageName, false)
        gameModeUtils.setAngleUsed(packageName, false)
        stats.remove(packageName)
    }

    private companion object {
        const val TAG = "GameLibrary"
        const val MAX_TASKS = 50
        const val WEEK_MS = 7 * 24 * 3_600_000L
    }
}
