package net.hour.pyromania.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.hour.pyromania.Pyromania;
import net.hour.pyromania.network.OilBurnNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class OilBurnRenderer {
	private static final Identifier OIL_TEXTURE = Pyromania.id("textures/block/oil_layer.png");
	private static final List<BurningOilCell> ACTIVE_CELLS = new ArrayList<>();

	@Nullable
	private static ShaderProgram oilBurnShader;

	private OilBurnRenderer() {
	}

	public static void register() {
		CoreShaderRegistrationCallback.EVENT.register(context ->
				context.register(Pyromania.id("oil_burn"), VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, program -> oilBurnShader = program)
		);

		ClientPlayNetworking.registerGlobalReceiver(OilBurnNetworking.OIL_BURN_EFFECT_ID, (client, handler, buf, responseSender) -> {
			BlockPos pos = buf.readBlockPos();
			byte faceMask = buf.readByte();
			boolean thin = buf.readBoolean();
			byte fromDx = buf.readByte();
			byte fromDy = buf.readByte();
			byte fromDz = buf.readByte();
			int durationTicks = buf.readShort();

			client.execute(() -> {
				if (client.world == null) {
					return;
				}
				int clampedDuration = Math.max(4, durationTicks);
				ACTIVE_CELLS.add(new BurningOilCell(
						client.world.getRegistryKey(),
						pos,
						faceMask,
						thin,
						fromDx,
						fromDy,
						fromDz,
						client.world.getTime(),
						clampedDuration
				));
				ScorchDecalRenderer.addOilBurnScorch(client.world, pos, faceMask, clampedDuration);
			});
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ACTIVE_CELLS.clear());
		WorldRenderEvents.AFTER_TRANSLUCENT.register(OilBurnRenderer::render);
	}

	private static void render(WorldRenderContext context) {
		if (oilBurnShader == null || ACTIVE_CELLS.isEmpty()) {
			return;
		}
		ClientWorld world = context.world();
		if (world == null) {
			return;
		}

		RegistryKey<World> currentWorld = world.getRegistryKey();
		double now = world.getTime() + context.tickDelta();

		Iterator<BurningOilCell> it = ACTIVE_CELLS.iterator();
		while (it.hasNext()) {
			BurningOilCell cell = it.next();
			if (!cell.worldKey.equals(currentWorld) || (now - cell.startTime) >= cell.durationTicks) {
				it.remove();
			}
		}

		if (ACTIVE_CELLS.isEmpty()) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();
		MatrixStack matrices = context.matrixStack();
		Vec3d cam = context.camera().getPos();

		matrices.push();
		matrices.translate(-cam.x, -cam.y, -cam.z);
		Matrix4f matrix = matrices.peek().getPositionMatrix();

		client.gameRenderer.getLightmapTextureManager().enable();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.setShader(() -> oilBurnShader);
		RenderSystem.setShaderTexture(0, OIL_TEXTURE);

		BufferBuilder buffer = Tessellator.getInstance().getBuffer();
		buffer.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);

		for (BurningOilCell cell : ACTIVE_CELLS) {
			float progress = (float) MathHelper.clamp((now - cell.startTime) / (double) cell.durationTicks, 0.0, 1.0);
			float seed = ((cell.pos.hashCode() & 0xFF) / 255.0f);
			int light = WorldRenderer.getLightmapCoordinates(world, cell.pos);
			emitCellFaces(buffer, matrix, cell, progress, seed, light);
		}

		BufferRenderer.drawWithGlobalProgram(buffer.end());

		RenderSystem.enableCull();
		RenderSystem.depthMask(true);
		RenderSystem.disableBlend();
		client.gameRenderer.getLightmapTextureManager().disable();
		matrices.pop();
	}

	private static void emitCellFaces(
			BufferBuilder buffer,
			Matrix4f matrix,
			BurningOilCell cell,
			float progress,
			float seed,
			int light
	) {
		float x0 = cell.pos.getX();
		float y0 = cell.pos.getY();
		float z0 = cell.pos.getZ();
		float x1 = x0 + 1.0f;
		float y1 = y0 + 1.0f;
		float z1 = z0 + 1.0f;
		float t = cell.thin ? (1.0f / 16.0f) : (2.0f / 16.0f);

		float ox = toCoord(cell.fromDx);
		float oy = toCoord(cell.fromDy);
		float oz = toCoord(cell.fromDz);

		if ((cell.faceMask & 1) != 0) {
			float y = y0 + t;
			putQuad(buffer, matrix,
					x0, y, z0, 0f, 0f,
					x0, y, z1, 0f, 1f,
					x1, y, z1, 1f, 1f,
					x1, y, z0, 1f, 0f,
					progress, ox, oz, seed, light);
		}
		if ((cell.faceMask & 2) != 0) {
			float y = y1 - t;
			putQuad(buffer, matrix,
					x0, y, z1, 0f, 1f,
					x0, y, z0, 0f, 0f,
					x1, y, z0, 1f, 0f,
					x1, y, z1, 1f, 1f,
					progress, ox, oz, seed, light);
		}
		if ((cell.faceMask & 4) != 0) {
			float z = z0 + t;
			putQuad(buffer, matrix,
					x0, y0, z, 0f, 0f,
					x1, y0, z, 1f, 0f,
					x1, y1, z, 1f, 1f,
					x0, y1, z, 0f, 1f,
					progress, ox, oy, seed, light);
		}
		if ((cell.faceMask & 8) != 0) {
			float z = z1 - t;
			putQuad(buffer, matrix,
					x1, y0, z, 1f, 0f,
					x0, y0, z, 0f, 0f,
					x0, y1, z, 0f, 1f,
					x1, y1, z, 1f, 1f,
					progress, ox, oy, seed, light);
		}
		if ((cell.faceMask & 16) != 0) {
			float x = x0 + t;
			putQuad(buffer, matrix,
					x, y0, z1, 1f, 0f,
					x, y0, z0, 0f, 0f,
					x, y1, z0, 0f, 1f,
					x, y1, z1, 1f, 1f,
					progress, oz, oy, seed, light);
		}
		if ((cell.faceMask & 32) != 0) {
			float x = x1 - t;
			putQuad(buffer, matrix,
					x, y0, z0, 0f, 0f,
					x, y0, z1, 1f, 0f,
					x, y1, z1, 1f, 1f,
					x, y1, z0, 0f, 1f,
					progress, oz, oy, seed, light);
		}
	}

	private static void putQuad(
			BufferBuilder buffer,
			Matrix4f matrix,
			float x0, float y0, float z0, float u0, float v0,
			float x1, float y1, float z1, float u1, float v1,
			float x2, float y2, float z2, float u2, float v2,
			float x3, float y3, float z3, float u3, float v3,
			float r, float g, float b, float a,
			int light
	) {
		buffer.vertex(matrix, x0, y0, z0).color(r, g, b, a).texture(u0, v0).light(light).next();
		buffer.vertex(matrix, x1, y1, z1).color(r, g, b, a).texture(u1, v1).light(light).next();
		buffer.vertex(matrix, x2, y2, z2).color(r, g, b, a).texture(u2, v2).light(light).next();
		buffer.vertex(matrix, x3, y3, z3).color(r, g, b, a).texture(u3, v3).light(light).next();
	}

	private static float toCoord(byte delta) {
		if (delta < 0) {
			return 0.0f;
		}
		if (delta > 0) {
			return 1.0f;
		}
		return 0.5f;
	}

	private static final class BurningOilCell {
		final RegistryKey<World> worldKey;
		final BlockPos pos;
		final byte faceMask;
		final boolean thin;
		final byte fromDx;
		final byte fromDy;
		final byte fromDz;
		final long startTime;
		final int durationTicks;

		BurningOilCell(
				RegistryKey<World> worldKey,
				BlockPos pos,
				byte faceMask,
				boolean thin,
				byte fromDx,
				byte fromDy,
				byte fromDz,
				long startTime,
				int durationTicks
		) {
			this.worldKey = worldKey;
			this.pos = pos;
			this.faceMask = faceMask;
			this.thin = thin;
			this.fromDx = fromDx;
			this.fromDy = fromDy;
			this.fromDz = fromDz;
			this.startTime = startTime;
			this.durationTicks = durationTicks;
		}
	}
}
