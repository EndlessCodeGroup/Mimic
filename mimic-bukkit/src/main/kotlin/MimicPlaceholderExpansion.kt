// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic

import me.clip.placeholderapi.expansion.PlaceholderExpansion
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import ru.endlesscode.mimic.classes.CharacterClass
import ru.endlesscode.mimic.level.LevelProgress
import ru.endlesscode.mimic.resources.ResourceState
import java.util.Locale

/**
 * PlaceholderAPI expansion giving levels, classes and resources of a player:
 * ```
 * %mimic_level_<track>%
 * %mimic_exp_<track>%
 * %mimic_exp_to_next_<track>%
 * %mimic_max_level_<track>%
 * %mimic_class_<slot>%
 * %mimic_class_id_<slot>%
 * %mimic_resource_<resource>%
 * %mimic_max_resource_<resource>%
 * ```
 * where `<track>` is a track ID, for example `mcmmo:woodcutting`, `<slot>` is a slot ID, for example `fabled:race`,
 * and `<resource>` is a resource ID, for example `mmocore:mana`.
 * All IDs are looked up using `lookup*` methods.
 *
 * With the `primary_` prefix instead of the ID, each of them gives the value of the primary track, class or resource,
 * for example `%mimic_primary_level%` or `%mimic_primary_max_resource%`.
 *
 * An unknown placeholder, or a track, slot or resource that isn't found, for example an ambiguous one, gives `null`,
 * so PlaceholderAPI leaves the placeholder unreplaced and a typo is visible.
 * A known placeholder without a value for the player gives an empty string.
 */
internal class MimicPlaceholderExpansion(
    private val mimic: Mimic,
    private val plugin: Plugin,
) : PlaceholderExpansion() {

    override fun getIdentifier(): String = "mimic"

    @Suppress("UnstableApiUsage")
    override fun getAuthor(): String = plugin.pluginMeta.authors.joinToString()

    @Suppress("UnstableApiUsage")
    override fun getVersion(): String = plugin.pluginMeta.version

    /** Keeps the expansion registered on `/papi reload`. */
    override fun persist(): Boolean = true

    /**
     * Names of placeholders mapped to the value for an ID as written in the placeholder: `<name>_<id>`.
     * The ID is `null` for the primary value: `primary_<name>`.
     */
    private val placeholders: Map<String, (Player?, String?) -> String?> = mapOf(
        "level" to trackValue { it.level.toString() },
        "exp" to trackValue { if (it.hasExp()) formatAmount(it.exp) else null },
        "exp_to_next" to trackValue { if (it.hasExpToNextLevel()) formatAmount(it.expToNextLevel) else null },
        "max_level" to trackValue { if (it.hasMaxLevel()) it.maxLevel.toString() else null },
        "class" to slotValue { PlainTextComponentSerializer.plainText().serialize(it.name()) },
        "class_id" to slotValue { it.key().asString() },
        "resource" to resourceValue { formatAmount(it.amount) },
        "max_resource" to resourceValue { formatAmount(it.max) },
    )

    /** The [player] is `null` if they are offline. May be called from any thread. */
    override fun onPlaceholderRequest(player: Player?, params: String): String? {
        if (params.startsWith(PRIMARY_PREFIX)) {
            return placeholders[params.removePrefix(PRIMARY_PREFIX)]?.invoke(player, null)
        }

        // The longest name wins: `exp_to_next_mining` also starts with `exp_`
        val name = placeholders.keys.filter { params.startsWith("${it}_") }.maxByOrNull { it.length } ?: return null
        return placeholders.getValue(name).invoke(player, params.removePrefix("${name}_"))
    }

    /** Value taken from the player's progress on a track. */
    private fun trackValue(value: (LevelProgress) -> String?) = placeholderValue(
        lookup = mimic.levels::lookupTrack,
        get = mimic.levels::getProgress,
        getPrimary = { player ->
            mimic.levels.getPrimaryTrack(player)?.let { mimic.levels.getProgress(player, it.key()) }
        },
        value = value,
    )

    /** Value taken from the player's class in a slot. */
    private fun slotValue(value: (CharacterClass) -> String) = placeholderValue(
        lookup = mimic.classes::lookupSlot,
        get = mimic.classes::getClassInSlot,
        getPrimary = mimic.classes::getPrimaryClass,
        value = value,
    )

    /** Value taken from the state of a resource. */
    private fun resourceValue(value: (ResourceState) -> String) = placeholderValue(
        lookup = mimic.resources::lookupResource,
        get = mimic.resources::getState,
        getPrimary = { player ->
            mimic.resources.getPrimaryResource(player)?.let { mimic.resources.getState(player, it.key()) }
        },
        value = value,
    )

    /**
     * Returns the [value] of what [get] returns for the looked up ID, or [getPrimary] if there is no ID.
     * The result is `null` if the ID isn't found, and empty if there is no value for the player.
     */
    private fun <T : Any> placeholderValue(
        lookup: (String) -> LookupResult,
        get: (Player, Key) -> T?,
        getPrimary: (Player) -> T?,
        value: (T) -> String?,
    ): (Player?, String?) -> String? = fun(player: Player?, id: String?): String? {
        val foundId = id?.let { lookup(it).foundId ?: return null }
        val found = player?.let { if (foundId == null) getPrimary(it) else get(it, foundId) }
        return found?.let(value).orEmpty()
    }

    /** Formats experience or a resource [amount] with up to two decimals: `100`, `12.5`, `0.25`. */
    private fun formatAmount(amount: Double): String =
        "%.2f".format(Locale.ROOT, amount).trimEnd('0').removeSuffix(".")

    private companion object {
        const val PRIMARY_PREFIX = "primary_"
    }
}
