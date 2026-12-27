package net.hour.pyromania.registry;

import net.hour.pyromania.Pyromania;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public final class ModSounds {
	public static final SoundEvent FLAMETHROWER_LOOP = register("flamethrower_loop");
	public static final SoundEvent FLAMETHROWER_AIRBLAST_SUCCESSFUL = register("flamethrower_airblast_successful");
	public static final SoundEvent FLAMETHROWER_AIRBLAST_UNSUCCESSFUL = register("flamethrower_airblast_unsuccessful");
	public static final SoundEvent FLASK_GLASS_EXPLODE = register("flask_glass_explode");
	public static final SoundEvent NOVA_EXPLOSION = register("nova_explosion");

	private ModSounds() {
	}

	private static SoundEvent register(String name) {
		Identifier id = Pyromania.id(name);
		return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania sounds");
	}
}
