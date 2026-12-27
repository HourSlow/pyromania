package net.hour.pyromania.mixin;

import net.hour.pyromania.registry.ModParticles;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractFireBlock.class)
public class AbstractFireBlockMixin {
	@Inject(method = "randomDisplayTick", at = @At("TAIL"))
	private void pyromania$spawnRisingEmbers(BlockState state, World world, BlockPos pos, Random random, CallbackInfo ci) {
		boolean isSoul = state.isOf(Blocks.SOUL_FIRE);
		int nearbyFires = countAdjacentFires(world, pos);

		if (random.nextInt(nearbyFires >= 3 ? 2 : 4) == 0) {
			double x = pos.getX() + 0.15 + random.nextDouble() * 0.7;
			double y = pos.getY() + 0.35 + random.nextDouble() * 0.45;
			double z = pos.getZ() + 0.15 + random.nextDouble() * 0.7;
			double vx = (random.nextDouble() - 0.5) * 0.035;
			double vy = (nearbyFires >= 3 ? 0.08 : 0.05) + random.nextDouble() * 0.06;
			double vz = (random.nextDouble() - 0.5) * 0.035;

			if (isSoul) {
				world.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, vx, vy, vz);
			} else if (random.nextInt(4) == 0) {
				world.addParticle(ParticleTypes.LAVA, x, y, z, 0.0, 0.0, 0.0);
			} else {
				world.addParticle(ParticleTypes.SMALL_FLAME, x, y, z, vx, vy, vz);
			}
		}

		if (nearbyFires >= 3) {
			if (nearbyFires >= 4 && random.nextInt(28) == 0) {
				double x = pos.getX() + 0.2 + random.nextDouble() * 0.6;
				double y = pos.getY() + 1.2;
				double z = pos.getZ() + 0.2 + random.nextDouble() * 0.6;
				world.addImportantParticle(
						ModParticles.WILDFIRE_SMOKE,
						true,
						x, y, z,
						(random.nextDouble() - 0.5) * 0.025,
						0.13 + random.nextDouble() * 0.04,
						(random.nextDouble() - 0.5) * 0.025
				);
			}
			if (random.nextInt(10) == 0) {
				double x = pos.getX() + 0.15 + random.nextDouble() * 0.7;
				double y = pos.getY() + 0.75;
				double z = pos.getZ() + 0.15 + random.nextDouble() * 0.7;
				world.addParticle(
						random.nextBoolean() ? ParticleTypes.LARGE_SMOKE : ParticleTypes.WHITE_ASH,
						x, y, z,
						(random.nextDouble() - 0.5) * 0.03,
						0.09 + random.nextDouble() * 0.05,
						(random.nextDouble() - 0.5) * 0.03
				);
			}
		}

		if (world.getBlockState(pos.down()).isAir() && random.nextInt(4) == 0) {
			double x = pos.getX() + 0.2 + random.nextDouble() * 0.6;
			double y = pos.getY() + 0.05;
			double z = pos.getZ() + 0.2 + random.nextDouble() * 0.6;
			if (isSoul) {
				world.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 0.0, -0.06, 0.0);
			} else {
				world.addParticle(ParticleTypes.FALLING_LAVA, x, y, z, 0.0, 0.0, 0.0);
			}
		}
	}

	@Unique
	private static int countAdjacentFires(World world, BlockPos pos) {
		int count = 0;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx == 0 && dz == 0) {
					continue;
				}
				if (world.getBlockState(pos.add(dx, 0, dz)).getBlock() instanceof AbstractFireBlock) {
					count++;
				}
			}
		}
		return count;
	}
}
