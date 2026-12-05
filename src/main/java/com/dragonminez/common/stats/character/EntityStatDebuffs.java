package com.dragonminez.common.stats.character;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class EntityStatDebuffs {

	private EntityStatDebuffs() {}

	public static final Set<String> SUPPORTED = Set.of(
			SecondaryStatEffects.STR,
			SecondaryStatEffects.PWR,
			SecondaryStatEffects.DEF,
			SecondaryStatEffects.HP_REGEN
	);

	public static boolean isSupported(String stat) {
		return stat != null && SUPPORTED.contains(stat.toUpperCase());
	}

	/**
	 * Keys are built once per distinct stat rather than per call. {@code stat} is a method
	 * parameter, so javac cannot fold {@code "dmz_debuff_" + stat + "_factor"} into a constant
	 * - it allocated a StringBuilder and a String on every damage and heal event, up to four
	 * times per event, for entities that have never had a debuff (issue #70).
	 */
	private static final Map<String, String[]> KEYS = new ConcurrentHashMap<>();

	private static String[] keys(String stat) {
		return KEYS.computeIfAbsent(stat, key -> new String[]{
				"dmz_debuff_" + key + "_factor", "dmz_debuff_" + key + "_until"});
	}

	static String factorKey(String stat) { return keys(stat)[0]; }
	static String untilKey(String stat) { return keys(stat)[1]; }

	public static void applyDebuff(LivingEntity entity, String stat, double factor, int durationTicks) {
		if (entity == null || entity.level().isClientSide) return;
		if (stat == null || factor >= 0.0 || durationTicks <= 0) return;
		String key = stat.toUpperCase();
		if (!SUPPORTED.contains(key)) return;

		CompoundTag data = entity.getPersistentData();
		long now = entity.level().getGameTime();
		boolean active = data.getLong(untilKey(key)) > now;

		if (!active || Math.abs(factor) >= Math.abs(data.getDouble(factorKey(key)))) data.putDouble(factorKey(key), factor);
		long newUntil = now + durationTicks;
		data.putLong(untilKey(key), active ? Math.max(data.getLong(untilKey(key)), newUntil) : newUntil);
	}

	public static double getMultiplier(LivingEntity entity, String stat) {
		if (entity == null || stat == null) return 1.0;
		String key = stat.toUpperCase();
		CompoundTag data = entity.getPersistentData();
		if (data.getLong(untilKey(key)) <= entity.level().getGameTime()) return 1.0;
		return Math.max(0.0, 1.0 + data.getDouble(factorKey(key)));
	}

	public static boolean hasDebuff(LivingEntity entity, String stat) {
		if (entity == null || stat == null) return false;
		return entity.getPersistentData().getLong(untilKey(stat.toUpperCase())) > entity.level().getGameTime();
	}
}
