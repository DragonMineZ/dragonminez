package com.dragonminez.common.network.S2C;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * {@link RadarSyncS2C#stateSignature()} is what lets the server skip re-broadcasting an
 * unchanged sky (issue HexaHexes/dragonminez#105). It has to be exactly as sensitive as the
 * packet itself: miss a real change and every online player's radar silently goes stale, and
 * vary on equal content and the broadcast never stops.
 */
class RadarSyncS2CTest {

	private static List<BlockPos> balls(int... coords) {
		List<BlockPos> positions = new ArrayList<>();
		for (int i = 0; i < coords.length; i += 3) positions.add(new BlockPos(coords[i], coords[i + 1], coords[i + 2]));
		return positions;
	}

	private static RadarSyncS2C radar(List<BlockPos> earth, List<BlockPos> namek, Map<String, List<BlockPos>> bySet) {
		return new RadarSyncS2C(earth, namek, bySet);
	}

	@Test
	void equalStateProducesAnEqualSignatureRegardlessOfMapOrder() {
		Map<String, List<BlockPos>> first = new HashMap<>();
		first.put("earth", balls(1, 64, 1));
		first.put("namek", balls(2, 64, 2));
		first.put("cell", balls(3, 64, 3));

		// Same content, opposite insertion order: HashMap iteration order is not part of the
		// radar state, so it must not leak into the signature.
		Map<String, List<BlockPos>> second = new HashMap<>();
		second.put("cell", balls(3, 64, 3));
		second.put("namek", balls(2, 64, 2));
		second.put("earth", balls(1, 64, 1));

		List<BlockPos> earth = balls(1, 64, 1);
		assertEquals(radar(earth, balls(2, 64, 2), first).stateSignature(),
				radar(earth, balls(2, 64, 2), second).stateSignature(),
				"two identical radars must compare equal or the broadcast never stops");
	}

	@Test
	void anEmptyRadarHasAStableSignature() {
		Map<String, List<BlockPos>> empty = new HashMap<>();
		empty.put("earth", List.of());
		empty.put("namek", List.of());

		assertEquals(radar(List.of(), List.of(), empty).stateSignature(),
				radar(List.of(), List.of(), new HashMap<>(empty)).stateSignature());
	}

	@Test
	void aMovedBallChangesTheSignature() {
		Map<String, List<BlockPos>> before = new HashMap<>();
		before.put("earth", balls(1, 64, 1));

		Map<String, List<BlockPos>> after = new HashMap<>();
		after.put("earth", balls(1, 64, 2));

		assertNotEquals(radar(List.of(), List.of(), before).stateSignature(),
				radar(List.of(), List.of(), after).stateSignature(),
				"a ball that moved must trigger a re-broadcast");
	}

	@Test
	void anAddedBallChangesTheSignature() {
		Map<String, List<BlockPos>> before = new HashMap<>();
		before.put("earth", balls(1, 64, 1));

		Map<String, List<BlockPos>> after = new HashMap<>();
		after.put("earth", balls(1, 64, 1, 9, 64, 9));

		assertNotEquals(radar(List.of(), List.of(), before).stateSignature(),
				radar(List.of(), List.of(), after).stateSignature());
	}

	@Test
	void aNewSetChangesTheSignature() {
		Map<String, List<BlockPos>> before = new HashMap<>();
		before.put("earth", balls(1, 64, 1));

		Map<String, List<BlockPos>> after = new HashMap<>();
		after.put("earth", balls(1, 64, 1));
		after.put("namek", balls(5, 64, 5));

		assertNotEquals(radar(List.of(), List.of(), before).stateSignature(),
				radar(List.of(), List.of(), after).stateSignature());
	}

	@Test
	void anEmptySetIsNotConfusedWithAMissingSet() {
		Map<String, List<BlockPos>> withEmptySet = new HashMap<>();
		withEmptySet.put("earth", List.of());
		withEmptySet.put("cell", List.of());

		Map<String, List<BlockPos>> withoutSet = new HashMap<>();
		withoutSet.put("earth", List.of());

		assertNotEquals(radar(List.of(), List.of(), withEmptySet).stateSignature(),
				radar(List.of(), List.of(), withoutSet).stateSignature(),
				"an empty set still occupies a slot in the packet's map");
	}
}
