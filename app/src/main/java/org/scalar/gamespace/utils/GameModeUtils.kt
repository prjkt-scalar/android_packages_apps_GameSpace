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
package org.scalar.gamespace.utils

import android.app.GameManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.IDeviceIdleController
import android.os.RemoteException
import android.os.ServiceManager
import android.provider.DeviceConfig
import android.provider.Settings
import android.util.Log
import androidx.preference.PreferenceManager
import org.scalar.gamespace.R
import org.scalar.gamespace.data.GameConfig
import org.scalar.gamespace.data.GameConfig.Companion.asConfig
import org.scalar.gamespace.data.SystemSettings
import org.scalar.gamespace.data.UserGame
import javax.inject.Inject

class GameModeUtils @Inject constructor(private val context: Context) {

    private val db by lazy { PreferenceManager.getDefaultSharedPreferences(context) }
    private var manager: GameManager? = null
    var activeGame: UserGame? = null

    fun bind(manager: GameManager) {
        this.manager = manager
    }

    fun unbind() {
        manager = null
    }

    fun setIntervention(packageName: String, modeData: List<GameConfig>? = null) {
        if (modeData == null) {
            DeviceConfig.deleteProperty(DeviceConfig.NAMESPACE_GAME_OVERLAY, packageName)
        } else {
            DeviceConfig.setProperty(
                DeviceConfig.NAMESPACE_GAME_OVERLAY, packageName, modeData.asConfig(), false
            )
        }
    }

    /** The system has no game modes for an app without the game category, as many sideloaded are. */
    fun setGameCategory(packageName: String, isGame: Boolean) {
        val pm = context.packageManager
        val tagged = db.getStringSet(KEY_TAGGED, null).orEmpty()
        try {
            if (isGame) {
                val info = pm.getApplicationInfo(packageName, 0)
                if (info.category != ApplicationInfo.CATEGORY_UNDEFINED) return
                pm.setApplicationCategoryHint(packageName, ApplicationInfo.CATEGORY_GAME)
                db.edit().putStringSet(KEY_TAGGED, tagged + packageName).apply()
            } else if (packageName in tagged) {
                db.edit().putStringSet(KEY_TAGGED, tagged - packageName).apply()
                pm.setApplicationCategoryHint(packageName, ApplicationInfo.CATEGORY_UNDEFINED)
            }
        } catch (e: PackageManager.NameNotFoundException) {
            Log.w(TAG, "$packageName is gone")
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Can't change the category of $packageName", e)
        }
    }

    fun setActiveGameMode(systemSettings: SystemSettings, mode: Int) {
        val packageName = activeGame?.packageName ?: return
        manager?.setGameMode(packageName, mode)
        activeGame = setGameModeFor(packageName, systemSettings, mode)
    }

    fun setGameModeFor(packageName: String, systemSettings: SystemSettings, mode: Int): UserGame {
        val data = UserGame(packageName, mode)
        systemSettings.userGames = systemSettings.userGames
            .filter { x -> x.packageName != packageName }
            .toMutableList()
            .apply { add(data) }

        return data
    }

    fun setupBatteryMode(enable: Boolean) {
        val svc = IDeviceIdleController.Stub.asInterface(
            ServiceManager.getService(Context.DEVICE_IDLE_CONTROLLER)
        )
        try {
            val isListed = svc?.isPowerSaveWhitelistApp(context.packageName) ?: false
            if (enable && !isListed) {
                svc?.addPowerSaveWhitelistApp(context.packageName)
            } else if (!enable && isListed) {
                svc?.removePowerSaveWhitelistApp(context.packageName)
            }
        } catch (e: RemoteException) {
            e.printStackTrace()
        }
    }


    fun findAnglePackage(): ActivityInfo? {
        val intent = Intent(ACTION_ANGLE_FOR_ANDROID)
        val flags = PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_SYSTEM_ONLY.toLong())
        val info = context.packageManager.queryIntentActivities(intent, flags)
        return info.firstOrNull()?.activityInfo
    }

    fun isAngleUsed(packageName: String?) = packageName?.let { pkg ->
        val index = angleSelection(Settings.Global.ANGLE_GL_DRIVER_SELECTION_PKGS)
            .indexOf(pkg)
        index >= 0 && angleSelection(Settings.Global.ANGLE_GL_DRIVER_SELECTION_VALUES)
            .getOrNull(index) == ANGLE_DRIVER_ANGLE
    } ?: false

    fun setAngleUsed(packageName: String, useAngle: Boolean) {
        val packages = angleSelection(Settings.Global.ANGLE_GL_DRIVER_SELECTION_PKGS)
            .toMutableList()
        val values = angleSelection(Settings.Global.ANGLE_GL_DRIVER_SELECTION_VALUES)
            .toMutableList()
        val index = packages.indexOf(packageName)
        if (index >= 0 && index >= values.size) return
        if (useAngle) {
            if (index >= 0) {
                values[index] = ANGLE_DRIVER_ANGLE
            } else {
                packages.add(packageName)
                values.add(ANGLE_DRIVER_ANGLE)
            }
        } else if (index >= 0) {
            packages.removeAt(index)
            values.removeAt(index)
        } else {
            return
        }
        Settings.Global.putString(
            context.contentResolver,
            Settings.Global.ANGLE_GL_DRIVER_SELECTION_PKGS,
            packages.joinToString(",")
        )
        Settings.Global.putString(
            context.contentResolver,
            Settings.Global.ANGLE_GL_DRIVER_SELECTION_VALUES,
            values.joinToString(",")
        )
    }

    private fun angleSelection(key: String) =
        Settings.Global.getString(context.contentResolver, key)
            ?.split(",")
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

    fun downscaleFactorOf(packageName: String?) = packageName?.let { pkg ->
        DeviceConfig.getString(DeviceConfig.NAMESPACE_GAME_OVERLAY, pkg, null)
            ?.split(":")
            ?.firstOrNull { it.contains("mode=${GameManager.GAME_MODE_PERFORMANCE}") }
            ?.split(",")
            ?.firstOrNull { it.startsWith("downscaleFactor=") }
            ?.substringAfter('=')
            ?.toFloatOrNull()
    } ?: GameConfig.NO_DOWNSCALE

    companion object {
        private const val TAG = "GameModeUtils"
        private const val KEY_TAGGED = "tagged_games"
        const val defaultPreferredMode = GameManager.GAME_MODE_STANDARD
        const val ACTION_ANGLE_FOR_ANDROID = "android.app.action.ANGLE_FOR_ANDROID"
        const val ANGLE_DRIVER_ANGLE = "angle"

        fun Context.describeGameMode(mode: Int) =
            resources.getStringArray(R.array.game_mode_names)[mode] ?: "Unsupported"
    }
}
