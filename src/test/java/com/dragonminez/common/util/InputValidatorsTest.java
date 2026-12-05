package com.dragonminez.common.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code ResourceIdentifiers} is the gate in front of every string that arrives over the
 * wire and is then used as a resource path or a file name component (#13, #14). Each
 * rejection case below is a shape that used to escape the intended directory or make a
 * {@code ResourceLocation} constructor throw mid-frame.
 */
class InputValidatorsTest {

	// --- isValidSkinKey -----------------------------------------------------

	@Test
	void acceptsVanillaShapedNames() {
		assertTrue(ResourceIdentifiers.isValidSkinKey("steve"));
		assertTrue(ResourceIdentifiers.isValidSkinKey("notch_64"));
		assertTrue(ResourceIdentifiers.isValidSkinKey("a"));
		assertTrue(ResourceIdentifiers.isValidSkinKey("0123456789abcdef"));
	}

	@Test
	void rejectsTraversalAndSeparators() {
		assertFalse(ResourceIdentifiers.isValidSkinKey("../secrets"));
		assertFalse(ResourceIdentifiers.isValidSkinKey("a/b"));
		assertFalse(ResourceIdentifiers.isValidSkinKey("a\\b"));
		assertFalse(ResourceIdentifiers.isValidSkinKey("C:evil"));
		assertFalse(ResourceIdentifiers.isValidSkinKey(".hidden"));
	}

	@Test
	void rejectsNullOrEmptyOrOversized() {
		assertFalse(ResourceIdentifiers.isValidSkinKey(null));
		assertFalse(ResourceIdentifiers.isValidSkinKey(""));
		assertFalse(ResourceIdentifiers.isValidSkinKey("a".repeat(17)));
	}

	@Test
	void rejectsUppercaseBecauseCacheKeysAreLowercasedFirst() {
		assertFalse(ResourceIdentifiers.isValidSkinKey("Steve"));
	}

	// --- isValidResourceSegment --------------------------------------------

	@Test
	void acceptsNestedResourcePaths() {
		assertTrue(ResourceIdentifiers.isValidResourceSegment("geo/entity/races/saiyan.geo.json"));
		assertTrue(ResourceIdentifiers.isValidResourceSegment("textures/icon.png"));
		assertTrue(ResourceIdentifiers.isValidResourceSegment("a"));
	}

	@Test
	void rejectsTraversalSegments() {
		assertFalse(ResourceIdentifiers.isValidResourceSegment("../../etc/passwd"));
		assertFalse(ResourceIdentifiers.isValidResourceSegment("a/../b"));
		assertFalse(ResourceIdentifiers.isValidResourceSegment(".."));
		assertFalse(ResourceIdentifiers.isValidResourceSegment("a/./b/.."));
	}

	@Test
	void rejectsNamespaceAndOsEscapes() {
		assertFalse(ResourceIdentifiers.isValidResourceSegment("a:b"));
		assertFalse(ResourceIdentifiers.isValidResourceSegment("a\\b"));
		assertFalse(ResourceIdentifiers.isValidResourceSegment("/absolute"));
		assertFalse(ResourceIdentifiers.isValidResourceSegment("trailing/"));
		assertFalse(ResourceIdentifiers.isValidResourceSegment("a//b"));
		assertFalse(ResourceIdentifiers.isValidResourceSegment("UPPER"));
	}

	@Test
	void rejectsNullOrOversized() {
		assertFalse(ResourceIdentifiers.isValidResourceSegment(null));
		assertFalse(ResourceIdentifiers.isValidResourceSegment(""));
		assertFalse(ResourceIdentifiers.isValidResourceSegment("a".repeat(65)));
	}

	// --- isValidResourceName (single component) -----------------------------

	@Test
	void acceptsAuraStyleNames() {
		assertTrue(ResourceIdentifiers.isValidResourceName("kakarot"));
		assertTrue(ResourceIdentifiers.isValidResourceName("ssj_blue"));
		assertTrue(ResourceIdentifiers.isValidResourceName("ultra-instinct"));
		assertTrue(ResourceIdentifiers.isValidResourceName("form.2"));
	}

	@Test
	void rejectsPathShapedAuraTypes() {
		assertFalse(ResourceIdentifiers.isValidResourceName("../../x"));
		assertFalse(ResourceIdentifiers.isValidResourceName("a/b"));
		assertFalse(ResourceIdentifiers.isValidResourceName("a:b"));
		assertFalse(ResourceIdentifiers.isValidResourceName("a\\b"));
		assertFalse(ResourceIdentifiers.isValidResourceName(".hidden"));
		assertFalse(ResourceIdentifiers.isValidResourceName("UPPER"));
		assertFalse(ResourceIdentifiers.isValidResourceName(null));
		assertFalse(ResourceIdentifiers.isValidResourceName(""));
	}
}
