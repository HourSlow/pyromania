package net.hour.pyromania.combat;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.hour.pyromania.block.FuelDrumBlock;
import net.hour.pyromania.block.OilLayerBlock;
import net.hour.pyromania.network.OilBurnNetworking;
import net.hour.pyromania.network.ScorchDecalNetworking;
import net.hour.pyromania.registry.ModBlocks;
import net.hour.pyromania.registry.ModCriteria;
import net.hour.pyromania.registry.ModDamageTypes;
import net.hour.pyromania.registry.ModEffects;
import net.hour.pyromania.registry.ModParticles;
import net.minecraft.block.AbstractCandleBlock;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.CandleCakeBlock;
import net.minecraft.block.TntBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

public final class OilManager {
	public static final int OILED_DURATION_TICKS = 300;
	private static final int PUDDLE_BFS_DEPTH = 3;
	private static final double PUDDLE_MAX_DIST_SQ = 6.5;
	private static final int SPREAD_DELAY_TICKS = 2;
	private static final double CHAIN_RADIUS = 3.5;
	private static final float FLASH_DAMAGE = 8.0f;
	private static final int FLASH_AFTERBURN_SECONDS = 14;

	private static final Map<UUID, UUID> OILED_OWNER = new HashMap<>();
	private static final Map<RegistryKey<World>, Map<BlockPos, UUID>> OIL_BLOCK_OWNERS = new HashMap<>();
	private static final Map<RegistryKey<World>, List<PendingIgnition>> PENDING_IGNITIONS = new HashMap<>();
	private static final Map<RegistryKey<World>, Set<BlockPos>> QUEUED_POSITIONS = new HashMap<>();
	private static final Map<RegistryKey<World>, List<OilDroplet>> FALLING_DROPLETS = new HashMap<>();
	private static final Map<RegistryKey<World>, List<DelayedSpark>> DELAYED_SPARKS = new HashMap<>();
	private static final Set<UUID> DETONATING = new HashSet<>();

	private OilManager() {
	}

	public static void register() {
		ServerTickEvents.END_WORLD_TICK.register(OilManager::tickWorld);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			OILED_OWNER.clear();
			OIL_BLOCK_OWNERS.clear();
			PENDING_IGNITIONS.clear();
			QUEUED_POSITIONS.clear();
			FALLING_DROPLETS.clear();
			DELAYED_SPARKS.clear();
			DETONATING.clear();
		});
	}

	public static void applyOil(LivingEntity target, @Nullable Entity sourceOwner) {
		if (target.isTouchingWater()) {
			return;
		}
		target.addStatusEffect(new StatusEffectInstance(ModEffects.OILED, OILED_DURATION_TICKS, 0, false, true, true));
		if (sourceOwner != null) {
			OILED_OWNER.put(target.getUuid(), sourceOwner.getUuid());
		}
	}

	public static void applyOilFromBlock(ServerWorld world, BlockPos pos, LivingEntity target) {
		Entity owner = getBlockOwner(world, pos);
		applyOil(target, owner);
	}

	public static void clearOwner(UUID entityId) {
		OILED_OWNER.remove(entityId);
	}

	public static void clearBlockOwner(ServerWorld world, BlockPos pos) {
		Map<BlockPos, UUID> map = OIL_BLOCK_OWNERS.get(world.getRegistryKey());
		if (map != null) {
			map.remove(pos);
		}
	}

	@Nullable
	private static Entity getBlockOwner(ServerWorld world, BlockPos pos) {
		Map<BlockPos, UUID> map = OIL_BLOCK_OWNERS.get(world.getRegistryKey());
		if (map == null) {
			return null;
		}
		UUID ownerId = map.get(pos);
		return ownerId != null ? world.getPlayerByUuid(ownerId) : null;
	}

	public static void placeOilPuddle(ServerWorld world, BlockPos origin, @Nullable Entity owner) {
		placeOilPuddleWithRadius(world, origin, owner, PUDDLE_BFS_DEPTH, PUDDLE_MAX_DIST_SQ);
	}

	public static void spawnOilBurstDroplets(ServerWorld world, Vec3d center, @Nullable Entity owner, int count) {
		List<OilDroplet> droplets = FALLING_DROPLETS.computeIfAbsent(world.getRegistryKey(), k -> new ArrayList<>());
		UUID ownerId = owner != null ? owner.getUuid() : null;

		for (int i = 0; i < count; i++) {
			double angle = (Math.PI * 2.0 * i) / count + (world.random.nextDouble() - 0.5) * 0.4;
			double horizSpeed = 0.05 + world.random.nextDouble() * 0.42;
			double vertSpeed = 0.20 + world.random.nextDouble() * 0.36;
			Vec3d vel = new Vec3d(Math.cos(angle) * horizSpeed, vertSpeed, Math.sin(angle) * horizSpeed);
			Vec3d start = center.add(
					(world.random.nextDouble() - 0.5) * 0.35,
					0.1 + world.random.nextDouble() * 0.25,
					(world.random.nextDouble() - 0.5) * 0.35
			);
			droplets.add(new OilDroplet(start, vel, ownerId));
		}
	}

	public static void scheduleDelayedOilIgnition(ServerWorld world, BlockPos center, int delayTicks, @Nullable Entity igniter) {
		UUID igniterId = igniter != null ? igniter.getUuid() : null;
		DELAYED_SPARKS.computeIfAbsent(world.getRegistryKey(), k -> new ArrayList<>())
				.add(new DelayedSpark(center.toImmutable(), delayTicks, igniterId));
	}

	public static void placeSmallOilSplash(ServerWorld world, BlockPos origin, @Nullable Entity owner) {
		placeOilPuddleWithRadius(world, origin, owner, 1, 1.5);
	}

	public static void placeOilPuddleWithRadius(
			ServerWorld world,
			BlockPos origin,
			@Nullable Entity owner,
			int maxDepth,
			double maxDistSq
	) {
		BlockPos start = findOpenStart(world, origin);
		if (start == null) {
			return;
		}

		Map<BlockPos, UUID> ownerMap = OIL_BLOCK_OWNERS.computeIfAbsent(world.getRegistryKey(), k -> new HashMap<>());
		UUID ownerId = owner != null ? owner.getUuid() : null;

		Queue<BlockPos> queue = new ArrayDeque<>();
		Map<BlockPos, Integer> depths = new HashMap<>();
		BlockPos startImmutable = start.toImmutable();
		queue.add(startImmutable);
		depths.put(startImmutable, 0);

		while (!queue.isEmpty()) {
			BlockPos current = queue.poll();
			int depth = depths.get(current);

			double distSq = current.getSquaredDistance(startImmutable);
			if (distSq <= maxDistSq) {
				tryCoatBlock(world, current, distSq, ownerMap, ownerId);
			}

			if (depth >= maxDepth) {
				continue;
			}

			for (Direction dir : Direction.values()) {
				BlockPos next = current.offset(dir).toImmutable();
				if (depths.containsKey(next)) {
					continue;
				}
				if (next.getSquaredDistance(startImmutable) > maxDistSq) {
					continue;
				}
				if (isOpenForOil(world, next)) {
					depths.put(next, depth + 1);
					queue.add(next);
				}
			}
		}
	}

	@Nullable
	private static BlockPos findOpenStart(ServerWorld world, BlockPos origin) {
		if (isOpenForOil(world, origin)) {
			return origin;
		}
		for (Direction dir : Direction.values()) {
			BlockPos candidate = origin.offset(dir);
			if (isOpenForOil(world, candidate)) {
				return candidate;
			}
		}
		return null;
	}

	private static boolean isOpenForOil(ServerWorld world, BlockPos pos) {
		BlockState state = world.getBlockState(pos);
		if (state.isOf(ModBlocks.OIL_LAYER)) {
			return true;
		}
		if (!state.getFluidState().isEmpty()) {
			return false;
		}
		return state.isAir() || state.isReplaceable();
	}

	private static void tryCoatBlock(
			ServerWorld world,
			BlockPos pos,
			double distSq,
			Map<BlockPos, UUID> ownerMap,
			@Nullable UUID ownerId
	) {
		BlockState existing = world.getBlockState(pos);
		boolean alreadyOil = existing.isOf(ModBlocks.OIL_LAYER);
		BlockState nextState = alreadyOil ? existing.with(OilLayerBlock.AGE, 0) : ModBlocks.OIL_LAYER.getDefaultState();
		boolean addedFace = false;

		for (Direction dir : Direction.values()) {
			if (!OilLayerBlock.canAttachTo(world, pos, dir)) {
				continue;
			}
			BooleanProperty prop = OilLayerBlock.getProperty(dir);
			if (nextState.get(prop)) {
				addedFace = true;
				continue;
			}
			if (distSq <= 2.0 || world.random.nextFloat() <= 0.7f) {
				nextState = nextState.with(prop, true);
				addedFace = true;
			}
		}

		if (addedFace && OilLayerBlock.hasAnyFace(nextState)) {
			if (ownerId != null) {
				ownerMap.put(pos.toImmutable(), ownerId);
			}
			world.setBlockState(pos, nextState, Block.NOTIFY_ALL);
			if (alreadyOil) {
				world.scheduleBlockTick(pos, ModBlocks.OIL_LAYER, 60 + world.random.nextInt(40));
			}
		}
	}

	public static void tryIgniteOilBlocksNear(ServerWorld world, Vec3d pos, double radius, @Nullable Entity igniter) {
		BlockPos base = BlockPos.ofFloored(pos);
		int r = (int) Math.ceil(radius);
		int rSq = r * r + 1;

		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz > rSq) {
					continue;
				}
				for (int dy = -r; dy <= r; dy++) {
					BlockPos check = base.add(dx, dy, dz);
					if (world.getBlockState(check).isOf(ModBlocks.OIL_LAYER)) {
						queueOilIgnition(world, check, igniter, 0, true);
					}
				}
			}
		}
	}

	public static void igniteOilBlocks(ServerWorld world, BlockPos startPos, @Nullable Entity igniter) {
		queueOilIgnition(world, startPos, igniter, 0, true);
	}

	public static void queueOilIgnition(ServerWorld world, BlockPos pos, @Nullable Entity igniter, int delayTicks) {
		queueOilIgnition(world, pos, igniter, delayTicks, false);
	}

	private static void queueOilIgnition(
			ServerWorld world,
			BlockPos pos,
			@Nullable Entity igniter,
			int delayTicks,
			boolean initial
	) {
		if (!world.getBlockState(pos).isOf(ModBlocks.OIL_LAYER)) {
			return;
		}
		RegistryKey<World> key = world.getRegistryKey();
		BlockPos immutable = pos.toImmutable();
		Set<BlockPos> queued = QUEUED_POSITIONS.computeIfAbsent(key, k -> new HashSet<>());
		if (!queued.add(immutable)) {
			return;
		}
		UUID igniterId = igniter != null ? igniter.getUuid() : null;
		if (igniterId == null) {
			Entity owner = getBlockOwner(world, immutable);
			if (owner != null) {
				igniterId = owner.getUuid();
			}
		}
		PENDING_IGNITIONS.computeIfAbsent(key, k -> new ArrayList<>())
				.add(new PendingIgnition(immutable, null, delayTicks, igniterId, initial));
	}

	private static void tickWorld(ServerWorld world) {
		tickDroplets(world);
		tickDelayedSparks(world);

		RegistryKey<World> key = world.getRegistryKey();
		List<PendingIgnition> pending = PENDING_IGNITIONS.get(key);
		if (pending == null || pending.isEmpty()) {
			return;
		}

		Set<BlockPos> queued = QUEUED_POSITIONS.computeIfAbsent(key, k -> new HashSet<>());
		List<PendingIgnition> ready = new ArrayList<>();

		Iterator<PendingIgnition> it = pending.iterator();
		while (it.hasNext()) {
			PendingIgnition entry = it.next();
			if (entry.delayTicks <= 0) {
				ready.add(entry);
				it.remove();
			} else {
				entry.delayTicks--;
			}
		}

		if (ready.isEmpty()) {
			return;
		}

		double sumX = 0;
		double sumY = 0;
		double sumZ = 0;
		int ignitedCount = 0;
		boolean anyInitial = false;
		Set<UUID> hitEntityIds = new HashSet<>();

		for (PendingIgnition entry : ready) {
			BlockPos pos = entry.pos;
			queued.remove(pos);

			BlockState oilState = world.getBlockState(pos);
			if (!oilState.isOf(ModBlocks.OIL_LAYER)) {
				continue;
			}

			byte faceMask = getFaceMask(oilState);
			boolean thin = oilState.get(OilLayerBlock.AGE) >= 2;
			byte fromDx = entry.sourcePos != null ? (byte) Integer.compare(entry.sourcePos.getX(), pos.getX()) : 0;
			byte fromDy = entry.sourcePos != null ? (byte) Integer.compare(entry.sourcePos.getY(), pos.getY()) : 0;
			byte fromDz = entry.sourcePos != null ? (byte) Integer.compare(entry.sourcePos.getZ(), pos.getZ()) : 0;
			if (faceMask != 0) {
				OilBurnNetworking.sendOilBurnEffect(world, pos, faceMask, thin, fromDx, fromDy, fromDz, 12);
			}

			Entity igniter = entry.igniterUuid != null ? world.getPlayerByUuid(entry.igniterUuid) : null;
			if (igniter == null) {
				igniter = getBlockOwner(world, pos);
			}
			UUID nextIgniterId = igniter != null ? igniter.getUuid() : entry.igniterUuid;

			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (dx == 0 && dy == 0 && dz == 0) {
							continue;
						}
						BlockPos neighbor = pos.add(dx, dy, dz);
						BlockState neighborState = world.getBlockState(neighbor);
						if (neighborState.isOf(ModBlocks.OIL_LAYER)) {
							BlockPos neighborImmutable = neighbor.toImmutable();
							if (queued.add(neighborImmutable)) {
								int delay = SPREAD_DELAY_TICKS + (world.random.nextFloat() < 0.35f ? 1 : 0);
								pending.add(new PendingIgnition(neighborImmutable, pos, delay, nextIgniterId, false));
							}
						} else if (neighborState.isOf(ModBlocks.FUEL_DRUM)) {
							FuelDrumBlock.scheduleDetonation(world, neighbor, 2, igniter);
						}
					}
				}
			}

			clearBlockOwner(world, pos);
			world.removeBlock(pos, false);
			igniteFlammableSurroundings(world, pos);

			world.spawnParticles(ParticleTypes.FLAME,
					pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
					2, 0.35, 0.35, 0.35, 0.06);
			if (world.random.nextFloat() < 0.2f) {
				world.spawnParticles(ParticleTypes.LAVA,
						pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
						1, 0.25, 0.25, 0.25, 0.04);
			}

			sumX += pos.getX() + 0.5;
			sumY += pos.getY() + 0.5;
			sumZ += pos.getZ() + 0.5;
			ignitedCount++;
			if (entry.initial) {
				anyInitial = true;
			}

			Box cellBox = new Box(
					pos.getX() - 0.35, pos.getY() - 0.35, pos.getZ() - 0.35,
					pos.getX() + 1.35, pos.getY() + 1.35, pos.getZ() + 1.35
			);
			DamageSource fireSource = ModDamageTypes.of(world, ModDamageTypes.OIL_FLASH, igniter);
			for (Entity e : world.getOtherEntities(null, cellBox,
					ent -> ent instanceof LivingEntity && ent.isAlive() && !ent.isSpectator())) {
				LivingEntity living = (LivingEntity) e;
				if (!hitEntityIds.add(living.getUuid())) {
					continue;
				}
				if (living.hasStatusEffect(ModEffects.OILED)) {
					detonateOiledEntity(world, living, igniter);
				} else {
					living.timeUntilRegen = 0;
					living.damage(fireSource, 5.0f);
					living.setOnFireFor(8);
				}
			}
		}

		if (ignitedCount > 0) {
			double cx = sumX / ignitedCount;
			double cy = sumY / ignitedCount;
			double cz = sumZ / ignitedCount;
			if (anyInitial) {
				world.spawnParticles(ParticleTypes.EXPLOSION, cx, cy, cz, 1, 0.3, 0.25, 0.3, 0.0);
				world.playSound(null, cx, cy, cz,
						SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.6f, 1.35f);
				world.playSound(null, cx, cy, cz,
						SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.9f, 0.85f);
			} else if (world.getTime() % 2 == 0) {
				world.playSound(null, cx, cy, cz,
						SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 0.55f,
						0.95f + world.random.nextFloat() * 0.3f);
			}
		}
	}

	private static void igniteFlammableSurroundings(ServerWorld world, BlockPos pos) {
		boolean adjacentFlammable = false;

		for (Direction dir : Direction.values()) {
			BlockPos neighborPos = pos.offset(dir);
			BlockState neighborState = world.getBlockState(neighborPos);

			if (CampfireBlock.canBeLit(neighborState)) {
				world.setBlockState(neighborPos, neighborState.with(CampfireBlock.LIT, true), 11);
				continue;
			}
			if (CandleBlock.canBeLit(neighborState) || CandleCakeBlock.canBeLit(neighborState)) {
				world.setBlockState(neighborPos, neighborState.with(AbstractCandleBlock.LIT, true), 11);
				continue;
			}
			if (neighborState.getBlock() instanceof TntBlock) {
				TntBlock.primeTnt(world, neighborPos);
				world.removeBlock(neighborPos, false);
				continue;
			}

			if (isFlammableOrInfiniburn(neighborState)) {
				adjacentFlammable = true;
				BlockPos aboveFlammable = neighborPos.up();
				if (world.getBlockState(aboveFlammable).isAir()
						&& AbstractFireBlock.canPlaceAt(world, aboveFlammable, Direction.UP)) {
					world.setBlockState(aboveFlammable, AbstractFireBlock.getState(world, aboveFlammable), Block.NOTIFY_ALL);
				}
			}
		}

		if (adjacentFlammable && world.getBlockState(pos).isAir()) {
			BlockState fireState = AbstractFireBlock.getState(world, pos);
			if (fireState.canPlaceAt(world, pos)) {
				world.setBlockState(pos, fireState, Block.NOTIFY_ALL);
			}
		}
	}

	private static boolean isFlammableOrInfiniburn(BlockState state) {
		if (state.isOf(Blocks.NETHERRACK) || state.isOf(Blocks.SOUL_SAND) || state.isOf(Blocks.SOUL_SOIL)) {
			return true;
		}
		return FlammableBlockRegistry.getDefaultInstance().get(state.getBlock()).getBurnChance() > 0;
	}

	public static void detonateOiledEntity(ServerWorld world, LivingEntity entity, @Nullable Entity overrideAttacker) {
		int[] chainCount = new int[]{0};
		Entity attacker = detonateOiledEntityInternal(world, entity, overrideAttacker, chainCount);
		if (chainCount[0] >= 3) {
			ModCriteria.trigger(attacker, ModCriteria.EVENT_OIL_CHAIN);
		}
	}

	@Nullable
	private static Entity detonateOiledEntityInternal(
			ServerWorld world,
			LivingEntity entity,
			@Nullable Entity overrideAttacker,
			int[] chainCount
	) {
		if (!DETONATING.add(entity.getUuid())) {
			return overrideAttacker;
		}
		try {
			entity.removeStatusEffect(ModEffects.OILED);
			Entity attacker = resolveAttacker(world, entity, overrideAttacker);
			OILED_OWNER.remove(entity.getUuid());
			chainCount[0]++;

			DamageSource fireSource = ModDamageTypes.of(world, ModDamageTypes.OIL_FLASH, attacker);
			entity.timeUntilRegen = 0;
			entity.damage(fireSource, FLASH_DAMAGE);
			entity.setOnFireFor(FLASH_AFTERBURN_SECONDS);
			BurnEscalationManager.addHeat(entity, 85.0f);

			Vec3d pos = new Vec3d(entity.getX(), entity.getBodyY(0.5), entity.getZ());
			world.spawnParticles(ParticleTypes.EXPLOSION, pos.x, pos.y, pos.z, 1, 0.25, 0.25, 0.25, 0.0);
			world.spawnParticles(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 10, 0.5, 0.5, 0.5, 0.12);
			world.spawnParticles(ParticleTypes.LAVA, pos.x, pos.y, pos.z, 4, 0.35, 0.35, 0.35, 0.07);
			world.spawnParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y, pos.z, 3, 0.35, 0.35, 0.35, 0.04);

			world.playSound(null, pos.x, pos.y, pos.z,
					SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.95f, 0.9f);
			world.playSound(null, pos.x, pos.y, pos.z,
					SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.65f, 1.4f);

			tryIgniteOilBlocksNear(world, pos, 2.0, attacker);
			ScorchDecalNetworking.sendScorchDecal(world, BlockPos.ofFloored(pos), 2.0f, 140);

			Box chainBox = entity.getBoundingBox().expand(CHAIN_RADIUS);
			List<Entity> nearby = world.getOtherEntities(entity, chainBox,
					e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());

			for (Entity other : nearby) {
				LivingEntity living = (LivingEntity) other;
				if (living.hasStatusEffect(ModEffects.OILED)) {
					detonateOiledEntityInternal(world, living, attacker, chainCount);
				} else if (living.getPos().distanceTo(entity.getPos()) <= 2.2) {
					living.setOnFireFor(5);
				}
			}
			return attacker;
		} finally {
			DETONATING.remove(entity.getUuid());
		}
	}

	@Nullable
	private static Entity resolveAttacker(ServerWorld world, LivingEntity target, @Nullable Entity override) {
		if (override != null) {
			return override;
		}
		UUID ownerId = OILED_OWNER.get(target.getUuid());
		if (ownerId != null) {
			PlayerEntity player = world.getPlayerByUuid(ownerId);
			if (player != null) {
				return player;
			}
		}
		if (target.getAttacker() != null) {
			return target.getAttacker();
		}
		return null;
	}

	private static byte getFaceMask(BlockState state) {
		int mask = 0;
		if (state.get(OilLayerBlock.DOWN)) mask |= 1;
		if (state.get(OilLayerBlock.UP)) mask |= 2;
		if (state.get(OilLayerBlock.NORTH)) mask |= 4;
		if (state.get(OilLayerBlock.SOUTH)) mask |= 8;
		if (state.get(OilLayerBlock.WEST)) mask |= 16;
		if (state.get(OilLayerBlock.EAST)) mask |= 32;
		return (byte) mask;
	}

	private static void tickDroplets(ServerWorld world) {
		List<OilDroplet> droplets = FALLING_DROPLETS.get(world.getRegistryKey());
		if (droplets == null || droplets.isEmpty()) {
			return;
		}

		BlockStateParticleEffect oilBlockParticle = new BlockStateParticleEffect(ParticleTypes.BLOCK, ModBlocks.OIL_LAYER.getDefaultState());
		Iterator<OilDroplet> it = droplets.iterator();
		while (it.hasNext()) {
			OilDroplet drop = it.next();
			drop.age++;
			if (drop.age > 35) {
				it.remove();
				continue;
			}

			Vec3d nextPos = drop.pos.add(drop.vel);
			PlayerEntity owner = drop.ownerUuid != null ? world.getPlayerByUuid(drop.ownerUuid) : null;

			BlockPos nextBlockPos = BlockPos.ofFloored(nextPos);
			BlockState nextState = world.getBlockState(nextBlockPos);

			if (!nextState.getFluidState().isEmpty()) {
				it.remove();
				continue;
			}

			Box dropBox = new Box(
					nextPos.x - 0.35, nextPos.y - 0.35, nextPos.z - 0.35,
					nextPos.x + 0.35, nextPos.y + 0.35, nextPos.z + 0.35
			);
			for (Entity hit : world.getOtherEntities(null, dropBox,
					e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
				applyOil((LivingEntity) hit, owner);
			}

			boolean hitSolid = false;
			BlockPos landPos = null;

			if (owner != null) {
				BlockHitResult ray = world.raycast(new RaycastContext(
						drop.pos,
						nextPos,
						RaycastContext.ShapeType.COLLIDER,
						RaycastContext.FluidHandling.ANY,
						owner
				));
				if (ray.getType() == HitResult.Type.BLOCK) {
					hitSolid = true;
					landPos = ray.getBlockPos().offset(ray.getSide());
				}
			} else {
				Vec3d prev = drop.pos;
				for (int step = 1; step <= 3; step++) {
					Vec3d sample = drop.pos.lerp(nextPos, step / 3.0);
					BlockPos samplePos = BlockPos.ofFloored(sample);
					BlockState sampleState = world.getBlockState(samplePos);
					if (!sampleState.getCollisionShape(world, samplePos).isEmpty()) {
						hitSolid = true;
						landPos = BlockPos.ofFloored(prev);
						break;
					}
					prev = sample;
				}
			}

			if (hitSolid && landPos != null) {
				placeOilPuddleWithRadius(world, landPos, owner, 1, 2.0);
				world.spawnParticles(oilBlockParticle, nextPos.x, nextPos.y, nextPos.z, 2, 0.15, 0.1, 0.15, 0.04);
				if (world.random.nextFloat() < 0.25f) {
					world.playSound(null, nextPos.x, nextPos.y, nextPos.z,
							SoundEvents.BLOCK_SLIME_BLOCK_PLACE, SoundCategory.BLOCKS, 0.3f, 0.65f + world.random.nextFloat() * 0.25f);
				}
				it.remove();
				continue;
			}

			drop.pos = nextPos;
			drop.vel = new Vec3d(drop.vel.x * 0.96, drop.vel.y - 0.055, drop.vel.z * 0.96);

			if (drop.age % 2 == 0) {
				world.spawnParticles(ModParticles.OIL_DROPLET,
						drop.pos.x, drop.pos.y, drop.pos.z,
						0, drop.vel.x * 0.45, drop.vel.y * 0.45, drop.vel.z * 0.45, 1.0);
			}
		}
	}

	private static void tickDelayedSparks(ServerWorld world) {
		List<DelayedSpark> sparks = DELAYED_SPARKS.get(world.getRegistryKey());
		if (sparks == null || sparks.isEmpty()) {
			return;
		}

		Iterator<DelayedSpark> it = sparks.iterator();
		while (it.hasNext()) {
			DelayedSpark spark = it.next();
			spark.delayTicks--;
			if (spark.delayTicks <= 0) {
				it.remove();
				Entity igniter = spark.igniterUuid != null ? world.getPlayerByUuid(spark.igniterUuid) : null;
				Vec3d center = Vec3d.ofCenter(spark.center);
				tryIgniteOilBlocksNear(world, center, 4.0, igniter);
			}
		}
	}

	private static final class OilDroplet {
		Vec3d pos;
		Vec3d vel;
		@Nullable
		final UUID ownerUuid;
		int age;

		OilDroplet(Vec3d pos, Vec3d vel, @Nullable UUID ownerUuid) {
			this.pos = pos;
			this.vel = vel;
			this.ownerUuid = ownerUuid;
		}
	}

	private static final class DelayedSpark {
		final BlockPos center;
		int delayTicks;
		@Nullable
		final UUID igniterUuid;

		DelayedSpark(BlockPos center, int delayTicks, @Nullable UUID igniterUuid) {
			this.center = center;
			this.delayTicks = delayTicks;
			this.igniterUuid = igniterUuid;
		}
	}

	private static final class PendingIgnition {
		final BlockPos pos;
		@Nullable
		final BlockPos sourcePos;
		int delayTicks;
		@Nullable
		final UUID igniterUuid;
		final boolean initial;

		PendingIgnition(
				BlockPos pos,
				@Nullable BlockPos sourcePos,
				int delayTicks,
				@Nullable UUID igniterUuid,
				boolean initial
		) {
			this.pos = pos;
			this.sourcePos = sourcePos;
			this.delayTicks = delayTicks;
			this.igniterUuid = igniterUuid;
			this.initial = initial;
		}
	}
}
