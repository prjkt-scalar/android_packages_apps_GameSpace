package org.scalar.gamespace.utils.di

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.scalar.gamespace.data.AppSettings
import org.scalar.gamespace.data.GameLibrary
import org.scalar.gamespace.data.GameSession
import org.scalar.gamespace.data.SessionRecorder
import org.scalar.gamespace.data.SystemSettings
import org.scalar.gamespace.utils.DndController
import org.scalar.gamespace.utils.GameModeUtils
import org.scalar.gamespace.utils.ScreenUtils


@EntryPoint
@InstallIn(SingletonComponent::class)
interface ServiceViewEntryPoint {
    fun appSettings(): AppSettings
    fun systemSettings(): SystemSettings
    fun screenUtils(): ScreenUtils
    fun gameModeUtils(): GameModeUtils
    fun dndController(): DndController
    fun gameSession(): GameSession
    fun sessionRecorder(): SessionRecorder
    fun gameLibrary(): GameLibrary
}
