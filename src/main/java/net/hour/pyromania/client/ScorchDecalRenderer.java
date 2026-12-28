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
import net.hour.pyromania.network.ScorchDecalNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Environment(EnvType.CLIENT)
public final class ScorchDecalRenderer {
	private static final int MAX_DECALS_PER_EVENT = 56;
	private static final int MAX_OIL_DECALS = 256;
	private static final int MAX_BLAST_EVENTS = 32;
	private static final int MAX_FIRE_EVENTS = 24;
	private static final Map<DecalKey, ScorchDecal> ACTIVE_OIL_DECALS = new LinkedHashMap<>();
	private static final List<BlastEvent> ACTIVE_BLAST_EVENTS = new ArrayList<>();
	private static final List<BlastEvent> ACTIVE_FIRE_EVENTS = new ArrayList<>();

	@Nullable
	private static ShaderProgram scorchShader;

	private ScorchDecalRenderer() {
	}

	public static void register() {
		CoreShaderRegistrationCallback.EVENT.register(context ->
				context.register(Pyromania.id("scorch_decal"), VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, program -> scorchShader = program)
		);

		ClientPlayNetworking.registerGlobalReceiver(ScorchDecalNetworking.SCORCH_DECAL_ID, (client, handler, buf, responseSender) -> {
			BlockPos center = buf.readBlockPos();
			float innerRadius = buf.readFloat();
			float outerRadius = buf.readFloat();
			int durationTicks = buf.readShort();

			client.execute(() -> {
				if (client.world != null) {
					collectBlastFaces(client.world, center, innerRadius, outerRadius, Math.max(40, durationTicks));
				}
			});
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ACTIVE_OIL_DECALS.clear();
			ACTIVE_BLAST_EVENTS.clear();
			ACTIVE_FIRE_EVENTS.clear();
		});
		WorldRenderEvents.AFTER_TRANSLUCENT.register(ScorchDecalRenderer::render);
	}

	public static void addOilBurnScorch(ClientWorld world, BlockPos oilPos, byte faceMask, int burnDurationTicks) {
		long startTime = world.getTime() + Math.max(2, burnDurationTicks / 2);
		int durationTicks = 140;
		RegistryKey<World> worldKey = world.getRegistryKey();
		Vec3d centerVec = Vec3d.ofCenter(oilPos);

		tryAddOilFace(world, worldKey, oilPos.down(), Direction.UP, (faceMask & 1) != 0, centerVec, startTime, durationTicks);
		tryAddOilFace(world, worldKey, oilPos.up(), Direction.DOWN, (faceMask & 2) != 0, centerVec, startTime, durationTicks);
		tryAddOilFace(world, worldKey, oilPos.north(), Direction.SOUTH, (faceMask & 4) != 0, centerVec, startTime, durationTicks);
		tryAddOilFace(world, worldKey, oilPos.south(), Direction.NORTH, (faceMask & 8) != 0, centerVec, startTime, durationTicks);
		tryAddOilFace(world, worldKey, oilPos.west(), Direction.EAST, (faceMask & 16) != 0, centerVec, startTime, durationTicks);
		tryAddOilFace(world, worldKey, oilPos.east(), Direction.WEST, (faceMask & 32) != 0, centerVec, startTime, durationTicks);

		trimMap(ACTIVE_OIL_DECALS, MAX_OIL_DECALS);
	}

	private static void tryAddOilFace(
			ClientWorld world,
			RegistryKey<World> worldKey,
			BlockPos solidPos,
			Direction face,
			boolean enabled,
			Vec3d centerVec,
			long startTime,
			int durationTicks
	) {
		if (!enabled) {
			return;
		}
		BlockPos immutable = solidPos.toImmutable();
		BlockState solidState = world.getBlockState(immutable);
		if (!Block.isFaceFullSquare(solidState.getCollisionShape(world, immutable), face)) {
			return;
		}
		DecalKey key = new DecalKey(worldKey, immutable, face);
		ACTIVE_OIL_DECALS.remove(key);
		ACTIVE_OIL_DECALS.put(key, new ScorchDecal(
				worldKey,
				immutable,
				face,
				centerVec,
				0.0f,
				0.0f,
				startTime,
				durationTicks
		));
	}

	private static void collectBlastFaces(
			ClientWorld world,
			BlockPos center,
			float innerRadius,
			float outerRadius,
			int durationTicks
	) {
		Vec3d centerVec = Vec3d.ofCenter(center);
		RegistryKey<World> worldKey = world.getRegistryKey();
		long now = world.getTime();

		boolean isSmallFireScorch = innerRadius <= 0.05f && outerRadius < 1.8f;

		if (isSmallFireScorch) {
			for (BlastEvent existing : ACTIVE_BLAST_EVENTS) {
				if (!existing.worldKey.equals(worldKey)) {
					continue;
				}
				if (existing.innerRadius > 0.05f) {
					continue;
				}
				if ((now - existing.startTime) < existing.durationTicks * 0.75) {
					double pad = existing.outerRadius + 0.5;
					if (existing.blastCenter.squaredDistanceTo(centerVec) <= pad * pad) {
						return;
					}
				}
			}
			for (BlastEvent existing : ACTIVE_FIRE_EVENTS) {
				if (!existing.worldKey.equals(worldKey)) {
					continue;
				}
				if ((now - existing.startTime) < existing.durationTicks * 0.6
						&& existing.blastCenter.squaredDistanceTo(centerVec) <= 1.25) {
					return;
				}
			}
		}

		int r = Math.min(5, (int) Math.ceil(outerRadius + 0.5f));
		boolean isRing = innerRadius > 0.05f;
		float midRing = (innerRadius + outerRadius) * 0.5f;
		double minSearch = Math.max(0.0, innerRadius - 0.85);
		double maxSearch = outerRadius + 0.85;
		double minDistSq = minSearch * minSearch;
		double maxDistSq = maxSearch * maxSearch;
		List<CandidateFace> candidates = new ArrayList<>();

		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -2; dy <= 2; dy++) {
				for (int dz = -r; dz <= r; dz++) {
					BlockPos solidPos = center.add(dx, dy, dz);
					BlockState solidState = world.getBlockState(solidPos);
					if (solidState.isAir() || !solidState.getFluidState().isEmpty()) {
						continue;
					}
					for (Direction face : Direction.values()) {
						if (!Block.isFaceFullSquare(solidState.getCollisionShape(world, solidPos), face)) {
							continue;
						}
						BlockPos airPos = solidPos.offset(face);
						BlockState airState = world.getBlockState(airPos);
						if (!airState.getFluidState().isEmpty() || airState.isOpaqueFullCube(world, airPos)) {
							continue;
						}
						Vec3d faceCenter = Vec3d.ofCenter(solidPos).add(
								face.getOffsetX() * 0.5,
								face.getOffsetY() * 0.5,
								face.getOffsetZ() * 0.5
						);
						double distSq;
						if (isRing) {
							double hdx = faceCenter.x - centerVec.x;
							double hdz = faceCenter.z - centerVec.z;
							distSq = hdx * hdx + hdz * hdz;
						} else {
							distSq = faceCenter.squaredDistanceTo(centerVec);
						}
						if (distSq >= minDistSq && distSq <= maxDistSq) {
							double score = isRing ? Math.abs(Math.sqrt(distSq) - midRing) : distSq;
							candidates.add(new CandidateFace(solidPos.toImmutable(), face, score));
						}
					}
				}
			}
		}

		if (candidates.isEmpty()) {
			return;
		}

		candidates.sort(Comparator.comparingDouble(c -> c.sortScore));
		int limit = Math.min(MAX_DECALS_PER_EVENT, candidates.size());
		List<ScorchDecal> faces = new ArrayList<>(limit);

		for (int i = 0; i < limit; i++) {
			CandidateFace c = candidates.get(i);
			faces.add(new ScorchDecal(
					worldKey,
					c.solidPos,
					c.face,
					centerVec,
					innerRadius,
					outerRadius,
					now,
					durationTicks
			));
		}

		BlastEvent event = new BlastEvent(worldKey, centerVec, innerRadius, outerRadius, now, durationTicks, faces);
		if (isSmallFireScorch) {
			ACTIVE_FIRE_EVENTS.add(event);
			while (ACTIVE_FIRE_EVENTS.size() > MAX_FIRE_EVENTS) {
				ACTIVE_FIRE_EVENTS.remove(0);
			}
		} else {
			ACTIVE_BLAST_EVENTS.add(event);
			while (ACTIVE_BLAST_EVENTS.size() > MAX_BLAST_EVENTS) {
				ACTIVE_BLAST_EVENTS.remove(0);
			}
		}
	}

	private static void trimMap(Map<DecalKey, ScorchDecal> map, int maxSize) {
		while (map.size() > maxSize) {
			Iterator<DecalKey> oldest = map.keySet().iterator();
			if (oldest.hasNext()) {
				oldest.next();
				oldest.remove();
			} else {
				break;
			}
		}
	}

	private static boolean pruneOilAndCheckVisible(
			ClientWorld world,
			RegistryKey<World> currentWorld,
			double now
	) {
		boolean anyVisible = false;
		Iterator<Map.Entry<DecalKey, ScorchDecal>> it = ACTIVE_OIL_DECALS.entrySet().iterator();
		while (it.hasNext()) {
			ScorchDecal decal = it.next().getValue();
			if (!decal.worldKey.equals(currentWorld) || (now - decal.startTime) >= decal.durationTicks) {
				it.remove();
				continue;
			}
			BlockState solid = world.getBlockState(decal.solidPos);
			if (!Block.isFaceFullSquare(solid.getCollisionShape(world, decal.solidPos), decal.face)) {
				it.remove();
				continue;
			}
			if (now >= decal.startTime) {
				anyVisible = true;
			}
		}
		return anyVisible;
	}

	private static boolean pruneEventsAndCheckVisible(
			List<BlastEvent> events,
			ClientWorld world,
			RegistryKey<World> currentWorld,
			double now
	) {
		boolean anyVisible = false;
		Iterator<BlastEvent> eventIt = events.iterator();
		while (eventIt.hasNext()) {
			BlastEvent event = eventIt.next();
			if (!event.worldKey.equals(currentWorld) || (now - event.startTime) >= event.durationTicks) {
				eventIt.remove();
				continue;
			}
			Iterator<ScorchDecal> faceIt = event.faces.iterator();
			while (faceIt.hasNext()) {
				ScorchDecal decal = faceIt.next();
				BlockState solid = world.getBlockState(decal.solidPos);
				if (!Block.isFaceFullSquare(solid.getCollisionShape(world, decal.solidPos), decal.face)) {
					faceIt.remove();
				}
			}
			if (event.faces.isEmpty()) {
				eventIt.remove();
				continue;
			}
			if (now >= event.startTime) {
				anyVisible = true;
			}
		}
		return anyVisible;
	}

	private static void render(WorldRenderContext context) {
		if (scorchShader == null || (ACTIVE_OIL_DECALS.isEmpty() && ACTIVE_BLAST_EVENTS.isEmpty() && ACTIVE_FIRE_EVENTS.isEmpty())) {
			return;
		}
		ClientWorld world = context.world();
		if (world == null) {
			return;
		}

		RegistryKey<World> currentWorld = world.getRegistryKey();
		double now = world.getTime() + context.tickDelta();

		boolean hasOil = pruneOilAndCheckVisible(world, currentWorld, now);
		boolean hasFire = pruneEventsAndCheckVisible(ACTIVE_FIRE_EVENTS, world, currentWorld, now);
		boolean hasBlast = pruneEventsAndCheckVisible(ACTIVE_BLAST_EVENTS, world, currentWorld, now);
		if (!hasOil && !hasFire && !hasBlast) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();
		MatrixStack matrices = context.matrixStack();
		Vec3d cam = context.camera().getPos();
		Matrix4f matrix = matrices.peek().getPositionMatrix();

		client.gameRenderer.getLightmapTextureManager().enable();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.setShader(() -> scorchShader);

		BufferBuilder buffer = Tessellator.getInstance().getBuffer();
		buffer.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);

		if (hasOil) {
			for (ScorchDecal decal : ACTIVE_OIL_DECALS.values()) {
				if (now < decal.startTime) {
					continue;
				}
				float age = (float) MathHelper.clamp((now - decal.startTime) / (double) decal.durationTicks, 0.0, 1.0);
				int light = WorldRenderer.getLightmapCoordinates(world, decal.solidPos.offset(decal.face));
				emitDecalQuad(buffer, matrix, cam, decal, age, light, now, 0.008f);
			}
		}

		if (hasFire) {
			for (int i = 0; i < ACTIVE_FIRE_EVENTS.size(); i++) {
				BlastEvent event = ACTIVE_FIRE_EVENTS.get(i);
				if (now < event.startTime) {
					continue;
				}
				float age = (float) MathHelper.clamp((now - event.startTime) / (double) event.durationTicks, 0.0, 1.0);
				float eps = 0.0095f + (i % 6) * 0.0003f;
				for (ScorchDecal decal : event.faces) {
					int light = WorldRenderer.getLightmapCoordinates(world, decal.solidPos.offset(decal.face));
					emitDecalQuad(buffer, matrix, cam, decal, age, light, now, eps);
				}
			}
		}

		if (hasBlast) {
			for (int i = 0; i < ACTIVE_BLAST_EVENTS.size(); i++) {
				BlastEvent event = ACTIVE_BLAST_EVENTS.get(i);
				if (now < event.startTime) {
					continue;
				}
				float age = (float) MathHelper.clamp((now - event.startTime) / (double) event.durationTicks, 0.0, 1.0);
				float eps = 0.011f + (i % 8) * 0.0005f;
				for (ScorchDecal decal : event.faces) {
					int light = WorldRenderer.getLightmapCoordinates(world, decal.solidPos.offset(decal.face));
					emitDecalQuad(buffer, matrix, cam, decal, age, light, now, eps);
				}
			}
		}

		BufferRenderer.drawWithGlobalProgram(buffer.end());

		RenderSystem.enableCull();
		RenderSystem.depthMask(true);
		RenderSystem.disableBlend();
		client.gameRenderer.getLightmapTextureManager().disable();
	}

	private static void emitDecalQuad(
			BufferBuilder buffer,
			Matrix4f matrix,
			Vec3d cam,
			ScorchDecal decal,
			float age,
			int light,
			double now,
			float eps
	) {
		double wx0 = decal.solidPos.getX();
		double wy0 = decal.solidPos.getY();
		double wz0 = decal.solidPos.getZ();
		double wx1 = wx0 + 1.0;
		double wy1 = wy0 + 1.0;
		double wz1 = wz0 + 1.0;

		float x0 = (float) (wx0 - cam.x);
		float y0 = (float) (wy0 - cam.y);
		float z0 = (float) (wz0 - cam.z);
		float x1 = x0 + 1.0f;
		float y1 = y0 + 1.0f;
		float z1 = z0 + 1.0f;

		boolean connected = decal.outerRadius <= 0.01f;
		double cx = connected ? (double) (decal.solidPos.getX() - (decal.solidPos.getX() & 255)) : decal.blastCenter.x;
		double cy = connected ? (double) (decal.solidPos.getY() - (decal.solidPos.getY() & 255)) : decal.blastCenter.y;
		double cz = connected ? (double) (decal.solidPos.getZ() - (decal.solidPos.getZ() & 255)) : decal.blastCenter.z;

		float u0x = (float) (wx0 - cx);
		float u1x = (float) (wx1 - cx);
		float v0y = (float) (wy0 - cy);
		float v1y = (float) (wy1 - cy);
		float u0z = (float) (wz0 - cz);
		float u1z = (float) (wz1 - cz);

		float innerNorm = MathHelper.clamp(decal.innerRadius / 8.0f, 0.0f, 1.0f);
		float outerNorm = MathHelper.clamp(decal.outerRadius / 8.0f, 0.0f, 1.0f);
		float alphaData = connected ? computeNeighborMask(decal, now) / 255.0f : 0.0f;

		switch (decal.face) {
			case UP -> {
				float y = y1 + eps;
				float a = connected ? alphaData : MathHelper.clamp((float) (Math.abs(wy1 + eps - cy) / 8.0), 0.0f, 1.0f);
				putQuad(buffer, matrix,
						x0, y, z0, u0x, u0z,
						x0, y, z1, u0x, u1z,
						x1, y, z1, u1x, u1z,
						x1, y, z0, u1x, u0z,
						age, innerNorm, outerNorm, a, light);
			}
			case DOWN -> {
				float y = y0 - eps;
				float a = connected ? alphaData : MathHelper.clamp((float) (Math.abs(wy0 - eps - cy) / 8.0), 0.0f, 1.0f);
				putQuad(buffer, matrix,
						x0, y, z1, u0x, u1z,
						x0, y, z0, u0x, u0z,
						x1, y, z0, u1x, u0z,
						x1, y, z1, u1x, u1z,
						age, innerNorm, outerNorm, a, light);
			}
			case NORTH -> {
				float z = z0 - eps;
				float a = connected ? alphaData : MathHelper.clamp((float) (Math.abs(wz0 - eps - cz) / 8.0), 0.0f, 1.0f);
				putQuad(buffer, matrix,
						x1, y0, z, u1x, v0y,
						x0, y0, z, u0x, v0y,
						x0, y1, z, u0x, v1y,
						x1, y1, z, u1x, v1y,
						age, innerNorm, outerNorm, a, light);
			}
			case SOUTH -> {
				float z = z1 + eps;
				float a = connected ? alphaData : MathHelper.clamp((float) (Math.abs(wz1 + eps - cz) / 8.0), 0.0f, 1.0f);
				putQuad(buffer, matrix,
						x0, y0, z, u0x, v0y,
						x1, y0, z, u1x, v0y,
						x1, y1, z, u1x, v1y,
						x0, y1, z, u0x, v1y,
						age, innerNorm, outerNorm, a, light);
			}
			case WEST -> {
				float x = x0 - eps;
				float a = connected ? alphaData : MathHelper.clamp((float) (Math.abs(wx0 - eps - cx) / 8.0), 0.0f, 1.0f);
				putQuad(buffer, matrix,
						x, y0, z0, u0z, v0y,
						x, y0, z1, u1z, v0y,
						x, y1, z1, u1z, v1y,
						x, y1, z0, u0z, v1y,
						age, innerNorm, outerNorm, a, light);
			}
			case EAST -> {
				float x = x1 + eps;
				float a = connected ? alphaData : MathHelper.clamp((float) (Math.abs(wx1 + eps - cx) / 8.0), 0.0f, 1.0f);
				putQuad(buffer, matrix,
						x, y0, z1, u1z, v0y,
						x, y0, z0, u0z, v0y,
						x, y1, z0, u0z, v1y,
						x, y1, z1, u1z, v1y,
						age, innerNorm, outerNorm, a, light);
			}
		}
	}

	private static int computeNeighborMask(ScorchDecal decal, double now) {
		BlockPos pos = decal.solidPos;
		Direction face = decal.face;
		Direction axisU;
		Direction axisV;

		switch (face) {
			case UP, DOWN -> {
				axisU = Direction.EAST;
				axisV = Direction.SOUTH;
			}
			case NORTH, SOUTH -> {
				axisU = Direction.EAST;
				axisV = Direction.UP;
			}
			default -> {
				axisU = Direction.SOUTH;
				axisV = Direction.UP;
			}
		}

		int mask = 0;
		if (hasVisibleOilDecal(decal.worldKey, pos.offset(axisU.getOpposite()), face, now)) mask |= 1;
		if (hasVisibleOilDecal(decal.worldKey, pos.offset(axisU), face, now)) mask |= 2;
		if (hasVisibleOilDecal(decal.worldKey, pos.offset(axisV.getOpposite()), face, now)) mask |= 4;
		if (hasVisibleOilDecal(decal.worldKey, pos.offset(axisV), face, now)) mask |= 8;
		if (hasVisibleOilDecal(decal.worldKey, pos.offset(axisU.getOpposite()).offset(axisV.getOpposite()), face, now)) mask |= 16;
		if (hasVisibleOilDecal(decal.worldKey, pos.offset(axisU).offset(axisV.getOpposite()), face, now)) mask |= 32;
		if (hasVisibleOilDecal(decal.worldKey, pos.offset(axisU.getOpposite()).offset(axisV), face, now)) mask |= 64;
		if (hasVisibleOilDecal(decal.worldKey, pos.offset(axisU).offset(axisV), face, now)) mask |= 128;
		return mask;
	}

	private static boolean hasVisibleOilDecal(RegistryKey<World> worldKey, BlockPos pos, Direction face, double now) {
		ScorchDecal neighbor = ACTIVE_OIL_DECALS.get(new DecalKey(worldKey, pos, face));
		return neighbor != null && now >= neighbor.startTime;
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

	private record DecalKey(RegistryKey<World> worldKey, BlockPos pos, Direction face) {
	}

	private record CandidateFace(BlockPos solidPos, Direction face, double sortScore) {
	}

	private static final class BlastEvent {
		final RegistryKey<World> worldKey;
		final Vec3d blastCenter;
		final float innerRadius;
		final float outerRadius;
		final long startTime;
		final int durationTicks;
		final List<ScorchDecal> faces;

		BlastEvent(
				RegistryKey<World> worldKey,
				Vec3d blastCenter,
				float innerRadius,
				float outerRadius,
				long startTime,
				int durationTicks,
				List<ScorchDecal> faces
		) {
			this.worldKey = worldKey;
			this.blastCenter = blastCenter;
			this.innerRadius = innerRadius;
			this.outerRadius = outerRadius;
			this.startTime = startTime;
			this.durationTicks = durationTicks;
			this.faces = faces;
		}
	}

	private static final class ScorchDecal {
		final RegistryKey<World> worldKey;
		final BlockPos solidPos;
		final Direction face;
		final Vec3d blastCenter;
		final float innerRadius;
		final float outerRadius;
		final long startTime;
		final int durationTicks;

		ScorchDecal(
				RegistryKey<World> worldKey,
				BlockPos solidPos,
				Direction face,
				Vec3d blastCenter,
				float innerRadius,
				float outerRadius,
				long startTime,
				int durationTicks
		) {
			this.worldKey = worldKey;
			this.solidPos = solidPos;
			this.face = face;
			this.blastCenter = blastCenter;
			this.innerRadius = innerRadius;
			this.outerRadius = outerRadius;
			this.startTime = startTime;
			this.durationTicks = durationTicks;
		}
	}
}
