package com.dragonminez.common.util;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.LazyOptional;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public final class CuriosUtil {

	private CuriosUtil() {}

	public static ItemStack getFirstStackForItem(LivingEntity entity, String slotId, String item) {
        LazyOptional<ICuriosItemHandler> curiosInventory = CuriosApi.getCuriosInventory(entity);
		if (!curiosInventory.isPresent()) return ItemStack.EMPTY;

		Optional<ICuriosItemHandler> optionalICuriosItemHandler = curiosInventory.resolve();
		if (optionalICuriosItemHandler.isEmpty()) return ItemStack.EMPTY;

		ICuriosItemHandler curiosItemHandler = optionalICuriosItemHandler.get();
		List<SlotResult> slotResultList = curiosItemHandler.findCurios(slotId);

		Optional<SlotResult> first = slotResultList.stream().filter(slotResult -> slotResult.stack().getDescriptionId().contains(item)).findFirst();
		if (first.isEmpty()) return ItemStack.EMPTY;

		return first.get().stack();
	}

	/**
	 * Resolves several items out of the same curios slot with one capability lookup and one
	 * slot scan, returning an array aligned with {@code items} - empty where that item is
	 * absent.
	 *
	 * <p>Calling {@link #getFirstStackForItem} once per item pays for a capability resolve, a
	 * {@code findCurios} list and a stream with a capturing lambda every time. The render
	 * bookkeeping that runs four times a second per player asked for "scouter" and "pothala"
	 * out of {@code head_tech} back to back (issue HexaHexes/dragonminez#90), so it now pays
	 * once.
	 *
	 * <p>First match wins per item, in slot order, which is what the single-item version did
	 * with {@code findFirst()}.
	 */
	public static ItemStack[] getFirstStacksForItems(LivingEntity entity, String slotId, String... items) {
		ItemStack[] found = new ItemStack[items.length];
		Arrays.fill(found, ItemStack.EMPTY);

		LazyOptional<ICuriosItemHandler> curiosInventory = CuriosApi.getCuriosInventory(entity);
		if (!curiosInventory.isPresent()) return found;

		Optional<ICuriosItemHandler> optionalICuriosItemHandler = curiosInventory.resolve();
		if (optionalICuriosItemHandler.isEmpty()) return found;

		List<SlotResult> slotResultList = optionalICuriosItemHandler.get().findCurios(slotId);
		if (slotResultList.isEmpty()) return found;

		String[] descriptionIds = new String[slotResultList.size()];
		for (int i = 0; i < descriptionIds.length; i++) descriptionIds[i] = slotResultList.get(i).stack().getDescriptionId();

		int[] matches = matchFirstIndex(descriptionIds, items);
		for (int i = 0; i < matches.length; i++) {
			if (matches[i] >= 0) found[i] = slotResultList.get(matches[i]).stack();
		}
		return found;
	}

	/**
	 * The slot index of the first description id containing each requested item, or {@code -1}
	 * where none does - one result per requested item, in request order.
	 *
	 * <p>Package-private so the matching rule is pinned by a test rather than left to whatever
	 * the Curios slot list happens to contain: first match wins, an item absent from every slot
	 * stays absent, and asking for two items must not let one shadow the other
	 * (issue HexaHexes/dragonminez#90).
	 */
	static int[] matchFirstIndex(String[] descriptionIds, String... items) {
		int[] matches = new int[items.length];
		Arrays.fill(matches, -1);
		for (int slot = 0; slot < descriptionIds.length; slot++) {
			String descriptionId = descriptionIds[slot];
			for (int i = 0; i < items.length; i++) {
				if (matches[i] < 0 && descriptionId.contains(items[i])) matches[i] = slot;
			}
		}
		return matches;
	}
}
