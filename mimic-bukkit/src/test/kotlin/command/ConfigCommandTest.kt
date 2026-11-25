// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

@file:Suppress("UnstableApiUsage")

package ru.endlesscode.mimic.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class ConfigCommandTest {

    private var chosenValue: String? = null
    private val source = mockk<CommandSourceStack> { every { sender } returns mockk() }

    private val dispatcher = CommandDispatcher<CommandSourceStack>().apply {
        val command = Commands.literal("add").apply {
            stringSetArgument(
                name = "item-provider",
                valueDescription = "item provider",
                provideOptions = { setOf("mmoitems", "nexo") },
                permanentOptions = setOf("minecraft"),
            ) { _, value -> chosenValue = value }
        }
        register(command)
    }

    @ParameterizedTest
    @CsvSource(
        "mmoitems, mmoitems",
        "MMOItems, mmoitems",
        "NEXO,     nexo",
    )
    fun `when set an option - should ignore case and pass the spelling of the option`(value: String, expected: String) {
        dispatcher.execute("add $value", source)

        chosenValue shouldBe expected
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "Oraxen    | Unknown item provider 'Oraxen'",
            "minecraft | Built-in item provider 'minecraft' can't be disabled",
            "Minecraft | Built-in item provider 'Minecraft' can't be disabled",
        ],
    )
    fun `when set a value that isn't allowed - should fail`(value: String, message: String) {
        val error = shouldThrow<CommandSyntaxException> { dispatcher.execute("add $value", source) }

        error.rawMessage.string shouldBe message
        chosenValue.shouldBeNull()
    }
}
