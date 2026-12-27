package net.hour.pyromania.entity;

import net.hour.pyromania.block.FuelDrumBlock;
import net.hour.pyromania.combat.BurnEscalationManager;
import net.hour.pyromania.combat.FlameStreamManager;
import net.hour.pyromania.combat.OilManager;
import net.hour.pyromania.item.FlamethrowerItem;
import net.hour.pyromania.registry.ModBlocks;
import net.hour.pyromania.registry.ModCriteria;
import net.hour.pyromania.registry.ModDamageTypes;
import net.hour.pyromania.registry.ModEntities;
import net.minecraft.block.AbstractCandleBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.CandleCakeBlock;
import net.minecraft.block.TntBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class FlamethrowerFlameEntity extends Entity {
	private static final TrackedData<Boolean> SOUL_FIRE = DataTracker.registerData(FlamethrowerFlameEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
	private static final TrackedData<Boolean> GUST = DataTracker.registerData(FlamethrowerFlameEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
	private static final TrackedData<Integer> MAX_AGE = DataTracker.registerData(FlamethrowerFlameEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final TrackedData<Integer> OWNER_ENTITY_ID = DataTracker.registerData(FlamethrowerFlameEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final TrackedData<Boolean> FOLLOWING = DataTracker.registerData(FlamethrowerFlameEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

	private static final float NORMAL_TICK_DAMAGE = 2.0f;
	private static final float BACKBURNER_TICK_DAMAGE = 1.25f;
	private static final float BACKBURNER_CRIT_MULTIPLIER = 3.0f;
	private static final double BACKBURNER_BEHIND_DOT = 0.6;
	private static final float GUST_DAMAGE = 6.0f;
	private static final float SOUL_GUST_DAMAGE = 7.5f;
	private static final int AFTERBURN_SECONDS = 6;
	private static final int MAX_BOUNCES = 3;

	@Nullable
	private UUID ownerUuid;
	private boolean backburner;
	private boolean detached;
	private int bounces;
	private final Set<UUID> hitEntities = new HashSet<>();

	public FlamethrowerFlameEntity(EntityType<? extends FlamethrowerFlameEntity> type, World world) {
		super(type, world);
		this.noClip = true;
	}

	public FlamethrowerFlameEntity(
			World world,
			@Nullable PlayerEntity owner,
			Vec3d pos,
			Vec3d vel,
			boolean backburner,
			boolean gust,
			boolean soulFire,
			int maxAge
	) {
		this(ModEntities.FLAMETHROWER_FLAME, world);
		this.ownerUuid = owner != null ? owner.getUuid() : null;
		this.backburner = backburner;
		this.setPosition(pos.x, pos.y, pos.z);
		this.setVelocity(vel);
		this.dataTracker.set(SOUL_FIRE, soulFire);
		this.dataTracker.set(GUST, gust);
		this.dataTracker.set(MAX_AGE, maxAge);
		this.dataTracker.set(OWNER_ENTITY_ID, owner != null ? owner.getId() : -1);
		this.dataTracker.set(FOLLOWING, !gust);
	}

	@Override
	protected void initDataTracker() {
		this.dataTracker.startTracking(SOUL_FIRE, false);
		this.dataTracker.startTracking(GUST, false);
		this.dataTracker.startTracking(MAX_AGE, 14);
		this.dataTracker.startTracking(OWNER_ENTITY_ID, -1);
		this.dataTracker.startTracking(FOLLOWING, true);
	}

	public boolean isFollowing() {
		return !this.detached && this.dataTracker.get(FOLLOWING);
	}

	public boolean isSoulFire() {
		return this.dataTracker.get(SOUL_FIRE);
	}

	public boolean isGust() {
		return this.dataTracker.get(GUST);
	}

	public int getMaxAge() {
		return Math.max(1, this.dataTracker.get(MAX_AGE));
	}

	@Override
	public void tick() {
		super.tick();

		int maxAge = this.getMaxAge();
		if (this.age >= maxAge) {
			this.discard();
			return;
		}

		World world = this.getWorld();
		Vec3d pos = this.getPos();
		Vec3d vel = this.getVelocity();

		if (this.bounces == 0 && !this.isGust() && this.age <= 10 && this.isFollowing()) {
			vel = applyTrajectoryFollow(world, pos, vel);
		}

		Vec3d nextPos = pos.add(vel);

		BlockHitResult blockHit = world.raycast(new RaycastContext(
				pos,
				nextPos,
				RaycastContext.ShapeType.COLLIDER,
				RaycastContext.FluidHandling.ANY,
				this
		));

		boolean bouncedThisTick = false;

		if (blockHit.getType() == HitResult.Type.BLOCK) {
			BlockPos hitBlockPos = blockHit.getBlockPos();
			BlockState hitState = world.getBlockState(hitBlockPos);
			Vec3d hitPos = blockHit.getPos();

			if (hitState.getFluidState().isIn(FluidTags.WATER)) {
				if (world instanceof ServerWorld serverWorld) {
					serverWorld.spawnParticles(ParticleTypes.CLOUD, hitPos.x, hitPos.y, hitPos.z, 1, 0.05, 0.05, 0.05, 0.02);
				}
				this.discard();
				return;
			}

			if (world instanceof ServerWorld serverWorld) {
				PlayerEntity owner = getOwnerPlayer(serverWorld);
				if (tryInteractBlock(serverWorld, hitBlockPos, hitState, owner)) {
					this.discard();
					return;
				}
			}

			this.bounces++;
			if (this.bounces > MAX_BOUNCES) {
				if (world.isClient) {
					world.addParticle(ParticleTypes.SMOKE, hitPos.x, hitPos.y, hitPos.z, 0.0, 0.02, 0.0);
				}
				this.discard();
				return;
			}

			Direction side = blockHit.getSide();
			Vec3d normal = new Vec3d(side.getOffsetX(), side.getOffsetY(), side.getOffsetZ());
			double vn = vel.dotProduct(normal);
			Vec3d tangent = vel.subtract(normal.multiply(vn));
			Vec3d bounced = tangent.multiply(0.80).add(normal.multiply(-vn * 0.55));

			if (bounced.lengthSquared() < 0.015) {
				bounced = normal.multiply(0.18);
			}

			Vec3d safePos = hitPos.add(normal.multiply(0.18));
			this.setPosition(safePos.x, safePos.y, safePos.z);
			this.setVelocity(bounced);
			this.velocityModified = true;
			bouncedThisTick = true;
		} else {
			this.setPosition(nextPos.x, nextPos.y, nextPos.z);
			boolean gust = this.isGust();
			double drag = gust ? 0.94 : 0.92;
			double lift = gust ? 0.008 : (0.012 + ((this.getId() & 7) * 0.0025));
			this.setVelocity(vel.multiply(drag).add(0.0, lift, 0.0));
		}

		if (world instanceof ServerWorld serverWorld) {
			tickServerEffects(serverWorld);
		} else {
			spawnClientParticles(world, bouncedThisTick, maxAge);
		}

		updateFacingFromVelocity();
	}

	private void updateFacingFromVelocity() {
		Vec3d vel = this.getVelocity();
		double horiz = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
		if (horiz > 1.0E-4 || Math.abs(vel.y) > 1.0E-4) {
			this.setYaw((float) (MathHelper.atan2(-vel.x, vel.z) * (180.0 / Math.PI)));
			this.setPitch((float) (MathHelper.atan2(-vel.y, horiz) * (180.0 / Math.PI)));
		}
	}

	private Vec3d applyTrajectoryFollow(World world, Vec3d pos, Vec3d vel) {
		PlayerEntity owner = getTrackedOwner(world);
		if (owner == null || !owner.isAlive() || !(owner.getMainHandStack().getItem() instanceof FlamethrowerItem)) {
			detachFollowing(world);
			return vel;
		}
		if (world instanceof ServerWorld) {
			if (!FlameStreamManager.isFiring(owner.getUuid())) {
				detachFollowing(world);
				return vel;
			}
		} else if (owner.isMainPlayer() && !FlameStreamManager.isLocalFiring()) {
			detachFollowing(world);
			return vel;
		}

		Vec3d muzzle = FlameStreamManager.getMuzzlePosition(world, owner);
		Vec3d look = owner.getRotationVec(1.0f).normalize();
		Vec3d fromMuzzle = pos.subtract(muzzle);
		double dist = fromMuzzle.length();
		if (dist < 0.25 || dist > 10.5) {
			return vel;
		}

		if (fromMuzzle.normalize().dotProduct(look) < 0.20) {
			return vel;
		}

		double speed = Math.max(vel.length(), 0.70);
		double targetDist = Math.min(dist + speed, 11.0);

		Vec3d right = look.crossProduct(new Vec3d(0.0, 1.0, 0.0));
		if (right.lengthSquared() < 1.0E-4) {
			right = new Vec3d(1.0, 0.0, 0.0);
		} else {
			right = right.normalize();
		}
		Vec3d up = right.crossProduct(look).normalize();

		int id = this.getId();
		double baseAngle = ((id * 137.508) % 360.0) * (Math.PI / 180.0);
		double spinRate = ((id & 1) == 0 ? 1.0 : -1.0) * (0.28 + ((id >> 1) & 3) * 0.09);
		double swirlAngle = baseAngle + this.age * spinRate;
		double radiusFrac = 0.25 + (((id * 29) & 15) / 15.0) * 0.75;
		double coneSpread = (0.06 + (targetDist * 0.065)) * radiusFrac;

		Vec3d offset = right.multiply(Math.cos(swirlAngle) * coneSpread)
				.add(up.multiply(Math.sin(swirlAngle) * coneSpread + (this.age * 0.018)));
		Vec3d desiredNext = muzzle.add(look.multiply(targetDist)).add(offset);
		Vec3d toTarget = desiredNext.subtract(pos);
		if (toTarget.lengthSquared() < 1.0E-5) {
			return vel;
		}

		Vec3d aimVel = toTarget.normalize().multiply(Math.min(toTarget.length(), speed * 1.16));
		double aimWeight = MathHelper.clamp(0.56 - (this.age * 0.042), 0.16, 0.56);
		return vel.multiply(1.0 - aimWeight).add(aimVel.multiply(aimWeight));
	}

	private void detachFollowing(World world) {
		this.detached = true;
		if (!world.isClient) {
			this.dataTracker.set(FOLLOWING, false);
		}
	}

	private void spawnClientParticles(World world, boolean bouncedThisTick, int maxAge) {
		ParticleEffect flameParticle = this.isSoulFire() ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME;
		Vec3d vel = this.getVelocity();
		double x = this.getX();
		double y = this.getY();
		double z = this.getZ();

		if (bouncedThisTick) {
			double jx = (this.random.nextDouble() - 0.5) * 0.08;
			double jy = (this.random.nextDouble() - 0.5) * 0.08;
			double jz = (this.random.nextDouble() - 0.5) * 0.08;
			world.addParticle(flameParticle, x, y, z, vel.x * 0.24 + jx, vel.y * 0.24 + jy, vel.z * 0.24 + jz);
			return;
		}

		double progress = Math.min(1.0, this.age / (double) maxAge);
		int phase = this.getId() & 1;

		if (this.age == 1 || (this.age + phase) % 2 == 0) {
			double posSpread = this.isGust() ? 0.14 : (0.05 + progress * 0.26);
			double velSpread = this.isGust() ? 0.05 : (0.03 + progress * 0.07);
			double px = x + (this.random.nextDouble() - 0.5) * posSpread;
			double py = y + (this.random.nextDouble() - 0.5) * posSpread;
			double pz = z + (this.random.nextDouble() - 0.5) * posSpread;
			double vx = vel.x * 0.16 + (this.random.nextDouble() - 0.5) * velSpread;
			double vy = vel.y * 0.16 + (this.random.nextDouble() - 0.5) * velSpread + progress * 0.025;
			double vz = vel.z * 0.16 + (this.random.nextDouble() - 0.5) * velSpread;

			ParticleEffect chosen = (!this.isSoulFire() && !this.isGust() && this.random.nextFloat() < 0.30f)
					? ParticleTypes.SMALL_FLAME
					: flameParticle;
			world.addParticle(chosen, px, py, pz, vx, vy, vz);
		}

		if (this.isGust() && this.age % 3 == 0) {
			world.addParticle(ParticleTypes.CLOUD, x, y, z, vel.x * 0.12, vel.y * 0.12 + 0.01, vel.z * 0.12);
		} else if (!this.isGust() && progress > 0.72 && this.random.nextFloat() < 0.32f) {
			double sx = x + (this.random.nextDouble() - 0.5) * 0.24;
			double sy = y + (this.random.nextDouble() - 0.5) * 0.20;
			double sz = z + (this.random.nextDouble() - 0.5) * 0.24;
			world.addParticle(ParticleTypes.SMOKE, sx, sy, sz, vel.x * 0.08, 0.03 + this.random.nextDouble() * 0.02, vel.z * 0.08);
		}
	}

	private void tickServerEffects(ServerWorld world) {
		PlayerEntity owner = getOwnerPlayer(world);
		BlockPos currentBlockPos = BlockPos.ofFloored(this.getPos());
		BlockState currentState = world.getBlockState(currentBlockPos);

		if (currentState.getFluidState().isIn(FluidTags.WATER)) {
			world.spawnParticles(ParticleTypes.CLOUD, this.getX(), this.getY(), this.getZ(), 1, 0.05, 0.05, 0.05, 0.02);
			this.discard();
			return;
		}

		if (tryInteractBlock(world, currentBlockPos, currentState, owner)) {
			this.discard();
			return;
		}

		boolean gust = this.isGust();
		if (this.age % 2 == 0) {
			OilManager.tryIgniteOilBlocksNear(world, this.getPos(), gust ? 1.4 : 1.0, owner);
		}

		Box box = this.getBoundingBox();

		List<Entity> hits = world.getOtherEntities(owner, box,
				e -> (e instanceof LivingEntity || e instanceof ItemEntity) && e.isAlive() && !e.isSpectator());

		long worldTime = world.getTime();
		for (Entity hit : hits) {
			if (hit instanceof ItemEntity itemEntity) {
				if (!isBlockedByWall(world, this.getPos(), itemEntity) && this.hitEntities.add(itemEntity.getUuid())) {
					FlameStreamManager.trySmeltDroppedItem(world, itemEntity);
				}
				continue;
			}
			LivingEntity target = (LivingEntity) hit;
			if (owner != null && owner.isTeammate(target)) {
				continue;
			}
			if (isBlockedByWall(world, this.getPos(), target)) {
				continue;
			}
			if (!this.hitEntities.add(target.getUuid())) {
				continue;
			}

			if (target.getFireTicks() < AFTERBURN_SECONDS * 20) {
				target.setOnFireFor(AFTERBURN_SECONDS);
			}

			if (FlameStreamManager.tryClaimHitCooldown(target.getUuid(), worldTime)) {
				applyDamage(world, owner, target);
			}
		}
	}

	private void applyDamage(ServerWorld world, @Nullable PlayerEntity owner, LivingEntity target) {
		boolean gust = this.isGust();
		boolean soul = this.isSoulFire();
		float damage;
		boolean backCrit = false;

		if (gust) {
			damage = soul ? SOUL_GUST_DAMAGE : GUST_DAMAGE;
		} else {
			damage = this.backburner ? BACKBURNER_TICK_DAMAGE : NORMAL_TICK_DAMAGE;
			backCrit = this.backburner && isAttackingFromBehind(owner, target);
			if (backCrit) {
				damage *= BACKBURNER_CRIT_MULTIPLIER;
			}
		}

		DamageSource source = ModDamageTypes.of(world, ModDamageTypes.FLAMETHROWER, owner);
		Vec3d prevVelocity = target.getVelocity();
		target.timeUntilRegen = 0;
		boolean damaged = target.damage(source, damage);
		if (damaged) {
			BurnEscalationManager.addHeat(target, gust ? 22.0f : 6.0f);
			if (gust) {
				Vec3d vel = this.getVelocity();
				Vec3d push = new Vec3d(vel.x, 0.0, vel.z);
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

	private boolean isAttackingFromBehind(@Nullable PlayerEntity owner, LivingEntity target) {
		Vec3d targetForward = Vec3d.fromPolar(0.0f, target.getYaw()).normalize();
		Vec3d attackDir;
		if (owner != null) {
			Vec3d delta = target.getPos().subtract(owner.getPos());
			attackDir = new Vec3d(delta.x, 0.0, delta.z);
		} else {
			Vec3d vel = this.getVelocity();
			attackDir = new Vec3d(vel.x, 0.0, vel.z);
		}
		if (attackDir.lengthSquared() < 1.0E-4) {
			return false;
		}
		return attackDir.normalize().dotProduct(targetForward) >= BACKBURNER_BEHIND_DOT;
	}

	private boolean isBlockedByWall(ServerWorld world, Vec3d from, Entity target) {
		Vec3d targetCenter = target.getBoundingBox().getCenter();
		BlockHitResult hit = world.raycast(new RaycastContext(
				from,
				targetCenter,
				RaycastContext.ShapeType.COLLIDER,
				RaycastContext.FluidHandling.NONE,
				this
		));
		return hit.getType() == HitResult.Type.BLOCK;
	}

	private static boolean tryInteractBlock(ServerWorld world, BlockPos pos, BlockState state, @Nullable Entity attacker) {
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

	@Nullable
	private PlayerEntity getTrackedOwner(World world) {
		int id = this.dataTracker.get(OWNER_ENTITY_ID);
		if (id >= 0) {
			Entity e = world.getEntityById(id);
			if (e instanceof PlayerEntity player) {
				return player;
			}
		}
		if (world instanceof ServerWorld serverWorld) {
			return getOwnerPlayer(serverWorld);
		}
		return null;
	}

	@Nullable
	private PlayerEntity getOwnerPlayer(ServerWorld world) {
		return this.ownerUuid != null ? world.getPlayerByUuid(this.ownerUuid) : null;
	}

	@Override
	public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch, int interpolationSteps, boolean interpolate) {
		if (this.squaredDistanceTo(x, y, z) > 0.36) {
			this.setPosition(x, y, z);
		}
	}

	@Override
	protected Box calculateBoundingBox() {
		if (this.dataTracker == null) {
			return super.calculateBoundingBox();
		}
		double progress = Math.min(1.0, this.age / (double) this.getMaxAge());
		double r = this.isGust() ? (0.65 + progress * 0.35) : (0.38 + progress * 0.36);
		return new Box(
				this.getX() - r, this.getY() - r, this.getZ() - r,
				this.getX() + r, this.getY() + r, this.getZ() + r
		);
	}

	@Override
	public boolean shouldRender(double distance) {
		return distance < 4096.0;
	}

	@Override
	protected void readCustomDataFromNbt(NbtCompound nbt) {
		if (nbt.containsUuid("Owner")) {
			this.ownerUuid = nbt.getUuid("Owner");
		}
		this.backburner = nbt.getBoolean("Backburner");
		this.bounces = nbt.getInt("Bounces");
		this.dataTracker.set(SOUL_FIRE, nbt.getBoolean("SoulFire"));
		this.dataTracker.set(GUST, nbt.getBoolean("Gust"));
		if (nbt.contains("MaxAge")) {
			this.dataTracker.set(MAX_AGE, nbt.getInt("MaxAge"));
		}
	}

	@Override
	protected void writeCustomDataToNbt(NbtCompound nbt) {
		if (this.ownerUuid != null) {
			nbt.putUuid("Owner", this.ownerUuid);
		}
		nbt.putBoolean("Backburner", this.backburner);
		nbt.putInt("Bounces", this.bounces);
		nbt.putBoolean("SoulFire", this.isSoulFire());
		nbt.putBoolean("Gust", this.isGust());
		nbt.putInt("MaxAge", this.getMaxAge());
	}
}
