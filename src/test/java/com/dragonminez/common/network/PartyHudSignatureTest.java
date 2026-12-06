package com.dragonminez.common.network;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * {@link PartyPackets#hudSignature(List)} decides whether the party HUD packet is worth
 * sending (issue HexaHexes/dragonminez#88). The bucketing is a deliberate trade: too coarse
 * and the HUD visibly stalls, too fine and the packet goes out every 10 ticks anyway and the
 * fix saves nothing. These pin the bucket edges against what the client actually renders -
 * {@code PartyHUD} draws {@code Math.round(distance) + "m"} and health as a ratio.
 */
class PartyHudSignatureTest {

	private static final UUID GOKU = new UUID(1L, 1L);
	private static final UUID VEGETA = new UUID(2L, 2L);

	private static PartyPackets.HudMember member(UUID id, String name, float health, float maxHealth, float distance) {
		return new PartyPackets.HudMember(id, name, health, maxHealth, 500.0f, 1000.0f,
				true, distance, 0.0D, 0.0D, 0.0D, false, 0x4FC3FF);
	}

	@Test
	void identicalMembersProduceAnIdenticalSignature() {
		assertEquals(PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1800.0f, 2000.0f, 12.4f))),
				PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1800.0f, 2000.0f, 12.4f))));
	}

	@Test
	void movementUnderOneMetreIsNotSentBecauseTheHudRendersWholeMetres() {
		// Both round to "12m" on screen, so a packet here would carry nothing the player can see.
		assertEquals(PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1800.0f, 2000.0f, 12.1f))),
				PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1800.0f, 2000.0f, 12.4f))));
	}

	@Test
	void movementAcrossAMetreBoundaryIsSent() {
		assertNotEquals(PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1800.0f, 2000.0f, 12.4f))),
				PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1800.0f, 2000.0f, 12.6f))),
				"the HUD's rendered distance changes from 12m to 13m");
	}

	@Test
	void healthChangesSmallerThanOnePercentAreNotSent() {
		// 1800/2000 = 90.0 %; 1809/2000 = 90.45 %, which rounds to the same whole percent.
		assertEquals(PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1800.0f, 2000.0f, 12.0f))),
				PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1809.0f, 2000.0f, 12.0f))));
	}

	@Test
	void aWholePercentOfHealthIsSent() {
		assertNotEquals(PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1800.0f, 2000.0f, 12.0f))),
				PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1780.0f, 2000.0f, 12.0f))),
				"90 % to 89 % is a visible bar change");
	}

	@Test
	void aMemberJoiningOrLeavingIsAlwaysSent() {
		assertNotEquals(PartyPackets.hudSignature(List.of(member(GOKU, "Goku", 1800.0f, 2000.0f, 12.0f))),
				PartyPackets.hudSignature(List.of(
						member(GOKU, "Goku", 1800.0f, 2000.0f, 12.0f),
						member(VEGETA, "Vegeta", 450.0f, 2000.0f, 14.0f))));
	}

	@Test
	void identityAndPresentationChangesAreExactNotBucketed() {
		PartyPackets.HudMember base = member(GOKU, "Goku", 1800.0f, 2000.0f, 12.0f);

		assertNotEquals(PartyPackets.hudSignature(List.of(base)),
				PartyPackets.hudSignature(List.of(member(VEGETA, "Goku", 1800.0f, 2000.0f, 12.0f))),
				"a different player behind the same row must re-send");

		assertNotEquals(PartyPackets.hudSignature(List.of(base)),
				PartyPackets.hudSignature(List.of(new PartyPackets.HudMember(GOKU, "Goku", 1800.0f, 2000.0f,
						500.0f, 1000.0f, true, 12.0f, 0.0D, 0.0D, 0.0D, false, 0xFF0000))),
				"an aura colour change is a real change");
	}

	@Test
	void markerPositionIsBucketedToWholeBlocks() {
		PartyPackets.HudMember atOrigin = new PartyPackets.HudMember(GOKU, "Goku", 1800.0f, 2000.0f,
				500.0f, 1000.0f, true, 12.0f, 10.2D, 64.0D, 10.2D, true, 0x4FC3FF);
		PartyPackets.HudMember nudged = new PartyPackets.HudMember(GOKU, "Goku", 1800.0f, 2000.0f,
				500.0f, 1000.0f, true, 12.0f, 10.4D, 64.0D, 10.4D, true, 0x4FC3FF);

		assertEquals(PartyPackets.hudSignature(List.of(atOrigin)),
				PartyPackets.hudSignature(List.of(nudged)),
				"sub-block marker jitter is not a visible change");

		PartyPackets.HudMember movedBlock = new PartyPackets.HudMember(GOKU, "Goku", 1800.0f, 2000.0f,
				500.0f, 1000.0f, true, 12.0f, 11.0D, 64.0D, 10.2D, true, 0x4FC3FF);
		assertNotEquals(PartyPackets.hudSignature(List.of(atOrigin)),
				PartyPackets.hudSignature(List.of(movedBlock)));
	}

	@Test
	void aDimensionChangeIsSentEvenWhenDistanceIsUnchanged() {
		PartyPackets.HudMember sameDimension = member(GOKU, "Goku", 1800.0f, 2000.0f, 12.0f);
		PartyPackets.HudMember otherDimension = new PartyPackets.HudMember(GOKU, "Goku", 1800.0f, 2000.0f,
				500.0f, 1000.0f, false, Float.MAX_VALUE, 0.0D, 0.0D, 0.0D, false, 0x4FC3FF);

		assertNotEquals(PartyPackets.hudSignature(List.of(sameDimension)),
				PartyPackets.hudSignature(List.of(otherDimension)));
	}
}
