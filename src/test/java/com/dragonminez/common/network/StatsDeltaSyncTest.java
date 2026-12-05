package com.dragonminez.common.network;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the semantics {@code RelicItemsStatusHandler} now relies on after issue #72 stopped it
 * from broadcasting full state every second: the delta path sends a group <b>only when it
 * changed</b> — unless the group is marked <i>forced</i>.
 */
class StatsDeltaSyncTest {

	private static CompoundTag state(int energy) {
		CompoundTag resources = new CompoundTag();
		resources.putInt("CurrentEnergy", energy);
		CompoundTag now = new CompoundTag();
		now.put("Resources", resources);
		now.put("Status", new CompoundTag());
		return now;
	}

	@Test
	void anUnchangedStateProducesAnEmptyDelta() {
		CompoundTag now = state(100);
		CompoundTag delta = StatsDeltaSync.diff(now, now.copy(), null);
		assertTrue(delta.isEmpty(), "nothing changed, so nothing should be sent");
	}

	@Test
	void aChangedGroupIsIncluded() {
		CompoundTag before = state(100);
		CompoundTag now = state(40);

		CompoundTag delta = StatsDeltaSync.diff(now, before, null);

		assertTrue(delta.contains("Resources"), "a genuinely changed group must be shipped");
		assertFalse(delta.contains("Status"), "an unchanged group must not be");
	}

	@Test
	void forcedGroupsBypassTheChangeCheck() {
		// The trap behind issue #72: marking a group *forced* makes diff() include it even
		// when byte-identical, so markDirty(player, "Resources", "Status") would ship the
		// whole group on every flush - strictly worse than the per-second packet it replaced.
		CompoundTag now = state(100);

		CompoundTag delta = StatsDeltaSync.diff(now, now.copy(), Set.of("Resources"));

		assertTrue(delta.contains("Resources"), "a forced group is included unconditionally");
	}
}
