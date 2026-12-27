package net.hour.pyromania.entity;

import net.hour.pyromania.block.FuelDrumBlock;
import net.hour.pyromania.combat.BurnEscalationManager;
import net.hour.pyromania.combat.OilManager;
import net.hour.pyromania.network.ScorchDecalNetworking;
import net.hour.pyromania.registry.ModBlocks;
import net.hour.pyromania.registry.ModCriteria;
import net.hour.pyromania.registry.ModDamageTypes;
import net.hour.pyromania.registry.ModEntities;
import net.hour.pyromania.registry.ModItems;
import net.minecraft.block.AbstractCandleBlock;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.CandleCakeBlock;
import net.minecraft.block.TntBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.FlyingItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class DragonsFuryFireballEntity extends ProjectileEntity implements FlyingItemEntity {
	private static final int MAX_LIFETIME_TICKS = 45;
	private static final float BASE_DAMAGE = 4.0f;
	private static final float BURNING_BONUS_DAMAGE = 12.0f;
	private static final float SPLASH_BASE_DAMAGE = 4.0f;
	private static final float SPLASH_BURNING_DAMAGE = 8.0f;
	private static final double EXPLOSION_RADIUS = 3.0;
	private static final int FIRE_SPREAD_RADIUS = 2;
	private static final int IGNITE_SECONDS = 5;

	private int ageTicks;

	public DragonsFuryFireballEntity(EntityType<? extends DragonsFuryFireballEntity> entityType, World world) {
		super(entityType, world);
		this.setNoGravity(true);
	}

	public DragonsFuryFireballEntity(World world, LivingEntity owner, Vec3d pos, Vec3d velocity) {
		this(ModEntities.DRAGONS_FURY_FIREBALL, world);
		this.setOwner(owner);
		this.setPosition(pos.x, pos.y, pos.z);
		this.setVelocity(velocity);
	}

	@Override
	protected void initDataTracker() {
	}

	@Override
	public ItemStack getStack() {
		return new ItemStack(Items.FIRE_CHARGE);
	}

	@Override
	public void tick() {
		super.tick();
		this.ageTicks++;

		if (this.ageTicks > MAX_LIFETIME_TICKS) {
			if (this.getWorld() instanceof ServerWorld serverWorld) {
				serverWorld.spawnParticles(ParticleTypes.SMOKE, this.getX(), this.getY(), this.getZ(), 4, 0.12, 0.12, 0.12, 0.02);
			}
			this.discard();
			return;
		}

		if (this.isTouchingWater()) {
			if (this.getWorld() instanceof ServerWorld serverWorld) {
				serverWorld.spawnParticles(ParticleTypes.CLOUD, this.getX(), this.getY(), this.getZ(), 5, 0.15, 0.15, 0.15, 0.03);
			}
			this.discard();
			return;
		}

		HitResult hitResult = ProjectileUtil.getCollision(this, this::canHit);
		if (hitResult.getType() != HitResult.Type.MISS) {
			this.onCollision(hitResult);
		}

		if (this.isRemoved()) {
			return;
		}

		Vec3d vel = this.getVelocity();
		this.setPosition(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
		this.checkBlockCollision();

		if (this.getWorld().isClient) {
			this.getWorld().addParticle(ParticleTypes.FLAME, this.getX(), this.getY(), this.getZ(), 0, 0, 0);
			if (this.ageTicks % 2 == 0) {
				this.getWorld().addParticle(ParticleTypes.LAVA, this.getX(), this.getY(), this.getZ(), 0, 0, 0);
			}
		}
	}

	@Override
	protected void onEntityHit(EntityHitResult entityHitResult) {
		super.onEntityHit(entityHitResult);
		if (!(this.getWorld() instanceof ServerWorld serverWorld)) {
			return;
		}

		Entity target = entityHitResult.getEntity();
		Entity owner = this.getOwner();
		if (owner != null && owner.isTeammate(target)) {
			return;
		}

		boolean alreadyBurning = target.isOnFire() || target.getFireTicks() > 0;
		float damage = alreadyBurning ? BURNING_BONUS_DAMAGE : BASE_DAMAGE;

		DamageSource source = ModDamageTypes.of(serverWorld, ModDamageTypes.DRAGONS_FURY, this, owner);
		if (target instanceof LivingEntity living) {
			living.timeUntilRegen = 0;
		}
		target.damage(source, damage);
		target.setOnFireFor(IGNITE_SECONDS);
		if (target instanceof LivingEntity living) {
			BurnEscalationManager.addHeat(living, alreadyBurning ? 45.0f : 22.0f);
		}
		if (alreadyBurning && !target.isAlive()) {
			ModCriteria.trigger(owner, ModCriteria.EVENT_FURY_BURNING_KILL);
		}

		Vec3d hitPos = new Vec3d(target.getX(), target.getBodyY(0.5), target.getZ());
		explodeAndSpreadFire(serverWorld, hitPos, BlockPos.ofFloored(hitPos), target, alreadyBurning);
		this.discard();
	}

	@Override
	protected void onBlockHit(BlockHitResult blockHitResult) {
		super.onBlockHit(blockHitResult);
		if (this.getWorld() instanceof ServerWorld serverWorld) {
			Vec3d hitPos = blockHitResult.getPos();
			BlockPos centerPos = blockHitResult.getBlockPos().offset(blockHitResult.getSide());
			explodeAndSpreadFire(serverWorld, hitPos, centerPos, null, false);
		}
		this.discard();
	}

	private void explodeAndSpreadFire(
			ServerWorld world,
			Vec3d hitPos,
			BlockPos centerPos,
			@Nullable Entity directTarget,
			boolean directHitBurning
	) {
		Entity owner = this.getOwner();
		DamageSource source = ModDamageTypes.of(world, ModDamageTypes.DRAGONS_FURY, this, owner);
		boolean hitAnyBurning = directHitBurning;

		Box splashBox = new Box(
				hitPos.x - EXPLOSION_RADIUS, hitPos.y - EXPLOSION_RADIUS, hitPos.z - EXPLOSION_RADIUS,
				hitPos.x + EXPLOSION_RADIUS, hitPos.y + EXPLOSION_RADIUS, hitPos.z + EXPLOSION_RADIUS
		);
		List<Entity> nearby = world.getOtherEntities(this, splashBox,
				e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());

		for (Entity entity : nearby) {
			if (entity == directTarget || entity == owner) {
				continue;
			}
			if (owner != null && owner.isTeammate(entity)) {
				continue;
			}

			double dist = entity.getBoundingBox().getCenter().distanceTo(hitPos);
			if (dist > EXPLOSION_RADIUS) {
				continue;
			}

			LivingEntity living = (LivingEntity) entity;
			boolean burning = living.isOnFire() || living.getFireTicks() > 0;
			if (burning) {
				hitAnyBurning = true;
			}

			float falloff = (float) Math.max(0.4, 1.0 - (dist / (EXPLOSION_RADIUS * 1.4)));
			float splashDamage = (burning ? SPLASH_BURNING_DAMAGE : SPLASH_BASE_DAMAGE) * falloff;
			living.timeUntilRegen = 0;
			living.damage(source, splashDamage);
			living.setOnFireFor(IGNITE_SECONDS);
			BurnEscalationManager.addHeat(living, burning ? 30.0f : 15.0f);
			if (burning && !living.isAlive()) {
				ModCriteria.trigger(owner, ModCriteria.EVENT_FURY_BURNING_KILL);
			}

			Vec3d knockback = living.getPos().subtract(hitPos);
			Vec3d horiz = new Vec3d(knockback.x, 0.0, knockback.z);
			if (horiz.lengthSquared() > 1.0E-4) {
				horiz = horiz.normalize();
			}
			living.addVelocity(horiz.x * 0.45 * falloff, 0.25 * falloff, horiz.z * 0.45 * falloff);
			living.velocityModified = true;
		}

		spreadFire(world, centerPos);
		OilManager.tryIgniteOilBlocksNear(world, hitPos, EXPLOSION_RADIUS, owner);
		ScorchDecalNetworking.sendScorchDecal(world, centerPos, 2.4f, 160);

		world.spawnParticles(ParticleTypes.EXPLOSION, hitPos.x, hitPos.y, hitPos.z, 1, 0.3, 0.3, 0.3, 0.0);
		world.spawnParticles(ParticleTypes.FLAME, hitPos.x, hitPos.y, hitPos.z, 10, 0.55, 0.4, 0.55, 0.12);
		world.spawnParticles(ParticleTypes.LAVA, hitPos.x, hitPos.y, hitPos.z, 4, 0.4, 0.3, 0.4, 0.07);
		world.spawnParticles(ParticleTypes.LARGE_SMOKE, hitPos.x, hitPos.y, hitPos.z, 3, 0.4, 0.3, 0.4, 0.04);

		if (hitAnyBurning) {
			world.spawnParticles(ParticleTypes.CRIT, hitPos.x, hitPos.y, hitPos.z, 7, 0.4, 0.4, 0.4, 0.15);
			world.playSound(null, hitPos.x, hitPos.y, hitPos.z,
					SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 1.0f, 1.05f);
			if (owner instanceof PlayerEntity player) {
				player.getItemCooldownManager().set(ModItems.FLAMETHROWER, 10);
			}
		}

		world.playSound(null, hitPos.x, hitPos.y, hitPos.z,
				SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.75f, 1.35f);
	}

	private void spreadFire(ServerWorld world, BlockPos center) {
		tryPlaceFireAt(world, center);

		for (int dx = -FIRE_SPREAD_RADIUS; dx <= FIRE_SPREAD_RADIUS; dx++) {
			for (int dz = -FIRE_SPREAD_RADIUS; dz <= FIRE_SPREAD_RADIUS; dz++) {
				if (dx * dx + dz * dz > FIRE_SPREAD_RADIUS * FIRE_SPREAD_RADIUS + 1) {
					continue;
				}
				if ((dx != 0 || dz != 0) && world.random.nextFloat() > 0.6f) {
					continue;
				}
				for (int dy = 1; dy >= -1; dy--) {
					BlockPos pos = center.add(dx, dy, dz);
					if (tryPlaceFireAt(world, pos)) {
						break;
					}
				}
			}
		}
	}

	private boolean tryPlaceFireAt(ServerWorld world, BlockPos pos) {
		BlockState state = world.getBlockState(pos);
		if (state.isOf(ModBlocks.OIL_LAYER)) {
			OilManager.igniteOilBlocks(world, pos, this.getOwner());
			return true;
		}
		if (state.isOf(ModBlocks.FUEL_DRUM)) {
			FuelDrumBlock.scheduleDetonation(world, pos, 2, this.getOwner());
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
		if (state.isAir() && AbstractFireBlock.canPlaceAt(world, pos, Direction.UP)) {
			world.setBlockState(pos, AbstractFireBlock.getState(world, pos), 11);
			return true;
		}
		return false;
	}

	@Override
	protected boolean canHit(Entity entity) {
		return super.canHit(entity) && !entity.isSpectator();
	}
}
