package net.hour.pyromania.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FireballEntity;
import net.minecraft.item.FireChargeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FireChargeItem.class)
public abstract class FireChargeItemMixin extends Item {
	public FireChargeItemMixin(Settings settings) {
		super(settings);
	}

	@Inject(method = "useOnBlock", at = @At("HEAD"), cancellable = true)
	private void pyromania$skipBlockPlace(ItemUsageContext context, CallbackInfoReturnable<ActionResult> cir) {
		cir.setReturnValue(ActionResult.PASS);
	}

	@Override
	public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
		ItemStack stack = user.getStackInHand(hand);
		user.getItemCooldownManager().set(this, 15);
		world.playSound(null, user.getX(), user.getY(), user.getZ(),
				SoundEvents.ENTITY_GHAST_SHOOT, SoundCategory.PLAYERS,
				0.85f, 0.9f + world.random.nextFloat() * 0.25f);

		if (!world.isClient) {
			Vec3d look = user.getRotationVec(1.0f).normalize();
			Vec3d spawn = user.getEyePos().add(look.multiply(0.9));
			FireballEntity fireball = new FireballEntity(world, user, look.x, look.y, look.z, 1);
			fireball.setPosition(spawn.x, spawn.y, spawn.z);
			fireball.setVelocity(look.multiply(0.9));
			world.spawnEntity(fireball);
		}

		user.incrementStat(Stats.USED.getOrCreateStat(this));
		if (!user.getAbilities().creativeMode) {
			stack.decrement(1);
		}
		return TypedActionResult.success(stack, world.isClient);
	}
}
