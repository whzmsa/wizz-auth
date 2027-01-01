package me.whzmsa.mc.wizz.auth.mixin;

import me.whzmsa.mc.wizz.auth.hold.HoldManager;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps players who are waiting to log in from moving or interacting,
 * and restricts their commands to the ones allowed in their current state.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
	private void wizz$blockMovement(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
		if (HoldManager.isHeld(this.player)) {
			ci.cancel();
			HoldManager.correctMovement(this.player);
		}
	}

	@Inject(method = "handleMoveVehicle", at = @At("HEAD"), cancellable = true)
	private void wizz$blockVehicleMovement(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
		if (HoldManager.isHeld(this.player)) {
			ci.cancel();
			HoldManager.correctMovement(this.player);
		}
	}

	@Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
	private void wizz$blockPlayerAction(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
		if (HoldManager.isHeld(this.player)) {
			ci.cancel();
		}
	}

	@Inject(method = "handleUseItemOn", at = @At("HEAD"), cancellable = true)
	private void wizz$blockUseItemOn(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
		if (HoldManager.isHeld(this.player)) {
			ci.cancel();
		}
	}

	@Inject(method = "handleUseItem", at = @At("HEAD"), cancellable = true)
	private void wizz$blockUseItem(ServerboundUseItemPacket packet, CallbackInfo ci) {
		if (HoldManager.isHeld(this.player)) {
			ci.cancel();
		}
	}

	@Inject(method = "handleInteract", at = @At("HEAD"), cancellable = true)
	private void wizz$blockInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
		if (HoldManager.isHeld(this.player)) {
			ci.cancel();
		}
	}

	@Inject(method = "handleChat", at = @At("HEAD"), cancellable = true)
	private void wizz$blockChat(ServerboundChatPacket packet, CallbackInfo ci) {
		if (HoldManager.isHeld(this.player)) {
			HoldManager.warn(this.player);
			ci.cancel();
		}
	}

	@Inject(method = "handleChatCommand", at = @At("HEAD"), cancellable = true)
	private void wizz$blockCommands(ServerboundChatCommandPacket packet, CallbackInfo ci) {
		if (!HoldManager.isHeld(this.player)) {
			return;
		}

		if (HoldManager.canRunCommand(this.player, packet.command())) {
			return;
		}

		HoldManager.warn(this.player);
		ci.cancel();
	}
}
