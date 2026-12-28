package net.hour.pyromania.combat;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.hour.pyromania.entity.FlamethrowerFlameEntity;
import net.hour.pyromania.item.FlamethrowerItem;
import net.hour.pyromania.network.FlamethrowerNetworking;
import net.hour.pyromania.registry.ModEnchantments;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.SmeltingRecipe;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Arm;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class FlameStreamManager {
	private static final Set<UUID> FIRING_PLAYERS = new HashSet<>();
	private static final Set<UUID> ACTIVE_AUDIO_PLAYERS = new HashSet<>();
	private static volatile boolean localFiring = false;
	private static final Map<UUID, Long> LAST_FLAME_HIT_TICK = new HashMap<>();
	private static final Map<UUID, Long> LAST_DRY_CLICK_TICK = new HashMap<>();
	private static final Map<UUID, Integer> ITEM_SMELT_PROGRESS = new HashMap<>();
	private static final Map<UUID, Vec3d> LAST_PLAYER_POS = new HashMap<>();
	private static final Map<UUID, Vec3d> TRACKED_PLAYER_VEL = new HashMap<>();

	private static final int FLAME_DAMAGE_INTERVAL_TICKS = 4;
	private static final int ITEM_SMELT_HITS_REQUIRED = 6;
	private static final int FLAME_MAX_AGE = 14;
	private static final int GUST_MAX_AGE = 16;

	private FlameStreamManager() {
	}

	public static void register() {
		ServerTickEvents.END_WORLD_TICK.register(FlameStreamManager::tickWorld);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			UUID id = handler.player.getUuid();
			FIRING_PLAYERS.remove(id);
			if (ACTIVE_AUDIO_PLAYERS.remove(id) && handler.player.getWorld() instanceof ServerWorld sw) {
				FlamethrowerNetworking.broadcastFiringAudio(sw, handler.player, false);
			}
			LAST_DRY_CLICK_TICK.remove(id);
			LAST_PLAYER_POS.remove(id);
			TRACKED_PLAYER_VEL.remove(id);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			FIRING_PLAYERS.clear();
			ACTIVE_AUDIO_PLAYERS.clear();
			LAST_FLAME_HIT_TICK.clear();
			LAST_DRY_CLICK_TICK.clear();
			ITEM_SMELT_PROGRESS.clear();
			LAST_PLAYER_POS.clear();
			TRACKED_PLAYER_VEL.clear();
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

	public static boolean isFiring(UUID playerId) {
		return playerId != null && FIRING_PLAYERS.contains(playerId);
	}

	public static void setLocalFiring(boolean firing) {
		localFiring = firing;
	}

	public static boolean isLocalFiring() {
		return localFiring;
	}

	public static boolean tryClaimHitCooldown(UUID targetId, long worldTime) {
		long lastHit = LAST_FLAME_HIT_TICK.getOrDefault(targetId, -100L);
		if (worldTime - lastHit >= FLAME_DAMAGE_INTERVAL_TICKS) {
			LAST_FLAME_HIT_TICK.put(targetId, worldTime);
			return true;
		}
		return false;
	}

	public static void spawnFlameGust(ServerWorld world, PlayerEntity player, Vec3d muzzle, Vec3d look, boolean soulFire) {
		Vec3d right = look.crossProduct(new Vec3d(0, 1, 0));
		if (right.lengthSquared() < 1.0E-4) {
			right = new Vec3d(1, 0, 0);
		} else {
			right = right.normalize();
		}
		Vec3d up = right.crossProduct(look).normalize();
		Vec3d moveVel = TRACKED_PLAYER_VEL.getOrDefault(player.getUuid(), Vec3d.ZERO);
		Vec3d inherited = new Vec3d(moveVel.x * 0.6, MathHelper.clamp(moveVel.y * 0.4, -0.25, 0.4), moveVel.z * 0.6);

		double[] offsets = new double[]{-0.28, -0.18, -0.09, 0.0, 0.09, 0.18, 0.28};
		for (int i = 0; i < offsets.length; i++) {
			double hOff = offsets[i];
			double vOff = (i % 2 == 0 ? 0.05 : -0.05);
			Vec3d dir = look.add(right.multiply(hOff)).add(up.multiply(vOff)).normalize();
			Vec3d vel = dir.multiply(1.12).add(inherited);
			FlamethrowerFlameEntity flame = new FlamethrowerFlameEntity(
					world, player, muzzle, vel, false, true, soulFire, GUST_MAX_AGE
			);
			world.spawnEntity(flame);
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
			UUID id = player.getUuid();
			if (canHoldFlamethrower(player)) {
				Vec3d pos = player.getPos();
				Vec3d prev = LAST_PLAYER_POS.put(id, pos);
				if (prev != null) {
					Vec3d delta = pos.subtract(prev);
					if (delta.lengthSquared() <= 4.0) {
						TRACKED_PLAYER_VEL.put(id, delta);
					} else {
						TRACKED_PLAYER_VEL.put(id, Vec3d.ZERO);
					}
				}
			} else {
				LAST_PLAYER_POS.remove(id);
				TRACKED_PLAYER_VEL.remove(id);
			}

			if (!FIRING_PLAYERS.contains(id)) {
				setAudioActive(world, player, false);
				continue;
			}
			if (!canHoldFlamethrower(player)) {
				FIRING_PLAYERS.remove(id);
				setAudioActive(world, player, false);
				continue;
			}
			tickFiringPlayer(world, player, worldTime);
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

	private static void setAudioActive(ServerWorld world, ServerPlayerEntity player, boolean active) {
		UUID id = player.getUuid();
		if (active) {
			if (ACTIVE_AUDIO_PLAYERS.add(id)) {
				FlamethrowerNetworking.broadcastFiringAudio(world, player, true);
			}
		} else {
			if (ACTIVE_AUDIO_PLAYERS.remove(id)) {
				FlamethrowerNetworking.broadcastFiringAudio(world, player, false);
			}
		}
	}

	private static void tickFiringPlayer(ServerWorld world, ServerPlayerEntity player, long worldTime) {
		ItemStack stack = player.getMainHandStack();
		Vec3d muzzle = getMuzzlePosition(world, player);
		Vec3d look = player.getRotationVec(1.0f).normalize();

		if (player.isSubmergedInWater()) {
			setAudioActive(world, player, false);
			if (worldTime % 3 == 0) {
				world.spawnParticles(ParticleTypes.BUBBLE, muzzle.x, muzzle.y, muzzle.z, 3, 0.12, 0.12, 0.12, 0.05);
				world.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.25f, 1.6f);
			}
			return;
		}

		if (!FlamethrowerItem.hasFuel(player, stack, 1)) {
			setAudioActive(world, player, false);
			long lastClick = LAST_DRY_CLICK_TICK.getOrDefault(player.getUuid(), -100L);
			if (worldTime - lastClick >= 10) {
				LAST_DRY_CLICK_TICK.put(player.getUuid(), worldTime);
				world.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.BLOCK_DISPENSER_FAIL, SoundCategory.PLAYERS, 0.5f, 1.4f);
			}
			return;
		}

		setAudioActive(world, player, true);

		if (worldTime % 2 == 0) {
			FlamethrowerItem.consumeFuel(player, stack, 1);
		}

		Random random = world.getRandom();
		Vec3d spread = new Vec3d(
				(random.nextDouble() - 0.5) * 0.22,
				(random.nextDouble() - 0.5) * 0.20,
				(random.nextDouble() - 0.5) * 0.22
		);
		Vec3d moveVel = TRACKED_PLAYER_VEL.getOrDefault(player.getUuid(), Vec3d.ZERO);
		double forwardDot = moveVel.dotProduct(look);
		Vec3d forwardMove = look.multiply(forwardDot > 0.0 ? forwardDot * 0.65 : forwardDot * 0.15);
		Vec3d perpMove = moveVel.subtract(look.multiply(forwardDot));
		Vec3d sideMove = new Vec3d(
				perpMove.x * 0.25,
				MathHelper.clamp(perpMove.y * 0.20, -0.15, 0.20),
				perpMove.z * 0.25
		);
		double launchSpeed = 0.94 + random.nextDouble() * 0.24;
		Vec3d flameVel = look.multiply(launchSpeed).add(spread).add(forwardMove).add(sideMove);

		boolean isBackburner = EnchantmentHelper.getLevel(ModEnchantments.BACKBURNER, stack) > 0;
		int maxAge = FLAME_MAX_AGE - 2 + random.nextInt(5);
		FlamethrowerFlameEntity flame = new FlamethrowerFlameEntity(
				world, player, muzzle, flameVel, isBackburner, false, false, maxAge
		);
		world.spawnEntity(flame);
	}

	public static DamageSource createFireDamageSource(ServerWorld world, Entity attacker) {
		var entry = world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DamageTypes.IN_FIRE);
		return attacker != null ? new DamageSource(entry, attacker) : world.getDamageSources().inFire();
	}

	public static void trySmeltDroppedItem(ServerWorld world, ItemEntity itemEntity) {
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

	public static Vec3d getMuzzlePosition(World world, PlayerEntity player) {
		Vec3d eyePos = player.getEyePos();
		Vec3d look = player.getRotationVec(1.0f).normalize();
		Vec3d right = look.crossProduct(new Vec3d(0, 1, 0));
		if (right.lengthSquared() < 1.0E-4) {
			right = new Vec3d(1, 0, 0);
		} else {
			right = right.normalize();
		}
		Vec3d up = right.crossProduct(look).normalize();
		double handSign = player.getMainArm() == Arm.RIGHT ? 1.0 : -1.0;
		Vec3d rawMuzzle = eyePos
				.add(look.multiply(1.35))
				.add(right.multiply(0.09 * handSign))
				.add(up.multiply(-0.28));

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
}
