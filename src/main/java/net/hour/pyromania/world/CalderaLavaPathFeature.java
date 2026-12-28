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

public class CalderaLavaPathFeature extends Feature<DefaultFeatureConfig> {
	public CalderaLavaPathFeature(Codec<DefaultFeatureConfig> configCodec) {
		super(configCodec);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
		StructureWorldAccess world = context.getWorld();
		Random random = context.getRandom();
		BlockPos origin = context.getOrigin();
		int chunkX = (origin.getX() >> 4) << 4;
		int chunkZ = (origin.getZ() >> 4) << 4;

		BlockPos.Mutable pos = new BlockPos.Mutable();
		boolean placedAny = false;

		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int wx = chunkX + dx;
				int wz = chunkZ + dz;
				double dist = CalderaPathHelper.getChannelDistance(wx, wz);
				if (dist > CalderaPathHelper.PATH_RIM_THRESHOLD) {
					continue;
				}

				int rawTop = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, wx, wz) - 1;
				if (rawTop <= 63 || rawTop > 220) {
					continue;
				}

				pos.set(wx, rawTop, wz);
				if (!world.getBiome(pos).matchesKey(ModBiomes.CALDERA)) {
					continue;
				}

				BlockState topState = world.getBlockState(pos);
				if (!topState.isOpaqueFullCube(world, pos) && !topState.isOf(Blocks.LAVA)) {
					continue;
				}

				int targetY = rawTop;
				if (dist < CalderaPathHelper.PATH_CORE_THRESHOLD) {
					int n1 = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, wx + 1, wz) - 1;
					int n2 = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, wx - 1, wz) - 1;
					int n3 = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, wx, wz + 1) - 1;
					int n4 = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, wx, wz - 1) - 1;
					int avg = (rawTop * 2 + n1 + n2 + n3 + n4) / 6;
					if (avg > rawTop) {
						targetY = rawTop + 1;
					} else if (avg < rawTop && rawTop > 64) {
						targetY = rawTop - 1;
					}
				}

				BlockState surfaceBlock = dist < CalderaPathHelper.PATH_CORE_THRESHOLD
						? pickPathCoreBlock(random, dist)
						: pickPathRimBlock(random);

				for (int y = targetY - 2; y < targetY; y++) {
					pos.set(wx, y, wz);
					if (!world.getBlockState(pos).isOpaqueFullCube(world, pos)) {
						world.setBlockState(pos, Blocks.BLACKSTONE.getDefaultState(), 2);
					}
				}

				pos.set(wx, targetY, wz);
				world.setBlockState(pos, surfaceBlock, 2);

				int clearTop = Math.max(rawTop, targetY) + 3;
				for (int y = targetY + 1; y <= clearTop; y++) {
					pos.set(wx, y, wz);
					if (!world.getBlockState(pos).isAir()) {
						world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
					}
				}

				placedAny = true;
			}
		}

		return placedAny;
	}

	private static BlockState pickPathCoreBlock(Random random, double dist) {
		float roll = random.nextFloat();
		if (dist < 0.035 && roll < 0.34f) {
			return Blocks.OBSIDIAN.getDefaultState();
		}
		if (roll < 0.56f) {
			return Blocks.SMOOTH_BASALT.getDefaultState();
		}
		if (roll < 0.80f) {
			return Blocks.POLISHED_BLACKSTONE.getDefaultState();
		}
		if (roll < 0.92f) {
			return Blocks.OBSIDIAN.getDefaultState();
		}
		return Blocks.BLACKSTONE.getDefaultState();
	}

	private static BlockState pickPathRimBlock(Random random) {
		float roll = random.nextFloat();
		if (roll < 0.14f) {
			return Blocks.MAGMA_BLOCK.getDefaultState();
		}
		if (roll < 0.32f) {
			return Blocks.OBSIDIAN.getDefaultState();
		}
		if (roll < 0.68f) {
			return Blocks.BLACKSTONE.getDefaultState();
		}
		return Blocks.BASALT.getDefaultState();
	}
}
