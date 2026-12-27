package net.hour.pyromania.network;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.hour.pyromania.Pyromania;
import net.hour.pyromania.combat.FlameStreamManager;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

public final class FlamethrowerNetworking {
	public static final Identifier FIRING_STATE_ID = Pyromania.id("flamethrower_firing");
	public static final Identifier FIRING_AUDIO_ID = Pyromania.id("flamethrower_firing_audio");

	private FlamethrowerNetworking() {
	}

	public static void registerServerReceivers() {
		ServerPlayNetworking.registerGlobalReceiver(FIRING_STATE_ID, (server, player, handler, buf, responseSender) -> {
			boolean firing = buf.readBoolean();
			server.execute(() -> FlameStreamManager.setFiring(player, firing));
		});
	}

	public static void broadcastFiringAudio(ServerWorld world, ServerPlayerEntity source, boolean active) {
		for (ServerPlayerEntity viewer : PlayerLookup.tracking(source)) {
			if (viewer == source) {
				continue;
			}
			PacketByteBuf buf = PacketByteBufs.create();
			buf.writeVarInt(source.getId());
			buf.writeBoolean(active);
			ServerPlayNetworking.send(viewer, FIRING_AUDIO_ID, buf);
		}
	}

	@Environment(EnvType.CLIENT)
	public static void sendFiringState(boolean firing) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeBoolean(firing);
		ClientPlayNetworking.send(FIRING_STATE_ID, buf);
	}
}
