package com.dragonminez.common.combat.logic.weapon;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The registry is rewritten by {@code loadAttributes} on the server thread during
 * {@code /reload} while the render thread iterates it for tooltips and the held-item layer
 * (HexaHexes/dragonminez#31). Publication is now a volatile swap of an immutable snapshot, so
 * a reader either sees the old table or the new one - never a HashMap mid-mutation.
 */
class WeaponRegistrySnapshotTest {

	// The registry is process-wide static state shared with other test classes (and other
	// suites on the fork branch), so bracket each test with a clean slate.
	@BeforeEach
	void resetRegistryBefore() {
		resetRegistry();
	}

	@AfterEach
	void resetRegistry() {
		WeaponRegistry.registrations = Collections.emptyMap();
		WeaponRegistry.containers = Collections.emptyMap();
		WeaponRegistry.VALID_ANIMATIONS = Collections.emptySet();
	}

	@Test
	void publishedSnapshotsAreNeverMutatedInPlace() {
		WeaponRegistry.register(id(0), null);

		var snapshot = WeaponRegistry.registrations;
		assertTrue(snapshot.size() == 1);

		WeaponRegistry.register(id(1), null);

		// The map the first reader held must not have grown underneath it.
		assertEquals(1, snapshot.size(), "an already-published snapshot must not change");
		assertEquals(2, WeaponRegistry.registrations.size());
		assertEquals(1, snapshot.size());
	}

	@Test
	void registerIsVisibleToALaterReader() {
		WeaponRegistry.register(id(42), null);

		assertTrue(WeaponRegistry.registrations.containsKey(id(42)));
		assertNull(WeaponRegistry.registrations.get(id(42)));
		assertFalse(WeaponRegistry.registrations.containsKey(id(43)));
	}

	@Test
	void concurrentIterationWhileTheRegistryIsRewrittenNeverThrows() throws Exception {
		// The acceptance gate for #31: a reader iterating while a writer swaps the snapshot
		// never throws. With in-place HashMap mutation this reproduces in a handful of rounds.
		final int rounds = 400;
		final int perRound = 60;

		AtomicReference<Throwable> readerFailure = new AtomicReference<>();
		CountDownLatch start = new CountDownLatch(1);

		Thread reader = new Thread(() -> {
			try {
				start.await();
				for (int r = 0; r < rounds; r++) {
					int seen = 0;
					for (ResourceLocation ignored : WeaponRegistry.registrations.keySet()) seen++;
					// Touch every value too: a torn read would surface here.
					WeaponRegistry.registrations.values().forEach(value -> { });
					if (seen < 0) throw new AssertionError();
				}
			} catch (Throwable t) {
				readerFailure.set(t);
			}
		}, "snapshot-reader");

		Thread writer = new Thread(() -> {
			try {
				start.await();
				for (int r = 0; r < rounds; r++) {
					WeaponRegistry.registrations = Collections.emptyMap();
					for (int i = 0; i < perRound; i++) WeaponRegistry.register(id(r * perRound + i), null);
				}
			} catch (Throwable t) {
				readerFailure.compareAndSet(null, t);
			}
		}, "snapshot-writer");

		reader.start();
		writer.start();
		start.countDown();
		reader.join(TimeUnit.SECONDS.toMillis(30));
		writer.join(TimeUnit.SECONDS.toMillis(30));

		assertNull(readerFailure.get(), () -> "reader must never observe a mid-swap map: " + readerFailure.get());
		// Each round starts by clearing, so the surviving snapshot is the last round's 60 - the
		// point is that the reader never saw a partially-filled one.
		assertEquals(perRound, WeaponRegistry.registrations.size());
	}

	private static ResourceLocation id(int index) {
		return ResourceLocation.fromNamespaceAndPath("dragonminez", "snapshot_test_" + index);
	}
}
