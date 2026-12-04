package com.dragonminez.common.events;

import com.dragonminez.Reference;
import com.dragonminez.common.combat.logic.player.PlayerAttackHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Two-handed weapons and tools disable the off-hand slot.
 *
 * <p>While the main hand wields something that takes both hands - or while the off hand
 * itself holds a two-handed stack it could never wield - nothing may be used from the
 * off hand: no item use, no block placement, no entity interaction. The swap key is
 * blocked separately in {@code ServerGamePacketListenerMixin}, which is the only path
 * into the slot that Forge has no event for.
 *
 * <p>The handlers run on both sides. Cancelling on the client keeps it from predicting
 * the use in the first place (no shield-raise blink that the server then revokes);
 * cancelling on the server is what actually enforces the lock.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TwoHandedOffhandLock {

	private TwoHandedOffhandLock() {
	}

	@SubscribeEvent
	public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
		if (!blocks(event.getHand(), event.getEntity())) return;
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.FAIL);
	}

	@SubscribeEvent
	public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if (!blocks(event.getHand(), event.getEntity())) return;
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.FAIL);
	}

	@SubscribeEvent
	public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
		if (!blocks(event.getHand(), event.getEntity())) return;
		event.setCanceled(true);
	}

	@SubscribeEvent
	public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
		if (!blocks(event.getHand(), event.getEntity())) return;
		event.setCanceled(true);
	}

	/**
	 * Only the off-hand arm of an interaction is locked out. Main-hand events still go
	 * through: the two-handed weapon itself has to keep working.
	 */
	private static boolean blocks(InteractionHand hand, net.minecraft.world.entity.player.Player player) {
		return hand == InteractionHand.OFF_HAND && PlayerAttackHelper.isOffhandDisabled(player);
	}
}
