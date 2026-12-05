package com.dragonminez.common.combat;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The passive-healing suppression used to be a {@code public static boolean} toggled on three
 * straight-line paths in {@code StatsEvents}, so one throwing heal handler suppressed the bonus
 * server-wide until restart (HexaHexes/dragonminez#28). It now runs through the same
 * {@code try}/{@code finally} scope pattern as {@link HealContext#asSystemHeal}.
 */
class HealContextSuppressionTest {

	@Test
	void flagIsSetOnlyForTheDurationOfTheHeal() {
		assertFalse(HealContext.isPassiveHealingBonusSuppressed());

		AtomicBoolean seenDuringHeal = new AtomicBoolean(false);
		HealContext.suppressPassiveHealingBonus(() -> seenDuringHeal.set(HealContext.isPassiveHealingBonusSuppressed()));

		assertTrue(seenDuringHeal.get(), "the heal must observe suppression as active");
		assertFalse(HealContext.isPassiveHealingBonusSuppressed(), "and it must be off again afterwards");
	}

	@Test
	void throwingHealDoesNotLeaveSuppressionStuckOn() {
		// This is the regression: the old flag was left `true` forever, so every later heal
		// on the server silently lost its passive bonus until restart.
		assertThrows(IllegalStateException.class, () ->
				HealContext.suppressPassiveHealingBonus(() -> { throw new IllegalStateException("heal handler blew up"); }));

		assertFalse(HealContext.isPassiveHealingBonusSuppressed(),
				"a throwing heal must restore the flag, not strand it");
	}

	@Test
	void nestedScopesKeepSuppressionAndRestoreTheOuterState() {
		HealContext.suppressPassiveHealingBonus(() -> {
			assertTrue(HealContext.isPassiveHealingBonusSuppressed());
			// Nested suppression stays active for the inner heal, then unwinds to the outer
			// scope's state rather than switching suppression off underneath it.
			HealContext.suppressPassiveHealingBonus(() ->
					assertTrue(HealContext.isPassiveHealingBonusSuppressed()));
			assertTrue(HealContext.isPassiveHealingBonusSuppressed(), "inner scope must restore the outer one");
		});

		assertFalse(HealContext.isPassiveHealingBonusSuppressed());
	}
}
