package com.badsiliconlabs.chestorganizer.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LayoutPlannerTest {

    private static LayoutPlanner.Storage chest(int id) {
        return new LayoutPlanner.Storage(id, 27);
    }

    @Test
    void oneCategoryPerChestWhenThereIsRoom() {
        var plan = LayoutPlanner.plan(List.of(chest(0), chest(1), chest(2)),
                Map.of("food", 3, "materials/ingots", 5, "blocks/stone", 10));

        assertTrue(plan.fits());
        // Shelf order is alphabetical by path: blocks, food, materials.
        assertEquals(List.of(0), plan.destinations().get("blocks/stone"));
        assertEquals(List.of(1), plan.destinations().get("food"));
        assertEquals(List.of(2), plan.destinations().get("materials/ingots"));
    }

    @Test
    void bigCategorySpansSeveralChests() {
        var plan = LayoutPlanner.plan(List.of(chest(0), chest(1), chest(2)), Map.of("blocks/stone", 60));
        assertEquals(List.of(0, 1, 2), plan.destinations().get("blocks/stone"));
        assertTrue(plan.fits());
    }

    @Test
    void smallCategoriesShareWhenChestsAreScarce() {
        var plan = LayoutPlanner.plan(List.of(chest(0)),
                Map.of("materials/gems", 2, "materials/ingots", 2, "food", 2));
        assertTrue(plan.fits());
        assertEquals(3, plan.storageContents().get(0).size());
    }

    @Test
    void siblingsStayTogetherAndNewGroupStartsFreshChestWhenSpareAllows() {
        var plan = LayoutPlanner.plan(List.of(chest(0), chest(1), chest(2)),
                Map.of("materials/gems", 3, "materials/ingots", 3, "food", 3));
        // food goes first (alphabetical) in its own chest, both materials share the next one.
        assertEquals(List.of(0), plan.destinations().get("food"));
        assertEquals(List.of(1), plan.destinations().get("materials/gems"));
        assertEquals(List.of(1), plan.destinations().get("materials/ingots"));
    }

    @Test
    void overflowIsReported() {
        var plan = LayoutPlanner.plan(List.of(chest(0)), Map.of("blocks/stone", 30));
        assertFalse(plan.fits());
        assertEquals(3, plan.overflowStacks().get("blocks/stone"));
    }

    @Test
    void lockedChestOnlyHoldsItsCategoryAndFillsFirst() {
        var locked = new LayoutPlanner.Storage(5, 27, "food");
        var plan = LayoutPlanner.plan(List.of(chest(0), locked), Map.of("food", 30, "blocks/stone", 1));
        assertEquals(List.of("food"), plan.storageContents().get(5));
        assertEquals(5, plan.destinations().get("food").get(0));
        // the three stacks that do not fit into the locked chest spill into chest 0
        assertTrue(plan.destinations().get("food").contains(0));
        assertTrue(plan.fits());
    }

    @Test
    void lockedChestIsADestinationEvenWithNoItems() {
        var plan = LayoutPlanner.plan(List.of(new LayoutPlanner.Storage(1, 9, "redstone")), Map.of());
        assertEquals(List.of(1), plan.destinations().get("redstone"));
    }

    @Test
    void zeroAndEmptyInputsAreHarmless() {
        var plan = LayoutPlanner.plan(List.of(), Map.of("food", 0));
        assertTrue(plan.fits());
        assertTrue(plan.destinations().isEmpty());
    }

    @Test
    void topLevel() {
        assertEquals("materials", LayoutPlanner.topLevel("materials/ingots"));
        assertEquals("food", LayoutPlanner.topLevel("food"));
    }
}
