// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.impl.auraskills

import dev.aurelium.auraskills.api.user.SkillsUser
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.entity.Player
import ru.endlesscode.mimic.resources.ResourceState
import ru.endlesscode.mimic.resources.SingleResourceProvider

/** AuraSkills mana as the primary resource `auraskills:mana`. */
internal class AuraSkillsResourceProvider(
    private val auraSkills: AuraSkillsWrapper = AuraSkillsWrapper(),
) : SingleResourceProvider() {

    override val id: String = ID
    override val isEnabled: Boolean get() = auraSkills.isEnabled

    override val manaName: Component
        get() {
            val messages = auraSkills.api.messageManager
            val name = messages.getMessage(MANA_NAME_PATH, messages.defaultLanguage)
            // AuraSkills returns the path of a missing message
            return if (name == MANA_NAME_PATH) super.manaName else LEGACY_SERIALIZER.deserialize(name)
        }

    override fun getState(player: Player): ResourceState? {
        val user = player.loadedUser() ?: return null
        return ResourceState.of(user.mana, user.maxMana)
    }

    override fun setAmount(player: Player, amount: Double): Boolean {
        val user = player.loadedUser() ?: return false
        // Not consumeMana: it sends the "not enough mana" message
        user.mana = amount
        return true
    }

    /** AuraSkills ignores writes to not loaded users. */
    private fun Player.loadedUser(): SkillsUser? = auraSkills.api.getUser(uniqueId).takeIf { it.isLoaded }

    companion object {
        const val ID = "auraskills"

        private const val MANA_NAME_PATH = "units.mana"

        // Messages are already colored by AuraSkills
        private val LEGACY_SERIALIZER = LegacyComponentSerializer.builder()
            .character(LegacyComponentSerializer.SECTION_CHAR)
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build()
    }
}
