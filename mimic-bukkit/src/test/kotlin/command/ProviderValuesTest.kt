// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.command

import io.kotest.matchers.shouldBe
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.plugin.ServicePriority.Normal
import ru.endlesscode.mimic.BukkitTestBase
import ru.endlesscode.mimic.MimicService
import ru.endlesscode.mimic.ServiceRegistry
import ru.endlesscode.mimic.impl.mimic.NamespacedProviders
import ru.endlesscode.mimic.internal.text
import kotlin.test.Test

internal class ProviderValuesTest : BukkitTestBase() {

    private val registry = ServiceRegistry<MimicService>("Provider", plugin, defaultId = "minecraft")
    private val providers = NamespacedProviders(registry)

    private val longList = listOf("acrobatics", "alchemy", "archery", "axes", "crossbows", "excavation")
        .map { Key.key("mcmmo", it) }

    @Test
    fun `when list isn't shortened - should show all IDs`() {
        register("mcmmo")

        val message = providerValues(longList, isShortened = false)

        plainText(message) shouldBe "  mcmmo: acrobatics, alchemy, archery, axes, crossbows, excavation\n"
    }

    @Test
    fun `when list is shortened - should show IDs fitting the line and all of them on hover`() {
        register("mcmmo")

        val message = providerValues(longList, isShortened = true)

        plainText(message) shouldBe "  mcmmo: acrobatics, alchemy, archery, +3 more\n"
        val hiddenAmount = message.withDescendants().single { (it as? TextComponent)?.content() == "+3 more" }
        plainText(hiddenAmount.hoverEvent()?.value() as Component) shouldBe """
            mcmmo
            acrobatics, alchemy, archery, axes,
            crossbows, excavation
        """.trimIndent()
    }

    @Test
    fun `when provider has no IDs - should show why`() {
        register("empty")
        register("off", isEnabled = false)
        register("legacy", isBridge = true)

        val message = providerValues(emptyList(), isShortened = false)

        plainText(message) shouldBe "  empty: none\n  off: inactive\n  legacy: not listed (old API)\n"
    }

    private fun register(id: String, isEnabled: Boolean = true, isBridge: Boolean = false) {
        registry.register(TestService(id, isEnabled), plugin, Normal, isBridge)
    }

    private fun providerValues(ids: List<Key>, isShortened: Boolean): TextComponent =
        text { appendProviderValues(providers, ids, isShortened) }

    private fun plainText(component: Component): String = PlainTextComponentSerializer.plainText().serialize(component)

    private fun Component.withDescendants(): List<Component> =
        listOf(this) + children().flatMap { it.withDescendants() }

    private class TestService(override val id: String, override val isEnabled: Boolean) : MimicService
}
