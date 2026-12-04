package com.dragonminez.mixin.common;

import com.dragonminez.common.combat.logic.player.PlayerAttackHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The F key swaps the main and off hand through {@link ServerboundPlayerActionPacket},
 * and Forge raises no event on that path - so the only place to hold the door shut is
 * the packet handler itself.
 *
 * <p>Injected after {@code ensureRunningOnSameThread}, so the check reads the inventory
 * on the server thread rather than on the netty thread that first receives the packet.
 * Cancelling here is safe on the client side of things too: the keybind only sends the
 * packet (Minecraft.tick sends it without predicting), so nothing else has to be
 * reverted when the swap is refused.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerMixin {

	@Shadow
	public ServerPlayer player;

	@Inject(
		method = "handlePlayerAction",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
			shift = At.Shift.AFTER
		),
		cancellable = true
	)
	private void dragonminez$blockOffhandSwap(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
		if (packet.getAction() != ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND) return;
		if (player == null) return;
		if (!PlayerAttackHelper.isOffhandDisabled(player)) return;
		ci.cancel();
	}
}
