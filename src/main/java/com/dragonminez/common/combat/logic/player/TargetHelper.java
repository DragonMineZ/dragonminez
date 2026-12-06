package com.dragonminez.common.combat.logic.player;

import com.dragonminez.common.config.ConfigManager;
import com.dragonminez.common.alignment.NpcDispositionService;
import com.dragonminez.common.init.entities.AllMastersEntity;
import com.dragonminez.common.init.entities.MastersEntity;
import com.dragonminez.common.network.TournamentPackets;
import com.dragonminez.common.quest.PartyManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

public class TargetHelper {

    private static final ThreadLocal<Entity> APPROVED_MELEE_TARGET = new ThreadLocal<>();

    public static Entity resolveHittable(Entity entity) {
        return entity instanceof PartEntity<?> part ? part.getParent() : entity;
    }

    public static Entity getEntityOrPart(Level level, int id) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getEntityOrPart(id);
        }
        return level.getEntity(id);
    }

    public enum Relation {
        FRIENDLY, NEUTRAL, HOSTILE;

        public static Relation coalesce(Relation value, Relation fallback) {
            if (value != null) return value;
            return fallback;
        }
    }

    public static Relation getRelation(Player attacker, Entity target) {
        target = resolveHittable(target);
        if (attacker == target) return Relation.FRIENDLY;

        if (target instanceof AllMastersEntity.MasterEnmaEntity || target instanceof AllMastersEntity.MasterUranaiEntity
                || target instanceof AllMastersEntity.MasterUranaiEarthEntity || target instanceof AllMastersEntity.MasterToribotEntity) {
            return Relation.FRIENDLY;
        }

        if (target instanceof Player targetPlayer) {
            if (isTournamentRival(attacker, targetPlayer)) {
                return Relation.HOSTILE;
            }
            if (areWorldBossAllies(attacker, targetPlayer)) {
                return Relation.FRIENDLY;
            }
            if (PartyManager.areInSameParty(attacker, targetPlayer)) {
                return PartyManager.isPartyPvpEnabled(attacker) ? Relation.HOSTILE : Relation.FRIENDLY;
            }
        }

        if (target instanceof TamableAnimal tameable) {
            var owner = tameable.getOwner();
            if (owner != null) return getRelation(attacker, owner);
        }

        if (target instanceof HangingEntity) return Relation.NEUTRAL;

        var interactiveRelation = NpcDispositionService.getInteractiveRelation(attacker, target);
        if (interactiveRelation.isPresent()) return interactiveRelation.get();

        var config = ConfigManager.getCombatConfig();
        var casterTeam = attacker.getTeam();
        var targetTeam = target.getTeam();

        if (casterTeam == null || targetTeam == null) {
            var id = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
            var mappedRelation = config.getPlayerRelations().get(id != null ? id.toString() : "");
            if (mappedRelation != null) return mappedRelation;
            if (target instanceof Animal) return Relation.coalesce(config.getPlayerRelationToPassives(), Relation.HOSTILE);
            if (target instanceof Monster) return Relation.coalesce(config.getPlayerRelationToHostiles(), Relation.HOSTILE);
            return Relation.coalesce(config.getPlayerRelationToOther(), Relation.HOSTILE);
        } else return attacker.isAlliedTo(target) ? Relation.FRIENDLY : Relation.HOSTILE;
    }

    public static boolean areWorldBossAllies(Player a, Player b) {
        if (a == null || b == null || a == b || a.level().isClientSide()) return false;
        return com.dragonminez.server.world.worldboss.WorldBossManager.areTruceAllies(a.getUUID(), b.getUUID(), a.level().getGameTime());
    }

    public static boolean areFriendlyPlayers(Player a, Player b) {
        if (a == null || b == null) return false;
        return a == b || getRelation(a, b) == Relation.FRIENDLY;
    }

    public static boolean isTournamentRival(Player attacker, Entity target) {
        if (!(resolveHittable(target) instanceof Player targetPlayer)) return false;
        if (attacker.level().isClientSide()) return TournamentPackets.RivalS2C.isClientRival(targetPlayer.getUUID());
        return com.dragonminez.server.world.tournament.Tournament.Manager
                .arePvpRivals(attacker.getUUID(), targetPlayer.getUUID());
    }

    public static boolean isAttackableMount(Entity entity) {
        if (entity instanceof Monster || isEntityHostileVehicle(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()) != null ? ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()).toString() : "")) {
            return true;
        }
        return ConfigManager.getCombatConfig().getAllowAttackingMount();
    }

    public static boolean canAttack(Player attacker, Entity target, double maxRange) {
        target = resolveHittable(target);
        Relation relation = getRelation(attacker, target);
        if (target instanceof MastersEntity) return false;
        return switch (relation) {
            case FRIENDLY -> false;
            case HOSTILE -> true;
            case NEUTRAL -> isLookingAt(attacker, target, maxRange);
        };
    }

    public static boolean canAttack(Player attacker, Entity target, double maxRange, List<MeleeTargetValidator.Aim> aims) {
        // Delegates with the relation it used to resolve itself, so this form keeps exactly
        // its old behaviour while callers that already hold a relation (the melee attack
        // request, which computes it for every candidate target) stop paying for the same
        // resolution twice per target (issue HexaHexes/dragonminez#87). getRelation resolves
        // the target internally, so passing the raw entity here is equivalent to resolving
        // first, which is what the original did before calling it.
        return canAttack(attacker, target, maxRange, aims, getRelation(attacker, target));
    }

    /**
     * As {@link #canAttack(Player, Entity, double, List)}, taking the relation the caller
     * has already resolved instead of resolving it again.
     *
     * <p>{@code relation} must be the value of {@code getRelation(attacker, target)} for
     * these same arguments - that is exactly what this overload skips recomputing, so
     * supplying one already in hand cannot change the answer.
     */
    public static boolean canAttack(Player attacker, Entity target, double maxRange, List<MeleeTargetValidator.Aim> aims, Relation relation) {
        target = resolveHittable(target);
        if (target instanceof MastersEntity) return false;
        return switch (relation) {
            case FRIENDLY -> false;
            case HOSTILE -> true;
            case NEUTRAL -> isLookingAtAny(attacker, target, maxRange, aims);
        };
    }

    public static void attackApproved(Player attacker, Entity target) {
        APPROVED_MELEE_TARGET.set(target);
        try {
            attacker.attack(target);
        } finally {
            APPROVED_MELEE_TARGET.remove();
        }
    }

    public static boolean isApprovedMeleeTarget(Entity target) {
        return target != null && APPROVED_MELEE_TARGET.get() == target;
    }

    public static void onSuccessfulAttack(Player attacker, Entity target, Relation relation) {
        if (relation == Relation.NEUTRAL && attacker instanceof ServerPlayer serverPlayer && NpcDispositionService.isInteractiveNpc(target)) {
            NpcDispositionService.markHostile(serverPlayer, target);
        }
    }

    private static boolean isLookingAtAny(Player attacker, Entity target, double maxRange, List<MeleeTargetValidator.Aim> aims) {
        if (aims == null || aims.isEmpty()) return isLookingAt(attacker, target, maxRange);
        Vec3 eye = attacker.getEyePosition();
        AABB box = target.getBoundingBox().inflate(0.15);
        for (MeleeTargetValidator.Aim aim : aims) {
            Vec3 look = Vec3.directionFromRotation(aim.pitch(), aim.yaw());
            if (box.clip(eye, eye.add(look.scale(maxRange + 1.0))).isPresent()) return true;
        }
        return false;
    }

    private static boolean isLookingAt(Player attacker, Entity target, double maxRange) {
        if (attacker == null || target == null) return false;

        Vec3 eye = attacker.getEyePosition();
        Vec3 look = attacker.getLookAngle().normalize();
        AABB box = target.getBoundingBox().inflate(0.15);
        var hit = box.clip(eye, eye.add(look.scale(maxRange + 1.0)));
        return hit.isPresent();
    }

    public static boolean isEntityHostileVehicle(String entityName) {
        return false;
    }
}