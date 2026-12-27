package net.hour.pyromania.combat;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.hour.pyromania.network.HeatNetworking;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ConvectionHeatManager {
	private static final float HEAT_THRESHOLD = 3.8f;
	private static final Map<UUID, PlayerHeat> PLAYER_HEAT = new HashMap<>();

	private ConvectionHeatManager() {
	}

	public static void register() {
		ServerTickEvents.END_WORLD_TICK.register(ConvectionHeatManager::tickWorld);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PLAYER_HEAT.remove(handler.player.getUuid()));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> PLAYER_HEAT.clear());
	}

	private static void tickWorld(ServerWorld world) {
		if (world.getTime() % 4 != 0) {
			return;
		}

		for (ServerPlayerEntity player : world.getPlayers()) {
			PlayerHeat data = PLAYER_HEAT.computeIfAbsent(player.getUuid(), id -> new PlayerHeat());

			if (!player.isAlive()
					|| player.isSpectator()
					|| player.getAbilities().creativeMode
					|| player.hasStatusEffect(StatusEffects.FIRE_RESISTANCE)
					|| player.isSubmergedInWater()) {
				if (data.heat > 0.0f) {
					data.heat = 0.0f;
					syncIfNeeded(player, data);
				}
				continue;
			}

			float nearbyHeat = measureNearbyHeat(world, player.getBlockPos());
			float prevHeat = data.heat;

			if (nearbyHeat >= HEAT_THRESHOLD && !player.isTouchingWater()) {
				float excess = Math.min(2.2f, (nearbyHeat - HEAT_THRESHOLD) / 3.5f + 0.5f);
				if (world.hasRain(player.getBlockPos())) {
					excess *= 0.35f;
				}
				data.heat = MathHelper.clamp(data.heat + 0.014f * excess, 0.0f, 1.0f);

				if (prevHeat < 0.68f && data.heat >= 0.68f) {
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.PLAYERS, 0.5f, 1.2f);
				}

				if (data.heat >= 1.0f) {
					player.setOnFireFor(4);
					BurnEscalationManager.addHeat(player, 15.0f);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 0.6f, 1.15f);
					data.heat = 0.55f;
				}
			} else {
				float coolRate = player.isTouchingWaterOrRain() ? 0.22f : 0.09f;
				data.heat = Math.max(0.0f, data.heat - coolRate);
			}

			syncIfNeeded(player, data);
		}
	}

	private static float measureNearbyHeat(ServerWorld world, BlockPos center) {
		float total = 0.0f;
		for (int dx = -4; dx <= 4; dx++) {
			for (int dy = -2; dy <= 3; dy++) {
				for (int dz = -4; dz <= 4; dz++) {
					int distSq = dx * dx + dy * dy + dz * dz;
					if (distSq > 18) {
						continue;
					}
					BlockState state = world.getBlockState(center.add(dx, dy, dz));
					float sourceWeight = getHeatWeight(state);
					if (sourceWeight <= 0.0f) {
						continue;
					}
					float dist = (float) Math.sqrt(distSq);
					float falloff = Math.max(0.0f, (4.5f - dist) / 4.5f);
					total += sourceWeight * falloff;
					if (total >= 8.0f) {
						return total;
					}
				}
			}
		}
		return total;
	}

	private static float getHeatWeight(BlockState state) {
		if (state.getBlock() instanceof AbstractFireBlock) {
			return 1.15f;
		}
		if (state.getFluidState().isIn(FluidTags.LAVA)) {
			return 1.6f;
		}
		if ((state.isOf(Blocks.CAMPFIRE) || state.isOf(Blocks.SOUL_CAMPFIRE)) && state.get(CampfireBlock.LIT)) {
			return 0.7f;
		}
		if (state.isOf(Blocks.MAGMA_BLOCK)) {
			return 0.45f;
		}
		return 0.0f;
	}

	private static void syncIfNeeded(ServerPlayerEntity player, PlayerHeat data) {
		if (Math.abs(data.heat - data.lastSent) >= 0.025f || (data.heat == 0.0f && data.lastSent > 0.0f)) {
			data.lastSent = data.heat;
			HeatNetworking.sendConvectionHeat(player, data.heat);
		}
	}

	private static final class PlayerHeat {
		float heat;
		float lastSent;
	}
}
