package net.hour.pyromania.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import net.hour.pyromania.client.WildfireFogManager;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.CameraSubmersionType;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BackgroundRenderer.class)
public class BackgroundRendererMixin {
	@Shadow
	private static float red;

	@Shadow
	private static float green;

	@Shadow
	private static float blue;

	@Inject(method = "render", at = @At("TAIL"))
	private static void pyromania$applySmogColor(
			Camera camera,
			float tickDelta,
			ClientWorld world,
			int viewDistance,
			float skyDarkness,
			CallbackInfo ci
	) {
		if (camera.getSubmersionType() != CameraSubmersionType.NONE) {
			return;
		}
		float smog = WildfireFogManager.getSmogIntensity(tickDelta);
		if (smog <= 0.005f) {
			return;
		}
		float blend = MathHelper.clamp(smog * 0.78f, 0.0f, 0.78f);
		red = MathHelper.lerp(blend, red, 0.24f);
		green = MathHelper.lerp(blend, green, 0.17f);
		blue = MathHelper.lerp(blend, blue, 0.13f);
		RenderSystem.clearColor(red, green, blue, 0.0f);
	}

	@Inject(method = "applyFog", at = @At("TAIL"))
	private static void pyromania$applySmogDistance(
			Camera camera,
			BackgroundRenderer.FogType fogType,
			float viewDistance,
			boolean thickFog,
			float tickDelta,
			CallbackInfo ci
	) {
		if (camera.getSubmersionType() != CameraSubmersionType.NONE) {
			return;
		}
		float smog = WildfireFogManager.getSmogIntensity(tickDelta);
		if (smog <= 0.005f) {
			return;
		}

		float currentStart = RenderSystem.getShaderFogStart();
		float currentEnd = RenderSystem.getShaderFogEnd();

		if (fogType == BackgroundRenderer.FogType.FOG_SKY) {
			float targetEnd = MathHelper.lerp(smog, currentEnd, Math.min(currentEnd, 34.0f));
			RenderSystem.setShaderFogStart(Math.min(currentStart, 0.0f));
			RenderSystem.setShaderFogEnd(Math.min(currentEnd, targetEnd));
		} else {
			float targetStart = MathHelper.lerp(smog, currentStart, 2.0f);
			float targetEnd = MathHelper.lerp(smog, currentEnd, Math.min(currentEnd, 22.0f));
			RenderSystem.setShaderFogStart(Math.min(currentStart, targetStart));
			RenderSystem.setShaderFogEnd(Math.min(currentEnd, targetEnd));
		}
	}
}
