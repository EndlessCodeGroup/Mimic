// Copyright (c) 2018 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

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
import ru.endlesscode.mimic.classes.CharacterClass
import ru.endlesscode.mimic.classes.Classes
import ru.endlesscode.mimic.impl.mimic.getNamespacedClassProviders
import ru.endlesscode.mimic.impl.mimic.getClassProviderIds
import ru.endlesscode.mimic.impl.mimic.getPrimaryClassProviderId
import ru.endlesscode.mimic.internal.append
import ru.endlesscode.mimic.internal.appendLine
import ru.endlesscode.mimic.internal.text

/**
 * Commands to deal with classes.
 * ```
 * /mimic classes
 * /mimic classes info (player)
 * /mimic classes check [class] (player)
 * /mimic classes set [class] (player) (slot)
 * /mimic classes lookup class [class]
 * /mimic classes lookup slot [slot]
 * ```
 */
internal fun CommandBuilder.classesSubcommand(plugin: Plugin, mimic: Mimic) = literal("classes") {
    val classes = mimic.classes
    executesAny(overviewExecutor(mimic))

    // Show player's classes
    literal("info") {
        withPlayerOrTarget(TARGET, infoCommandExecutor(plugin, mimic))
    }

    // Check that player has the class or any of its subclasses
    literal("check") {
        classArgument(classes) {
            withPlayerOrTarget(TARGET, checkCommandExecutor(plugin, classes))
        }
    }

    // Set the class in the slot chosen by the plugin or in the given slot.
    // The slot goes after the player, so their suggestions don't mix.
    literal("set") {
        classArgument(classes) {
            withPlayerOrTarget(TARGET, setCommandExecutor(plugin, classes)) {
                idArgument(SLOT) {
                    suggestsSlotIds { context -> classes.slotIdsFor(context) }
                    executesAny(setCommandExecutor(plugin, classes))
                }
            }
        }
    }

    // Look up a class or slot ID by a value from a config
    literal("lookup") {
        lookupLiteral(CLASS, CLASS, classes::lookupClass) { suggestsClassIds(classes) }
        lookupLiteral(SLOT, SLOT, classes::lookupSlot) { suggestsSlotIds { classes.slotIds() } }
    }
}

private fun CommandBuilder.classArgument(classes: Classes, configure: CommandBuilder.() -> Unit) =
    idArgument(CLASS) {
        suggestsClassIds(classes)
        configure()
    }

private fun RequiredArgumentBuilder<CommandSourceStack, *>.suggestsClassIds(classes: Classes) {
    suggestsIds({ _ -> namespaceHints(classes.classIds()) { "Classes from $it" } }) { classes.classIds() }
}

private fun RequiredArgumentBuilder<CommandSourceStack, *>.suggestsSlotIds(
    provideIds: (CommandContext<CommandSourceStack>) -> List<Key>,
) {
    suggestsIds({ context -> namespaceHints(provideIds(context)) { "Slots from $it" } }, provideIds)
}

private fun Classes.classIds(): List<Key> = getAllClasses().map { it.key() }

private fun Classes.slotIds(): List<Key> = getAllSlots().map { it.key() }

/** Slots of the plugin owning the class being set: a class can be set only in a slot of the same plugin. */
private fun Classes.slotIdsFor(context: CommandContext<CommandSourceStack>): List<Key> {
    val namespace = findClassId(context.getArgument<String>(CLASS))?.namespace() ?: return emptyList()
    return slotIds().filter { it.namespace() == namespace }
}

private fun infoCommandExecutor(plugin: Plugin, mimic: Mimic): CommandAction<CommandSender> = { sender, context ->
    val target = context.getPlayerOrSender(TARGET, sender)
    plugin.runOnOwningThread(target, sender) {
        val providerId = mimic.getPrimaryClassProviderId()
        if (providerId == null) {
            sender.sendMessage(buildNoClassPluginsMessage())
            return@runOnOwningThread
        }

        val classes = mimic.classes
        val primaryClass = classes.getPrimaryClass(target)
        val otherClasses = classes.getClasses(target).filterValues { it != primaryClass }
        val slotNames = classes.getAllSlots().associate { it.key() to it.name() }

        val message = text {
            appendHeader("Mimic Classes")
            appendProviderStat("Class provider", providerId)
            appendKey("${target.name}'s primary class: ")
            if (primaryClass == null) appendValue("none") else appendClass(primaryClass)
            appendLine()
            if (otherClasses.isNotEmpty()) {
                appendKey("Other classes:")
                appendLine()
            }
            for ((namespace, namespaceClasses) in otherClasses.entries.groupBy { it.key.namespace() }) {
                appendValue("  $namespace")
                appendLine()
                for ((slotId, playerClass) in namespaceClasses) {
                    append("    ")
                    appendNamedId(slotNames[slotId] ?: Component.text(slotId.value()), slotId.asString())
                    append(": ")
                    appendClass(playerClass)
                    appendLine()
                }
            }
            appendClassCommands()
        }
        sender.sendMessage(message)
    }
}

private fun overviewExecutor(mimic: Mimic): CommandAction<CommandSender> = { sender, _ ->
    // Inactive providers are listed too, so there is no primary one if all of them are inactive
    val message = if (mimic.getClassProviderIds().isEmpty()) {
        buildNoClassPluginsMessage()
    } else {
        text {
            appendHeader("Mimic Classes")
            appendProviderStat("Class provider", mimic.getPrimaryClassProviderId() ?: "none")
            appendProviderValues(
                providers = mimic.getNamespacedClassProviders(),
                ids = mimic.classes.classIds(),
                isShortened = sender is Player,
            )
            appendClassCommands()
        }
    }
    sender.sendMessage(message)
}

private fun buildNoClassPluginsMessage() = text {
    appendHeader("Mimic Classes")
    append("No class plugins found, so there are no classes.", SECONDARY_COLOR)
}

private fun TextComponent.Builder.appendClassCommands() = appendCommands(
    suggestedCommand("check", "/mimic classes check [class] (player)", "Check that player has the class or any of its subclasses"),
    suggestedCommand("set", "/mimic classes set [class] (player) (slot)", "Set the class, in the given slot or in the slot chosen by the plugin"),
    suggestedCommand("lookup class", "/mimic classes lookup class [class]", "Look up a class ID by a value from a config"),
    suggestedCommand("lookup slot", "/mimic classes lookup slot [slot]", "Look up a slot ID by a value from a config"),
    suggestedCommand("info", "/mimic classes info (player)", "Show player's classes"),
)

/** Appends the class name with its ID on hover, and the level track of the class if any. */
private fun TextComponent.Builder.appendClass(playerClass: CharacterClass) {
    appendNamedId(playerClass.name(), playerClass.key().asString())
    val levelTrack = playerClass.levelTrack() ?: return
    append(" · level on ", SECONDARY_COLOR)
    appendId(levelTrack.asString())
}

private fun checkCommandExecutor(plugin: Plugin, classes: Classes): CommandAction<CommandSender> = { sender, context ->
    val target = context.getPlayerOrSender(TARGET, sender)
    val classId = classes.requireClassId(context.getArgument<String>(CLASS))
    plugin.runOnOwningThread(target, sender) {
        val hasClass = classes.hasClass(target, classId)

        sender.sendMessage(successText {
            append("${target.name} ")
            appendVerdict(hasClass, "has", "doesn't have")
            append(" class ")
            appendId(classId.asString())
            append(" or its subclass.")
        })
    }
}

private fun setCommandExecutor(plugin: Plugin, classes: Classes): CommandAction<CommandSender> = { sender, context ->
    val target = context.getPlayerOrSender(TARGET, sender)
    val classId = classes.requireClassId(context.getArgument<String>(CLASS))
    val slotId = context.getArgumentOrNull<String>(SLOT)?.let { classes.requireSlotId(it, classId) }

    plugin.runOnOwningThread(target, sender) {
        val isRequested = if (slotId == null) {
            classes.setClass(target, classId)
        } else {
            classes.setClass(target, classId, slotId)
        }
        if (!isRequested) {
            // A class that isn't listed may be unknown, because lookup can't check it
            val unknownReason = if (classes.hasListedClasses(classId.namespace())) "" else "the class or the slot is unknown, "
            throw commandError(
                "Can't set class '${classId.asString()}' for ${target.name}: the plugin doesn't support it, " +
                    "${unknownReason}or the player's data isn't loaded."
            )
        }

        sender.sendMessage(successText {
            append("Requested class ")
            appendId(classId.asString())
            append(" for ${target.name}.")
        })
    }
}

private const val TARGET = "target"
private const val CLASS = "class"
private const val SLOT = "slot"
