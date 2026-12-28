package net.hour.pyromania.world;

import net.hour.pyromania.Pyromania;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.biome.Biome;

public final class ModBiomes {
	public static final RegistryKey<Biome> CALDERA = RegistryKey.of(RegistryKeys.BIOME, Pyromania.id("caldera"));

	private ModBiomes() {
	}
}
