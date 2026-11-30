// Copyright (c) 2023 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.TextDecoration
import ru.endlesscode.mimic.ExperimentalMimicApi
import ru.endlesscode.mimic.Mimic
import ru.endlesscode.mimic.config.ConfigProperty
import ru.endlesscode.mimic.config.MimicConfig
import ru.endlesscode.mimic.config.StringConfigProperty
import ru.endlesscode.mimic.config.StringSetConfigProperty
import ru.endlesscode.mimic.impl.mimic.*
import ru.endlesscode.mimic.impl.vanilla.MinecraftBlockProvider
import ru.endlesscode.mimic.impl.vanilla.MinecraftItemProvider
import ru.endlesscode.mimic.internal.append
import ru.endlesscode.mimic.internal.appendLine
import ru.endlesscode.mimic.internal.text

/** Config option selecting a provider, with the provider selected now. */
private class ProviderSelection(
    val property: StringConfigProperty,
    val configuredValue: String,
    val selectedId: String?,
    val options: Set<String>,
    val apiName: String,
    val enabledIds: Collection<String>,
) {
    /** `true` if provider is set in the config. */
    val isConfigured: Boolean
        get() = configuredValue.isNotEmpty()

    /** `true` if there is no enabled provider for the value set in the config. */
    val isUnavailable: Boolean
        get() = isConfigured && configuredValue !in enabledIds

    val availableOptions: Set<String>
        get() = if (isConfigured) options - configuredValue else options
}

@Suppress("DEPRECATION") // The 'permissions' value of the deprecated API is still supported
@OptIn(ExperimentalMimicApi::class)
private fun Mimic.getProviderSelections(config: MimicConfig): List<ProviderSelection> = listOf(
    ProviderSelection(
        property = MimicConfig.LEVEL_PROVIDER,
        configuredValue = config.levelProvider,
        selectedId = getPrimaryLevelProviderId(),
        options = getLevelProviderIds(),
        apiName = "levels",
        enabledIds = getNamespacedLevelProviders().enabled.map { it.service.id },
    ),
    ProviderSelection(
        property = MimicConfig.CLASS_PROVIDER,
        configuredValue = config.classProvider,
        selectedId = getPrimaryClassProviderId(),
        options = getClassProviderIds(),
        apiName = "classes",
        enabledIds = getNamespacedClassProviders().enabled.map { it.service.id },
    ),
    ProviderSelection(
        property = MimicConfig.RESOURCE_PROVIDER,
        configuredValue = config.resourceProvider,
        selectedId = getPrimaryResourceProviderId(),
        options = getResourceProviderIds(),
        apiName = "resources",
        enabledIds = getNamespacedResourceProviders().enabled.map { it.service.id },
    ),
    ProviderSelection(
        property = MimicConfig.INVENTORY_PROVIDER,
        configuredValue = config.inventoryProvider,
        selectedId = getPlayerInventoryProvider().id,
        options = getAllPlayerInventoryProviders().keys,
        apiName = "inventory",
        enabledIds = getAllPlayerInventoryProviders().values.filter { it.isEnabled }.map { it.id },
    ),
)

/** Suggests to choose a provider, where Mimic selects one of several plugins by priority. */
internal fun Mimic.buildProviderChoiceHints(config: MimicConfig): List<String> =
    getProviderSelections(config).mapNotNull { selection ->
        val choices = selection.enabledIds - Key.MINECRAFT_NAMESPACE
        if (selection.isConfigured || choices.size < 2) return@mapNotNull null
        "Several plugins provide ${selection.apiName}: ${choices.joinToString()}.\n" +
                "Mimic tries '${selection.selectedId}' first. " +
                "To select the preferred one, run /$COMMAND_NAME config"
    }

/** Builds the message showing the config. Pass [isClickable] if the receiver can click it, unlike the console. */
internal fun buildConfigMessage(mimic: Mimic, config: MimicConfig, isClickable: Boolean): TextComponent = text {
    appendHeader("Mimic Config")
    mimic.getProviderSelections(config).forEach { appendSelectablePropertyConfig(it, isClickable) }
    appendSetPropertyConfig(
        property = MimicConfig.DISABLED_ITEM_PROVIDERS,
        values = config.disabledItemProviders,
        options = mimic.getItemProviderIds(),
        permanentOptions = setOf(MinecraftItemProvider.ID),
    )
    appendSetPropertyConfig(
        property = MimicConfig.DISABLED_BLOCK_PROVIDERS,
        values = config.disabledBlockProviders,
        options = mimic.getBlockProviderIds(),
        permanentOptions = setOf(MinecraftBlockProvider.ID),
    )
}

/** Builds the line showing only the [property], as in the whole config. */
internal fun buildConfigPropertyMessage(
    mimic: Mimic,
    config: MimicConfig,
    property: ConfigProperty<*>,
): TextComponent = text {
    when (property) {
        MimicConfig.DISABLED_ITEM_PROVIDERS ->
            appendSetValue(MimicConfig.DISABLED_ITEM_PROVIDERS, config.disabledItemProviders)

        MimicConfig.DISABLED_BLOCK_PROVIDERS ->
            appendSetValue(MimicConfig.DISABLED_BLOCK_PROVIDERS, config.disabledBlockProviders)

        else -> appendSelectionValue(
            mimic.getProviderSelections(config).single { it.property == property },
            isClickable = false,
        )
    }
}

private fun TextComponent.Builder.appendSelectablePropertyConfig(
    selection: ProviderSelection,
    isClickable: Boolean,
) = appendProperty(selection.property) {
    val property = selection.property
    val availableOptions = selection.availableOptions
    if (availableOptions.isNotEmpty()) {
        appendLine()
        appendComment("Options: ")
        appendSelectableOptions(
            availableOptions,
            hint = "Click to select",
            resolveCommand = { "/$COMMAND_NAME config ${property.path} $it" },
        )
    }

    appendLine()
    appendSelectionValue(selection, isClickable)
}

private fun TextComponent.Builder.appendSelectionValue(selection: ProviderSelection, isClickable: Boolean) {
    val property = selection.property
    appendPropertyPath(property)
    when {
        selection.isUnavailable -> appendUnavailableValue(selection)
        selection.isConfigured -> append(selection.configuredValue)
        else -> {
            append("auto")
            append(" (${selection.selectedId ?: "none"})", SECONDARY_COLOR)
        }
    }
    if (selection.isConfigured && isClickable) {
        append(" ")
        appendAction(
            ACTION_RESET,
            hint = "Click to use the implementation with the highest priority",
            command = "/$COMMAND_NAME config $ACTION_RESET ${property.path}",
        )
    }
}

/** Appends the value set in the config crossed out, explaining it on hover. */
private fun TextComponent.Builder.appendUnavailableValue(selection: ProviderSelection) {
    val consequence = when {
        selection.selectedId == null -> ""
        selection.property == MimicConfig.INVENTORY_PROVIDER -> ", so another provider is used"
        else -> ", so other providers are used"
    }
    append(
        errorText(selection.configuredValue)
            .decorate(TextDecoration.STRIKETHROUGH)
            .hoverEvent(HoverEvent.showText(Component.text("Unavailable$consequence")))
    )
}

private fun TextComponent.Builder.appendSetPropertyConfig(
    property: StringSetConfigProperty,
    values: Set<String>,
    options: Set<String>,
    permanentOptions: Set<String>,
) = appendProperty(property) {
    val selectableIds = options - values
    appendLine()
    appendComment("Options: ")
    appendSelectableOptions(
        selectableIds,
        hint = "Click to disable",
        nonClickableOptions = permanentOptions,
        resolveCommand = { "/$COMMAND_NAME config ${property.path} add $it" },
    )

    appendLine()
    appendSetValue(property, values)
}

private fun TextComponent.Builder.appendSetValue(property: StringSetConfigProperty, values: Set<String>) {
    appendPropertyPath(property)
    append("[")
    appendSelectableOptions(values, hint = "Click to enable") {
        "/$COMMAND_NAME config ${property.path} remove $it"
    }
    append("]")
}

private fun TextComponent.Builder.appendProperty(property: ConfigProperty<*>, body: TextComponent.Builder.() -> Unit) {
    appendLine()
    appendComment(property.formattedTitle)
    body()
    appendLine()
}

private fun TextComponent.Builder.appendSelectableOptions(
    options: Collection<String>,
    hint: String,
    nonClickableOptions: Collection<String> = emptySet(),
    resolveCommand: (String) -> String,
) = options.forEachIndexed { index, option ->
    if (index != 0) append(", ", SECONDARY_COLOR)
    if (option !in nonClickableOptions) {
        appendAction(option, hint, resolveCommand(option))
    } else {
        append(option, SECONDARY_COLOR)
    }
}

private fun TextComponent.Builder.appendPropertyPath(property: ConfigProperty<*>) =
    appendKey("${property.path}: ")

private fun TextComponent.Builder.appendComment(comment: String) = append("# $comment", SECONDARY_COLOR)
