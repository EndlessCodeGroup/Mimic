// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import io.papermc.paper.command.brigadier.CommandSourceStack
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.TextComponent
import ru.endlesscode.mimic.LookupResult
import ru.endlesscode.mimic.LookupStatus
import ru.endlesscode.mimic.ServiceRegistry
import ru.endlesscode.mimic.classes.Classes
import ru.endlesscode.mimic.internal.append

/**
 * Returns the ID found by looking up the typed [value], or throws a command error explaining why it isn't found.
 * The [valueName] is used in the message, like `track`.
 */
internal fun LookupResult.requireId(value: String, valueName: String): Key = foundId ?: throw commandError(
    when (status) {
        LookupStatus.AMBIGUOUS ->
            "Several plugins have $valueName '$value': ${ids.joinToString { "'${it.asString()}'" }}. Add the namespace."

        LookupStatus.NO_PROVIDER -> "Unknown $valueName '$value': ${noProviderReason(value, valueName)}."
        else -> "Unknown $valueName '$value'."
    }
)

/**
 * Looks up the typed value of the argument [name] with [lookup], see [LookupResult.requireId].
 * The [name] of the argument is used in the error message.
 */
internal fun CommandContext<*>.requireId(name: String, lookup: (String) -> LookupResult): Key {
    val value = getArgument<String>(name)
    return lookup(value).requireId(value, valueName = name)
}

/** Explains the [LookupStatus.NO_PROVIDER] status of the [value] with a namespace. */
private fun noProviderReason(value: String, valueName: String): String {
    val namespace = value.substringBefore(':').trim().lowercase()
    val plural = if (valueName.endsWith('s')) "${valueName}es" else "${valueName}s"
    return "no installed plugin provides $plural with the namespace '$namespace'"
}

/**
 * Returns the ID of the class for a command, or `null` if it isn't found by the [result] of looking up the [value].
 *
 * Plugins using the deprecated `ClassSystem` API can't list their classes, so lookup never finds them.
 * That's why a full ID in a namespace without listed classes is returned as is,
 * except for the reserved `mimic` and `minecraft` namespaces.
 */
internal fun Classes.findClassId(value: String, result: LookupResult = lookupClass(value)): Key? =
    result.foundId ?: if (result.status == LookupStatus.NOT_FOUND) unlistedClassId(value) else null

/** Returns the ID of the class found by [findClassId], or throws a command error. */
internal fun Classes.requireClassId(value: String): Key {
    val result = lookupClass(value)
    return findClassId(value, result) ?: result.requireId(value, "class")
}

/** Returns `true` if there are classes with the [namespace] in the list of all classes. */
internal fun Classes.hasListedClasses(namespace: String): Boolean =
    getAllClasses().any { it.key().namespace() == namespace }

private fun Classes.unlistedClassId(value: String): Key? {
    val isFullId = value.substringBefore(':', missingDelimiterValue = "").isNotEmpty() &&
            !value.endsWith(':') &&
            Key.parseable(value)
    if (!isFullId) return null
    return Key.key(value).takeUnless {
        ServiceRegistry.isAlwaysReserved(it.namespace()) || hasListedClasses(it.namespace())
    }
}

/**
 * Returns the ID of the slot for the class with [classId], or throws a command error.
 * Both IDs must have the same namespace, so a [value] without a namespace is looked up in the namespace of the class.
 */
internal fun Classes.requireSlotId(value: String, classId: Key): Key {
    val namespace = classId.namespace()
    if (':' !in value) {
        return lookupSlot("$namespace:$value").foundId
            ?: throw commandError("Unknown slot '$value' of '$namespace'.")
    }

    val slotId = lookupSlot(value).requireId(value, "slot")
    if (slotId.namespace() != namespace) {
        throw commandError("Slot '${slotId.asString()}' and class '${classId.asString()}' are from different plugins.")
    }
    return slotId
}

/**
 * Adds `[name] [value]` showing the result of [lookup]. The value is the rest of the command,
 * so a value with spaces can be checked exactly as written in a config.
 * The [valueName] is the name of the argument, and is used in the output, like `track`.
 */
internal fun CommandBuilder.lookupLiteral(
    name: String,
    valueName: String,
    lookup: (String) -> LookupResult,
    suggestValues: RequiredArgumentBuilder<CommandSourceStack, *>.() -> Unit,
) = literal(name) {
    argument(valueName, StringArgumentType.greedyString()) {
        suggestValues()
        executesAny { sender, context ->
            val value = context.getArgument<String>(valueName)
            sender.sendMessage(lookupText(lookup(value), value, valueName))
        }
    }
}

/** Describes the [result] of looking up the [value] with its status and copyable IDs. */
internal fun lookupText(result: LookupResult, value: String, valueName: String): TextComponent = successText {
    append("${valueName.replaceFirstChar(Char::uppercase)} '$value': ${result.status}")
    result.ids.forEachIndexed { index, id ->
        append(if (index == 0) " " else ", ")
        appendId(id.asString())
    }
    if (result.status == LookupStatus.NO_PROVIDER) append(", ${noProviderReason(value, valueName)}")
    append(".")
    if (result.status == LookupStatus.AMBIGUOUS) append(" Add the namespace.")
}
