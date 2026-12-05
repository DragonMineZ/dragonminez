package com.dragonminez.common.stats;

import com.dragonminez.common.stats.character.Status;
import com.dragonminez.common.stats.extras.ActionMode;
import com.dragonminez.common.stats.techniques.Techniques;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Capability NBT is attacker-influenced (client sync, old saves, other mods), so a bad
 * value must degrade to a default instead of aborting the load (#7, #8).
 */
class SaveLoadRobustnessTest {

	@Test
	void outOfRangeSelectedActionFallsBackToForm() {
		Status status = new Status();

		CompoundTag high = new CompoundTag();
		high.putInt("SelectedAction", 999);
		assertDoesNotThrow(() -> status.load(high));
		assertEquals(ActionMode.FORM, status.getSelectedAction());

		CompoundTag negative = new CompoundTag();
		negative.putInt("SelectedAction", -1);
		assertDoesNotThrow(() -> status.load(negative));
		assertEquals(ActionMode.FORM, status.getSelectedAction());
	}

	@Test
	void inRangeSelectedActionIsPreserved() {
		Status status = new Status();

		CompoundTag tag = new CompoundTag();
		tag.putInt("SelectedAction", ActionMode.RACIAL.ordinal());
		assertDoesNotThrow(() -> status.load(tag));
		assertEquals(ActionMode.RACIAL, status.getSelectedAction());
	}

	@Test
	void absentSelectedActionStaysForm() {
		Status status = new Status();
		assertDoesNotThrow(() -> status.load(new CompoundTag()));
		assertEquals(ActionMode.FORM, status.getSelectedAction());
	}

	@Test
	void outOfRangeSelectedSlotIsClamped() {
		Techniques techniques = new Techniques();

		CompoundTag high = new CompoundTag();
		high.putInt("SelectedSlot", 999);
		assertDoesNotThrow(() -> techniques.load(high));
		assertEquals(Techniques.SLOT_COUNT - 1, techniques.getSelectedSlot());

		CompoundTag negative = new CompoundTag();
		negative.putInt("SelectedSlot", -5);
		assertDoesNotThrow(() -> techniques.load(negative));
		assertEquals(0, techniques.getSelectedSlot());
	}

	@Test
	void selectedTechniqueReadIsSafeAfterClamping() {
		Techniques techniques = new Techniques();

		CompoundTag tag = new CompoundTag();
		tag.putInt("SelectedSlot", Integer.MAX_VALUE);
		techniques.load(tag);

		// The pre-fix read was equippedSlots[Integer.MAX_VALUE].
		assertDoesNotThrow(() -> techniques.getSelectedTechnique());
		assertNull(techniques.getSelectedTechnique());
	}
}
