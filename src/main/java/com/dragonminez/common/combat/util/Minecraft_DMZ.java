package com.dragonminez.common.combat.util;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Client duck interface merged into {@code Minecraft} by {@code
 * MinecraftMixin}.
 *
 * <p>The members whose signatures Better Combat also merges into {@code
 * Minecraft} ({@code MinecraftClient_BetterCombat}) are prefixed with
 * {@code dragonminez$}: Mixin keeps only the first writer of a
 * same-signature method, so unprefixed names would leave one mod reading
 * the other's combo/upsweep state. Members without a Better Combat
 * counterpart keep their plain names.</p>
 */
public interface Minecraft_DMZ {
    int dragonminez$getComboCount();
    boolean dragonminez$hasTargetsInReach();
    boolean isTargetInReach(Entity entity);

    @Nullable
    default Entity getCursorTarget() {
        Minecraft client = (Minecraft) this;
        if (client.hitResult != null && client.hitResult.getType() == HitResult.Type.ENTITY) return ((EntityHitResult) client.hitResult).getEntity();
        return null;
    }

    int dragonminez$getUpswingTicks();
    boolean hasPendingAttack();
    float dragonminez$getSwingProgress();

    default boolean isWeaponSwingInProgress() {
        return dragonminez$getSwingProgress() < 1.0F;
    }

    void dragonminez$cancelUpswing();
}
