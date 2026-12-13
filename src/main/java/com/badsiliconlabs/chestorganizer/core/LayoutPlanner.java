package com.badsiliconlabs.chestorganizer.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Decides which storage holds which categories. Pure logic, no Minecraft types, so it can be unit tested.
 *
 * <p>Works like shelving a library: categories are walked in path order ("blocks/stone" next to
 * "blocks/wood/logs", "materials/gems" next to "materials/ingots"), storages are walked in the
 * physical order the caller gives, and each category is packed into the next free slots.
 * Free slots (the "spare" capacity) are spent on starting a category at the top of a fresh storage
 * rather than splitting it, and on giving each top-level group its own storages.</p>
 *
 * <p>Locked storages only ever hold their locked category and are filled first.</p>
 */
public final class LayoutPlanner {

    private LayoutPlanner() {
    }

    /** A storage the planner may fill. {@code id} is opaque to the planner. */
    public record Storage(int id, int slots, String lockedCategory) {
        public Storage(int id, int slots) {
            this(id, slots, null);
        }
    }

    /**
     * @param destinations     category to the storage ids that receive it, in fill order
     * @param storageContents  storage id to the categories it holds, in shelf order
     * @param overflowStacks   categories that did not fit, with how many stacks are left over
     * @param totalStacks      stacks the plan had to place
     * @param totalSlots       slots available in all storages
     */
    public record Plan(Map<String, List<Integer>> destinations,
                       Map<Integer, List<String>> storageContents,
                       Map<String, Integer> overflowStacks,
                       int totalStacks,
                       int totalSlots) {

        public boolean fits() {
            return overflowStacks.isEmpty();
        }

        public Set<String> categoriesOf(int storageId) {
            return new LinkedHashSet<>(storageContents.getOrDefault(storageId, List.of()));
        }
    }

    public static String topLevel(String category) {
        int slash = category.indexOf('/');
        return slash < 0 ? category : category.substring(0, slash);
    }

    /**
     * @param storagesInOrder   storages in the physical order they should be filled
     * @param stacksPerCategory how many slots each category needs (stacks after merging)
     */
    public static Plan plan(List<Storage> storagesInOrder, Map<String, Integer> stacksPerCategory) {
        Map<String, Integer> remaining = new TreeMap<>();
        int totalStacks = 0;
        for (Map.Entry<String, Integer> e : stacksPerCategory.entrySet()) {
            if (e.getValue() != null && e.getValue() > 0) {
                remaining.put(e.getKey(), e.getValue());
                totalStacks += e.getValue();
            }
        }

        Map<String, List<Integer>> destinations = new HashMap<>();
        Map<Integer, List<String>> contents = new LinkedHashMap<>();
        int totalSlots = 0;

        // 1. Locked storages take their own category first.
        List<Storage> free = new ArrayList<>();
        for (Storage s : storagesInOrder) {
            totalSlots += Math.max(0, s.slots());
            if (s.lockedCategory() != null && !s.lockedCategory().isBlank()) {
                String cat = s.lockedCategory();
                destinations.computeIfAbsent(cat, k -> new ArrayList<>()).add(s.id());
                contents.computeIfAbsent(s.id(), k -> new ArrayList<>()).add(cat);
                Integer need = remaining.get(cat);
                if (need != null) {
                    int left = need - Math.max(0, s.slots());
                    if (left > 0)
                        remaining.put(cat, left);
                    else
                        remaining.remove(cat);
                }
            } else if (s.slots() > 0) {
                free.add(s);
            }
        }

        // 2. Shelve everything else.
        int freeSlots = free.stream().mapToInt(Storage::slots).sum();
        int need = remaining.values().stream().mapToInt(Integer::intValue).sum();
        int spare = Math.max(0, freeSlots - need);

        Map<String, Integer> overflow = new TreeMap<>();
        int index = 0;
        int used = 0;
        String previousTop = null;

        for (Map.Entry<String, Integer> e : remaining.entrySet()) {
            String category = e.getKey();
            int n = e.getValue();
            String top = topLevel(category);

            if (index < free.size() && used > 0) {
                int room = free.get(index).slots() - used;
                boolean wouldSplit = room < n;
                boolean newGroup = previousTop != null && !previousTop.equals(top);
                if ((wouldSplit || newGroup) && room <= spare) {
                    spare -= room;
                    index++;
                    used = 0;
                }
            }

            while (n > 0 && index < free.size()) {
                Storage s = free.get(index);
                int take = Math.min(n, s.slots() - used);
                destinations.computeIfAbsent(category, k -> new ArrayList<>()).add(s.id());
                List<String> list = contents.computeIfAbsent(s.id(), k -> new ArrayList<>());
                if (!list.contains(category))
                    list.add(category);
                used += take;
                n -= take;
                if (used >= s.slots()) {
                    index++;
                    used = 0;
                }
            }
            if (n > 0)
                overflow.put(category, n);
            previousTop = top;
        }

        Map<String, List<Integer>> frozenDest = new HashMap<>();
        destinations.forEach((k, v) -> frozenDest.put(k, Collections.unmodifiableList(v)));
        Map<Integer, List<String>> frozenContents = new LinkedHashMap<>();
        contents.forEach((k, v) -> frozenContents.put(k, Collections.unmodifiableList(v)));
        return new Plan(Collections.unmodifiableMap(frozenDest), Collections.unmodifiableMap(frozenContents),
                Collections.unmodifiableMap(overflow), totalStacks, totalSlots);
    }
}
