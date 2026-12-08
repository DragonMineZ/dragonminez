package com.dragonminez.common.combat.logic.player;

import com.dragonminez.common.config.CombatConfig;
import com.dragonminez.common.combat.logic.player.TargetHelper.Relation;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure halves of the type-keyed relation lookup that replaced the per-candidate
 * registry walk + string allocation in {@link TargetHelper#getRelation} (issue
 * HexaHexes/dragonminez#97): the id-to-type view built once per config load, and the
 * Animal/Monster/other fallback precedence for teamless targets with no configured entry.
 *
 * <p>The builder is generic over the resolved type so these tests drive it with strings -
 * the production call site passes the entity-type registry resolver, whose only added
 * behaviour is dropping ids that parse to nothing (covered here via a resolver that
 * returns null).
 */
class TargetHelperRelationLookupTest {

	/** A resolver standing in for the registry: known ids resolve, "unknown:x" does not. */
	private static final Function<String, String> FAKE_RESOLVER =
			id -> id.startsWith("known:") ? id.substring("known:".length()) : null;

	private static CombatConfig configWith(Relation passives, Relation hostiles, Relation other) {
		return new CombatConfig() {
			@Override
			public Relation getPlayerRelationToPassives() {
				return passives;
			}

			@Override
			public Relation getPlayerRelationToHostiles() {
				return hostiles;
			}

			@Override
			public Relation getPlayerRelationToOther() {
				return other;
			}
		};
	}

	// --- buildTypeRelations: the id -> type view ---

	@Test
	void configuredIdsResolveToTheirTypesRelation() {
		Map<String, Relation> relations = Map.of("known:zombie", Relation.HOSTILE);
		Map<String, Relation> byType = TargetHelper.buildTypeRelations(relations, FAKE_RESOLVER);
		assertEquals(Map.of("zombie", Relation.HOSTILE), byType);
	}

	@Test
	void anIdThatResolvesToNothingIsDropped() {
		// The old per-target lookup could never match an id no registered entity carries -
		// the type-keyed view makes that explicit by leaving it out entirely.
		Map<String, Relation> relations = Map.of("unknown:ghost", Relation.HOSTILE);
		assertTrue(TargetHelper.buildTypeRelations(relations, FAKE_RESOLVER).isEmpty());
	}

	@Test
	void blankKeysAndNullRelationsAreDropped() {
		Map<String, Relation> relations = new LinkedHashMap<>();
		relations.put("", Relation.HOSTILE);
		relations.put("known:a", null);
		relations.put("known:b", Relation.NEUTRAL);

		Map<String, Relation> byType = TargetHelper.buildTypeRelations(relations, FAKE_RESOLVER);
		assertEquals(Map.of("b", Relation.NEUTRAL), byType);
	}

	@Test
	void twoIdsResolvingToTheSameTypeKeepTheLastConfiguredRelation() {
		// A Map<String, Relation> cannot hold duplicate keys, but two distinct ids can
		// resolve to one type (an alias). HashMap.put's last-wins matches what a reload of
		// the same config would do to either entry alone.
		Map<String, Relation> relations = new LinkedHashMap<>();
		relations.put("known:a", Relation.NEUTRAL);
		relations.put("known:b", Relation.HOSTILE);
		Function<String, String> aliasingResolver = id -> "shared-type";

		Map<String, Relation> byType = TargetHelper.buildTypeRelations(relations, aliasingResolver);
		assertEquals(1, byType.size());
		assertEquals(Relation.HOSTILE, byType.get("shared-type"));
	}

	@Test
	void anEmptyConfigProducesAnEmptyView() {
		assertTrue(TargetHelper.buildTypeRelations(Map.of(), FAKE_RESOLVER).isEmpty());
	}

	@Test
	void theViewIsANewMapNotTheConfiguredOne() {
		// The cache hands this map out on every lookup; it must be a private copy, so a
		// later mutation of the returned map (or of the view) cannot leak into the config.
		Map<String, Relation> relations = new HashMap<>();
		relations.put("known:a", Relation.HOSTILE);
		Map<String, Relation> view = TargetHelper.buildTypeRelations(relations, FAKE_RESOLVER);
		view.put("extra", Relation.NEUTRAL);
		assertEquals(1, relations.size());
	}

	// --- unteamedRelation: the Animal/Monster/other fallback ---

	@Test
	void anAnimalUsesThePassivesSetting() {
		CombatConfig config = configWith(Relation.NEUTRAL, Relation.HOSTILE, Relation.HOSTILE);
		assertEquals(Relation.NEUTRAL, TargetHelper.unteamedRelation(config, true, false));
	}

	@Test
	void aMonsterUsesTheHostilesSetting() {
		CombatConfig config = configWith(Relation.HOSTILE, Relation.NEUTRAL, Relation.NEUTRAL);
		assertEquals(Relation.NEUTRAL, TargetHelper.unteamedRelation(config, false, true));
	}

	@Test
	void anythingElseUsesTheOtherSetting() {
		CombatConfig config = configWith(Relation.HOSTILE, Relation.HOSTILE, Relation.FRIENDLY);
		assertEquals(Relation.FRIENDLY, TargetHelper.unteamedRelation(config, false, false));
	}

	@Test
	void animalPrecedesMonsterWhenBothMatch() {
		// Some modded animals extend Monster too; the passive relation is the one that
		// must win, matching the original if/else-if order.
		CombatConfig config = configWith(Relation.NEUTRAL, Relation.HOSTILE, Relation.HOSTILE);
		assertEquals(Relation.NEUTRAL, TargetHelper.unteamedRelation(config, true, true));
	}

	@Test
	void unsetSettingsFallBackToHostile() {
		CombatConfig config = configWith(null, null, null);
		assertEquals(Relation.HOSTILE, TargetHelper.unteamedRelation(config, true, false));
		assertEquals(Relation.HOSTILE, TargetHelper.unteamedRelation(config, false, true));
		assertEquals(Relation.HOSTILE, TargetHelper.unteamedRelation(config, false, false));
	}
}
