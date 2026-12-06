package com.dragonminez.common.init.entities.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The faction key suffix used by {@link SquadCoordinator#factionKey}, extracted while fixing
 * issue HexaHexes/dragonminez#101 (the loop-invariant hoist in {@code allies()}). The
 * stripping rule is what makes numbered variants of an entity share a faction, so its edge
 * cases are worth pinning: get it wrong and mobs silently stop treating each other as
 * allies, which reads as an AI bug rather than a perf fix.
 */
class SquadCoordinatorFactionKeyTest {

	@Test
	void aPathWithNoDigitsIsUnchanged() {
		assertEquals("zombie", SquadCoordinator.baseTypeKey("zombie"));
		assertEquals("elder_guardian", SquadCoordinator.baseTypeKey("elder_guardian"));
		assertEquals("unknown", SquadCoordinator.baseTypeKey("unknown"));
	}

	@Test
	void trailingDigitsAreStripped() {
		assertEquals("zombie", SquadCoordinator.baseTypeKey("zombie2"));
		assertEquals("zombie", SquadCoordinator.baseTypeKey("zombie22"));
		assertEquals("cell_jr_", SquadCoordinator.baseTypeKey("cell_jr_3"));
	}

	@Test
	void digitsThatAreNotTrailingAreKept() {
		// Only a *trailing* run is stripped: "dino2fly" and "raider9x" are distinct types and
		// must stay distinct, or unrelated mobs would be treated as one faction.
		assertEquals("dino2fly", SquadCoordinator.baseTypeKey("dino2fly"));
		assertEquals("raider9x", SquadCoordinator.baseTypeKey("raider9x"));
		assertEquals("v2_interceptor", SquadCoordinator.baseTypeKey("v2_interceptor"));
	}

	@Test
	void anAllDigitPathCollapsesToTheEmptyString() {
		// Matches the pre-extraction behaviour exactly: the loop runs to end == 0.
		assertEquals("", SquadCoordinator.baseTypeKey("123"));
		assertEquals("", SquadCoordinator.baseTypeKey(""));
	}

	@Test
	void theSamePathAlwaysProducesTheSameKey() {
		for (String path : new String[]{"zombie", "zombie2", "cell_jr_3", "123", ""}) {
			assertEquals(SquadCoordinator.baseTypeKey(path), SquadCoordinator.baseTypeKey(path),
					"the key must be a pure function of the path: allies() now computes it once " +
							"for self and compares every neighbour against it");
		}
	}
}
