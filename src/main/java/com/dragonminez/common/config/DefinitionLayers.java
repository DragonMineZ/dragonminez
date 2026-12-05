package com.dragonminez.common.config;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Layering rules for the definitions that can arrive from three places - the Java defaults,
 * the config folder, and a datapack - kept as pure functions so the precedence is unit-testable
 * without a resource manager (HexaHexes/dragonminez#37 and #38).
 *
 * <p>Both layers treat an id as the filename with {@code .json} stripped, which is what the
 * config folder already uses, so a datapack file and a config file with the same name are the
 * same entry.
 */
public final class DefinitionLayers {

	private DefinitionLayers() {
	}

	/**
	 * Union of the three layers with later layers winning per id:
	 * <b>code default < file < datapack</b>.
	 *
	 * <p>The code-default layer is normally folded into the file layer already - the config
	 * loader writes a missing file from the default - so it only contributes where that write
	 * or read failed, which is exactly when a third layer is worth keeping.
	 */
	public static <T> Map<String, T> merge(Map<String, T> codeDefaults, Map<String, T> fileLayer, Map<String, T> datapackLayer) {
		Map<String, T> merged = new LinkedHashMap<>();
		if (codeDefaults != null) merged.putAll(codeDefaults);
		if (fileLayer != null) merged.putAll(fileLayer);
		if (datapackLayer != null) merged.putAll(datapackLayer);
		return merged;
	}

	/**
	 * Tournaments invert the raid rule: the <b>datapack supplies the definition</b> and the
	 * config file contributes its ring. The ring is the one value written back to disk
	 * ({@code ConfigManager.saveTournamentRing}), so a measured coordinate has to survive a pack
	 * that ships the same tournament - and it must not be clobbered by the auto-written default
	 * file that exists purely because the config folder was initialised once.
	 *
	 * <p>Ids present in only one layer pass through untouched. The datapack object is reused as
	 * the result (ring aside it is authoritative), so it may be mutated in place; the layers are
	 * re-read on every reload, so nothing is shared across reloads.
	 */
	public static Map<String, TournamentDefinition> overlayRing(
			Map<String, TournamentDefinition> codeDefaults,
			Map<String, TournamentDefinition> fileLayer,
			Map<String, TournamentDefinition> datapackLayer) {
		Map<String, TournamentDefinition> merged = merge(codeDefaults, fileLayer, datapackLayer);
		if (datapackLayer == null || fileLayer == null) return merged;

		for (Map.Entry<String, TournamentDefinition> entry : datapackLayer.entrySet()) {
			TournamentDefinition fromFile = fileLayer.get(entry.getKey());
			if (fromFile == null || fromFile.getRing() == null) continue;
			if (fromFile.getRing().isExplicit()) entry.getValue().setRing(fromFile.getRing());
		}
		return merged;
	}
}
