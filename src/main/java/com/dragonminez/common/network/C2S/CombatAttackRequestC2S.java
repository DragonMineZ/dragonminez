package com.dragonminez.common.network.C2S;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.dragonminez.common.combat.logic.knockback.ConfigurableKnockback;
import com.dragonminez.common.combat.logic.player.MeleeTargetValidator;
import com.dragonminez.common.combat.logic.player.MeleeWindupTracker;
import com.dragonminez.common.combat.logic.player.PlayerAttackHelper;
import com.dragonminez.common.combat.logic.player.PlayerAttackProperties;
import com.dragonminez.common.combat.logic.player.TargetHelper;
import com.dragonminez.common.combat.weapon.WeaponAttributes;
import com.dragonminez.common.training.MinigameSessionManager;
import lombok.Getter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.network.NetworkEvent;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.ai.attributes.Attribute;
import io.netty.handler.codec.DecoderException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@Getter
public class CombatAttackRequestC2S {

	public static final int MAX_ENTITY_IDS = 64;

	private final int comboCount;
	private final boolean isSneaking;
	private final int selectedSlot;
	private final int[] entityIds;
	private float arrivalPitch = Float.NaN;
	private float arrivalYaw = Float.NaN;

	public CombatAttackRequestC2S(int comboCount, boolean isSneaking, int selectedSlot, int[] entityIds) {
		this.comboCount = comboCount;
		this.isSneaking = isSneaking;
		this.selectedSlot = selectedSlot;
		this.entityIds = entityIds;
	}

	public CombatAttackRequestC2S(FriendlyByteBuf buffer) {
		this.comboCount = buffer.readInt();
		this.isSneaking = buffer.readBoolean();
		this.selectedSlot = buffer.readInt();
		int length = buffer.readInt();
		if (length < 0 || length > MAX_ENTITY_IDS) {
			throw new DecoderException("CombatAttackRequestC2S: invalid entity id count " + length);
		}
		this.entityIds = new int[length];
		for (int i = 0; i < length; i++) {
			this.entityIds[i] = buffer.readInt();
		}
	}

	public void encode(FriendlyByteBuf buffer) {
		buffer.writeInt(this.comboCount);
		buffer.writeBoolean(this.isSneaking);
		buffer.writeInt(this.selectedSlot);
		buffer.writeInt(this.entityIds.length);
		for (int id : this.entityIds) {
			buffer.writeInt(id);
		}
	}

	public void handle(Supplier<NetworkEvent.Context> ctx) {
		long arrivalNanos = System.nanoTime();
		ctx.get().enqueueWork(() -> {
			ServerPlayer player = ctx.get().getSender();
			if (player == null) return;
			MinigameSessionManager.onPlayerAction(player, "melee");
			this.arrivalPitch = player.getXRot();
			this.arrivalYaw = player.getYRot();
			if (MeleeWindupTracker.canStrike(player)) MeleeWindupTracker.submitHit(player, this, arrivalNanos);
		});

		ctx.get().setPacketHandled(true);
	}

    // Package-private (rather than private) so the pairwise-distinctness invariant is
    // pinned by test: these three are applied to the same AttributeInstances within one
    // request, and AttributeInstance.addModifier throws if a UUID is already present.
    // randomUUID() used to guarantee that for free; constants have to be checked.
    static final UUID SWEEPING_MODIFIER_UUID = UUID.fromString("99435a26-9fa8-48b4-a8eb-8438bf228eb3");
	// Fixed rather than UUID.randomUUID(): each modifier is added and removed within this
	// single request, so nothing can observe two of them at once, and drawing from
	// SecureRandom on every swing was itself a cost (issue HexaHexes/dragonminez#87).
	static final UUID COMBO_DAMAGE_MODIFIER_UUID = UUID.fromString("1f5c6b0a-3d2e-4a17-9c84-5b0e2d7a6f11");
	static final UUID DUAL_WIELD_DAMAGE_MODIFIER_UUID = UUID.fromString("7a4e9d15-6b83-4f02-ae59-c3d18b0f4e72");

	private static final Map<UUID, int[]> LAST_COMBO = new ConcurrentHashMap<>();

	public static void clearCombo(UUID uuid) {
		LAST_COMBO.remove(uuid);
	}

	private static int resolveComboCount(ServerPlayer player, int requested) {
		int[] last = LAST_COMBO.get(player.getUUID());
		int effective = 0;
		if (requested > 0 && last != null && requested - 1 == last[0]) effective = last[1] + 1;
		LAST_COMBO.put(player.getUUID(), new int[]{requested, effective});
		return effective;
	}

	/**
	 * The packet's entity ids with duplicates removed, for the strike loop to iterate.
	 *
	 * <p>{@code distinct()} on a stream allocates a stream, a boxed array and a hash set
	 * for a packet that carries one or two ids per swing, and was the largest single
	 * allocation in the request path (issue HexaHexes/dragonminez#87). One id is already
	 * distinct, so that case - the common one - returns the packet's own array untouched.
	 *
	 * <p>Safe to share: the caller only ever reads the result, and the array is a fresh
	 * copy whenever there was actually something to de-duplicate.
	 */
	static int[] dedupeEntityIds(int[] requested) {
		if (requested.length < 2) return requested;
		return Arrays.stream(requested).distinct().toArray();
	}

	public static void processAttackRequest(ServerPlayer player, CombatAttackRequestC2S request) {
		player.server.execute(() -> {
			if (player.isDeadOrDying() || player.isSpectator()) return;
			int selectedSlot = request.getSelectedSlot();
			int[] entityIds = dedupeEntityIds(request.getEntityIds());

			if (selectedSlot != player.getInventory().selected) {
				LogUtil.warn(Env.SERVER, "Player {} tried to attack with mismatched selected slot", player.getName().getString());
				return;
			}
			int comboCount = resolveComboCount(player, request.getComboCount());
			((PlayerAttackProperties) player).setComboCount(comboCount);

			var hand = PlayerAttackHelper.getCurrentAttack(player, comboCount);
			if (hand == null) {
				((PlayerAttackProperties) player).setComboCount(-1);
				return;
			}

			List<WeaponAttributes.Attack> reachAttacks = new ArrayList<>(2);
			reachAttacks.add(hand.attack());
			// The two calls take different combo counts: the resolved one above and the
			// raw one off the packet. They differ only when resolveComboCount advanced the
			// combo; when they agree this would resolve the identical attack, and nothing
			// between the calls mutates the state getCurrentAttack reads - held stacks,
			// dual-wield state and the combo counter are all untouched here. Skipping in
			// that case is therefore a pure saving (issue HexaHexes/dragonminez#87).
			if (comboCount != request.getComboCount()) {
				var requestedHand = PlayerAttackHelper.getCurrentAttack(player, request.getComboCount());
				if (requestedHand != null && requestedHand.attack() != hand.attack()) reachAttacks.add(requestedHand.attack());
			}
			List<MeleeTargetValidator.Aim> aims = MeleeTargetValidator.candidateAims(player, request.getArrivalPitch(), request.getArrivalYaw());

			if (hand.isOffHand()) PlayerAttackHelper.setAttributesForOffHandAttack(player, true);

			Multimap<Attribute, AttributeModifier> comboAttributes = null;

			if (hand.attack().damageMultiplier() != 1.0) {
				comboAttributes = HashMultimap.create();
				double baseDamage = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
				double extraDamage = (baseDamage * hand.attack().damageMultiplier()) - baseDamage;
				comboAttributes.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(COMBO_DAMAGE_MODIFIER_UUID, "Combo damage multiplier", extraDamage, AttributeModifier.Operation.ADDITION));
				player.getAttributes().addTransientAttributeModifiers(comboAttributes);
			}

			Multimap<Attribute, AttributeModifier> dualWieldingAttributes = null;
			float dualWieldingMultiplier = PlayerAttackHelper.getDualWieldingAttackDamageMultiplier(player, hand);

			if (dualWieldingMultiplier != 1.0F) {
				dualWieldingAttributes = HashMultimap.create();
				double baseDamage = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
				double extraDamage = (baseDamage * dualWieldingMultiplier) - baseDamage;
				dualWieldingAttributes.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(DUAL_WIELD_DAMAGE_MODIFIER_UUID, "Dual wielding damage multiplier", extraDamage, AttributeModifier.Operation.ADDITION));
				player.getAttributes().addTransientAttributeModifiers(dualWieldingAttributes);
			}

			// Built only when it will actually be populated: the old code allocated the
			// multimap unconditionally and then checked sweepingLevel, so the common
			// no-Sweeping-Edge case paid for a map it immediately discarded. Stays null
			// otherwise, matching the two multimaps above, and the removal below guards
			// for it (issue HexaHexes/dragonminez#87).
			Multimap<Attribute, AttributeModifier> sweepingModifiers = null;
			int sweepingLevel = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SWEEPING_EDGE, hand.itemStack());
			if (sweepingLevel > 0) {
				sweepingModifiers = HashMultimap.create();
				sweepingModifiers.put(Attributes.ATTACK_SPEED, new AttributeModifier(SWEEPING_MODIFIER_UUID, "Disable sweeping during attack", -100.0, AttributeModifier.Operation.ADDITION));
				player.getAttributes().addTransientAttributeModifiers(sweepingModifiers);
			}

			boolean firstHit = true;
			Set<Entity> struckOwners = new HashSet<>();
			for (int id : entityIds) {
				Entity entity = TargetHelper.getEntityOrPart(player.level(), id);
				if (entity == null) continue;
				Entity owner = TargetHelper.resolveHittable(entity);
				if (struckOwners.contains(owner)) continue;

				if (!TargetHelper.isAttackableMount(entity) && player.getVehicle() == entity) continue;

				double maxRange = PlayerAttackHelper.getEffectiveAttackRange(player, hand.attributes().attackRange());
				TargetHelper.Relation relation = TargetHelper.getRelation(player, entity);
				// relation is the value canAttack would have resolved for this same pair -
				// getRelation resolves the target internally, exactly as canAttack does -
				// so passing it in skips the duplicate resolution per candidate target
				// (issue HexaHexes/dragonminez#87).
				if (!TargetHelper.canAttack(player, entity, maxRange + 4.0D, aims, relation)) continue;

				if (player.distanceToSqr(entity) <= (maxRange * maxRange) + 16.0
						&& MeleeTargetValidator.canHit(player, entity, reachAttacks, maxRange, aims)) {
					struckOwners.add(owner);

					if (firstHit) {
						player.getPersistentData().putBoolean("dmz_first_hit", true);
						firstHit = false;
					} else {
						player.getPersistentData().putBoolean("dmz_first_hit", false);
					}

					TargetHelper.onSuccessfulAttack(player, entity, relation);
					TargetHelper.attackApproved(player, entity);
				}

				if (entity instanceof LivingEntity livingEntity) {
					((ConfigurableKnockback) livingEntity).setKnockbackMultiplier(1F);
				}
			}

			player.getPersistentData().remove("dmz_first_hit");
			player.resetLastActionTime();

			if (comboAttributes != null) player.getAttributes().removeAttributeModifiers(comboAttributes);
			if (dualWieldingAttributes != null) player.getAttributes().removeAttributeModifiers(dualWieldingAttributes);
			if (hand.isOffHand()) PlayerAttackHelper.setAttributesForOffHandAttack(player, false);
			// Null when sweepingLevel was 0, so the map was never built or applied -
			// nothing to remove (issue HexaHexes/dragonminez#87).
			if (sweepingModifiers != null) {
				player.getAttributes().removeAttributeModifiers(sweepingModifiers);
			}

			((PlayerAttackProperties) player).setComboCount(-1);
		});
	}
}
