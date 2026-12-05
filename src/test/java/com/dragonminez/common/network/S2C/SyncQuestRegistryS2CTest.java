package com.dragonminez.common.network.S2C;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * The quest registry packet is serialised and deflated at {@code BEST_COMPRESSION} from ~236 KB
 * of quest source, so it must be built once per registry load rather than per joining player
 * (and twice per join when structure hints resolve late) — issue HexaHexes/dragonminez#76.
 */
class SyncQuestRegistryS2CTest {

	@AfterEach
	void reset() {
		SyncQuestRegistryS2C.invalidateCache();
	}

	@Test
	void theBuiltPacketIsReusedUntilTheRegistryReloads() {
		SyncQuestRegistryS2C.invalidateCache();

		SyncQuestRegistryS2C first = SyncQuestRegistryS2C.fromRegistry();
		assertNotNull(first, "the registry should serialise without error");
		assertSame(first, SyncQuestRegistryS2C.fromRegistry(),
				"subsequent joins must reuse the payload, not rebuild and re-deflate it");

		SyncQuestRegistryS2C.invalidateCache();
		assertNotSame(first, SyncQuestRegistryS2C.fromRegistry(),
				"QuestRegistry.loadAll must drop the payload so new quests reach clients");
	}
}
