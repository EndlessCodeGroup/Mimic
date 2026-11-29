// Copyright (c) 2020 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.argument.ArgumentTypes
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import ru.endlesscode.mimic.internal.append
import ru.endlesscode.mimic.internal.appendLine
import ru.endlesscode.mimic.internal.text
import ru.endlesscode.mimic.items.Items

/**
 * Commands to deal with items.
 * ```
 * /mimic items (info)
 * /mimic items give [target] [item] (amount) (payload)
 * /mimic items compare [item]
 * /mimic items lookup [item] (alias: find)
 * ```
 */
internal fun CommandBuilder.itemsSubcommand(plugin: Plugin, items: Items) = literal("items") {
    executesAny(infoExecutor(items))

    // Show information about items
    literal("info") {
        executesAny(infoExecutor(items))
    }

    // Give item to player
    literal("give") {
        argument(TARGET, ArgumentTypes.player()) {
            itemArgument(items) {
                executesAny(giveExecutor(plugin, items))
                argument(AMOUNT, IntegerArgumentType.integer(1, 64)) {
                    suggestsStrings { listOf("1", "64") }
                    executesAny(giveExecutor(plugin, items))
                    argument(PAYLOAD, StringArgumentType.greedyString()) {
                        executesAny(giveExecutor(plugin, items))
                    }
                }
            }
        }
    }

    // Compare item in hand with the given item
    literal("compare") {
        itemArgument(items) {
            executesPlayer { sender, context ->
                val itemId = context.requireId(ITEM, items::lookupItem)
                val isSame = items.isItem(sender.requireItemInMainHand(), itemId)
                sender.sendMessage(successText {
                    append("Item in hand ")
                    appendVerdict(isSame, "matches", "doesn't match")
                    append(" ")
                    appendId(itemId.asString())
                    append(".")
                })
            }
        }
    }

    // Look up an item ID by a value from a config. `find` is the old name of the command
    for (name in listOf("lookup", "find")) {
        lookupLiteral(name, ITEM, items::lookupItem) { suggestsItemIds(items) }
    }
}

private fun CommandBuilder.itemArgument(
    items: Items,
    configure: CommandBuilder.() -> Unit,
) = idArgument(ITEM) {
    suggestsItemIds(items)
    configure()
}

private fun RequiredArgumentBuilder<CommandSourceStack, *>.suggestsItemIds(items: Items) {
    suggestsIds({ context -> itemHints(items, context.source.sender) }) { items.itemIds() }
}

private fun Items.itemIds(): List<String> = getAllItems().map { it.asString() }

/** Suggests ID of the item in hand and namespaces of items. */
private fun itemHints(items: Items, sender: CommandSender): List<SuggestionHint> = listOfNotNull(
    itemInHandId(items, sender)?.let { SuggestionHint(it.asString(), Component.text("Item in hand")) },
) + namespaceHints(items.itemIds()) { "Items from $it" }

/** Returns ID of the item in [sender]'s hand, or `null` if sender isn't a player or the hand is empty. */
private fun itemInHandId(items: Items, sender: CommandSender): Key? =
    (sender as? Player)?.inventory?.itemInMainHand?.let(items::getItemId)

private fun Player.requireItemInMainHand(): ItemStack {
    val item = inventory.itemInMainHand
    if (item.isEmpty) throw commandError("You aren't holding an item.")
    return item
}

private fun infoExecutor(items: Items): CommandAction<CommandSender> = { sender, _ ->
    val allItems = items.getAllItems()

    val message = text {
        appendHeader("Mimic Items")
        appendStats("Items amount" to allItems.size.toString())
        for ((namespace, amount) in allItems.groupingBy { it.namespace() }.eachCount()) {
            appendKey("  $namespace: ")
            appendValue(amount.toString())
            appendLine()
        }
        appendIdStat("Item in hand", itemInHandId(items, sender)?.asString())
        appendCommands(
            suggestedCommand("give", "/mimic items give [target] [item] (amount) (payload)", "Give item to player"),
            suggestedCommand("compare", "/mimic items compare [item]", "Compare item in hand with the given item"),
            suggestedCommand("lookup", "/mimic items lookup [item]", "Look up an item ID by a value from a config"),
        )
    }
    sender.sendMessage(message)
}

private fun giveExecutor(plugin: Plugin, items: Items): CommandAction<CommandSender> = { sender, context ->
    val target = context.getPlayer(TARGET)
    val itemId = context.requireId(ITEM, items::lookupItem)
    val amount = context.getArgumentOrNull<Int>(AMOUNT) ?: 1
    val payload = context.getArgumentOrNull<String>(PAYLOAD)

    plugin.runOnOwningThread(target, sender) {
        val itemStack = items.createItem(itemId, amount, target, payload) ?: run {
            val payloadHint = if (payload != null) " The payload '$payload' may be invalid, see the console." else ""
            throw commandError("Can't create item '${itemId.asString()}'.$payloadHint")
        }
        val givenAmount = itemStack.amount // addItem may change the amount of the passed stack
        target.giveItem(itemStack)
        sender.sendMessage(successText {
            append("Gave $givenAmount ")
            appendId(itemId.asString())
            append(" to ${target.name}.")
        })
        if (givenAmount < amount) {
            sender.sendMessage(warningText("Requested $amount, but only $givenAmount can be given at once."))
        }
    }
}

private const val TARGET = "target"
private const val ITEM = "item"
private const val AMOUNT = "amount"
private const val PAYLOAD = "payload"
