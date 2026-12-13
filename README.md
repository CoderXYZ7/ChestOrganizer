# Chest Organizer

A NeoForge mod for **Minecraft 1.21.1** that sorts every storage around you (vanilla chests, barrels and shulker boxes, and modded storage) into tidy categories. With [Baritone](https://github.com/cabaletta/baritone) installed, it walks you from storage to storage and carries the items itself. Without Baritone, it sorts instantly.

Built for single-player (and servers you run yourself): the mod has to be installed where the world runs.

## What it does

- **Works with almost any storage.** Anything that exposes NeoForge's standard item-storage interface counts: chests, trapped chests, barrels, shulker boxes, and most modded chests, crates and backpacks-as-blocks. Machines like furnaces, hoppers and dispensers are skipped automatically.
- **Sorts any item, modded ones included.** Each item gets a category such as `materials/ingots`, `blocks/wood/logs` or `equipment/tools`. The category comes from what the item is (tool, armor, food, potion…) and from the common tags (`c:ingots`, `c:ores`, `minecraft:logs`…) that nearly every mod uses for its items. Anything left over goes to `mods/<modid>` or `misc`. You can add your own rules.
- **Shelves like a library.** Related categories end up in neighbouring storages (all `materials/*` together, all `blocks/*` together). Big categories span several storages, and small ones share a storage when space is tight. Inside each storage, stacks are merged and ordered.
- **Dump storages.** Mark one or more storages as dumps and throw anything into them. Every run empties them into the right places. While sorting, the mod also uses them as temporary space to swap things around.
- **Locks and ignores.** Pin a storage to a category (`/sorter lock food`), or tell the sorter to leave one alone.
- **Fetch.** `/sorter fetch minecraft:iron_ingot 32` brings items to you from your storages.

## Install

1. Install NeoForge for Minecraft 1.21.1.
2. Put `chestorganizer-<version>.jar` in your `mods` folder.
3. Optional, to walk instead of sorting instantly: also add Baritone for NeoForge 1.21.1, which is `baritone-standalone-neoforge-1.11.3.jar` from [Baritone's releases](https://github.com/cabaletta/baritone/releases/tag/v1.11.3).

## Commands

All commands work without cheats enabled.

| Command | What it does |
|---|---|
| `/sorter run [radius] [instant\|walk]` | Sort all storages within the radius (default 16). |
| `/sorter preview [radius]` | Show which storage would hold which categories, without moving anything. |
| `/sorter stop` | Stop a walking run. Items you carry stay in your inventory. |
| `/sorter status` | Show whether Baritone was detected and what is running. |
| `/sorter fetch <item> [count] [radius]` | Bring items from your storages. |
| `/sorter dump add\|remove [x y z]` | Mark the storage you look at (or at the coordinates) as a dump, or unmark it. |
| `/sorter dump list` / `/sorter dump clear` | List or remove all dumps. |
| `/sorter ignore add\|remove [x y z]` / `/sorter ignore list` | Make the sorter leave a storage alone, or use it again. |
| `/sorter lock <category>` / `/sorter unlock` / `/sorter locks` | Pin the storage you look at to one category. |
| `/sorter category` | Show which category the item in your hand goes to, and why. |
| `/sorter reload` | Re-read your category rules. |

### How walking works

When you run `/sorter run` with Baritone installed, the server works out the next storage worth visiting: the nearest one that has room for what you carry, or that holds things that belong elsewhere. Baritone then walks you there. Once you are within reach, the lid opens, the items you carry that belong there are put in, and the items that don't belong are picked up. Your 27 main inventory slots serve as the backpack: the hotbar is never touched, and neither are the items you already had.

- Movement setting `WALK` without Baritone: you walk yourself, following the directions above the hotbar.
- `/sorter run 16 instant` skips walking entirely.

## Your own category rules

Edit `config/chestorganizer/categories.json`, then run `/sorter reload`. Rules are checked in order, before the built-in ones, and the first match wins.

```json
{
  "rules": [
    { "match": "#c:ingots",         "category": "materials/metals" },
    { "match": "@create",           "category": "mods/create" },
    { "match": "minecraft:torch",   "category": "decoration/lighting" },
    { "match": "minecraft:*_slab",  "category": "blocks/slabs" },
    { "match": "/.*:raw_.*/",       "category": "materials/raw" }
  ]
}
```

| `match` | Meaning |
|---|---|
| `#namespace:tag` | Item is in this item tag. |
| `@modid` | Every item of that mod. |
| `namespace:item` | One item. Without a namespace, `minecraft:` is assumed. |
| `namespace:*_slab` | Item id with `*` wildcards. |
| `/regex/` | Item id matches the regular expression. |

Categories that share their first part (`decoration/…`) are placed next to each other.

## Settings

The settings live in `config/chestorganizer-common.toml`:

| Setting | Default | |
|---|---|---|
| `sorting.radius` | 16 | Default search radius. |
| `sorting.minSlots` | 9 | A block counts as storage if at least this many slots accept ordinary items. |
| `sorting.sortContents` | true | Merge and order stacks inside each storage. |
| `sorting.splitModdedItems` | false | Give each mod its own sub-category (`materials/ingots/create`). |
| `movement.movement` | AUTO | `AUTO` walks with Baritone if present, otherwise instant. `WALK` always walks. `INSTANT` never walks. |
| `movement.reach` | 4.5 | How close you must be before items move. |
| `movement.visitDelayTicks` | 8 | Pause at each storage. |
| `movement.targetTimeoutSeconds` | 45 | Skip a storage that can't be reached in this time. |

### Modded storage that isn't picked up, or a machine that is

Use a datapack to add the block to one of these tags:

- `chestorganizer:storage`: always counts as storage (useful for drawers with few slots).
- `chestorganizer:ignored`: never counts as storage.

## Building

Requires JDK 21.

```sh
./gradlew build              # jar in build/libs
./gradlew test               # unit tests (layout planner, rule matching)
./gradlew runGameTestServer  # in-game tests: real chests are built, sorted and checked
./gradlew runClient          # dev client
```

The Baritone API jar is downloaded automatically from Baritone's GitHub release the first time you build. It's used at compile time only.

## License

MIT, see [LICENSE](LICENSE).
