// Copyright (c) 2018 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import ru.endlesscode.mimic.impl.mimic.NamespacedProviders
import ru.endlesscode.mimic.internal.append
import ru.endlesscode.mimic.internal.appendClickable
import ru.endlesscode.mimic.internal.appendLine
import ru.endlesscode.mimic.internal.text
import java.util.*

// Colors used in command messages. Each color has a single meaning.
private val HEADER_COLOR = NamedTextColor.GOLD
internal val KEY_COLOR = NamedTextColor.AQUA
internal val VALUE_COLOR = NamedTextColor.WHITE
private val ID_COLOR = NamedTextColor.GREEN
private val ACTION_COLOR = NamedTextColor.YELLOW
internal val SECONDARY_COLOR = NamedTextColor.GRAY
private val WARNING_COLOR = NamedTextColor.GOLD
private val ERROR_COLOR = NamedTextColor.RED

/** The chat fits about 53 characters, so a line shortened to this length doesn't wrap. */
private const val MAX_SHORT_LINE_LENGTH = 50

/** Lines of a hover listing IDs are wrapped at this length, so a long list doesn't make it too wide. */
private const val MAX_HOVER_LINE_LENGTH = 40

internal fun successText(text: String) = Component.text(text, VALUE_COLOR)
internal fun warningText(text: String) = Component.text(text, WARNING_COLOR)
internal fun errorText(text: String) = Component.text(text, ERROR_COLOR)

/** Builds a message with the default success color. */
internal fun successText(builder: TextComponent.Builder.() -> Unit): TextComponent = text {
    color(VALUE_COLOR)
    builder()
}

/** Formats [value] with one decimal, dropping it if it is zero: `12.5`, `100`. */
internal fun formatNumber(value: Double): String = "%.1f".format(Locale.ROOT, value).removeSuffix(".0")

/** Appends a key of key-value pair. */
internal fun TextComponent.Builder.appendKey(key: String) = append(key, KEY_COLOR)

/** Appends a value highlighted inside of secondary text. */
internal fun TextComponent.Builder.appendValue(value: String) = append(value, VALUE_COLOR)

/** Appends the placeholder shown instead of an absent value. */
internal fun TextComponent.Builder.appendNone() = append("none", SECONDARY_COLOR)

/** Appends underlined [label] running the [command] on click. */
internal fun TextComponent.Builder.appendAction(label: String, hint: String, command: String) {
    append(text {
        color(ACTION_COLOR)
        appendClickable(label, hint, command)
    })
}

/** Appends underlined [label] opening the [url] on click. */
internal fun TextComponent.Builder.appendLink(label: String, url: String) {
    append(
        Component.text(label, ACTION_COLOR, TextDecoration.UNDERLINED)
            .hoverEvent(HoverEvent.showText(Component.text(url)))
            .clickEvent(ClickEvent.openUrl(url))
    )
}

/** Appends [positive] text in green if [isPositive], otherwise appends [negative] text in red. */
internal fun TextComponent.Builder.appendVerdict(isPositive: Boolean, positive: String, negative: String) {
    if (isPositive) {
        append(positive, NamedTextColor.GREEN)
    } else {
        append(negative, NamedTextColor.RED)
    }
}

/** Appends quoted [id] which is copied to clipboard on click. */
internal fun TextComponent.Builder.appendId(id: String) {
    append(
        Component.text("'$id'", ID_COLOR)
            .hoverEvent(HoverEvent.showText(Component.text("Click to copy")))
            .clickEvent(ClickEvent.copyToClipboard(id))
    )
}

/** Appends [name] in ID color, showing its [id] on hover and copying the [id] on click. */
internal fun TextComponent.Builder.appendNamedId(name: Component, id: String) {
    val hover = text {
        appendLine(id, ID_COLOR)
        append("Click to copy ID")
    }
    append(
        name.colorIfAbsent(ID_COLOR)
            .hoverEvent(HoverEvent.showText(hover))
            .clickEvent(ClickEvent.copyToClipboard(id))
    )
}

/** Appends the header after an empty line, separating this message from the previous ones. */
internal fun TextComponent.Builder.appendHeader(title: String) {
    appendLine()
    appendLine("----[ $title ]----", HEADER_COLOR)
}

internal fun TextComponent.Builder.appendStats(vararg stats: Pair<String, String>) {
    for ((key, value) in stats) {
        appendKey("$key: ")
        appendValue(value)
        appendLine()
    }
}

/** Appends stat with the copyable [id] value. Does nothing if [id] is `null`. */
internal fun TextComponent.Builder.appendIdStat(key: String, id: String?) {
    if (id == null) return
    appendKey("$key: ")
    appendId(id)
    appendLine()
}

/**
 * Appends a line for each of the [providers] with its IDs out of [ids], or why there are none.
 * With [isShortened], only IDs fitting the chat line are shown, all of them are in the hover of the others' amount.
 */
internal fun TextComponent.Builder.appendProviderValues(
    providers: NamespacedProviders<*>,
    ids: Collection<Key>,
    isShortened: Boolean,
) {
    val enabledProviders = providers.enabled.associateBy { it.service.id }
    val idsByNamespace = ids.groupBy { it.namespace() }
    for (providerId in providers.allIds) {
        val title = "  $providerId: "
        appendValue(title)

        val provider = enabledProviders[providerId]
        val ownIds = idsByNamespace[providerId].orEmpty()
        when {
            provider == null -> append("inactive", SECONDARY_COLOR)
            ownIds.isNotEmpty() -> {
                val shownCount = if (isShortened) countFittingIds(ownIds, MAX_SHORT_LINE_LENGTH - title.length) else ownIds.size
                appendIds(ownIds.take(shownCount))
                if (shownCount < ownIds.size) appendHiddenAmount(ownIds.size - shownCount, idsHover(providerId, ownIds))
            }
            // Only the deprecated API can't list values, other providers just have none
            provider.isBridge -> append("not listed (old API)", SECONDARY_COLOR)
            else -> appendNone()
        }
        appendLine()
    }
}

/** Returns how many of the first [ids] fit into [length] characters along with the amount of the others, at least one. */
private fun countFittingIds(ids: List<Key>, length: Int): Int {
    if (ids.joinToString { it.value() }.length <= length) return ids.size

    // Each ID is counted with the following separator, the last one precedes the amount of the others
    var usedLength = "+${ids.size} more".length
    val count = ids.takeWhile { id ->
        usedLength += id.value().length + ", ".length
        usedLength <= length
    }.size
    return count.coerceAtLeast(1)
}

/** Appends comma-separated paths of [ids], showing the full ID on hover and copying it on click. */
private fun TextComponent.Builder.appendIds(ids: List<Key>) {
    ids.forEachIndexed { index, id ->
        if (index != 0) append(", ", SECONDARY_COLOR)
        appendNamedId(Component.text(id.value()), id.asString())
    }
}

private fun TextComponent.Builder.appendHiddenAmount(amount: Int, hover: Component) {
    append(", ", SECONDARY_COLOR)
    append(
        Component.text("+$amount more", SECONDARY_COLOR, TextDecoration.UNDERLINED)
            .hoverEvent(HoverEvent.showText(hover))
    )
}

/** Lists paths of all [ids] of the provider with [providerId] under its name. */
private fun idsHover(providerId: String, ids: List<Key>): Component = text {
    appendLine(providerId, VALUE_COLOR)
    var lineLength = 0
    ids.forEachIndexed { index, id ->
        if (index != 0) {
            append(",", SECONDARY_COLOR)
            // The comma after the ID has to fit too
            if (lineLength + ", ".length + id.value().length < MAX_HOVER_LINE_LENGTH) {
                append(" ")
                lineLength += ", ".length
            } else {
                appendLine()
                lineLength = 0
            }
        }
        append(id.value(), ID_COLOR)
        lineLength += id.value().length
    }
}

/** Command shown in info output with its [usage] and [description] on hover. */
internal class CommandHint(val label: String, val usage: String, val description: Component, val clickEvent: ClickEvent)

/**
 * Hint for a command expecting arguments. On click, puts the command into the chat input.
 * [usage] uses `[required]` and `(optional)` notation for arguments.
 */
internal fun suggestedCommand(label: String, usage: String, description: String): CommandHint =
    suggestedCommand(label, usage, descriptionText(description))

internal fun suggestedCommand(label: String, usage: String, description: Component): CommandHint {
    val command = usage.substringBefore(" [").substringBefore(" (")
    return CommandHint(label, usage, description, ClickEvent.suggestCommand("$command "))
}

/** Hint for a command without arguments. Runs the [command] on click. */
internal fun executedCommand(label: String, command: String, description: String): CommandHint =
    CommandHint(label, command, descriptionText(description), ClickEvent.runCommand(command))

private fun descriptionText(description: String) = Component.text(description, SECONDARY_COLOR)

/** Appends the line with clickable [commands] after an empty line, separating them from the content. */
internal fun TextComponent.Builder.appendCommands(vararg commands: CommandHint) {
    appendLine()
    commands.forEachIndexed { index, command ->
        if (index != 0) append(" ")
        appendCommand(command)
    }
}

/** Appends the line with the [provider] ID and a button opening Mimic config to change it. */
internal fun TextComponent.Builder.appendProviderStat(key: String, provider: String?) {
    appendKey("$key: ")
    if (provider == null) appendNone() else appendValue(provider)
    append(" ")
    appendCommand(executedCommand("change", "/$COMMAND_NAME config", "Select another provider in Mimic config"))
    appendLine()
}

/** Appends clickable [command] label showing its usage and description on hover. */
private fun TextComponent.Builder.appendCommand(command: CommandHint) {
    append(
        Component.text("[${command.label}]", ACTION_COLOR)
            .hoverEvent(HoverEvent.showText(command.hover()))
            .clickEvent(command.clickEvent)
    )
}

internal fun CommandHint.hover(): Component = text {
    appendLine(usage, ACTION_COLOR)
    append(description)
}
