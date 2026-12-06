package com.dragonminez.common.util;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Decides whether a value that is normally sent on a fixed cadence is worth sending again:
 * only when it has moved by at least {@code minDelta} since the last send, or when
 * {@code heartbeatTicks} have passed.
 *
 * <p>Built for the technique charge bar (issue HexaHexes/dragonminez#104), which was sent
 * twenty times a second per charging player even while the percentage sat still at the
 * overcharge ceiling.
 *
 * <p><b>The heartbeat is not optional.</b> The send it guards targets whoever is tracking the
 * player <i>at that instant</i>, so a player who walks into range mid-charge would otherwise
 * never learn the charge is happening. The heartbeat bounds that staleness instead of
 * removing the send entirely.
 *
 * <p>State is keyed by player UUID, so callers must {@link #clear(UUID)} on logout - a map
 * entry that outlives its player is the unbounded-growth defect class tracked by issues #35
 * and #84.
 */
public final class DeltaSendGate {

	private static final class State {
		private final double value;
		private final int tick;

		private State(double value, int tick) {
			this.value = value;
			this.tick = tick;
		}
	}

	private final double minDelta;
	private final int heartbeatTicks;
	private final Map<UUID, State> last = new HashMap<>();

	/**
	 * @param minDelta       minimum change since the last send before sending again
	 * @param heartbeatTicks ticks after which a send happens regardless of change
	 */
	public DeltaSendGate(double minDelta, int heartbeatTicks) {
		if (minDelta <= 0.0d) throw new IllegalArgumentException("minDelta must be positive, got " + minDelta);
		if (heartbeatTicks <= 0) throw new IllegalArgumentException("heartbeatTicks must be positive, got " + heartbeatTicks);
		this.minDelta = minDelta;
		this.heartbeatTicks = heartbeatTicks;
	}

	/**
	 * @return {@code true} if the value should be sent now, in which case it is recorded as
	 *         the new baseline.
	 */
	public boolean shouldSend(UUID id, int tick, double value) {
		State prior = last.get(id);
		if (prior != null && Math.abs(prior.value - value) < minDelta && tick - prior.tick < heartbeatTicks) {
			return false;
		}
		last.put(id, new State(value, tick));
		return true;
	}

	public void clear(UUID id) {
		last.remove(id);
	}

	/** Exposed for tests; production code has no reason to look. */
	int size() {
		return last.size();
	}
}
