// Copyright (c) 2018 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

@file:Suppress("DEPRECATION") // LevelSystem, ClassSystem and ItemsRegistry APIs are deprecated but still supported

package ru.endlesscode.mimic

import org.bukkit.Bukkit
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.ServicePriority.Lowest
import org.bukkit.plugin.ServicePriority.Normal
import org.bukkit.plugin.java.JavaPlugin
import ru.endlesscode.mimic.blocks.BlockProvider
import ru.endlesscode.mimic.bukkit.register
import ru.endlesscode.mimic.classes.BukkitClassSystem
import ru.endlesscode.mimic.classes.ClassProvider
import ru.endlesscode.mimic.command.registerCommand
import ru.endlesscode.mimic.config.MimicConfig
import ru.endlesscode.mimic.impl.auraskills.AuraSkillsLevelProvider
import ru.endlesscode.mimic.impl.auraskills.AuraSkillsResourceProvider
import ru.endlesscode.mimic.impl.craftengine.CraftEngineBlockProvider
import ru.endlesscode.mimic.impl.craftengine.CraftEngineItemProvider
import ru.endlesscode.mimic.impl.customitems.CustomItemsItemProvider
import ru.endlesscode.mimic.impl.customitems.CustomItemsRegistry
import ru.endlesscode.mimic.impl.ecoitems.EcoItemsItemProvider
import ru.endlesscode.mimic.impl.executableitems.ExecutableItemsItemProvider
import ru.endlesscode.mimic.impl.fabled.FabledClassProvider
import ru.endlesscode.mimic.impl.fabled.FabledLevelProvider
import ru.endlesscode.mimic.impl.fabled.FabledResourceProvider
import ru.endlesscode.mimic.impl.heroes.*
import ru.endlesscode.mimic.impl.itemsadder.ItemsAdderBlockProvider
import ru.endlesscode.mimic.impl.itemsadder.ItemsAdderItemProvider
import ru.endlesscode.mimic.impl.jobs.JobsLevelProvider
import ru.endlesscode.mimic.impl.mcmmo.McMmoLevelProvider
import ru.endlesscode.mimic.impl.mimic.PermissionsClassSystem
import ru.endlesscode.mimic.impl.mmocore.*
import ru.endlesscode.mimic.impl.mmoitems.MmoItemsItemProvider
import ru.endlesscode.mimic.impl.mmoitems.MmoItemsRegistry
import ru.endlesscode.mimic.impl.mythicmobs.MythicMobsItemProvider
import ru.endlesscode.mimic.impl.nexo.NexoBlockProvider
import ru.endlesscode.mimic.impl.nexo.NexoItemProvider
import ru.endlesscode.mimic.impl.oraxen.OraxenBlockProvider
import ru.endlesscode.mimic.impl.oraxen.OraxenItemProvider
import ru.endlesscode.mimic.impl.valhallammo.ValhallaMmoLevelProvider
import ru.endlesscode.mimic.impl.vanilla.*
import ru.endlesscode.mimic.internal.Log
import ru.endlesscode.mimic.internal.Release
import ru.endlesscode.mimic.internal.checkForUpdate
import ru.endlesscode.mimic.inventory.BukkitPlayerInventory
import ru.endlesscode.mimic.items.BukkitItemsRegistry
import ru.endlesscode.mimic.items.ItemProvider
import ru.endlesscode.mimic.level.BukkitLevelSystem
import ru.endlesscode.mimic.level.LevelProvider
import ru.endlesscode.mimic.resources.ResourceProvider
import ru.endlesscode.mimic.util.checkClassesLoaded
import java.util.concurrent.CompletableFuture

/** Main class of the plugin. */
@Suppress("UnstableApiUsage")
public class MimicPlugin : JavaPlugin() {

    private val isReleased = !pluginMeta.version.endsWith("-SNAPSHOT")

    private val config: MimicConfig by lazy { MimicConfig(this) }
    private val mimic: MimicImpl by lazy { MimicImpl(this, config) }

    private inline val servicesManager get() = server.servicesManager
    private inline val pluginManager get() = server.pluginManager

    override fun onLoad() {
        Log.init(logger, debug = !isReleased)

        servicesManager.register<Mimic>(mimic, this)
        hookDefaultServices()
    }

    override fun onEnable() {
        if (isReleased) initMetrics(mimic)
        registerCommand(mimic, config, checkForUpdate())
        pluginManager.registerEvents(mimic, this)

        val servicesRegistrationListener = ServicesRegistrationListener(servicesManager, mimic)
        pluginManager.registerEvents(servicesRegistrationListener, this)
        servicesRegistrationListener.forwardRegisteredServices()

        if (pluginManager.isPluginEnabled("PlaceholderAPI")) MimicPlaceholderExpansion(mimic, this).register()
    }

    private fun checkForUpdate(): CompletableFuture<Release?> {
        return if (isReleased && config.updateCheck) {
            checkForUpdate(pluginMeta.version, server.minecraftVersion)
        } else {
            CompletableFuture.completedFuture<Release?>(null)
        }
    }

    @OptIn(ExperimentalMimicApi::class)
    private fun hookDefaultServices() {
        namedHooks("Minecraft", priority = Lowest) {
            levels(::MinecraftLevelProvider)
            levelsDeprecated(MinecraftLevelSystem::Provider)
            classesDeprecated(PermissionsClassSystem::Provider)
            resources(::MinecraftResourceProvider)
            inventory(MinecraftPlayerInventory::Provider)
            items(::MinecraftItemProvider)
            itemsDeprecated(::MinecraftItemsRegistry)
            blocks(::MinecraftBlockProvider)
        }

        pluginHooks("MMOCore", "net.Indyuce.mmocore.MMOCore") {
            levels(::MmoCoreLevelProvider)
            levelsDeprecated(MmoCoreLevelSystem::Provider)
            classes(::MmoCoreClassProvider)
            classesDeprecated(MmoCoreClassSystem::Provider)
            resources(::MmoCoreResourceProvider)
        }

        pluginHooks("Heroes", "com.herocraftonline.heroes.Heroes") {
            levels(::HeroesLevelProvider)
            levelsDeprecated(HeroesLevelSystem::Provider)
            classes(::HeroesClassProvider)
            classesDeprecated(HeroesClassSystem::Provider)
            resources(::HeroesResourceProvider)
        }

        pluginHooks("CustomItems", "com.jojodmo.customitems.api.CustomItemsAPI") {
            items(::CustomItemsItemProvider)
            itemsDeprecated(::CustomItemsRegistry)
        }

        pluginHooks("MMOItems", "net.Indyuce.mmoitems.MMOItems") {
            items(::MmoItemsItemProvider)
            itemsDeprecated(::MmoItemsRegistry)
        }

        pluginHooks("CraftEngine", "net.momirealms.craftengine.bukkit.api.CraftEngineBlocks") {
            items(::CraftEngineItemProvider)
            blocks(::CraftEngineBlockProvider)
        }

        pluginHooks("Oraxen", "io.th0rgal.oraxen.api.OraxenBlocks") {
            items(::OraxenItemProvider)
            blocks(::OraxenBlockProvider)
        }

        pluginHooks("Nexo", "com.nexomc.nexo.api.NexoBlocks") {
            items(::NexoItemProvider)
            blocks(::NexoBlockProvider)
        }

        pluginHooks("MythicMobs", "io.lumine.mythic.bukkit.MythicBukkit") {
            items(::MythicMobsItemProvider)
        }

        pluginHooks("ExecutableItems", "com.ssomar.score.api.executableitems.ExecutableItemsAPI") {
            items(::ExecutableItemsItemProvider)
        }

        pluginHooks("EcoItems", "com.willfp.ecoitems.items.EcoItems") {
            items(::EcoItemsItemProvider)
        }

        pluginHooks("AuraSkills", "dev.aurelium.auraskills.api.AuraSkillsApi") {
            levels(::AuraSkillsLevelProvider)
            resources(::AuraSkillsResourceProvider)
        }

        pluginHooks("mcMMO", "com.gmail.nossr50.mcMMO") {
            levels(::McMmoLevelProvider)
        }

        pluginHooks("Jobs", "com.gamingmesh.jobs.Jobs") {
            levels(::JobsLevelProvider)
        }

        pluginHooks("Fabled", "studio.magemonkey.fabled.Fabled") {
            levels(::FabledLevelProvider)
            classes(::FabledClassProvider)
            resources(::FabledResourceProvider)
        }

        pluginHooks("ValhallaMMO", "me.athlaeos.valhallammo.ValhallaMMO") {
            levels(::ValhallaMmoLevelProvider)
        }

        pluginHooks("ItemsAdder", "dev.lone.itemsadder.api.CustomBlock") {
            items(::ItemsAdderItemProvider)
            blocks(::ItemsAdderBlockProvider)
        }
    }

    private fun pluginHooks(name: String, vararg requiredClasses: String, hooks: HooksContext.() -> Unit) {
        val pluginLoaded = Bukkit.getPluginManager().getPlugin(name) != null
        if (!pluginLoaded) return

        if (checkClassesLoaded(*requiredClasses)) {
            namedHooks(name, priority = Normal, hooks)
        } else {
            Log.w("$name is installed, but its API isn't found, so Mimic skips it. This version of $name may be unsupported.")
        }
    }

    private fun namedHooks(name: String, priority: ServicePriority, hooks: HooksContext.() -> Unit) {
        val context = HooksContext(this, mimic, priority)
        hooks(context)
        val hookedApis = context.hookedApis
        if (hookedApis.isNotEmpty()) Log.i("Hooked $name: ${hookedApis.joinToString()}")
    }
}

private class HooksContext(
    private val plugin: Plugin,
    private val mimic: Mimic,
    private val priority: ServicePriority,
) {

    /** Names of current APIs registered by these hooks. */
    val hookedApis = mutableListOf<String>()

    //<editor-fold defaultstate="collapsed" desc="Registration methods">
    fun levelsDeprecated(constructor: () -> BukkitLevelSystem.Provider) {
        mimic.registerLevelSystem(constructor.invoke(), MimicApiLevel.CURRENT, plugin, priority)
    }

    fun levels(constructor: () -> LevelProvider) = hookApi("levels") {
        mimic.registerLevelProvider(constructor.invoke(), MimicApiLevel.CURRENT, plugin, priority)
    }

    fun classesDeprecated(constructor: () -> BukkitClassSystem.Provider) {
        mimic.registerClassSystem(constructor.invoke(), MimicApiLevel.CURRENT, plugin, priority)
    }

    fun classes(constructor: () -> ClassProvider) = hookApi("classes") {
        mimic.registerClassProvider(constructor.invoke(), MimicApiLevel.CURRENT, plugin, priority)
    }

    fun resources(constructor: () -> ResourceProvider) = hookApi("resources") {
        mimic.registerResourceProvider(constructor.invoke(), MimicApiLevel.CURRENT, plugin, priority)
    }

    @ExperimentalMimicApi
    fun inventory(constructor: () -> BukkitPlayerInventory.Provider) = hookApi("inventory") {
        mimic.registerPlayerInventoryProvider(constructor.invoke(), MimicApiLevel.CURRENT, plugin, priority)
    }

    fun items(constructor: () -> ItemProvider) = hookApi("items") {
        mimic.registerItemProvider(constructor.invoke(), MimicApiLevel.CURRENT, plugin, priority)
    }

    fun itemsDeprecated(constructor: () -> BukkitItemsRegistry) {
        mimic.registerItemsRegistry(constructor.invoke(), MimicApiLevel.CURRENT, plugin, priority)
    }

    fun blocks(constructor: () -> BlockProvider) = hookApi("blocks") {
        mimic.registerBlockProvider(constructor.invoke(), MimicApiLevel.CURRENT, plugin, priority)
    }
    //</editor-fold>

    private inline fun hookApi(api: String, register: () -> MimicService?) {
        if (register() != null) hookedApis += api
    }
}
