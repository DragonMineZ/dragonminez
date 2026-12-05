package com.dragonminez.common.config;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The half of the #37/#38 acceptance gate that can be proven without a running server: a pack
 * shipping {@code data/mypack/raids/hard_mode.json} must produce a definition under that id.
 * The in-game halves (it appears after /reload, the raid spawns) still need a real server.
 *
 * <p>{@link DatapackDefinitions} lives outside {@link ConfigManager} precisely so this is
 * possible: ConfigManager's static initializer resolves FML paths and cannot run here.
 */
class DatapackDefinitionsTest {

	private static final PackResources PACK = new PackResources() {
		@Override
		public IoSupplier<InputStream> getRootResource(String... elements) {
			return null;
		}

		@Override
		public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
			return null;
		}

		@Override
		public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
		}

		@Override
		public Set<String> getNamespaces(PackType type) {
			return Set.of("mypack");
		}

		@Override
		public <T> T getMetadataSection(MetadataSectionSerializer<T> deserializer) {
			return null;
		}

		@Override
		public String packId() {
			return "unit-test-pack";
		}

		@Override
		public void close() {
		}
	};

	/** Serves exactly the resources handed in, applying the filter the way a real pack would. */
	private static ResourceManager managerOf(Map<ResourceLocation, String> jsonPerLocation) {
		Map<ResourceLocation, Resource> resources = new LinkedHashMap<>();
		jsonPerLocation.forEach((location, json) ->
				resources.put(location, new Resource(PACK,
						() -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)))));

		return new ResourceManager() {
			@Override
			public Set<String> getNamespaces() {
				return Set.of("mypack");
			}

			@Override
			public Optional<Resource> getResource(ResourceLocation location) {
				return Optional.ofNullable(resources.get(location));
			}

			@Override
			public List<Resource> getResourceStack(ResourceLocation location) {
				return List.of();
			}

			@Override
			public Map<ResourceLocation, Resource> listResources(String path, Predicate<ResourceLocation> filter) {
				Map<ResourceLocation, Resource> found = new LinkedHashMap<>();
				resources.forEach((location, resource) -> {
					if (location.getPath().startsWith(path + "/") && filter.test(location)) found.put(location, resource);
				});
				return found;
			}

			@Override
			public Map<ResourceLocation, List<Resource>> listResourceStacks(String path, Predicate<ResourceLocation> filter) {
				return Map.of();
			}

			@Override
			public Stream<PackResources> listPacks() {
				return Stream.of(PACK);
			}
		};
	}

	private static ResourceLocation location(String path) {
		return ResourceLocation.fromNamespaceAndPath("mypack", path);
	}

	@Test
	void packShippedRaidIsReadUnderItsFilename() {
		ResourceManager manager = managerOf(Map.of(
				location("raids/hard_mode.json"), "{\"displayName\":\"Hard Mode\",\"activationRadius\":96.0}"));

		Map<String, RaidDefinition> raids = DatapackDefinitions.read(manager, "raids", RaidDefinition.class);

		assertEquals(Set.of("hard_mode"), raids.keySet(), "the id is the filename minus .json");
		assertEquals("Hard Mode", raids.get("hard_mode").getDisplayName());
		assertEquals(96.0, raids.get("hard_mode").getActivationRadius(), 0.0);
	}

	@Test
	void packShippedTournamentIsReadUnderItsFilename() {
		ResourceManager manager = managerOf(Map.of(
				location("tournaments/gate_check.json"), "{\"displayName\":\"Gate Check\",\"ring\":{\"x\":7,\"y\":8,\"z\":9}}"));

		Map<String, TournamentDefinition> tournaments = DatapackDefinitions.read(manager, "tournaments", TournamentDefinition.class);

		assertEquals(Set.of("gate_check"), tournaments.keySet());
		TournamentDefinition definition = tournaments.get("gate_check");
		assertNotNull(definition);
		assertEquals("Gate Check", definition.getDisplayName());
		assertNotNull(definition.getRing());
		assertEquals(7, definition.getRing().x(), "the ring survives decoding - that is what the overlay then layers");
	}

	@Test
	void foldersAreScopedSoRaidAndTournamentIdentitiesDoNotMix() {
		ResourceManager manager = managerOf(Map.of(
				location("raids/hard_mode.json"), "{\"displayName\":\"Raid\"}",
				location("tournaments/other.json"), "{\"displayName\":\"Tournament\"}"));

		assertEquals(Set.of("hard_mode"), DatapackDefinitions.read(manager, "raids", RaidDefinition.class).keySet());
		assertEquals(Set.of("other"), DatapackDefinitions.read(manager, "tournaments", TournamentDefinition.class).keySet());
	}

	@Test
	void malformedJsonIsSkippedInsteadOfFailingTheWholeReload() {
		ResourceManager manager = managerOf(Map.of(
				location("raids/broken.json"), "{\"displayName\": ",
				location("raids/good.json"), "{\"displayName\":\"Good\"}"));

		Map<String, RaidDefinition> raids = assertDoesNotThrow(
				() -> DatapackDefinitions.read(manager, "raids", RaidDefinition.class));

		assertFalse(raids.containsKey("broken"), "the broken entry is dropped");
		assertTrue(raids.containsKey("good"), "one bad pack must not take the rest down with it");
	}

	@Test
	void emptyOrNullBodiesAreIgnored() {
		ResourceManager manager = managerOf(Map.of(
				location("raids/null_body.json"), "null",
				location("raids/empty_object.json"), "{}"));

		Map<String, RaidDefinition> raids = DatapackDefinitions.read(manager, "raids", RaidDefinition.class);

		assertFalse(raids.containsKey("null_body"));
		assertTrue(raids.containsKey("empty_object"), "an empty object is a valid, if boring, definition");
	}

	@Test
	void definitionsNestedBelowTheFolderAreRejected() {
		// data/mypack/raids/sub/x.json would key as "sub/x" and never match a config filename.
		ResourceManager manager = managerOf(Map.of(
				location("raids/sub/nested.json"), "{\"displayName\":\"Nested\"}",
				location("raids/flat.json"), "{\"displayName\":\"Flat\"}"));

		Map<String, RaidDefinition> raids = DatapackDefinitions.read(manager, "raids", RaidDefinition.class);

		assertEquals(Set.of("flat"), raids.keySet());
	}

	@Test
	void nonJsonResourcesAreNotPickedUp() {
		ResourceManager manager = managerOf(Map.of(
				location("raids/notes.txt"), "just text",
				location("raids/real.json"), "{\"displayName\":\"Real\"}"));

		Map<String, RaidDefinition> raids = DatapackDefinitions.read(manager, "raids", RaidDefinition.class);

		assertEquals(Set.of("real"), raids.keySet());
	}

	// --- forms: data/<ns>/forms/<race>/<group>.json ---------------------------

	@Test
	void formFilesSplitIntoRaceAndGroupKeys() {
		// Uppercase is not representable here: ResourceLocation rejects any path outside
		// [a-z0-9/._-], so a pack physically cannot ship forms/Saiyan/SSJ.json.
		ResourceManager manager = managerOf(Map.of(
				location("forms/saiyan/ssj.json"), "{\"groupName\":\"ssj\"}",
				location("forms/stack/oozaru_crown.json"), "{\"groupName\":\"oozaru_crown\"}"));

		DatapackDefinitions.FormPacks packs = DatapackDefinitions.readForms(manager);

		assertEquals(Set.of("saiyan"), packs.byRace().keySet());
		assertEquals(Set.of("ssj"), packs.byRace().get("saiyan").keySet());
		assertEquals("ssj", packs.byRace().get("saiyan").get("ssj").getGroupName());
	}

	@Test
	void stackFormsLandInTheStackLayerRatherThanARace() {
		ResourceManager manager = managerOf(Map.of(
				location("forms/stack/kaioken_crown.json"), "{\"groupName\":\"kaioken_crown\"}",
				location("forms/human/oozaru.json"), "{\"groupName\":\"oozaru\"}"));

		DatapackDefinitions.FormPacks packs = DatapackDefinitions.readForms(manager);

		assertEquals(Set.of("kaioken_crown"), packs.stack().keySet(), "'stack' is the reserved race slot");
		assertEquals(Set.of("human"), packs.byRace().keySet(), "a real race never becomes the stack layer");
		assertTrue(packs.stack().containsKey("kaioken_crown"));
		assertFalse(packs.byRace().containsKey("stack"));
	}

	@Test
	void formFilesAtTheWrongDepthAreRejected() {
		ResourceManager manager = managerOf(Map.of(
				location("forms/shallow.json"), "{\"groupName\":\"shallow\"}",
				location("forms/too/deep/nested.json"), "{\"groupName\":\"nested\"}",
				location("forms/good/race.json"), "{\"groupName\":\"good\"}"));

		DatapackDefinitions.FormPacks packs = DatapackDefinitions.readForms(manager);

		// forms/<race>/<group>.json -> the race segment is the key, not the group name.
		assertEquals(Set.of("good"), packs.byRace().keySet(), "exactly two segments are accepted");
		assertTrue(packs.stack().isEmpty());
	}

	@Test
	void malformedFormIsSkippedWithoutDroppingTheRest() {
		ResourceManager manager = managerOf(Map.of(
				location("forms/human/broken.json"), "{\"groupName\": ",
				location("forms/human/good.json"), "{\"groupName\":\"good\"}"));

		DatapackDefinitions.FormPacks packs = assertDoesNotThrow(() -> DatapackDefinitions.readForms(manager));

		assertEquals(Set.of("good"), packs.byRace().get("human").keySet());
	}

	// --- #40: techniques, one folder per kind ---------------------------------

	@Test
	void techniqueEntriesAreReadOutOfTheirOwnFolder() {
		ResourceManager manager = managerOf(Map.of(
				location("techniques/ki/wave.json"), "{\"damageMultiplier\":3.0}",
				location("techniques/strike/meteor.json"), "{\"cooldownTicks\":42}",
				location("techniques/evasion/somedodge.json"), "{\"cooldownTicks\":7}"));

		Map<String, TechniqueConfig.TechniqueTypeConfig> ki = DatapackDefinitions.read(
				manager, "techniques/ki", TechniqueConfig.TechniqueTypeConfig.class);
		Map<String, TechniqueConfig.StrikeAttackConfig> strike = DatapackDefinitions.read(
				manager, "techniques/strike", TechniqueConfig.StrikeAttackConfig.class);
		Map<String, TechniqueConfig.EvasionAttackConfig> evasion = DatapackDefinitions.read(
				manager, "techniques/evasion", TechniqueConfig.EvasionAttackConfig.class);

		assertEquals(Set.of("wave"), ki.keySet(), "the id is the filename, keyed by type");
		assertEquals(3.0, ki.get("wave").getDamageMultiplier(), 0.0);
		assertEquals(Set.of("meteor"), strike.keySet());
		assertEquals(42, strike.get("meteor").getCooldownTicks());
		assertEquals(Set.of("somedodge"), evasion.keySet());
		assertEquals(7, evasion.get("somedodge").getCooldownTicks());
	}

	@Test
	void techniqueFoldersDoNotBleedIntoEachOther() {
		ResourceManager manager = managerOf(Map.of(
				location("techniques/ki/wave.json"), "{\"damageMultiplier\":3.0}",
				location("techniques/strike/meteor.json"), "{\"cooldownTicks\":42}"));

		Map<String, TechniqueConfig.TechniqueTypeConfig> ki = DatapackDefinitions.read(
				manager, "techniques/ki", TechniqueConfig.TechniqueTypeConfig.class);
		Map<String, TechniqueConfig.StrikeAttackConfig> strike = DatapackDefinitions.read(
				manager, "techniques/strike", TechniqueConfig.StrikeAttackConfig.class);

		assertFalse(ki.containsKey("meteor"), "a strike id must not appear in the ki layer");
		assertFalse(strike.containsKey("wave"), "a ki type must not appear in the strike layer");
	}
}
