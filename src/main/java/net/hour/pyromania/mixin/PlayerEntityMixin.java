package net.hour.pyromania.mixin;

import net.hour.pyromania.combat.BackdraftHandler;
import net.hour.pyromania.registry.ModEnchantments;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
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
}
