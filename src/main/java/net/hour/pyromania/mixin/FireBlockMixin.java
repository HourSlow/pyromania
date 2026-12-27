package net.hour.pyromania.mixin;

import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.hour.pyromania.block.FuelDrumBlock;
import net.hour.pyromania.combat.OilManager;
import net.hour.pyromania.network.ScorchDecalNetworking;
import net.hour.pyromania.network.WildfireSmokeNetworking;
import net.hour.pyromania.registry.ModBlocks;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FireBlock;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireBlock.class)
public class FireBlockMixin {
	@Unique
	private static final ThreadLocal<BlockState> PYROMANIA$BEFORE_BURN = new ThreadLocal<>();

	@Inject(method = "trySpreadingFire", at = @At("HEAD"))
	private void pyromania$captureBeforeBurn(
			World world,
			BlockPos pos,
			int spreadFactor,
			Random random,
			int currentAge,
			CallbackInfo ci
	) {
		PYROMANIA$BEFORE_BURN.set(world.getBlockState(pos));
	}

	@Inject(method = "trySpreadingFire", at = @At("RETURN"))
	private void pyromania$afterBurnBlock(
			World world,
			BlockPos pos,
			int spreadFactor,
			Random random,
			int currentAge,
			CallbackInfo ci
	) {
		BlockState before = PYROMANIA$BEFORE_BURN.get();
		PYROMANIA$BEFORE_BURN.remove();
		if (before == null || !(world instanceof ServerWorld serverWorld)) {
			return;
		}
		BlockState after = world.getBlockState(pos);
		if (before.getBlock() == after.getBlock()) {
			return;
		}
		if (before.isIn(BlockTags.LOGS_THAT_BURN) && random.nextFloat() < 0.55f) {
			ItemEntity charcoal = new ItemEntity(
					serverWorld,
					pos.getX() + 0.5,
					pos.getY() + 0.5,
					pos.getZ() + 0.5,
					new ItemStack(Items.CHARCOAL)
			);
			charcoal.setVelocity(
					(random.nextDouble() - 0.5) * 0.14,
					0.22,
					(random.nextDouble() - 0.5) * 0.14
			);
			serverWorld.spawnEntity(charcoal);
		}
		ScorchDecalNetworking.sendScorchDecal(serverWorld, pos, 1.35f, 140);
	}

	@Inject(method = "scheduledTick", at = @At("TAIL"))
	private void pyromania$onFireScheduledTick(
			BlockState state,
			ServerWorld world,
			BlockPos pos,
			Random random,
			CallbackInfo ci
	) {
		if (!world.getBlockState(pos).isOf(Blocks.FIRE)) {
			BlockPos below = pos.down();
			if (Block.isFaceFullSquare(world.getBlockState(below).getCollisionShape(world, below), Direction.UP)) {
				ScorchDecalNetworking.sendScorchDecal(world, pos, 1.1f, 120);
			}
			return;
		}

		if (random.nextFloat() < 0.4f && hasAdjacentFlammable(world, pos)) {
			ScorchDecalNetworking.sendScorchDecal(world, pos, 1.15f, 100);
		}

		if (countAdjacentFires(world, pos) >= 3) {
			WildfireSmokeNetworking.trySpawnSmokePlume(world, pos);
		}

		if (world.getGameRules().getBoolean(GameRules.DO_FIRE_TICK)
				&& world.getBlockState(pos.down()).isAir()
				&& random.nextFloat() < 0.25f) {
			tryDropBurningEmber(world, pos);
		}

		int dx = random.nextInt(3) - 1;
		int dy = random.nextInt(3) - 1;
		int dz = random.nextInt(3) - 1;
		if (dx == 0 && dy == 0 && dz == 0) {
			return;
		}
		BlockPos targetPos = pos.add(dx, dy, dz);
		BlockState targetState = world.getBlockState(targetPos);

		if (targetState.isOf(Blocks.SNOW) || targetState.isOf(Blocks.POWDER_SNOW)) {
			world.removeBlock(targetPos, false);
			world.spawnParticles(ParticleTypes.CLOUD,
					targetPos.getX() + 0.5, targetPos.getY() + 0.25, targetPos.getZ() + 0.5,
					1, 0.2, 0.1, 0.2, 0.02);
		} else if (targetState.isOf(Blocks.ICE) || targetState.isOf(Blocks.FROSTED_ICE)) {
			if (world.getDimension().ultrawarm()) {
				world.removeBlock(targetPos, false);
			} else {
				world.setBlockState(targetPos, Blocks.WATER.getDefaultState(), 3);
				world.updateNeighbor(targetPos, Blocks.WATER, targetPos);
			}
			world.spawnParticles(ParticleTypes.CLOUD,
					targetPos.getX() + 0.5, targetPos.getY() + 0.5, targetPos.getZ() + 0.5,
					2, 0.2, 0.2, 0.2, 0.02);
		} else if (targetState.isOf(ModBlocks.OIL_LAYER)) {
			OilManager.queueOilIgnition(world, targetPos, null, 2);
		} else if (targetState.isOf(ModBlocks.FUEL_DRUM)) {
			FuelDrumBlock.scheduleDetonation(world, targetPos, 3, null, true);
		}
	}

	@Unique
	private static int countAdjacentFires(ServerWorld world, BlockPos pos) {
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

	@Unique
	private static boolean hasAdjacentFlammable(ServerWorld world, BlockPos pos) {
		for (Direction dir : Direction.values()) {
			BlockState neighbor = world.getBlockState(pos.offset(dir));
			if (FlammableBlockRegistry.getDefaultInstance().get(neighbor.getBlock()).getBurnChance() > 0) {
				return true;
			}
		}
		return false;
	}

	@Unique
	private static void tryDropBurningEmber(ServerWorld world, BlockPos firePos) {
		for (int dy = 1; dy <= 6; dy++) {
			BlockPos check = firePos.down(dy);
			BlockState state = world.getBlockState(check);
			if (state.isAir()) {
				continue;
			}
			if (state.isOf(ModBlocks.OIL_LAYER)) {
				OilManager.queueOilIgnition(world, check, null, 2);
				return;
			}
			if (state.isOf(ModBlocks.FUEL_DRUM)) {
				FuelDrumBlock.scheduleDetonation(world, check, 3, null, true);
				return;
			}
			if (FlammableBlockRegistry.getDefaultInstance().get(state.getBlock()).getBurnChance() > 0) {
				BlockPos above = check.up();
				if (world.getBlockState(above).isAir() && AbstractFireBlock.canPlaceAt(world, above, Direction.UP)) {
					world.setBlockState(above, AbstractFireBlock.getState(world, above), Block.NOTIFY_ALL);
					world.spawnParticles(ParticleTypes.FLAME,
							above.getX() + 0.5, above.getY() + 0.2, above.getZ() + 0.5,
							2, 0.15, 0.1, 0.15, 0.03);
				}
			}
			return;
		}
	}
}
