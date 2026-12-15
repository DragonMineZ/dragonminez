package com.dragonminez.common.quest;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.dragonminez.common.diagnostics.JsonLoadReport;
import com.google.gson.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Repairs the obsolete snowy tag independently of default-file versions and filenames. */
public final class QuestBiomeTagMigration {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private QuestBiomeTagMigration() {}

    public static JsonObject read(Path file) throws IOException {
        String original = Files.readString(file, StandardCharsets.UTF_8);
        JsonObject root = GSON.fromJson(original, JsonObject.class);
        if (!normalize(root)) return root;
        Path temporary = null;
        try {
            Path backup = file.resolveSibling(file.getFileName() + ".snowy-biome.bak");
            for (int index = 1; Files.exists(backup); index++) {
                backup = file.resolveSibling(file.getFileName() + ".snowy-biome." + index + ".bak");
            }
            Files.writeString(backup, original, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            temporary = Files.createTempFile(file.toAbsolutePath().getParent(), "quest-biome-", ".tmp");
            Files.writeString(temporary, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
            if (!Files.readString(file, StandardCharsets.UTF_8).equals(original)) {
                throw new IOException("Quest was edited during biome-tag repair; original file retained");
            }
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            JsonLoadReport.update("quests", file.getFileName().toString(), "Corrected snowy biome tag; original backed up to " + backup.getFileName());
        } catch (IOException failure) {
            LogUtil.warn(Env.COMMON, "Could not persist snowy biome repair for '{}': {}", file, failure.toString());
            JsonLoadReport.error("quests", file.getFileName().toString(), "Snowy biome repaired in memory only: " + failure.getMessage());
        } finally {
            if (temporary != null) Files.deleteIfExists(temporary);
        }
        return root;
    }

    private static boolean normalize(JsonElement element) {
        boolean changed = false;
        if (element instanceof JsonObject object) {
            JsonElement type = object.get("type");
            JsonElement biome = object.get("biome");
            if (type != null && type.isJsonPrimitive() && "BIOME".equalsIgnoreCase(type.getAsString())
                    && biome != null && biome.isJsonPrimitive() && "#neoforge:is_snowy".equals(biome.getAsString())) {
                object.addProperty("biome", "#c:is_snowy");
                changed = true;
            }
            for (var entry : object.entrySet()) changed |= normalize(entry.getValue());
        } else if (element instanceof JsonArray array) {
            for (JsonElement child : array) changed |= normalize(child);
        }
        return changed;
    }
}
