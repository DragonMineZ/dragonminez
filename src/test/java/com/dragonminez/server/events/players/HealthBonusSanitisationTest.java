package com.dragonminez.server.events.players;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sanitiser in front of the DMZ health-bonus attribute modifier, extracted while removing
 * the duplicate capability lookup from the per-tick path (issue HexaHexes/dragonminez#91).
 *
 * <p>The value it guards is written straight into an {@code AttributeModifier} on
 * {@code MAX_HEALTH}, so anything non-finite or negative does not fail loudly - it quietly
 * takes maximum health with it, or silently cancels an existing bonus. These edges are worth
 * pinning rather than trusting to whatever produced the number.
 */
class HealthBonusSanitisationTest {

	@Test
	void aFinitePositiveBonusIsKeptExactly() {
		assertEquals(42.5f, StatsEvents.sanitiseHealthBonus(42.5f));
		assertEquals(1.0f, StatsEvents.sanitiseHealthBonus(1.0f));
		// The smallest positive float is still finite and still positive, so it survives:
		// clamping it would be a behaviour change, not a sanitisation.
		assertEquals(Float.MIN_VALUE, StatsEvents.sanitiseHealthBonus(Float.MIN_VALUE));
	}

	@Test
	void aZeroBonusStaysZero() {
		assertEquals(0f, StatsEvents.sanitiseHealthBonus(0f));
	}

	@Test
	void nanIsDropped() {
		assertEquals(0f, StatsEvents.sanitiseHealthBonus(Float.NaN));
	}

	@Test
	void theInfinitiesAreDropped() {
		assertEquals(0f, StatsEvents.sanitiseHealthBonus(Float.POSITIVE_INFINITY));
		assertEquals(0f, StatsEvents.sanitiseHealthBonus(Float.NEGATIVE_INFINITY));
	}

	@Test
	void aNegativeBonusIsDroppedRatherThanSubtractingFromMaximumHealth() {
		// An ADDITION modifier of -50 would cut maximum health by 50, which is the opposite
		// of what a "bonus" is meant to do - and it would do it silently.
		assertEquals(0f, StatsEvents.sanitiseHealthBonus(-1f));
		assertEquals(0f, StatsEvents.sanitiseHealthBonus(-1000f));
	}

	@Test
	void everyOutputIsSafeToHandToAnAttributeModifier() {
		float[] inputs = {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
				-1f, -0.001f, 0f, 1f, 999.5f};
		for (float input : inputs) {
			float sanitised = StatsEvents.sanitiseHealthBonus(input);
			assertTrue(Float.isFinite(sanitised), "not finite for input " + input);
			assertTrue(sanitised >= 0f, "negative for input " + input);
		}
	}
}
