package net.hour.pyromania.combat;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.hour.pyromania.block.OilLayerBlock;
import net.hour.pyromania.network.WildfireSmokeNetworking;
import net.hour.pyromania.world.ModBiomes;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class WildfireManager {
	private WildfireManager() {
	}

	public static void register() {
		ServerTickEvents.END_WORLD_TICK.register(WildfireManager::tickWorld);
	}

	private static void tickWorld(ServerWorld world) {
		long time = world.getTime();
		if (time % 2 == 0) {
			tickThermalUpdrafts(world, time);
		}
		if (time % 8 == 0) {
			tickFirePanic(world);
		}
		if (time % 4 == 0) {
			tickCalderaSmoke(world, time);
		}
		if (time % 5 != 0) {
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

	private static void tickFirePanic(ServerWorld world) {
		for (Entity entity : world.iterateEntities()) {
			if (!(entity instanceof PathAwareEntity mob)
					|| !mob.isAlive()
					|| mob.isFireImmune()
					|| mob.hasStatusEffect(StatusEffects.FIRE_RESISTANCE)
					|| mob instanceof WitherEntity
					|| mob instanceof WardenEntity
					|| mob instanceof RavagerEntity) {
				continue;
			}

			boolean burning = mob.isOnFire() || mob.getFireTicks() > 0;
			if (burning) {
				boolean shouldPanic = !(mob instanceof HostileEntity)
						|| BurnEscalationManager.getHeat(mob) >= BurnEscalationManager.TIER_BURNING;
				if (shouldPanic && (mob.getNavigation().isIdle() || world.random.nextInt(3) == 0)) {
					BlockPos water = findNearestWater(world, mob.getBlockPos(), 6);
					if (water != null) {
						mob.getNavigation().startMovingTo(water.getX() + 0.5, water.getY(), water.getZ() + 0.5, 1.4);
					} else {
						double angle = world.random.nextDouble() * Math.PI * 2.0;
						double dist = 5.0 + world.random.nextDouble() * 3.5;
						double tx = mob.getX() + Math.cos(angle) * dist;
						double tz = mob.getZ() + Math.sin(angle) * dist;
						mob.getNavigation().startMovingTo(tx, mob.getY(), tz, 1.35);
					}
				}
			} else if (mob instanceof PassiveEntity && mob.getNavigation().isIdle()) {
				Vec3d fireCenter = findNearbyInferno(world, mob.getBlockPos());
				if (fireCenter != null) {
					Vec3d away = mob.getPos().subtract(fireCenter);
					Vec3d horiz = new Vec3d(away.x, 0.0, away.z);
					if (horiz.lengthSquared() < 1.0E-4) {
						double a = world.random.nextDouble() * Math.PI * 2.0;
						horiz = new Vec3d(Math.cos(a), 0.0, Math.sin(a));
					} else {
						horiz = horiz.normalize();
					}
					double tx = mob.getX() + horiz.x * 7.0;
					double tz = mob.getZ() + horiz.z * 7.0;
					mob.getNavigation().startMovingTo(tx, mob.getY(), tz, 1.3);
				}
			}
		}
	}

	@Nullable
	private static BlockPos findNearestWater(ServerWorld world, BlockPos center, int radius) {
		BlockPos best = null;
		double bestDistSq = Double.MAX_VALUE;
		for (int dx = -radius; dx <= radius; dx += 2) {
			for (int dy = -2; dy <= 1; dy++) {
				for (int dz = -radius; dz <= radius; dz += 2) {
					BlockPos check = center.add(dx, dy, dz);
					if (world.getFluidState(check).isIn(FluidTags.WATER)) {
						double dSq = check.getSquaredDistance(center);
						if (dSq < bestDistSq) {
							bestDistSq = dSq;
							best = check;
						}
					}
				}
			}
		}
		return best;
	}

	@Nullable
	private static Vec3d findNearbyInferno(ServerWorld world, BlockPos center) {
		int count = 0;
		double sx = 0;
		double sy = 0;
		double sz = 0;
		for (int dx = -3; dx <= 3; dx++) {
			for (int dy = -1; dy <= 2; dy++) {
				for (int dz = -3; dz <= 3; dz++) {
					BlockPos check = center.add(dx, dy, dz);
					if (world.getBlockState(check).getBlock() instanceof AbstractFireBlock) {
						count++;
						sx += check.getX() + 0.5;
						sy += check.getY() + 0.5;
						sz += check.getZ() + 0.5;
					}
				}
			}
		}
		if (count >= 2) {
			return new Vec3d(sx / count, sy / count, sz / count);
		}
		return null;
	}

	private static void tickCalderaSmoke(ServerWorld world, long time) {
		long step = time / 4L;
		for (ServerPlayerEntity player : world.getPlayers()) {
			if (player.isSpectator()) {
				continue;
			}
			int playerChunkX = player.getBlockX() >> 4;
			int playerChunkZ = player.getBlockZ() >> 4;
			int chunkRadius = 7;

			for (int dcx = -chunkRadius; dcx <= chunkRadius; dcx++) {
				for (int dcz = -chunkRadius; dcz <= chunkRadius; dcz++) {
					if (dcx * dcx + dcz * dcz > chunkRadius * chunkRadius) {
						continue;
					}
					int cx = playerChunkX + dcx;
					int cz = playerChunkZ + dcz;
					int chunkHash = (cx * 341873128) ^ (cz * 132897987);
					if (((chunkHash & 7) != (step & 7))) {
						continue;
					}
					if (!world.isChunkLoaded(cx, cz)) {
						continue;
					}

					int vx = (cx << 4) + ((chunkHash >>> 4) & 15);
					int vz = (cz << 4) + ((chunkHash >>> 8) & 15);
					int vy = world.getTopY(Heightmap.Type.WORLD_SURFACE, vx, vz);
					if (vy <= world.getBottomY() + 1) {
						continue;
					}
					BlockPos ventPos = new BlockPos(vx, vy, vz);
					if (!world.getBiome(ventPos).matchesKey(ModBiomes.CALDERA)) {
						continue;
					}

					BlockState at = world.getBlockState(ventPos);
					BlockState below = world.getBlockState(ventPos.down());
					boolean hotSpot = at.getBlock() instanceof AbstractFireBlock
							|| below.isOf(Blocks.LAVA)
							|| below.isOf(Blocks.MAGMA_BLOCK);
					if (hotSpot || ((chunkHash >>> 12) & 3) != 0) {
						WildfireSmokeNetworking.trySpawnCalderaPlume(world, ventPos);
					}
				}
			}
		}
	}

	private static void tickThermalUpdrafts(ServerWorld world, long time) {
		for (ServerPlayerEntity player : world.getPlayers()) {
			if (!player.isAlive() || player.isSpectator() || !player.isFallFlying()) {
				continue;
			}
			BlockPos base = player.getBlockPos();
			int fireCount = 0;
			for (int dy = 0; dy <= 6 && fireCount < 2; dy++) {
				for (int dx = -1; dx <= 1 && fireCount < 2; dx++) {
					for (int dz = -1; dz <= 1 && fireCount < 2; dz++) {
						if (OilLayerBlock.isFireSource(world.getBlockState(base.add(dx, -dy, dz)))) {
							fireCount++;
						}
					}
				}
			}
			if (fireCount >= 2) {
				Vec3d vel = player.getVelocity();
				double nextY = Math.min(0.72, vel.y + 0.085);
				player.setVelocity(vel.x, nextY, vel.z);
				player.velocityModified = true;
				if (time % 4 == 0) {
					world.spawnParticles(ParticleTypes.CLOUD,
							player.getX(), player.getY() - 0.3, player.getZ(),
							1, 0.3, 0.1, 0.3, 0.05);
				}
			}
		}
	}
}
