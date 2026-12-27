package net.hour.pyromania.effect;

import net.hour.pyromania.combat.OilManager;
import net.hour.pyromania.registry.ModParticles;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;

public class OiledStatusEffect extends StatusEffect {
	public OiledStatusEffect() {
		super(StatusEffectCategory.HARMFUL, 0x2B2118);
	}

	@Override
	public boolean canApplyUpdateEffect(int duration, int amplifier) {
		return true;
	}

	@Override
	public void applyUpdateEffect(LivingEntity entity, int amplifier) {
		if (!(entity.getWorld() instanceof ServerWorld serverWorld)) {
			return;
		}

		if (entity.isTouchingWater()) {
			entity.removeStatusEffect(this);
			OilManager.clearOwner(entity.getUuid());
			serverWorld.spawnParticles(ParticleTypes.SPLASH,
					entity.getX(), entity.getBodyY(0.5), entity.getZ(),
					4, 0.3, 0.3, 0.3, 0.05);
			return;
		}

		if (entity.isOnFire() || entity.getFireTicks() > 0) {
			OilManager.detonateOiledEntity(serverWorld, entity, null);
			return;
		}

		if (serverWorld.getTime() % 10 == 0) {
			serverWorld.spawnParticles(ModParticles.OIL_DROPLET,
					entity.getX(), entity.getBodyY(0.55), entity.getZ(),
					1, 0.25, 0.3, 0.25, 0.02);
		}
	}
}
