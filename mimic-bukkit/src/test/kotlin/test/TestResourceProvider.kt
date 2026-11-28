// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.test

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import ru.endlesscode.mimic.resources.ResourceProvider
import ru.endlesscode.mimic.resources.ResourceProvider.ResourceDefinition
import ru.endlesscode.mimic.resources.ResourceState

/**
 * In-memory resource provider with resources at [paths]. By default, the first one is primary,
 * and the player has each of them, with the amount `10` of `20`.
 */
internal class TestResourceProvider(
    override val id: String,
    vararg paths: String,
) : TestOperations(), ResourceProvider {
    var primaryResource: String? = paths.firstOrNull()
    val states: MutableMap<String, ResourceState> =
        paths.associateWithTo(mutableMapOf()) { ResourceState.of(10.0, 20.0) }
    var reads = 0

    /** What the plugin does with a requested amount: returns the amount to store. */
    var changeAmount: (current: Double, new: Double) -> Double = { _, new -> new }

    override val allResources: Collection<ResourceDefinition> = paths.map(::definition)
        get() = checked { field }

    override fun getPrimaryResource(player: Player): ResourceDefinition? =
        checked { reads++; primaryResource?.let(::definition) }

    override fun getState(player: Player, resourceId: String): ResourceState? =
        checked { reads++; states[resourceId] }

    override fun setAmount(player: Player, resourceId: String, amount: Double): Boolean {
        write("set $resourceId $amount")
        val state = states.getValue(resourceId)
        states[resourceId] = ResourceState.of(changeAmount(state.amount, amount), state.max)
        return true
    }

    private fun definition(path: String) = ResourceDefinition(path, Component.text("Name of $path"))
}
