package com.dragonminez.server.world.tournament;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The cadence of the tournament bystander sweep, which was cut from every level tick to
 * every {@link Tournament.Manager#BYSTANDER_SWEEP_INTERVAL_TICKS} ticks because it is a
 * 30-block section scan run once per active match twenty times a second (issue
 * HexaHexes/dragonminez#89).
 *
 * <p>Throttling looks like a one-line change, but the sweep carries a second, unrelated
 * duty: inside {@code clearBystanders} the keep-away prompt is gated on
 * {@code getGameTime() % 20 == 0}, which only produces "once per second" <em>because</em>
 * the sweep used to run every tick. Anything that does not divide 20 quietly breaks that,
 * and nothing in the sweep itself would notice - the message would just stop appearing, or
 * appear at irregular intervals. These tests hold both properties at once.
 */
class TournamentBystanderSweepCadenceTest {

	/** The prompt's own period, read from the gate inside {@code clearBystanders}. */
	private static final long PROMPT_PERIOD_TICKS = 20L;

	@Test
	void theSweepRunsOnEveryFifthTick() {
		for (long gameTime = 0; gameTime < 50; gameTime++) {
			boolean expected = gameTime % Tournament.Manager.BYSTANDER_SWEEP_INTERVAL_TICKS == 0L;
			assertEquals(expected, Tournament.Manager.shouldSweepBystanders(gameTime),
					"wrong cadence at gameTime " + gameTime);
		}
	}

	@Test
	void theIntervalDividesThePromptPeriod() {
		// The load-bearing invariant, stated directly: if the interval stopped dividing 20
		// the keep-away prompt would fire on ticks the sweep no longer runs on, and a
		// bystander would stop being told why they are being pushed.
		assertEquals(0L, PROMPT_PERIOD_TICKS % Tournament.Manager.BYSTANDER_SWEEP_INTERVAL_TICKS,
				"interval no longer divides the prompt period, so the prompt cadence is broken");
	}

	@Test
	void everyPromptTickIsAlsoASweepTick() {
		// The same property from the other direction, over a long window: no second may go
		// by where the sweep is skipped on exactly the tick the prompt would have fired.
		for (long gameTime = 0; gameTime < 1_000; gameTime++) {
			if (gameTime % PROMPT_PERIOD_TICKS != 0L) continue;
			assertTrue(Tournament.Manager.shouldSweepBystanders(gameTime),
					"prompt would fire at gameTime " + gameTime + " but the sweep is skipped there");
		}
	}

	@Test
	void thePromptStillFiresExactlyOncePerSecond() {
		// Counting rather than just implying: within one prompt period the sweep must run on
		// the prompt tick exactly once, so the message keeps its one-per-second cadence.
		int promptTicksAlsoSwept = 0;
		for (long gameTime = 0; gameTime < PROMPT_PERIOD_TICKS; gameTime++) {
			if (gameTime % PROMPT_PERIOD_TICKS == 0L && Tournament.Manager.shouldSweepBystanders(gameTime)) {
				promptTicksAlsoSwept++;
			}
		}
		assertEquals(1, promptTicksAlsoSwept, "keep-away prompt no longer fires once per second");
	}

	@Test
	void theSweepRunsFourTimesPerSecond() {
		// The saving itself: 80% fewer section scans than every-tick. If this ever drops to
		// one per second the ring stops being kept clear at all, which is the failure mode
		// the latency trade-off was meant to avoid in the first place.
		int sweeps = 0;
		for (long gameTime = 0; gameTime < PROMPT_PERIOD_TICKS; gameTime++) {
			if (Tournament.Manager.shouldSweepBystanders(gameTime)) sweeps++;
		}
		assertEquals(4, sweeps, "expected four sweeps per second");
	}

	@Test
	void theIntervalIsSmallEnoughToStillEjectPromptly() {
		// The issue proposed "every 5-10 ticks". Past that the sweep stops being a boundary
		// and starts being a suggestion: a walking player crosses ~0.4 blocks per tick, so
		// the interval bounds how far inside the ring someone can get before being pushed.
		assertTrue(Tournament.Manager.BYSTANDER_SWEEP_INTERVAL_TICKS <= 10L,
				"interval is " + Tournament.Manager.BYSTANDER_SWEEP_INTERVAL_TICKS
						+ " ticks; a bystander could linger well past the boundary");
		assertTrue(Tournament.Manager.BYSTANDER_SWEEP_INTERVAL_TICKS >= 1L,
				"interval must be positive or the sweep never runs");
	}

	@Test
	void theSweepRunsFromTheVeryFirstTick() {
		// gameTime 0 must sweep: a match can begin on the first tick of a world, and the
		// match-start sweep is separate, but the per-tick path should not skip tick zero.
		assertTrue(Tournament.Manager.shouldSweepBystanders(0L));
		assertFalse(Tournament.Manager.shouldSweepBystanders(1L));
		assertFalse(Tournament.Manager.shouldSweepBystanders(2L));
		assertFalse(Tournament.Manager.shouldSweepBystanders(3L));
		assertFalse(Tournament.Manager.shouldSweepBystanders(4L));
	}
}
