// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.internal

import org.bukkit.Bukkit
import org.bukkit.block.Block
import org.bukkit.entity.Player

/**
 * Throws [IllegalStateException] if the current thread doesn't own the [player], so the [method] can't change them.
 * Offline players pass, because they aren't changed.
 */
internal fun checkOwningThread(player: Player, method: String) {
    check(!player.isOnline || Bukkit.isOwnedByCurrentRegion(player)) {
        "$method must be called on the thread owning the player '${player.name}'. " +
            "Schedule the call with the player's scheduler."
    }
}

/** Throws [IllegalStateException] if the current thread doesn't own the [block], so the [method] can't access it. */
internal fun checkOwningThread(block: Block, method: String) {
    check(Bukkit.isOwnedByCurrentRegion(block)) {
        // Coordinates and the world don't access the block, so any thread can read them
        "$method must be called on the thread owning the block at ${block.x} ${block.y} ${block.z} in the world '${block.world.name}'. " +
            "Schedule the call with the region scheduler."
    }
}
