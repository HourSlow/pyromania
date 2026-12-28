package net.hour.pyromania.network;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.hour.pyromania.Pyromania;
import net.hour.pyromania.registry.ModParticles;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

public final class WildfireSmokeNetworking {
	public static final Identifier WILDFIRE_SMOKE_ID = Pyromania.id("wildfire_smoke");
	private static final double MAX_RANGE_SQ = 220.0 * 220.0;
	private static final long CELL_COOLDOWN_TICKS = 22L;

	private static final Map<RegistryKey<World>, Map<Long, Long>> CELL_LAST_PLUME = new HashMap<>();

	private WildfireSmokeNetworking() {
	}

	public static void registerServerLifecycle() {
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> CELL_LAST_PLUME.clear());
	}

	public static void trySpawnSmokePlume(ServerWorld world, BlockPos pos) {
		trySpawnSmokePlume(world, pos, CELL_COOLDOWN_TICKS, 1);
	}

	public static void trySpawnCalderaPlume(ServerWorld world, BlockPos pos) {
		trySpawnSmokePlume(world, pos, 12L, 2);
	}

	private static void trySpawnSmokePlume(ServerWorld world, BlockPos pos, long cooldownTicks, int puffs) {
		long time = world.getTime();
		long cellKey = (((long) (pos.getX() >> 3)) << 32) ^ ((pos.getZ() >> 3) & 0xFFFFFFFFL);
		Map<Long, Long> map = CELL_LAST_PLUME.computeIfAbsent(world.getRegistryKey(), k -> new HashMap<>());
		long last = map.getOrDefault(cellKey, -1000L);
		if (time - last < cooldownTicks) {
			return;
		}
		map.put(cellKey, time);
		if (map.size() > 512) {
			map.entrySet().removeIf(entry -> time - entry.getValue() > 200L);
		}

		for (int i = 0; i < puffs; i++) {
			double x = pos.getX() + 0.5 + (world.random.nextDouble() - 0.5) * 2.2;
			double y = pos.getY() + 1.2 + i * 0.9;
			double z = pos.getZ() + 0.5 + (world.random.nextDouble() - 0.5) * 2.2;
			float vx = (float) ((world.random.nextDouble() - 0.5) * 0.035);
			float vy = (float) (0.14 + world.random.nextDouble() * 0.06);
			float vz = (float) ((world.random.nextDouble() - 0.5) * 0.035);

			for (ServerPlayerEntity player : world.getPlayers()) {
				if (player.squaredDistanceTo(x, y, z) <= MAX_RANGE_SQ) {
					PacketByteBuf buf = PacketByteBufs.create();
					buf.writeDouble(x);
					buf.writeDouble(y);
					buf.writeDouble(z);
					buf.writeFloat(vx);
					buf.writeFloat(vy);
					buf.writeFloat(vz);
					ServerPlayNetworking.send(player, WILDFIRE_SMOKE_ID, buf);
				}
			}
		}
	}

	@Environment(EnvType.CLIENT)
	public static void registerClientReceiver() {
		ClientPlayNetworking.registerGlobalReceiver(WILDFIRE_SMOKE_ID, (client, handler, buf, responseSender) -> {
			double x = buf.readDouble();
			double y = buf.readDouble();
			double z = buf.readDouble();
			float vx = buf.readFloat();
			float vy = buf.readFloat();
			float vz = buf.readFloat();

			client.execute(() -> {
				if (client.world != null) {
					client.particleManager.addParticle(ModParticles.WILDFIRE_SMOKE, x, y, z, vx, vy, vz);
				}
			});
		});
	}
}
