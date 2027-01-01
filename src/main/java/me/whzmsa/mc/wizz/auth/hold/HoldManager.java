package me.whzmsa.mc.wizz.auth.hold;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import me.whzmsa.mc.wizz.auth.AuthManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Holds players who still have to log in.
 *
 * <p>Without touching the real world, the player's own client is sent end portal
 * blocks surrounding their head, so their whole view becomes the end portal
 * starfield - like standing inside the End portal. They are also immune to damage
 * and cannot move or interact. The server position is never changed; the client is
 * only nudged back to it when its own movement packets try to drift away.
 */
public final class HoldManager {
	private static final Map<UUID, Long> LAST_WARN = new HashMap<>();
	private static final Set<UUID> HELD = new HashSet<>();

	private static int tickCounter;

	private HoldManager() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			tickCounter++;

			if (HELD.isEmpty() || tickCounter % 40 != 0) {
				return;
			}

			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (HELD.contains(player.getUUID())) {
					applyHoldVisuals(player);
				}
			}
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			UUID uuid = handler.getPlayer().getUUID();
			HELD.remove(uuid);
			LAST_WARN.remove(uuid);
		});
	}

	public static void hold(ServerPlayer player) {
		HELD.add(player.getUUID());
		applyHoldVisuals(player);
	}

	public static void release(ServerPlayer player) {
		if (!HELD.remove(player.getUUID())) {
			return;
		}

		LAST_WARN.remove(player.getUUID());
		player.removeEffect(MobEffects.RESISTANCE);
		restoreBlocks(player);
	}

	public static boolean isHeld(ServerPlayer player) {
		return HELD.contains(player.getUUID());
	}

	/** Keeps the server-side position and forces a drifting client back to it. */
	public static void correctMovement(ServerPlayer player) {
		player.setDeltaMovement(Vec3.ZERO);
		player.connection.teleport(
			new PositionMoveRotation(player.position(), Vec3.ZERO, player.getYRot(), player.getXRot()),
			Set.of()
		);
	}

	public static boolean canRunCommand(ServerPlayer player, String command) {
		return !isHeld(player) || AuthManager.isAuthCommand(command);
	}

	/** Sends a reminder that the player has to log in (throttled). */
	public static void warn(ServerPlayer player) {
		long now = System.currentTimeMillis();
		Long last = LAST_WARN.get(player.getUUID());

		if (last != null && now - last < 1500L) {
			return;
		}

		LAST_WARN.put(player.getUUID(), now);
		AuthManager.warnLoginRequired(player);
	}

	/** Blocks (client-side only) placed around the head block to enclose the camera. */
	private static BlockPos[] shellPositions(ServerPlayer player) {
		BlockPos head = player.blockPosition().above();
		BlockPos[] positions = new BlockPos[6];

		int i = 0;
		for (Direction direction : Direction.values()) {
			positions[i++] = head.relative(direction);
		}

		return positions;
	}

	private static void applyHoldVisuals(ServerPlayer player) {
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100, 4, false, false, false));

		BlockState gateway = Blocks.END_GATEWAY.defaultBlockState();

		for (BlockPos pos : shellPositions(player)) {
			player.connection.send(new ClientboundBlockUpdatePacket(pos, gateway));

			// Gateways younger than 200 ticks render the beacon beam. The client creates a
			// fresh block entity with age 0, so sync an old age to keep the beam away and
			// leave just the end portal starfield.
			TheEndGatewayBlockEntity blockEntity = new TheEndGatewayBlockEntity(pos, gateway);
			blockEntity.setLevel(player.level());
			player.connection.send(ClientboundBlockEntityDataPacket.create(blockEntity, (entity, registries) -> {
				CompoundTag tag = new CompoundTag();
				tag.putLong("Age", 200L);
				return tag;
			}));
		}
	}

	private static void restoreBlocks(ServerPlayer player) {
		for (BlockPos pos : shellPositions(player)) {
			player.connection.send(new ClientboundBlockUpdatePacket(player.level(), pos));
		}
	}
}
