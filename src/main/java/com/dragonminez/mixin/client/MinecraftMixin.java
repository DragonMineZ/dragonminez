package com.dragonminez.mixin.client;

import com.dragonminez.client.animation.IPlayerAnimatable;
import com.dragonminez.common.combat.collision.CollisionHelper;
import com.dragonminez.client.collision.TargetFinder;
import com.dragonminez.client.events.DMZClientEvent;
import com.dragonminez.common.combat.logic.player.PlayerAttackHelper;
import com.dragonminez.common.combat.logic.player.PlayerAttackProperties;
import com.dragonminez.common.combat.logic.player.TargetHelper;
import com.dragonminez.common.combat.player.AttackHand;
import com.dragonminez.common.combat.util.Minecraft_DMZ;
import com.dragonminez.common.combat.util.SoundHelper;
import com.dragonminez.common.compat.BetterCombatCompat;
import com.dragonminez.common.network.NetworkHandler;
import com.dragonminez.common.network.C2S.CombatAttackRequestC2S;
import com.dragonminez.common.network.C2S.MeleeAttackStartC2S;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin implements Minecraft_DMZ {

	@Shadow public LocalPlayer player;
	@Shadow public Screen screen;
	@Shadow public HitResult hitResult;
	@Shadow protected abstract boolean startAttack();

	@Unique private AttackHand upswingStack = null;
	@Unique private int dragonminez$upswingTicks = 0;
	@Unique private int dragonminez$lastAttacked = 0;
	@Unique private int lastSwingDuration = 0;
	@Unique private List<Entity> dragonminez$targetsInReach = null;
	@Unique private int itemUseCooldown = 0;
	@Unique private boolean isAttacking = false;
	@Unique private boolean isAwaitingUpswing = false;
	@Unique private boolean queuedAttack = false;
	@Unique private int queuedAttackTicks = 0;

	@Unique private static final float ATTACK_QUEUE_WINDOW_TICKS = 1.0F;
	@Unique private static final int ATTACK_QUEUE_EXPIRY_TICKS = 4;

	@Unique private static final int BLOCK_MINE_ATTACK_GRACE = 5;
	@Unique private int lastBlockMineTick = -100;
	@Unique private boolean miningHold = false;

	@Unique private static final double BLOCK_MINE_TARGET_BIAS = 0.25D;

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void dragonminez$startAttack(CallbackInfoReturnable<Boolean> cir) {
		if (player == null || screen != null) return;

		boolean[] isDmzBlocking = {false};
		StatsProvider.get(StatsCapability.INSTANCE, player).ifPresent(data -> isDmzBlocking[0] = data.getStatus().isBlocking());
		if (player.isBlocking() || isDmzBlocking[0] || PlayerAttackHelper.isChargingTechnique(player) || !PlayerAttackHelper.canAttack(player)) {
			cir.cancel();
			cir.setReturnValue(false);
			return;
		}

		var mcDMZ = (Minecraft_DMZ) this;
		var comboCount = mcDMZ.dragonminez$getComboCount();
		var hand = PlayerAttackHelper.getCurrentAttack(player, comboCount);

		if (hand == null || !PlayerAttackHelper.canAttack(player)) return;
		if (!shouldUseCombatAttack(hand)) {
			miningHold = true;
			return;
		}

		// Better Combat owns weapon melee when it is present: stand down
		// WITHOUT cancelling so its own startAttack injection at this same
		// HEAD takes the click (order between the two mods' injectors is
		// not guaranteed, so both must be able to run). An empty main hand
		// never yields here - ki weapons, fists and form combos have no
		// Better Combat attributes and stay on this pipeline.
		if (BetterCombatCompat.drivesMelee(player)) return;

		cir.cancel();
		cir.setReturnValue(false);

		if (itemUseCooldown > 0 || isAttacking || isAwaitingUpswing) return;

		float cooldownProgress = player.getAttackStrengthScale(0.5F);
		if (cooldownProgress < 1.0F) {
			float remainingTicks = (1.0F - cooldownProgress) * player.getCurrentItemAttackStrengthDelay();
			if (remainingTicks <= ATTACK_QUEUE_WINDOW_TICKS) {
				queuedAttack = true;
				queuedAttackTicks = 0;
			}
			return;
		}
		queuedAttack = false;

		isAttacking = true;
		isAwaitingUpswing = true;
		upswingStack = hand;

		float cooldownTicks = PlayerAttackHelper.getAttackCooldownTicksCapped(player);
		float animSpeed = PlayerAttackHelper.getMeleeAnimationSpeed(cooldownTicks);
		int swingAnimTicks = PlayerAttackHelper.getMeleeAnimationTicks(animSpeed);
		dragonminez$upswingTicks = PlayerAttackHelper.getMeleeAttackWindupTicks(cooldownTicks, hand);
		lastSwingDuration = swingAnimTicks;
		dragonminez$lastAttacked = 0;

		((MinecraftAccessor) this).setAttackCooldown(10000);

		var event = new DMZClientEvent.PlayerAttackStart(player, hand);
		MinecraftForge.EVENT_BUS.post(event);

		playLocalAttackFeedback(hand);
	}

	@Unique
	private void playLocalAttackFeedback(AttackHand hand) {
		if (hand.attack() == null) return;

		float animSpeedMultiplier = PlayerAttackHelper.getMeleeAnimationSpeed(PlayerAttackHelper.getAttackCooldownTicksCapped(player));

		((IPlayerAnimatable) player).dragonminez$playMeleeAnimation(hand.attack().animation(), hand.isOffHand(), animSpeedMultiplier);
		NetworkHandler.sendToServer(new MeleeAttackStartC2S(dragonminez$getComboCount(), player.getInventory().selected));

		var swingSound = hand.attack().swingSound();
		SoundEvent soundEvent = SoundHelper.resolveSoundEvent(swingSound);
		if (soundEvent != null) {
			player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), soundEvent, SoundSource.PLAYERS, swingSound.volume(), SoundHelper.computePitch(swingSound), false);
		}
	}

	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void dragonminez$continueAttack(boolean leftClick, CallbackInfo ci) {
		if (!leftClick || player == null) return;

		if (PlayerAttackHelper.isChargingTechnique(player) || !PlayerAttackHelper.canAttack(player)) {
			ci.cancel();
			return;
		}

		var mcDMZ = (Minecraft_DMZ) this;
		var comboCount = mcDMZ.dragonminez$getComboCount();
		var hand = PlayerAttackHelper.getCurrentAttack(player, comboCount);
		boolean canUseCombat = hand != null && PlayerAttackHelper.canAttack(player) && shouldUseCombatAttack(hand);

		if (!canUseCombat) {
			if (hitResult != null && hitResult.getType() == HitResult.Type.BLOCK) {
				lastBlockMineTick = player.tickCount;
				miningHold = true;
			}
			return;
		}
		// Hold-to-attack yields to Better Combat for held items too, for
		// the same reason as the startAttack gate above.
		if (BetterCombatCompat.drivesMelee(player)) return;
		ci.cancel();

		if (player.tickCount - lastBlockMineTick <= BLOCK_MINE_ATTACK_GRACE) return;
		if (miningHold && !hasTargetsForAttack(hand)) return;

		float cooldownProgress = player.getAttackStrengthScale(0.5F);
		if (cooldownProgress >= 1.0F && !isAttacking && !isAwaitingUpswing) this.startAttack();
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void dragonminez$tick(CallbackInfo info) {
		if (itemUseCooldown > 0) itemUseCooldown--;
		dragonminez$lastAttacked++;
		if (!((Minecraft) (Object) this).options.keyAttack.isDown()) miningHold = false;

		if (player == null) return;

		dragonminez$resetComboIfNeeded();

		if (upswingStack != null) {
			if (dragonminez$upswingTicks > 0) dragonminez$upswingTicks--;
			else {
				executeAttack();
				upswingStack = null;
				isAwaitingUpswing = false;
			}
		} else isAttacking = false;

		fireQueuedAttackIfReady();

		if (player.tickCount % 2 == 0) evaluateTargetsInReach();
	}

	@Unique
	private void fireQueuedAttackIfReady() {
		if (!queuedAttack) return;
		if (isAttacking || isAwaitingUpswing) {
			queuedAttack = false;
			return;
		}
		if (++queuedAttackTicks > ATTACK_QUEUE_EXPIRY_TICKS) {
			queuedAttack = false;
			return;
		}
		if (screen != null || player.getAttackStrengthScale(0.5F) < 1.0F) return;
		queuedAttack = false;
		this.startAttack();
	}

	@Unique
	private void dragonminez$resetComboIfNeeded() {
		int comboCount = dragonminez$getComboCount();
		if (comboCount <= 0) return;

		if (isAttacking || isAwaitingUpswing) return;

		int cooldownTicks = (int) Math.ceil(PlayerAttackHelper.getAttackCooldownTicksCapped(player));
		int comboResetWindow = cooldownTicks + 30;
		if (dragonminez$lastAttacked > comboResetWindow) ((PlayerAttackProperties) player).dragonminez$setComboCount(0);
	}

	@Unique
	private void executeAttack() {
		var mcDMZ = (Minecraft_DMZ) this;
		var cursorTarget = mcDMZ.dragonminez$getCursorTarget();
		var attackRange = PlayerAttackHelper.getEffectiveAttackRange(player, upswingStack.attributes().attackRange());

		TargetFinder.TargetResult targetResult = TargetFinder.findAttackTargetResult(player, cursorTarget, upswingStack.attack(), attackRange);

		var event = new DMZClientEvent.PlayerAttackHit(player, upswingStack, targetResult.entities, cursorTarget);
		MinecraftForge.EVENT_BUS.post(event);

		int[] entityIds = targetResult.entities.stream().mapToInt(Entity::getId).distinct().limit(CombatAttackRequestC2S.MAX_ENTITY_IDS).toArray();

		int comboCount = mcDMZ.dragonminez$getComboCount();
		boolean sneaking = player.hasPose(Pose.CROUCHING);
		int slot = player.getInventory().selected;

		NetworkHandler.sendToServer(new CombatAttackRequestC2S(comboCount, sneaking, slot, entityIds));

		int nextComboCount = comboCount + 1;
		((PlayerAttackProperties) player).dragonminez$setComboCount(nextComboCount);

		player.resetAttackStrengthTicker();
		dragonminez$setMiningCooldown(Math.max(2, Math.round(PlayerAttackHelper.getAttackCooldownTicksCapped(player))));
	}

	@Unique
	private void evaluateTargetsInReach() {
		var mcDMZ = (Minecraft_DMZ) this;
		var comboCount = mcDMZ.dragonminez$getComboCount();
		var hand = PlayerAttackHelper.getCurrentAttack(player, comboCount);
		if (hand == null) {
			dragonminez$targetsInReach = null;
			return;
		}
		var cursorTarget = mcDMZ.dragonminez$getCursorTarget();
		var attackRange = PlayerAttackHelper.getEffectiveAttackRange(player, hand.attributes().attackRange());
		TargetFinder.TargetResult targetResult = TargetFinder.findAttackTargetResult(player, cursorTarget, hand.attack(), attackRange);
		dragonminez$targetsInReach = targetResult.entities;
	}

	@Unique
	private void dragonminez$setMiningCooldown(int ticks) {
		((MinecraftAccessor) this).setAttackCooldown(ticks);
	}

	@Unique
	private List<Entity> collectAttackTargets(AttackHand hand) {
		if (dragonminez$hasTargetsInReach()) return dragonminez$targetsInReach;
		var mcDMZ = (Minecraft_DMZ) this;
		var cursorTarget = mcDMZ.dragonminez$getCursorTarget();
		var attackRange = PlayerAttackHelper.getEffectiveAttackRange(player, hand.attributes().attackRange());
		return TargetFinder.findAttackTargetResult(player, cursorTarget, hand.attack(), attackRange).entities;
	}

	@Unique
	private boolean hasTargetsForAttack(AttackHand hand) {
		return !collectAttackTargets(hand).isEmpty();
	}

	@Unique
	private boolean hasTargetInFrontOfBlock(AttackHand hand) {
		List<Entity> targets = collectAttackTargets(hand);
		if (targets.isEmpty()) return false;

		Vec3 eye = player.getEyePosition();
		double blockDistance = hitResult.getLocation().distanceTo(eye);
		for (Entity target : targets) {
			if (CollisionHelper.distance(eye, target.getBoundingBox()) + BLOCK_MINE_TARGET_BIAS < blockDistance) return true;
		}
		return false;
	}

	@Unique
	private boolean shouldUseCombatAttack(AttackHand hand) {
		if (hitResult == null || hitResult.getType() != HitResult.Type.BLOCK) return true;
		return hasTargetInFrontOfBlock(hand);
	}

	@Override
	public int dragonminez$getComboCount() {
		return player != null ? ((PlayerAttackProperties) player).dragonminez$getComboCount() : 0;
	}

	@Override
	public boolean dragonminez$hasTargetsInReach() {
		return dragonminez$targetsInReach != null && !dragonminez$targetsInReach.isEmpty();
	}

	@Override
	public boolean isTargetInReach(Entity entity) {
		if (dragonminez$targetsInReach == null || entity == null) return false;
		Entity owner = TargetHelper.resolveHittable(entity);
		for (Entity target : dragonminez$targetsInReach) {
			if (TargetHelper.resolveHittable(target) == owner) return true;
		}
		return false;
	}

	@Override
	public float dragonminez$getSwingProgress() {
		if (dragonminez$lastAttacked > lastSwingDuration || lastSwingDuration <= 0) return 1F;
		return (float) dragonminez$lastAttacked / lastSwingDuration;
	}

	@Override
	public int dragonminez$getUpswingTicks() {
		return dragonminez$upswingTicks;
	}

	@Override
	public boolean hasPendingAttack() {
		return isAwaitingUpswing || queuedAttack;
	}

	@Override
	public void dragonminez$cancelUpswing() {
		upswingStack = null;
		queuedAttack = false;
		itemUseCooldown = 0;
		dragonminez$setMiningCooldown(0);
		isAwaitingUpswing = false;
		isAttacking = false;
	}
}
