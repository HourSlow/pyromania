package net.hour.pyromania.world;

import com.mojang.serialization.Codec;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

public class CalderaLavaPoolFeature extends Feature<DefaultFeatureConfig> {
	public CalderaLavaPoolFeature(Codec<DefaultFeatureConfig> configCodec) {
		super(configCodec);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
		StructureWorldAccess world = context.getWorld();
		Random random = context.getRandom();
		BlockPos origin = world.getTopPosition(Heightmap.Type.WORLD_SURFACE_WG, context.getOrigin());

		int surfaceY = origin.getY();
		if (surfaceY <= 64 || surfaceY > 180) {
			return false;
		}
		if (CalderaPathHelper.isNearLavaPath(origin.getX(), origin.getZ())) {
			return false;
		}
		if (!world.getBlockState(origin.down()).isOpaqueFullCube(world, origin.down())) {
			return false;
		}

		int radius = 3 + random.nextInt(4);
		double lobeOffX = (random.nextDouble() - 0.5) * 2.4;
		double lobeOffZ = (random.nextDouble() - 0.5) * 2.4;
		double phase = random.nextDouble() * Math.PI * 2.0;

		int lavaY = surfaceY - 1;
		BlockPos.Mutable pos = new BlockPos.Mutable();

		for (int dx = -radius - 2; dx <= radius + 2; dx++) {
			for (int dz = -radius - 2; dz <= radius + 2; dz++) {
				int gy = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, origin.getX() + dx, origin.getZ() + dz);
				if (gy < lavaY - 2) {
					return false;
				}
			}
		}

		for (int dx = -radius - 2; dx <= radius + 2; dx++) {
			for (int dz = -radius - 2; dz <= radius + 2; dz++) {
				double d1 = Math.sqrt(dx * dx + dz * dz);
				double d2 = Math.sqrt((dx - lobeOffX) * (dx - lobeOffX) + (dz - lobeOffZ) * (dz - lobeOffZ));
				double dist = Math.min(d1, d2 * 1.15);
				double angle = Math.atan2(dz, dx);
				double localR = radius * (1.0 + Math.sin(angle * 3.0 + phase) * 0.16);

				int wx = origin.getX() + dx;
				int wz = origin.getZ() + dz;

				if (dist <= localR) {
					pos.set(wx, lavaY - 2, wz);
					world.setBlockState(pos, Blocks.BLACKSTONE.getDefaultState(), 2);
					pos.set(wx, lavaY - 1, wz);
					world.setBlockState(pos, random.nextFloat() < 0.45f ? Blocks.MAGMA_BLOCK.getDefaultState() : Blocks.OBSIDIAN.getDefaultState(), 2);
					pos.set(wx, lavaY, wz);
					world.setBlockState(pos, Blocks.LAVA.getDefaultState(), 2);

					for (int y = lavaY + 1; y <= lavaY + 3; y++) {
						pos.set(wx, y, wz);
						if (!world.getBlockState(pos).isAir()) {
							world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
						}
					}
				} else if (dist <= localR + 1.45) {
					pos.set(wx, lavaY - 1, wz);
					world.setBlockState(pos, Blocks.BLACKSTONE.getDefaultState(), 2);
					pos.set(wx, lavaY, wz);
					world.setBlockState(pos, pickPoolRim(random), 2);
				}
			}
		}

		return true;
	}

	private static BlockState pickPoolRim(Random random) {
		float roll = random.nextFloat();
		if (roll < 0.42f) {
			return Blocks.MAGMA_BLOCK.getDefaultState();
		}
		if (roll < 0.65f) {
			return Blocks.OBSIDIAN.getDefaultState();
		}
		if (roll < 0.85f) {
			return Blocks.SMOOTH_BASALT.getDefaultState();
		}
		return Blocks.BLACKSTONE.getDefaultState();
	}
}
