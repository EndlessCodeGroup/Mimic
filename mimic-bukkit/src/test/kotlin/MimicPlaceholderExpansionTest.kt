// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.plugin.ServicePriority.Lowest
import org.bukkit.plugin.ServicePriority.Normal
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import ru.endlesscode.mimic.classes.ClassProvider
import ru.endlesscode.mimic.impl.mimic.MimicClasses
import ru.endlesscode.mimic.impl.mimic.MimicLevels
import ru.endlesscode.mimic.impl.mimic.MimicResources
import ru.endlesscode.mimic.level.LevelProgress
import ru.endlesscode.mimic.level.LevelProvider
import ru.endlesscode.mimic.resources.ResourceProvider
import ru.endlesscode.mimic.resources.ResourceState
import ru.endlesscode.mimic.test.TestClassProvider
import ru.endlesscode.mimic.test.TestLevelProvider
import ru.endlesscode.mimic.test.TestResourceProvider
import ru.endlesscode.mimic.test.levelProgress
import kotlin.test.Test

internal class MimicPlaceholderExpansionTest : BukkitTestBase() {

    private val thirdParty = mockPlugin("ThirdParty")

    private val levelProviders = ServiceRegistry<LevelProvider>("LevelProvider", plugin, defaultId = "minecraft")
    private val classProviders = ServiceRegistry<ClassProvider>("ClassProvider", plugin, defaultId = "permissions")
    private val resourceProviders =
        ServiceRegistry<ResourceProvider>("ResourceProvider", plugin, defaultId = "minecraft")
    private var preferredResourceProviderId = ""

    private val minecraft = TestLevelProvider(id = "minecraft", "level").apply { progress.clear() }
    private val skills = TestLevelProvider(id = "skills", "mining", "profession/fly_fishing")
    private val rpg = TestClassProvider(
        id = "rpg",
        slots = listOf("class", "race"),
        classes = listOf(
            ClassProvider.ClassDefinition(
                "fire_mage",
                Component.text("Fire ", NamedTextColor.RED).append(Component.text("Mage")),
            ),
        ),
        playerClasses = mapOf("class" to "fire_mage"),
    )

    private val minecraftResources = TestResourceProvider(id = "minecraft", "food").apply {
        primaryResource = null
        states.clear()
    }
    private val rpgResources = TestResourceProvider(id = "rpg", "mana", "stamina").apply {
        states.remove("stamina")
        states["mana"] = ResourceState.of(15.0, 20.0)
    }

    private val mimic: Mimic = mockk {
        every { levels } returns MimicLevels(levelProviders, preferredProviderId = { "" })
        every { classes } returns MimicClasses(classProviders, preferredProviderId = { "" })
        every { resources } returns
            MimicResources(resourceProviders, preferredProviderId = { preferredResourceProviderId })
    }

    // SUT
    private val expansion = MimicPlaceholderExpansion(mimic, plugin)

    init {
        every { player.player } returns player
        levelProviders.register(minecraft, plugin, Lowest)
        levelProviders.register(skills, thirdParty, Normal)
        classProviders.register(rpg, thirdParty, Normal)
        resourceProviders.register(minecraftResources, plugin, Lowest)
        resourceProviders.register(rpgResources, thirdParty, Normal)
    }

    @ParameterizedTest
    @CsvSource(
        "level_skills:mining,        5",
        "exp_skills:mining,          10",
        "exp_to_next_skills:mining,  100",
        "max_level_skills:mining,    99",
        "class_rpg:class,            Fire Mage",
        "class_id_rpg:class,         rpg:fire_mage",
        "resource_rpg:mana,          15",
        "max_resource_rpg:mana,      20",
        "primary_level,              5",
        "primary_exp,                10",
        "primary_exp_to_next,        100",
        "primary_max_level,          99",
        "primary_class,              Fire Mage",
        "primary_class_id,           rpg:fire_mage",
        "primary_resource,           15",
        "primary_max_resource,       20",
    )
    fun `when request placeholder - should return its value`(params: String, expected: String) {
        request(params) shouldBe expected
    }

    @ParameterizedTest
    @CsvSource(
        "level_mining,        5",
        "exp_mining,          10",
        "exp_to_next_mining,  100",
        "max_level_mining,    99",
        "class_class,         Fire Mage",
        "class_id_class,      rpg:fire_mage",
        "resource_mana,       15",
        "max_resource_mana,   20",
    )
    fun `when ID has no namespace and a single plugin has the name - should find it`(params: String, expected: String) {
        request(params) shouldBe expected
    }

    @ParameterizedTest
    @ValueSource(strings = ["level_skills:profession/fly_fishing", "level_profession/fly_fishing"])
    fun `when track ID contains separators - should keep them`(params: String) {
        skills.progress["profession/fly_fishing"] = levelProgress(level = 7)

        request(params) shouldBe "7"
    }

    @ParameterizedTest
    @CsvSource(
        "level_Skills:Mining,   5",
        "level_SKILLS:MINING,   5",
        "level_Mining,          5",
        "class_id_RPG:Class,    rpg:fire_mage",
        "class_id_CLASS,        rpg:fire_mage",
        "max_resource_RPG:Mana, 20",
    )
    fun `when ID is not lowercase - should find it`(params: String, expected: String) {
        request(params) shouldBe expected
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            // Unknown placeholders
            "",
            "unknown",
            "level",
            "levels_skills:mining",
            "LEVEL_skills:mining",
            "primary_level_skills:mining",
            "CLASS_rpg:class",
            "primary_class_rpg:class",
            "resource",
            "max_resource",
            "primary_resource_rpg:mana",
            "primary_max_resource_rpg:mana",
            "max_primary_resource",
            "primary",
            "primary_",
            "primary_unknown",
            "primary_level_",
            "primary_primary_level",
            "PRIMARY_level",
            // Malformed IDs
            "level_",
            "level_:level",
            "level_skills:mining:extra",
            "level_skills:min ing",
            "class_",
            "class_id_",
            "class_rpg:class:extra",
            "resource_",
            "max_resource_",
            // Unknown namespaces
            "level_unknown:mining",
            "class_unknown:class",
            // Unknown tracks and slots
            "level_unknown",
            "level_skills:unknown",
            "exp_skills:unknown",
            "exp_to_next_skills:unknown",
            "max_level_skills:unknown",
            "exp_to_next_skills",
            "class_name",
            "class_rpg:unknown",
            "class_id_rpg:unknown",
            "resource_unknown",
            "resource_rpg:unknown",
            "max_resource_unknown:mana",
        ],
    )
    fun `when placeholder is unknown, or its ID is not found - should return null`(params: String) {
        request(params).shouldBeNull()
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "level_mining",
            "exp_mining",
            "exp_to_next_mining",
            "max_level_mining",
        ],
    )
    fun `when several plugins have the track name - should return null`(params: String) {
        levelProviders.register(TestLevelProvider(id = "jobs", "mining"), thirdParty, Normal)

        request(params).shouldBeNull()
    }

    @ParameterizedTest
    @ValueSource(strings = ["class_race", "class_id_race"])
    fun `when several plugins have the slot name - should return null`(params: String) {
        classProviders.register(TestClassProvider(id = "other", slots = listOf("race")), thirdParty, Normal)

        request(params).shouldBeNull()
    }

    @ParameterizedTest
    @ValueSource(strings = ["resource_mana", "max_resource_mana"])
    fun `when several plugins have the resource name - should return null`(params: String) {
        resourceProviders.register(TestResourceProvider(id = "other", "mana"), thirdParty, Normal)

        request(params).shouldBeNull()
    }

    @Test
    fun `when preferred plugin has the ambiguous resource name - should use it`() {
        val other = TestResourceProvider(id = "other", "mana")
        other.states["mana"] = ResourceState.of(1.0, 2.0)
        resourceProviders.register(other, thirdParty, Normal)
        preferredResourceProviderId = "other"

        request("resource_mana") shouldBe "1"
        request("primary_max_resource") shouldBe "2"
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "level_skills:mining",
            "level_mining",
            "exp_skills:mining",
            "exp_to_next_skills:mining",
            "max_level_skills:mining",
            "primary_level",
            "primary_exp",
            "primary_exp_to_next",
            "primary_max_level",
            "primary_class",
            "primary_class_id",
            "class_rpg:class",
            "class_id_rpg:class",
            "resource_rpg:mana",
            "resource_mana",
            "max_resource_rpg:mana",
            "primary_resource",
            "primary_max_resource",
        ],
    )
    fun `when player is offline - should return empty string`(params: String) {
        every { player.isOnline } returns false

        request(params) shouldBe ""
        expansion.onRequest(null, params) shouldBe ""
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "level_minecraft:level",
            "exp_minecraft:level",
            "exp_to_next_minecraft:level",
            "max_level_minecraft:level",
        ],
    )
    fun `when player has no progress on known track - should return empty string`(params: String) {
        request(params) shouldBe ""
    }

    @Test
    fun `when track has no value - should return empty string`() {
        skills.progress["mining"] = LevelProgress.level(5).minLevel(1).build()

        request("level_skills:mining") shouldBe "5"
        request("exp_skills:mining") shouldBe ""
        request("exp_to_next_skills:mining") shouldBe ""
        request("max_level_skills:mining") shouldBe ""
        request("primary_level") shouldBe "5"
        request("primary_exp") shouldBe ""
        request("primary_exp_to_next") shouldBe ""
        request("primary_max_level") shouldBe ""
    }

    @ParameterizedTest
    @ValueSource(strings = ["primary_level", "primary_exp", "primary_exp_to_next", "primary_max_level"])
    fun `when player has no primary track - should return empty string`(params: String) {
        skills.primaryTrack = null
        minecraft.primaryTrack = null

        request(params) shouldBe ""
    }

    @ParameterizedTest
    @ValueSource(strings = ["primary_level", "primary_exp", "primary_exp_to_next", "primary_max_level"])
    fun `when player has no progress on primary track - should return empty string`(params: String) {
        skills.progress.clear()

        request(params) shouldBe ""
    }

    @Test
    fun `when player has no primary class - should return empty string`() {
        rpg.playerClasses = emptyMap()

        request("primary_class") shouldBe ""
        request("primary_class_id") shouldBe ""
    }

    @ParameterizedTest
    @ValueSource(strings = ["class_rpg:race", "class_id_rpg:race", "class_race", "class_id_race"])
    fun `when slot is empty - should return empty string`(params: String) {
        request(params) shouldBe ""
    }

    @ParameterizedTest
    @ValueSource(strings = ["resource_rpg:stamina", "max_resource_rpg:stamina", "resource_minecraft:food"])
    fun `when player doesn't have known resource - should return empty string`(params: String) {
        request(params) shouldBe ""
    }

    @ParameterizedTest
    @ValueSource(strings = ["primary_resource", "primary_max_resource"])
    fun `when player has no primary resource - should return empty string`(params: String) {
        rpgResources.primaryResource = null

        request(params) shouldBe ""
    }

    @ParameterizedTest
    @ValueSource(strings = ["primary_resource", "primary_max_resource"])
    fun `when player has no state of primary resource - should return empty string`(params: String) {
        rpgResources.states.clear()

        request(params) shouldBe ""
    }

    @Test
    fun `when resource amount is above max - should return it as is`() {
        rpgResources.states["mana"] = ResourceState.of(25.0, 20.0)

        request("resource_rpg:mana") shouldBe "25"
        request("max_resource_rpg:mana") shouldBe "20"
    }

    @ParameterizedTest
    @CsvSource(
        "0.0,        0",
        "100.0,      100",
        "12.5,       12.5",
        "0.25,       0.25",
        "0.126,      0.13",
        "0.004,      0",
        "1234567.0,  1234567",
        "1.0E10,     10000000000",
    )
    fun `when format number - should use up to two decimals without grouping`(number: Double, expected: String) {
        skills.progress["mining"] = levelProgress(exp = number, expToNextLevel = number)
        rpgResources.states["mana"] = ResourceState.of(number, number)

        request("exp_skills:mining") shouldBe expected
        request("exp_to_next_skills:mining") shouldBe expected
        request("resource_rpg:mana") shouldBe expected
        request("max_resource_rpg:mana") shouldBe expected
    }

    private fun request(params: String): String? = expansion.onRequest(player, params)
}
