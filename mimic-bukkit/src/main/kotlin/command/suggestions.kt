// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

@file:Suppress("UnstableApiUsage")

package ru.endlesscode.mimic.command

import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.MessageComponentSerializer
import net.kyori.adventure.text.Component

/** Suggestion with an optional [tooltip] shown when hovering over it. */
internal class SuggestionHint(val text: String, val tooltip: Component? = null)

internal fun SuggestionsBuilder.suggest(hint: SuggestionHint): SuggestionsBuilder =
    if (hint.tooltip == null) {
        suggest(hint.text)
    } else {
        suggest(hint.text, MessageComponentSerializer.message().serialize(hint.tooltip))
    }

/**
 * Suggests options containing the already typed input, ignoring case.
 * Brigadier sorts suggestions alphabetically, so the order of options doesn't matter.
 */
internal fun RequiredArgumentBuilder<CommandSourceStack, *>.suggestsStrings(provideOptions: () -> Collection<String>) {
    suggests { _, builder ->
        val input = builder.remainingLowerCase
        provideOptions()
            .filter { input in it.lowercase() }
            .forEach(builder::suggest)
        builder.buildFuture()
    }
}

/**
 * Suggests namespaced IDs like `minecraft:stone`, matching the typed input against the path after namespace.
 * - Empty input: hints from [provideEmptyInputHints].
 * - `namespace:path`: [path hints][pathHints] from the namespace, or similar namespaces if the namespace is unknown.
 * - `path` without namespace: [path hints][pathHints] from all namespaces and namespaces starting with `path`.
 */
internal fun RequiredArgumentBuilder<CommandSourceStack, *>.suggestsIds(
    provideEmptyInputHints: (CommandContext<CommandSourceStack>) -> List<SuggestionHint>,
    provideIds: (CommandContext<CommandSourceStack>) -> Collection<String>,
) {
    suggests { context, builder ->
        val input = builder.remainingLowerCase
        val hints = if (input.isEmpty()) {
            provideEmptyInputHints(context)
        } else {
            idHints(input, provideIds(context))
        }
        hints.distinctBy { it.text }.forEach { builder.suggest(it) }
        builder.buildFuture()
    }
}

internal fun idHints(input: String, ids: Collection<String>): List<SuggestionHint> =
    collectIdHints(input, ids).distinctBy { it.text }

private fun collectIdHints(input: String, ids: Collection<String>): List<SuggestionHint> {
    val parsedIds = ids.map { id -> ParsedId(id) }
    val namespaces = parsedIds.map { it.namespace }.toSet()

    if (':' !in input) {
        return pathHints(input, parsedIds) + namespaces
            .filter { it.startsWith(input) }
            .map { namespace ->
                val hint = collapseFolders("$namespace:", parsedIds)
                SuggestionHint(hint, prefixTooltip(hint))
            }
    }

    val namespace = input.substringBefore(':')
    val path = input.substringAfter(':')
    return when (namespace) {
        in namespaces -> pathHints(path, parsedIds.filter { it.namespace == namespace })
        else -> namespaces
            .filter { namespace in it }
            .map { SuggestionHint("$it:$path", Component.text("Did you mean $it?")) }
    }
}

/**
 * Suggests IDs and folders, the path segments ending with `/`, like `default/` in `craftengine:default/palm_log`.
 * - Empty `path` or ending with `/`: IDs and folders directly inside the typed folder.
 * - Otherwise: IDs containing `path` and folders starting with `path`.
 */
private fun pathHints(path: String, ids: List<ParsedId>): List<SuggestionHint> {
    val isFolder = path.isEmpty() || path.endsWith('/')
    val matchingIds = ids
        .filter { if (isFolder) it.isDirectlyInside(path) else path in it.path }
        .map { SuggestionHint(it.id) }
    // Group IDs by folder first, so each folder is collapsed over its own IDs only
    val folders = ids
        .mapNotNull { id -> id.folderStartingWith(path)?.let { folder -> folder to id } }
        .groupBy(keySelector = { it.first }, valueTransform = { it.second })
        .map { (folder, folderIds) ->
            val hint = collapseFolders(folder, folderIds)
            SuggestionHint(hint, prefixTooltip(hint))
        }
    return matchingIds + folders
}

/** Returns tooltip for the [hint] made by [collapseFolders], or `null` if it is collapsed to a single ID. */
private fun prefixTooltip(hint: String): Component? = when {
    hint.endsWith(':') -> Component.text("Namespace")
    hint.endsWith('/') -> Component.text("Folder")
    else -> null
}

/** Suggests namespaces of the given [ids] collapsed to shared folders, with the [tooltip] for each namespace. */
internal fun namespaceHints(ids: List<String>, tooltip: (namespace: String) -> String): List<SuggestionHint> =
    ids.map(::ParsedId)
        .groupBy { it.namespace }
        .map { (namespace, namespaceIds) ->
            SuggestionHint(collapseFolders("$namespace:", namespaceIds), Component.text(tooltip(namespace)))
        }

/**
 * Extends [prefix] with the folders shared by all IDs starting with it,
 * so `craftengine:` becomes `craftengine:default/` if all IDs are inside `default/`.
 * If only one ID starts with [prefix], returns this ID.
 */
private fun collapseFolders(prefix: String, ids: List<ParsedId>): String {
    val matchingIds = ids.filter { it.id.startsWith(prefix, ignoreCase = true) }
    matchingIds.singleOrNull()?.let { return it.id }
    val commonPath = matchingIds
        .map { it.id.substring(prefix.length) }
        .reduceOrNull { common, path -> common.commonPrefixWith(path, ignoreCase = true) }
        .orEmpty()
    return prefix + commonPath.take(commonPath.lastIndexOf('/') + 1)
}

/** ID split to the lowercase namespace and path. */
private class ParsedId(val id: String) {
    val namespace: String = id.substringBefore(':', missingDelimiterValue = "").lowercase()
    val path: String = id.substringAfter(':').lowercase()

    fun isDirectlyInside(folder: String): Boolean = path.startsWith(folder) && '/' !in path.substring(folder.length)

    /** Returns the folder of this ID next to the typed [prefix] if it starts with [prefix], keeping the namespace. */
    fun folderStartingWith(prefix: String): String? {
        val folderEnd = path.indexOf('/', startIndex = prefix.lastIndexOf('/') + 1)
        if (folderEnd == -1) return null
        val folder = path.take(folderEnd + 1)
        return if (folder.startsWith(prefix)) id.dropLast(path.length) + folder else null
    }
}
