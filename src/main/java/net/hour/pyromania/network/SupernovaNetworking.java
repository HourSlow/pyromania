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
import net.minecraft.util.math.Vec3d;

public final class SupernovaNetworking {
	public static final Identifier SUPERNOVA_BLAST_ID = Pyromania.id("supernova_blast");

	private SupernovaNetworking() {
	}

	public static void sendSupernovaBlast(ServerWorld world, Vec3d center, float radius, int durationTicks) {
		BlockPos blockCenter = BlockPos.ofFloored(center);
		double maxRangeSq = 96.0 * 96.0;
		for (ServerPlayerEntity player : PlayerLookup.tracking(world, blockCenter)) {
			if (player.squaredDistanceTo(center.x, center.y, center.z) > maxRangeSq) {
				continue;
			}
			PacketByteBuf buf = PacketByteBufs.create();
			buf.writeDouble(center.x);
			buf.writeDouble(center.y);
			buf.writeDouble(center.z);
			buf.writeFloat(radius);
			buf.writeShort(durationTicks);
			ServerPlayNetworking.send(player, SUPERNOVA_BLAST_ID, buf);
		}
	}
}
