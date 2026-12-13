package com.yourmod.chestorganizer;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.Tags;

public class ItemCategorizer {

    public static final String CAT_ORES = "ores";
    public static final String CAT_LOGS = "logs";
    public static final String CAT_PLANKS = "planks";
    public static final String CAT_FOOD = "food";
    public static final String CAT_TOOLS = "tools";
    public static final String CAT_BLOCKS = "blocks";
    public static final String CAT_MISC = "misc";
    public static final String CAT_COBBLESTONE = "cobblestone";
    public static final String CAT_STONE = "stone";
    public static final String CAT_DIRT = "dirt";

    public static String getSuperCategory(String category) {
        if (category.equals(CAT_LOGS) || category.equals(CAT_PLANKS))
            return CAT_BLOCKS; // Groups wood related stuff into "blocks" generally? Or maybe "wood"?
                               // User said: "Wood 23 stacks... both stone and wood are in the blocks category"
                               // So yes, Logs/Planks -> Blocks is acceptable for grand merging.

        if (category.equals(CAT_COBBLESTONE) || category.equals(CAT_STONE) || category.equals(CAT_DIRT))
            return CAT_BLOCKS;

        if (category.equals(CAT_ORES))
            return "materials"; // Ores + Ingots

        return "misc";
    }

    /**
     * Returns a simplified, broad category for better chest organization.
     * Instead of fine-grained categories like "tools:diamond:tool_pickaxe",
     * this returns just "tools", "food", "wood", etc.
     */
    public static String getSimpleCategory(ItemStack stack) {
        if (stack.isEmpty())
            return CAT_MISC;

        // Tools & Armor
        if (stack.is(Tags.Items.TOOLS) || stack.is(Tags.Items.ARMORS)
                || stack.getItem() instanceof net.minecraft.world.item.SwordItem
                || stack.getItem() instanceof net.minecraft.world.item.BowItem
                || stack.getItem() instanceof net.minecraft.world.item.CrossbowItem
                || stack.getItem() instanceof net.minecraft.world.item.ShieldItem
                || stack.getItem() instanceof net.minecraft.world.item.TridentItem
                || stack.getItem() instanceof net.minecraft.world.item.FishingRodItem
                || stack.getItem() instanceof net.minecraft.world.item.FlintAndSteelItem
                || stack.getItem() instanceof net.minecraft.world.item.ShearsItem) {
            return CAT_TOOLS;
        }

        // Food
        if (stack.getItem().isEdible()) {
            return CAT_FOOD;
        }

        // Wood (logs and planks)
        if (stack.is(ItemTags.LOGS) || stack.is(ItemTags.PLANKS)) {
            return "wood";
        }

        // Stone variants
        if (stack.is(Tags.Items.STONE) || stack.is(Tags.Items.COBBLESTONE)) {
            return "stone";
        }

        // Ores and raw materials
        if (stack.is(Tags.Items.ORES) || stack.is(Tags.Items.RAW_MATERIALS)
                || stack.is(Tags.Items.INGOTS) || stack.is(Tags.Items.NUGGETS)
                || stack.is(Tags.Items.GEMS) || stack.is(Tags.Items.DUSTS)) {
            return CAT_ORES;
        }

        // Crops and seeds
        if (stack.is(Tags.Items.CROPS) || stack.is(Tags.Items.SEEDS)) {
            return "farming";
        }

        // Redstone components
        if (stack.is(Tags.Items.DUSTS_REDSTONE) ||
                getRegistryName(stack).contains("redstone") ||
                getRegistryName(stack).contains("piston") ||
                getRegistryName(stack).contains("repeater") ||
                getRegistryName(stack).contains("comparator") ||
                getRegistryName(stack).contains("observer") ||
                getRegistryName(stack).contains("hopper") ||
                getRegistryName(stack).contains("dropper") ||
                getRegistryName(stack).contains("dispenser")) {
            return "redstone";
        }

        // Other blocks
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem) {
            return CAT_BLOCKS;
        }

        return CAT_MISC;
    }

    // --- Advanced Categorization ---

    public static String getCategory(ItemStack stack) {
        if (stack.isEmpty())
            return CAT_MISC;

        // 1. Tools & Armor (Material : Type)
        if (stack.is(Tags.Items.TOOLS) || stack.is(Tags.Items.ARMORS)
                || stack.getItem() instanceof net.minecraft.world.item.SwordItem
                || stack.getItem() instanceof net.minecraft.world.item.BowItem) {
            String material = getToolMaterial(stack);
            String type = getToolType(stack);
            return CAT_TOOLS + ":" + material + ":" + type;
        }

        // 2. Food (State : Name)
        if (stack.getItem().isEdible()) {
            boolean isCooked = isCooked(stack);
            return CAT_FOOD + ":" + (isCooked ? "cooked" : "raw") + ":" + getRegistryName(stack);
        }

        // 3. Wood (Type : Form)
        if (stack.is(ItemTags.LOGS) || stack.is(ItemTags.PLANKS)) {
            String woodType = getWoodType(stack);
            boolean isLog = stack.is(ItemTags.LOGS);
            return "wood:" + woodType + ":" + (isLog ? "log" : "plank");
        }

        // 4. Stone/Rocks
        if (stack.is(Tags.Items.STONE) || stack.is(Tags.Items.COBBLESTONE)) {
            String rockType = getRockType(stack);
            return "stone:" + rockType;
        }

        // Legacy/Fallback
        if (stack.is(Tags.Items.ORES) || stack.is(Tags.Items.RAW_MATERIALS))
            return CAT_ORES;
        if (stack.is(Tags.Items.CROPS))
            return CAT_FOOD + ":raw:crop";

        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem)
            return CAT_BLOCKS;

        return CAT_MISC + ":" + getRegistryName(stack);
    }

    // --- Helpers ---

    private static String getToolMaterial(ItemStack stack) {
        String name = getRegistryName(stack);
        if (name.contains("diamond"))
            return "diamond";
        if (name.contains("netherite"))
            return "netherite";
        if (name.contains("gold"))
            return "gold";
        if (name.contains("iron"))
            return "iron";
        if (name.contains("stone"))
            return "stone";
        if (name.contains("wood"))
            return "wood";
        return "misc";
    }

    private static String getToolType(ItemStack stack) {
        String name = getRegistryName(stack);
        if (name.contains("helmet"))
            return "armor_head";
        if (name.contains("chestplate"))
            return "armor_chest";
        if (name.contains("leggings"))
            return "armor_legs";
        if (name.contains("boots"))
            return "armor_feet";
        if (name.contains("sword"))
            return "weapon";
        if (name.contains("pickaxe"))
            return "tool_pickaxe";
        if (name.contains("axe"))
            return "tool_axe";
        if (name.contains("shovel"))
            return "tool_shovel";
        if (name.contains("hoe"))
            return "tool_hoe";
        return "tool_misc";
    }

    private static boolean isCooked(ItemStack stack) {
        String name = getRegistryName(stack);
        return name.contains("cooked") || name.contains("roasted") || name.contains("baked") || name.contains("steak");
    }

    private static String getWoodType(ItemStack stack) {
        String name = getRegistryName(stack);
        // "oak_log" -> "oak"
        if (name.contains("oak"))
            return "oak";
        if (name.contains("spruce"))
            return "spruce";
        if (name.contains("birch"))
            return "birch";
        if (name.contains("jungle"))
            return "jungle";
        if (name.contains("acacia"))
            return "acacia";
        if (name.contains("dark_oak"))
            return "dark_oak";
        if (name.contains("mangrove"))
            return "mangrove";
        if (name.contains("cherry"))
            return "cherry";
        if (name.contains("bamboo"))
            return "bamboo";
        if (name.contains("crimson"))
            return "crimson";
        if (name.contains("warped"))
            return "warped";
        return "misc";
    }

    private static String getRockType(ItemStack stack) {
        String name = getRegistryName(stack);
        if (name.contains("granite"))
            return "granite";
        if (name.contains("diorite"))
            return "diorite";
        if (name.contains("andesite"))
            return "andesite";
        if (name.contains("deepslate"))
            return "deepslate";
        if (name.contains("cobble"))
            return "cobble";
        return "stone";
    }

    private static String getRegistryName(ItemStack stack) {
        return net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem()).getPath();
    }
}
