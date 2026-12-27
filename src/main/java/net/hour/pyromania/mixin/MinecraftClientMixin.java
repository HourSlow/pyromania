package net.hour.pyromania.mixin;

import net.hour.pyromania.item.FlamethrowerItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
	@Shadow
	@Nullable
	public ClientPlayerEntity player;

	@Shadow
	@Nullable
	public ClientPlayerInteractionManager interactionManager;

	@Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
	private void pyromania$cancelFlamethrowerMelee(CallbackInfoReturnable<Boolean> cir) {
		if (this.player != null && this.player.getMainHandStack().getItem() instanceof FlamethrowerItem) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
	private void pyromania$cancelFlamethrowerMining(boolean breaking, CallbackInfo ci) {
		if (this.player != null && this.player.getMainHandStack().getItem() instanceof FlamethrowerItem) {
			if (this.interactionManager != null) {
				this.interactionManager.cancelBlockBreaking();
			}
			ci.cancel();
		}
	}
}
