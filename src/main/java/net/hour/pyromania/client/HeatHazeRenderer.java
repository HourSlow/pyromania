package net.hour.pyromania.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.hour.pyromania.Pyromania;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.CameraSubmersionType;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Environment(EnvType.CLIENT)
public final class HeatHazeRenderer {
	private static final int MAX_PLUMES = 40;
	private static final int SCAN_RADIUS = 18;
	private static final int CELL_SIZE = 2;
	private static final Map<Long, HazePlume> ACTIVE_PLUMES = new HashMap<>();

	@Nullable
	private static ShaderProgram heatHazeShader;
	private static int sceneCopyTex = 0;
	private static int copyWidth = 0;
	private static int copyHeight = 0;

	private HeatHazeRenderer() {
	}

	public static void register() {
		CoreShaderRegistrationCallback.EVENT.register(context ->
				context.register(Pyromania.id("heat_haze"), VertexFormats.POSITION_COLOR_TEXTURE, program -> heatHazeShader = program)
		);

		ClientTickEvents.END_CLIENT_TICK.register(HeatHazeRenderer::tickScan);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ACTIVE_PLUMES.clear());
		WorldRenderEvents.AFTER_TRANSLUCENT.register(HeatHazeRenderer::render);
	}

	private static void tickScan(MinecraftClient client) {
		if (client.world == null || client.player == null) {
			ACTIVE_PLUMES.clear();
			return;
		}

		Iterator<HazePlume> fadeIt = ACTIVE_PLUMES.values().iterator();
		while (fadeIt.hasNext()) {
			HazePlume p = fadeIt.next();
			p.prevFade = p.fade;
			if (p.present) {
				p.fade = Math.min(1.0f, p.fade + 0.12f);
			} else {
				p.fade = Math.max(0.0f, p.fade - 0.12f);
				if (p.fade <= 0.01f) {
					fadeIt.remove();
				}
			}
		}

		if (client.world.getTime() % 6 != 0) {
			return;
		}

		ClientWorld world = client.world;
		BlockPos origin = client.player.getBlockPos();
		BlockPos.Mutable mutable = new BlockPos.Mutable();
		BlockPos.Mutable above = new BlockPos.Mutable();
		List<HazePlume> candidates = new ArrayList<>();

		int minCellX = Math.floorDiv(origin.getX() - SCAN_RADIUS, CELL_SIZE);
		int maxCellX = Math.floorDiv(origin.getX() + SCAN_RADIUS, CELL_SIZE);
		int minCellZ = Math.floorDiv(origin.getZ() - SCAN_RADIUS, CELL_SIZE);
		int maxCellZ = Math.floorDiv(origin.getZ() + SCAN_RADIUS, CELL_SIZE);
		int minY = origin.getY() - 6;
		int maxY = origin.getY() + 6;
		int maxDistSq = SCAN_RADIUS * SCAN_RADIUS;

		for (int cx = minCellX; cx <= maxCellX; cx++) {
			int worldCellX = cx * CELL_SIZE;
			for (int cz = minCellZ; cz <= maxCellZ; cz++) {
				int worldCellZ = cz * CELL_SIZE;
				int dx = worldCellX - origin.getX();
				int dz = worldCellZ - origin.getZ();
				if (dx * dx + dz * dz > maxDistSq) {
					continue;
				}
				HazePlume found = findPlumeInCell(world, cx, cz, worldCellX, worldCellZ, minY, maxY, mutable, above, origin);
				if (found != null) {
					candidates.add(found);
				}
			}
		}

		if (candidates.size() > MAX_PLUMES) {
			candidates.sort(Comparator.comparingDouble(p -> p.distSq));
			candidates = candidates.subList(0, MAX_PLUMES);
		}

		Set<Long> seenKeys = new HashSet<>();
		for (HazePlume cand : candidates) {
			seenKeys.add(cand.cellKey);
			HazePlume existing = ACTIVE_PLUMES.get(cand.cellKey);
			if (existing != null) {
				existing.present = true;
				existing.intensity = cand.intensity;
				existing.width = cand.width;
				existing.height = cand.height;
			} else {
				ACTIVE_PLUMES.put(cand.cellKey, cand);
			}
		}

		for (Map.Entry<Long, HazePlume> entry : ACTIVE_PLUMES.entrySet()) {
			if (!seenKeys.contains(entry.getKey())) {
				entry.getValue().present = false;
			}
		}
	}

	@Nullable
	private static HazePlume findPlumeInCell(
			ClientWorld world,
			int cx,
			int cz,
			int cellX,
			int cellZ,
			int minY,
			int maxY,
			BlockPos.Mutable mutable,
			BlockPos.Mutable above,
			BlockPos origin
	) {
		for (int y = maxY; y >= minY; y--) {
			for (int ox = 0; ox < CELL_SIZE; ox++) {
				for (int oz = 0; oz < CELL_SIZE; oz++) {
					int x = cellX + ox;
					int z = cellZ + oz;
					mutable.set(x, y, z);
					BlockState state = world.getBlockState(mutable);
					if (state.isAir()) {
						continue;
					}

					float intensity;
					float width;
					float height;
					float speed;
					float warmTint;

					if (state.getBlock() instanceof AbstractFireBlock) {
						int neighbors = countNearbyHeat(world, x, y, z);
						boolean big = neighbors >= 3;
						intensity = big ? 0.85f : 0.58f;
						width = big ? 2.5f : 1.55f;
						height = big ? 3.8f : 2.3f;
						speed = big ? 0.82f : 0.60f;
						warmTint = state.isOf(Blocks.SOUL_FIRE) ? 0.10f : (big ? 0.55f : 0.30f);
					} else if (state.isOf(Blocks.LAVA)) {
						above.set(x, y + 1, z);
						if (!world.getBlockState(above).isAir()) {
							continue;
						}
						intensity = 0.72f;
						width = 2.6f;
						height = 3.0f;
						speed = 0.48f;
						warmTint = 0.45f;
					} else if (state.getBlock() instanceof CampfireBlock && state.get(CampfireBlock.LIT)) {
						intensity = 0.54f;
						width = 1.5f;
						height = 2.5f;
						speed = 0.55f;
						warmTint = state.isOf(Blocks.SOUL_CAMPFIRE) ? 0.08f : 0.28f;
					} else if (state.isOf(Blocks.MAGMA_BLOCK)) {
						above.set(x, y + 1, z);
						if (!world.getBlockState(above).isAir()) {
							continue;
						}
						intensity = 0.38f;
						width = 1.55f;
						height = 1.8f;
						speed = 0.38f;
						warmTint = 0.22f;
					} else {
						continue;
					}

					float seed = (((x * 73856093) ^ (y * 19349663) ^ (z * 83492791)) & 255) / 255.0f;
					double ddx = (x + 0.5) - (origin.getX() + 0.5);
					double ddy = (y + 0.35) - (origin.getY() + 0.5);
					double ddz = (z + 0.5) - (origin.getZ() + 0.5);
					long cellKey = (((long) cx) << 32) ^ (cz & 0xFFFFFFFFL);
					return new HazePlume(
							cellKey,
							x + 0.5,
							y + 0.35,
							z + 0.5,
							width,
							height,
							intensity,
							speed,
							warmTint,
							seed,
							ddx * ddx + ddy * ddy + ddz * ddz
					);
				}
			}
		}
		return null;
	}

	private static int countNearbyHeat(ClientWorld world, int x, int y, int z) {
		int found = 0;
		BlockPos.Mutable check = new BlockPos.Mutable();
		for (int ox = -2; ox <= 2; ox += 2) {
			for (int oz = -2; oz <= 2; oz += 2) {
				if (ox == 0 && oz == 0) {
					continue;
				}
				check.set(x + ox, y, z + oz);
				BlockState s = world.getBlockState(check);
				if (s.getBlock() instanceof AbstractFireBlock || s.isOf(Blocks.LAVA)) {
					found++;
				}
			}
		}
		return found;
	}

	private static void render(WorldRenderContext context) {
		if (heatHazeShader == null || ACTIVE_PLUMES.isEmpty()) {
			return;
		}
		Camera camera = context.camera();
		if (camera.getSubmersionType() != CameraSubmersionType.NONE) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		Framebuffer mainFb = client.getFramebuffer();
		if (mainFb == null || mainFb.textureWidth <= 0 || mainFb.textureHeight <= 0) {
			return;
		}

		copyMainColorBuffer(mainFb);
		if (sceneCopyTex == 0) {
			return;
		}

		Vec3d cam = camera.getPos();
		float tickDelta = context.tickDelta();
		List<HazePlume> sorted = new ArrayList<>(ACTIVE_PLUMES.values());
		for (HazePlume plume : sorted) {
			double dx = cam.x - plume.x;
			double dy = cam.y - (plume.y + plume.height * 0.5);
			double dz = cam.z - plume.z;
			plume.renderDistSq = dx * dx + dy * dy + dz * dz;
		}
		sorted.sort((a, b) -> Double.compare(b.renderDistSq, a.renderDistSq));

		Vector3f camHoriz = camera.getHorizontalPlane();
		float rightDirX = -camHoriz.z;
		float rightDirZ = camHoriz.x;
		float rightLen = MathHelper.sqrt(rightDirX * rightDirX + rightDirZ * rightDirZ);
		if (rightLen < 1.0E-4f) {
			rightDirX = 1.0f;
			rightDirZ = 0.0f;
		} else {
			rightDirX /= rightLen;
			rightDirZ /= rightLen;
		}

		MatrixStack matrices = context.matrixStack();
		Matrix4f matrix = matrices.peek().getPositionMatrix();

		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.setShader(() -> heatHazeShader);
		RenderSystem.setShaderTexture(0, sceneCopyTex);

		BufferBuilder buffer = Tessellator.getInstance().getBuffer();
		buffer.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR_TEXTURE);

		for (HazePlume plume : sorted) {
			if (plume.renderDistSq < 1.21 || plume.renderDistSq > 900.0) {
				continue;
			}
			float smoothFade = MathHelper.lerp(tickDelta, plume.prevFade, plume.fade);
			float intensity = MathHelper.clamp(plume.intensity * smoothFade, 0.0f, 1.0f);
			if (intensity <= 0.01f) {
				continue;
			}

			float halfW = plume.width * 0.5f;
			float rx = rightDirX * halfW;
			float rz = rightDirZ * halfW;

			float relX = (float) (plume.x - cam.x);
			float relY = (float) (plume.y - cam.y);
			float relZ = (float) (plume.z - cam.z);

			float x0 = relX - rx;
			float z0 = relZ - rz;
			float x1 = relX + rx;
			float z1 = relZ + rz;
			float y0 = relY;
			float y1 = relY + plume.height;

			buffer.vertex(matrix, x0, y0, z0).color(intensity, plume.seed, plume.speed, plume.warmTint).texture(0.0f, 0.0f).next();
			buffer.vertex(matrix, x1, y0, z1).color(intensity, plume.seed, plume.speed, plume.warmTint).texture(1.0f, 0.0f).next();
			buffer.vertex(matrix, x1, y1, z1).color(intensity, plume.seed, plume.speed, plume.warmTint).texture(1.0f, 1.0f).next();
			buffer.vertex(matrix, x0, y1, z0).color(intensity, plume.seed, plume.speed, plume.warmTint).texture(0.0f, 1.0f).next();
		}

		BufferRenderer.drawWithGlobalProgram(buffer.end());

		RenderSystem.enableCull();
		RenderSystem.depthMask(true);
		RenderSystem.disableBlend();
	}

	private static void copyMainColorBuffer(Framebuffer mainFb) {
		int w = mainFb.textureWidth;
		int h = mainFb.textureHeight;

		GlStateManager._activeTexture(GL13.GL_TEXTURE0);
		if (sceneCopyTex == 0) {
			sceneCopyTex = GlStateManager._genTexture();
		}
		GlStateManager._bindTexture(sceneCopyTex);

		if (copyWidth != w || copyHeight != h) {
			copyWidth = w;
			copyHeight = h;
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
			GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
		}

		int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainFb.fbo);
		GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
	}

	private static final class HazePlume {
		final long cellKey;
		final double x;
		final double y;
		final double z;
		float width;
		float height;
		float intensity;
		final float speed;
		final float warmTint;
		final float seed;
		final double distSq;
		double renderDistSq;
		float prevFade;
		float fade;
		boolean present = true;

		HazePlume(
				long cellKey,
				double x,
				double y,
				double z,
				float width,
				float height,
				float intensity,
				float speed,
				float warmTint,
				float seed,
				double distSq
		) {
			this.cellKey = cellKey;
			this.x = x;
			this.y = y;
			this.z = z;
			this.width = width;
			this.height = height;
			this.intensity = intensity;
			this.speed = speed;
			this.warmTint = warmTint;
			this.seed = seed;
			this.distSq = distSq;
		}
	}
}
