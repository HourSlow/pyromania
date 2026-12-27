package net.hour.pyromania.block;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.hour.pyromania.combat.OilManager;
import net.hour.pyromania.entity.DragonsFuryFireballEntity;
import net.hour.pyromania.network.ScorchDecalNetworking;
import net.hour.pyromania.registry.ModBlocks;
import net.hour.pyromania.registry.ModParticles;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.AbstractFireballEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@SuppressWarnings("deprecation")
public class FuelDrumBlock extends Block {
	private static final Map<RegistryKey<World>, Map<BlockPos, PendingDrumTrigger>> PENDING_TRIGGERS = new HashMap<>();

	public FuelDrumBlock(Settings settings) {
		super(settings);
	}

	public static void registerLifecycle() {
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> PENDING_TRIGGERS.clear());
	}

	public static void scheduleDetonation(ServerWorld world, BlockPos pos, int delayTicks, @Nullable Entity igniter) {
		scheduleDetonation(world, pos, delayTicks, igniter, true);
	}

	public static void scheduleDetonation(
			ServerWorld world,
			BlockPos pos,
			int delayTicks,
			@Nullable Entity igniter,
			boolean ignitedByFire
	) {
		if (!world.getBlockState(pos).isOf(ModBlocks.FUEL_DRUM)) {
			return;
		}
		BlockPos immutable = pos.toImmutable();
		Map<BlockPos, PendingDrumTrigger> map = PENDING_TRIGGERS.computeIfAbsent(world.getRegistryKey(), k -> new HashMap<>());
		PendingDrumTrigger existing = map.get(immutable);
		UUID igniterId = igniter != null ? igniter.getUuid() : (existing != null ? existing.igniterUuid : null);
		boolean fireFlag = ignitedByFire || (existing != null && existing.ignitedByFire);
		map.put(immutable, new PendingDrumTrigger(igniterId, fireFlag));

		if (!world.getBlockTickScheduler().isQueued(pos, ModBlocks.FUEL_DRUM)) {
			world.scheduleBlockTick(pos, ModBlocks.FUEL_DRUM, Math.max(1, delayTicks));
			world.spawnParticles(
					fireFlag ? ParticleTypes.FLAME : ParticleTypes.SMOKE,
					pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
					3, 0.2, 0.1, 0.2, 0.04
			);
			world.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
					SoundEvents.ENTITY_TNT_PRIMED, SoundCategory.BLOCKS, 0.65f, 1.4f);
		}
	}

	public static void rupture(ServerWorld world, BlockPos pos, @Nullable Entity overrideIgniter, boolean ignitedByFire) {
		if (!world.getBlockState(pos).isOf(ModBlocks.FUEL_DRUM)) {
			return;
		}
		world.removeBlock(pos, false);
		PendingDrumTrigger pending = consumePending(world, pos);
		Entity igniter = overrideIgniter != null ? overrideIgniter
				: (pending != null && pending.igniterUuid != null ? world.getPlayerByUuid(pending.igniterUuid) : null);
		boolean fireFlag = ignitedByFire || (pending != null && pending.ignitedByFire);
		executeOilBurst(world, pos, igniter, fireFlag);
	}

	private static void executeOilBurst(ServerWorld world, BlockPos pos, @Nullable Entity igniter, boolean ignitedByFire) {
		Vec3d center = Vec3d.ofCenter(pos);

		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ModBlocks.OIL_LAYER.getDefaultState()),
				center.x, center.y, center.z, 12, 0.45, 0.45, 0.45, 0.2);
		world.spawnParticles(ModParticles.OIL_DROPLET, center.x, center.y + 0.25, center.z, 10, 0.45, 0.35, 0.45, 0.18);
		world.spawnParticles(ParticleTypes.POOF, center.x, center.y + 0.1, center.z, 4, 0.35, 0.25, 0.35, 0.06);
		if (ignitedByFire) {
			world.spawnParticles(ParticleTypes.FLAME, center.x, center.y + 0.2, center.z, 8, 0.4, 0.35, 0.4, 0.1);
		}

		world.playSound(null, center.x, center.y, center.z,
				SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 0.75f, 1.3f);
		world.playSound(null, center.x, center.y, center.z,
				SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 1.0f, 0.75f);
		world.playSound(null, center.x, center.y, center.z,
				SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 0.4f, 1.5f);

		OilManager.spawnOilBurstDroplets(world, center, igniter, 20);

		Box splashBox = new Box(
				center.x - 3.5, center.y - 2.0, center.z - 3.5,
				center.x + 3.5, center.y + 2.5, center.z + 3.5
		);
		List<Entity> nearby = world.getOtherEntities(null, splashBox,
				e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());
		for (Entity entity : nearby) {
			LivingEntity living = (LivingEntity) entity;
			if (living.getBoundingBox().getCenter().distanceTo(center) <= 3.5) {
				OilManager.applyOil(living, igniter);
			}
		}

		if (ignitedByFire) {
			ScorchDecalNetworking.sendScorchDecal(world, pos, 2.8f, 170);
			OilManager.scheduleDelayedOilIgnition(world, pos, 18, igniter);
		}
	}

	@Nullable
	private static PendingDrumTrigger consumePending(ServerWorld world, BlockPos pos) {
		Map<BlockPos, PendingDrumTrigger> map = PENDING_TRIGGERS.get(world.getRegistryKey());
		return map != null ? map.remove(pos) : null;
	}

	@Override
	public void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
		if (world instanceof ServerWorld serverWorld) {
			if (hasAdjacentFire(serverWorld, pos)) {
				scheduleDetonation(serverWorld, pos, 3, null, true);
			} else if (serverWorld.isReceivingRedstonePower(pos)) {
				scheduleDetonation(serverWorld, pos, 2, null, false);
			}
		}
	}

	@Override
	public void neighborUpdate(BlockState state, World world, BlockPos pos, Block sourceBlock, BlockPos sourcePos, boolean notify) {
		super.neighborUpdate(state, world, pos, sourceBlock, sourcePos, notify);
		if (world instanceof ServerWorld serverWorld) {
			if (hasAdjacentFire(serverWorld, pos)) {
				scheduleDetonation(serverWorld, pos, 3, null, true);
			} else if (serverWorld.isReceivingRedstonePower(pos)) {
				scheduleDetonation(serverWorld, pos, 2, null, false);
			}
		}
	}

	@Override
	public void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
		rupture(world, pos, null, false);
	}

	@Override
	public void onProjectileHit(World world, BlockState state, BlockHitResult hit, ProjectileEntity projectile) {
		if (world instanceof ServerWorld serverWorld) {
			boolean fire = projectile.isOnFire()
					|| projectile instanceof DragonsFuryFireballEntity
					|| projectile instanceof AbstractFireballEntity;
			rupture(serverWorld, hit.getBlockPos(), projectile.getOwner(), fire);
		}
	}

	@Override
	public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
		ItemStack stack = player.getStackInHand(hand);
		if (stack.isOf(Items.FLINT_AND_STEEL) || stack.isOf(Items.FIRE_CHARGE)) {
			if (world instanceof ServerWorld serverWorld) {
				if (!player.getAbilities().creativeMode) {
					if (stack.isOf(Items.FLINT_AND_STEEL)) {
						stack.damage(1, player, p -> p.sendToolBreakStatus(hand));
					} else {
						stack.decrement(1);
					}
				}
				scheduleDetonation(serverWorld, pos, 4, player, true);
			}
			return ActionResult.success(world.isClient);
		}
		return super.onUse(state, world, pos, player, hand, hit);
	}

	@Override
	public void onDestroyedByExplosion(World world, BlockPos pos, Explosion explosion) {
		if (world instanceof ServerWorld serverWorld) {
			PendingDrumTrigger pending = consumePending(serverWorld, pos);
			Entity attacker = explosion.getCausingEntity();
			boolean fire = pending != null && pending.ignitedByFire;
			executeOilBurst(serverWorld, pos, attacker, fire);
		}
	}

	private static boolean hasAdjacentFire(ServerWorld world, BlockPos pos) {
		for (Direction dir : Direction.values()) {
			if (OilLayerBlock.isFireSource(world.getBlockState(pos.offset(dir)))) {
				return true;
			}
		}
		return false;
	}

	private static final class PendingDrumTrigger {
		@Nullable
		final UUID igniterUuid;
		final boolean ignitedByFire;

		PendingDrumTrigger(@Nullable UUID igniterUuid, boolean ignitedByFire) {
			this.igniterUuid = igniterUuid;
			this.ignitedByFire = ignitedByFire;
		}
	}
}
