package com.dragonminez.common.init.item.consumables;

import com.dragonminez.common.init.MainSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SenzuBeanItem extends FoodItem {

	public enum SenzuType {
		ALL(true, true, true),
		HEALTH(true, false, false),
		KI(false, true, false),
		STAMINA(false, false, true);

		private final boolean health;
		private final boolean ki;
		private final boolean stamina;

		SenzuType(boolean health, boolean ki, boolean stamina) {
			this.health = health;
			this.ki = ki;
			this.stamina = stamina;
		}

		public boolean restoresHealth() { return health; }
		public boolean restoresKi() { return ki; }
		public boolean restoresStamina() { return stamina; }
	}

	private static final List<SenzuBeanItem> ALL = new ArrayList<>();

	private final SenzuType senzuType;

	public SenzuBeanItem(SenzuType senzuType) {
		super(20, 0.0f, 16);
		this.senzuType = senzuType;
		ALL.add(this);
	}

	public SenzuType getSenzuType() {
		return senzuType;
	}

	public static List<SenzuBeanItem> all() {
		return Collections.unmodifiableList(ALL);
	}

	@Override
	public SoundEvent getEatingSound() {
		return SoundEvents.EMPTY;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
		level.playSound(null, entity, MainSounds.SENZU_BEAN.get(), entity.getSoundSource(), 1.0F, 1.0F);
		return super.finishUsingItem(stack, level, entity);
	}
}
