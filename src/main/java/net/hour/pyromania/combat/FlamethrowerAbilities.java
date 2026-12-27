package net.hour.pyromania.combat;

import net.hour.pyromania.block.FuelDrumBlock;
import net.hour.pyromania.block.OilLayerBlock;
import net.hour.pyromania.entity.DragonsFuryFireballEntity;
import net.hour.pyromania.item.FlamethrowerItem;
import net.hour.pyromania.network.ScorchDecalNetworking;
import net.hour.pyromania.network.SupernovaNetworking;
import net.hour.pyromania.registry.ModBlocks;
import net.hour.pyromania.registry.ModCriteria;
import net.hour.pyromania.registry.ModDamageTypes;
import net.hour.pyromania.registry.ModSounds;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.AmbientEntity;
import net.minecraft.entity.mob.WaterCreatureEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.GolemEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.List;

public final class FlamethrowerAbilities {
	public static final int DEGREASER_FUEL_COST = 20;
	public static final int DEGREASER_COOLDOWN = 15;

	public static final int BACKBURNER_FUEL_COST = 20;
	public static final int BACKBURNER_COOLDOWN = 30;

	public static final int DRAGONS_FURY_FUEL_COST = 15;
	public static final int DRAGONS_FURY_COOLDOWN = 20;

	public static final int PHLOGISTINATOR_FUEL_COST = 35;
	public static final int PHLOGISTINATOR_COOLDOWN = 100;

	private FlamethrowerAbilities() {
	}

	public static boolean performAirblast(ServerWorld world, PlayerEntity player, ItemStack stack) {
		if (!FlamethrowerItem.hasFuel(player, stack, DEGREASER_FUEL_COST)) {
			playDryClick(world, player);
			return false;
		}
		FlamethrowerItem.consumeFuel(player, stack, DEGREASER_FUEL_COST);
		player.getItemCooldownManager().set(stack.getItem(), DEGREASER_COOLDOWN);

		Vec3d eye = player.getEyePos();
		Vec3d look = player.getRotationVec(1.0f).normalize();
		double range = 5.5;
		Box searchBox = player.getBoundingBox().stretch(look.multiply(range)).expand(2.5);

		boolean reflectedAny = false;
		boolean extinguishedAny = false;
		boolean pushedAny = false;
		boolean scoopedFire = false;
		boolean soulFireGust = false;

		List<Entity> candidates = world.getOtherEntities(player, searchBox, e -> e.isAlive() && !e.isSpectator());
		for (Entity entity : candidates) {
			Vec3d toEntity = entity.getBoundingBox().getCenter().subtract(eye);
			double dist = toEntity.length();
			if (dist > range || dist < 0.001) {
				continue;
			}
			double dot = toEntity.normalize().dotProduct(look);
			if (dot < 0.45 && dist > 1.75) {
				continue;
			}

			if (entity instanceof ProjectileEntity projectile) {
				double speed = Math.max(projectile.getVelocity().length() * 1.15, 1.55);
				Vec3d newVel = look.multiply(speed);
				projectile.setOwner(player);
				projectile.setVelocity(newVel);
				projectile.velocityModified = true;
				if (projectile instanceof ExplosiveProjectileEntity explosive) {
					explosive.powerX = look.x * 0.12;
					explosive.powerY = look.y * 0.12;
					explosive.powerZ = look.z * 0.12;
				}
				world.spawnParticles(ParticleTypes.CRIT, projectile.getX(), projectile.getY(), projectile.getZ(), 3, 0.15, 0.15, 0.15, 0.08);
				reflectedAny = true;
			} else if (entity instanceof LivingEntity living) {
				boolean friendly = isFriendlyToPlayer(player, living);
				if (living.isOnFire() || living.getFireTicks() > 0) {
					living.extinguish();
					living.setOnFire(false);
					BurnEscalationManager.clearHeat(living);
					world.spawnParticles(ParticleTypes.CLOUD, living.getX(), living.getBodyY(0.5), living.getZ(), 5, 0.3, 0.4, 0.3, 0.04);
					extinguishedAny = true;
				}
				if (!friendly) {
					Vec3d push = new Vec3d(
							look.x * 1.35,
							MathHelper.clamp(look.y * 0.85 + 0.38, 0.32, 0.85),
							look.z * 1.35
					);
					living.setVelocity(push);
					living.velocityModified = true;
					living.fallDistance = 0.0f;
					pushedAny = true;
				}
			} else if (entity instanceof TntEntity tnt) {
				Vec3d push = new Vec3d(
						look.x * 1.35,
						MathHelper.clamp(look.y * 0.85 + 0.38, 0.28, 0.85),
						look.z * 1.35
				);
				tnt.setVelocity(push);
				tnt.velocityModified = true;
				world.spawnParticles(ParticleTypes.CRIT, tnt.getX(), tnt.getY() + 0.5, tnt.getZ(), 3, 0.2, 0.2, 0.2, 0.08);
				reflectedAny = true;
			} else if (entity instanceof FallingBlockEntity falling) {
				Vec3d push = new Vec3d(
						look.x * 1.15,
						MathHelper.clamp(look.y * 0.8 + 0.35, 0.28, 0.8),
						look.z * 1.15
				);
				falling.setVelocity(push);
				falling.velocityModified = true;
				world.spawnParticles(ParticleTypes.CLOUD, falling.getX(), falling.getY() + 0.5, falling.getZ(), 2, 0.2, 0.2, 0.2, 0.05);
				reflectedAny = true;
			} else if (entity instanceof ItemEntity || entity instanceof ExperienceOrbEntity) {
				Vec3d push = new Vec3d(
						look.x * 0.95,
						MathHelper.clamp(look.y * 0.6 + 0.30, 0.22, 0.65),
						look.z * 0.95
				);
				entity.setVelocity(push);
				entity.velocityModified = true;
				pushedAny = true;
			} else if (entity instanceof AbstractMinecartEntity || entity instanceof BoatEntity) {
				Vec3d push = new Vec3d(
						look.x * 1.05,
						MathHelper.clamp(look.y * 0.4 + 0.18, 0.12, 0.45),
						look.z * 1.05
				);
				entity.setVelocity(push);
				entity.velocityModified = true;
				pushedAny = true;
			}
		}

		if (extinguishedAny) {
			player.heal(2.0f);
			world.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.9f, 1.35f);
			ModCriteria.trigger(player, ModCriteria.EVENT_AIRBLAST_EXTINGUISH);
		}
		if (reflectedAny) {
			world.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.9f, 1.5f);
			ModCriteria.trigger(player, ModCriteria.EVENT_AIRBLAST_REFLECT);
		}

		net.minecraft.util.math.BlockPos coneOrigin = net.minecraft.util.math.BlockPos.ofFloored(eye.add(look.multiply(2.2)));
		for (int dx = -3; dx <= 3; dx++) {
			for (int dy = -2; dy <= 2; dy++) {
				for (int dz = -3; dz <= 3; dz++) {
					net.minecraft.util.math.BlockPos check = coneOrigin.add(dx, dy, dz);
					Vec3d toBlock = Vec3d.ofCenter(check).subtract(eye);
					double dist = toBlock.length();
					if (dist > 4.6 || dist < 0.01) {
						continue;
					}
					if (toBlock.normalize().dotProduct(look) < 0.42 && dist > 1.75) {
						continue;
					}
					BlockState state = world.getBlockState(check);
					if (OilLayerBlock.isFireSource(state)) {
						scoopedFire = true;
						if (state.isOf(Blocks.SOUL_FIRE) || state.isOf(Blocks.SOUL_CAMPFIRE)) {
							soulFireGust = true;
						}
						if (state.getBlock() instanceof AbstractFireBlock) {
							world.removeBlock(check, false);
						}
					}
				}
			}
		}

		Vec3d muzzle = FlameStreamManager.getMuzzlePosition(world, player);
		if (scoopedFire && !extinguishedAny) {
			FlameStreamManager.spawnFlameGust(world, player, muzzle, look, soulFireGust);
		}
		for (int i = 0; i < 8; i++) {
			Vec3d dir = look.add(
					(world.random.nextDouble() - 0.5) * 0.55,
					(world.random.nextDouble() - 0.5) * 0.55,
					(world.random.nextDouble() - 0.5) * 0.55
			).normalize().multiply(0.65 + world.random.nextDouble() * 0.45);
			world.spawnParticles(ParticleTypes.CLOUD, muzzle.x, muzzle.y, muzzle.z, 0, dir.x, dir.y, dir.z, 1.0);
		}
		world.spawnParticles(ParticleTypes.POOF, muzzle.x + look.x, muzzle.y + look.y, muzzle.z + look.z, 3, 0.35, 0.35, 0.35, 0.06);

		boolean airblastSuccess = reflectedAny || extinguishedAny || pushedAny || scoopedFire;
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				airblastSuccess ? ModSounds.FLAMETHROWER_AIRBLAST_SUCCESSFUL : ModSounds.FLAMETHROWER_AIRBLAST_UNSUCCESSFUL,
				SoundCategory.PLAYERS, airblastSuccess ? 0.55f : 0.48f, 0.96f + world.random.nextFloat() * 0.08f);
		return true;
	}

	public static boolean performFlameLunge(ServerWorld world, PlayerEntity player, ItemStack stack) {
		if (!FlamethrowerItem.hasFuel(player, stack, BACKBURNER_FUEL_COST)) {
			playDryClick(world, player);
			return false;
		}
		FlamethrowerItem.consumeFuel(player, stack, BACKBURNER_FUEL_COST);
		player.getItemCooldownManager().set(stack.getItem(), BACKBURNER_COOLDOWN);

		Vec3d look = player.getRotationVec(1.0f).normalize();
		Vec3d horizontal = new Vec3d(look.x, 0.0, look.z);
		if (horizontal.lengthSquared() > 1.0E-4) {
			horizontal = horizontal.normalize();
		} else {
			horizontal = Vec3d.ZERO;
		}

		double boostY = MathHelper.clamp(look.y * 0.7 + 0.32, 0.26, 0.68);
		Vec3d lungeVelocity = new Vec3d(horizontal.x * 1.15, boostY, horizontal.z * 1.15);

		player.setVelocity(lungeVelocity);
		player.velocityModified = true;
		player.fallDistance = 0.0f;

		Vec3d pos = player.getPos().add(0.0, 0.8, 0.0);
		Vec3d back = look.multiply(-0.45);
		for (int i = 0; i < 8; i++) {
			Vec3d pVel = back.add(
					(world.random.nextDouble() - 0.5) * 0.35,
					(world.random.nextDouble() - 0.5) * 0.25,
					(world.random.nextDouble() - 0.5) * 0.35
			);
			world.spawnParticles(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 0, pVel.x, pVel.y, pVel.z, 1.0);
		}
		world.spawnParticles(ParticleTypes.LAVA, pos.x, pos.y, pos.z, 3, 0.3, 0.3, 0.3, 0.08);
		world.spawnParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y, pos.z, 2, 0.25, 0.25, 0.25, 0.03);

		Box scorchBox = player.getBoundingBox().expand(1.6);
		OilManager.tryIgniteOilBlocksNear(world, pos, 2.0, player);
		DamageSource fireSource = ModDamageTypes.of(world, ModDamageTypes.FLAMETHROWER, player);
		for (Entity entity : world.getOtherEntities(player, scorchBox, e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
			LivingEntity living = (LivingEntity) entity;
			if (!isFriendlyToPlayer(player, living)) {
				living.damage(fireSource, 3.0f);
				living.setOnFireFor(3);
			}
		}

		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.9f, 1.25f);
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 0.7f, 1.0f);
		return true;
	}

	public static boolean performDragonsFury(ServerWorld world, PlayerEntity player, ItemStack stack) {
		if (player.isSubmergedInWater()) {
			world.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.5f, 1.5f);
			return false;
		}
		if (!FlamethrowerItem.hasFuel(player, stack, DRAGONS_FURY_FUEL_COST)) {
			playDryClick(world, player);
			return false;
		}
		FlamethrowerItem.consumeFuel(player, stack, DRAGONS_FURY_FUEL_COST);
		player.getItemCooldownManager().set(stack.getItem(), DRAGONS_FURY_COOLDOWN);

		Vec3d muzzle = FlameStreamManager.getMuzzlePosition(world, player);
		Vec3d look = player.getRotationVec(1.0f).normalize();
		DragonsFuryFireballEntity fireball = new DragonsFuryFireballEntity(world, player, muzzle, look.multiply(1.55));
		world.spawnEntity(fireball);

		world.spawnParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 5, 0.15, 0.15, 0.15, 0.08);
		world.spawnParticles(ParticleTypes.LAVA, muzzle.x, muzzle.y, muzzle.z, 2, 0.1, 0.1, 0.1, 0.05);
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.95f, 0.85f);
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, SoundCategory.PLAYERS, 0.55f, 1.25f);
		return true;
	}

	public static boolean performPlasmaNova(ServerWorld world, PlayerEntity player, ItemStack stack) {
		if (player.isSubmergedInWater()) {
			world.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.5f, 1.5f);
			return false;
		}
		if (!FlamethrowerItem.hasFuel(player, stack, PHLOGISTINATOR_FUEL_COST)) {
			playDryClick(world, player);
			return false;
		}
		FlamethrowerItem.consumeFuel(player, stack, PHLOGISTINATOR_FUEL_COST);
		player.getItemCooldownManager().set(stack.getItem(), PHLOGISTINATOR_COOLDOWN);

		double radius = 5.5;
		Vec3d center = player.getPos().add(0.0, 0.9, 0.0);
		Box novaBox = player.getBoundingBox().expand(radius, 3.0, radius);
		OilManager.tryIgniteOilBlocksNear(world, center, radius, player);
		net.minecraft.util.math.BlockPos novaBase = net.minecraft.util.math.BlockPos.ofFloored(center);
		ScorchDecalNetworking.sendScorchRing(world, novaBase, 2.0f, 4.8f, 220);
		SupernovaNetworking.sendSupernovaBlast(world, center, (float) radius, 20);
		for (int dx = -5; dx <= 5; dx++) {
			for (int dy = -2; dy <= 2; dy++) {
				for (int dz = -5; dz <= 5; dz++) {
					if (dx * dx + dz * dz <= 30) {
						net.minecraft.util.math.BlockPos check = novaBase.add(dx, dy, dz);
						if (world.getBlockState(check).isOf(ModBlocks.FUEL_DRUM)) {
							FuelDrumBlock.scheduleDetonation(world, check, 2, player);
						}
					}
				}
			}
		}
		DamageSource fireSource = ModDamageTypes.of(world, ModDamageTypes.PLASMA_NOVA, player);
		int novaHits = 0;

		for (Entity entity : world.getOtherEntities(player, novaBox, e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
			LivingEntity target = (LivingEntity) entity;
			if (isFriendlyToPlayer(player, target)) {
				continue;
			}
			Vec3d offset = target.getPos().subtract(player.getPos());
			double dist = offset.length();
			if (dist > radius) {
				continue;
			}

			boolean alreadyBurning = target.isOnFire() || target.getFireTicks() > 0;
			float damage = alreadyBurning ? 14.0f : 10.0f;

			target.timeUntilRegen = 0;
			if (target.damage(fireSource, damage)) {
				novaHits++;
				BurnEscalationManager.addHeat(target, 35.0f);
			}
			target.setOnFireFor(8);

			Vec3d pushDir = new Vec3d(offset.x, 0.0, offset.z);
			if (pushDir.lengthSquared() > 1.0E-4) {
				pushDir = pushDir.normalize();
			}
			target.addVelocity(pushDir.x * 0.65, 0.32, pushDir.z * 0.65);
			target.velocityModified = true;
		}
		if (novaHits >= 3) {
			ModCriteria.trigger(player, ModCriteria.EVENT_NOVA_MULTI_HIT);
		}

		int ringPoints = 16;
		for (int i = 0; i < ringPoints; i++) {
			double angle = (Math.PI * 2.0 * i) / ringPoints;
			double cos = Math.cos(angle);
			double sin = Math.sin(angle);

			world.spawnParticles(ParticleTypes.FLAME,
					center.x + cos * 0.6, center.y - 0.1, center.z + sin * 0.6,
					0, cos * 0.85, 0.08, sin * 0.85, 1.0);
			if (i % 2 == 0) {
				world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME,
						center.x + cos * 0.5, center.y + 0.25, center.z + sin * 0.5,
						0, cos * 0.65, 0.16, sin * 0.65, 1.0);
			}
			if (i % 4 == 0) {
				world.spawnParticles(ParticleTypes.EXPLOSION,
						center.x + cos * 3.1, center.y + 0.1, center.z + sin * 3.1,
						1, 0.15, 0.15, 0.15, 0.0);
				world.spawnParticles(ParticleTypes.END_ROD,
						center.x + cos * 0.9, center.y + 0.1, center.z + sin * 0.9,
						0, cos * 0.55, 0.28, sin * 0.55, 1.0);
			}
		}
		world.spawnParticles(ParticleTypes.LAVA, center.x, center.y, center.z, 8, 1.8, 0.6, 1.8, 0.14);

		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				ModSounds.NOVA_EXPLOSION, SoundCategory.PLAYERS, 0.70f, 0.96f + world.random.nextFloat() * 0.08f);
		return true;
	}

	private static boolean isFriendlyToPlayer(PlayerEntity player, LivingEntity target) {
		if (player.isTeammate(target)) {
			return true;
		}
		if (target instanceof TameableEntity tameable && player.getUuid().equals(tameable.getOwnerUuid())) {
			return true;
		}
		return target instanceof PassiveEntity
				|| target instanceof GolemEntity
				|| target instanceof AllayEntity
				|| target instanceof AmbientEntity
				|| target instanceof WaterCreatureEntity;
	}

	private static void playDryClick(ServerWorld world, PlayerEntity player) {
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BLOCK_DISPENSER_FAIL, SoundCategory.PLAYERS, 0.6f, 1.4f);
	}
}
