package net.hour.pyromania.combat;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.hour.pyromania.registry.ModDamageTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermiteEntity;
import net.minecraft.entity.mob.PhantomEntity;
import net.minecraft.entity.mob.SilverfishEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.mob.SpiderEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.BeeEntity;
import net.minecraft.entity.passive.SnowGolemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class BurnEscalationManager {
	public static final float TIER_BURNING = 35.0f;
	public static final float TIER_ENGULFED = 75.0f;
	private static final float MAX_HEAT = 100.0f;

	private static final Map<UUID, BurnState> STATES = new HashMap<>();

	private BurnEscalationManager() {
	}

	public static void register() {
		ServerTickEvents.END_WORLD_TICK.register(BurnEscalationManager::tickWorld);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> STATES.clear());
	}

	public static void addHeat(LivingEntity entity, float amount) {
		if (entity.isFireImmune() || entity.hasStatusEffect(StatusEffects.FIRE_RESISTANCE) || !entity.isAlive() || entity.isSpectator()) {
			return;
		}
		if (entity instanceof PlayerEntity player && player.getAbilities().creativeMode) {
			return;
		}
		float mult = isExtraFlammable(entity) ? 1.5f : 1.0f;
		BurnState state = STATES.computeIfAbsent(entity.getUuid(), id -> new BurnState());
		state.heat = Math.min(MAX_HEAT, state.heat + amount * mult);
	}

	public static float getHeat(LivingEntity entity) {
		BurnState state = STATES.get(entity.getUuid());
		return state != null ? state.heat : 0.0f;
	}

	public static void clearHeat(LivingEntity entity) {
		STATES.remove(entity.getUuid());
	}

	public static boolean isExtraFlammable(LivingEntity entity) {
		return entity instanceof CreeperEntity
				|| entity instanceof SpiderEntity
				|| entity instanceof AbstractSkeletonEntity
				|| entity instanceof PhantomEntity
				|| entity instanceof SlimeEntity
				|| entity instanceof SilverfishEntity
				|| entity instanceof EndermiteEntity
				|| entity instanceof BeeEntity
				|| entity instanceof AllayEntity
				|| entity instanceof SnowGolemEntity;
	}

	private static void tickWorld(ServerWorld world) {
		long time = world.getTime();
		if (time % 2 != 0) {
			return;
		}

		for (Entity entity : world.iterateEntities()) {
			if (!(entity instanceof LivingEntity living) || !living.isAlive() || living.isSpectator() || living.isFireImmune()) {
				continue;
			}
			if (living.hasStatusEffect(StatusEffects.FIRE_RESISTANCE)) {
				STATES.remove(living.getUuid());
				continue;
			}
			if (living instanceof PlayerEntity player && player.getAbilities().creativeMode) {
				continue;
			}

			boolean burning = living.isOnFire() || living.getFireTicks() > 0;
			BurnState state = STATES.get(living.getUuid());
			if (!burning && state == null) {
				continue;
			}
			if (state == null) {
				state = new BurnState();
				STATES.put(living.getUuid(), state);
			}

			if (living.isTouchingWaterOrRain()) {
				state.heat = Math.max(0.0f, state.heat - 8.0f);
				if (living.getFireTicks() > 0 && time % 6 == 0) {
					living.setFireTicks(Math.max(0, living.getFireTicks() - 10));
					world.spawnParticles(ParticleTypes.CLOUD,
							living.getX(), living.getBodyY(0.5), living.getZ(),
							1, 0.25, 0.25, 0.25, 0.02);
				}
				if (state.heat <= 0.0f && !burning) {
					STATES.remove(living.getUuid());
				}
				continue;
			}

			if (burning) {
				float gain = living.isInLava() ? 3.5f : 0.9f;
				if (isExtraFlammable(living)) {
					gain *= 1.5f;
				}
				state.heat = Math.min(MAX_HEAT, state.heat + gain);

				if (state.heat >= TIER_ENGULFED) {
					if (time - state.lastDamageTick >= 16) {
						state.lastDamageTick = time;
						float dmg = isExtraFlammable(living) ? 2.6f : 2.0f;
						DamageSource src = ModDamageTypes.of(world, ModDamageTypes.FLAMETHROWER, living.getAttacker());
						living.damage(src, dmg);
					}
					if (time % 6 == 0) {
						world.spawnParticles(ParticleTypes.FLAME,
								living.getX(), living.getBodyY(0.55), living.getZ(),
								2, 0.3, 0.35, 0.3, 0.03);
					}
					if (time % 18 == 0) {
						world.spawnParticles(ParticleTypes.LAVA,
								living.getX(), living.getBodyY(0.5), living.getZ(),
								1, 0.25, 0.25, 0.25, 0.02);
						world.playSound(null, living.getX(), living.getY(), living.getZ(),
								SoundEvents.BLOCK_FIRE_AMBIENT, SoundCategory.HOSTILE, 0.45f, 1.3f);
					}
				} else if (state.heat >= TIER_BURNING) {
					if (time - state.lastDamageTick >= 22) {
						state.lastDamageTick = time;
						float dmg = isExtraFlammable(living) ? 1.4f : 1.0f;
						DamageSource src = ModDamageTypes.of(world, ModDamageTypes.FLAMETHROWER, living.getAttacker());
						living.damage(src, dmg);
					}
					if (time % 10 == 0) {
						world.spawnParticles(ParticleTypes.SMALL_FLAME,
								living.getX(), living.getBodyY(0.5), living.getZ(),
								1, 0.25, 0.3, 0.25, 0.02);
					}
				}
			} else {
				state.heat = Math.max(0.0f, state.heat - 3.5f);
				if (state.heat <= 0.0f) {
					STATES.remove(living.getUuid());
				}
			}
		}

		if (time % 200 == 0 && !STATES.isEmpty()) {
			Iterator<UUID> it = STATES.keySet().iterator();
			while (it.hasNext()) {
				Entity e = world.getEntity(it.next());
				if (e == null || !e.isAlive()) {
					it.remove();
				}
			}
		}
	}

	private static final class BurnState {
		float heat;
		long lastDamageTick;
	}
}
