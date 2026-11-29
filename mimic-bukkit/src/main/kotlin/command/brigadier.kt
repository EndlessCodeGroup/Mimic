// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

@file:Suppress("UnstableApiUsage")

package ru.endlesscode.mimic.command

import com.mojang.brigadier.Command
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.LiteralMessage
import com.mojang.brigadier.StringReader
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.command.brigadier.argument.ArgumentTypes
import io.papermc.paper.command.brigadier.argument.CustomArgumentType
import io.papermc.paper.command.brigadier.argument.resolvers.BlockPositionResolver
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver
import net.kyori.adventure.key.Key
import org.bukkit.Location
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

internal typealias CommandBuilder = ArgumentBuilder<CommandSourceStack, *>
internal typealias CommandAction<S> = (sender: S, context: CommandContext<CommandSourceStack>) -> Unit

internal fun CommandBuilder.literal(
    name: String,
    configure: LiteralArgumentBuilder<CommandSourceStack>.() -> Unit,
) {
    then(Commands.literal(name).apply(configure))
}

internal fun <T : Any> CommandBuilder.argument(
    name: String,
    type: ArgumentType<T>,
    configure: RequiredArgumentBuilder<CommandSourceStack, T>.() -> Unit,
) {
    then(Commands.argument(name, type).apply(configure))
}

/** Adds an argument of [IdArgumentType], using its [name] in the error message. */
internal fun CommandBuilder.idArgument(
    name: String,
    configure: RequiredArgumentBuilder<CommandSourceStack, String>.() -> Unit,
) = argument(name, IdArgumentType(name), configure)

internal fun CommandBuilder.executesAny(action: CommandAction<CommandSender>) {
    executes { context ->
        action(context.source.sender, context)
        Command.SINGLE_SUCCESS
    }
}

internal fun CommandBuilder.executesPlayer(action: CommandAction<Player>) {
    executesPlayerOrFail(action) { commandError("This command can be used only by players") }
}

/**
 * Adds both forms of a command for a player: without the player argument [targetName] for the sender,
 * who must be a player, and with it for any sender. The [action] gets the player with [getPlayerOrSender].
 * Pass [configure] to add arguments after the player.
 */
internal fun CommandBuilder.withPlayerOrTarget(
    targetName: String,
    action: CommandAction<CommandSender>,
    configure: CommandBuilder.() -> Unit = {},
) {
    executesPlayerOrFail(action) { context ->
        commandError("Specify a player, for example: /${context.input.removePrefix("/")} <player>")
    }
    argument(targetName, ArgumentTypes.player()) {
        executesAny(action)
        configure()
    }
}

private fun CommandBuilder.executesPlayerOrFail(
    action: CommandAction<Player>,
    error: (CommandContext<*>) -> CommandSyntaxException,
) {
    executes { context ->
        val player = context.source.sender as? Player ?: throw error(context)
        action(player, context)
        Command.SINGLE_SUCCESS
    }
}

internal fun CommandContext<*>.hasArgument(name: String): Boolean = nodes.any { it.node.name == name }

internal inline fun <reified T : Any> CommandContext<*>.getArgument(name: String): T =
    getArgument(name, T::class.java)

/** Returns the value of an optional argument, or `null` if it wasn't specified. */
internal inline fun <reified T : Any> CommandContext<*>.getArgumentOrNull(name: String): T? =
    if (hasArgument(name)) getArgument(name) else null

internal fun CommandContext<CommandSourceStack>.getPlayer(name: String): Player =
    getArgument<PlayerSelectorArgumentResolver>(name).resolve(source).firstOrNull()
        ?: throw commandError("No player was found")

/** Returns the player from the argument [name]. If it is not specified, [sender] must be a player. */
internal fun CommandContext<CommandSourceStack>.getPlayerOrSender(name: String, sender: CommandSender): Player =
    if (hasArgument(name)) getPlayer(name) else sender as Player

/** Adds the [item] to the inventory, dropping what doesn't fit at the player's location like vanilla `/give`. */
internal fun Player.giveItem(item: ItemStack) {
    for (leftover in inventory.addItem(item).values) {
        world.dropItem(location, leftover)
    }
}

internal fun CommandContext<CommandSourceStack>.getBlockLocation(name: String): Location =
    getArgument<BlockPositionResolver>(name).resolve(source).toLocation(source.location.world)

internal fun commandError(message: String): CommandSyntaxException =
    SimpleCommandExceptionType(LiteralMessage(message)).create()

/**
 * ID typed by the user, like `minecraft:level` or just `level`, read up to the next space and shown to the client as a key.
 * It is returned as typed, because it is looked up when the command is executed: the result depends on
 * the API of the argument and on the current state of the server, see [requireId].
 * The [valueName] is used in the error message, like `track`.
 */
internal class IdArgumentType(valueName: String) : CustomArgumentType<String, Key> {

    private val missingId = SimpleCommandExceptionType(LiteralMessage("Expected $valueName ID."))

    override fun parse(reader: StringReader): String {
        val start = reader.cursor
        while (reader.canRead() && reader.peek() != CommandDispatcher.ARGUMENT_SEPARATOR_CHAR) reader.skip()
        if (reader.cursor == start) throw missingId.createWithContext(reader)
        return reader.string.substring(start, reader.cursor)
    }

    override fun getNativeType(): ArgumentType<Key> = ArgumentTypes.key()
}
