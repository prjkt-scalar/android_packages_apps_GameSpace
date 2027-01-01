/*
 * Copyright (C) 2021 Chaldeaprjkt
 *               2022 crDroid Android Project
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
package org.scalar.gamespace.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.UserHandle
import android.provider.Settings
import androidx.preference.PreferenceManager
import org.scalar.gamespace.gamebar.GameDetector
import org.scalar.gamespace.utils.GameModeUtils
import javax.inject.Inject

class SystemSettings @Inject constructor(
    private val context: Context,
    private val gameModeUtils: GameModeUtils
) {

    private val resolver = context.contentResolver
    private val db by lazy { PreferenceManager.getDefaultSharedPreferences(context) }

    var headsup
        get() = Settings.Global.getInt(
            resolver, Settings.Global.HEADS_UP_NOTIFICATIONS_ENABLED, 1) == 1
        set(it) {
            Settings.Global.putInt(
                resolver, Settings.Global.HEADS_UP_NOTIFICATIONS_ENABLED,
                it.toInt()
            )
        }

    var autoBrightness
        get() =
            Settings.System.getIntForUser(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                UserHandle.USER_CURRENT
            ) ==
                    Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        set(auto) {
            Settings.System.putIntForUser(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                if (auto) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                UserHandle.USER_CURRENT
            )
        }

    var threeScreenshot
        get() = Settings.System.getIntForUser(
            resolver, Settings.System.THREE_FINGER_SCREENSHOT, 0,
            UserHandle.USER_CURRENT
        )
        set(value) {
            Settings.System.putIntForUser(
                resolver, Settings.System.THREE_FINGER_SCREENSHOT,
                value, UserHandle.USER_CURRENT
            )
        }

    var userGames
        get() = db.getString(KEY_GAMES, null)
            ?.split(";")
            ?.filter { it.isNotEmpty() }
            ?.map { UserGame.fromSettings(it) } ?: emptyList()
        set(games) {
            db.edit().putString(KEY_GAMES, games.joinToString(";")).apply()
            gameModeUtils.setupBatteryMode(games.isNotEmpty())
            context.packageManager.setComponentEnabledSetting(
                ComponentName(context, GameDetector::class.java),
                if (games.isEmpty()) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                else PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }

    var adbEnabled
        get() = Settings.Global.getInt(
            resolver, Settings.Global.ADB_ENABLED, 0
        ) == 1
        set(it) {
            Settings.Global.putInt(
                resolver, Settings.Global.ADB_ENABLED,
                it.toInt()
            )
        }

    private fun Boolean.toInt() = if (this) 1 else 0

    private companion object {
        const val KEY_GAMES = "games"
    }
}
