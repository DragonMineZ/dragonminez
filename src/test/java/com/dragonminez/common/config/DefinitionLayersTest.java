package com.dragonminez.common.config;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Precedence for the three places a raid or tournament definition can come from
 * (HexaHexes/dragonminez#37, #38). The in-game half of each gate - a pack shipping a definition
 * and it appearing after {@code /reload} - needs a running server; what is pinned here is the
 * merge itself, which is where the two issues disagree with each other.
 */
class DefinitionLayersTest {

	private static RaidDefinition raid(String label) {
		RaidDefinition definition = new RaidDefinition();
		definition.setDisplayName(label);
		return definition;
	}

	private static TournamentDefinition tournament(String label) {
		TournamentDefinition definition = new TournamentDefinition();
		definition.setDisplayName(label);
		return definition;
	}

	private static TournamentDefinition.RingOffset ring(int x, int y, int z) {
		TournamentDefinition.RingOffset offset = new TournamentDefinition.RingOffset();
		offset.setX(x);
		offset.setY(y);
		offset.setZ(z);
		return offset;
	}

	// --- #37: raids, datapack > file > code default ---------------------------

	@Test
	void raidPrecedenceIsCodeDefaultThenFileThenDatapack() {
		Map<String, RaidDefinition> codeDefault = new LinkedHashMap<>();
		codeDefault.put("all_three", raid("java default"));
		codeDefault.put("file_wins", raid("java default"));
		codeDefault.put("code_only", raid("java default"));

		Map<String, RaidDefinition> fileLayer = new LinkedHashMap<>();
		fileLayer.put("all_three", raid("config file"));
		fileLayer.put("file_wins", raid("config file"));
		fileLayer.put("file_only", raid("config file"));

		Map<String, RaidDefinition> datapackLayer = new LinkedHashMap<>();
		datapackLayer.put("all_three", raid("datapack"));

		Map<String, RaidDefinition> merged = DefinitionLayers.merge(codeDefault, fileLayer, datapackLayer);

		assertEquals("datapack", merged.get("all_three").getDisplayName(), "datapack must beat the file");
		assertEquals("config file", merged.get("file_wins").getDisplayName(), "file must beat the code default");
		assertEquals("java default", merged.get("code_only").getDisplayName(), "code default survives when nothing overrides it");
		assertEquals("config file", merged.get("file_only").getDisplayName(), "file-only ids are kept");
	}

	@Test
	void raidMergeIsAUnionAcrossIds() {
		Map<String, RaidDefinition> merged = DefinitionLayers.merge(
				Map.of("code", raid("code")),
				Map.of("file", raid("file")),
				Map.of("datapack", raid("datapack")));

		assertEquals(3, merged.size());
		assertNotNull(merged.get("code"));
		assertNotNull(merged.get("file"));
		assertNotNull(merged.get("datapack"));
	}

	@Test
	void legacyConfigOnlyRaidStillLoads() {
		// The acceptance gate's "config-file-only raid still loads" case: no datapack entry at all.
		Map<String, RaidDefinition> merged = DefinitionLayers.merge(
				Map.of(), Map.of("legacy", raid("config file")), Map.of());

		assertEquals(1, merged.size());
		assertEquals("config file", merged.get("legacy").getDisplayName());
	}

	@Test
	void emptyLayersProduceAnEmptyViewRatherThanNull() {
		Map<String, RaidDefinition> merged = DefinitionLayers.merge(Map.of(), Map.of(), Map.of());
		assertNotNull(merged);
		assertTrue(merged.isEmpty());
	}

	// --- #38: tournaments, config ring overlays the datapack definition ---------

	@Test
	void configRingCoordinateBeatsTheDatapackDefinition() {
		TournamentDefinition fromDatapack = tournament("pack tournament");
		fromDatapack.setRing(ring(1, 2, 3));
		TournamentDefinition fromFile = tournament("auto-written default");
		fromFile.setRing(ring(7, 8, 9));

		Map<String, TournamentDefinition> merged = DefinitionLayers.overlayRing(
				Map.of(), Map.of("baba", fromFile), Map.of("baba", fromDatapack));

		TournamentDefinition result = merged.get("baba");
		assertNotNull(result);
		assertEquals("pack tournament", result.getDisplayName(), "the pack supplies the definition");
		assertNotNull(result.getRing(), "a measured ring must survive");
		assertEquals(7, result.getRing().x(), "the config-side coordinate is the write-back target");
		assertEquals(8, result.getRing().y());
		assertEquals(9, result.getRing().z());
	}

	@Test
	void datapackRingSurvivesWhenTheConfigFileHasNoMeasuredOffset() {
		TournamentDefinition fromDatapack = tournament("pack tournament");
		fromDatapack.setRing(ring(4, 5, 6));
		TournamentDefinition fromFile = tournament("auto-written default");
		fromFile.setRing(new TournamentDefinition.RingOffset()); // present but not explicit

		Map<String, TournamentDefinition> merged = DefinitionLayers.overlayRing(
				Map.of(), Map.of("cell", fromFile), Map.of("cell", fromDatapack));

		TournamentDefinition result = merged.get("cell");
		assertEquals("pack tournament", result.getDisplayName());
		assertEquals(4, result.getRing().x(), "an empty config ring must not clobber the pack's");
	}

	@Test
	void tournamentWithoutAConfigFileKeepsTheDatapackRing() {
		TournamentDefinition fromDatapack = tournament("pack tournament");
		fromDatapack.setRing(ring(10, 20, 30));

		Map<String, TournamentDefinition> merged = DefinitionLayers.overlayRing(
				Map.of(), Map.of(), Map.of("custom", fromDatapack));

		TournamentDefinition result = merged.get("custom");
		assertNotNull(result);
		assertEquals(10, result.getRing().x());
	}

	@Test
	void configOnlyAndCodeOnlyTournamentsPassThrough() {
		TournamentDefinition codeOnly = tournament("java default");
		TournamentDefinition fileOnly = tournament("config file");

		Map<String, TournamentDefinition> merged = DefinitionLayers.overlayRing(
				Map.of("code_only", codeOnly),
				Map.of("file_only", fileOnly),
				Map.of());

		assertSame(codeOnly, merged.get("code_only"), "legacy code defaults stay reachable");
		assertSame(fileOnly, merged.get("file_only"), "legacy config-only tournaments stay reachable");
		assertNull(merged.get("pack_only"));
	}

	@Test
	void packTournamentWithoutAnyConfigLayersIsStillPublished() {
		TournamentDefinition fromDatapack = tournament("pack tournament");
		fromDatapack.setRing(ring(1, 1, 1));

		Map<String, TournamentDefinition> merged = DefinitionLayers.overlayRing(
				Map.of(), Map.of(), Map.of("new_pack_tournament", fromDatapack));

		assertEquals("pack tournament", merged.get("new_pack_tournament").getDisplayName());
	}
}
