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
package org.scalar.gamespace.utils.di

import android.content.Context
import com.google.gson.Gson
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.scalar.gamespace.data.AppSettings
import org.scalar.gamespace.data.GameLibrary
import org.scalar.gamespace.data.GameSession
import org.scalar.gamespace.data.GameStats
import org.scalar.gamespace.data.SessionRecorder
import org.scalar.gamespace.data.SystemSettings
import org.scalar.gamespace.utils.DndController
import org.scalar.gamespace.utils.GameModeUtils
import org.scalar.gamespace.utils.ScreenUtils
import javax.inject.Singleton


@Module
@InstallIn(SingletonComponent::class)
object MainModule {
    @Provides
    fun provideBaseGson() = Gson()

    @Provides
    @Singleton
    fun provideScreenUtils(@ApplicationContext context: Context) = ScreenUtils(context)

    @Provides
    @Singleton
    fun provideGameModeUtils(@ApplicationContext context: Context) = GameModeUtils(context)

    @Provides
    @Singleton
    fun provideAppSettings(@ApplicationContext context: Context) = AppSettings(context)

    @Provides
    @Singleton
    fun provideSystemSettings(@ApplicationContext context: Context, gameModeUtils: GameModeUtils) =
        SystemSettings(context, gameModeUtils)

    @Singleton
    @Provides
    fun provideDndController(@ApplicationContext context: Context, appSettings: AppSettings): DndController {
        return DndController(context, appSettings)
    }

    @Provides
    @Singleton
    fun provideGameStats(@ApplicationContext context: Context) = GameStats(context)

    @Provides
    @Singleton
    fun provideGameLibrary(
        @ApplicationContext context: Context,
        systemSettings: SystemSettings,
        gameModeUtils: GameModeUtils,
        stats: GameStats
    ) = GameLibrary(context, systemSettings, gameModeUtils, stats)

    @Provides
    @Singleton
    fun provideSessionRecorder(
        @ApplicationContext context: Context,
        gson: Gson,
        stats: GameStats
    ) = SessionRecorder(context, gson, stats)

    @Provides
    @Singleton
    fun provideGameSession(
        @ApplicationContext context: Context,
        appSettings: AppSettings,
        systemSettings: SystemSettings,
        gson: Gson
    ) = GameSession(context, appSettings, systemSettings, gson)
}
