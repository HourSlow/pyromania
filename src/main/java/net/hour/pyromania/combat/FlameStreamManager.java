package net.hour.pyromania.combat;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.hour.pyromania.block.FuelDrumBlock;
import net.hour.pyromania.item.FlamethrowerItem;
import net.hour.pyromania.registry.ModBlocks;
import net.hour.pyromania.registry.ModCriteria;
import net.hour.pyromania.registry.ModDamageTypes;
import net.hour.pyromania.registry.ModEnchantments;
import net.minecraft.block.AbstractCandleBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.CandleCakeBlock;
import net.minecraft.block.TntBlock;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.SmeltingRecipe;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Arm;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class FlameStreamManager {
	private static final Set<UUID> FIRING_PLAYERS = new HashSet<>();
	private static final Map<RegistryKey<World>, List<FlamePuff>> WORLD_PUFFS = new HashMap<>();
	private static final Map<UUID, Long> LAST_FLAME_HIT_TICK = new HashMap<>();
	private static final Map<UUID, Long> LAST_DRY_CLICK_TICK = new HashMap<>();
	private static final Map<UUID, Integer> ITEM_SMELT_PROGRESS = new HashMap<>();

	private static final int FLAME_DAMAGE_INTERVAL_TICKS = 4;
	private static final int ITEM_SMELT_HITS_REQUIRED = 6;
	private static final float FLAME_TICK_DAMAGE = 2.0f;
	private static final float BACKBURNER_TICK_DAMAGE = 1.25f;
	private static final float BACKBURNER_CRIT_MULTIPLIER = 3.0f;
	private static final double BACKBURNER_BEHIND_DOT = 0.6;
	private static final float GUST_DAMAGE = 6.0f;
	private static final float SOUL_GUST_DAMAGE = 7.5f;
	private static final int AFTERBURN_SECONDS = 6;
	private static final int PUFF_MAX_AGE = 12;

	private FlameStreamManager() {
	}

	public static void register() {
		ServerTickEvents.END_WORLD_TICK.register(FlameStreamManager::tickWorld);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			UUID id = handler.player.getUuid();
			FIRING_PLAYERS.remove(id);
			LAST_DRY_CLICK_TICK.remove(id);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			FIRING_PLAYERS.clear();
			WORLD_PUFFS.clear();
			LAST_FLAME_HIT_TICK.clear();
			LAST_DRY_CLICK_TICK.clear();
			ITEM_SMELT_PROGRESS.clear();
		});
	}

	public static void setFiring(ServerPlayerEntity player, boolean firing) {
		if (firing) {
			if (canHoldFlamethrower(player)) {
				FIRING_PLAYERS.add(player.getUuid());
			}
		} else {
			FIRING_PLAYERS.remove(player.getUuid());
		}
	}

	public static void spawnFlameGust(ServerWorld world, PlayerEntity player, Vec3d muzzle, Vec3d look, boolean soulFire) {
		Vec3d right = look.crossProduct(new Vec3d(0, 1, 0));
		if (right.lengthSquared() < 1.0E-4) {
			right = new Vec3d(1, 0, 0);
		} else {
			right = right.normalize();
		}
		Vec3d up = right.crossProduct(look).normalize();

		List<FlamePuff> puffs = WORLD_PUFFS.computeIfAbsent(world.getRegistryKey(), k -> new ArrayList<>());
		double[] offsets = new double[]{-0.28, -0.18, -0.09, 0.0, 0.09, 0.18, 0.28};
		for (int i = 0; i < offsets.length; i++) {
			double hOff = offsets[i];
			double vOff = (i % 2 == 0 ? 0.05 : -0.05);
			Vec3d dir = look.add(right.multiply(hOff)).add(up.multiply(vOff)).normalize();
			Vec3d vel = dir.multiply(1.05);
			puffs.add(new FlamePuff(player.getUuid(), muzzle, vel, false, true, soulFire));
			world.spawnParticles(soulFire ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME,
					muzzle.x, muzzle.y, muzzle.z, 0, dir.x * 0.65, dir.y * 0.65, dir.z * 0.65, 1.0);
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.9f, soulFire ? 1.15f : 0.9f);
	}

	private static boolean canHoldFlamethrower(PlayerEntity player) {
		return player.isAlive()
				&& !player.isSpectator()
				&& player.getMainHandStack().getItem() instanceof FlamethrowerItem;
	}

	private static void tickWorld(ServerWorld world) {
		long worldTime = world.getTime();

		for (ServerPlayerEntity player : world.getPlayers()) {
			if (!FIRING_PLAYERS.contains(player.getUuid())) {
				continue;
			}
			if (!canHoldFlamethrower(player)) {
				FIRING_PLAYERS.remove(player.getUuid());
				continue;
			}
			tickFiringPlayer(world, player, worldTime);
		}

		List<FlamePuff> puffs = WORLD_PUFFS.get(world.getRegistryKey());
		if (puffs != null && !puffs.isEmpty()) {
			tickPuffs(world, puffs, worldTime);
		}

		if (worldTime % 200 == 0) {
			if (!LAST_FLAME_HIT_TICK.isEmpty()) {
				LAST_FLAME_HIT_TICK.entrySet().removeIf(entry -> worldTime - entry.getValue() > 200);
			}
			if (!ITEM_SMELT_PROGRESS.isEmpty()) {
				ITEM_SMELT_PROGRESS.keySet().removeIf(id -> world.getEntity(id) == null);
			}
		}
	}

	private static void tickFiringPlayer(ServerWorld world, ServerPlayerEntity player, long worldTime) {
		ItemStack stack = player.getMainHandStack();
		Vec3d muzzle = getMuzzlePosition(world, player);
		Vec3d look = player.getRotationVec(1.0f).normalize();

		if (player.isSubmergedInWater()) {
			if (worldTime % 3 == 0) {
				world.spawnParticles(ParticleTypes.BUBBLE, muzzle.x, muzzle.y, muzzle.z, 3, 0.12, 0.12, 0.12, 0.05);
				world.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.25f, 1.6f);
			}
			return;
		}

		if (!FlamethrowerItem.hasFuel(player, stack, 1)) {
			long lastClick = LAST_DRY_CLICK_TICK.getOrDefault(player.getUuid(), -100L);
			if (worldTime - lastClick >= 10) {
				LAST_DRY_CLICK_TICK.put(player.getUuid(), worldTime);
				world.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.BLOCK_DISPENSER_FAIL, SoundCategory.PLAYERS, 0.5f, 1.4f);
			}
			return;
		}

		if (worldTime % 2 == 0) {
			FlamethrowerItem.consumeFuel(player, stack, 1);
		}

		Random random = world.getRandom();
		Vec3d spread = new Vec3d(
				(random.nextDouble() - 0.5) * 0.14,
				(random.nextDouble() - 0.5) * 0.14,
				(random.nextDouble() - 0.5) * 0.14
		);
		Vec3d playerVel = player.getVelocity();
		Vec3d inheritedVel = new Vec3d(playerVel.x * 0.35, Math.max(0.0, playerVel.y) * 0.2, playerVel.z * 0.35);
		Vec3d puffVel = look.multiply(0.76).add(spread).add(inheritedVel);

		boolean isBackburner = EnchantmentHelper.getLevel(ModEnchantments.BACKBURNER, stack) > 0;
		WORLD_PUFFS.computeIfAbsent(world.getRegistryKey(), k -> new ArrayList<>())
				.add(new FlamePuff(player.getUuid(), muzzle, puffVel, isBackburner, false, false));

		BlockHitResult wallAhead = world.raycast(new RaycastContext(
				muzzle,
				muzzle.add(look.multiply(6.5)),
				RaycastContext.ShapeType.COLLIDER,
				RaycastContext.FluidHandling.ANY,
				player
		));
		double wallDist = wallAhead.getType() == HitResult.Type.BLOCK
				? wallAhead.getPos().distanceTo(muzzle)
				: 6.5;
		double maxParticleSpeed = Math.max(0.05, Math.min(0.68, (wallDist - 0.25) / 9.5));

		for (int i = 0; i < 1; i++) {
			double speed = Math.min(0.45 + random.nextDouble() * 0.23, maxParticleSpeed);
			Vec3d pVel = look.multiply(speed).add(
					(random.nextDouble() - 0.5) * 0.12,
					(random.nextDouble() - 0.5) * 0.12,
					(random.nextDouble() - 0.5) * 0.12
			);
			world.spawnParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 0, pVel.x, pVel.y, pVel.z, 1.0);
		}
		if (worldTime % 3 == 0) {
			double smallSpeed = Math.min(puffVel.length() * 0.75, maxParticleSpeed);
			Vec3d smallVel = look.multiply(smallSpeed);
			world.spawnParticles(ParticleTypes.SMALL_FLAME, muzzle.x, muzzle.y, muzzle.z, 0,
					smallVel.x, smallVel.y, smallVel.z, 1.0);
		}

		if (worldTime % 4 == 0) {
			world.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 0.32f,
					0.85f + random.nextFloat() * 0.25f);
		}
	}

	private static void tickPuffs(ServerWorld world, List<FlamePuff> puffs, long worldTime) {
		Iterator<FlamePuff> iterator = puffs.iterator();
		while (iterator.hasNext()) {
			FlamePuff puff = iterator.next();
			puff.age++;
			if (puff.age > PUFF_MAX_AGE) {
				iterator.remove();
				continue;
			}

			Vec3d nextPos = puff.pos.add(puff.vel);
			PlayerEntity owner = world.getPlayerByUuid(puff.ownerUuid);

			if (owner != null) {
				BlockHitResult blockHit = world.raycast(new RaycastContext(
						puff.pos,
						nextPos,
						RaycastContext.ShapeType.COLLIDER,
						RaycastContext.FluidHandling.ANY,
						owner
				));
				if (blockHit.getType() == HitResult.Type.BLOCK) {
					BlockPos hitBlockPos = blockHit.getBlockPos();
					BlockState hitState = world.getBlockState(hitBlockPos);
					Vec3d hitPos = blockHit.getPos();

					if (hitState.getFluidState().isIn(FluidTags.WATER)) {
						world.spawnParticles(ParticleTypes.CLOUD, hitPos.x, hitPos.y, hitPos.z, 1, 0.05, 0.05, 0.05, 0.02);
					} else if (!tryIgniteSpecialBlock(world, hitBlockPos, hitState, owner)) {
						world.spawnParticles(ParticleTypes.SMOKE, hitPos.x, hitPos.y, hitPos.z, 1, 0.06, 0.06, 0.06, 0.02);
					}
					iterator.remove();
					continue;
				}
			} else {
				BlockPos blockPos = BlockPos.ofFloored(nextPos);
				BlockState state = world.getBlockState(blockPos);

				if (state.getFluidState().isIn(FluidTags.WATER)) {
					world.spawnParticles(ParticleTypes.CLOUD, nextPos.x, nextPos.y, nextPos.z, 1, 0.05, 0.05, 0.05, 0.02);
					iterator.remove();
					continue;
				}

				if (tryIgniteSpecialBlock(world, blockPos, state, null)) {
					iterator.remove();
					continue;
				}

				if (!state.getCollisionShape(world, blockPos).isEmpty()) {
					world.spawnParticles(ParticleTypes.SMOKE, puff.pos.x, puff.pos.y, puff.pos.z, 1, 0.06, 0.06, 0.06, 0.02);
					iterator.remove();
					continue;
				}
			}

			BlockPos nextBlockPos = BlockPos.ofFloored(nextPos);
			BlockState nextState = world.getBlockState(nextBlockPos);
			if (tryIgniteSpecialBlock(world, nextBlockPos, nextState, owner)) {
				iterator.remove();
				continue;
			}

			puff.pos = nextPos;
			puff.vel = puff.gust
					? puff.vel.multiply(0.94).add(0.0, 0.008, 0.0)
					: puff.vel.multiply(0.91).add(0.0, 0.014, 0.0);

			if (puff.age % 2 == 0) {
				OilManager.tryIgniteOilBlocksNear(world, puff.pos, puff.gust ? 1.4 : 1.0, owner);
			}

			if (puff.gust) {
				if (puff.age % 2 == 0) {
					world.spawnParticles(
							puff.soulFire ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME,
							puff.pos.x, puff.pos.y, puff.pos.z,
							1, 0.16, 0.16, 0.16, 0.02
					);
				}
				if (puff.age % 4 == 0) {
					world.spawnParticles(ParticleTypes.CLOUD,
							puff.pos.x, puff.pos.y, puff.pos.z,
							1, 0.14, 0.14, 0.14, 0.01);
				}
			} else if (puff.age % 4 == 0) {
				world.spawnParticles(
						puff.age > 8 ? ParticleTypes.SMOKE : ParticleTypes.FLAME,
						puff.pos.x, puff.pos.y, puff.pos.z,
						1, 0.1, 0.1, 0.1, 0.015
				);
			}

			double radius = puff.gust
					? 0.65 + (puff.age / (double) PUFF_MAX_AGE) * 0.35
					: 0.28 + (puff.age / (double) PUFF_MAX_AGE) * 0.34;
			Box box = new Box(
					puff.pos.x - radius, puff.pos.y - radius, puff.pos.z - radius,
					puff.pos.x + radius, puff.pos.y + radius, puff.pos.z + radius
			);

			List<Entity> hits = world.getOtherEntities(owner, box,
					e -> (e instanceof LivingEntity || e instanceof ItemEntity) && e.isAlive() && !e.isSpectator());

			for (Entity hit : hits) {
				if (hit instanceof ItemEntity itemEntity) {
					if (!isBlockedByWall(world, puff.pos, itemEntity) && puff.hitEntities.add(itemEntity.getUuid())) {
						trySmeltDroppedItem(world, itemEntity);
					}
					continue;
				}
				LivingEntity target = (LivingEntity) hit;
				if (owner != null && owner.isTeammate(target)) {
					continue;
				}
				if (isBlockedByWall(world, puff.pos, target)) {
					continue;
				}
				if (!puff.hitEntities.add(target.getUuid())) {
					continue;
				}

				if (target.getFireTicks() < AFTERBURN_SECONDS * 20) {
					target.setOnFireFor(AFTERBURN_SECONDS);
				}

				long lastHit = LAST_FLAME_HIT_TICK.getOrDefault(target.getUuid(), -100L);
				if (worldTime - lastHit >= FLAME_DAMAGE_INTERVAL_TICKS) {
					LAST_FLAME_HIT_TICK.put(target.getUuid(), worldTime);
					applyFlameDamage(world, owner, target, puff);
				}
			}
		}
	}

	private static boolean isBlockedByWall(ServerWorld world, Vec3d from, Entity target) {
		Vec3d targetCenter = target.getBoundingBox().getCenter();
		BlockHitResult hit = world.raycast(new RaycastContext(
				from,
				targetCenter,
				RaycastContext.ShapeType.COLLIDER,
				RaycastContext.FluidHandling.NONE,
				target
		));
		return hit.getType() == HitResult.Type.BLOCK;
	}

	private static void applyFlameDamage(ServerWorld world, PlayerEntity owner, LivingEntity target, FlamePuff puff) {
		float damage;
		boolean backCrit = false;
		if (puff.gust) {
			damage = puff.soulFire ? SOUL_GUST_DAMAGE : GUST_DAMAGE;
		} else {
			damage = puff.backburner ? BACKBURNER_TICK_DAMAGE : FLAME_TICK_DAMAGE;
			backCrit = puff.backburner && isAttackingFromBehind(owner, puff, target);
			if (backCrit) {
				damage *= BACKBURNER_CRIT_MULTIPLIER;
			}
		}

		DamageSource source = ModDamageTypes.of(world, ModDamageTypes.FLAMETHROWER, owner);
		Vec3d prevVelocity = target.getVelocity();
		target.timeUntilRegen = 0;
		boolean damaged = target.damage(source, damage);
		if (damaged) {
			BurnEscalationManager.addHeat(target, puff.gust ? 22.0f : 6.0f);
			if (puff.gust) {
				Vec3d push = new Vec3d(puff.vel.x, 0.0, puff.vel.z);
				if (push.lengthSquared() > 1.0E-4) {
					push = push.normalize();
				}
				target.addVelocity(push.x * 0.45, 0.22, push.z * 0.45);
				target.velocityModified = true;
			} else {
				target.setVelocity(prevVelocity);
				target.velocityModified = true;
			}
			if (backCrit) {
				world.spawnParticles(ParticleTypes.CRIT,
						target.getX(), target.getBodyY(0.6), target.getZ(),
						3, 0.28, 0.28, 0.28, 0.12);
				world.playSound(null, target.getX(), target.getY(), target.getZ(),
						SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 0.7f, 1.2f);
				if (!target.isAlive()) {
					ModCriteria.trigger(owner, ModCriteria.EVENT_BACKBURNER_CRIT_KILL);
				}
			}
		}
	}

	private static boolean isAttackingFromBehind(PlayerEntity owner, FlamePuff puff, LivingEntity target) {
		Vec3d targetForward = Vec3d.fromPolar(0.0f, target.getYaw()).normalize();
		Vec3d attackDir;
		if (owner != null) {
			Vec3d delta = target.getPos().subtract(owner.getPos());
			attackDir = new Vec3d(delta.x, 0.0, delta.z);
		} else {
			attackDir = new Vec3d(puff.vel.x, 0.0, puff.vel.z);
		}
		if (attackDir.lengthSquared() < 1.0E-4) {
			return false;
		}
		return attackDir.normalize().dotProduct(targetForward) >= BACKBURNER_BEHIND_DOT;
	}

	public static DamageSource createFireDamageSource(ServerWorld world, Entity attacker) {
		var entry = world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DamageTypes.IN_FIRE);
		return attacker != null ? new DamageSource(entry, attacker) : world.getDamageSources().inFire();
	}

	private static void trySmeltDroppedItem(ServerWorld world, ItemEntity itemEntity) {
		ItemStack stack = itemEntity.getStack();
		if (stack.isEmpty()) {
			return;
		}
		SimpleInventory inv = new SimpleInventory(stack.copyWithCount(1));
		var match = world.getRecipeManager().getFirstMatch(RecipeType.SMELTING, inv, world);
		if (match.isEmpty()) {
			return;
		}
		SmeltingRecipe recipe = match.get();
		ItemStack output = recipe.getOutput(world.getRegistryManager()).copy();
		if (output.isEmpty()) {
			return;
		}

		UUID id = itemEntity.getUuid();
		int progress = ITEM_SMELT_PROGRESS.getOrDefault(id, 0) + 1;
		world.spawnParticles(ParticleTypes.SMOKE,
				itemEntity.getX(), itemEntity.getY() + 0.25, itemEntity.getZ(),
				1, 0.1, 0.1, 0.1, 0.01);

		if (progress < ITEM_SMELT_HITS_REQUIRED) {
			ITEM_SMELT_PROGRESS.put(id, progress);
			return;
		}

		ITEM_SMELT_PROGRESS.remove(id);
		stack.decrement(1);
		if (stack.isEmpty()) {
			itemEntity.discard();
		} else {
			itemEntity.setStack(stack);
		}

		ItemEntity smelted = new ItemEntity(world, itemEntity.getX(), itemEntity.getY() + 0.15, itemEntity.getZ(), output);
		smelted.setVelocity(
				(world.random.nextDouble() - 0.5) * 0.12,
				0.2,
				(world.random.nextDouble() - 0.5) * 0.12
		);
		world.spawnEntity(smelted);
		world.spawnParticles(ParticleTypes.FLAME,
				itemEntity.getX(), itemEntity.getY() + 0.25, itemEntity.getZ(),
				2, 0.15, 0.15, 0.15, 0.04);
		world.playSound(null, itemEntity.getX(), itemEntity.getY(), itemEntity.getZ(),
				SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.PLAYERS, 0.7f, 1.3f);
	}

	private static boolean tryIgniteSpecialBlock(ServerWorld world, BlockPos pos, BlockState state, Entity attacker) {
		if (state.isOf(ModBlocks.OIL_LAYER)) {
			OilManager.igniteOilBlocks(world, pos, attacker);
			return true;
		}
		if (state.isOf(ModBlocks.FUEL_DRUM)) {
			FuelDrumBlock.scheduleDetonation(world, pos, 3, attacker);
			return true;
		}
		if (state.isOf(Blocks.COBWEB)) {
			world.removeBlock(pos, false);
			world.spawnParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.25, 0.25, 0.25, 0.04);
			return true;
		}
		if (state.isOf(Blocks.SNOW) || state.isOf(Blocks.POWDER_SNOW)) {
			world.removeBlock(pos, false);
			world.spawnParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 2, 0.25, 0.15, 0.25, 0.02);
			return true;
		}
		if (state.isOf(Blocks.ICE) || state.isOf(Blocks.FROSTED_ICE)) {
			if (world.getDimension().ultrawarm()) {
				world.removeBlock(pos, false);
			} else {
				world.setBlockState(pos, Blocks.WATER.getDefaultState(), 3);
				world.updateNeighbor(pos, Blocks.WATER, pos);
			}
			world.spawnParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 3, 0.3, 0.2, 0.3, 0.03);
			return true;
		}
		if (CampfireBlock.canBeLit(state)) {
			world.setBlockState(pos, state.with(CampfireBlock.LIT, true), 11);
			return true;
		}
		if (CandleBlock.canBeLit(state) || CandleCakeBlock.canBeLit(state)) {
			world.setBlockState(pos, state.with(AbstractCandleBlock.LIT, true), 11);
			return true;
		}
		if (state.getBlock() instanceof TntBlock) {
			TntBlock.primeTnt(world, pos);
			world.removeBlock(pos, false);
			return true;
		}
		return false;
	}

	public static Vec3d getMuzzlePosition(World world, PlayerEntity player) {
		Vec3d eyePos = player.getEyePos();
		Vec3d look = player.getRotationVec(1.0f).normalize();
		Vec3d right = look.crossProduct(new Vec3d(0, 1, 0));
		if (right.lengthSquared() < 1.0E-4) {
			right = new Vec3d(1, 0, 0);
		} else {
			right = right.normalize();
		}
		double handSign = player.getMainArm() == Arm.RIGHT ? 1.0 : -1.0;
		Vec3d rawMuzzle = eyePos
				.add(look.multiply(0.85))
				.add(right.multiply(0.28 * handSign))
				.add(0.0, -0.18, 0.0);

		BlockHitResult hit = world.raycast(new RaycastContext(
				eyePos,
				rawMuzzle,
				RaycastContext.ShapeType.COLLIDER,
				RaycastContext.FluidHandling.NONE,
				player
		));
		if (hit.getType() == HitResult.Type.BLOCK) {
			Vec3d toHit = hit.getPos().subtract(eyePos);
			double dist = toHit.length();
			if (dist > 0.15) {
				return eyePos.add(toHit.normalize().multiply(dist - 0.12));
			}
			return eyePos;
		}
		return rawMuzzle;
	}

	private static final class FlamePuff {
		final UUID ownerUuid;
		final Set<UUID> hitEntities = new HashSet<>();
		final boolean backburner;
		final boolean gust;
		final boolean soulFire;
		Vec3d pos;
		Vec3d vel;
		int age;

		FlamePuff(UUID ownerUuid, Vec3d pos, Vec3d vel, boolean backburner, boolean gust, boolean soulFire) {
			this.ownerUuid = ownerUuid;
			this.pos = pos;
			this.vel = vel;
			this.backburner = backburner;
			this.gust = gust;
			this.soulFire = soulFire;
		}
	}
}
