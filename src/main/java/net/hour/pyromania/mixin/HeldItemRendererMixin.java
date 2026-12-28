package net.hour.pyromania.mixin;

import net.hour.pyromania.combat.FlameStreamManager;
import net.hour.pyromania.item.FlamethrowerAnimationState;
import net.hour.pyromania.item.FlamethrowerItem;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin {
	@Inject(
			method = "renderFirstPersonItem",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V"
			)
	)
	private void pyromania$applyFlamethrowerRecoil(
			AbstractClientPlayerEntity player,
			float tickDelta,
			float pitch,
			Hand hand,
			float swingProgress,
			ItemStack item,
			float equipProgress,
			MatrixStack matrices,
			VertexConsumerProvider vertexConsumers,
			int light,
			CallbackInfo ci
	) {
		if (hand != Hand.MAIN_HAND || !(item.getItem() instanceof FlamethrowerItem)) {
			return;
		}

		float recoil = FlamethrowerAnimationState.getRecoil(tickDelta);
		if (recoil > 0.005f) {
			matrices.translate(0.0f, -recoil * 0.03f, recoil * 0.14f);
			matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(recoil * 9.0f));
		}

		if (FlameStreamManager.isLocalFiring()
				&& !player.isSubmergedInWater()
				&& FlamethrowerItem.hasFuel(player, item, 1)) {
			float time = player.age + tickDelta;
			float jx = MathHelper.sin(time * 2.9f) * 0.004f;
			float jy = MathHelper.cos(time * 3.7f) * 0.004f;
			matrices.translate(jx, jy, 0.018f);
		}
	}
}
