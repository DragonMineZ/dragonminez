package com.dragonminez.common.stats.character;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * The NBT keys built by {@link EntityStatDebuffs} must stay byte-identical to what existing
 * saves contain (issue #70's fix caches them instead of concatenating per call), and repeated
 * lookups must come from that cache rather than rebuilding the string.
 */
class EntityStatDebuffsTest {

	@Test
	void keysMatchTheHistoricalStringsExactly() {
		for (String stat : EntityStatDebuffs.SUPPORTED) {
			assertEquals("dmz_debuff_" + stat + "_factor", EntityStatDebuffs.factorKey(stat),
					"a changed key would orphan every existing debuff in saved data");
			assertEquals("dmz_debuff_" + stat + "_until", EntityStatDebuffs.untilKey(stat));
		}
	}

	@Test
	void keysAreBuiltOncePerDistinctStat() {
		String first = EntityStatDebuffs.factorKey("STR");
		assertSame(first, EntityStatDebuffs.factorKey("STR"), "the key must come from the cache, not be rebuilt per call");

		String unknownFirst = EntityStatDebuffs.untilKey("some_stat_never_seen_before");
		String unknownFirstAgain = EntityStatDebuffs.untilKey("some_stat_never_seen_before");
		assertSame(unknownFirst, unknownFirstAgain, "even an unknown stat is cached after its first use");
		assertEquals("dmz_debuff_some_stat_never_seen_before_until", unknownFirst);
	}
}
