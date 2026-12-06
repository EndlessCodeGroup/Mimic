// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.resources

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import ru.endlesscode.mimic.resources.ResourceProvider.ResourceDefinition

/**
 * Provider of the single primary resource `mana`, for plugins with mana only.
 * Implement the methods without resource ID, requests for other resources return `null` or `false`.
 */
internal abstract class SingleResourceProvider : ResourceProvider {

    final override val allResources: Collection<ResourceDefinition> get() = listOf(mana)

    final override fun getPrimaryResource(player: Player): ResourceDefinition = mana

    final override fun getState(player: Player, resourceId: String): ResourceState? =
        if (resourceId == MANA_ID) getState(player) else null

    final override fun setAmount(player: Player, resourceId: String, amount: Double): Boolean =
        resourceId == MANA_ID && setAmount(player, amount)

    abstract fun getState(player: Player): ResourceState?
    open fun setAmount(player: Player, amount: Double): Boolean = false

    /** Read on each access, as plugins may load and reload their names after the provider is created. */
    protected open val manaName: Component get() = Component.text("Mana")

    private val mana: ResourceDefinition get() = ResourceDefinition(MANA_ID, manaName)

    private companion object {
        const val MANA_ID = "mana"
    }
}
