package net.hour.pyromania.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.hour.pyromania.block.OilLayerBlock;
import net.hour.pyromania.registry.ModBlocks;
import net.minecraft.block.BlockState;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DefaultParticleType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

@Environment(EnvType.CLIENT)
public class OilDropletParticle extends SpriteBillboardParticle {
	private static final int SPLAY_LIFETIME = 16;

	private final SpriteProvider sprites;
	private final float splayYaw;
	private boolean landed;
	private int landedAge;

	protected OilDropletParticle(
			ClientWorld world,
			double x,
			double y,
			double z,
			double velocityX,
			double velocityY,
			double velocityZ,
			SpriteProvider sprites
	) {
		super(world, x, y, z, velocityX, velocityY, velocityZ);
		this.sprites = sprites;
		this.velocityX = velocityX;
		this.velocityY = velocityY;
		this.velocityZ = velocityZ;
		this.splayYaw = this.random.nextFloat() * MathHelper.TAU;
		this.scale = 0.11f + this.random.nextFloat() * 0.05f;
		this.maxAge = 55 + this.random.nextInt(20);
		this.collidesWithWorld = true;
		this.alpha = 0.96f;
		this.setSprite(sprites.getSprite(0, 4));
	}

	@Override
	public void tick() {
		this.prevPosX = this.x;
		this.prevPosY = this.y;
		this.prevPosZ = this.z;

		if (this.age++ >= this.maxAge) {
			this.markDead();
			return;
		}

		if (this.landed) {
			this.landedAge++;
			if (this.landedAge >= SPLAY_LIFETIME) {
				this.markDead();
				return;
			}
			if (this.landedAge <= 2) {
				this.setSprite(this.sprites.getSprite(2, 4));
				this.scale = Math.min(0.28f, this.scale + 0.03f);
			} else if (this.landedAge <= 9) {
				this.setSprite(this.sprites.getSprite(3, 4));
			} else {
				this.setSprite(this.sprites.getSprite(4, 4));
				float fade = 1.0f - ((this.landedAge - 9) / (float) (SPLAY_LIFETIME - 9));
				this.alpha = MathHelper.clamp(fade * 0.92f, 0.0f, 1.0f);
			}
			return;
		}

		this.velocityY -= 0.042;
		this.velocityX *= 0.98;
		this.velocityZ *= 0.98;
		this.move(this.velocityX, this.velocityY, this.velocityZ);

		if (this.onGround) {
			this.landed = true;
			this.landedAge = 0;
			this.velocityX = 0.0;
			this.velocityY = 0.0;
			this.velocityZ = 0.0;
			this.scale *= 1.55f;
			this.setSprite(this.sprites.getSprite(2, 4));
			return;
		}

		if (this.velocityY < -0.18) {
			this.setSprite(this.sprites.getSprite(1, 4));
		} else {
			this.setSprite(this.sprites.getSprite(0, 4));
		}
	}

	@Override
	public void buildGeometry(VertexConsumer vertexConsumer, Camera camera, float tickDelta) {
		if (!this.landed) {
			super.buildGeometry(vertexConsumer, camera, tickDelta);
			return;
		}

		Vec3d camPos = camera.getPos();
		float cx = (float) (MathHelper.lerp(tickDelta, this.prevPosX, this.x) - camPos.getX());
		float lift = 0.015f;
		BlockState atPos = this.world.getBlockState(BlockPos.ofFloored(this.x, this.y + 0.02, this.z));
		if (atPos.isOf(ModBlocks.OIL_LAYER) && atPos.get(OilLayerBlock.DOWN)) {
			lift = atPos.get(OilLayerBlock.AGE) >= 2 ? 0.075f : 0.138f;
		}
		float cy = (float) (MathHelper.lerp(tickDelta, this.prevPosY, this.y) - camPos.getY()) + lift;
		float cz = (float) (MathHelper.lerp(tickDelta, this.prevPosZ, this.z) - camPos.getZ());

		float size = this.getSize(tickDelta);
		float cos = MathHelper.cos(this.splayYaw) * size;
		float sin = MathHelper.sin(this.splayYaw) * size;

		float x0 = cx - cos + sin;
		float z0 = cz - sin - cos;
		float x1 = cx - cos - sin;
		float z1 = cz - sin + cos;
		float x2 = cx + cos - sin;
		float z2 = cz + sin + cos;
		float x3 = cx + cos + sin;
		float z3 = cz + sin - cos;

		float minU = this.getMinU();
		float maxU = this.getMaxU();
		float minV = this.getMinV();
		float maxV = this.getMaxV();
		int light = this.getBrightness(tickDelta);

		vertexConsumer.vertex(x0, cy, z0).texture(minU, minV).color(this.red, this.green, this.blue, this.alpha).light(light).next();
		vertexConsumer.vertex(x1, cy, z1).texture(minU, maxV).color(this.red, this.green, this.blue, this.alpha).light(light).next();
		vertexConsumer.vertex(x2, cy, z2).texture(maxU, maxV).color(this.red, this.green, this.blue, this.alpha).light(light).next();
		vertexConsumer.vertex(x3, cy, z3).texture(maxU, minV).color(this.red, this.green, this.blue, this.alpha).light(light).next();
	}

	@Override
	public ParticleTextureSheet getType() {
		return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT;
	}

	@Environment(EnvType.CLIENT)
	public static class Factory implements ParticleFactory<DefaultParticleType> {
		private final SpriteProvider sprites;

		public Factory(SpriteProvider sprites) {
			this.sprites = sprites;
		}

		@Override
		public Particle createParticle(
				DefaultParticleType type,
				ClientWorld world,
				double x,
				double y,
				double z,
				double velocityX,
				double velocityY,
				double velocityZ
		) {
			return new OilDropletParticle(world, x, y, z, velocityX, velocityY, velocityZ, this.sprites);
		}
	}
}
