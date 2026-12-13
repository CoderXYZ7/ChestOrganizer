package com.badsiliconlabs.chestorganizer.core;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MatchSpecTest {

    private static final Set<String> TAGS = Set.of("c:ingots");

    private static boolean m(String spec, String id) {
        return MatchSpec.parse(spec).matches(id, TAGS::contains);
    }

    @Test
    void tag() {
        assertTrue(m("#c:ingots", "minecraft:iron_ingot"));
        assertFalse(m("#c:gems", "minecraft:iron_ingot"));
        assertEquals(MatchSpec.Kind.TAG, MatchSpec.parse("#logs").kind());
        assertEquals("minecraft:logs", MatchSpec.parse("#logs").value());
    }

    @Test
    void namespace() {
        assertTrue(m("@create", "create:brass_ingot"));
        assertFalse(m("@create", "createaddition:wire"));
    }

    @Test
    void exactDefaultsToMinecraft() {
        assertTrue(m("torch", "minecraft:torch"));
        assertTrue(m("minecraft:torch", "minecraft:torch"));
        assertFalse(m("minecraft:torch", "minecraft:soul_torch"));
    }

    @Test
    void glob() {
        assertTrue(m("minecraft:*_slab", "minecraft:oak_slab"));
        assertFalse(m("minecraft:*_slab", "minecraft:oak_stairs"));
        assertTrue(m("*:*_ore", "othermod:tin_ore"));
    }

    @Test
    void regex() {
        assertTrue(m("/.*:raw_.*/", "minecraft:raw_iron"));
        assertThrows(IllegalArgumentException.class, () -> MatchSpec.parse("/[/"));
    }

    @Test
    void emptyIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> MatchSpec.parse("  "));
    }

    @Test
    void categoryNormalize() {
        assertEquals("materials/ingots", Category.normalize(" Materials//Ingots/ "));
        assertEquals("my_stuff", Category.normalize("my stuff"));
        assertEquals("misc", Category.normalize("///"));
    }
}
