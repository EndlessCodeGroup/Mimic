// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

@file:Suppress("DEPRECATION") // LevelSystem, ClassSystem and ItemsRegistry APIs are deprecated but still supported

package ru.endlesscode.mimic

import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.ServicePriority.*
import ru.endlesscode.mimic.classes.BukkitClassSystem
import ru.endlesscode.mimic.command.buildConfigMessage
import ru.endlesscode.mimic.config.MimicConfig
import ru.endlesscode.mimic.impl.mimic.MimicLevels
import ru.endlesscode.mimic.impl.mimic.getPrimaryClassProviderId
import ru.endlesscode.mimic.impl.vanilla.MinecraftLevelProvider
import ru.endlesscode.mimic.impl.vanilla.MinecraftPlayerInventory
import ru.endlesscode.mimic.internal.Log
import ru.endlesscode.mimic.items.BukkitItemsRegistry
import ru.endlesscode.mimic.items.ItemProvider
import ru.endlesscode.mimic.level.BukkitLevelSystem
import ru.endlesscode.mimic.level.LevelTrack
import ru.endlesscode.mimic.level.Levels
import ru.endlesscode.mimic.test.TestClassProvider
import ru.endlesscode.mimic.test.TestLevelProvider
import kotlin.test.Test

internal class MimicImplTest : BukkitTestBase() {

    private val thirdParty = mockPlugin("ThirdParty")
    private val otherPlugin = mockPlugin("Other")

    private var preferredLevelProvider = ""
    private var preferredClassProvider = ""
    private var preferredInventoryProvider = ""
    private val config: MimicConfig = mockk {
        every { levelProvider } answers { preferredLevelProvider }
        every { classProvider } answers { preferredClassProvider }
        every { resourceProvider } returns ""
        every { inventoryProvider } answers { preferredInventoryProvider }
        every { disabledItemProviders } returns emptySet()
        every { disabledBlockProviders } returns emptySet()
    }

    // SUT
    private val mimic = MimicImpl(plugin, config)

    init {
        mimic.registerLevelSystem(TestLevelSystemProvider("minecraft"), MimicApiLevel.CURRENT, plugin, Lowest)
        mimic.registerLevelProvider(MinecraftLevelProvider(), MimicApiLevel.CURRENT, plugin, Lowest)
        mimic.registerLevelSystem(TestLevelSystemProvider("custom"), MimicApiLevel.CURRENT, thirdParty, Normal)
        mimic.registerClassSystem(TestClassSystemProvider("permissions"), MimicApiLevel.CURRENT, plugin, Lowest)
    }

    @Test
    fun `when preferred level system is not set - should use the one with the highest priority`() {
        mimic.getLevelSystemProvider().id shouldBe "custom"
    }

    @Test
    fun `when preferred level system is set - should use it`() {
        preferredLevelProvider = "minecraft"

        mimic.getLevelSystemProvider().id shouldBe "minecraft"
    }

    @Test
    fun `when preferred level system is unknown - should use the one with the highest priority`() {
        preferredLevelProvider = "unknown"

        mimic.getLevelSystemProvider().id shouldBe "custom"
    }

    @Test
    fun `when plugin of the level system is not enabled - should skip it`() {
        disabledPlugins += "ThirdParty"

        mimic.getLevelSystemProvider().id shouldBe "minecraft"
    }

    @OptIn(ExperimentalMimicApi::class)
    @Test
    fun `when preferred inventory provider is unknown - should warn about it once`() {
        mimic.registerPlayerInventoryProvider(MinecraftPlayerInventory.Provider(), MimicApiLevel.CURRENT, plugin, Lowest)
        preferredInventoryProvider = "unknown"
        val messages = captureLog()

        repeat(2) { mimic.getPlayerInventoryProvider().id shouldBe "minecraft" }

        messages shouldHaveSize 1
    }

    @Test
    fun `when plugin is disabled - should unregister its services`() {
        mimic.onPluginDisable(PluginDisableEvent(thirdParty))

        mimic.getAllLevelSystemProviders().keys shouldContainExactly listOf("minecraft")
    }

    @Test
    fun `when preferred level system is a level provider - should use the level system with the highest priority`() {
        mimic.registerLevelProvider(levelProvider("tracks"), MimicApiLevel.CURRENT, thirdParty, Normal)
        preferredLevelProvider = "tracks"

        mimic.getLevelSystemProvider().id shouldBe "custom"
    }

    @Test
    fun `when level provider is set in config - should use its primary track`() {
        mimic.registerLevelProvider(levelProvider("tracks"), MimicApiLevel.CURRENT, thirdParty, Lowest)
        preferredLevelProvider = "tracks"

        mimic.levels.getPrimaryTrack(player)?.key()?.asString() shouldBe "tracks:level"
    }

    @Test
    fun `when plugin is disabled - should unregister its level providers`() {
        mimic.registerLevelProvider(levelProvider("tracks"), MimicApiLevel.CURRENT, thirdParty, Normal)

        mimic.onPluginDisable(PluginDisableEvent(thirdParty))

        mimic.levels.getAllTracks().map { it.key().asString() } shouldContainExactly listOf("minecraft:level")
    }

    @Test
    fun `when level system is registered - should provide it as track level`() {
        mimic.levels.getAllTracks().keys() shouldContainExactly listOf("custom:level", "minecraft:level")
        mimic.levels.getPrimaryTrack(player)?.key()?.asString() shouldBe "custom:level"
    }

    @Test
    fun `when level system is registered after level provider with the same ID - should keep level provider`() {
        mimic.registerLevelProvider(levelProvider("tracks"), MimicApiLevel.CURRENT, thirdParty, Normal)
        mimic.registerLevelSystem(TestLevelSystemProvider("tracks"), MimicApiLevel.CURRENT, thirdParty, Normal)

        mimic.levels.trackName("tracks:level") shouldBe Component.text("Name of level")
    }

    @Test
    fun `when level provider is registered after level system with the same ID - should replace it`() {
        mimic.registerLevelSystem(TestLevelSystemProvider("tracks"), MimicApiLevel.CURRENT, thirdParty, Normal)
        mimic.registerLevelProvider(levelProvider("tracks"), MimicApiLevel.CURRENT, thirdParty, Normal)

        mimic.levels.trackName("tracks:level") shouldBe Component.text("Name of level")
    }

    @Test
    fun `when level provider is registered after level system by another plugin - should replace it`() {
        mimic.registerLevelSystem(TestLevelSystemProvider("tracks"), MimicApiLevel.CURRENT, thirdParty, High)
        mimic.registerLevelProvider(levelProvider("tracks"), MimicApiLevel.CURRENT, otherPlugin, Normal)

        mimic.levels.trackName("tracks:level") shouldBe Component.text("Name of level")
    }

    @Test
    fun `when level system is replaced - should provide the new one`() {
        mimic.registerLevelSystem(TestLevelSystemProvider("builtin"), MimicApiLevel.CURRENT, plugin, Normal)
        mimic.registerLevelSystem(TestLevelSystemProvider("builtin"), MimicApiLevel.CURRENT, thirdParty, Normal)

        (mimic.levels as MimicLevels).providers.enabled.single { it.service.id == "builtin" }.plugin shouldBe thirdParty
    }

    @Test
    fun `when class system is registered - should provide it via classes as a single slot`() {
        mimic.registerClassSystem(TestClassSystemProvider("legacy"), MimicApiLevel.CURRENT, thirdParty, Normal)

        mimic.classes.getAllSlots().map { it.key().asString() } shouldContainExactly listOf("legacy:class")
        mimic.classes.getPrimaryClass(player)?.key()?.asString() shouldBe "legacy:mage"
        mimic.classes.lookupSlot("class").foundId?.asString() shouldBe "legacy:class"
        mimic.classes.lookupSlot("permissions:class").status shouldBe LookupStatus.NOT_FOUND
        // The old API can't list classes
        mimic.classes.lookupClass("legacy:mage").status shouldBe LookupStatus.NOT_FOUND
    }

    @Test
    fun `when class provider is registered after class system by another plugin - should replace it`() {
        mimic.registerClassSystem(TestClassSystemProvider("rpg"), MimicApiLevel.CURRENT, thirdParty, High)
        mimic.registerClassProvider(classProvider("rpg"), MimicApiLevel.CURRENT, otherPlugin, Normal)

        mimic.classes.getAllSlots().map { it.key().asString() } shouldContainExactly listOf("rpg:native")
    }

    @Test
    fun `when class system is registered after class provider with the same ID - should not bridge it`() {
        mimic.registerClassProvider(classProvider("rpg"), MimicApiLevel.CURRENT, thirdParty, Normal)
        mimic.registerClassSystem(TestClassSystemProvider("rpg"), MimicApiLevel.CURRENT, otherPlugin, High)

        mimic.classes.getAllSlots().map { it.key().asString() } shouldContainExactly listOf("rpg:native")
    }

    @Test
    fun `when class provider uses reserved ID - should not register it`() {
        val provider = classProvider("permissions")

        mimic.registerClassProvider(provider, MimicApiLevel.CURRENT, thirdParty, Normal) shouldBe null
    }

    @Test
    fun `when another plugin registers a deprecated service with ID of Mimic integration - should log what is used`() {
        mimic.registerLevelProvider(levelProvider("hooked"), MimicApiLevel.CURRENT, plugin, Normal)
        val messages = captureLog()

        mimic.registerLevelSystem(TestLevelSystemProvider("hooked"), MimicApiLevel.CURRENT, thirdParty, High)

        messages shouldContainExactly listOf(
            "[Deprecated] LevelSystem 'hooked' registered by $thirdParty, overridden by Mimic.\n" +
                "Please ask ThirdParty authors (Plugin Author) to migrate to LevelProvider."
        )
    }

    @Test
    fun `when another plugin registers a deprecated service - should log how it is available`() {
        val messages = captureLog()

        mimic.registerLevelSystem(TestLevelSystemProvider("legacy"), MimicApiLevel.CURRENT, thirdParty, Normal)

        messages shouldContainExactly listOf(
            "[Deprecated] LevelSystem 'legacy' registered by $thirdParty, available as 'legacy:level'.\n" +
                "Please ask ThirdParty authors (Plugin Author) to migrate to LevelProvider."
        )
    }

    @Test
    fun `when plugin registers both APIs - should not ask to migrate`() {
        mimic.registerLevelProvider(levelProvider("both"), MimicApiLevel.CURRENT, thirdParty, Normal)
        val messages = captureLog()

        mimic.registerLevelSystem(TestLevelSystemProvider("both"), MimicApiLevel.CURRENT, thirdParty, Normal)

        messages shouldContainExactly listOf("LevelSystem 'both' registered by $thirdParty")
    }

    @Test
    fun `when server is loaded with several providers to choose from - should suggest to choose one`() {
        mimic.registerLevelProvider(levelProvider("tracks"), MimicApiLevel.CURRENT, thirdParty, High)

        loadServer() shouldContainExactly listOf(
            "Several plugins provide levels: tracks, custom.\n" +
                "Mimic tries 'tracks' first. To select the preferred one, run /mimic config"
        )
    }

    @Test
    fun `when server is loaded with a single plugin to choose from - should log nothing`() {
        mimic.registerClassProvider(classProvider("rpg"), MimicApiLevel.CURRENT, thirdParty, Normal)

        loadServer().shouldBeEmpty()
    }

    @Test
    fun `when server is loaded with a provider chosen in config - should log nothing`() {
        mimic.registerLevelProvider(levelProvider("tracks"), MimicApiLevel.CURRENT, thirdParty, High)
        preferredLevelProvider = "custom"

        loadServer().shouldBeEmpty()
    }

    @Test
    fun `when provider chosen in config is unavailable - should show it crossed out in the config`() {
        preferredLevelProvider = "unknown"

        val message = configMessage()

        val value = message.withDescendants().single { it.hasDecoration(TextDecoration.STRIKETHROUGH) }
        plainText(value) shouldBe "unknown"
    }

    @Test
    fun `when config is shown to someone who can't click it - should not show reset`() {
        preferredLevelProvider = "minecraft"

        plainText(configMessage(isClickable = false)) shouldContain "level-provider: minecraft\n"
    }

    @Test
    fun `when there are no class plugins - should provide permissions only via class system`() {
        mimic.getClassSystemProvider().id shouldBe "permissions"

        mimic.classes.getAllSlots().shouldBeEmpty()
        mimic.classes.getAllClasses().shouldBeEmpty()
        mimic.classes.getClasses(player).shouldBeEmpty()
        mimic.classes.getPrimaryClass(player).shouldBeNull()
        mimic.getPrimaryClassProviderId().shouldBeNull()
    }

    @Test
    fun `when preferred class system is a bridged class system - should use it`() {
        mimic.registerClassSystem(TestClassSystemProvider("legacy"), MimicApiLevel.CURRENT, thirdParty, Normal)
        mimic.registerClassSystem(TestClassSystemProvider("other"), MimicApiLevel.CURRENT, otherPlugin, High)
        preferredClassProvider = "legacy"

        mimic.getClassSystemProvider().id shouldBe "legacy"
        mimic.classes.getPrimaryClass(player)?.key()?.asString() shouldBe "legacy:mage"
    }

    @Test
    fun `when preferred class system is permissions - should use it only as class system`() {
        mimic.registerClassSystem(TestClassSystemProvider("legacy"), MimicApiLevel.CURRENT, thirdParty, Normal)
        preferredClassProvider = "permissions"

        mimic.getClassSystemProvider().id shouldBe "permissions"
        mimic.classes.getPrimaryClass(player)?.key()?.asString() shouldBe "legacy:mage"
    }

    @Test
    fun `when preferred class system is a class provider - should use the class system with the highest priority`() {
        mimic.registerClassProvider(classProvider("rpg"), MimicApiLevel.CURRENT, thirdParty, Normal)
        preferredClassProvider = "rpg"

        mimic.getClassSystemProvider().id shouldBe "permissions"
    }

    @Test
    fun `when items registry is registered - should provide its items via items`() {
        mimic.registerItemsRegistry(TestItemsRegistry("legacy"), MimicApiLevel.CURRENT, thirdParty, Normal)

        mimic.items.getAllItems().map { it.asString() } shouldContainExactly listOf("legacy:registry_item")
        mimic.itemsRegistry.knownIds shouldContainExactly listOf("legacy:registry_item")
        mimic.getAllItemsRegistries().keys shouldContainExactly listOf("legacy")
    }

    // https://github.com/EndlessCodeGroup/Mimic/issues/85
    @Test
    fun `when items registry is registered - should keep its own way to compare items`() {
        val registry =
            mimic.registerItemsRegistry(TestItemsRegistry("legacy"), MimicApiLevel.CURRENT, thirdParty, Normal)

        registry?.isSameItem(ItemStack(Material.STONE), "any").shouldBeTrue()
    }

    @Test
    fun `when item provider is registered after items registry by another plugin - should replace it`() {
        mimic.registerItemsRegistry(TestItemsRegistry("custom"), MimicApiLevel.CURRENT, thirdParty, High)
        mimic.registerItemProvider(TestItemProvider("custom"), MimicApiLevel.CURRENT, otherPlugin, Normal)

        mimic.items.getAllItems().map { it.asString() } shouldContainExactly listOf("custom:provider_item")
    }

    @Test
    fun `when items registry is registered after item provider with the same ID - should not bridge it`() {
        mimic.registerItemProvider(TestItemProvider("custom"), MimicApiLevel.CURRENT, thirdParty, Normal)
        mimic.registerItemsRegistry(TestItemsRegistry("custom"), MimicApiLevel.CURRENT, otherPlugin, High)

        mimic.items.getAllItems().map { it.asString() } shouldContainExactly listOf("custom:provider_item")
    }

    @Test
    fun `when items registry of ItemsAdder is registered - should not bridge it`() {
        mimic.registerItemsRegistry(TestItemsRegistry("ia"), MimicApiLevel.CURRENT, thirdParty, Normal)

        mimic.items.getAllItems().shouldBeEmpty()
        mimic.getAllItemsRegistries().keys shouldContainExactly listOf("ia")
    }

    @Test
    fun `when plugin is disabled - should unregister its items registries and item providers`() {
        mimic.registerItemsRegistry(TestItemsRegistry("legacy"), MimicApiLevel.CURRENT, thirdParty, Normal)
        mimic.registerItemProvider(TestItemProvider("custom"), MimicApiLevel.CURRENT, thirdParty, Normal)

        mimic.onPluginDisable(PluginDisableEvent(thirdParty))

        mimic.items.getAllItems().shouldBeEmpty()
    }

    /** Returns messages logged when the server is loaded. */
    @OptIn(ExperimentalMimicApi::class)
    private fun loadServer(): List<String> {
        mimic.registerPlayerInventoryProvider(MinecraftPlayerInventory.Provider(), MimicApiLevel.CURRENT, plugin, Lowest)
        val messages = captureLog()
        mimic.onServerLoad(mockk())
        return messages
    }

    @OptIn(ExperimentalMimicApi::class)
    private fun configMessage(isClickable: Boolean = true): Component {
        mimic.registerPlayerInventoryProvider(MinecraftPlayerInventory.Provider(), MimicApiLevel.CURRENT, plugin, Lowest)
        return buildConfigMessage(mimic, config, isClickable)
    }

    private fun plainText(component: Component): String = PlainTextComponentSerializer.plainText().serialize(component)

    private fun Component.withDescendants(): List<Component> =
        listOf(this) + children().flatMap { it.withDescendants() }

    private fun captureLog(): List<String> {
        val messages = mutableListOf<String>()
        Log.init({ _, message, _ -> messages += message.orEmpty() })
        return messages
    }

    private fun List<LevelTrack>.keys() = map { it.key().asString() }

    private fun Levels.trackName(id: String) = getAllTracks().single { it.key().asString() == id }.name()

    private fun levelProvider(id: String) = TestLevelProvider(id, "level")

    private fun classProvider(id: String) = TestClassProvider(id, slots = listOf("native"))

    private class TestLevelSystemProvider(override val id: String) : BukkitLevelSystem.Provider {
        override fun getSystem(player: Player): BukkitLevelSystem = error("Not used")
    }

    private class TestItemProvider(override val id: String) : ItemProvider {
        override val allItems: Collection<String> = listOf("provider_item")
        override fun getItemId(item: ItemStack): String? = null
        override fun createItem(itemId: String, amount: Int, player: Player?, payload: String?): ItemStack? = null
    }

    private class TestItemsRegistry(override val id: String) : BukkitItemsRegistry {
        override val knownIds: Collection<String> = listOf("registry_item")
        override fun isSameItem(item: ItemStack, itemId: String): Boolean = true
        override fun isItemExists(itemId: String): Boolean = itemId in knownIds
        override fun getItemId(item: ItemStack): String? = null
        override fun getItem(itemId: String, payload: Any?, amount: Int): ItemStack? = null
    }

    private class TestClassSystemProvider(override val id: String) : BukkitClassSystem.Provider {
        override fun getSystem(player: Player): BukkitClassSystem = mockk {
            every { primaryClass } returns "Mage"
        }
    }
}
