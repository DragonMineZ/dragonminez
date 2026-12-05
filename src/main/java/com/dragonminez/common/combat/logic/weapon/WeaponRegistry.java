package com.dragonminez.common.combat.logic.weapon;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.dragonminez.common.combat.util.CompressionHelper;
import com.dragonminez.common.combat.weapon.AttributesContainer;
import com.dragonminez.common.combat.weapon.WeaponAttributes;
import com.dragonminez.common.combat.weapon.WeaponAttributesHelper;
import com.dragonminez.common.config.ConfigManager;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class WeaponRegistry {
    /**
     * Published as whole immutable snapshots: these are read from the render thread (tooltip,
     * held-item layer) while {@code loadAttributes} rewrites them on the server thread during
     * {@code /reload}, and in singleplayer that is three threads over one HashMap.
     */
    public static volatile Map<ResourceLocation, WeaponAttributes> registrations = Collections.emptyMap();
    public static volatile Map<ResourceLocation, AttributesContainer> containers = Collections.emptyMap();
    /** Snapshot for the same reason; see {@link #buildAnimationCache}. */
    public static volatile Set<String> VALID_ANIMATIONS = Collections.emptySet();
    static FriendlyByteBuf encodedRegistrations = new FriendlyByteBuf(Unpooled.buffer());

    public static void register(ResourceLocation itemId, WeaponAttributes attributes) {
        Map<ResourceLocation, WeaponAttributes> copy = new HashMap<>(registrations);
        copy.put(itemId, attributes);
        registrations = Collections.unmodifiableMap(copy);
    }

    private static void putContainer(ResourceLocation itemId, AttributesContainer container) {
        Map<ResourceLocation, AttributesContainer> copy = new HashMap<>(containers);
        copy.put(itemId, container);
        containers = Collections.unmodifiableMap(copy);
    }

    private static void clearSnapshots() {
        registrations = Collections.emptyMap();
        containers = Collections.emptyMap();
    }

    public static WeaponAttributes getAttributes(ItemStack itemStack) {
        if (itemStack == null) return null;
        if (itemStack.isEmpty()) return getAttributes(ResourceLocation.parse("minecraft:air"));

        var inStackAttributes = WeaponAttributesHelper.getContainerFromNBT(itemStack);
        if (inStackAttributes != null) {
            if (inStackAttributes.attributes() != null) {
                if (inStackAttributes.parent() == null) {
                    return inStackAttributes.attributes();
                } else {
                    var parentAttributes = getAttributes(parseId(inStackAttributes.parent()));
                    if (parentAttributes != null) {
                        return WeaponAttributesHelper.override(parentAttributes, inStackAttributes.attributes());
                    }
                }
            } else {
                if (inStackAttributes.parent() != null) return getAttributes(parseId(inStackAttributes.parent()));
            }
        }

        var itemId = ForgeRegistries.ITEMS.getKey(itemStack.getItem());
        if (itemId != null) return getAttributes(itemId);
        return null;
    }

    public static WeaponAttributes getAttributes(ResourceLocation itemId) {
        if (itemId == null) return null;
        return registrations.get(itemId);
    }

    private static ResourceLocation parseId(String id) {
        if (id == null) return null;
        var parsed = ResourceLocation.tryParse(id.trim().toLowerCase(Locale.ROOT));
        if (parsed == null) LogUtil.warn(Env.COMMON, "Skipping invalid weapon attribute ResourceLocation: " + id);
        return parsed;
    }

    public static void resolveAndRegisterAttributes(ResourceLocation itemId, AttributesContainer container) {
        var resolved = resolveAttributes(itemId, container, new HashSet<>());
        if (resolved != null) register(itemId, resolved);
    }

    private static WeaponAttributes resolveAttributes(ResourceLocation itemId, AttributesContainer container, Set<ResourceLocation> visiting) {
        if (container == null) return null;
        if (container.parent() == null) return container.attributes();

        var parentId = parseId(container.parent());
        if (parentId == null) return container.attributes();
        if (itemId != null) visiting.add(itemId);

        var parentAttributes = getAttributes(parentId);
        if (parentAttributes == null && !visiting.contains(parentId)) {
            var parentContainer = containers.get(parentId);
            if (parentContainer != null) {
                parentAttributes = resolveAttributes(parentId, parentContainer, visiting);
                if (parentAttributes != null) register(parentId, parentAttributes);
            }
        }

        if (parentAttributes == null) return null;

        if (container.attributes() == null) return parentAttributes;
        return WeaponAttributesHelper.override(parentAttributes, container.attributes());
    }

    public static void buildAnimationCache(ResourceManager resourceManager) {
        Set<String> animations = new HashSet<>();
        var resources = resourceManager.listResources("animations", id -> id.getPath().endsWith(".json"));

        for (var entry : resources.entrySet()) {
            try {
                String jsonContent = new String(entry.getValue().open().readAllBytes(), StandardCharsets.UTF_8);
                JsonObject root = JsonParser.parseString(jsonContent).getAsJsonObject();

                if (root.has("animations")) {
                    JsonObject animationsObject = root.getAsJsonObject("animations");
                    for (String animName : animationsObject.keySet()) animations.add(animName);
                }
            } catch (Exception e) {
                LogUtil.error(Env.COMMON, "Failed to cache animations from: " + entry.getKey(), e);
            }
        }
        // One assignment at the end: readers iterating the old snapshot mid-reload used to hit
        // ConcurrentModificationException instead of just seeing slightly stale data.
        VALID_ANIMATIONS = Collections.unmodifiableSet(animations);
        LogUtil.info(Env.COMMON, "Cached " + VALID_ANIMATIONS.size() + " valid animations for fuzzy matching.");
    }

    public static void loadAttributes(ResourceManager resourceManager) {
        buildAnimationCache(resourceManager);

        clearSnapshots();

        var resources = resourceManager.listResources("weapon_attributes", id -> id.getPath().endsWith(".json"));
        for (var entry : resources.entrySet()) {
            var id = entry.getKey();
            var resource = entry.getValue();
            try {
                String jsonContent = new String(resource.open().readAllBytes(), StandardCharsets.UTF_8);
                jsonContent = jsonContent.replace("\"bettercombat:", "\"dragonminez:");

                JsonObject root = JsonParser.parseString(jsonContent).getAsJsonObject();
                if (root.has("attributes")) {
                    JsonObject attributes = root.getAsJsonObject("attributes");
                    if (attributes.has("attacks")) {
                        JsonArray attacks = attributes.getAsJsonArray("attacks");
                        for (JsonElement attackElem : attacks) {
                            JsonObject attack = attackElem.getAsJsonObject();
                            if (attack.has("animation")) {
                                String anim = attack.get("animation").getAsString();
                                attack.addProperty("animation", getClosestAnimation(anim));
                            }
                        }
                    }
                }

                var reader = new JsonReader(new StringReader(root.toString()));
                var container = WeaponAttributesHelper.decode(reader);
                if (container != null) {
                    var rawPath = id.getPath().substring("weapon_attributes/".length(), id.getPath().length() - ".json".length());
                    var itemId = parseId(id.getNamespace() + ":" + rawPath);
                    if (itemId != null) putContainer(itemId, container);
                }
            } catch (Exception e) {
                LogUtil.error(Env.COMMON, "Failed to load weapon attributes from: " + id, e);
            }
        }

        for (var entry : containers.entrySet()) resolveAndRegisterAttributes(entry.getKey(), entry.getValue());

        if (!Boolean.FALSE.equals(ConfigManager.getCombatConfig().getFallbackCompatibilityEnabled())) WeaponAttributesFallback.initialize();
        encodeRegistry();
    }

    public static String getClosestAnimation(String input) {
        if (VALID_ANIMATIONS.contains(input)) return input;

        String cleanInput = input.replace("dragonminez:", "")
                .replace("bettercombat:", "")
                .replace("combat.", "");

        String closest = input;
        int minDistance = Integer.MAX_VALUE;

        for (String validAnim : VALID_ANIMATIONS) {
            String cleanValid = validAnim.replace("combat.", "");
            int distance = calculateLevenshteinDistance(cleanInput, cleanValid);
            if (distance == 0) return validAnim;
            if (distance < minDistance) {
                minDistance = distance;
                closest = validAnim;
            }
        }

        return closest;
    }

    private static int calculateLevenshteinDistance(String x, String y) {
        int[][] dp = new int[x.length() + 1][y.length() + 1];
        for (int i = 0; i <= x.length(); i++) {
            for (int j = 0; j <= y.length(); j++) {
                if (i == 0) dp[i][j] = j;
                else if (j == 0) dp[i][j] = i;
                else {
                    int cost = (x.charAt(i - 1) == y.charAt(j - 1)) ? 0 : 1;
                    dp[i][j] = Math.min(Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost);
                }
            }
        }
        return dp[x.length()][y.length()];
    }

    public static void encodeRegistry() {
        var gson = new Gson();
        String json = gson.toJson(registrations);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());

        if (ConfigManager.getCombatConfig().getWeaponRegistryCompression()) {
            buffer.writeBoolean(true);
            var compressedJson = CompressionHelper.gzipCompress(json);
            if (compressedJson == null) {
                LogUtil.error(Env.COMMON, "Weapon Attribute registry compression failed!");
                return;
            }
            List<String> chunks = splitToChunks(compressedJson);
            buffer.writeInt(chunks.size());
            for (String chunk : chunks) buffer.writeUtf(chunk, chunk.length() * 2 + 10);
            LogUtil.info(Env.COMMON, "Encoded and compressed Weapon Attribute registry into " + chunks.size() + " chunks");
        } else {
            buffer.writeBoolean(false);
            List<String> chunks = splitToChunks(json);
            buffer.writeInt(chunks.size());
            for (String chunk : chunks) buffer.writeUtf(chunk, chunk.length() * 2 + 10);
            LogUtil.info(Env.COMMON, "Encoded Weapon Attribute registry into " + chunks.size() + " chunks");
        }
        encodedRegistrations = buffer;
    }

    public static void decodeRegistry(String json) {
        if (ConfigManager.getCombatConfig().getWeaponRegistryLogging()) LogUtil.info(Env.COMMON, "Weapon Attribute registry received: " + json);

        var gson = new Gson();
        Type mapType = new TypeToken<Map<String, WeaponAttributes>>() {}.getType();
        Map<String, WeaponAttributes> readRegistrations = gson.fromJson(json, mapType);
        Map<ResourceLocation, WeaponAttributes> newRegistrations = new HashMap<>();

        readRegistrations.forEach((key, value) -> newRegistrations.put(ResourceLocation.parse(key), value));
        registrations = Collections.unmodifiableMap(newRegistrations);
    }

    public static FriendlyByteBuf getEncodedRegistry() {
        return encodedRegistrations;
    }

    private static List<String> splitToChunks(String string) {
        int chunkSize = 20000;
        List<String> chunks = new ArrayList<>();
        int length = string.length();
        for (int i = 0; i < length; i += chunkSize) chunks.add(string.substring(i, Math.min(length, i + chunkSize)));
        return chunks;
    }
}