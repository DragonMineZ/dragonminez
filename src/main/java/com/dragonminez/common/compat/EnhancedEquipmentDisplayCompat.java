package com.dragonminez.common.compat;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;

/**
 * Enhanced Equipment Display interop seam (compatibility with {@code enhancedequipmentdisplay}).
 *
 * <p>EED draws the weapons, tools and shields a player carries from its own placement engine, and
 * it forwards that layer onto DragonMineZ's geo model like any other third-party layer. DragonMineZ
 * draws the same weapons itself in {@code DMZRacePartsLayer}, so without a yield the sword on your
 * back appears twice.
 *
 * <p>EED's {@code enhancedequipmentdisplay:hidden} item tag cannot express this from our side:
 * {@code VisualConfig.groupFor} resolves integration categories (Tacz, Better Combat, Epic Fight
 * and Native) <em>before</em> it calls {@code ItemClassifier.classify}, and {@code classify} is the
 * only place that tag is read. EED's native categories bind {@code sword} to {@code SwordItem.class}
 * via {@code NativeCategories.KINDS}, which every DragonMineZ weapon extends, so a
 * {@code kind:sword} integration group always matches first and the tag is never reached.
 *
 * <p>Yielding instead means EED owns body display whenever it is present, which keeps each weapon
 * on screen exactly once. Note this covers the normal render path only: EED skips rendering the
 * local player in first person unless its own {@code renderSelfInFirstPerson} profile flag is set,
 * so DragonMineZ keeps drawing the sheathed katana there.
 */
public final class EnhancedEquipmentDisplayCompat {
	public static final String MOD_ID = "enhancedequipmentdisplay";
	private static final String OFF_HAND_SHIELD = "com.alfr3xd.enhancedequipmentdisplay.client.render.OffHandShield";

	private static Boolean loaded;
	private static boolean shieldHelperResolved;
	private static Method ridesOnBackMethod;

	private EnhancedEquipmentDisplayCompat() {}

	public static boolean isLoaded() {
		if (loaded == null) {
			loaded = ModList.get().isLoaded(MOD_ID);
			if (loaded) {
				LogUtil.info(Env.CLIENT, "Enhanced Equipment Display found: yielding body weapon renders to it");
			}
		}
		return loaded;
	}

	/**
	 * Whether Enhanced Equipment Display has taken this off-hand item onto the player's back.
	 *
	 * <p>When it has, EED renders the shield as body equipment itself, so DragonMineZ must not also
	 * draw it in the hand or the player ends up with a shield in each place. The reverse matters too:
	 * if EED has {@code shieldOnBack} turned off this returns {@code false} and the shield stays in
	 * the hand exactly as it does without EED installed.
	 *
	 * <p>Read reflectively, matching how {@link BetterCombatCompat} treats Better Combat's registry,
	 * so no compile dependency is added. Anything unexpected degrades to {@code false}, which is
	 * DragonMineZ's behaviour when EED is absent.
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
}
