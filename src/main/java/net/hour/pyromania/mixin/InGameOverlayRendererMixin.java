package net.hour.pyromania.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameOverlayRenderer.class)
public class InGameOverlayRendererMixin {
	@Inject(method = "renderFireOverlay", at = @At("HEAD"))
	private static void pyromania$lowerFireOverlayStart(MinecraftClient client, MatrixStack matrices, CallbackInfo ci) {
		matrices.push();
		matrices.translate(0.0f, -0.22f, 0.0f);
	}

	@Inject(method = "renderFireOverlay", at = @At("RETURN"))
	private static void pyromania$lowerFireOverlayEnd(MinecraftClient client, MatrixStack matrices, CallbackInfo ci) {
		matrices.pop();
	}
}
