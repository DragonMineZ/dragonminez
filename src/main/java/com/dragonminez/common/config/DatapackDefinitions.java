package com.dragonminez.common.config;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.dragonminez.common.diagnostics.JsonLoadReport;
import com.google.gson.Gson;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads raid and tournament definitions out of a datapack: {@code data/<namespace>/<folder>/
 * <id>.json}, one file per entry, in the same shape the config folder already uses
 * (id == filename minus {@code .json}), so both layers collide on the same key.
 *
 * <p>Deliberately a standalone class rather than methods on {@link ConfigManager}: that class
 * resolves its config paths from {@code FMLPaths} in a static initializer, which needs FML's
 * launcher context and therefore cannot initialize in a plain unit-test JVM.
 *
 * <p>Definitions from a pack are accepted as-is with no {@code configVersion} gating - a pack
 * is an explicit, versioned-by-the-pack artifact, unlike a config file that has to survive a
 * mod upgrade. Malformed entries are skipped and reported instead of failing the reload: a
 * broken pack must not take the server's own definitions down with it.
 *
 * @see DefinitionLayers for how the result is combined with the other two layers
 */
public final class DatapackDefinitions {

	private static final Gson GSON = new Gson();

	private DatapackDefinitions() {
	}

	public static <T> Map<String, T> read(ResourceManager resourceManager, String folder, Class<T> type) {
		Map<String, T> loaded = new LinkedHashMap<>();
		var resources = resourceManager.listResources(folder, id -> id.getPath().endsWith(".json"));
		for (var entry : resources.entrySet()) {
			String path = entry.getKey().getPath();
			String fileName = path.substring(folder.length() + 1);
			String id = fileName.substring(0, fileName.length() - ".json".length());
			if (id.isEmpty() || id.indexOf('/') >= 0) {
				LogUtil.warn(Env.COMMON, "Ignoring {}: definitions must sit flat at data/<namespace>/{}/<id>.json",
						entry.getKey(), folder);
				continue;
			}

			try (var reader = new InputStreamReader(entry.getValue().open(), StandardCharsets.UTF_8)) {
				T definition = GSON.fromJson(reader, type);
				if (definition == null) continue;
				if (loaded.containsKey(id)) LogUtil.warn(Env.COMMON, "Two packs define {} '{}'; the later one wins", folder, id);
				loaded.put(id, definition);
			} catch (Exception e) {
				LogUtil.error(Env.COMMON, "Could not read datapack definition '{}': {}", entry.getKey(), e.getMessage());
				JsonLoadReport.error("datapack", folder + "/" + fileName,
						"Malformed JSON: " + JsonLoadReport.rootCause(e) + " - this definition was skipped");
			}
		}
		return loaded;
	}
}
