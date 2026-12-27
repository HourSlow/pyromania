package net.hour.pyromania.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DefaultParticleType;
import net.minecraft.util.math.MathHelper;

@Environment(EnvType.CLIENT)
public class WildfireSmokeParticle extends SpriteBillboardParticle {
	private final SpriteProvider sprites;
	private final float startScale;
	private final float endScale;
	private final float rotSpeed;

	protected WildfireSmokeParticle(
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
		this.collidesWithWorld = false;
		this.maxAge = 200 + this.random.nextInt(100);
		this.startScale = 1.15f + this.random.nextFloat() * 0.45f;
		this.endScale = 3.4f + this.random.nextFloat() * 1.3f;
		this.scale = this.startScale;
		this.angle = this.random.nextFloat() * MathHelper.TAU;
		this.prevAngle = this.angle;
		this.rotSpeed = (this.random.nextFloat() - 0.5f) * 0.025f;
		float shade = 0.16f + this.random.nextFloat() * 0.08f;
		this.red = shade + 0.03f;
		this.green = shade + 0.01f;
		this.blue = shade;
		this.alpha = 0.0f;
		this.setSprite(sprites.getSprite(this.random.nextInt(4), 3));
	}

	@Override
	public void tick() {
		this.prevPosX = this.x;
		this.prevPosY = this.y;
		this.prevPosZ = this.z;
		this.prevAngle = this.angle;

		if (this.age++ >= this.maxAge) {
			this.markDead();
			return;
		}

		float progress = this.age / (float) this.maxAge;
		this.scale = MathHelper.lerp(progress, this.startScale, this.endScale);
		this.angle += this.rotSpeed;

		float lighten = progress * 0.18f;
		this.red = Math.min(0.45f, this.red + lighten * 0.006f);
		this.green = Math.min(0.43f, this.green + lighten * 0.006f);
		this.blue = Math.min(0.42f, this.blue + lighten * 0.006f);

		if (progress < 0.08f) {
			this.alpha = (progress / 0.08f) * 0.76f;
		} else if (progress > 0.65f) {
			this.alpha = ((1.0f - progress) / 0.35f) * 0.76f;
		} else {
			this.alpha = 0.76f;
		}

		this.velocityX += 0.0007;
		this.velocityZ += 0.00035;
		this.velocityX *= 0.992;
		this.velocityZ *= 0.992;
		this.velocityY = Math.max(0.085, this.velocityY * 0.997);
		this.move(this.velocityX, this.velocityY, this.velocityZ);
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
			return new WildfireSmokeParticle(world, x, y, z, velocityX, velocityY, velocityZ, this.sprites);
		}
	}
}
