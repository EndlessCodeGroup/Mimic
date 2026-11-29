// Copyright (c) 2021 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic

/**
 * Utility to check Mimic API level.
 *
 * It is safe to use any version constant with any Mimic release because
 * it will be inlined during compilation.
 */
public object MimicApiLevel {

    /**
     * # Version 0.6
     * - Mimic API levels
     * - Payload in ItemsRegistry.getItem
     */
    public const val VERSION_0_6: Int = 1

    /**
     * # Version 0.6.2
     * - Vararg variants of ClassSystem methods
     */
    public const val VERSION_0_6_2: Int = 2

    /**
     * # Version 0.7
     * - New mechanism to register and get services via Mimic class
     */
    public const val VERSION_0_7: Int = 3

    /**
     * # Version 0.8
     * - Experimental API to get PlayerInventory content
     */
    public const val VERSION_0_8: Int = 4

    /**
     * # Version 0.9
     * - Experimental API: BlockRegistry
     */
    public const val VERSION_0_9: Int = 5

    /**
     * # Version 0.10
     * - Levels API, LevelSystem API is deprecated
     * - Classes API, ClassSystem API is deprecated
     * - Resources API
     */
    public const val VERSION_0_10: Int = 6

    /**
     * # Version 0.11
     * - Blocks API, experimental BlockRegistry API is removed
     * - Items API, ItemsRegistry API is deprecated
     */
    public const val VERSION_0_11: Int = 7

    /**
     * # Version 0.12
     * - Lenient ID lookup: lookup methods of Levels, Classes, Resources, Items and Blocks
     * - Classes.getClassInSlot
     */
    public const val VERSION_0_12: Int = 8

    /**
     * The latest version at the moment of Mimic **COMPILATION**.
     *
     * Usage of this constant will be inlined by the compiler, so use it only
     * to save the version which was used at your plugin **COMPILE TIME**.
     * Use [checkApiLevel] if you want to check that the current **RUNNING**
     * Mimic API level meets to the required API level.
     */
    public const val CURRENT: Int = VERSION_0_12

    /**
     * Returns `true` if the current **RUNNING** Mimic API level is equal
     * or higher than [requiredApiLevel], otherwise `false`.
     *
     * ```
     * // Specify here the version required for APIs you use.
     * if (!MimicApiLevel.checkApiLevel(MimicApiLevel.VERSION_0_6)) {
     *     println("At least Mimic 0.6 is required. Please download it from {link here}")
     * }
     * ```
     */
    @JvmStatic
    public fun checkApiLevel(requiredApiLevel: Int): Boolean = requiredApiLevel <= CURRENT
}
