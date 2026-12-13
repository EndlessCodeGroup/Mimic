// Copyright (c) 2019 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.event.HoverEvent
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.java.JavaPlugin
import ru.endlesscode.mimic.ExperimentalMimicApi
import ru.endlesscode.mimic.Mimic
import ru.endlesscode.mimic.config.MimicConfig
import ru.endlesscode.mimic.impl.mimic.*
import ru.endlesscode.mimic.internal.Release
import ru.endlesscode.mimic.internal.append
import ru.endlesscode.mimic.internal.appendLine
import ru.endlesscode.mimic.internal.text
import java.util.concurrent.CompletableFuture

internal const val COMMAND_NAME = "mimic"
internal const val COMMAND_INFO_DESCRIPTION = "Show info about Mimic"

/** Registers command '/mimic' and all subcommands. */
@Suppress("UnstableApiUsage")
internal fun JavaPlugin.registerCommand(
    mimic: Mimic,
    config: MimicConfig,
    availableUpdate: CompletableFuture<Release?>,
) {
    lifecycleManager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
        val command = buildCommand(this, mimic, config, availableUpdate, pluginFullName = pluginMeta.displayName)
        event.registrar().register(command, COMMAND_INFO_DESCRIPTION)
    }
}

@Suppress("UnstableApiUsage")
private fun buildCommand(
    plugin: Plugin,
    mimic: Mimic,
    config: MimicConfig,
    availableUpdate: CompletableFuture<Release?>,
    pluginFullName: String,
) = Commands.literal(COMMAND_NAME).apply {
    requires { it.sender.hasPermission("mimic.admin") }
    executesAny(infoExecutor(mimic, availableUpdate, pluginFullName))

    configSubcommand(mimic, config)
    levelsSubcommand(plugin, mimic)
    classesSubcommand(plugin, mimic)
    resourcesSubcommand(plugin, mimic)
    inventorySubcommand(plugin, mimic)
    itemsSubcommand(plugin, mimic.items)
    blocksSubcommand(plugin, mimic.blocks)
}.build()

private fun infoExecutor(
    mimic: Mimic,
    availableUpdate: CompletableFuture<Release?>,
    pluginFullName: String,
): CommandAction<CommandSender> = { sender, _ ->
    val message = buildInfoMessage(mimic, availableUpdate.getNow(null), pluginFullName, isClickable = sender is Player)
    sender.sendMessage(message)
}

@OptIn(ExperimentalMimicApi::class)
private fun buildInfoMessage(
    mimic: Mimic,
    update: Release?,
    pluginFullName: String,
    isClickable: Boolean,
): TextComponent = text {
    appendHeader(pluginFullName)
    if (update != null) appendUpdate(update, isClickable)
    appendProviders(
        executedCommand("Levels", "/$COMMAND_NAME levels", "Player levels"),
        mimic.getNamespacedLevelProviders(),
        selectedId = mimic.getPrimaryLevelProviderId(),
    )
    appendProviders(
        executedCommand("Classes", "/$COMMAND_NAME classes", "Player classes"),
        mimic.getNamespacedClassProviders(),
        selectedId = mimic.getPrimaryClassProviderId(),
    )
    appendProviders(
        executedCommand("Resources", "/$COMMAND_NAME resources", "Player resources: mana, stamina and similar"),
        mimic.getNamespacedResourceProviders(),
        selectedId = mimic.getPrimaryResourceProviderId(),
    )
    // Only the selected inventory provider is in use
    val inventoryProviderId = mimic.getPlayerInventoryProvider().id
    appendProviders(
        executedCommand("Inventory", "/$COMMAND_NAME inventory", "Player inventory provider"),
        providerIds = mimic.getAllPlayerInventoryProviders().keys.selectedFirst(inventoryProviderId),
        usedIds = setOf(inventoryProviderId),
    )
    appendProviders(
        executedCommand("Items", "/$COMMAND_NAME items", "Vanilla and custom items"),
        mimic.getNamespacedItemProviders(),
    )
    appendProviders(
        executedCommand("Blocks", "/$COMMAND_NAME blocks", "Vanilla and custom blocks"),
        mimic.getNamespacedBlockProviders(),
    )
    appendCommands(executedCommand("config", "/$COMMAND_NAME config", "See or change Mimic config"))
}

/** The installed version is already shown in the header. The console can't click, so it gets the URL itself. */
private fun TextComponent.Builder.appendUpdate(update: Release, isClickable: Boolean) {
    appendKey("Update: ")
    if (isClickable) {
        appendLink(update.version, update.downloadUrl)
    } else {
        appendValue(update.version)
        append(" ")
        appendValue(update.downloadUrl)
    }
    appendLine()
    if (update.summary != null) appendLine(update.summary.prependIndent("  "), SECONDARY_COLOR)
}

private fun TextComponent.Builder.appendProviders(
    command: CommandHint,
    providers: NamespacedProviders<*>,
    selectedId: String? = null,
) = appendProviders(
    command,
    providerIds = providers.allIds.selectedFirst(selectedId),
    usedIds = providers.enabled.map { it.service.id },
)

private fun TextComponent.Builder.appendProviders(
    command: CommandHint,
    providerIds: Collection<String>,
    usedIds: Collection<String>,
) {
    append(
        Component.text(command.label, KEY_COLOR)
            .hoverEvent(HoverEvent.showText(command.hover()))
            .clickEvent(command.clickEvent)
    )
    appendKey(": ")
    if (providerIds.isEmpty()) appendNone()
    providerIds.forEachIndexed { index, id ->
        if (index != 0) append(", ", SECONDARY_COLOR)
        append(id, if (id in usedIds) VALUE_COLOR else SECONDARY_COLOR)
    }
    appendLine()
}

private fun Collection<String>.selectedFirst(selectedId: String?): List<String> = sortedByDescending { it == selectedId }
