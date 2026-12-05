package com.dragonminez.common.util;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The per-tick memo behind TechniqueDispatcher's projectile scans (issue #63): the whole point
 * is that an expensive supplier runs once per (player, tick) — and that entries can be dropped
 * on logout, because a UUID-keyed map that outlives its player is the unbounded-growth defect
 * class tracked by issues #35 and #84.
 */
class TickKeyedCacheTest {

	@Test
	void computesOncePerTickAndAgainWhenTheTickMoves() {
		TickKeyedCache<String> cache = new TickKeyedCache<>();
		AtomicInteger computes = new AtomicInteger();
		UUID id = UUID.randomUUID();

		String first = cache.get(id, 5, () -> "v" + computes.incrementAndGet());
		String second = cache.get(id, 5, () -> "v" + computes.incrementAndGet());

		assertEquals("v1", first);
		assertSame(first, second, "the same tick must not recompute");
		assertEquals(1, computes.get());

		String nextTick = cache.get(id, 6, () -> "v" + computes.incrementAndGet());
		assertEquals("v2", nextTick, "a new tick must recompute");
		assertEquals(2, computes.get());
	}

	@Test
	void entriesAreDroppableSoLogoutDoesNotLeak() {
		TickKeyedCache<String> cache = new TickKeyedCache<>();
		UUID id = UUID.randomUUID();
		UUID other = UUID.randomUUID();

		cache.get(id, 1, () -> "a");
		cache.get(other, 1, () -> "b");
		assertEquals(2, cache.size());

		cache.remove(id);
		assertEquals(1, cache.size(), "only the logging-out player's entry is dropped");
		assertEquals("b", cache.get(other, 1, () -> "b"), "the other player keeps its value");
		assertNotSame("b", cache.get(other, 2, () -> "b2"), "and still recomputes on its own tick");
	}

	@Test
	void concurrentRequestsForOneTickComputeOnlyOnce() throws InterruptedException {
		TickKeyedCache<String> cache = new TickKeyedCache<>();
		AtomicInteger computes = new AtomicInteger();
		UUID id = UUID.randomUUID();
		int threads = 8;

		CountDownLatch start = new CountDownLatch(1);
		CountDownLatch done = new CountDownLatch(threads);
		String[] results = new String[threads];

		for (int i = 0; i < threads; i++) {
			final int slot = i;
			new Thread(() -> {
				try {
					start.await();
					results[slot] = cache.get(id, 42, () -> {
						computes.incrementAndGet();
						return "computed";
					});
				} catch (InterruptedException ignored) {
					Thread.currentThread().interrupt();
				} finally {
					done.countDown();
				}
			}).start();
		}

		start.countDown();
		assertTrue(done.await(10, java.util.concurrent.TimeUnit.SECONDS), "workers should finish");

		for (String result : results) assertEquals("computed", result);
		assertEquals(1, computes.get(), "eight racers on one tick must share one computation");
	}
}
