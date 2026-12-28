package net.hour.pyromania.world;

import net.hour.pyromania.Pyromania;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;

public final class ModWorldGen {
	public static final Feature<DefaultFeatureConfig> CALDERA_CRATER = register(
			"caldera_crater",
			new CalderaCraterFeature(DefaultFeatureConfig.CODEC)
	);
	public static final Feature<DefaultFeatureConfig> CALDERA_LAVA_POOL = register(
			"caldera_lava_pool",
			new CalderaLavaPoolFeature(DefaultFeatureConfig.CODEC)
	);
	public static final Feature<DefaultFeatureConfig> CALDERA_BASALT_SPIRE = register(
			"caldera_basalt_spire",
			new CalderaBasaltSpireFeature(DefaultFeatureConfig.CODEC)
	);
	public static final Feature<DefaultFeatureConfig> CALDERA_LAVA_PATH = register(
			"caldera_lava_path",
			new CalderaLavaPathFeature(DefaultFeatureConfig.CODEC)
	);

	private ModWorldGen() {
	}

	private static <FC extends DefaultFeatureConfig, F extends Feature<FC>> F register(String name, F feature) {
		return Registry.register(Registries.FEATURE, Pyromania.id(name), feature);
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania worldgen features");
	}
}
