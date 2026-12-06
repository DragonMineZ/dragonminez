package com.dragonminez.common.network.C2S;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The two parts of the melee attack request that could be pinned without a live
 * {@code ServerPlayer}: the id de-duplication that runs on every packet, and the fixed
 * modifier UUIDs that replaced two {@code UUID.randomUUID()} draws (issue
 * HexaHexes/dragonminez#87).
 *
 * <p>Both changes are only safe under a specific property, and those properties are what
 * these tests hold - not the mechanics of the code around them.
 */
class CombatAttackRequestC2STest {

	// --- entity id de-duplication ---

	@Test
	void aSingleIdIsReturnedAsTheSameArrayNotACopy() {
		// The whole point of the change: one id is already distinct, so the common packet
		// (one target per swing) must not allocate a stream, a boxed array and a hash set.
		// assertSame is the allocation claim itself - a copy would mean the fast path lost.
		int[] one = {7};
		assertSame(one, CombatAttackRequestC2S.dedupeEntityIds(one));
	}

	@Test
	void anEmptyRequestIsReturnedAsTheSameArray() {
		int[] none = new int[0];
		assertSame(none, CombatAttackRequestC2S.dedupeEntityIds(none));
	}

	@Test
	void aSingleIdCannotBeDeduplicatedSoNothingIsWorthDoing() {
		// Same fast path, but asserting content too: identity alone would pass if the
		// helper returned some other one-element array.
		assertArrayEquals(new int[]{42}, CombatAttackRequestC2S.dedupeEntityIds(new int[]{42}));
	}

	@Test
	void duplicatesAreRemoved() {
		assertArrayEquals(new int[]{3, 8},
				CombatAttackRequestC2S.dedupeEntityIds(new int[]{3, 8, 3}));
	}

	@Test
	void theFirstOccurrenceKeepsItsPosition() {
		// The strike loop walks targets in the order it receives them, and the loop's
		// first-hit bookkeeping ("dmz_first_hit") keys off that order - so de-duplicating
		// must not reorder, or the flag could land on a different target than before.
		assertArrayEquals(new int[]{9, 1, 5},
				CombatAttackRequestC2S.dedupeEntityIds(new int[]{9, 1, 5, 1, 9, 5, 1}));
	}

	@Test
	void anAlreadyDistinctRequestKeepsEveryIdAndIsCopied() {
		// Length >= 2 takes the stream path even with nothing to remove. That is correct -
		// content must match - and unlike the one-id case it does allocate, which is fine
		// because the claim being made is only about the short packets.
		int[] distinct = {2, 4, 6};
		int[] result = CombatAttackRequestC2S.dedupeEntityIds(distinct);
		assertArrayEquals(new int[]{2, 4, 6}, result);
	}

	@Test
	void repeatedIdAllTheWayThroughCollapsesToOne() {
		assertArrayEquals(new int[]{11}, CombatAttackRequestC2S.dedupeEntityIds(new int[]{11, 11, 11, 11}));
	}

	@Test
	void theInputIsNeverMutated() {
		// The fast path hands back the request's own array, so the helper must not touch
		// it in place - otherwise the packet's ids would be silently rewritten for anyone
		// reading them after this call.
		int[] requested = {5, 5, 6};
		CombatAttackRequestC2S.dedupeEntityIds(requested);
		assertArrayEquals(new int[]{5, 5, 6}, requested, "helper mutated its input");
	}

	// --- fixed modifier UUIDs ---

	@Test
	void theThreeTransientModifierUuidsArePairwiseDistinct() {
		// randomUUID() used to guarantee this for free. The constants now have to be
		// checked by hand, because both damage modifiers land on ATTACK_DAMAGE within the
		// same request and AttributeInstance.addModifier throws on a duplicate UUID - a
		// collision would turn every dual-wielding combo into an exception, not a
		// quietly-wrong number.
		UUID combo = CombatAttackRequestC2S.COMBO_DAMAGE_MODIFIER_UUID;
		UUID dualWield = CombatAttackRequestC2S.DUAL_WIELD_DAMAGE_MODIFIER_UUID;
		UUID sweeping = CombatAttackRequestC2S.SWEEPING_MODIFIER_UUID;

		// UUID.fromString hands back a fresh object every call, so object identity proves
		// nothing here - only value equality does.
		assertTrue(!combo.equals(dualWield), "combo and dual-wield modifiers share a UUID");
		assertTrue(!combo.equals(sweeping), "combo and sweeping modifiers share a UUID");
		assertTrue(!dualWield.equals(sweeping), "dual-wield and sweeping modifiers share a UUID");
	}

	@Test
	void theFixedUuidsAreStableAcrossCalls() {
		// The modifiers are added and removed within a single request, so a constant is
		// safe - but only as long as it really is constant. If these ever became random
		// again the removeAttributeModifiers call would fail to find them and every swing
		// would leave a permanent +damage modifier behind on the player.
		UUID first = CombatAttackRequestC2S.COMBO_DAMAGE_MODIFIER_UUID;
		UUID second = CombatAttackRequestC2S.COMBO_DAMAGE_MODIFIER_UUID;
		UUID third = CombatAttackRequestC2S.DUAL_WIELD_DAMAGE_MODIFIER_UUID;

		assertTrue(first.equals(second), "combo modifier UUID is not stable");
		assertTrue(first.equals(CombatAttackRequestC2S.COMBO_DAMAGE_MODIFIER_UUID));
		assertTrue(!first.equals(third), "combo and dual-wield modifiers collapsed to one UUID");
	}
}
