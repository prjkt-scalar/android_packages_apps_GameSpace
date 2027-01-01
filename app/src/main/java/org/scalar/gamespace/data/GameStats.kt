/*
 * SPDX-FileCopyrightText: Project Scalar
 * SPDX-License-Identifier: Apache-2.0
 */
package org.scalar.gamespace.data

import android.content.Context
import kotlin.math.roundToInt

/** What the last session of a game looked like. Values that could not be measured are null. */
data class GameSummary(val fps: Int?, val maxTemp: Int?, val drainPerHour: Int?)

class GameStats(context: Context) {

    private val prefs = context.getSharedPreferences("game_stats", Context.MODE_PRIVATE)

    fun of(packageName: String): GameSummary? =
        prefs.getString(packageName, null)?.split(";")?.takeIf { it.size == 3 }
            ?.map { it.toIntOrNull() }
            ?.let { GameSummary(it[0], it[1], it[2]) }

    fun save(packageName: String, samples: List<MetricSample>) {
        if (samples.isEmpty()) return
        val fps = samples.map { it.fps }.filter { it > 0f }
        val temp = samples.map { it.battTemp }.filter { it.isFinite() }.maxOrNull()
        val duration = samples.last().ts - samples.first().ts
        val drop = samples.first().level - samples.last().level
        // The level only moves in whole percents, a short session says nothing
        val drain = if (duration >= MIN_DRAIN_MS && drop >= 0) drop * HOUR_MS / duration else null
        prefs.edit().putString(
            packageName,
            listOf(
                if (fps.isEmpty()) null else fps.average().roundToInt(),
                temp?.roundToInt(),
                drain,
            ).joinToString(";") { it?.toString().orEmpty() }
        ).apply()
    }

    fun remove(packageName: String) = prefs.edit().remove(packageName).apply()

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val MIN_DRAIN_MS = 600_000L
    }
}
