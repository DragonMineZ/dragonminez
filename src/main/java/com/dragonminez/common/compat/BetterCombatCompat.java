package com.dragonminez.common.compat;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

/**
 * Better Combat interop seam (compatibility with {@code bettercombat}).
 *
 * <p>DragonMineZ and Better Combat ship the same melee engine lineage, so
 * loading both used to be impossible: the entry class refused to start,
 * and even past that check the two mods' mixins collide ({@code
 * PlayerMixin} and {@code PlayerEntityMixin} redirect the same
 * {@code Player#attack} instructions, and both merge identically-named
 * duck members into {@code Player}/{@code Minecraft}/{@code ItemStack}).
 * The coexistence changes move DragonMineZ's hooks off the shared
 * instructions and prefix the shared member names; this class provides
 * the runtime policy on top of that.</p>
 *
 * <p>Policy when Better Combat is loaded: Better Combat owns weapon
 * melee (left-click input, combos, hitboxes, swing animation) and
 * DragonMineZ yields its own takeover for held items, while empty-hand
 * combat - ki weapons, fists, form combos - stays on DragonMineZ's
 * pipeline because Better Combat has no concept of it. Damage always
 * remains DragonMineZ's ({@code StatsData} via {@code LivingHurtEvent}),
 * so stat progression is unchanged.</p>
 *
 * <p>Defensive by design, matching {@link WorldGuardCompat}: only the
 * mod list is consulted, never Better Combat's classes, so this seam
 * cannot fail when the mod is absent and adds no compile dependency.</p>
 */
public final class BetterCombatCompat {

	private BetterCombatCompat() {
	}

	/** Whether Better Combat is present in this launch's mod list. */
	public static boolean isLoaded() {
		return ModList.get().isLoaded("bettercombat");
	}

	/**
	 * Whether Better Combat owns the next melee swing: the mod is loaded
	 * and the player actually holds an item. An empty main hand is never
	 * yielded - ki weapons, fists and form combos are DragonMineZ-only.
	 *
	 * @param player the attacking player, may be {@code null}
	 * @return {@code true} when DragonMineZ must stand down for this swing
	 */
	public static boolean drivesMelee(Player player) {
		return isLoaded() && player != null && !player.getMainHandItem().isEmpty();
	}
}
