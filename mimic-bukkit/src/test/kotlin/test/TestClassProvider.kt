// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.test

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import ru.endlesscode.mimic.classes.ClassProvider

/**
 * In-memory class provider with [slots], the first one is primary.
 * The [playerClasses] are IDs of the player's classes by slot IDs, their definitions are taken from [classes].
 * A class missing from [classes] is taken from [extraClasses], or is a class without parents.
 */
internal class TestClassProvider(
    override val id: String,
    slots: List<String> = emptyList(),
    var classes: List<ClassProvider.ClassDefinition> = emptyList(),
    var playerClasses: Map<String, String> = emptyMap(),
) : TestOperations(), ClassProvider {
    var primarySlot: String? = slots.firstOrNull()
    var extraClasses: Map<String, ClassProvider.ClassDefinition> = emptyMap()
    var allClassesReads = 0
    var playerClassesReads = 0

    override val allSlots: Collection<ClassProvider.Slot> = slots.map(::slot)
        get() = checked { field }

    override val allClasses: Collection<ClassProvider.ClassDefinition>
        get() = checked { allClassesReads++; classes }

    override fun getClasses(player: Player): Map<String, ClassProvider.ClassDefinition> = checked {
        playerClassesReads++
        playerClasses.mapValues { (_, classId) ->
            classes.find { it.id == classId } ?: extraClasses[classId] ?: classDefinition(classId)
        }
    }

    override fun getPrimarySlot(player: Player): ClassProvider.Slot? = checked { primarySlot?.let(::slot) }

    override fun setClass(player: Player, classId: String, slotId: String?): Boolean = write("$classId in $slotId")

    private fun slot(id: String) = ClassProvider.Slot(id, Component.text("Name of $id"))
}

/** Definition of the class with [id], named `Name of <id>`. */
internal fun classDefinition(id: String, vararg parents: String, levelTrack: String? = null) =
    ClassProvider.ClassDefinition(id, Component.text("Name of $id"), parents.toSet(), levelTrack)
