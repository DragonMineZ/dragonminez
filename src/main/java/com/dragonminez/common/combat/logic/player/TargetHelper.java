package com.dragonminez.common.combat.logic.player;

import com.dragonminez.common.config.CombatConfig;
import com.dragonminez.common.config.ConfigManager;
import com.dragonminez.common.alignment.NpcDispositionService;
import com.dragonminez.common.init.entities.AllMastersEntity;
import com.dragonminez.common.init.entities.MastersEntity;
import com.dragonminez.common.network.TournamentPackets;
import com.dragonminez.common.quest.PartyManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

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
            Relation mappedRelation = mappedRelation(config, target);
            if (mappedRelation != null) return mappedRelation;
            return unteamedRelation(config, target instanceof Animal, target instanceof Monster);
        } else return attacker.isAlliedTo(target) ? Relation.FRIENDLY : Relation.HOSTILE;
    }

    /**
     * The configured relation for a target's entity type, or {@code null} when unconfigured.
     *
     * <p>The per-call cost this replaces (issue HexaHexes/dragonminez#97): a registry walk
     * plus a {@code ResourceLocation.toString()} allocation and a string-keyed map probe,
     * for every teamless candidate entity, inside entity-query predicates that re-run
     * several times a second. The defaults are non-empty, so the lookup fires for most
     * candidates - hence the cache: one enum-keyed hash hit, no strings.
     *
     * <p>The cache keys on the {@link CombatConfig} instance. Safe because the configured
     * map is never mutated in place - {@code combatConfig} is only ever replaced wholesale
     * on load/reload - so a new instance is the only invalidation that can matter.
     */
    private static Relation mappedRelation(CombatConfig config, Entity target) {
        Map<String, Relation> relations = config.getPlayerRelations();
        if (relations.isEmpty()) return null;

        EntityTypeRelations cache = RELATION_CACHE;
        if (cache == null || cache.config() != config) {
            cache = new EntityTypeRelations(config, buildEntityTypeRelations(relations));
            RELATION_CACHE = cache;
        }
        return cache.byType().get(target.getType());
    }

    private record EntityTypeRelations(CombatConfig config, Map<EntityType<?>, Relation> byType) {}

    private static volatile EntityTypeRelations RELATION_CACHE;

    /**
     * Resolves one configured {@code "namespace:path"} id to its registered entity type, or
     * {@code null} when the id parses to nothing. The round-trip through
     * {@code getKey} guards against a registry's default-value fallback for absent ids:
     * the id must genuinely map to the returned type.
     */
    private static EntityType<?> resolveEntityType(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null) return null;
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(location);
        if (type == null) return null;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(type);
        return id.equals(String.valueOf(key)) ? type : null;
    }

    private static Map<EntityType<?>, Relation> buildEntityTypeRelations(Map<String, Relation> relations) {
        return buildTypeRelations(relations, TargetHelper::resolveEntityType);
    }

    /**
     * The type-keyed view of the configured relations, produced by resolving each
     * configured id through {@code resolver}.
     *
     * <p>Equivalent to the per-target string lookup it replaces: a configured id that
     * resolves to a registered type matches every target of that type (same id, same
     * string), and an id that resolves to nothing could never have matched any target.
     * Package-private and generic over the resolved type so the rules - blank and null
     * entries dropped, unresolvable ids dropped, one result per resolved type - are pinned
     * by test without a live registry.
     */
    static <T> Map<T, Relation> buildTypeRelations(Map<String, Relation> relations, Function<String, T> resolver) {
        Map<T, Relation> byType = new HashMap<>();
        for (Map.Entry<String, Relation> entry : relations.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isEmpty() || entry.getValue() == null) continue;
            T type = resolver.apply(entry.getKey());
            if (type == null) continue;
            byType.put(type, entry.getValue());
        }
        return byType;
    }

    /**
     * The relation for a teamless target with no configured entry: the Animal/Monster/other
     * defaults in precedence order, each coalesced onto {@code HOSTILE} when the config
     * leaves it unset. Package-private so the precedence is pinned by test.
     */
    static Relation unteamedRelation(CombatConfig config, boolean animal, boolean monster) {
        if (animal) return Relation.coalesce(config.getPlayerRelationToPassives(), Relation.HOSTILE);
        if (monster) return Relation.coalesce(config.getPlayerRelationToHostiles(), Relation.HOSTILE);
        return Relation.coalesce(config.getPlayerRelationToOther(), Relation.HOSTILE);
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
        target = resolveHittable(target);
        Relation relation = getRelation(attacker, target);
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