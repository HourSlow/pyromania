package net.hour.pyromania.entity;

import net.hour.pyromania.block.OilLayerBlock;
import net.hour.pyromania.combat.OilManager;
import net.hour.pyromania.registry.ModEntities;
import net.hour.pyromania.registry.ModItems;
import net.hour.pyromania.registry.ModParticles;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

public class AccelerantFlaskEntity extends ThrownItemEntity {
	private static final double SPLASH_RADIUS = 3.5;

	public AccelerantFlaskEntity(EntityType<? extends AccelerantFlaskEntity> entityType, World world) {
		super(entityType, world);
	}

	public AccelerantFlaskEntity(World world, LivingEntity owner) {
		super(ModEntities.ACCELERANT_FLASK, owner, world);
	}

	public AccelerantFlaskEntity(World world, double x, double y, double z) {
		super(ModEntities.ACCELERANT_FLASK, x, y, z, world);
	}

	@Override
	protected Item getDefaultItem() {
		return ModItems.ACCELERANT_FLASK;
	}

	@Override
	protected float getGravity() {
		return 0.05f;
	}

	@Override
	protected void onCollision(HitResult hitResult) {
		super.onCollision(hitResult);
		if (!(this.getWorld() instanceof ServerWorld serverWorld)) {
			return;
		}

		Vec3d impact = hitResult.getPos();
		BlockPos impactBlockPos = hitResult instanceof BlockHitResult blockHit
				? blockHit.getBlockPos().offset(blockHit.getSide())
				: BlockPos.ofFloored(impact);
		Entity owner = this.getOwner();

		serverWorld.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM, new ItemStack(ModItems.ACCELERANT_FLASK)),
				impact.x, impact.y + 0.1, impact.z, 6, 0.25, 0.2, 0.25, 0.1);
		for (int i = 0; i < 18; i++) {
			double angle = (Math.PI * 2.0 * i) / 18.0 + (serverWorld.random.nextDouble() - 0.5) * 0.35;
			double horiz = 0.16 + serverWorld.random.nextDouble() * 0.26;
			double vert = 0.16 + serverWorld.random.nextDouble() * 0.22;
			serverWorld.spawnParticles(ModParticles.OIL_DROPLET,
					impact.x, impact.y + 0.22, impact.z,
					0, Math.cos(angle) * horiz, vert, Math.sin(angle) * horiz, 1.0);
		}
		serverWorld.spawnParticles(ParticleTypes.SMOKE,
				impact.x, impact.y + 0.25, impact.z, 4, 0.7, 0.25, 0.7, 0.03);

		serverWorld.playSound(null, impact.x, impact.y, impact.z,
				SoundEvents.ENTITY_SPLASH_POTION_BREAK, SoundCategory.PLAYERS, 0.9f, 0.85f);
		serverWorld.playSound(null, impact.x, impact.y, impact.z,
				SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.PLAYERS, 0.7f, 0.9f);

		Box splashBox = new Box(
				impact.x - SPLASH_RADIUS, impact.y - 1.5, impact.z - SPLASH_RADIUS,
				impact.x + SPLASH_RADIUS, impact.y + 2.5, impact.z + SPLASH_RADIUS
		);
		List<Entity> hits = serverWorld.getOtherEntities(this, splashBox,
				e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());

		boolean hitFire = isImpactOnFire(serverWorld, impactBlockPos);
		boolean detonatedAny = false;

		for (Entity hit : hits) {
			LivingEntity living = (LivingEntity) hit;
			if (living.getBoundingBox().getCenter().distanceTo(impact) > SPLASH_RADIUS) {
				continue;
			}

			OilManager.applyOil(living, owner);
			if (living.isOnFire() || living.getFireTicks() > 0 || hitFire) {
				OilManager.detonateOiledEntity(serverWorld, living, owner);
				detonatedAny = true;
			}
		}

		OilManager.placeOilPuddle(serverWorld, impactBlockPos, owner);
		if (hitFire || detonatedAny) {
			OilManager.tryIgniteOilBlocksNear(serverWorld, impact, 2.5, owner);
		}

		this.discard();
	}

	private static boolean isImpactOnFire(ServerWorld world, BlockPos center) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (OilLayerBlock.isFireSource(world.getBlockState(center.add(dx, dy, dz)))) {
						return true;
					}
				}
			}
		}
		return false;
	}
}
