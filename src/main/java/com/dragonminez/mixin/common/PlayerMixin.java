package com.dragonminez.mixin.common;

import com.dragonminez.Reference;
import com.dragonminez.common.compat.BetterCombatCompat;
import com.dragonminez.common.combat.logic.player.PlayerAttackHelper;
import com.dragonminez.common.combat.logic.player.PlayerAttackProperties;
import com.dragonminez.common.combat.player.AttackHand;
import com.dragonminez.common.combat.util.Player_DMZ;
// import net.bettercombat.logic.PlayerAttackHelper;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsProvider;

@Mixin(Player.class)
public abstract class PlayerMixin implements Player_DMZ, PlayerAttackProperties {
	@Unique
	private int dragonminez$comboCount = 0;
	@Unique
	private ItemStack dragonminez$breakCandidate = null;
	@Unique
	private int dragonminez$critTick = -1;
	@Unique
	private boolean dragonminez$critActive = false;

	@Override
	public int dragonminez$getComboCount() {
		return this.dragonminez$comboCount;
	}

	@Override
	public void dragonminez$setComboCount(int comboCount) {
		this.dragonminez$comboCount = comboCount;
	}

	@ModifyVariable(method = "attack", at = @At("STORE"), ordinal = 0)
	private float dragonminez$floorAttackDamageForDmz(float attackDamage) {
		if (attackDamage > 0.0F) return attackDamage;
		Player self = (Player) (Object) this;
		boolean created = StatsProvider.get(StatsCapability.INSTANCE, self)
				.map(data -> data.getStatus().isHasCreatedCharacter())
				.orElse(false);
		return created ? 0.1F : attackDamage;
	}

	@Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"))
	private int dragonminez$suppressDamageIndicatorParticles(ServerLevel level, ParticleOptions particle, double x, double y, double z, int count, double xDist, double yDist, double zDist, double speed) {
		if (particle == ParticleTypes.DAMAGE_INDICATOR) return 0;
		return level.sendParticles(particle, x, y, z, count, xDist, yDist, zDist, speed);
	}

	/**
	 * Resolves the stack DragonMineZ's combo currently fights with - the
	 * off-hand weapon during an off-hand combo, otherwise the received
	 * vanilla stack. Mirrors the old {@code getMainHandItem} redirect.
	 */
	@Unique
	private ItemStack dragonminez$resolveAttackStack(ItemStack fallback) {
		if (this.dragonminez$comboCount < 0) return fallback;
		Player self = (Player) (Object) this;
		AttackHand hand = PlayerAttackHelper.getCurrentAttack(self, this.dragonminez$comboCount);
		return hand == null ? fallback : hand.itemStack();
	}

	/**
	 * Enchantment damage bonus inside {@code attack} must read the combo's
	 * stack (an off-hand combo enchants with the off-hand weapon).
	 *
	 * <p>This used to be a {@code @Redirect} on {@code
	 * Player#getMainHandItem}, which Better Combat redirects as well: a
	 * redirect replaces the target instruction, so whichever mixin applies
	 * second finds no matching node and fails - the load crash that made
	 * the two mods mutually exclusive. Redirecting the {@code
	 * getDamageBonus} call instead leaves the shared instruction alone
	 * (Better Combat never touches it). Both {@code getDamageBonus} calls
	 * in {@code attack} are covered; with Better Combat loaded it has
	 * already resolved the attacking stack through its own redirect, so
	 * the received value passes straight through.</p>
	 */
	@Redirect(method = "attack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getDamageBonus(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/MobType;)F"))
	private float dragonminez$comboDamageBonus(ItemStack stack, MobType mobType) {
		return EnchantmentHelper.getDamageBonus(
				BetterCombatCompat.isLoaded() ? stack : dragonminez$resolveAttackStack(stack), mobType);
	}

	/**
	 * The stack {@code attack} damages and checks for breakage must be the
	 * combo's stack (durability lands on the off-hand weapon during an
	 * off-hand combo). Same collision story as
	 * {@link #dragonminez$comboDamageBonus}: this cannot redirect {@code
	 * getMainHandItem}. {@code ordinal = 1} is the {@code ItemStack
	 * itemstack1 = getMainHandItem()} store - {@code attack} stores
	 * exactly three ItemStacks (the sweep read, {@code itemstack1}, then
	 * {@code copy}), verified against the 1.20.1 bytecode.
	 */
	@ModifyVariable(method = "attack", at = @At("STORE"), ordinal = 1)
	private ItemStack dragonminez$comboAttackStack(ItemStack stack) {
		return BetterCombatCompat.isLoaded() ? stack : dragonminez$resolveAttackStack(stack);
	}

	/**
	 * Snapshot of the pre-break stack for the destroy event: at breakage
	 * time the combo's stack has already been emptied in place by {@code
	 * hurtEnemy}, so the only copy taken in {@code attack} is this one.
	 * {@code ItemStack.copy()} appears exactly once in the method.
	 */
	@Redirect(method = "attack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;copy()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack dragonminez$captureBreakCopy(ItemStack stack) {
		ItemStack copy = stack.copy();
		this.dragonminez$breakCandidate = copy;
		return copy;
	}

	/**
	 * When the combo's stack breaks, vanilla clears {@code MAIN_HAND}. For
	 * an off-hand combo that would wipe the intact main-hand weapon - the
	 * off-hand slot is already empty ({@code hurtEnemy} emptied the very
	 * object the slot holds), so only the destroy event is needed, for the
	 * hand that actually broke. Main-hand breakage passes through
	 * unchanged. This replaces the old {@code setItemInHand} redirect,
	 * which collided with Better Combat's redirect of the same
	 * instruction; with Better Combat loaded its own redirect performs the
	 * clear on the correct hand, so vanilla behaviour passes through.
	 */
	@Redirect(method = "attack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z", ordinal = 1))
	private boolean dragonminez$comboStackBroke(ItemStack stack) {
		if (!stack.isEmpty()) return false;
		if (BetterCombatCompat.isLoaded()) return true;
		Player self = (Player) (Object) this;
		if (stack != self.getOffhandItem()) return true;
		ForgeEventFactory.onPlayerDestroyItem(self, this.dragonminez$breakCandidate, InteractionHand.OFF_HAND);
		return false;
	}

	@Nullable
	@Override
	public AttackHand getCurrentAttack() {
		if (this.dragonminez$comboCount < 0) return null;
		return PlayerAttackHelper.getCurrentAttack((Player)(Object)this, this.dragonminez$comboCount);
	}

	@Override
	public boolean rollAndGetCriticalStatus(double chance) {
		Player player = (Player) (Object) this;
		int currentTick = player.tickCount;

		if (this.dragonminez$critTick != currentTick) {
			this.dragonminez$critActive = player.getRandom().nextFloat() < chance;
			this.dragonminez$critTick = currentTick;
		}
		return this.dragonminez$critActive;
	}

	@Redirect(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/damagesource/DamageSource;scalesWithDifficulty()Z"))
	private boolean dragonminez$ignoreVanillaDifficultyForDmzMobs(DamageSource source) {
		Entity attacker = source.getEntity();
		if (attacker == null || ((Player) (Object) this).level().getDifficulty() == Difficulty.PEACEFUL) return source.scalesWithDifficulty();
		if (Reference.MOD_ID.equals(EntityType.getKey(attacker.getType()).getNamespace())) return false;
		return source.scalesWithDifficulty();
	}

	@Inject(method = "crit", at = @At("HEAD"), cancellable = true)
	private void dragonminez$suppressVanillaCrit(Entity entityHit, CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = "magicCrit", at = @At("HEAD"), cancellable = true)
	private void dragonminez$suppressVanillaMagicCrit(Entity entityHit, CallbackInfo ci) {
		ci.cancel();
	}
}