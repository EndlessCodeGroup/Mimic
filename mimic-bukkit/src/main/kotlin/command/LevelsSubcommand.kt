// Copyright (c) 2019 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.arguments.DoubleArgumentType
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import io.papermc.paper.command.brigadier.CommandSourceStack
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import ru.endlesscode.mimic.Mimic
import ru.endlesscode.mimic.impl.mimic.getNamespacedLevelProviders
import ru.endlesscode.mimic.impl.mimic.getPrimaryLevelProviderId
import ru.endlesscode.mimic.internal.append
import ru.endlesscode.mimic.internal.appendLine
import ru.endlesscode.mimic.internal.text
import ru.endlesscode.mimic.level.LevelProgress
import ru.endlesscode.mimic.level.LevelTrack
import ru.endlesscode.mimic.level.Levels

/**
 * Commands to deal with levels.
 * ```
 * /mimic levels
 * /mimic levels info (player)
 * /mimic levels set [track] [level] (player)
 * /mimic levels give [track] [exp] (player)
 * /mimic levels take [track] [exp] (player)
 * /mimic levels lookup [track]
 * ```
 */
internal fun CommandBuilder.levelsSubcommand(plugin: Plugin, mimic: Mimic) = literal("levels") {
    val levels = mimic.levels
    executesAny(overviewExecutor(mimic))

    // Show player's tracks
    literal("info") {
        withPlayerOrTarget(TARGET, infoCommandExecutor(plugin, mimic))
    }

    // Set level, resetting exp within the level
    changeSubcommand(plugin, "set", levels, LEVEL, IntegerArgumentType.integer(0)) { player, trackId, context ->
        levels.setLevel(player, trackId, context.getArgument<Int>(LEVEL))
    }

    // Give exp
    changeSubcommand(plugin, "give", levels, EXP, DoubleArgumentType.doubleArg(0.0)) { player, trackId, context ->
        levels.giveExp(player, trackId, context.getArgument<Double>(EXP))
    }

    // Take exp, lowering level if needed
    changeSubcommand(plugin, "take", levels, EXP, DoubleArgumentType.doubleArg(0.0)) { player, trackId, context ->
        levels.takeExp(player, trackId, context.getArgument<Double>(EXP))
    }

    // Look up a track ID by a value from a config
    lookupLiteral("lookup", TRACK, levels::lookupTrack) { suggestsTrackIds(levels) }
}

/** Change on a track of the player. Returns `false` if the change isn't supported. */
private typealias LevelChange = (player: Player, trackId: Key, context: CommandContext<CommandSourceStack>) -> Boolean

/** Adds `/mimic levels [name] [track] [amount] (player)` applying the [change]. */
private fun <T : Any> CommandBuilder.changeSubcommand(
    plugin: Plugin,
    name: String,
    levels: Levels,
    amountName: String,
    amountType: ArgumentType<T>,
    change: LevelChange,
) = literal(name) {
    idArgument(TRACK) {
        suggestsTrackIds(levels)
        argument(amountName, amountType) {
            withPlayerOrTarget(TARGET, changeCommandExecutor(plugin, levels, change))
        }
    }
}

private fun RequiredArgumentBuilder<CommandSourceStack, *>.suggestsTrackIds(levels: Levels) {
    suggestsIds({ context -> trackHints(levels, context.source.sender) }) { levels.trackIds() }
}

private fun Levels.trackIds(): List<Key> = getAllTracks().map { it.key() }

/** Suggests the primary track of the sender and namespaces of tracks. */
private fun trackHints(levels: Levels, sender: CommandSender): List<SuggestionHint> {
    val primaryTrack = (sender as? Player)?.let(levels::getPrimaryTrack)
    return listOfNotNull(primaryTrack?.let { SuggestionHint(it.key().asString(), Component.text("Your primary track")) }) +
            namespaceHints(levels.trackIds()) { "Tracks from $it" }
}

private fun infoCommandExecutor(plugin: Plugin, mimic: Mimic): CommandAction<CommandSender> = { sender, context ->
    val target = context.getPlayerOrSender(TARGET, sender)
    plugin.runOnOwningThread(target, sender) {
        val levels = mimic.levels
        val primaryTrack = levels.getPrimaryTrack(target)
        val tracks = levels.getTracks(target)

        val otherTracks = tracks.filter { it != primaryTrack }

        val message = text {
            appendHeader("Mimic Levels")
            appendProviderStat("Level provider", mimic.getPrimaryLevelProviderId() ?: "none")
            appendKey("${target.name}'s primary track: ")
            if (primaryTrack == null) appendValue("none") else appendTrack(levels, target, primaryTrack)
            appendLine()
            if (otherTracks.isNotEmpty()) {
                appendKey("Other tracks:")
                appendLine()
            }
            for ((namespace, namespaceTracks) in otherTracks.groupBy { it.key().namespace() }) {
                appendValue("  $namespace")
                appendLine()
                for (track in namespaceTracks) {
                    append("    ")
                    appendTrack(levels, target, track)
                    appendLine()
                }
            }
            appendLevelCommands()
        }
        sender.sendMessage(message)
    }
}

private fun overviewExecutor(mimic: Mimic): CommandAction<CommandSender> = { sender, _ ->
    val message = text {
        appendHeader("Mimic Levels")
        appendProviderStat("Level provider", mimic.getPrimaryLevelProviderId() ?: "none")
        appendProviderValues(
            providers = mimic.getNamespacedLevelProviders(),
            ids = mimic.levels.trackIds(),
            isShortened = sender is Player,
        )
        appendLevelCommands()
    }
    sender.sendMessage(message)
}

private fun TextComponent.Builder.appendLevelCommands() = appendCommands(
    suggestedCommand("set", "/mimic levels set [track] [level] (player)", "Set level, resetting exp within the level"),
    suggestedCommand("give", "/mimic levels give [track] [exp] (player)", "Give exp points"),
    suggestedCommand("take", "/mimic levels take [track] [exp] (player)", "Take exp points, lowering level if needed"),
    suggestedCommand("lookup", "/mimic levels lookup [track]", "Look up a track ID by a value from a config"),
    suggestedCommand("info", "/mimic levels info (player)", "Show player's tracks"),
)

private fun changeCommandExecutor(
    plugin: Plugin,
    levels: Levels,
    change: LevelChange,
): CommandAction<CommandSender> = { sender, context ->
    val target = context.getPlayerOrSender(TARGET, sender)
    val trackId = context.requireId(TRACK, levels::lookupTrack)
    plugin.runOnOwningThread(target, sender) {
        if (levels.getProgress(target, trackId) == null) {
            throw commandError("${target.name} doesn't have track '${trackId.asString()}', or their data isn't loaded.")
        }
        if (!change(target, trackId, context)) throw commandError("Track '${trackId.asString()}' doesn't support this change.")

        val newProgress = levels.getProgress(target, trackId)
        sender.sendMessage(successText {
            append("New ${target.name}'s progress on ")
            appendId(trackId.asString())
            append(": ")
            if (newProgress == null) append("unknown") else appendProgress(newProgress)
        })
    }
}

/** Appends the track name with its ID on hover, and the [player]'s progress on it. */
private fun TextComponent.Builder.appendTrack(levels: Levels, player: Player, track: LevelTrack) {
    appendNamedId(track.name(), track.key().asString())
    append(" ")
    val progress = levels.getProgress(player, track.key())
    if (progress == null) appendValue("not loaded") else appendProgress(progress)
}

/** Appends progress like `Lv 2 / 100 · 50 / 500 XP`, limits are secondary. */
private fun TextComponent.Builder.appendProgress(progress: LevelProgress) {
    appendValue("Lv ${progress.level}")
    if (progress.hasMaxLevel()) append(" / ${progress.maxLevel}", SECONDARY_COLOR)
    if (progress.hasExp()) {
        append(" · ", SECONDARY_COLOR)
        appendValue(formatNumber(progress.exp))
        if (progress.hasExpToNextLevel()) append(" / ${formatNumber(progress.expToNextLevel)}", SECONDARY_COLOR)
        append(" XP", SECONDARY_COLOR)
    }
}

private const val TARGET = "target"
private const val TRACK = "track"
private const val LEVEL = "level"
private const val EXP = "exp"
