package net.hour.pyromania.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.hour.pyromania.Pyromania;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class ScorchDecalNetworking {
	public static final Identifier SCORCH_DECAL_ID = Pyromania.id("scorch_decal");

	private ScorchDecalNetworking() {
	}

	public static void sendScorchDecal(ServerWorld world, BlockPos center, float radius, int durationTicks) {
		sendScorchRing(world, center, 0.0f, radius, durationTicks);
	}

	public static void sendScorchRing(
			ServerWorld world,
			BlockPos center,
			float innerRadius,
			float outerRadius,
			int durationTicks
	) {
		double maxRange = (innerRadius > 0.05f || outerRadius >= 1.8f) ? 64.0 : 32.0;
		double maxRangeSq = maxRange * maxRange;
		double cx = center.getX() + 0.5;
		double cy = center.getY() + 0.5;
		double cz = center.getZ() + 0.5;

		for (ServerPlayerEntity player : PlayerLookup.tracking(world, center)) {
			if (player.squaredDistanceTo(cx, cy, cz) > maxRangeSq) {
				continue;
			}
			PacketByteBuf buf = PacketByteBufs.create();
			buf.writeBlockPos(center);
			buf.writeFloat(innerRadius);
			buf.writeFloat(outerRadius);
			buf.writeShort(durationTicks);
			ServerPlayNetworking.send(player, SCORCH_DECAL_ID, buf);
		}
	}
}
