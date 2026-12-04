package com.dragonminez.common.compat;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.dragonminez.common.init.MainItems;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.dragonminez.common.stats.character.Status;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Enhanced Equipment Display interop seam (compatibility with {@code enhancedequipmentdisplay}).
 *
 * <p>EED draws the weapons, tools and shields a player carries on their body from its own placement
 * engine, and it forwards that layer onto DragonMineZ's geo model like any other third-party layer.
 * DragonMineZ draws the same weapons itself, so anything left to both appears twice.
 *
 * <h2>Why we blacklist rather than hand body display over</h2>
 *
 * <p>Handing it over was the first attempt and it loses a feature: {@code BraveSwordRenderer} and
 * {@code PowerPoleRenderer} hide the {@code cubretodo} sheath/holster bone every time the *item* is
 * drawn, so an EED body render of those two shows a bare blade and a bare pole with no scabbard,
 * and drops the empty-sheath-while-drawn state that {@code DMZRacePartsLayer} exists to draw. The
 * Power Pole can additionally telescope because it reads the static
 * {@code DMZPlayerItemInHandLayer.renderingAttackProgress} left behind by the last hand render. So
 * DragonMineZ keeps these four and EED stands down for them.
 *
 * <h2>Why the {@code enhancedequipmentdisplay:hidden} tag cannot express this</h2>
 *
 * <p>{@code VisualConfig.groupFor} resolves integration categories (Tacz, Better Combat, Epic Fight
 * and Native) <em>before</em> it calls {@code ItemClassifier.classify}, and {@code classify} is the
 * only place that tag is read. EED's native categories bind {@code sword} to {@code SwordItem.class}
 * via {@code NativeCategories.KINDS}, which every DragonMineZ weapon extends, so a
 * {@code kind:sword} integration group always matches first and the tag is never reached.
 *
 * <p>The blacklist, by contrast, is consulted by {@code PlacementEngine} <em>before</em> it ever
 * calls {@code groupFor}, so it beats that ordering. It is a public field on EED's config rather
 * than something a datapack can set, hence the reflective access below - matching how
 * {@link BetterCombatCompat} treats Better Combat's registry. Nothing here is a compile dependency,
 * and every path degrades to DragonMineZ's behaviour without EED.
 */
public final class EnhancedEquipmentDisplayCompat {
	public static final String MOD_ID = "enhancedequipmentdisplay";

	private static final String REMOTE_VISUAL_CONFIGS =
			"com.alfr3xd.enhancedequipmentdisplay.client.RemoteVisualConfigs";
	private static final String VISUAL_CONFIG =
			"com.alfr3xd.enhancedequipmentdisplay.client.config.VisualConfig";
	private static final String OFF_HAND_SHIELD =
			"com.alfr3xd.enhancedequipmentdisplay.client.render.OffHandShield";

	/**
	 * The DragonMineZ weapons whose back render is stateful - sheathed on the back, unsheathed in
	 * hand - and so cannot be reproduced by EED drawing the plain item.
	 */
	private static final List<RegistryObject<SwordItem>> SELF_RENDERED_BODY_WEAPONS = List.of(
			MainItems.KATANA_YAJIROBE, MainItems.Z_SWORD, MainItems.BRAVE_SWORD, MainItems.POWER_POLE);

	private static Boolean loaded;

	private static boolean shieldHelperResolved;
	private static Method ridesOnBackMethod;

	private static boolean bodyApiResolved;
	private static Method forEntityMethod;
	private static Method markDirtyMethod;
	private static Field blacklistField;
	private static String[] bodyWeaponIds;
	private static boolean announcedBlacklist;
	/** Reconciles are logged once regardless of outcome - an empty result is itself the finding. */
	private static boolean loggedReconcile;
	/** description id -> registry id, built once from the item registry. */
	private static Map<String, String> descriptionToRegistry;
	private static String katanaId;

	private EnhancedEquipmentDisplayCompat() {}

	public static boolean isLoaded() {
		if (loaded == null) {
			loaded = ModList.get().isLoaded(MOD_ID);
			if (loaded) {
				LogUtil.info(Env.CLIENT,
						"Enhanced Equipment Display found: taking DragonMineZ's sheathed weapons out of its body display");
			}
		}
		return loaded;
	}

	/**
	 * Keeps DragonMineZ's own sheathed back weapons out of Enhanced Equipment Display's body
	 * display, so each of them is drawn once - by us, with its scabbard.
	 *
	 * <p>The claim is permanent and scoped to the items: {@link #bodyWeaponIds()} are added the
	 * moment EED is seen and never taken back. The earlier, slot-scoped version claimed only what
	 * DragonMineZ was drawing at that instant and released the id whenever the draw set lost it,
	 * and every way it lost one handed EED a weapon it cannot render correctly - a bare blade for
	 * {@code brave_sword} and {@code power_pole}, whose renderers hide the {@code cubretodo}
	 * sheath, and EED's own placement for the rest. Not drawing one ourselves means nobody draws
	 * it; it has never meant EED does.
	 *
	 * <p>Call this before third-party layers run, since EED caches its placement list and would
	 * otherwise reuse one computed before the ids were added; {@code markDirty} bumps the revision
	 * that cache is keyed on, but only fires when something was actually added.
	 *
	 * @param player the player being rendered, may be {@code null}
	 */
	@SuppressWarnings("unchecked")
	public static void hideOurBodyWeapons(LivingEntity player) {
		if (player == null || !isLoaded()) return;
		if (!bodyApiResolved) resolveBodyApi();
		if (forEntityMethod == null || blacklistField == null) return;

		try {
			// forEntity falls through to forPlayer for players, so this is the same instance
			// PlacementEngine will look at, including the per-player config of remote players.
			Object config = forEntityMethod.invoke(null, player);
			if (config == null) return;

			Object raw = blacklistField.get(config);
			if (!(raw instanceof List)) return;

			List<String> blacklist = (List<String>) raw;
			List<String> rendered = renderedBodyWeapons(player);
			boolean mutated = false;

			// Claimed by item, never by slot. The slot-scoped version dropped an id the moment
			// the draw set lost it, and there are several ways to lose one: the two-slot back
			// cap (pole in hand plus a Brave Sword plus a Z Sword - the Z Sword fell out and EED
			// drew it), a two-handed main hand with the weapon in the off hand, the hip count
			// reaching zero while a copy sits in a hand. Every one of those handed EED a render
			// it gets wrong. These four are ours outright: if we have no slot for one, nobody
			// draws it.
			for (String id : bodyWeaponIds()) {
				if (blacklist.contains(id)) continue;
				blacklist.add(id);
				mutated = true;
			}

			if (mutated && markDirtyMethod != null) markDirtyMethod.invoke(null);

			if (!loggedReconcile) {
				loggedReconcile = true;
				LogUtil.info(Env.CLIENT, "EED reconcile: DragonMineZ draws {}, blacklist now {}",
						rendered, blacklist);
			}

			// The claim is permanent, so this no longer waits on a mutation: the announce fires
			// the first time we are drawing something, whenever that is.
			if (!rendered.isEmpty() && !announcedBlacklist) {
				announcedBlacklist = true;
				LogUtil.info(Env.CLIENT, "Enhanced Equipment Display is off the slots DragonMineZ draws: {}",
						String.join(", ", rendered));
			}
		} catch (Throwable failure) {
			// Degrade to the duplicate render rather than to an exception every frame.
			blacklistField = null;
			LogUtil.warn(Env.CLIENT, "Could not blacklist DragonMineZ weapons in Enhanced Equipment Display: {}",
					failure.toString());
		}
	}

	/**
	 * The ids DragonMineZ is drawing on this player's body at this moment.
	 *
	 * <p>Diagnostic only - it feeds the reconcile log. The blacklist itself is claimed by item
	 * rather than by slot (see {@link #hideOurBodyWeapons}); the slot-scoped version this replaces
	 * dropped an id whenever the two-slot draw set lost it, and EED drew the weapon itself every
	 * time that happened.
	 */
	private static List<String> renderedBodyWeapons(LivingEntity player) {
		List<String> rendered = new ArrayList<>(4);

		StatsData data = StatsProvider.get(StatsCapability.INSTANCE, player).orElse(null);
		if (data == null || data.getStatus() == null) return rendered;

		Status status = data.getStatus();
		if (status.getKatanaCount() > 0 && katanaId() != null) rendered.add(katanaId());

		for (String stored : status.getBackWeapons()) {
			if (stored == null || stored.isEmpty()) continue;
			rendered.add(toRegistryId(stored));
		}

		return rendered;
	}

	/**
	 * Maps a stored back-weapon id to the registry id EED keys its blacklist by.
	 *
	 * <p>Not a prefix strip: {@code Status} stores {@code getDescriptionId()}, which is a
	 * <em>translation</em> key - DragonMineZ's weapons come out as
	 * {@code item.dragonminez.brave_sword}, with dots, while the registry id is
	 * {@code dragonminez:brave_sword}. Stripping {@code item.} once produced
	 * {@code dragonminez.brave_sword}, still no match, and EED kept drawing the weapon - which is
	 * what the second, sheath-less Brave Sword in game was. Resolving through the item registry
	 * cannot go wrong because it uses the same lookup EED does.
	 */
	private static String toRegistryId(String stored) {
		if (descriptionToRegistry == null) {
			Map<String, String> mapping = new HashMap<>();
			for (RegistryObject<SwordItem> entry : SELF_RENDERED_BODY_WEAPONS) {
				if (!entry.isPresent()) continue;
				Item item = entry.get();
				ResourceLocation key = ForgeRegistries.ITEMS.getKey(item);
				if (key != null) mapping.put(item.getDescriptionId(), key.toString());
			}
			descriptionToRegistry = mapping;
		}
		String registryId = descriptionToRegistry.get(stored);
		return registryId != null ? registryId : stored;
	}

	/** The Yajirobe katana's registry id, resolved once. */
	private static String katanaId() {
		if (katanaId == null && MainItems.KATANA_YAJIROBE.isPresent()) {
			var key = ForgeRegistries.ITEMS.getKey(MainItems.KATANA_YAJIROBE.get());
			if (key != null) katanaId = key.toString();
		}
		return katanaId;
	}

	/**
	 * Whether Enhanced Equipment Display has taken this off-hand item onto the player's back.
	 *
	 * <p>When it has, EED renders the shield as body equipment itself, so DragonMineZ must not also
	 * draw it in the hand or the player ends up with a shield in each place. The reverse matters too:
	 * if EED has {@code shieldOnBack} turned off this returns {@code false} and the shield stays in
	 * the hand exactly as it does without EED installed.
	 *
	 * <p>Read reflectively so no compile dependency is added. Anything unexpected degrades to
	 * {@code false}, which is DragonMineZ's behaviour when EED is absent.
	 *
	 * @param entity the player holding the item, may be {@code null}
	 * @param stack  the off-hand stack, may be {@code null} or empty
	 */
	public static boolean ridesOnBack(LivingEntity entity, ItemStack stack) {
		if (entity == null || stack == null || stack.isEmpty() || !isLoaded()) return false;

		if (!shieldHelperResolved) {
			shieldHelperResolved = true;
			try {
				Class<?> helper = Class.forName(OFF_HAND_SHIELD);
				ridesOnBackMethod = helper.getMethod("ridesOnBack", LivingEntity.class, ItemStack.class);
			} catch (Throwable failure) {
				LogUtil.warn(Env.CLIENT,
						"Could not read Enhanced Equipment Display's off-hand shield state ({}); a shield will be drawn in the hand as well as on the back",
						failure.toString());
			}
		}
		if (ridesOnBackMethod == null) return false;

		try {
			return Boolean.TRUE.equals(ridesOnBackMethod.invoke(null, entity, stack));
		} catch (Throwable failure) {
			return false;
		}
	}

	/**
	 * Resolves EED's config accessors once. Method lookup is by name rather than by descriptor so
	 * nothing here depends on Minecraft class names surviving the mapping shift, and
	 * {@code blacklist} is resolved as a public field rather than by its generic type.
	 */
	private static void resolveBodyApi() {
		bodyApiResolved = true;
		try {
			Class<?> remote = Class.forName(REMOTE_VISUAL_CONFIGS);
			for (Method method : remote.getMethods()) {
				if (method.getName().equals("forEntity") && method.getParameterCount() == 1) {
					forEntityMethod = method;
					break;
				}
			}

			Class<?> visualConfig = Class.forName(VISUAL_CONFIG);
			blacklistField = visualConfig.getField("blacklist");
			for (Method method : visualConfig.getMethods()) {
				if (method.getName().equals("markDirty") && method.getParameterCount() == 0) {
					markDirtyMethod = method;
					break;
				}
			}
		} catch (Throwable failure) {
			blacklistField = null;
			LogUtil.warn(Env.CLIENT,
					"Enhanced Equipment Display's config API was not found ({}); it will draw DragonMineZ's back weapons as well as DragonMineZ",
					failure.toString());
		}
	}

	/** The registry ids of {@link #SELF_RENDERED_BODY_WEAPONS}, resolved once against the item registry. */
	private static String[] bodyWeaponIds() {
		if (bodyWeaponIds != null) return bodyWeaponIds;

		List<String> ids = new ArrayList<>(SELF_RENDERED_BODY_WEAPONS.size());
		for (RegistryObject<SwordItem> item : SELF_RENDERED_BODY_WEAPONS) {
			if (!item.isPresent()) continue;
			var key = ForgeRegistries.ITEMS.getKey(item.get());
			if (key != null) ids.add(key.toString());
		}
		bodyWeaponIds = ids.toArray(new String[0]);
		return bodyWeaponIds;
	}
}
