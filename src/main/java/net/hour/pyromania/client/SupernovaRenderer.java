package net.hour.pyromania.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.hour.pyromania.Pyromania;
import net.hour.pyromania.network.SupernovaNetworking;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class SupernovaRenderer {
	private static final int MAX_BLASTS = 12;
	private static final int DOME_SLICES = 24;
	private static final int DOME_RINGS = 6;
	private static final List<SupernovaBlast> ACTIVE_BLASTS = new ArrayList<>();

	@Nullable
	private static ShaderProgram supernovaShader;

	private SupernovaRenderer() {
	}

	public static void register() {
		CoreShaderRegistrationCallback.EVENT.register(context ->
				context.register(Pyromania.id("supernova_blast"), VertexFormats.POSITION_COLOR_TEXTURE, program -> supernovaShader = program)
		);

		ClientPlayNetworking.registerGlobalReceiver(SupernovaNetworking.SUPERNOVA_BLAST_ID, (client, handler, buf, responseSender) -> {
			double x = buf.readDouble();
			double y = buf.readDouble();
			double z = buf.readDouble();
			float radius = buf.readFloat();
			int durationTicks = buf.readShort();

			client.execute(() -> {
				if (client.world != null) {
					float seed = (client.world.random.nextFloat() * 0.9f) + 0.05f;
					ACTIVE_BLASTS.add(new SupernovaBlast(
							client.world.getRegistryKey(),
							new Vec3d(x, y, z),
							Math.max(2.0f, radius),
							client.world.getTime(),
							Math.max(10, durationTicks),
							seed
					));
					while (ACTIVE_BLASTS.size() > MAX_BLASTS) {
						ACTIVE_BLASTS.remove(0);
					}
				}
			});
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ACTIVE_BLASTS.clear());
		WorldRenderEvents.AFTER_TRANSLUCENT.register(SupernovaRenderer::render);
	}

	private static void render(WorldRenderContext context) {
		if (supernovaShader == null || ACTIVE_BLASTS.isEmpty()) {
			return;
		}
		ClientWorld world = context.world();
		if (world == null) {
			return;
		}

		RegistryKey<World> currentWorld = world.getRegistryKey();
		double now = world.getTime() + context.tickDelta();

		Iterator<SupernovaBlast> it = ACTIVE_BLASTS.iterator();
		while (it.hasNext()) {
			SupernovaBlast blast = it.next();
			if (!blast.worldKey.equals(currentWorld) || (now - blast.startTime) >= blast.durationTicks) {
				it.remove();
			}
		}

		if (ACTIVE_BLASTS.isEmpty()) {
			return;
		}

		MatrixStack matrices = context.matrixStack();
		Vec3d cam = context.camera().getPos();

		matrices.push();
		matrices.translate(-cam.x, -cam.y, -cam.z);
		Matrix4f matrix = matrices.peek().getPositionMatrix();

		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.setShader(() -> supernovaShader);

		BufferBuilder buffer = Tessellator.getInstance().getBuffer();
		buffer.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR_TEXTURE);

		for (SupernovaBlast blast : ACTIVE_BLASTS) {
			float progress = (float) MathHelper.clamp((now - blast.startTime) / (double) blast.durationTicks, 0.0, 1.0);
			emitBlastGeometry(buffer, matrix, cam, blast, progress);
		}

		BufferRenderer.drawWithGlobalProgram(buffer.end());

		RenderSystem.enableCull();
		RenderSystem.depthMask(true);
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableBlend();
		matrices.pop();
	}

	private static void emitBlastGeometry(
			BufferBuilder buffer,
			Matrix4f matrix,
			Vec3d cam,
			SupernovaBlast blast,
			float progress
	) {
		float inv = 1.0f - progress;
		float easeOut = 1.0f - inv * inv * inv;
		float ringEase = 1.0f - inv * inv;

		float cx = (float) blast.center.x;
		float cy = (float) blast.center.y;
		float cz = (float) blast.center.z;

		float ringRadius = MathHelper.lerp(easeOut, 0.75f, blast.radius * 1.14f);
		float groundY = cy - 0.68f;
		emitHorizontalDisc(buffer, matrix, cx, groundY, cz, ringRadius, progress, 0.0f, 1.0f, blast.seed);
		emitHorizontalDisc(buffer, matrix, cx, groundY + 0.32f, cz, ringRadius * 0.94f, progress, 0.0f, 0.85f, blast.seed + 0.13f);

		float haloRadius = MathHelper.lerp(ringEase, 0.55f, blast.radius * 0.95f);
		float haloY = cy + MathHelper.lerp(easeOut, 0.05f, 2.35f);
		emitHorizontalDisc(buffer, matrix, cx, haloY, cz, haloRadius, progress, 1.0f, 1.0f, blast.seed);

		float domeRadius = MathHelper.lerp(easeOut, 0.65f, blast.radius * 1.05f);
		float domeHeight = domeRadius * 0.76f;
		float domeBaseY = cy - 0.72f;
		emitBlastDome(buffer, matrix, cam, cx, domeBaseY, cz, domeRadius, domeHeight, progress, blast.seed);
	}

	private static void emitHorizontalDisc(
			BufferBuilder buffer,
			Matrix4f matrix,
			float cx, float y, float cz,
			float radius,
			float progress,
			float layer,
			float weight,
			float seed
	) {
		float x0 = cx - radius;
		float x1 = cx + radius;
		float z0 = cz - radius;
		float z1 = cz + radius;

		buffer.vertex(matrix, x0, y, z0).color(progress, layer, weight, seed).texture(-1.0f, -1.0f).next();
		buffer.vertex(matrix, x0, y, z1).color(progress, layer, weight, seed).texture(-1.0f, 1.0f).next();
		buffer.vertex(matrix, x1, y, z1).color(progress, layer, weight, seed).texture(1.0f, 1.0f).next();
		buffer.vertex(matrix, x1, y, z0).color(progress, layer, weight, seed).texture(1.0f, -1.0f).next();
	}

	private static void emitBlastDome(
			BufferBuilder buffer,
			Matrix4f matrix,
			Vec3d cam,
			float cx, float baseY, float cz,
			float radius,
			float height,
			float progress,
			float seed
	) {
		double minLat = -0.10;
		double maxLat = Math.PI * 0.5;

		for (int r = 0; r < DOME_RINGS; r++) {
			float v0 = r / (float) DOME_RINGS;
			float v1 = (r + 1) / (float) DOME_RINGS;
			double lat0 = MathHelper.lerp(v0, minLat, maxLat);
			double lat1 = MathHelper.lerp(v1, minLat, maxLat);

			double cosLat0 = Math.cos(lat0);
			double sinLat0 = Math.sin(lat0);
			double cosLat1 = Math.cos(lat1);
			double sinLat1 = Math.sin(lat1);

			for (int s = 0; s < DOME_SLICES; s++) {
				float u0 = s / (float) DOME_SLICES;
				float u1 = (s + 1) / (float) DOME_SLICES;
				double lon0 = u0 * Math.PI * 2.0;
				double lon1 = u1 * Math.PI * 2.0;

				double cosLon0 = Math.cos(lon0);
				double sinLon0 = Math.sin(lon0);
				double cosLon1 = Math.cos(lon1);
				double sinLon1 = Math.sin(lon1);

				emitDomeVertex(buffer, matrix, cam, cx, baseY, cz, radius, height, cosLat0 * cosLon0, sinLat0, cosLat0 * sinLon0, u0, v0, progress, seed);
				emitDomeVertex(buffer, matrix, cam, cx, baseY, cz, radius, height, cosLat0 * cosLon1, sinLat0, cosLat0 * sinLon1, u1, v0, progress, seed);
				emitDomeVertex(buffer, matrix, cam, cx, baseY, cz, radius, height, cosLat1 * cosLon1, sinLat1, cosLat1 * sinLon1, u1, v1, progress, seed);
				emitDomeVertex(buffer, matrix, cam, cx, baseY, cz, radius, height, cosLat1 * cosLon0, sinLat1, cosLat1 * sinLon0, u0, v1, progress, seed);
			}
		}
	}

	private static void emitDomeVertex(
			BufferBuilder buffer,
			Matrix4f matrix,
			Vec3d cam,
			float cx, float baseY, float cz,
			float radius,
			float height,
			double nx, double ny, double nz,
			float u, float v,
			float progress,
			float seed
	) {
		float vx = cx + (float) (nx * radius);
		float vy = baseY + (float) (ny * height);
		float vz = cz + (float) (nz * radius);

		double dx = cam.x - vx;
		double dy = cam.y - vy;
		double dz = cam.z - vz;
		double invLen = 1.0 / Math.max(1.0E-4, Math.sqrt(dx * dx + dy * dy + dz * dz));
		double ndotv = Math.abs(nx * dx * invLen + ny * dy * invLen + nz * dz * invLen);
		float rim = MathHelper.clamp((float) Math.pow(1.0 - ndotv, 1.5), 0.14f, 1.0f);

		buffer.vertex(matrix, vx, vy, vz).color(progress, 0.5f, rim, seed).texture(u, v).next();
	}

	private static final class SupernovaBlast {
		final RegistryKey<World> worldKey;
		final Vec3d center;
		final float radius;
		final long startTime;
		final int durationTicks;
		final float seed;

		SupernovaBlast(
				RegistryKey<World> worldKey,
				Vec3d center,
				float radius,
				long startTime,
				int durationTicks,
				float seed
		) {
			this.worldKey = worldKey;
			this.center = center;
			this.radius = radius;
			this.startTime = startTime;
			this.durationTicks = durationTicks;
			this.seed = seed;
		}
	}
}
