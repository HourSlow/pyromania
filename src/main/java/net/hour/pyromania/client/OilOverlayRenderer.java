package net.hour.pyromania.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.hour.pyromania.Pyromania;
import net.hour.pyromania.registry.ModBlocks;
import net.hour.pyromania.registry.ModEffects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

@Environment(EnvType.CLIENT)
public final class OilOverlayRenderer {
	private static final Identifier OIL_OVERLAY_TEXTURE = Pyromania.id("textures/misc/oil_overlay.png");

	private static float prevAlpha = 0.0f;
	private static float currentAlpha = 0.0f;

	private OilOverlayRenderer() {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(OilOverlayRenderer::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			prevAlpha = 0.0f;
			currentAlpha = 0.0f;
		});
		HudRenderCallback.EVENT.register(OilOverlayRenderer::render);
	}

	private static void tick(MinecraftClient client) {
		prevAlpha = currentAlpha;
		if (client.player == null || client.world == null || client.player.isSpectator()) {
			currentAlpha = 0.0f;
			return;
		}

		BlockPos feetPos = client.player.getBlockPos();
		BlockPos eyePos = BlockPos.ofFloored(client.player.getEyePos());
		boolean inOilBlock = client.world.getBlockState(feetPos).isOf(ModBlocks.OIL_LAYER)
				|| client.world.getBlockState(eyePos).isOf(ModBlocks.OIL_LAYER);
		boolean hasOiledEffect = client.player.hasStatusEffect(ModEffects.OILED);

		float target = inOilBlock ? 0.88f : (hasOiledEffect ? 0.55f : 0.0f);
		float speed = target > currentAlpha ? 0.16f : 0.08f;
		currentAlpha += (target - currentAlpha) * speed;
		if (currentAlpha < 0.01f && target == 0.0f) {
			currentAlpha = 0.0f;
		}
	}

	private static void render(DrawContext drawContext, float tickDelta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null || client.options.hudHidden || client.player.isSpectator()) {
			return;
		}
		float alpha = MathHelper.lerp(tickDelta, prevAlpha, currentAlpha);
		if (alpha <= 0.01f) {
			return;
		}

		int width = drawContext.getScaledWindowWidth();
		int height = drawContext.getScaledWindowHeight();

		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		drawContext.setShaderColor(1.0f, 1.0f, 1.0f, alpha);
		drawContext.drawTexture(OIL_OVERLAY_TEXTURE, 0, 0, -90, 0.0f, 0.0f, width, height, width, height);
		drawContext.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
		RenderSystem.disableBlend();
		RenderSystem.depthMask(true);
		RenderSystem.enableDepthTest();
	}
}
