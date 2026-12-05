package com.dragonminez.common.util;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Memoises a value per (player, tick): the first request within a tick computes it, later
 * requests in the same tick reuse it. Built for {@code TechniqueDispatcher}'s projectile
 * section scans (issue HexaHexes/dragonminez#63), whose answers cannot change mid-tick but
 * which were being recomputed up to four times per player per tick.
 *
 * <p><b>Eviction is the caller's job.</b> Keys are player UUIDs, which are stable for players
 * but never reused - an entry that outlives its player lives until restart, which is exactly
 * the unbounded-growth class of defect tracked by issues #35 and #84. Call
 * {@link #remove(UUID)} from the logout handler.
 *
 * <p>A {@code null} return from the supplier is not cached: callers must return a real value
 * (the flags this guards are primitives-boxed booleans).
 */
public final class TickKeyedCache<V> {

	private static final class Entry<V> {
		/** {@link Integer#MIN_VALUE} until first use; no real tick can collide with it. */
		private volatile int tick = Integer.MIN_VALUE;
		private volatile V value;
	}

	private final Map<UUID, Entry<V>> entries = new ConcurrentHashMap<>();

	/**
	 * Returns the value for {@code tick}, computing it at most once for that tick.
	 *
	 * @param id     the player the value belongs to
	 * @param tick   the tick the value is valid for
	 * @param compute runs at most once per (id, tick); must be cheap to discard and re-run
	 */
	public V get(UUID id, int tick, Supplier<V> compute) {
		Entry<V> entry = entries.computeIfAbsent(id, key -> new Entry<>());
		if (entry.tick != tick) {
			synchronized (entry) {
				if (entry.tick != tick) {
					entry.tick = tick;
					entry.value = null;
				}
			}
		}
		V value = entry.value;
		if (value != null) return value;
		synchronized (entry) {
			if (entry.value == null) entry.value = compute.get();
			return entry.value;
		}
	}

	public void remove(UUID id) {
		entries.remove(id);
	}

	/** Exposed for tests; production code has no reason to look. */
	int size() {
		return entries.size();
	}
}
