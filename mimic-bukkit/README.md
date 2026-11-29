# mimic-bukkit

Bukkit plugin containing Mimic APIs implementations.

## Usage

### For Developers

If you are plugins developer, read [mimic-bukkit-api].
There you'll find a guide on how to use Mimic API and how to create your own implementation of Mimic APIs.

### For Server Owners

If some plugin requires Mimic, just put it into `plugins/` folder.
Mimic requires Paper 1.20.6+ and Java 21.

You can configure in `config.yml` what APIs implementations should be used, or use `/mimic config` command.
If you edit `config.yml` by hand, run `/mimic config reload` to apply the changes.
Changing an option with `/mimic config` before the reload overwrites your edits.

#### Permissions

`mimic.admin` - Permission to use mimic commands

#### Commands

| Command            | Description                          |
|--------------------|--------------------------------------|
| `/mimic`           | Show Mimic status                    |
| `/mimic config`    | Show and change Mimic config         |
| `/mimic levels`    | Manage player's levels               |
| `/mimic classes`   | Manage player's classes              |
| `/mimic resources` | Manage player's mana and similar     |
| `/mimic inventory` | Player's inventory info              |
| `/mimic items`     | Give, look up and compare items      |
| `/mimic blocks`    | Set, break, compare, look up blocks  |

Commands without arguments show info and list available subcommands: click a subcommand to use it, hover to see usage.

Commands accept IDs written [like in configs](../mimic-bukkit-api/README.md#ids-from-configs):
letter case doesn't matter, and the namespace may be omitted if only one plugin has this name.
Classes of plugins that can't list their classes need the full ID.

To check a value from a config, use `lookup`, which takes the value with spaces too, like `/mimic items lookup Diamond Sword`.
It is available as `levels lookup`, `resources lookup`, `classes lookup class`, `classes lookup slot`, `items lookup` and `blocks lookup`.

#### Placeholders

If [PlaceholderAPI] is installed, Mimic registers the `mimic` expansion.

| Placeholder                       | For the primary one            | Value                                                    |
|-----------------------------------|--------------------------------|----------------------------------------------------------|
| `%mimic_level_<track>%`           | `%mimic_primary_level%`        | Level on the track                                       |
| `%mimic_exp_<track>%`             | `%mimic_primary_exp%`          | Experience within the current level                      |
| `%mimic_exp_to_next_<track>%`     | `%mimic_primary_exp_to_next%`  | Experience required for the whole step to the next level |
| `%mimic_max_level_<track>%`       | `%mimic_primary_max_level%`    | Max level of the track                                   |
| `%mimic_class_<slot>%`            | `%mimic_primary_class%`        | Class in the slot, display name as plain text            |
| `%mimic_class_id_<slot>%`         | `%mimic_primary_class_id%`     | ID of the class in the slot                              |
| `%mimic_resource_<resource>%`     | `%mimic_primary_resource%`     | Current amount of the resource                           |
| `%mimic_max_resource_<resource>%` | `%mimic_primary_max_resource%` | Max amount of the resource                               |

`<track>` is a track ID, for example `%mimic_level_mcmmo:woodcutting%`.
`<slot>` is a slot ID, for example `%mimic_class_fabled:race%`.
`<resource>` is a resource ID, for example `%mimic_resource_mmocore:mana%`.
Letter case of the ID doesn't matter, and the namespace may be omitted if only one plugin has this name: `%mimic_level_woodcutting%`.
The `primary_` placeholders take no ID, they give the value of the player's primary track, class or resource.

- A placeholder left unreplaced is unknown or ambiguous: check its name and the track, slot or resource ID.
- An empty value means there is no value for the player: they are offline, their data isn't loaded,
  the track doesn't have this value, the slot is empty, they don't have the resource,
  or they have no primary track, class or resource.

## Supported Implementations

You can find code of all built-in implementations [here](src/main/kotlin/impl).

### [Level Providers][LevelProvider]

- **[Minecraft][minecraft-exp]** _(Default)_
- **[AuraSkills]** - every skill is a level track, the power level is the primary track
- **[mcMMO]** - every skill is a level track, the power level is the primary track
- **[Jobs Reborn]** - every job is a level track, the total level is the primary track
- **[ValhallaMMO]** - every skill is a level track, the Power skill is the primary track
- **[MMOCore]**
- **[Heroes]**
- **[Fabled]** - every class group is a level track

### [Class Providers][ClassProvider]

- **[MMOCore]**
- **[Heroes]**
- **[Fabled]** - every class group is a slot

### [Resource Providers][ResourceProvider]

- **Minecraft** _(Default)_ - health `minecraft:health`, food level `minecraft:food` and remaining air `minecraft:air`, no primary resource
- **[MMOCore]** - `mmocore:mana` (primary), `mmocore:stamina` and `mmocore:stellium`
- **[Heroes]** - `heroes:mana` (primary) and `heroes:stamina`
- **[AuraSkills]** - `auraskills:mana`
- **[Fabled]** - `fabled:mana`

### [Item Providers][ItemProvider]

Items of all providers are available via [Items], with the provider ID as a namespace of item IDs.
The namespace is required.
An item belongs to the provider with the highest priority that recognizes it, vanilla items belong to `minecraft`.

> The deprecated [ItemsRegistry][MimicItemsRegistry] API also accepts item ID without a namespace or with the `mimic` namespace
> and searches it over all providers. Plugins using this API accept MMOItems IDs without item type too, if only one type has the item.

| Plugin                             | ID format                      | Payload          | Notes                                                                |
|------------------------------------|--------------------------------|------------------|----------------------------------------------------------------------|
| [Minecraft][MinecraftItemProvider] | `minecraft:[id]`               | Item components¹ |                                                                      |
| [CraftEngine]                      | `craftengine:[namespace]/[id]` | -                | Depends on the player³                                               |
| [CustomItems]                      | `customitems:[id]`             | -                | Can't list its items                                                 |
| [EcoItems]                         | `ecoitems:[id]`                | -                |                                                                      |
| [ExecutableItems]                  | `executableitems:[id]`         | -                | Converted ID², depends on the player³                                |
| [ItemsAdder]                       | `itemsadder:[namespace]/[id]`  | -                | Converted ID², `itemsadder:[id]` for the `itemsadder` namespace      |
| [MMOItems]                         | `mmoitems:[type]/[id]`         | -                | Depends on the player³                                               |
| [MythicMobs]                       | `mythicmobs:[id]`              | -                | Converted ID², includes MythicCrucible items, depends on the player³ |
| [Nexo]                             | `nexo:[id]`                    | -                | Converted ID²                                                        |
| [Oraxen]                           | `oraxen:[id]`                  | -                | Converted ID²                                                        |

¹ [Item components][item-components] in the format of `/give` command, for example `[damage=10,unbreakable={}]`.\
² The plugin's ID is lowercased and characters not allowed in IDs are replaced with `_`: `Ruby Sword` -> `ruby_sword`.
If several IDs become the same, only one of the items is available.\
³ The item is created for a specific player and may differ from player to player.

### [Block Providers][BlockProvider]

Blocks of all providers are available via [Blocks], with the provider ID as a namespace of block IDs.
The namespace is required.
A block belongs to the provider with the highest priority that recognizes it, vanilla blocks belong to `minecraft`.

| Plugin                              | ID format                      | State        | Notes                                                           |
|-------------------------------------|--------------------------------|--------------|-----------------------------------------------------------------|
| [Minecraft][MinecraftBlockProvider] | `minecraft:[id]`               | Block state¹ |                                                                 |
| [CraftEngine]                       | `craftengine:[namespace]/[id]` | Block state¹ | ⁴                                                               |
| [ItemsAdder]                        | `itemsadder:[namespace]/[id]`  | -            | Item-based², `itemsadder:[id]` for the `itemsadder` namespace ⁴ |
| [Nexo]                              | `nexo:[id]`                    | -            | Item-based², note, string and chorus blocks³ ⁴                  |
| [Oraxen]                            | `oraxen:[id]`                  | -            | Item-based² ⁴                                                   |

¹ Block state properties, for example `[facing=north]`.\
² The block ID is the converted ID of the item placing the block, as for items.
Variants of a directional block and their items have the ID of their parent block. Furniture is not a block.\
³ Every level of a stackable block has the ID of the block.\
⁴ Content of a storage block is dropped on the ground when the block is broken.

[minecraft-exp]: https://minecraft.wiki/w/Experience
[item-components]: https://minecraft.wiki/w/Data_component_format
[customitems]: https://www.spigotmc.org/resources/63848/
[mmocore]: https://www.spigotmc.org/resources/70575/
[mmoitems]: https://www.spigotmc.org/resources/39267/
[heroes]: https://www.spigotmc.org/resources/24734/
[itemsadder]: https://www.spigotmc.org/resources/73355/
[craftengine]: https://modrinth.com/plugin/craftengine
[oraxen]: https://github.com/oraxen/oraxen
[nexo]: https://nexomc.com/
[mythicmobs]: https://modrinth.com/plugin/mythicmobs
[executableitems]: https://www.spigotmc.org/resources/77578/
[ecoitems]: https://github.com/Auxilor/EcoItems
[auraskills]: https://modrinth.com/plugin/auraskills
[mcmmo]: https://www.spigotmc.org/resources/64348/
[jobs reborn]: https://www.spigotmc.org/resources/4216/
[fabled]: https://www.spigotmc.org/resources/91913/
[valhallammo]: https://modrinth.com/plugin/valhallammo
[placeholderapi]: https://modrinth.com/plugin/placeholderapi

[mimic-bukkit-api]: ../mimic-bukkit-api

[LevelProvider]: ../mimic-bukkit-api/src/main/kotlin/level/LevelProvider.kt
[ClassProvider]: ../mimic-bukkit-api/src/main/kotlin/classes/ClassProvider.kt
[ResourceProvider]: ../mimic-bukkit-api/src/main/kotlin/resources/ResourceProvider.kt
[BlockProvider]: ../mimic-bukkit-api/src/main/kotlin/blocks/BlockProvider.kt
[Blocks]: ../mimic-bukkit-api/src/main/kotlin/blocks/Blocks.kt
[MinecraftBlockProvider]: src/main/kotlin/impl/vanilla/MinecraftBlockProvider.kt
[MimicItemsRegistry]: src/main/kotlin/impl/mimic/MimicItemsRegistry.kt
[ItemProvider]: ../mimic-bukkit-api/src/main/kotlin/items/ItemProvider.kt
[Items]: ../mimic-bukkit-api/src/main/kotlin/items/Items.kt
[MinecraftItemProvider]: src/main/kotlin/impl/vanilla/MinecraftItemProvider.kt
