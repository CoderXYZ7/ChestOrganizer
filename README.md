# **Dev Doc: Forge Chest Organizer Mod (Minecraft 1.20.1)**

## **Overview**

This mod automates the reorganization of chests in a given radius. It scans all chests, builds a global inventory map, categorizes items using a tagging system, and redistributes items into dedicated chests based on category (e.g., ores, wood, food). It keeps an index of which items are stored where for easy lookup.

Baritone is used as a **movement and block placement/breaking dependency**, but inventory reading and reorganization are handled entirely by the mod.

---

## **Core Features**

1. **Chest Detection**

   * Scan a configurable radius around the player.
   * Detect block entities that implement `IInventory` (`ChestBlockEntity`, `ShulkerBoxBlockEntity`).
   * Maintain a list of detected chests with positions.

2. **Inventory Mapping**

   * Read all `ItemStack`s from each chest.
   * Build a master map of `{Item → TotalCount, ChestPositionList}`.

3. **Item Categorization**

   * Use a **Tag System** (`Forge Tags`) to classify items into categories:

     * `minecraft:ores`
     * `minecraft:logs`
     * `minecraft:planks`
     * `minecraft:food`
     * `minecraft:tools`
     * `minecraft:blocks`
   * Items not matching tags go into a `misc` category.

4. **Chest Assignment**

   * Assign each category to a chest:

     * Prefer empty chests first.
     * If multiple chests per category are needed, split evenly.

5. **Automated Reorganization**

   * Take items from chests, moving them to the assigned category chest.
   * Use Baritone to navigate to chests if they are out of reach.
   * Handle stacking correctly (`ItemStack.getMaxStackSize()`).

6. **Indexing**

   * Maintain a JSON index file (`chest_index.json`) mapping:

     ```json
     {
       "category_ores": { "position": [x,y,z], "items": [ { "item": "minecraft:diamond", "count": 32 } ] },
       "category_wood": { ... }
     }
     ```
   * Update dynamically whenever items are moved.

7. **Baritone Integration**

   * Dependency: `baritone-api-1.20.1` (or latest compatible).
   * Use Baritone to navigate to distant chests and mine/place items.
   * Optional: pause/resume Baritone when reorganizing to prevent conflicts.

---

## **Technical Requirements**

* **Minecraft:** 1.20.1
* **Forge:** 47.1.x (latest 1.20.1 recommended)
* **Java:** 17+
* **Dependencies:**

  * Baritone API (for movement/navigation)
  * Forge Tags for item categorization
  * Gson (or built-in JSON) for index serialization

---

## **Proposed Module Structure**

```
/src/main/java/com/yourmod/chestorganizer
│
├─ ChestScanner.java       # Scans radius for chests
├─ InventoryMapper.java    # Builds global inventory map
├─ ItemCategorizer.java    # Uses tags to categorize items
├─ ChestAssigner.java      # Assigns chests per category
├─ Reorganizer.java        # Moves items between chests
├─ IndexManager.java       # Handles JSON index file
├─ BaritoneController.java # Controls Baritone for movement
├─ ChestOrganizerMod.java  # Main mod entry point
```

---

## **Workflow Example**

1. Player triggers `/organizeChests radius:20`
2. `ChestScanner` finds all chests in 20-block radius
3. `InventoryMapper` reads items from each chest
4. `ItemCategorizer` classifies items using tags
5. `ChestAssigner` chooses chests for each category
6. `Reorganizer` moves items, calling `BaritoneController` if needed
7. `IndexManager` saves the chest-to-category map to `chest_index.json`

---

## **Considerations**

* **Concurrency:** Ensure chest scanning and reorganization run on separate threads to avoid blocking the main client thread.
* **Stack Limits:** Respect `ItemStack.getMaxStackSize()` during transfers.
* **Baritone Safety:** Pause Baritone during chest access to avoid pathing conflicts.
* **Partial Chests:** Handle cases where category chests do not have enough space by splitting items across multiple chests.
* **Extensibility:** Support new categories via JSON tag configuration for modded items.

---