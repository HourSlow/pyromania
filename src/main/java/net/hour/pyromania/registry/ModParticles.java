package net.hour.pyromania.registry;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.hour.pyromania.Pyromania;
import net.minecraft.particle.DefaultParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModParticles {
	public static final DefaultParticleType OIL_DROPLET = Registry.register(
			Registries.PARTICLE_TYPE,
			Pyromania.id("oil_droplet"),
			FabricParticleTypes.simple()
	);

	public static final DefaultParticleType WILDFIRE_SMOKE = Registry.register(
			Registries.PARTICLE_TYPE,
			Pyromania.id("wildfire_smoke"),
			FabricParticleTypes.simple(true)
	);

	private ModParticles() {
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania particles");
	}
}
