package net.hour.pyromania.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.hour.pyromania.Pyromania;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class HeatNetworking {
	public static final Identifier CONVECTION_HEAT_ID = Pyromania.id("convection_heat");

	private HeatNetworking() {
	}

	public static void sendConvectionHeat(ServerPlayerEntity player, float heat) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeFloat(heat);
		ServerPlayNetworking.send(player, CONVECTION_HEAT_ID, buf);
	}
}
