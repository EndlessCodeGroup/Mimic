// Copyright (c) 2022 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import net.kyori.adventure.text.TextComponent
import org.bukkit.command.CommandSender
import org.bukkit.plugin.Plugin
import ru.endlesscode.mimic.ExperimentalMimicApi
import ru.endlesscode.mimic.Mimic
import ru.endlesscode.mimic.internal.text

/**
 * Commands to deal with inventory provider.
 * ```
 * /mimic inventory
 * /mimic inventory info (player)
 * ```
 */
internal fun CommandBuilder.inventorySubcommand(plugin: Plugin, mimic: Mimic) = literal("inventory") {
    executesAny(overviewExecutor(mimic))

    // Show information about player's inventory provider
    literal("info") {
        withPlayerOrTarget(TARGET, infoExecutor(plugin, mimic))
    }
}

@OptIn(ExperimentalMimicApi::class)
private fun infoExecutor(plugin: Plugin, mimic: Mimic): CommandAction<CommandSender> = { sender, context ->
    val target = context.getPlayerOrSender(TARGET, sender)
    plugin.runOnOwningThread(target, sender) {
        val provider = mimic.getPlayerInventoryProvider()
        val inventory = provider.getSystem(target)

        val message = text {
            appendHeader("Mimic Inventory")
            appendProviderStat("Inventory provider", provider.id)
            appendStats(
                "Count of Equipped" to inventory.equippedItems.size.toString(),
                "Count of Stored" to inventory.storedItems.size.toString(),
                "Total Count" to inventory.items.size.toString(),
            )
            appendInventoryCommands()
        }
        sender.sendMessage(message)
    }
}

@OptIn(ExperimentalMimicApi::class)
private fun overviewExecutor(mimic: Mimic): CommandAction<CommandSender> = { sender, _ ->
    val message = text {
        appendHeader("Mimic Inventory")
        appendProviderStat("Inventory provider", mimic.getPlayerInventoryProvider().id)
        appendStats("Registered providers" to mimic.getAllPlayerInventoryProviders().keys.joinToString())
        appendInventoryCommands()
    }
    sender.sendMessage(message)
}

private fun TextComponent.Builder.appendInventoryCommands() = appendCommands(
    suggestedCommand("info", "/mimic inventory info (player)", "Show information about player's inventory provider"),
)

private const val TARGET = "target"
