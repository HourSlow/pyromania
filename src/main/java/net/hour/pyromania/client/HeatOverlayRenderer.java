package net.hour.pyromania.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.hour.pyromania.Pyromania;
import net.hour.pyromania.network.HeatNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

@Environment(EnvType.CLIENT)
public final class HeatOverlayRenderer {
	private static final Identifier HEAT_OVERLAY_TEXTURE = Pyromania.id("textures/misc/heat_overlay.png");

	private static float targetHeat = 0.0f;
	private static float prevHeat = 0.0f;
	private static float currentHeat = 0.0f;

	private HeatOverlayRenderer() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(HeatNetworking.CONVECTION_HEAT_ID, (client, handler, buf, responseSender) -> {
			float heat = buf.readFloat();
			client.execute(() -> targetHeat = MathHelper.clamp(heat, 0.0f, 1.0f));
		});

		ClientTickEvents.END_CLIENT_TICK.register(HeatOverlayRenderer::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			targetHeat = 0.0f;
			prevHeat = 0.0f;
			currentHeat = 0.0f;
		});
		HudRenderCallback.EVENT.register(HeatOverlayRenderer::render);
	}

	private static void tick(MinecraftClient client) {
		prevHeat = currentHeat;
		if (client.player == null || client.world == null || client.player.isSpectator()) {
			targetHeat = 0.0f;
			currentHeat = 0.0f;
			return;
		}
		currentHeat += (targetHeat - currentHeat) * 0.2f;
		if (currentHeat < 0.01f && targetHeat == 0.0f) {
			currentHeat = 0.0f;
		}
	}

	private static void render(DrawContext drawContext, float tickDelta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null || client.world == null || client.options.hudHidden || client.player.isSpectator()) {
			return;
		}
		float heat = MathHelper.lerp(tickDelta, prevHeat, currentHeat);
		if (heat <= 0.02f) {
			return;
		}

		float time = (client.world.getTime() + tickDelta);
		float pulseSpeed = heat > 0.65f ? 0.45f : 0.22f;
		float pulse = 0.84f + 0.16f * MathHelper.sin(time * pulseSpeed);
		float alpha = MathHelper.clamp(heat * 0.78f * pulse, 0.0f, 0.85f);

		int width = drawContext.getScaledWindowWidth();
		int height = drawContext.getScaledWindowHeight();

		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		drawContext.setShaderColor(1.0f, 0.92f - heat * 0.25f, 0.85f - heat * 0.45f, alpha);
		drawContext.drawTexture(HEAT_OVERLAY_TEXTURE, 0, 0, -90, 0.0f, 0.0f, width, height, width, height);
		drawContext.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
		RenderSystem.disableBlend();
		RenderSystem.depthMask(true);
		RenderSystem.enableDepthTest();
	}
}
