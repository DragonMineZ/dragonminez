package com.dragonminez.common.network;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Decompression runs on the server thread for inbound payloads, so the size cap (#10) is
 * the difference between a rejected packet and an OOM'd server.
 */
class CompressionUtilTest {

	@Test
	void roundTripsNormalPayload() {
		String json = "{\"key\":\"value\",\"n\":42}";
		assertEquals(json, CompressionUtil.decompress(CompressionUtil.compress(json)));
	}

	@Test
	void treatsNullAndEmptyAsEmptyString() {
		assertEquals("", CompressionUtil.decompress(null));
		assertEquals("", CompressionUtil.decompress(new byte[0]));
	}

	@Test
	void rejectsGarbageThatIsNotGzip() {
		byte[] garbage = {1, 2, 3, 4, 5, 6, 7, 8};
		assertThrows(RuntimeException.class, () -> CompressionUtil.decompress(garbage));
	}

	@Test
	void boundsDecompressedSizeInsteadOfExpandingWithoutLimit() {
		// ~40 KB on the wire, ~40 MB expanded: this must fail with the size error rather
		// than materialising the whole expansion.
		byte[] bomb = CompressionUtil.compress("a".repeat(40 * 1024 * 1024));
		assertTrue(bomb.length < 1024 * 1024, "bomb should be small on the wire, was " + bomb.length);

		IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
				() -> CompressionUtil.decompress(bomb));
		assertTrue(e.getMessage().contains("exceeded"), e.getMessage());
	}
}
