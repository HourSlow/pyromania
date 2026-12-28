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

public class CalderaBasaltSpireFeature extends Feature<DefaultFeatureConfig> {
	public CalderaBasaltSpireFeature(Codec<DefaultFeatureConfig> configCodec) {
		super(configCodec);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
		StructureWorldAccess world = context.getWorld();
		Random random = context.getRandom();
		BlockPos origin = world.getTopPosition(Heightmap.Type.WORLD_SURFACE_WG, context.getOrigin());

		if (origin.getY() <= 63 || origin.getY() > 210) {
			return false;
		}
		if (CalderaPathHelper.isNearLavaPath(origin.getX(), origin.getZ())) {
			return false;
		}
		BlockState below = world.getBlockState(origin.down());
		if (!below.isOpaqueFullCube(world, origin.down()) || below.isOf(Blocks.LAVA)) {
			return false;
		}

		float roll = random.nextFloat();
		if (roll < 0.14f) {
			return generateFumarole(world, origin, random);
		}
		if (roll < 0.44f) {
			return generateTallSpike(world, origin, random);
		}
		if (roll < 0.68f) {
			return generateLeaningSpike(world, origin, random);
		}
		return generateColumnCluster(world, origin, random);
	}

	private static boolean generateTallSpike(StructureWorldAccess world, BlockPos origin, Random random) {
		int height = 8 + random.nextInt(12);
		float baseRadius = 1.6f + random.nextFloat() * 1.6f;
		BlockPos.Mutable pos = new BlockPos.Mutable();

		for (int dy = -3; dy <= height; dy++) {
			float progress = Math.max(0.0f, dy / (float) height);
			float r = baseRadius * (1.0f - progress * 0.88f);
			int bound = MathHelper.ceil(r);
			for (int dx = -bound; dx <= bound; dx++) {
				for (int dz = -bound; dz <= bound; dz++) {
					float distSq = dx * dx + dz * dz;
					if (distSq > r * r + (random.nextFloat() * 0.45f)) {
						continue;
					}
					pos.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
					if (dy < 0 && world.getBlockState(pos).isOpaqueFullCube(world, pos)) {
						continue;
					}
					BlockState state = pickSpireBlock(random, progress);
					world.setBlockState(pos, state, 2);
				}
			}
		}

		return true;
	}

	private static boolean generateLeaningSpike(StructureWorldAccess world, BlockPos origin, Random random) {
		int length = 7 + random.nextInt(10);
		double angle = random.nextDouble() * Math.PI * 2.0;
		double leanX = Math.cos(angle) * (0.28 + random.nextDouble() * 0.32);
		double leanZ = Math.sin(angle) * (0.28 + random.nextDouble() * 0.32);
		float baseRadius = 1.3f + random.nextFloat() * 1.1f;
		BlockPos.Mutable pos = new BlockPos.Mutable();

		for (int step = -2; step <= length; step++) {
			float progress = Math.max(0.0f, step / (float) length);
			double cx = origin.getX() + leanX * step;
			double cy = origin.getY() + step * 0.92;
			double cz = origin.getZ() + leanZ * step;
			float r = Math.max(0.55f, baseRadius * (1.0f - progress * 0.78f));
			int bound = MathHelper.ceil(r);

			for (int dx = -bound; dx <= bound; dx++) {
				for (int dz = -bound; dz <= bound; dz++) {
					if (dx * dx + dz * dz > r * r + 0.25f) {
						continue;
					}
					pos.set(MathHelper.floor(cx) + dx, MathHelper.floor(cy), MathHelper.floor(cz) + dz);
					world.setBlockState(pos, pickSpireBlock(random, progress), 2);
				}
			}
		}

		return true;
	}

	private static boolean generateColumnCluster(StructureWorldAccess world, BlockPos origin, Random random) {
		int columns = 6 + random.nextInt(7);
		int mainHeight = 5 + random.nextInt(8);
		BlockPos.Mutable pos = new BlockPos.Mutable();

		for (int i = 0; i < columns; i++) {
			int ox = i == 0 ? 0 : random.nextInt(7) - 3;
			int oz = i == 0 ? 0 : random.nextInt(7) - 3;
			int wx = origin.getX() + ox;
			int wz = origin.getZ() + oz;
			int gy = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, wx, wz);
			if (Math.abs(gy - origin.getY()) > 6) {
				continue;
			}
			pos.set(wx, gy - 1, wz);
			if (!world.getBlockState(pos).isOpaqueFullCube(world, pos)) {
				continue;
			}

			int dist = Math.abs(ox) + Math.abs(oz);
			int h = Math.max(2, mainHeight - dist + random.nextInt(4) - 1);
			float roll = random.nextFloat();
			BlockState colState = roll < 0.55f
					? Blocks.BASALT.getDefaultState()
					: (roll < 0.82f ? Blocks.SMOOTH_BASALT.getDefaultState() : Blocks.BLACKSTONE.getDefaultState());

			for (int y = gy - 2; y < gy + h; y++) {
				pos.set(wx, y, wz);
				world.setBlockState(pos, colState, 2);
			}
		}

		return true;
	}

	private static boolean generateFumarole(StructureWorldAccess world, BlockPos origin, Random random) {
		int chimneyHeight = 2 + random.nextInt(4);
		BlockPos.Mutable pos = new BlockPos.Mutable();

		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				int dist = Math.abs(dx) + Math.abs(dz);
				if (dist == 0) {
					for (int y = -1; y < chimneyHeight; y++) {
						pos.set(origin.getX(), origin.getY() + y, origin.getZ());
						world.setBlockState(pos, Blocks.MAGMA_BLOCK.getDefaultState(), 2);
					}
					pos.set(origin.getX(), origin.getY() + chimneyHeight, origin.getZ());
					if (world.getBlockState(pos).isAir()) {
						world.setBlockState(pos, Blocks.FIRE.getDefaultState(), 2);
					}
				} else if (dist == 1) {
					int h = chimneyHeight - (random.nextFloat() < 0.45f ? 1 : 0);
					for (int y = -2; y < h; y++) {
						pos.set(origin.getX() + dx, origin.getY() + y, origin.getZ() + dz);
						world.setBlockState(pos, random.nextFloat() < 0.55f ? Blocks.BASALT.getDefaultState() : Blocks.BLACKSTONE.getDefaultState(), 2);
					}
				} else if (random.nextFloat() < 0.5f) {
					pos.set(origin.getX() + dx, origin.getY() - 1, origin.getZ() + dz);
					world.setBlockState(pos, Blocks.SMOOTH_BASALT.getDefaultState(), 2);
					pos.set(origin.getX() + dx, origin.getY(), origin.getZ() + dz);
					world.setBlockState(pos, Blocks.BASALT.getDefaultState(), 2);
				}
			}
		}

		return true;
	}

	private static BlockState pickSpireBlock(Random random, float heightProgress) {
		float roll = random.nextFloat();
		if (heightProgress < 0.22f && roll < 0.14f) {
			return Blocks.MAGMA_BLOCK.getDefaultState();
		}
		if (roll < 0.52f) {
			return Blocks.BASALT.getDefaultState();
		}
		if (roll < 0.78f) {
			return Blocks.BLACKSTONE.getDefaultState();
		}
		return Blocks.SMOOTH_BASALT.getDefaultState();
	}
}
