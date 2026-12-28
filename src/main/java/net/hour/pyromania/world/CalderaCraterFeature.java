package net.hour.pyromania.world;

import com.mojang.serialization.Codec;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

public class CalderaCraterFeature extends Feature<DefaultFeatureConfig> {
	public CalderaCraterFeature(Codec<DefaultFeatureConfig> configCodec) {
		super(configCodec);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
		StructureWorldAccess world = context.getWorld();
		Random random = context.getRandom();
		BlockPos origin = world.getTopPosition(Heightmap.Type.WORLD_SURFACE_WG, context.getOrigin());

		int centerY = origin.getY();
		if (centerY <= 64 || centerY > 180) {
			return false;
		}
		if (CalderaPathHelper.isNearLavaPath(origin.getX(), origin.getZ())) {
			return false;
		}
		if (!world.getBlockState(origin.down()).isOpaqueFullCube(world, origin.down())) {
			return false;
		}

		int radius = 4 + random.nextInt(4);
		int depth = 2 + random.nextInt(3);
		boolean hasLavaCenter = random.nextFloat() < 0.75f;
		double phase = random.nextDouble() * Math.PI * 2.0;

		int lavaY = centerY - depth;
		BlockPos.Mutable pos = new BlockPos.Mutable();
		int scanR = radius + 2;

		for (int dx = -scanR; dx <= scanR; dx++) {
			for (int dz = -scanR; dz <= scanR; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				double angle = Math.atan2(dz, dx);
				double localR = radius * (1.0 + Math.sin(angle * 3.0 + phase) * 0.14 + Math.cos(angle * 5.0 - phase) * 0.08);
				if (dist > localR + 1.8) {
					continue;
				}

				int wx = origin.getX() + dx;
				int wz = origin.getZ() + dz;
				int groundY = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, wx, wz);
				if (Math.abs(groundY - centerY) > 6) {
					continue;
				}

				double rNorm = dist / localR;
				if (rNorm < 0.92) {
					double bowl = 1.0 - (rNorm / 0.92) * (rNorm / 0.92);
					int floorY = centerY - MathHelper.ceil(bowl * depth) - 1;

					for (int y = floorY - 2; y <= floorY; y++) {
						pos.set(wx, y, wz);
						if (y == floorY) {
							world.setBlockState(pos, pickCraterFloor(random, rNorm), 2);
						} else {
							world.setBlockState(pos, Blocks.BLACKSTONE.getDefaultState(), 2);
						}
					}

					for (int y = floorY + 1; y <= groundY + 3; y++) {
						pos.set(wx, y, wz);
						if (hasLavaCenter && y <= lavaY && rNorm < 0.56) {
							world.setBlockState(pos, Blocks.LAVA.getDefaultState(), 2);
						} else if (!world.getBlockState(pos).isAir()) {
							world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
						}
					}
				} else if (rNorm <= 1.22) {
					int rimHeight = (rNorm < 1.08 && random.nextFloat() < 0.72f) ? (1 + random.nextInt(2)) : 1;
					for (int y = groundY - 2; y < groundY + rimHeight; y++) {
						pos.set(wx, y, wz);
						world.setBlockState(pos, pickRimBlock(random), 2);
					}
					if (random.nextFloat() < 0.08f) {
						pos.set(wx, groundY + rimHeight - 1, wz);
						world.setBlockState(pos, Blocks.MAGMA_BLOCK.getDefaultState(), 2);
						pos.set(wx, groundY + rimHeight, wz);
						if (world.getBlockState(pos).isAir()) {
							world.setBlockState(pos, Blocks.FIRE.getDefaultState(), 2);
						}
					}
				}
			}
		}

		return true;
	}

	private static BlockState pickCraterFloor(Random random, double rNorm) {
		float roll = random.nextFloat();
		if (rNorm < 0.6 && roll < 0.42f) {
			return Blocks.MAGMA_BLOCK.getDefaultState();
		}
		if (roll < 0.35f) {
			return Blocks.SMOOTH_BASALT.getDefaultState();
		}
		if (roll < 0.70f) {
			return Blocks.BLACKSTONE.getDefaultState();
		}
		if (roll < 0.88f) {
			return Blocks.TUFF.getDefaultState();
		}
		return Blocks.OBSIDIAN.getDefaultState();
	}

	private static BlockState pickRimBlock(Random random) {
		float roll = random.nextFloat();
		if (roll < 0.45f) {
			return Blocks.BASALT.getDefaultState();
		}
		if (roll < 0.80f) {
			return Blocks.BLACKSTONE.getDefaultState();
		}
		return Blocks.SMOOTH_BASALT.getDefaultState();
	}
}
