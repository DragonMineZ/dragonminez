package com.dragonminez.common.combat.logic.player;

import com.google.common.collect.Multimap;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Holds transient attribute modifiers - and any extra undo action, such as the off-hand
 * unswap - in force for the duration of a body, restoring all of it on every exit path.
 *
 * <p>The add/remove pairs this replaces were straight-line code: the removals sat at the end
 * of the same lambda as the hit loop, so one exception thrown out of that loop skipped them
 * and left {@code ATTACK_DAMAGE}/{@code ATTACK_SPEED} swapped until the player relogged.
 *
 * <p>{@link #restore()} clears its bookkeeping first, so it is safe to call from a
 * {@code finally} block as well as from {@link #run}; only the first call does the work.
 */
public final class TransientAttributeScope {

	private final AttributeMap attributes;
	private final List<Multimap<Attribute, AttributeModifier>> applied = new ArrayList<>();
	private final List<Runnable> restoreActions = new ArrayList<>();

	public TransientAttributeScope(AttributeMap attributes) {
		this.attributes = attributes;
	}

	/**
	 * Registers an undo action executed by {@link #restore()} - used for state this class
	 * does not own, like {@code setAttributesForOffHandAttack}.
	 */
	public void onRestore(Runnable action) {
		restoreActions.add(action);
	}

	/**
	 * Applies modifiers immediately; they are removed again by {@link #restore()}.
	 * Null and empty multimaps are ignored, so callers can pass a conditionally built one.
	 */
	public void apply(Multimap<Attribute, AttributeModifier> modifiers) {
		if (modifiers == null || modifiers.isEmpty()) return;
		attributes.addTransientAttributeModifiers(modifiers);
		applied.add(modifiers);
	}

	/** Runs {@code body} with everything registered so far, restoring on any exit path. */
	public void run(Runnable body) {
		try {
			body.run();
		} finally {
			restore();
		}
	}

	/** Removes everything applied through this scope and runs the registered undo actions. */
	public void restore() {
		// Snapshot-then-clear: an undo action that itself throws must not leave the remaining
		// modifiers applied, and a second restore must be a no-op either way.
		List<Multimap<Attribute, AttributeModifier>> toRemove = new ArrayList<>(applied);
		List<Runnable> toRun = new ArrayList<>(restoreActions);
		applied.clear();
		restoreActions.clear();

		for (int i = toRemove.size() - 1; i >= 0; i--) attributes.removeAttributeModifiers(toRemove.get(i));
		for (int i = toRun.size() - 1; i >= 0; i--) toRun.get(i).run();
	}
}
