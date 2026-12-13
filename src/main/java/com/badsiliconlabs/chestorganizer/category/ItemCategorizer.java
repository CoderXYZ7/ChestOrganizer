package com.badsiliconlabs.chestorganizer.category;

import com.badsiliconlabs.chestorganizer.Config;
import com.badsiliconlabs.chestorganizer.core.MatchSpec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gives every item, vanilla or modded, a category path such as {@code materials/ingots}.
 *
 * <p>Order of checks, first hit wins:</p>
 * <ol>
 *   <li>the user's rules from {@code config/chestorganizer/categories.json}</li>
 *   <li>what the item <em>is</em> (armor, weapon, tool, food, potion, ...), which works for modded items
 *       because they extend the same vanilla classes or carry the same data components</li>
 *   <li>common item tags ({@code c:ingots}, {@code c:ores}, {@code minecraft:logs}, ...), which almost every
 *       mod fills in for its own items</li>
 *   <li>blocks: functional (has a block entity) or building</li>
 *   <li>the mod it comes from ({@code mods/<modid>}), then {@code misc}</li>
 * </ol>
 */
public final class ItemCategorizer {

    private record TagRule(TagKey<Item> tag, String category) {
    }

    private static final List<TagRule> TAG_RULES = new ArrayList<>();
    private static final Set<String> REDSTONE_ITEMS = Set.of(
            "minecraft:redstone", "minecraft:redstone_block", "minecraft:redstone_torch", "minecraft:repeater",
            "minecraft:comparator", "minecraft:piston", "minecraft:sticky_piston", "minecraft:observer",
            "minecraft:hopper", "minecraft:dispenser", "minecraft:dropper", "minecraft:crafter", "minecraft:lever",
            "minecraft:redstone_lamp", "minecraft:daylight_detector", "minecraft:target", "minecraft:tripwire_hook",
            "minecraft:note_block", "minecraft:tnt", "minecraft:sculk_sensor", "minecraft:calibrated_sculk_sensor",
            "minecraft:lightning_rod", "minecraft:slime_block", "minecraft:honey_block", "minecraft:trapped_chest");

    static {
        // Materials
        tag("c:ores", "materials/ores");
        tag("c:raw_materials", "materials/raw");
        tag("c:ingots", "materials/ingots");
        tag("c:nuggets", "materials/nuggets");
        tag("c:gems", "materials/gems");
        tag("c:dusts", "materials/dusts");
        tag("c:storage_blocks", "materials/storage_blocks");
        tag("c:rods", "materials/rods");
        tag("c:dyes", "materials/dyes");
        tag("minecraft:coals", "materials/fuel");
        // Mob drops
        tag("c:bones", "mob_drops");
        tag("c:feathers", "mob_drops");
        tag("c:leathers", "mob_drops");
        tag("c:strings", "mob_drops");
        tag("c:gunpowders", "mob_drops");
        tag("c:ender_pearls", "mob_drops");
        tag("c:slime_balls", "mob_drops");
        tag("c:eggs", "mob_drops");
        tag("c:nether_stars", "mob_drops");
        // Farming and nature
        tag("c:seeds", "farming/seeds");
        tag("c:crops", "farming/crops");
        tag("c:mushrooms", "farming/crops");
        tag("c:fertilizers", "farming/fertilizers");
        tag("minecraft:saplings", "nature/saplings");
        tag("minecraft:flowers", "nature/flowers");
        tag("minecraft:leaves", "nature/leaves");
        // Combat & brewing extras
        tag("minecraft:arrows", "combat/ammo");
        tag("c:potions", "brewing/potions");
        tag("c:music_discs", "misc/music_discs");
        tag("c:buckets", "equipment/buckets");
        tag("minecraft:boats", "transport");
        tag("c:shulker_boxes", "storage/shulker_boxes");
        tag("c:chests", "storage/containers");
        tag("c:barrels", "storage/containers");
        // Redstone
        tag("minecraft:rails", "redstone/rails");
        tag("minecraft:buttons", "redstone");
        tag("minecraft:pressure_plates", "redstone");
        // Building blocks
        tag("minecraft:logs", "blocks/wood/logs");
        tag("c:stripped_logs", "blocks/wood/logs");
        tag("c:stripped_woods", "blocks/wood/logs");
        tag("minecraft:planks", "blocks/wood/planks");
        tag("minecraft:wooden_slabs", "blocks/wood/shapes");
        tag("minecraft:wooden_stairs", "blocks/wood/shapes");
        tag("minecraft:wooden_fences", "blocks/wood/shapes");
        tag("minecraft:fence_gates", "blocks/doors_and_fences");
        tag("minecraft:doors", "blocks/doors_and_fences");
        tag("minecraft:trapdoors", "blocks/doors_and_fences");
        tag("c:fences", "blocks/doors_and_fences");
        tag("c:cobblestones", "blocks/stone");
        tag("c:stones", "blocks/stone");
        tag("c:netherracks", "blocks/nether");
        tag("c:end_stones", "blocks/end");
        tag("c:obsidians", "blocks/stone");
        tag("c:sandstone", "blocks/sand");
        tag("c:sands", "blocks/sand");
        tag("c:gravels", "blocks/earth");
        tag("minecraft:dirt", "blocks/earth");
        tag("c:glass_blocks", "blocks/glass");
        tag("c:glass_panes", "blocks/glass");
        tag("minecraft:terracotta", "blocks/colored/terracotta");
        tag("c:glazed_terracottas", "blocks/colored/terracotta");
        tag("c:concretes", "blocks/colored/concrete");
        tag("c:concrete_powders", "blocks/colored/concrete");
        tag("minecraft:wool", "blocks/colored/wool");
        tag("minecraft:wool_carpets", "decoration/carpets");
        tag("minecraft:slabs", "blocks/shapes");
        tag("minecraft:stairs", "blocks/shapes");
        tag("minecraft:walls", "blocks/shapes");
        tag("c:bricks", "blocks/bricks");
        // Decoration
        tag("minecraft:beds", "decoration/beds");
        tag("minecraft:banners", "decoration/banners");
        tag("minecraft:candles", "decoration/lighting");
        tag("minecraft:signs", "decoration/signs");
        tag("minecraft:hanging_signs", "decoration/signs");
        tag("c:bookshelves", "decoration");
        tag("c:player_workstations", "blocks/functional");
        // Catch-alls that should lose to anything more specific
        tag("c:foods", "food");
        tag("c:tools", "equipment/tools");
        tag("c:armors", "equipment/armor");
    }

    private static void tag(String id, String category) {
        TAG_RULES.add(new TagRule(TagKey.create(Registries.ITEM, ResourceLocation.parse(id)), category));
    }

    private static volatile List<CategoryRules.Rule> userRules = List.of();
    private static final Map<Item, String> CACHE = new ConcurrentHashMap<>();

    private ItemCategorizer() {
    }

    public static void setUserRules(List<CategoryRules.Rule> rules) {
        userRules = List.copyOf(rules);
        clearCache();
    }

    public static List<CategoryRules.Rule> userRules() {
        return userRules;
    }

    /** Must be called when tags change (datapack reload). */
    public static void clearCache() {
        CACHE.clear();
    }

    public static String categorize(ItemStack stack) {
        if (stack.isEmpty())
            return "misc";
        // Item-only classification is cached. Stack components that matter (food etc.) are part of the
        // item's default components for virtually every item, so the item is a good cache key.
        return CACHE.computeIfAbsent(stack.getItem(), item -> withModSplit(item, compute(stack)));
    }

    /** Explains which rule decided the category, for /sorter category. */
    public static String explain(ItemStack stack) {
        String id = id(stack.getItem());
        for (CategoryRules.Rule r : userRules)
            if (r.match().matches(id, t -> hasTag(stack, t)))
                return "your rule '" + r.match() + "'";
        String structural = structural(stack);
        if (structural != null)
            return "what the item is";
        for (TagRule r : TAG_RULES)
            if (stack.is(r.tag()))
                return "tag #" + r.tag().location();
        if (stack.getItem() instanceof BlockItem)
            return "it being a block";
        return "the mod it comes from";
    }

    private static String compute(ItemStack stack) {
        Item item = stack.getItem();
        String id = id(item);

        for (CategoryRules.Rule r : userRules)
            if (r.match().matches(id, t -> hasTag(stack, t)))
                return r.category();

        String structural = structural(stack);
        if (structural != null)
            return structural;

        if (REDSTONE_ITEMS.contains(id))
            return "redstone";

        for (TagRule r : TAG_RULES)
            if (stack.is(r.tag()))
                return r.category();

        if (item instanceof BlockItem blockItem) {
            Block block = blockItem.getBlock();
            if (block instanceof EntityBlock)
                return "blocks/functional";
            return "blocks/building";
        }

        String namespace = BuiltInRegistries.ITEM.getKey(item).getNamespace();
        if (!"minecraft".equals(namespace))
            return "mods/" + namespace;
        return "misc";
    }

    /** Classification by what the item is. Works for modded items that extend vanilla classes. */
    private static String structural(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock)
            return "storage/shulker_boxes";
        if (item instanceof SpawnEggItem)
            return "misc/spawn_eggs";
        if (item instanceof EnchantedBookItem)
            return "magic/enchanted_books";
        if (item instanceof PotionItem)
            return "brewing/potions";
        if (item instanceof ArrowItem)
            return "combat/ammo";
        if (item instanceof ArmorItem || item instanceof AnimalArmorItem || item instanceof ElytraItem)
            return "equipment/armor";
        if (item instanceof SwordItem || item instanceof BowItem || item instanceof CrossbowItem
                || item instanceof TridentItem || item instanceof MaceItem)
            return "equipment/weapons";
        if (item instanceof DiggerItem)
            return "equipment/tools";
        if (stack.has(DataComponents.FOOD))
            return "food";
        if (stack.has(DataComponents.JUKEBOX_PLAYABLE))
            return "misc/music_discs";
        if (item instanceof SmithingTemplateItem)
            return "materials/smithing_templates";
        if (item instanceof DyeItem)
            return "materials/dyes";
        if (stack.isDamageableItem())
            return "equipment/other";
        return null;
    }

    private static String withModSplit(Item item, String category) {
        if (!Config.SPLIT_MODDED.get() || category.startsWith("mods/"))
            return category;
        String namespace = BuiltInRegistries.ITEM.getKey(item).getNamespace();
        return "minecraft".equals(namespace) ? category : category + "/" + namespace;
    }

    private static boolean hasTag(ItemStack stack, String tagId) {
        ResourceLocation rl = ResourceLocation.tryParse(tagId);
        return rl != null && stack.is(TagKey.create(Registries.ITEM, rl));
    }

    public static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    /** Every category the built-in and user rules can produce, for command suggestions. */
    public static List<String> knownCategories() {
        java.util.TreeSet<String> set = new java.util.TreeSet<>();
        TAG_RULES.forEach(r -> set.add(r.category()));
        userRules.forEach(r -> set.add(r.category()));
        set.addAll(List.of("storage/shulker_boxes", "misc/spawn_eggs", "magic/enchanted_books", "brewing/potions",
                "combat/ammo", "equipment/armor", "equipment/weapons", "equipment/tools", "food", "misc/music_discs",
                "materials/smithing_templates", "materials/dyes", "equipment/other", "redstone", "blocks/functional",
                "blocks/building", "misc"));
        set.addAll(CACHE.values());
        return new ArrayList<>(set);
    }

    /** Order used when tidying the inside of a storage: category, then mod, then item id, then bigger stacks first. */
    public static final Comparator<ItemStack> STACK_ORDER = Comparator
            .comparing(ItemCategorizer::categorize)
            .thenComparing(s -> id(s.getItem()))
            .thenComparing(s -> s.getComponentsPatch().hashCode())
            .thenComparing(ItemStack::getCount, Comparator.reverseOrder());
}
