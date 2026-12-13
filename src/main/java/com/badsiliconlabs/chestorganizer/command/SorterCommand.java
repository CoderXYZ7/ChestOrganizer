package com.badsiliconlabs.chestorganizer.command;

import com.badsiliconlabs.chestorganizer.ChestOrganizer;
import com.badsiliconlabs.chestorganizer.Config;
import com.badsiliconlabs.chestorganizer.category.ItemCategorizer;
import com.badsiliconlabs.chestorganizer.core.Category;
import com.badsiliconlabs.chestorganizer.data.OrganizerData;
import com.badsiliconlabs.chestorganizer.job.JobManager;
import com.badsiliconlabs.chestorganizer.job.SortJob;
import com.badsiliconlabs.chestorganizer.network.Network;
import com.badsiliconlabs.chestorganizer.storage.StorageRef;
import com.badsiliconlabs.chestorganizer.storage.StorageScanner;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * <pre>
 * /sorter run [radius] [instant|walk]   sort everything around you
 * /sorter preview [radius]              show the plan without moving anything
 * /sorter stop | status
 * /sorter fetch &lt;item&gt; [count] [radius] bring items from your storages
 * /sorter dump add|remove [pos] | list | clear
 * /sorter ignore add|remove [pos] | list
 * /sorter lock &lt;category&gt; | unlock     (the storage you look at)
 * /sorter category                      where the item in your hand goes
 * /sorter reload                        re-read config/chestorganizer/categories.json
 * </pre>
 */
public final class SorterCommand {

    private static final SimpleCommandExceptionType NO_STORAGE = new SimpleCommandExceptionType(
            Component.literal("Look at a storage block (or give its coordinates)."));
    private static final SimpleCommandExceptionType NOT_STORAGE = new SimpleCommandExceptionType(
            Component.literal("That block is not a storage the sorter can use."));

    private SorterCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("sorter").requires(CommandSourceStack::isPlayer);

        root.then(Commands.literal("run")
                .executes(c -> run(c, Config.RADIUS.get(), null))
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 64))
                        .executes(c -> run(c, IntegerArgumentType.getInteger(c, "radius"), null))
                        .then(Commands.literal("instant").executes(c -> run(c, IntegerArgumentType.getInteger(c, "radius"), Config.Movement.INSTANT)))
                        .then(Commands.literal("walk").executes(c -> run(c, IntegerArgumentType.getInteger(c, "radius"), Config.Movement.WALK)))));

        root.then(Commands.literal("preview")
                .executes(c -> preview(c, Config.RADIUS.get()))
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 64))
                        .executes(c -> preview(c, IntegerArgumentType.getInteger(c, "radius")))));

        root.then(Commands.literal("stop").executes(SorterCommand::stop));
        root.then(Commands.literal("status").executes(SorterCommand::status));

        root.then(Commands.literal("fetch")
                .then(Commands.argument("item", ItemArgument.item(context))
                        .executes(c -> fetch(c, 64, Config.RADIUS.get()))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 64 * 36))
                                .executes(c -> fetch(c, IntegerArgumentType.getInteger(c, "count"), Config.RADIUS.get()))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 64))
                                        .executes(c -> fetch(c, IntegerArgumentType.getInteger(c, "count"), IntegerArgumentType.getInteger(c, "radius")))))));

        root.then(Commands.literal("dump")
                .then(Commands.literal("add").executes(c -> dump(c, true, null))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(c -> dump(c, true, BlockPosArgument.getLoadedBlockPos(c, "pos")))))
                .then(Commands.literal("remove").executes(c -> dump(c, false, null))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(c -> dump(c, false, BlockPosArgument.getLoadedBlockPos(c, "pos")))))
                .then(Commands.literal("list").executes(c -> list(c, "Dump storages", data(c).dumps())))
                .then(Commands.literal("clear").executes(SorterCommand::clearDumps)));

        root.then(Commands.literal("ignore")
                .then(Commands.literal("add").executes(c -> ignore(c, true, null))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(c -> ignore(c, true, BlockPosArgument.getLoadedBlockPos(c, "pos")))))
                .then(Commands.literal("remove").executes(c -> ignore(c, false, null))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(c -> ignore(c, false, BlockPosArgument.getLoadedBlockPos(c, "pos")))))
                .then(Commands.literal("list").executes(c -> list(c, "Ignored storages", data(c).ignored()))));

        root.then(Commands.literal("lock")
                .then(Commands.argument("category", StringArgumentType.greedyString())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(ItemCategorizer.knownCategories(), b))
                        .executes(SorterCommand::lock)));
        root.then(Commands.literal("unlock").executes(SorterCommand::unlock));
        root.then(Commands.literal("locks").executes(SorterCommand::listLocks));

        root.then(Commands.literal("category").executes(SorterCommand::category));
        root.then(Commands.literal("reload").executes(SorterCommand::reload));

        dispatcher.register(root);
    }

    // ------------------------------------------------------------------------------------------------

    private static int run(CommandContext<CommandSourceStack> c, int radius, Config.Movement override) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        List<StorageRef> refs = StorageScanner.scan(player.serverLevel(), player.blockPosition(), radius);
        if (refs.stream().noneMatch(r -> !r.dump())) {
            c.getSource().sendFailure(Component.literal("No storages found within " + radius + " blocks."));
            return 0;
        }
        SortJob.Mode mode = resolveMode(player, override);
        SortJob job = SortJob.sort(player, refs, mode, Network.NAVIGATOR);
        long dumps = refs.stream().filter(StorageRef::dump).count();
        c.getSource().sendSuccess(() -> Component.literal("Sorting " + refs.size() + " storages"
                + (dumps > 0 ? " (" + dumps + " dump)" : "") + ", " + describe(mode) + ".").withStyle(ChatFormatting.AQUA), false);
        JobManager.start(player, job);
        return 1;
    }

    private static SortJob.Mode resolveMode(ServerPlayer player, Config.Movement override) {
        Config.Movement m = override != null ? override : Config.MOVEMENT.get();
        boolean baritone = JobManager.clientHasBaritone(player);
        return switch (m) {
            case INSTANT -> SortJob.Mode.INSTANT;
            case WALK -> baritone ? SortJob.Mode.BARITONE : SortJob.Mode.MANUAL;
            case AUTO -> baritone ? SortJob.Mode.BARITONE : SortJob.Mode.INSTANT;
        };
    }

    private static String describe(SortJob.Mode mode) {
        return switch (mode) {
            case INSTANT -> "instantly";
            case BARITONE -> "walking with Baritone (/sorter stop to cancel)";
            case MANUAL -> "you walk, follow the directions above the hotbar (/sorter stop to cancel)";
        };
    }

    private static int preview(CommandContext<CommandSourceStack> c, int radius) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        List<StorageRef> refs = StorageScanner.scan(player.serverLevel(), player.blockPosition(), radius);
        SortJob.PlanResult result = SortJob.planFor(player.serverLevel(), refs);
        var plan = result.plan();
        long dumps = refs.stream().filter(StorageRef::dump).count();
        send(c, Component.literal("Plan for " + refs.size() + " storages (" + dumps + " dump): "
                + plan.totalStacks() + " stacks into " + plan.totalSlots() + " slots.").withStyle(ChatFormatting.AQUA));
        result.contents().forEach((pos, cats) -> send(c, posLink(pos).append(Component.literal(" " + String.join(", ", cats))
                .withStyle(ChatFormatting.WHITE))));
        if (!plan.fits())
            send(c, Component.literal("Does not fit: " + plan.overflowStacks()).withStyle(ChatFormatting.RED));
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        if (!JobManager.stop(c.getSource().getPlayerOrException()))
            c.getSource().sendFailure(Component.literal("Nothing is running."));
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        SortJob job = JobManager.get(player);
        boolean baritone = JobManager.clientHasBaritone(player);
        send(c, Component.literal("Baritone: " + (baritone ? "available" : "not detected") + ", movement setting: "
                + Config.MOVEMENT.get().name().toLowerCase(Locale.ROOT) + ".").withStyle(ChatFormatting.GRAY));
        if (job == null)
            send(c, Component.literal("Nothing is running."));
        else
            send(c, Component.literal(job.kind().name().toLowerCase(Locale.ROOT) + " running over " + job.storageCount()
                    + " storages, " + job.itemsMoved() + " items moved so far."));
        return 1;
    }

    private static int fetch(CommandContext<CommandSourceStack> c, int count, int radius) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        Item item = ItemArgument.getItem(c, "item").getItem();
        List<StorageRef> refs = StorageScanner.scan(player.serverLevel(), player.blockPosition(), radius);
        SortJob.Mode mode = resolveMode(player, null);
        SortJob job = SortJob.fetch(player, refs, mode, Network.NAVIGATOR, item, count);
        JobManager.start(player, job);
        return 1;
    }

    // ------------------------------------------------------------------------------------------------

    private static OrganizerData data(CommandContext<CommandSourceStack> c) {
        return OrganizerData.get(c.getSource().getLevel());
    }

    /** The storage at the given position, or the one the player is looking at. */
    private static BlockPos targetStorage(CommandContext<CommandSourceStack> c, BlockPos given, boolean mustBeStorage) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        ServerLevel level = player.serverLevel();
        BlockPos pos = given;
        if (pos == null) {
            HitResult hit = player.pick(player.blockInteractionRange() + 2, 0, false);
            if (!(hit instanceof BlockHitResult bhr) || hit.getType() != HitResult.Type.BLOCK)
                throw NO_STORAGE.create();
            pos = bhr.getBlockPos();
        }
        pos = StorageScanner.canonical(level, pos);
        if (mustBeStorage && StorageScanner.handler(level, pos) == null)
            throw NOT_STORAGE.create();
        return pos;
    }

    private static int dump(CommandContext<CommandSourceStack> c, boolean add, BlockPos given) throws CommandSyntaxException {
        BlockPos pos = targetStorage(c, given, add);
        OrganizerData data = data(c);
        if (!add && !data.isDump(pos)) {
            c.getSource().sendFailure(Component.literal("That storage is not a dump."));
            return 0;
        }
        data.setDump(pos, add);
        send(c, posLink(pos).append(Component.literal(add
                ? " is now a dump: throw anything in it, sorting empties it."
                : " is no longer a dump.").withStyle(ChatFormatting.WHITE)));
        return 1;
    }

    private static int clearDumps(CommandContext<CommandSourceStack> c) {
        int n = data(c).dumps().size();
        data(c).clearDumps();
        send(c, Component.literal("Removed " + n + " dump storages."));
        return n;
    }

    private static int ignore(CommandContext<CommandSourceStack> c, boolean add, BlockPos given) throws CommandSyntaxException {
        BlockPos pos = targetStorage(c, given, false);
        data(c).setIgnored(pos, add);
        send(c, posLink(pos).append(Component.literal(add ? " will be left alone by the sorter." : " is used by the sorter again.")
                .withStyle(ChatFormatting.WHITE)));
        return 1;
    }

    private static int lock(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        BlockPos pos = targetStorage(c, null, true);
        String category = Category.normalize(StringArgumentType.getString(c, "category"));
        data(c).setLock(pos, category);
        send(c, posLink(pos).append(Component.literal(" now only holds '" + category + "'.").withStyle(ChatFormatting.WHITE)));
        return 1;
    }

    private static int unlock(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        BlockPos pos = targetStorage(c, null, false);
        data(c).setLock(pos, null);
        send(c, posLink(pos).append(Component.literal(" is unlocked.").withStyle(ChatFormatting.WHITE)));
        return 1;
    }

    private static int listLocks(CommandContext<CommandSourceStack> c) {
        Map<BlockPos, String> locks = data(c).locks();
        if (locks.isEmpty())
            send(c, Component.literal("No locked storages."));
        locks.forEach((pos, cat) -> send(c, posLink(pos).append(Component.literal(" " + cat).withStyle(ChatFormatting.WHITE))));
        return locks.size();
    }

    private static int list(CommandContext<CommandSourceStack> c, String title, Set<BlockPos> positions) {
        send(c, Component.literal(title + ": " + (positions.isEmpty() ? "none" : positions.size())).withStyle(ChatFormatting.AQUA));
        positions.forEach(p -> send(c, posLink(p)));
        return positions.size();
    }

    private static int category(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            c.getSource().sendFailure(Component.literal("Hold an item first."));
            return 0;
        }
        send(c, Component.literal(stack.getHoverName().getString() + " (" + ItemCategorizer.id(stack.getItem()) + ") goes to '"
                + ItemCategorizer.categorize(stack) + "', decided by " + ItemCategorizer.explain(stack) + "."));
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> c) {
        List<String> problems = ChestOrganizer.reloadRules();
        send(c, Component.literal("Loaded " + ItemCategorizer.userRules().size() + " category rules.").withStyle(ChatFormatting.GREEN));
        problems.forEach(p -> send(c, Component.literal(p).withStyle(ChatFormatting.RED)));
        return 1;
    }

    // ------------------------------------------------------------------------------------------------

    private static void send(CommandContext<CommandSourceStack> c, Component message) {
        c.getSource().sendSuccess(() -> message, false);
    }

    private static MutableComponent posLink(BlockPos pos) {
        String coords = pos.getX() + " " + pos.getY() + " " + pos.getZ();
        return Component.literal("[" + coords + "]").withStyle(style -> style.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + coords))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to fill in a teleport command"))));
    }
}
