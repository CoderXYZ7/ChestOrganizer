package com.badsiliconlabs.chestorganizer.data;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Per-dimension settings the player makes with commands: dump storages, ignored storages and locked
 * categories. Positions are always the canonical position of a storage (see {@code StorageScanner.canonical}).
 */
public class OrganizerData extends SavedData {

    private static final String NAME = "chestorganizer";

    private final Set<BlockPos> dumps = new LinkedHashSet<>();
    private final Set<BlockPos> ignored = new LinkedHashSet<>();
    private final Map<BlockPos, String> locks = new HashMap<>();

    public static OrganizerData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(OrganizerData::new, OrganizerData::load), NAME);
    }

    public Set<BlockPos> dumps() {
        return Collections.unmodifiableSet(dumps);
    }

    public Set<BlockPos> ignored() {
        return Collections.unmodifiableSet(ignored);
    }

    public Map<BlockPos, String> locks() {
        return Collections.unmodifiableMap(new TreeMap<>(locks));
    }

    public boolean isDump(BlockPos pos) {
        return dumps.contains(pos);
    }

    public boolean isIgnored(BlockPos pos) {
        return ignored.contains(pos);
    }

    public String lockOf(BlockPos pos) {
        return locks.get(pos);
    }

    /** A storage has exactly one role: dump, ignored, locked or plain. Setting one clears the others. */
    public void setDump(BlockPos pos, boolean on) {
        if (on) {
            clearRoles(pos);
            dumps.add(pos.immutable());
        } else {
            dumps.remove(pos);
        }
        setDirty();
    }

    public void setIgnored(BlockPos pos, boolean on) {
        if (on) {
            clearRoles(pos);
            ignored.add(pos.immutable());
        } else {
            ignored.remove(pos);
        }
        setDirty();
    }

    public void setLock(BlockPos pos, String category) {
        clearRoles(pos);
        if (category != null)
            locks.put(pos.immutable(), category);
        setDirty();
    }

    public void clearDumps() {
        dumps.clear();
        setDirty();
    }

    private void clearRoles(BlockPos pos) {
        dumps.remove(pos);
        ignored.remove(pos);
        locks.remove(pos);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLongArray("dumps", dumps.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putLongArray("ignored", ignored.stream().mapToLong(BlockPos::asLong).toArray());
        ListTag lockList = new ListTag();
        locks.forEach((pos, cat) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("pos", pos.asLong());
            t.putString("category", cat);
            lockList.add(t);
        });
        tag.put("locks", lockList);
        return tag;
    }

    private static OrganizerData load(CompoundTag tag, HolderLookup.Provider registries) {
        OrganizerData data = new OrganizerData();
        for (long l : tag.getLongArray("dumps"))
            data.dumps.add(BlockPos.of(l));
        for (long l : tag.getLongArray("ignored"))
            data.ignored.add(BlockPos.of(l));
        ListTag lockList = tag.getList("locks", Tag.TAG_COMPOUND);
        for (int i = 0; i < lockList.size(); i++) {
            CompoundTag t = lockList.getCompound(i);
            data.locks.put(BlockPos.of(t.getLong("pos")), t.getString("category"));
        }
        return data;
    }
}
