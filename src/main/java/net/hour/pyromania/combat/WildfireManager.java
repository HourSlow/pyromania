package net.hour.pyromania.combat;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

import java.util.ArrayList;
import java.util.List;

public final class WildfireManager {
	private WildfireManager() {
	}

	public static void register() {
		ServerTickEvents.END_WORLD_TICK.register(WildfireManager::tickWorld);
	}

	private static void tickWorld(ServerWorld world) {
		if (world.getTime() % 5 != 0) {
			return;
		}

		List<LivingEntity> burning = new ArrayList<>();
		for (Entity entity : world.iterateEntities()) {
			if (entity instanceof LivingEntity living
					&& living.isAlive()
					&& !living.isSpectator()
					&& !living.isTouchingWater()
					&& (living.isOnFire() || living.getFireTicks() > 0)) {
				burning.add(living);
			}
		}

		for (LivingEntity source : burning) {
			if (!source.isAlive()) {
				continue;
			}
			int remainingSeconds = source.getFireTicks() / 20;
			if (remainingSeconds < 2) {
				continue;
			}
			int spreadSeconds = Math.max(2, Math.min(5, remainingSeconds - 1));

			List<Entity> neighbors = world.getOtherEntities(
					source,
					source.getBoundingBox().expand(0.45),
					e -> e instanceof LivingEntity l
							&& l.isAlive()
							&& !l.isSpectator()
							&& !l.isFireImmune()
							&& !l.isTouchingWater()
							&& !l.isOnFire()
							&& l.getFireTicks() <= 0
			);

			for (Entity neighbor : neighbors) {
				LivingEntity target = (LivingEntity) neighbor;
				if (target instanceof PlayerEntity player && player.getAbilities().creativeMode) {
					continue;
				}
				target.setOnFireFor(spreadSeconds);
				double mx = (source.getX() + target.getX()) * 0.5;
				double my = (source.getBodyY(0.5) + target.getBodyY(0.5)) * 0.5;
				double mz = (source.getZ() + target.getZ()) * 0.5;
				world.spawnParticles(ParticleTypes.FLAME, mx, my, mz, 2, 0.2, 0.2, 0.2, 0.04);
				world.playSound(null, mx, my, mz,
						SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 0.28f, 1.4f);
			}
		}
	}
}
