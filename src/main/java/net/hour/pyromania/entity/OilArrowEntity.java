package net.hour.pyromania.entity;

import net.hour.pyromania.block.OilLayerBlock;
import net.hour.pyromania.combat.OilManager;
import net.hour.pyromania.registry.ModEntities;
import net.hour.pyromania.registry.ModItems;
import net.hour.pyromania.registry.ModParticles;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

public class OilArrowEntity extends PersistentProjectileEntity {
	public OilArrowEntity(EntityType<? extends OilArrowEntity> entityType, World world) {
		super(entityType, world);
	}

	public OilArrowEntity(World world, LivingEntity owner) {
		super(ModEntities.OIL_ARROW, owner, world);
	}

	public OilArrowEntity(World world, double x, double y, double z) {
		super(ModEntities.OIL_ARROW, x, y, z, world);
	}

	@Override
	protected ItemStack asItemStack() {
		return new ItemStack(ModItems.OIL_ARROW);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.getWorld().isClient && !this.inGround && this.age % 2 == 0) {
			this.getWorld().addParticle(ModParticles.OIL_DROPLET, this.getX(), this.getY(), this.getZ(), 0.0, -0.02, 0.0);
		}
	}

	@Override
	protected void onHit(LivingEntity target) {
		super.onHit(target);
		if (this.getWorld() instanceof ServerWorld serverWorld) {
			OilManager.applyOil(target, this.getOwner());
			if (this.isOnFire() || target.isOnFire() || target.getFireTicks() > 0) {
				OilManager.detonateOiledEntity(serverWorld, target, this.getOwner());
			}
		}
	}

	@Override
	protected void onBlockHit(BlockHitResult blockHitResult) {
		super.onBlockHit(blockHitResult);
		if (this.getWorld() instanceof ServerWorld serverWorld) {
			BlockPos oilPos = blockHitResult.getBlockPos().offset(blockHitResult.getSide());
			OilManager.placeSmallOilSplash(serverWorld, oilPos, this.getOwner());
			boolean nearFire = this.isOnFire();
			if (!nearFire) {
				for (Direction dir : Direction.values()) {
					if (OilLayerBlock.isFireSource(serverWorld.getBlockState(oilPos.offset(dir)))) {
						nearFire = true;
						break;
					}
				}
			}
			if (nearFire) {
				OilManager.igniteOilBlocks(serverWorld, oilPos, this.getOwner());
			}
		}
	}
}
