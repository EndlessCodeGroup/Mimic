// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import com.mojang.brigadier.exceptions.CommandSyntaxException
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/**
 * Runs the [action] on the thread owning the [target]: right away if it is the current one, otherwise using
 * the scheduler of the player. In the latter case the [sender] receives command errors of the [action]
 * or a message about the player leaving before it could run.
 */
internal fun Plugin.runOnOwningThread(target: Player, sender: CommandSender, action: () -> Unit) {
    if (Bukkit.isOwnedByCurrentRegion(target)) return action()

    val reportLeft = Runnable { sender.sendMessage(errorText("${target.name} left the server, nothing was done.")) }
    val isScheduled = target.scheduler.execute(this, { reportCommandErrors(sender, action) }, reportLeft, 1)
    if (!isScheduled) reportLeft.run()
}

/**
 * Runs the [action] on the thread owning the [location]: right away if it is the current one, otherwise using
 * the region scheduler. In the latter case the [sender] receives command errors of the [action].
 */
internal fun Plugin.runOnOwningThread(location: Location, sender: CommandSender, action: () -> Unit) {
    if (Bukkit.isOwnedByCurrentRegion(location)) return action()

    Bukkit.getRegionScheduler().execute(this, location) { reportCommandErrors(sender, action) }
}

/** Sends the command error thrown by the [action] to the [sender], as Brigadier can't do it for a scheduled action. */
private fun reportCommandErrors(sender: CommandSender, action: () -> Unit) {
    try {
        action()
    } catch (error: CommandSyntaxException) {
        sender.sendMessage(errorText(error.rawMessage.string))
    }
}
