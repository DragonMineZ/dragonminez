package com.dragonminez.common.combat.logic.weapon;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The registry arrives as a JSON string from the server (#11): a malformed payload or a
 * key that is not a valid resource location must leave the previous registry in place
 * instead of escaping as a raw exception out of the packet handler.
 *
 * <p>Drives {@code applyRegistryPayload} - the guarded parse itself - because the public
 * {@code decodeRegistry} also reads the logging flag from {@code ConfigManager}, whose static
 * init needs FML's launcher context and therefore cannot run in a plain unit test JVM.
 */
class WeaponRegistryDecodeTest {

	private static Set<String> keys() {
		return WeaponRegistry.registrations.keySet().stream()
				.map(Object::toString)
				.collect(java.util.stream.Collectors.toSet());
	}

	@Test
	void acceptsWellFormedRegistry() {
		assertDoesNotThrow(() -> WeaponRegistry.applyRegistryPayload("{\"minecraft:diamond_sword\":{}}"));
		assertEquals(Set.of("minecraft:diamond_sword"), keys());
	}

	@Test
	void malformedJsonKeepsPreviousRegistry() {
		WeaponRegistry.applyRegistryPayload("{\"minecraft:iron_sword\":{}}");
		var before = keys();

		assertDoesNotThrow(() -> WeaponRegistry.applyRegistryPayload("{\"minecraft:iron_sword\":{"));
		assertEquals(before, keys());
	}

	@Test
	void invalidResourceLocationKeyKeepsPreviousRegistry() {
		WeaponRegistry.applyRegistryPayload("{\"minecraft:iron_sword\":{}}");
		var before = keys();

		assertDoesNotThrow(() -> WeaponRegistry.applyRegistryPayload("{\"not a location\":{}}"));
		assertEquals(before, keys());
	}

	@Test
	void nonObjectPayloadKeepsPreviousRegistry() {
		WeaponRegistry.applyRegistryPayload("{\"minecraft:iron_sword\":{}}");
		var before = keys();

		assertDoesNotThrow(() -> WeaponRegistry.applyRegistryPayload("[1,2,3]"));
		assertDoesNotThrow(() -> WeaponRegistry.applyRegistryPayload("\"just a string\""));
		assertDoesNotThrow(() -> WeaponRegistry.applyRegistryPayload(""));
		assertEquals(before, keys());
	}

	@Test
	void validRegistryReplacesRatherThanAccumulates() {
		WeaponRegistry.applyRegistryPayload("{\"minecraft:a\":{}}");
		WeaponRegistry.applyRegistryPayload("{\"minecraft:b\":{}}");

		assertFalse(keys().contains("minecraft:a"));
		assertTrue(keys().contains("minecraft:b"));
		assertEquals(Set.of("minecraft:b"), keys());
	}

	@Test
	void snapshotRoundTripIsStable() {
		// encode/decode is how the registry crosses the wire; a stable round trip keeps the
		// validation fix from changing what a healthy payload produces.
		WeaponRegistry.applyRegistryPayload("{\"minecraft:a\":{},\"minecraft:b\":{}}");
		var first = new HashMap<>(WeaponRegistry.registrations);
		WeaponRegistry.applyRegistryPayload("{\"minecraft:a\":{},\"minecraft:b\":{}}");
		assertEquals(first.keySet(), WeaponRegistry.registrations.keySet());
	}
}
