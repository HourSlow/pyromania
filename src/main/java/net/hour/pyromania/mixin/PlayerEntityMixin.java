package net.hour.pyromania.mixin;

import net.hour.pyromania.combat.BackdraftHandler;
import net.hour.pyromania.registry.ModEnchantments;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
public class PlayerEntityMixin {
	@Inject(
			method = "disableShield",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/entity/player/ItemCooldownManager;set(Lnet/minecraft/item/Item;I)V"
			)
	)
	private void pyromania$onShieldDisabled(boolean sprinting, CallbackInfo ci) {
		PlayerEntity self = (PlayerEntity) (Object) this;
		if (!(self.getWorld() instanceof ServerWorld serverWorld)) {
			return;
		}
		ItemStack active = self.getActiveItem();
		if (EnchantmentHelper.getLevel(ModEnchantments.BACKDRAFT, active) > 0) {
			BackdraftHandler.triggerBackdraft(serverWorld, self);
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void pyromania$stopDropAndRoll(CallbackInfo ci) {
		PlayerEntity self = (PlayerEntity) (Object) this;
		if (!(self.getWorld() instanceof ServerWorld serverWorld)) {
			return;
		}
		if (self.isSpectator() || !self.isSneaking() || !self.isOnGround() || self.getFireTicks() <= 0) {
			return;
		}
		if (self.isInLava() || serverWorld.getBlockState(self.getBlockPos()).getBlock() instanceof AbstractFireBlock) {
			return;
		}
		int nextTicks = Math.max(0, self.getFireTicks() - 2);
		self.setFireTicks(nextTicks);
		if (serverWorld.getTime() % 6 == 0) {
			serverWorld.spawnParticles(ParticleTypes.SMOKE,
					self.getX(), self.getY() + 0.4, self.getZ(),
					1, 0.25, 0.2, 0.25, 0.02);
			serverWorld.playSound(null, self.getX(), self.getY(), self.getZ(),
					SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.18f, 1.5f);
		}
	}
}
