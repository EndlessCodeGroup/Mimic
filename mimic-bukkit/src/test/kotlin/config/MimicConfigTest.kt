// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.config

import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldBeEmpty
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.io.TempDir
import ru.endlesscode.mimic.BukkitTestBase
import java.io.File
import kotlin.test.Test

private const val BROKEN_CONFIG = "level-provider: [custom\n"

internal class MimicConfigTest : BukkitTestBase() {

    @TempDir
    lateinit var directory: File

    private val file: File get() = File(directory, "config.yml")

    private fun loadConfig() = MimicConfig("Mimic", file)

    @Test
    fun `when load disabled block providers - should remove default providers`() {
        file.writeText("disabled-block-providers: [custom, minecraft]\n")

        loadConfig().disabledBlockProviders shouldBe setOf("custom")
    }

    @Test
    fun `when load legacy disabled block registries option - should move it to disabled block providers`() {
        file.writeText("disabled-block-registries: [custom, minecraft]\n")

        loadConfig().disabledBlockProviders shouldBe setOf("custom")
        file.readText() shouldNotContain "disabled-block-registries"
    }

    @Test
    fun `when load disabled item providers - should remove default providers`() {
        file.writeText("disabled-item-providers: [custom, minecraft]\n")

        loadConfig().disabledItemProviders shouldBe setOf("custom")
    }

    @Test
    fun `when load legacy disabled items registries option - should move it to disabled item providers`() {
        file.writeText("disabled-items-registries: [custom, minecraft]\n")

        loadConfig().disabledItemProviders shouldBe setOf("custom")
        file.readText() shouldNotContain "disabled-items-registries"
    }

    @Test
    fun `when load legacy level system option - should move it to level provider`() {
        file.writeText("level-system: custom\n")

        loadConfig().levelProvider shouldBe "custom"
        file.readText() shouldNotContain "level-system"
    }

    @Test
    fun `when load both level options - should keep level provider`() {
        file.writeText("level-system: legacy\nlevel-provider: custom\n")

        loadConfig().levelProvider shouldBe "custom"
        file.readText() shouldNotContain "level-system"
    }

    @Test
    fun `when load legacy class system option - should move it to class provider`() {
        file.writeText("class-system: custom\n")

        loadConfig().classProvider shouldBe "custom"
        file.readText() shouldNotContain "class-system"
    }

    @Test
    fun `when load a new config - should check for updates`() {
        loadConfig().updateCheck.shouldBeTrue()
    }

    @Test
    fun `when load disabled update check - should not check for updates`() {
        file.writeText("update-check: false\n")

        loadConfig().updateCheck.shouldBeFalse()
    }

    @Test
    fun `when reload - should apply changes made in the file`() {
        val config = loadConfig()
        config.classProvider = "removed"
        file.writeText("level-provider: custom\n")

        config.reload().shouldBeTrue()

        config.levelProvider shouldBe "custom"
        config.classProvider.shouldBeEmpty()
    }

    @Test
    fun `when reload a broken file - should keep the file and the values`() {
        val config = loadConfig()
        config.levelProvider = "custom"
        file.writeText(BROKEN_CONFIG)

        config.reload().shouldBeFalse()

        config.levelProvider shouldBe "custom"
        file.readText() shouldBe BROKEN_CONFIG
    }

    @Test
    fun `when load a broken file - should not overwrite it`() {
        file.writeText(BROKEN_CONFIG)

        loadConfig()

        file.readText() shouldBe BROKEN_CONFIG
    }

    @Test
    fun `when reset string property - should save empty value`() {
        val config = loadConfig()
        config.levelProvider = "custom"

        config.reset(MimicConfig.LEVEL_PROVIDER)

        config.levelProvider.shouldBeEmpty()
        loadConfig().levelProvider.shouldBeEmpty()
    }

    @Test
    fun `when reset set property - should save empty set`() {
        val config = loadConfig()
        config.disabledBlockProviders = setOf("custom")

        config.reset(MimicConfig.DISABLED_BLOCK_PROVIDERS)

        config.disabledBlockProviders.shouldBeEmpty()
        loadConfig().disabledBlockProviders.shouldBeEmpty()
    }
}
