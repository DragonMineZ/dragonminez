package com.dragonminez.common.combat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class HealContext {
	private static boolean allyTechniqueHeal;
	private static Entity allyHealer;
	private static boolean systemHeal;
	private static boolean passiveHealingBonusSuppressed;

	private HealContext() {
	}

	public static void asAllyHeal(Entity healer, LivingEntity target, Runnable heal) {
		boolean fromAlly = healer instanceof Player && healer != target;
		allyTechniqueHeal = fromAlly;
		allyHealer = fromAlly ? healer : null;
		try {
			heal.run();
		} finally {
			allyTechniqueHeal = false;
			allyHealer = null;
		}
	}

	public static void asSystemHeal(Runnable heal) {
		boolean previous = systemHeal;
		systemHeal = true;
		try {
			heal.run();
		} finally {
			systemHeal = previous;
		}
	}

	public static Entity getAllyHealer() {
		return allyHealer;
	}

	public static boolean isAllyTechniqueHeal() {
		return allyTechniqueHeal;
	}

	public static boolean isSystemHeal() {
		return systemHeal;
	}

	/**
	 * Runs a heal that must not also trigger the passive healing bonus (regen pulses, senzu,
	 * medi-ant), restoring the flag even when the heal throws.
	 *
	 * <p>This used to be a {@code public static boolean} toggled on three straight-line paths,
	 * so one throwing heal handler suppressed the bonus server-wide until restart; it lives here
	 * next to the two sibling scopes, which already did exactly this.
	 */
	public static void suppressPassiveHealingBonus(Runnable heal) {
		boolean previous = passiveHealingBonusSuppressed;
		passiveHealingBonusSuppressed = true;
		try {
			heal.run();
		} finally {
			passiveHealingBonusSuppressed = previous;
		}
	}

	public static boolean isPassiveHealingBonusSuppressed() {
		return passiveHealingBonusSuppressed;
	}
}
