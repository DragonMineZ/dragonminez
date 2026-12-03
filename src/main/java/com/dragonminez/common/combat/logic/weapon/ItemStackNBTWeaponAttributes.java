package com.dragonminez.common.combat.logic.weapon;

import com.dragonminez.common.combat.weapon.WeaponAttributes;
import org.jetbrains.annotations.Nullable;

/**
 * Duck interface merged into {@code ItemStack} by {@code ItemStackMixin}.
 *
 * <p>The invalid-attribute flag accessors are prefixed with {@code
 * dragonminez$} because Better Combat merges the same signatures ({@code
 * net.bettercombat.logic.ItemStackNBTWeaponAttributes}) into {@code
 * ItemStack}; unprefixed names would share one flag between the two mods'
 * NBT parsers. The attribute getters keep their plain names: their
 * parameter/return types already differ, so the descriptors cannot
 * collide.</p>
 */
public interface ItemStackNBTWeaponAttributes {
    boolean dragonminez$hasInvalidAttributes();
    void dragonminez$setInvalidAttributes(boolean invalid);
    @Nullable
    WeaponAttributes getWeaponAttributes();
    void setWeaponAttributes(@Nullable WeaponAttributes weaponAttributes);
}
