// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

@file:Suppress("UnstableApiUsage")

package ru.endlesscode.mimic.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.StringReader
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.exceptions.CommandSyntaxException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.command.CommandSender
import org.bukkit.plugin.ServicePriority.Low
import org.bukkit.plugin.ServicePriority.Normal
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import ru.endlesscode.mimic.BukkitTestBase
import ru.endlesscode.mimic.LookupResult
import ru.endlesscode.mimic.LookupStatus
import ru.endlesscode.mimic.ServiceRegistry
import ru.endlesscode.mimic.classes.ClassProvider
import ru.endlesscode.mimic.impl.mimic.MimicClasses
import ru.endlesscode.mimic.test.TestClassProvider
import ru.endlesscode.mimic.test.classDefinition
import kotlin.test.Test

internal class IdLookupTest : BukkitTestBase() {

    private val thirdParty = mockPlugin("ThirdParty")
    private val classProviders = ServiceRegistry<ClassProvider>("ClassProvider", plugin, defaultId = "permissions")
    private var preferredProviderId = ""
    private val classes = MimicClasses(classProviders, preferredProviderId = { preferredProviderId })

    init {
        val fabled = TestClassProvider(
            id = "fabled",
            slots = listOf("class", "race"),
            classes = listOf(classDefinition("warrior"), classDefinition("elf")),
        )
        val heroes = TestClassProvider("heroes", slots = listOf("primary", "race"), classes = listOf(classDefinition("warrior")))
        // Like a bridged ClassSystem, which can't list its classes
        val legacy = TestClassProvider("legacy", slots = listOf("class"))

        classProviders.register(fabled, thirdParty, Normal)
        classProviders.register(heroes, thirdParty, Low)
        classProviders.register(legacy, thirdParty, Low)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "woodcutting", "Woodcutting", "McMMO:Wood-Cutter", "craftengine:default/palm_log", "jobs:miner:extra", "§!",
        ],
    )
    fun `when parse ID argument - should read any value up to the space`(value: String) {
        val reader = StringReader("$value 5")

        IdArgumentType("track").parse(reader) shouldBe value
        reader.remaining shouldBe " 5"
    }

    @ParameterizedTest
    @ValueSource(strings = ["", " 5"])
    fun `when parse empty ID argument - should fail`(input: String) {
        val error = shouldThrow<CommandSyntaxException> { IdArgumentType("track").parse(StringReader(input)) }

        error.rawMessage.string shouldBe "Expected track ID."
    }

    @Test
    fun `when execute command with ID argument - should look up the typed value`() {
        var executed: Pair<Key, Int>? = null
        val command = Commands.literal("set").then(
            Commands.argument("track", IdArgumentType("track")).then(
                Commands.argument("level", IntegerArgumentType.integer()).executes { context ->
                    val trackId = context.requireId("track") { value ->
                        value shouldBe "Woodcutting"
                        result(LookupStatus.FOUND, "mcmmo:woodcutting")
                    }
                    executed = trackId to context.getArgument<Int>("level")
                    1
                }
            )
        )
        val dispatcher = CommandDispatcher<CommandSourceStack>().apply { register(command) }

        dispatcher.execute("set Woodcutting 5", mockk<CommandSourceStack>())

        executed shouldBe (Key.key("mcmmo:woodcutting") to 5)
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "NOT_FOUND   | mcmmo:Unknown | track | Unknown track 'mcmmo:Unknown'.",
            "NO_PROVIDER | Jobs:Miner    | class | Unknown class 'Jobs:Miner': no installed plugin provides classes with the namespace 'jobs'.",
            "NO_PROVIDER | jobs:miner    | item  | Unknown item 'jobs:miner': no installed plugin provides items with the namespace 'jobs'.",
        ],
    )
    fun `when require ID that isn't found - should explain why`(
        status: LookupStatus,
        value: String,
        valueName: String,
        message: String,
    ) {
        assertCommandError(message) { result(status).requireId(value, valueName) }
    }

    @Test
    fun `when require ambiguous ID - should list candidates`() {
        val result = result(LookupStatus.AMBIGUOUS, "mcmmo:fishing", "auraskills:fishing")

        assertCommandError(
            "Several plugins have track 'fishing': 'mcmmo:fishing', 'auraskills:fishing'. Add the namespace."
        ) { result.requireId("fishing", "track") }
    }

    @ParameterizedTest
    @CsvSource(
        "Elf,           fabled:elf",
        "Heroes:Warrior, heroes:warrior",
        "legacy:mage,   legacy:mage",
    )
    fun `when require class - should find it or keep an ID that can't be checked`(value: String, expected: String) {
        classes.requireClassId(value) shouldBe Key.key(expected)
        classes.findClassId(value) shouldBe Key.key(expected)
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "warrior        | Several plugins have class 'warrior': 'fabled:warrior', 'heroes:warrior'. Add the namespace.",
            "fabled:unknown | Unknown class 'fabled:unknown'.",
            "mage           | Unknown class 'mage'.",
            "Legacy:Mage    | Unknown class 'Legacy:Mage'.",
            "legacy:        | Unknown class 'legacy:'.",
            ":mage          | Unknown class ':mage'.",
            "mimic:mage     | Unknown class 'mimic:mage'.",
            "minecraft:mage | Unknown class 'minecraft:mage'.",
            "jobs:miner     | Unknown class 'jobs:miner': no installed plugin provides classes with the namespace 'jobs'.",
        ],
    )
    fun `when require class that isn't found - should fail`(value: String, message: String) {
        assertCommandError(message) { classes.requireClassId(value) }
        classes.findClassId(value).shouldBeNull()
    }

    @ParameterizedTest
    @CsvSource(
        "race,        fabled:elf,  fabled:race",
        "Race,        fabled:elf,  fabled:race",
        "race,        heroes:warrior, heroes:race",
        "Fabled:Race, fabled:elf,  fabled:race",
        "class,       legacy:mage, legacy:class",
    )
    fun `when require slot - should find it in the plugin of the class`(value: String, classId: String, expected: String) {
        // The preferred plugin doesn't matter, the slot has to be in the namespace of the class
        preferredProviderId = "heroes"

        classes.requireSlotId(value, Key.key(classId)) shouldBe Key.key(expected)
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "primary        | Unknown slot 'primary' of 'fabled'.",
            "unknown        | Unknown slot 'unknown' of 'fabled'.",
            "fabled:unknown | Unknown slot 'fabled:unknown'.",
            "jobs:race      | Unknown slot 'jobs:race': no installed plugin provides slots with the namespace 'jobs'.",
            "Heroes:Race    | Slot 'heroes:race' and class 'fabled:elf' are from different plugins.",
        ],
    )
    fun `when require slot that doesn't fit the class - should fail`(value: String, message: String) {
        assertCommandError(message) { classes.requireSlotId(value, Key.key("fabled:elf")) }
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "FOUND       | Diamond Sword | minecraft:diamond_sword | Item 'Diamond Sword': FOUND 'minecraft:diamond_sword'.",
            "AMBIGUOUS   | ruby          | nexo:ruby,oraxen:ruby   | Item 'ruby': AMBIGUOUS 'nexo:ruby', 'oraxen:ruby'. Add the namespace.",
            "NOT_FOUND   | nexo:unknown  |                         | Item 'nexo:unknown': NOT_FOUND.",
            "NO_PROVIDER | jobs:ruby     |                         | Item 'jobs:ruby': NO_PROVIDER, no installed plugin provides items with the namespace 'jobs'.",
        ],
    )
    fun `when describe lookup result - should show status and IDs`(
        status: LookupStatus,
        value: String,
        ids: String?,
        text: String,
    ) {
        val result = result(status, *ids?.split(',')?.toTypedArray().orEmpty())

        lookupText(result, value, "item").plainText() shouldBe text
    }

    @Test
    fun `when execute lookup command - should look up the whole rest of the command`() {
        val sender = mockk<CommandSender>(relaxUnitFun = true)
        val source = mockk<CommandSourceStack> { every { this@mockk.sender } returns sender }
        val command = Commands.literal("items").apply {
            lookupLiteral("lookup", "item", lookup = { value ->
                value shouldBe "Minecraft:Diamond Sword"
                result(LookupStatus.FOUND, "minecraft:diamond_sword")
            }) {}
        }
        val dispatcher = CommandDispatcher<CommandSourceStack>().apply { register(command) }

        dispatcher.execute("items lookup Minecraft:Diamond Sword", source)

        val message = slot<Component>()
        verify { sender.sendMessage(capture(message)) }
        message.captured.plainText() shouldBe "Item 'Minecraft:Diamond Sword': FOUND 'minecraft:diamond_sword'."
    }

    private fun assertCommandError(message: String, block: () -> Unit) {
        shouldThrow<CommandSyntaxException> { block() }.rawMessage.string shouldBe message
    }

    private fun Component.plainText(): String = PlainTextComponentSerializer.plainText().serialize(this)

    private fun result(status: LookupStatus, vararg ids: String): LookupResult = object : LookupResult {
        override val status: LookupStatus = status
        override val ids: List<Key> = ids.map { Key.key(it) }
    }
}
