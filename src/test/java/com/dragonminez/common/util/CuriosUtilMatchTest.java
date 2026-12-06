package com.dragonminez.common.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/**
 * The matching rule behind {@link CuriosUtil#getFirstStacksForItems}, which replaced two
 * back-to-back {@link CuriosUtil#getFirstStackForItem} calls in the every-5-ticks render
 * bookkeeping (issue HexaHexes/dragonminez#90).
 *
 * <p>The batched lookup is only worth having if it answers exactly what the two single-item
 * calls did: first match wins per item, an item nobody wears stays absent, and - because the
 * caller indexes the result by request position rather than by slot - asking for two items
 * must not let one shadow the other.
 */
class CuriosUtilMatchTest {

	/** Description ids as {@code ItemStack.getDescriptionId()} reports them. */
	private static final String[] HEAD_TECH = {
			"item.dragonminez.scouter",
			"item.dragonminez.pothala_green",
			"item.dragonminez.anti_ki_cloak",
			"item.dragonminez.pothala_yellow"
	};

	@Test
	void theFirstSlotContainingTheItemWins() {
		// Two slots hold something called "pothala". The single-item version filtered with
		// findFirst(), so the batched one must return the earlier slot - otherwise the HUD
		// would pick the yellow variant over the green one depending on slot order.
		assertArrayEquals(new int[]{1}, CuriosUtil.matchFirstIndex(HEAD_TECH, "pothala"));
	}

	@Test
	void anItemMissingFromEverySlotStaysMissing() {
		assertArrayEquals(new int[]{-1}, CuriosUtil.matchFirstIndex(HEAD_TECH, "demon_eye"));
	}

	@Test
	void resultsAreAlignedToRequestOrderNotSlotOrder() {
		// The caller reads the result by request position, so the two orders must come back
		// transposed rather than both returning slot order.
		assertArrayEquals(new int[]{1, 0}, CuriosUtil.matchFirstIndex(HEAD_TECH, "pothala", "scouter"));
		assertArrayEquals(new int[]{0, 1}, CuriosUtil.matchFirstIndex(HEAD_TECH, "scouter", "pothala"));
	}

	@Test
	void everyRequestedItemIsResolvedInOnePass() {
		// The entire point of batching: three reads out of one scan, with the absent one
		// still reported absent rather than collapsing the whole result.
		assertArrayEquals(new int[]{0, 1, -1}, CuriosUtil.matchFirstIndex(HEAD_TECH, "scouter", "pothala", "demon_eye"));
	}

	@Test
	void anItemOnlyInTheLastSlotIsStillFound() {
		assertArrayEquals(new int[]{3}, CuriosUtil.matchFirstIndex(HEAD_TECH, "pothala_yellow"));
	}

	@Test
	void matchingIsBySubstringExactlyAsTheSingleItemVersionDid() {
		// getFirstStackForItem filtered on descriptionId.contains(item); batching must not
		// have quietly tightened that to equality, or every caller would start missing.
		assertArrayEquals(new int[]{0}, CuriosUtil.matchFirstIndex(HEAD_TECH, "dragonminez.scout"));
		assertArrayEquals(new int[]{1, 3}, CuriosUtil.matchFirstIndex(HEAD_TECH, "green", "yellow"));
	}

	@Test
	void anEmptyCuriosSlotListResolvesEverythingToAbsent() {
		assertArrayEquals(new int[]{-1, -1}, CuriosUtil.matchFirstIndex(new String[0], "scouter", "pothala"));
	}

	@Test
	void askingForNothingYieldsNothing() {
		assertArrayEquals(new int[0], CuriosUtil.matchFirstIndex(HEAD_TECH));
	}
}
