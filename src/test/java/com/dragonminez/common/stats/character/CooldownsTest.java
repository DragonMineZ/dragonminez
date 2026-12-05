package com.dragonminez.common.stats.character;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link Cooldowns#tick()} runs 20x/s per player from the tick handler, so the fix in issue
 * #65 (single pass instead of {@code replaceAll} + {@code removeIf}) has to preserve the
 * observable contract exactly: decrement, expire at zero, never go negative.
 */
class CooldownsTest {

	@Test
	void tickDecrementsAndExpiresAtZero() {
		Cooldowns cooldowns = new Cooldowns();
		cooldowns.setCooldown("a", 3);
		cooldowns.setCooldown("b", 1);

		cooldowns.tick();
		assertTrue(cooldowns.hasCooldown("a"));
		assertEquals(2, cooldowns.getCooldown("a"));
		assertFalse(cooldowns.hasCooldown("b"), "a 1-tick cooldown must expire on the first tick");

		cooldowns.tick();
		cooldowns.tick();
		assertFalse(cooldowns.hasCooldown("a"));
	}

	@Test
	void tickOnAnEmptyMapIsANoOp() {
		Cooldowns cooldowns = new Cooldowns();
		assertDoesNotThrow(cooldowns::tick);
		assertFalse(cooldowns.hasCooldown(Cooldowns.COMBAT));
	}

	@Test
	void aLargeCooldownCountsDownExactly() {
		Cooldowns cooldowns = new Cooldowns();
		cooldowns.setCooldown(Cooldowns.COMBAT, 200);

		for (int i = 0; i < 199; i++) cooldowns.tick();
		assertEquals(1, cooldowns.getCooldown(Cooldowns.COMBAT), "200 ticks must take 199 ticks to reach 1");

		cooldowns.tick();
		assertFalse(cooldowns.hasCooldown(Cooldowns.COMBAT));
		assertTrue(cooldowns.getCooldown(Cooldowns.COMBAT) <= 0, "an expired cooldown must not read back as pending");
	}
}
