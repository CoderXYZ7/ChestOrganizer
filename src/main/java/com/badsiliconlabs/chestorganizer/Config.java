package com.badsiliconlabs.chestorganizer;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {

    public enum Movement {
        /** Walk with Baritone when the client has it, otherwise sort instantly. */
        AUTO,
        /** Always walk: with Baritone if present, otherwise you walk yourself and the mod shows the way. */
        WALK,
        /** Never walk: sort everything in an instant. */
        INSTANT
    }

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue RADIUS;
    public static final ModConfigSpec.EnumValue<Movement> MOVEMENT;
    public static final ModConfigSpec.DoubleValue REACH;
    public static final ModConfigSpec.IntValue VISIT_DELAY_TICKS;
    public static final ModConfigSpec.IntValue TARGET_TIMEOUT_SECONDS;
    public static final ModConfigSpec.IntValue MIN_SLOTS;
    public static final ModConfigSpec.BooleanValue SORT_CONTENTS;
    public static final ModConfigSpec.BooleanValue SPLIT_MODDED;
    public static final ModConfigSpec.IntValue MAX_VISITS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("sorting");
        RADIUS = b.comment("Default search radius (in blocks) around the player for /sorter run, preview and fetch.")
                .defineInRange("radius", 16, 1, 64);
        MIN_SLOTS = b.comment("A block only counts as storage if it accepts ordinary items in at least this many slots.",
                        "Furnaces, hoppers and most machines are skipped this way. Use the block tag",
                        "'chestorganizer:storage' to force a block in and 'chestorganizer:ignored' to force it out.")
                .defineInRange("minSlots", 9, 1, 1024);
        SORT_CONTENTS = b.comment("Also tidy the inside of each storage (merge stacks, order by category and name).",
                        "Only done for storages that are plain inventories; modded storages with special slots are left as they are.")
                .define("sortContents", true);
        SPLIT_MODDED = b.comment("Give items from each mod their own sub-category (e.g. materials/ingots/create).")
                .define("splitModdedItems", false);
        b.pop();

        b.push("movement");
        MOVEMENT = b.comment("AUTO: walk with Baritone when installed, otherwise instant.",
                        "WALK: always walk (with Baritone, or by yourself following the on-screen directions).",
                        "INSTANT: never walk.")
                .defineEnum("movement", Movement.AUTO);
        REACH = b.comment("How close (in blocks, from your eyes to the storage) you must be before items move.")
                .defineInRange("reach", 4.5, 1.0, 16.0);
        VISIT_DELAY_TICKS = b.comment("Pause at each storage, in ticks (20 ticks = 1 second).")
                .defineInRange("visitDelayTicks", 8, 0, 200);
        TARGET_TIMEOUT_SECONDS = b.comment("Give up on a storage that cannot be reached within this many seconds.")
                .defineInRange("targetTimeoutSeconds", 45, 5, 600);
        MAX_VISITS = b.comment("Safety limit on storage visits in one run.")
                .defineInRange("maxVisits", 5000, 10, 1_000_000);
        b.pop();

        SPEC = b.build();
    }

    private Config() {
    }
}
