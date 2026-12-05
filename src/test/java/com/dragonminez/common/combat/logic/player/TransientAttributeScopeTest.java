package com.dragonminez.common.combat.logic.player;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The scope is what the combat hit loop and the off-hand swap now use to guarantee their
 * add/remove pairs (HexaHexes/dragonminez#28). Before it, the removals sat at the end of the
 * same straight-line block as the hit loop, so any exception thrown out of that loop left
 * ATTACK_DAMAGE/ATTACK_SPEED swapped until the player relogged.
 *
 * <p>Attributes are declared locally rather than through {@code Attributes.ATTACK_DAMAGE}:
 * that class registers into {@code BuiltInRegistries}, whose {@code <clinit>} demands
 * {@code Bootstrap.bootStrap()} - impossible in a plain JUnit JVM. {@link RangedAttribute}'s
 * public constructor and the same {@link AttributeMap} machinery the game uses work without
 * bootstrapping, so the behaviour under test is identical.
 */
class TransientAttributeScopeTest {

	private static final Attribute DAMAGE = new RangedAttribute("attribute.name.test.attack_damage", 2.0, 0.0, 1024.0);
	private static final Attribute SPEED = new RangedAttribute("attribute.name.test.attack_speed", 4.0, 0.0, 1024.0);

	private static AttributeMap newAttributeMap() {
		AttributeSupplier supplier = AttributeSupplier.builder().add(DAMAGE).add(SPEED).build();
		return new AttributeMap(supplier);
	}

	private static Multimap<Attribute, AttributeModifier> comboDamage(double amount) {
		Multimap<Attribute, AttributeModifier> modifiers = HashMultimap.create();
		modifiers.put(DAMAGE, new AttributeModifier(UUID.randomUUID(),
				"Combo damage multiplier", amount, AttributeModifier.Operation.ADDITION));
		return modifiers;
	}

	@Test
	void throwingCallbackLeavesAttackDamageExactlyAsBefore() {
		AttributeMap attributes = newAttributeMap();
		double before = attributes.getValue(DAMAGE);
		double speedBefore = attributes.getValue(SPEED);

		TransientAttributeScope scope = new TransientAttributeScope(attributes);
		scope.apply(comboDamage(5.0));

		// The modifier really is live while the body runs...
		double during = attributes.getValue(DAMAGE);
		assertNotEquals(before, during, "modifier should be visible while applied");

		// ...and the body throws, the way the hit loop could via unguarded NBT parsing (#15).
		IllegalStateException boom = assertThrows(IllegalStateException.class,
				() -> scope.run(() -> { throw new IllegalStateException("hit loop failed"); }));

		assertEquals("hit loop failed", boom.getMessage());
		assertEquals(before, attributes.getValue(DAMAGE),
				"attack damage must be identical to the pre-call value after a throw");
		assertEquals(speedBefore, attributes.getValue(SPEED));
	}

	@Test
	void restoreActionRunsOnThrowTheWayTheOffhandUnswapDoes() {
		AttributeMap attributes = newAttributeMap();
		double before = attributes.getValue(DAMAGE);

		AtomicBoolean unswapped = new AtomicBoolean(false);
		TransientAttributeScope scope = new TransientAttributeScope(attributes);
		// PlayerAttackHelper.offhandAttributes() registers its unswap exactly this way.
		scope.onRestore(() -> unswapped.set(true));
		scope.apply(comboDamage(3.0));

		assertThrows(IllegalStateException.class,
				() -> scope.run(() -> { throw new IllegalStateException(); }));

		assertTrue(unswapped.get(), "the registered undo action must run when the body throws");
		assertEquals(before, attributes.getValue(DAMAGE));
	}

	@Test
	void restoreIsIdempotentSoExtraFinallyBlocksAreHarmless() {
		AttributeMap attributes = newAttributeMap();
		double before = attributes.getValue(DAMAGE);

		TransientAttributeScope scope = new TransientAttributeScope(attributes);
		scope.apply(comboDamage(7.0));

		scope.restore();
		assertEquals(before, attributes.getValue(DAMAGE));

		// Second call - what a stray finally would do - must not double-remove or throw.
		scope.restore();
		assertEquals(before, attributes.getValue(DAMAGE));
	}

	@Test
	void nullAndEmptyModifierBatchesAreIgnoredWithoutTouchingAttributes() {
		AttributeMap attributes = newAttributeMap();
		double before = attributes.getValue(DAMAGE);
		AtomicBoolean ran = new AtomicBoolean(false);

		TransientAttributeScope scope = new TransientAttributeScope(attributes);
		scope.apply(null);
		scope.apply(HashMultimap.create());
		scope.run(() -> ran.set(true));

		assertTrue(ran.get(), "the body must still run");
		assertEquals(before, attributes.getValue(DAMAGE));
	}

	@Test
	void scopeWithNothingAppliedLeavesAttributesAlone() {
		AttributeMap attributes = newAttributeMap();
		double before = attributes.getValue(DAMAGE);
		AtomicBoolean ran = new AtomicBoolean(false);

		new TransientAttributeScope(attributes).run(() -> ran.set(true));

		assertTrue(ran.get());
		assertEquals(before, attributes.getValue(DAMAGE));
	}
}
