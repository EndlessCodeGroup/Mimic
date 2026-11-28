// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.test

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import ru.endlesscode.mimic.level.LevelProgress
import ru.endlesscode.mimic.level.LevelProvider

/**
 * In-memory level provider with tracks at [paths]. By default, the player has all of them,
 * the first one is primary, and each has the default [levelProgress].
 */
internal class TestLevelProvider(
    override val id: String,
    vararg paths: String,
) : TestOperations(), LevelProvider {
    var playerTracks: List<String> = paths.toList()
    var primaryTrack: String? = paths.firstOrNull()
    val progress: MutableMap<String, LevelProgress> = paths.associateWithTo(mutableMapOf()) { levelProgress() }
    var allTracksReads = 0

    override val allTracks: Collection<LevelProvider.Track> = paths.map(::track)
        get() = checked { allTracksReads++; field }

    override fun getTracks(player: Player): Collection<LevelProvider.Track> = checked { playerTracks.map(::track) }
    override fun getPrimaryTrack(player: Player): LevelProvider.Track? = checked { primaryTrack?.let(::track) }
    override fun getProgress(player: Player, trackId: String): LevelProgress? =
        checked { progress[trackId]?.takeIf { trackId in playerTracks } }

    override fun setLevel(player: Player, trackId: String, level: Int): Boolean = write("set $trackId $level")
    override fun giveExp(player: Player, trackId: String, amount: Double): Boolean = write("give $trackId $amount")
    override fun takeExp(player: Player, trackId: String, amount: Double): Boolean = write("take $trackId $amount")

    private fun track(path: String) = LevelProvider.Track(path, Component.text("Name of $path"))
}

/** Progress at [level] between level `1` and [maxLevel], which is unlimited if `null`. */
internal fun levelProgress(
    level: Int = 5,
    exp: Double = 10.0,
    expToNextLevel: Double = 100.0,
    maxLevel: Int? = 99,
): LevelProgress = LevelProgress.level(level)
    .minLevel(1)
    .apply { if (maxLevel != null) maxLevel(maxLevel) }
    .exp(exp)
    .expToNextLevel(expToNextLevel)
    .build()
