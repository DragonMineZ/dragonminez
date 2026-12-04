package com.dragonminez.common.compat;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.dragonminez.Reference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.ModList;

/**
 * Better Combat interop seam (compatibility with {@code bettercombat}).
 *
 * <p>DragonMineZ and Better Combat share two contracts that used to fight
 * each other:</p>
 *
 * <ul>
 *   <li><b>The {@code weapon_attributes} datapack.</b> Both engines load
 *       {@code data/<namespace>/weapon_attributes/*.json}, but they read
 *       different things out of it: DragonMineZ reads stats and its GeckoLib
 *       animation ids ({@code combat.*}), Better Combat reads them as
 *       playerAnimator animation ids ({@code bettercombat:*}). A
 *       DragonMineZ animation id in Better Combat's registry is unresolvable
 *       and used to NPE inside {@code playAttackAnimation}. The vanilla
 *       weapon files therefore name the Better Combat preset as their
 *       {@code parent} - DragonMineZ's own loader rewrites
 *       {@code "bettercombat:} to {@code "dragonminez:} on read
 *       ({@code WeaponRegistry.loadAttributes}), so each engine resolves the
 *       parent it expects from the same file.</li>
 *   <li><b>The shared player pipeline.</b> Better Combat claims any item it
 *       has attributes for, so DragonMineZ's own items must be excluded from
 *       its registry (done once at server start, below) - otherwise Better
 *       Combat takes the swing, cannot animate it, and DragonMineZ's own
 *       pipeline never sees the click.</li>
 * </ul>
 *
 * <p>Defensive by design, matching {@link WorldGuardCompat}: only the mod
 * list and reflective access to Better Combat's public static registry are
 * used, so this seam degrades to a no-op when Better Combat is absent or
 * moves its internals. No compile dependency is added.</p>
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BetterCombatCompat {

	private static final String BC_REGISTRY = "net.bettercombat.logic.WeaponRegistry";
	private static final String DMZ_NAMESPACE = "dragonminez";

	private BetterCombatCompat() {
	}

	/** Whether Better Combat is present in this launch's mod list. */
	public static boolean isLoaded() {
		return ModList.get().isLoaded("bettercombat");
	}

	/**
	 * Whether Better Combat owns the next melee swing: the mod is loaded and
	 * the player holds an item that is <em>not</em> DragonMineZ's. DragonMineZ
	 * items stay on DragonMineZ's pipeline - their animations are GeckoLib,
	 * not playerAnimator - and once {@link #onServerStarted(ServerStartedEvent)}
	 * has dropped them from Better Combat's registry, Better Combat has no
	 * attributes for them either, so it never claims the swing. The outcome
	 * is therefore independent of mixin apply order. An empty main hand is
	 * never yielded: ki weapons, fists and form combos are DragonMineZ-only.
	 *
	 * @param player the attacking player, may be {@code null}
	 * @return {@code true} when DragonMineZ must stand down for this swing
	 */
	public static boolean drivesMelee(Player player) {
		if (!isLoaded() || player == null) {
			return false;
		}
		ItemStack stack = player.getMainHandItem();
		if (stack.isEmpty()) {
			return false;
		}
		ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return itemId == null || !DMZ_NAMESPACE.equals(itemId.getNamespace());
	}

	/**
	 * Drops DragonMineZ's items from Better Combat's weapon registry, once,
	 * after Better Combat has finished loading it (its own server-started
	 * listener runs at normal priority; this one runs last). Better Combat
	 * registers every namespace's {@code weapon_attributes} files, so without
	 * this it would claim DragonMineZ weapons it cannot animate, and its
	 * left-click takeover would race DragonMineZ's own. The encoded registry
	 * is re-built afterwards because clients receive that cached encoding at
	 * login.
	 */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onServerStarted(ServerStartedEvent event) {
		if (!isLoaded()) {
			return;
		}
		try {
			Class<?> registry = Class.forName(BC_REGISTRY);
			int removed = excludeDmzItems(registry, "registrations");
			removed += excludeDmzItems(registry, "containers");
			if (removed > 0) {
				Method reencode = registry.getMethod("encodeRegistry");
				reencode.invoke(null);
				LogUtil.info(Env.SERVER,
						"Excluded {} DragonMineZ item(s) from Better Combat's weapon registry", removed);
			}
		} catch (ReflectiveOperationException | RuntimeException failure) {
			LogUtil.error(Env.SERVER,
					"Could not exclude DragonMineZ items from Better Combat's weapon registry", failure);
		}
	}

	private static int excludeDmzItems(Class<?> registry, String fieldName) throws ReflectiveOperationException {
		Field field = registry.getDeclaredField(fieldName);
		field.setAccessible(true);
		Object value = field.get(null);
		if (!(value instanceof Map<?, ?> map)) {
			return 0;
		}
		int before = map.size();
		map.keySet().removeIf(id -> id instanceof ResourceLocation rl && DMZ_NAMESPACE.equals(rl.getNamespace()));
		return before - map.size();
	}
}
