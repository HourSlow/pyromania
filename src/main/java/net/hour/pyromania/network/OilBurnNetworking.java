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

public final class OilBurnNetworking {
	public static final Identifier OIL_BURN_EFFECT_ID = Pyromania.id("oil_burn_effect");

	private OilBurnNetworking() {
	}

	public static void sendOilBurnEffect(
			ServerWorld world,
			BlockPos pos,
			byte faceMask,
			boolean thin,
			byte fromDx,
			byte fromDy,
			byte fromDz,
			int durationTicks
	) {
		for (ServerPlayerEntity player : PlayerLookup.tracking(world, pos)) {
			PacketByteBuf buf = PacketByteBufs.create();
			buf.writeBlockPos(pos);
			buf.writeByte(faceMask);
			buf.writeBoolean(thin);
			buf.writeByte(fromDx);
			buf.writeByte(fromDy);
			buf.writeByte(fromDz);
			buf.writeShort(durationTicks);
			ServerPlayNetworking.send(player, OIL_BURN_EFFECT_ID, buf);
		}
	}
}
