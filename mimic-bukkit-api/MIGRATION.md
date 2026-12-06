# Migration guide

Here you can find migration guides for updating from older versions of Mimic to the latest version.

## Upgrading from v0.10

### `ItemsRegistry` → `Items`

`ItemsRegistry` used to work with string-based keys, but [Items] brings stricter item IDs, and separates user-facing API from the API that should be implemented by item providers.
If your plugin provides items, implement [ItemProvider] instead, see [How to implement API in my plugin?][implement]

| ItemsRegistry                        | Items                                               |
|--------------------------------------|-----------------------------------------------------|
| `getItem(id, payload, amount)`       | `createItem(id, amount, player, payload)`           |
| `getItemId(item)`                    | `getItemId(item)`                                   |
| `isSameItem(item, id)`               | `isItem(item, id)`                                  |
| `isItemExists(id)`                   | `hasItem(id)`                                       |
| `getKnownIds()`                      | `getAllItems()`                                     |

- IDs are `Key`s with a required namespace. To keep accepting IDs without a namespace in your configs,
  use `lookupItem` (API level 0.12+). If several plugins have the item, the result is ambiguous.
- MMOItems IDs include the item type: `mmoitems:sword/excalibur` instead of `mmoitems:excalibur`.
- The payload is a `String`.

#### Compatibility

`ItemsRegistry` API is deprecated but keeps working: a registered items registry is available via [Items],
unless an [ItemProvider] with the same ID is registered, and `Mimic.getItemsRegistry()` shows items of all item providers.
IDs of the `ia` registry of ItemsAdder aren't found anymore: use `itemsadder:ruby_sword` instead of `ia:itemsadder:ruby_sword`.

`Mimic.getAllItemsRegistries()` doesn't see plugins that implement only [ItemProvider].

[`Mimic.getItemsRegistry()`][MimicItemsRegistry] still searches an item ID without a namespace,
or with the `mimic` namespace, over all plugins. It also accepts the following IDs, but logs a warning:

- With uppercase letters: `minecraft:DIAMOND_SWORD`.
- With more than one `:`: `myplugin:weapons:sword` is read as `myplugin:weapons/sword`.
- MMOItems IDs without item type, if only one type has the item: `mmoitems:excalibur`.

A payload which isn't a `String` works only with items of plugins that provide them via `ItemsRegistry` alone.
For other items, `getItem` logs a warning and returns `null`.

## Upgrading from v0.9 and older

### `LevelSystem` → `Levels`

`LevelSystem` allowed only one level track per provider, so it is deprecated in favor of the more flexible [Levels] API.
If your plugin provides levels, implement [LevelProvider] instead, see [How to implement API in my plugin?][implement]

| LevelSystem                          | Levels                                                               |
|--------------------------------------|----------------------------------------------------------------------|
| `Mimic.getLevelSystem(player)`       | no direct replacement. Pass the player to each method                |
| `Mimic.getAllLevelSystemProviders()` | no direct replacement. Use `getAllTracks()` to list all level tracks |
| `Mimic.getLevelSystemProvider()`     | `Mimic.getLevels()`                                                  |
| `getLevel()`                         | `getProgress(player, trackId).getLevel()`                            |
| `setLevel(level)`                    | `setLevel(player, trackId, level)`                                   |
| `giveLevels(amount)`                 | `setLevel(player, trackId, currentLevel + amount)`                   |
| `takeLevels(amount)`                 | `setLevel(player, trackId, currentLevel - amount)`                   |
| `didReachLevel(level)`               | `hasLevel(player, trackId, level)`                                   |
| `getExp()`                           | `progress.getExp()`                                                  |
| `hasExp(amount)`                     | `progress.getExp() >= amount`                                        |
| `giveExp(amount)`                    | `giveExp(player, trackId, amount)`                                   |
| `takeExp(amount)`                    | `takeExp(player, trackId, amount)`                                   |
| `getTotalExpToNextLevel()`           | `progress.getExpToNextLevel()`                                       |
| `getExpToNextLevel()`                | `progress.getExpToNextLevel() - progress.getExp()`                   |
| `getFractionalExp()`                 | `progress.getExp() / progress.getExpToNextLevel()`                   |

`progress` is the result of `getProgress(player, trackId)`.

- A player may have many tracks. For "the player's level", take `trackId` from `getPrimaryTrack(player).key()`.
  There may be no primary track.
- `getExpToNextLevel()` changed its meaning: it is the whole step to the next level now, not the remaining part.
- `progress.hasExp()` tells whether the track has experience at all.
  Check it and `progress.hasExpToNextLevel()` before using experience values. The step may also be `0.0`.
- `setLevel` sets the level with 0 experience within it, and keeps it within the track's min and max level.
  So changing levels with it resets the experience within the level.
- `setExp`, `getTotalExp`, `setTotalExp`, `hasExpTotal`, `setFractionalExp` and `getConverter` have no equivalents.
- `giveExp` and `takeExp` throw `IllegalArgumentException` on a negative or not finite amount.
- When something isn't possible right now, `getProgress` returns `null`, and changes return `false`.
- Change levels and experience only on the thread owning the player.

#### Compatibility

A registered level system is available via [Levels] as the single track `<id>:level`, unless a [LevelProvider] with the same ID is registered.
It doesn't work the other way. `Mimic.getLevelSystem*` methods don't see plugins that implement only [LevelProvider].

### `ClassSystem` → `Classes`

`ClassSystem` knows only a flat list of class names, so it is deprecated in favor of the [Classes] API with class slots, subclasses and class levels.
If your plugin provides classes, implement [ClassProvider] instead, see [How to implement API in my plugin?][implement]

| ClassSystem                          | Classes                                                                                                    |
|--------------------------------------|------------------------------------------------------------------------------------------------------------|
| `Mimic.getClassSystem(player)`       | no direct replacement. Pass the player to each method                                                      |
| `Mimic.getAllClassSystemProviders()` | no direct replacement. Use `getAllSlots()` and `getAllClasses()` to list all class slots and known classes |
| `Mimic.getClassSystemProvider()`     | `Mimic.getClasses()`                                                                                       |
| `getPrimaryClass()`                  | `getPrimaryClass(player)`                                                                                  |
| `getClasses()`                       | `getClasses(player)`                                                                                       |
| `hasAnyClass()`                      | `!getClasses(player).isEmpty()`                                                                            |
| `hasClass(name)`                     | `hasClass(player, classId)`                                                                                |
| `hasAnyOfClasses(names)`             | `hasClass(player, classId)` for any of the IDs                                                             |
| `hasAllClasses(names)`               | `hasClass(player, classId)` for each of the IDs                                                            |

- Classes are identified by `Key`s with a required namespace instead of names: `fabled:warrior`.
  To read them from your configs, use `lookupClass` (API level 0.12+).
- `getPrimaryClass` returns a `CharacterClass` instead of a name: `key()` is its ID, `name()` is its display name.
- `getClasses` returns a map, where key is a slot ID. A player may have classes from several plugins.
- `hasClass` counts subclasses too.

#### Compatibility

A registered class system is available via [Classes] as the single slot `<id>:class` holding the primary class, unless a [ClassProvider] with the same ID is registered:

- Class names are converted to IDs: `Arcane Mage` becomes `arcane_mage`.
- A class system can't list its classes, so they are missing from `getAllClasses()`, and `lookupClass` doesn't find them.
  Don't reject such class IDs in your config validation.
- It has no subclasses, class levels and class changes, and only the primary class is available.
- The built-in `permissions` class system is available only via the deprecated API,
  because it can't list its classes and a player may have several of them.
  So without a class plugin there are no slots and classes, and `getPrimaryClass()` returns `null`.

It doesn't work the other way. `Mimic.getClassSystem*` methods don't see plugins that implement only [ClassProvider].

[Levels]: https://endlesscodegroup.github.io/Mimic/mimic-bukkit-api/ru.endlesscode.mimic.level/-levels/index.html
[LevelProvider]: https://endlesscodegroup.github.io/Mimic/mimic-bukkit-api/ru.endlesscode.mimic.level/-level-provider/index.html
[Classes]: https://endlesscodegroup.github.io/Mimic/mimic-bukkit-api/ru.endlesscode.mimic.classes/-classes/index.html
[ClassProvider]: https://endlesscodegroup.github.io/Mimic/mimic-bukkit-api/ru.endlesscode.mimic.classes/-class-provider/index.html
[Items]: https://endlesscodegroup.github.io/Mimic/mimic-bukkit-api/ru.endlesscode.mimic.items/-items/index.html
[ItemProvider]: https://endlesscodegroup.github.io/Mimic/mimic-bukkit-api/ru.endlesscode.mimic.items/-item-provider/index.html
[MimicItemsRegistry]: ../mimic-bukkit/src/main/kotlin/impl/mimic/MimicItemsRegistry.kt
[implement]: README.md#how-to-implement-api-in-my-plugin
