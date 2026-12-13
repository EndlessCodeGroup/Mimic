// Copyright (c) 2023 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import com.mojang.brigadier.arguments.StringArgumentType
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import ru.endlesscode.mimic.ExperimentalMimicApi
import ru.endlesscode.mimic.Mimic
import ru.endlesscode.mimic.config.ConfigProperty
import ru.endlesscode.mimic.config.MimicConfig
import ru.endlesscode.mimic.impl.mimic.*
import ru.endlesscode.mimic.impl.vanilla.MinecraftBlockProvider
import ru.endlesscode.mimic.impl.vanilla.MinecraftItemProvider

/**
 * Commands to see and change Mimic config.
 *
 * ```
 * /mimic config
 * /mimic config [single-property] [value]
 * /mimic config [collection-property] add|remove [value]
 * /mimic config reset [property]
 * /mimic config reload
 * ```
 */
internal fun CommandBuilder.configSubcommand(
    mimic: Mimic,
    config: MimicConfig,
) = literal("config") {
    val showConfig = { sender: CommandSender ->
        val message = buildConfigMessage(mimic, config, isClickable = sender is Player)
        sender.sendMessage(message)
    }
    val showChange = { sender: CommandSender, property: ConfigProperty<*> ->
        if (sender is Player) {
            showConfig(sender)
        } else {
            sender.sendMessage(buildConfigPropertyMessage(mimic, config, property))
        }
    }

    // Show Mimic config
    executesAny { sender, _ -> showConfig(sender) }

    // Change the plugin providing the player's level
    literal("level-provider") {
        stringSetArgument(VALUE, "level provider", { mimic.getLevelProviderIds() }) { sender, value ->
            config.levelProvider = value
            showChange(sender, MimicConfig.LEVEL_PROVIDER)
        }
    }

    // Change the plugin providing the player's class
    literal("class-provider") {
        stringSetArgument(VALUE, "class provider", { mimic.getClassProviderIds() }) { sender, value ->
            config.classProvider = value
            showChange(sender, MimicConfig.CLASS_PROVIDER)
        }
    }

    // Change the plugin providing the player's mana
    literal("resource-provider") {
        stringSetArgument(VALUE, "resource provider", { mimic.getResourceProviderIds() }) { sender, value ->
            config.resourceProvider = value
            showChange(sender, MimicConfig.RESOURCE_PROVIDER)
        }
    }

    // Change the preferred inventory provider
    @OptIn(ExperimentalMimicApi::class)
    literal("inventory-provider") {
        stringSetArgument(VALUE, "inventory provider", { mimic.getAllPlayerInventoryProviders().keys }) { sender, value ->
            config.inventoryProvider = value
            showChange(sender, MimicConfig.INVENTORY_PROVIDER)
        }
    }

    // Enable/Disable an item provider in Mimic
    literal("disabled-item-providers") {
        literal(ACTION_ADD) {
            stringSetArgument(
                ITEM_PROVIDER,
                "item provider",
                { mimic.getItemProviderIds() - MinecraftItemProvider.ID },
                permanentOptions = setOf(MinecraftItemProvider.ID),
            ) { sender, itemProvider ->
                config.disabledItemProviders += itemProvider
                showChange(sender, MimicConfig.DISABLED_ITEM_PROVIDERS)
            }
        }
        literal(ACTION_REMOVE) {
            stringSetArgument(ITEM_PROVIDER, "disabled item provider", { config.disabledItemProviders }) { sender, itemProvider ->
                config.disabledItemProviders -= itemProvider
                showChange(sender, MimicConfig.DISABLED_ITEM_PROVIDERS)
            }
        }
    }

    // Enable/Disable a block provider in Mimic
    literal("disabled-block-providers") {
        literal(ACTION_ADD) {
            stringSetArgument(
                BLOCK_PROVIDER,
                "block provider",
                { mimic.getBlockProviderIds() - MinecraftBlockProvider.ID },
                permanentOptions = setOf(MinecraftBlockProvider.ID),
            ) { sender, blockProvider ->
                config.disabledBlockProviders += blockProvider
                showChange(sender, MimicConfig.DISABLED_BLOCK_PROVIDERS)
            }
        }
        literal(ACTION_REMOVE) {
            stringSetArgument(BLOCK_PROVIDER, "disabled block provider", { config.disabledBlockProviders }) { sender, blockProvider ->
                config.disabledBlockProviders -= blockProvider
                showChange(sender, MimicConfig.DISABLED_BLOCK_PROVIDERS)
            }
        }
    }

    // Apply changes made in the config file
    literal(ACTION_RELOAD) {
        executesAny { sender, _ ->
            if (!config.reload()) throw commandError("Failed to load config, see the server log for details.")
            if (sender is Player) showConfig(sender) else sender.sendMessage(successText("Config reloaded."))
        }
    }

    // Reset a property to its default value
    literal(ACTION_RESET) {
        // The update check is configured only in the config file
        for (property in MimicConfig.properties - MimicConfig.UPDATE_CHECK) {
            literal(property.path) {
                executesAny { sender, _ ->
                    config.reset(property)
                    showChange(sender, property)
                }
            }
        }
    }
}

/** Argument accepting one of the options in any letter case. The [action] gets the option as it is spelled in the options. */
internal fun CommandBuilder.stringSetArgument(
    name: String,
    valueDescription: String,
    provideOptions: () -> Set<String>,
    permanentOptions: Set<String> = emptySet(),
    action: (sender: CommandSender, value: String) -> Unit,
) = argument(name, StringArgumentType.word()) {
    suggestsStrings(provideOptions = provideOptions)
    executesAny { sender, context ->
        val value = context.getArgument<String>(name)
        if (permanentOptions.any { it.equals(value, ignoreCase = true) }) {
            throw commandError("Built-in $valueDescription '$value' can't be disabled")
        }
        val option = provideOptions().find { it.equals(value, ignoreCase = true) }
            ?: throw commandError("Unknown $valueDescription '$value'")
        action(sender, option)
    }
}

private const val VALUE = "value"
private const val ITEM_PROVIDER = "item-provider"
private const val BLOCK_PROVIDER = "block-provider"
private const val ACTION_ADD = "add"
private const val ACTION_REMOVE = "remove"
private const val ACTION_RELOAD = "reload"
internal const val ACTION_RESET = "reset"
