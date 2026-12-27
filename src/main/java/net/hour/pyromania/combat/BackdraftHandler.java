package net.hour.pyromania.combat;

import net.hour.pyromania.block.FuelDrumBlock;
import net.hour.pyromania.network.ScorchDecalNetworking;
import net.hour.pyromania.registry.ModBlocks;
import net.hour.pyromania.registry.ModDamageTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.passive.GolemEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.List;

public final class BackdraftHandler {
	private static final double RANGE = 5.0;
	private static final float DAMAGE = 7.0f;
	private static final int IGNITE_SECONDS = 6;

	private BackdraftHandler() {
	}

	public static void triggerBackdraft(ServerWorld world, PlayerEntity player) {
		Vec3d eye = player.getEyePos();
		Vec3d look = player.getRotationVec(1.0f).normalize();
		Vec3d origin = player.getPos().add(0.0, 1.0, 0.0).add(look.multiply(0.7));

		Box searchBox = player.getBoundingBox().stretch(look.multiply(RANGE)).expand(2.5);
		DamageSource fireSource = ModDamageTypes.of(world, ModDamageTypes.FLAMETHROWER, player);

		List<Entity> candidates = world.getOtherEntities(player, searchBox,
				e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());

		for (Entity entity : candidates) {
			LivingEntity target = (LivingEntity) entity;
			if (isFriendlyToPlayer(player, target)) {
				continue;
			}
			Vec3d toTarget = target.getBoundingBox().getCenter().subtract(eye);
			double dist = toTarget.length();
			if (dist > RANGE || dist < 0.001) {
				continue;
			}
			double dot = toTarget.normalize().dotProduct(look);
			if (dot < 0.35 && dist > 2.3) {
				continue;
			}

			target.timeUntilRegen = 0;
			target.damage(fireSource, DAMAGE);
			target.setOnFireFor(IGNITE_SECONDS);

			Vec3d horiz = new Vec3d(toTarget.x, 0.0, toTarget.z);
			if (horiz.lengthSquared() < 1.0E-4) {
				horiz = new Vec3d(look.x, 0.0, look.z);
			}
			if (horiz.lengthSquared() > 1.0E-4) {
				horiz = horiz.normalize();
			}
			target.setVelocity(
					horiz.x * 1.25,
					MathHelper.clamp(look.y * 0.6 + 0.38, 0.32, 0.72),
					horiz.z * 1.25
			);
			target.velocityModified = true;
		}

		Vec3d blastCenter = origin.add(look.multiply(1.8));
		OilManager.tryIgniteOilBlocksNear(world, blastCenter, 2.8, player);
		ScorchDecalNetworking.sendScorchDecal(world, BlockPos.ofFloored(blastCenter), 2.2f, 140);

		BlockPos centerBlock = BlockPos.ofFloored(blastCenter);
		for (int dx = -2; dx <= 2; dx++) {
			for (int dy = -1; dy <= 2; dy++) {
				for (int dz = -2; dz <= 2; dz++) {
					BlockPos check = centerBlock.add(dx, dy, dz);
					if (world.getBlockState(check).isOf(ModBlocks.FUEL_DRUM)) {
						FuelDrumBlock.scheduleDetonation(world, check, 2, player);
					}
				}
			}
		}

		for (int i = 0; i < 12; i++) {
			Vec3d dir = look.add(
					(world.random.nextDouble() - 0.5) * 0.85,
					(world.random.nextDouble() - 0.5) * 0.65,
					(world.random.nextDouble() - 0.5) * 0.85
			).normalize().multiply(0.55 + world.random.nextDouble() * 0.45);
			world.spawnParticles(ParticleTypes.FLAME, origin.x, origin.y, origin.z, 0, dir.x, dir.y, dir.z, 1.0);
		}
		world.spawnParticles(ParticleTypes.LAVA, origin.x + look.x, origin.y + look.y, origin.z + look.z, 4, 0.4, 0.4, 0.4, 0.08);
		world.spawnParticles(ParticleTypes.EXPLOSION, origin.x + look.x * 1.2, origin.y + look.y * 1.2, origin.z + look.z * 1.2, 1, 0.25, 0.25, 0.25, 0.0);

		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 1.0f, 0.8f);
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.7f, 1.35f);
	}

	private static boolean isFriendlyToPlayer(PlayerEntity player, LivingEntity target) {
		if (player.isTeammate(target)) {
			return true;
		}
		if (target instanceof TameableEntity tameable && player.getUuid().equals(tameable.getOwnerUuid())) {
			return true;
		}
		return target instanceof VillagerEntity || target instanceof GolemEntity;
	}
}
