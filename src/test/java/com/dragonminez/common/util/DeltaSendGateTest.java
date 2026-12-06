package com.dragonminez.common.util;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The gate in front of the technique charge bar (issue HexaHexes/dragonminez#104): it must
 * actually suppress a send when the value sits still, but must never suppress one for longer
 * than the heartbeat - a player who starts tracking mid-charge otherwise never learns the
 * charge is happening, because the send only reaches whoever tracks at that instant.
 */
class DeltaSendGateTest {

	private final UUID id = UUID.randomUUID();

	@Test
	void theFirstSendAlwaysHappens() {
		DeltaSendGate gate = new DeltaSendGate(0.5d, 10);
		assertTrue(gate.shouldSend(id, 0, 42.0d), "no baseline means no way to know it is unchanged");
	}

	@Test
	void anUnchangedValueWithinTheHeartbeatIsSuppressed() {
		DeltaSendGate gate = new DeltaSendGate(0.5d, 10);

		assertTrue(gate.shouldSend(id, 0, 100.0d));
		for (int tick = 1; tick < 10; tick++) {
			assertFalse(gate.shouldSend(id, tick, 100.0d), "tick " + tick + " must not re-send an identical value");
		}
	}

	@Test
	void theHeartbeatFiresEvenWhenNothingChanged() {
		DeltaSendGate gate = new DeltaSendGate(0.5d, 10);

		assertTrue(gate.shouldSend(id, 0, 100.0d));
		assertFalse(gate.shouldSend(id, 9, 100.0d));
		assertTrue(gate.shouldSend(id, 10, 100.0d), "a late tracker must still converge within the heartbeat");
	}

	@Test
	void subThresholdMovementAccumulatesUntilItCrossesTheDelta() {
		DeltaSendGate gate = new DeltaSendGate(0.5d, 1000);

		assertTrue(gate.shouldSend(id, 0, 100.0d));
		// 0.3 per tick: below the threshold on its own, but measured against the last *sent*
		// value, so it must go out once the total reaches 0.5 rather than never.
		assertFalse(gate.shouldSend(id, 1, 100.3d));
		assertFalse(gate.shouldSend(id, 2, 100.4d));
		assertTrue(gate.shouldSend(id, 3, 100.6d), "accumulated movement must eventually be sent");
	}

	@Test
	void aDropCountsAsMovementToo() {
		DeltaSendGate gate = new DeltaSendGate(0.5d, 1000);
		assertTrue(gate.shouldSend(id, 0, 100.0d));
		assertTrue(gate.shouldSend(id, 1, 50.0d), "a large decrease is as visible as a large increase");
	}

	@Test
	void clearingDropsTheBaselineSoTheNextSendAlwaysHappens() {
		DeltaSendGate gate = new DeltaSendGate(0.5d, 10);
		assertTrue(gate.shouldSend(id, 0, 100.0d));
		gate.clear(id);

		assertTrue(gate.shouldSend(id, 1, 100.0d), "a fresh session must not inherit the previous baseline");
	}

	@Test
	void entriesArePerPlayerAndDroppable() {
		DeltaSendGate gate = new DeltaSendGate(0.5d, 10);
		UUID other = UUID.randomUUID();

		assertTrue(gate.shouldSend(id, 0, 100.0d));
		assertTrue(gate.shouldSend(other, 0, 100.0d));
		assertFalse(gate.shouldSend(id, 1, 100.0d));

		gate.clear(id);
		assertFalse(gate.shouldSend(other, 1, 100.0d), "clearing one player must not disturb another");
		assertTrue(gate.shouldSend(id, 2, 100.0d));
	}

	@Test
	void nonsenseConfigurationIsRejected() {
		assertThrows(IllegalArgumentException.class, () -> new DeltaSendGate(0.0d, 10));
		assertThrows(IllegalArgumentException.class, () -> new DeltaSendGate(0.5d, 0));
	}
}
