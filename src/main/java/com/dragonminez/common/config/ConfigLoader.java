package com.dragonminez.common.config;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.dragonminez.common.diagnostics.JsonLoadReport;
import com.dragonminez.common.diagnostics.JsonSchema;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import lombok.AllArgsConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

@AllArgsConstructor
public class ConfigLoader {
	private final Gson gson;

	public <T> T loadConfig(Path path, Class<T> clazz) throws IOException {
		try {
			String content = Files.readString(path, StandardCharsets.UTF_8);
			JsonElement tree = gson.fromJson(content, JsonElement.class);
			if (tree != null && tree.isJsonObject() && !isAboutToBeRegenerated(tree.getAsJsonObject())) {
				JsonSchema.check("config", path.getFileName().toString(), "", tree.getAsJsonObject(), clazz);
			}
			return gson.fromJson(tree, clazz);
		} catch (JsonSyntaxException e) {
			throw new IOException("Invalid JSON syntax in file: " + path.getFileName(), e);
		} catch (Exception e) {
			throw new IOException("Failed to parse config file: " + path.getFileName(), e);
		}
	}

	private static boolean isAboutToBeRegenerated(JsonObject tree) {
		JsonElement version = tree.get("configVersion");
		return version != null && version.isJsonPrimitive() && ConfigManager.isOutdated(version.getAsString());
	}

	public void saveConfig(Path path, Object config) throws IOException {
		writeAtomic(path, gson.toJson(config));
	}

	/**
	 * Temp-then-move: the old truncate-then-write left a crash-truncated file that
	 * loadAndValidate then reported as malformed on every load, forever. Same pattern as
	 * QuestUpgrader.writeJson.
	 */
	public static void writeAtomic(Path path, String content) throws IOException {
		Path absolute = path.toAbsolutePath();
		Path dir = absolute.getParent();
		Files.createDirectories(dir);
		Path temp = Files.createTempFile(dir, absolute.getFileName().toString() + ".", ".tmp");
		try {
			Files.writeString(temp, content, StandardCharsets.UTF_8);
			try {
				Files.move(temp, absolute, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	public Map<String, FormConfig> loadRaceForms(String raceName, Path formsPath) throws IOException {
		Map<String, FormConfig> forms = new HashMap<>();

		if (!Files.exists(formsPath)) {
			return forms;
		}

		try (var stream = Files.list(formsPath)) {
			stream.filter(path -> path.toString().endsWith(".json"))
					.filter(path -> !path.getFileName().toString().toLowerCase().startsWith("old_"))
					.sorted(Comparator.comparing(path -> path.getFileName().toString()))
					.forEach(formFile -> {
						try {
							FormConfig formConfig = loadConfig(formFile, FormConfig.class);
							if (formConfig == null) {
								LogUtil.error(Env.COMMON, "Form file '{}' is empty or null.", formFile.getFileName());
								return;
							}

							String groupName = formConfig.getGroupName();
							if (groupName != null && !groupName.isEmpty()) {
								forms.put(groupName.toLowerCase(), formConfig);
								LogUtil.info(Env.COMMON, "Form group '{}' loaded for race '{}'", groupName, raceName);
							}
						} catch (IOException e) {
							LogUtil.error(Env.COMMON, "Error loading form file '{}' for race '{}': {}", formFile.getFileName(), raceName, e.getMessage());
							JsonLoadReport.error("config", "races/" + raceName + "/forms/" + formFile.getFileName(),
									"Malformed form JSON, file skipped: " + JsonLoadReport.rootCause(e));
						}
					});
		}

		return forms;
	}

	public Map<String, FormConfig> loadStackForms(Path formsPath) throws IOException {
		Map<String, FormConfig> forms = new HashMap<>();

		if (!Files.exists(formsPath)) {
			return forms;
		}

		try (var stream = Files.list(formsPath)) {
			stream.filter(path -> path.toString().endsWith(".json"))
					.filter(path -> !path.getFileName().toString().toLowerCase().startsWith("old_"))
					.sorted(Comparator.comparing(path -> path.getFileName().toString()))
					.forEach(formFile -> {
						try {
							FormConfig formConfig = loadConfig(formFile, FormConfig.class);
							if (formConfig == null) return;

							String groupName = formConfig.getGroupName();
							if (groupName != null && !groupName.isEmpty()) {
								forms.put(groupName.toLowerCase(), formConfig);
								LogUtil.info(Env.COMMON, "Form group '{}' loaded for stack forms", groupName);
							}
						} catch (IOException e) {
							LogUtil.error(Env.COMMON, "Error loading stack form file '{}': {}", formFile.getFileName(), e.getMessage());
							JsonLoadReport.error("config", "forms/" + formFile.getFileName(),
									"Malformed stack-form JSON, file skipped: " + JsonLoadReport.rootCause(e));
						}
					});
		}

		return forms;
	}

	public void saveDefaultFromTemplate(Path target, String templateName) {
		try (var inputStream = getClass().getResourceAsStream("/assets/dragonminez/config_defaults/" + templateName)) {
			if (inputStream != null) {
				Files.copy(inputStream, target);
				LogUtil.info(Env.COMMON, "Created default config from template: {}", templateName);
			} else {
				LogUtil.error(Env.COMMON, "Template not found: {}", templateName);
			}
		} catch (IOException e) {
			LogUtil.error(Env.COMMON, "Could not copy default config: {}", e.getMessage());
		}
	}

	public boolean hasExistingFiles(Path directory) throws IOException {
		if (!Files.exists(directory)) {
			return false;
		}

		try (var stream = Files.list(directory)) {
			return stream.anyMatch(path -> path.toString().endsWith(".json"));
		}
	}
}