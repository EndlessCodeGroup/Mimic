// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import com.mojang.brigadier.exceptions.CommandSyntaxException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.papermc.paper.threadedregions.scheduler.EntityScheduler
import io.papermc.paper.threadedregions.scheduler.RegionScheduler
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.command.CommandSender
import ru.endlesscode.mimic.BukkitTestBase
import kotlin.test.Test

internal class OwningThreadTest : BukkitTestBase() {

    private val server = Bukkit.getServer()
    private val entityScheduler = mockk<EntityScheduler>()
    private val regionScheduler = mockk<RegionScheduler>()
    private val location = mockk<Location>()
    private val sender = mockk<CommandSender>(relaxUnitFun = true)
    private var runCount = 0

    private val failingAction = {
        runCount++
        throw commandError("Failed.")
    }

    init {
        every { player.name } returns "Steve"
        every { player.scheduler } returns entityScheduler
        every { server.regionScheduler } returns regionScheduler
    }

    @Test
    fun `when current thread owns the player - should run the action in place`() {
        every { server.isOwnedByCurrentRegion(player) } returns true

        shouldThrow<CommandSyntaxException> { plugin.runOnOwningThread(player, sender, failingAction) }

        runCount shouldBe 1
    }

    @Test
    fun `when another thread owns the player - should run the action later and report its error to the sender`() {
        every { server.isOwnedByCurrentRegion(player) } returns false
        val task = slot<Runnable>()
        every { entityScheduler.execute(plugin, capture(task), any(), any()) } returns true

        plugin.runOnOwningThread(player, sender, failingAction)

        runCount shouldBe 0
        task.captured.run()
        runCount shouldBe 1
        verify { sender.sendMessage(errorText("Failed.")) }
    }

    @Test
    fun `when player leaves before the scheduled action - should tell the sender`() {
        every { server.isOwnedByCurrentRegion(player) } returns false
        val retired = slot<Runnable>()
        every { entityScheduler.execute(plugin, any(), capture(retired), any()) } returns true

        plugin.runOnOwningThread(player, sender, failingAction)
        retired.captured.run()

        runCount shouldBe 0
        verify { sender.sendMessage(errorText("Steve left the server, nothing was done.")) }
    }

    @Test
    fun `when player has already left - should tell the sender`() {
        every { server.isOwnedByCurrentRegion(player) } returns false
        every { entityScheduler.execute(plugin, any(), any(), any()) } returns false

        plugin.runOnOwningThread(player, sender, failingAction)

        runCount shouldBe 0
        verify { sender.sendMessage(errorText("Steve left the server, nothing was done.")) }
    }

    @Test
    fun `when current thread owns the location - should run the action in place`() {
        every { server.isOwnedByCurrentRegion(location) } returns true

        shouldThrow<CommandSyntaxException> { plugin.runOnOwningThread(location, sender, failingAction) }

        runCount shouldBe 1
    }

    @Test
    fun `when another thread owns the location - should run the action later and report its error to the sender`() {
        every { server.isOwnedByCurrentRegion(location) } returns false
        val task = slot<Runnable>()
        every { regionScheduler.execute(plugin, location, capture(task)) } just Runs

        plugin.runOnOwningThread(location, sender, failingAction)

        runCount shouldBe 0
        // Run the task as the owning thread would. The error of the action must not escape it
        task.captured.run()
        runCount shouldBe 1
        verify { sender.sendMessage(errorText("Failed.")) }
    }
}
