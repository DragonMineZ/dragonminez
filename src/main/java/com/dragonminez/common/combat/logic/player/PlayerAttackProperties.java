package com.dragonminez.common.combat.logic.player;

/**
 * Duck interface merged into {@code Player} by {@code PlayerMixin}.
 *
 * <p>Method names carry the {@code dragonminez$} prefix because Better
 * Combat merges an identically-shaped interface ({@code
 * net.bettercombat.logic.PlayerAttackProperties}) into the same class.
 * Mixin keeps only the first writer of a same-signature method and skips
 * the second, so unprefixed names would silently route one mod's combo
 * counter through the other mod's field.</p>
 */
public interface PlayerAttackProperties {
    int dragonminez$getComboCount();
    void dragonminez$setComboCount(int comboCount);
}
