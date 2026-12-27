package net.hour.pyromania.registry;

import net.hour.pyromania.Pyromania;
import net.hour.pyromania.effect.OiledStatusEffect;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModEffects {
	public static final StatusEffect OILED = Registry.register(
			Registries.STATUS_EFFECT,
			Pyromania.id("oiled"),
			new OiledStatusEffect()
	);

	private ModEffects() {
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania status effects");
	}
}
