package com.dragonminez.common.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GeneralServerConfigTest {
	@Test
	void newServerConfigKeepsTheOneMillionStatCap() {
		assertEquals(1_000_000, new GeneralServerConfig().getGameplay().getMaxValue());
	}
    @Test
    void wideAndExistingConfiguredCapsArePreserved() {
        var gson = new com.google.gson.Gson();
        var wide = gson.fromJson("{\"gameplay\":{\"maxValue\":10000000000}}", GeneralServerConfig.class);
        assertEquals(Integer.MAX_VALUE, wide.getGameplay().getMaxValue());
        assertEquals(10_000_000_000L, com.google.gson.JsonParser.parseString(gson.toJson(wide))
                .getAsJsonObject().getAsJsonObject("gameplay").get("maxValue").getAsLong());
        var configured = gson.fromJson("{\"gameplay\":{\"maxValue\":25000}}", GeneralServerConfig.class);
        assertEquals(25000, configured.getGameplay().getMaxValue());
    }
    @Test
    void nullStatCapUsesTheOriginalDefault() {
        var config = new com.google.gson.Gson().fromJson("{\"gameplay\":{\"maxValue\":null}}", GeneralServerConfig.class);
        assertEquals(1_000_000, config.getGameplay().getMaxValue());
    }
}
