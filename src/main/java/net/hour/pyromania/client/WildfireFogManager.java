package net.hour.pyromania.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

@Environment(EnvType.CLIENT)
public final class WildfireFogManager {
	private static float targetSmog = 0.0f;
	private static float prevSmog = 0.0f;
	private static float currentSmog = 0.0f;

	private WildfireFogManager() {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(WildfireFogManager::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			targetSmog = 0.0f;
			prevSmog = 0.0f;
			currentSmog = 0.0f;
		});
	}

	public static float getSmogIntensity(float tickDelta) {
		return MathHelper.lerp(tickDelta, prevSmog, currentSmog);
	}

	private static void tick(MinecraftClient client) {
		prevSmog = currentSmog;
		if (client.player == null || client.world == null) {
			targetSmog = 0.0f;
			currentSmog = 0.0f;
			return;
		}

		long time = client.world.getTime();
		if (time % 5 == 0) {
			targetSmog = measureBigFireSmog(client);
		}

		float rate = targetSmog > currentSmog ? 0.055f : 0.035f;
		currentSmog += (targetSmog - currentSmog) * rate;
		if (currentSmog < 0.005f && targetSmog == 0.0f) {
			currentSmog = 0.0f;
		}

		if (currentSmog > 0.4f && time % 6 == 0) {
			double px = client.player.getX() + (client.world.random.nextDouble() - 0.5) * 10.0;
			double py = client.player.getEyeY() + (client.world.random.nextDouble() - 0.3) * 5.0;
			double pz = client.player.getZ() + (client.world.random.nextDouble() - 0.5) * 10.0;
			client.world.addParticle(
					client.world.random.nextBoolean() ? ParticleTypes.ASH : ParticleTypes.WHITE_ASH,
					px, py, pz,
					(client.world.random.nextDouble() - 0.5) * 0.02,
					0.03 + client.world.random.nextDouble() * 0.02,
					(client.world.random.nextDouble() - 0.5) * 0.02
			);
		}
	}

	private static float measureBigFireSmog(MinecraftClient client) {
		BlockPos origin = client.player.getBlockPos();
		BlockPos.Mutable mutable = new BlockPos.Mutable();
		float fireScore = 0.0f;

		for (int dx = -8; dx <= 8; dx++) {
			for (int dz = -8; dz <= 8; dz++) {
				if (dx * dx + dz * dz > 72) {
					continue;
				}
				for (int dy = -6; dy <= 4; dy++) {
					mutable.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
					if (client.world.getBlockState(mutable).getBlock() instanceof AbstractFireBlock) {
						fireScore += dy <= 0 ? 1.15f : 0.85f;
						if (fireScore >= 26.0f) {
							return 1.0f;
						}
					}
				}
			}
		}

		if (fireScore < 5.0f) {
			return 0.0f;
		}
		return MathHelper.clamp((fireScore - 5.0f) / 19.0f, 0.0f, 1.0f);
	}
}
