package net.hour.pyromania.registry;

import net.hour.pyromania.Pyromania;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

public final class ModDamageTypes {
	public static final RegistryKey<DamageType> FLAMETHROWER = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, Pyromania.id("flamethrower"));
	public static final RegistryKey<DamageType> DRAGONS_FURY = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, Pyromania.id("dragons_fury"));
	public static final RegistryKey<DamageType> PLASMA_NOVA = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, Pyromania.id("plasma_nova"));
	public static final RegistryKey<DamageType> OIL_FLASH = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, Pyromania.id("oil_flash"));

	private ModDamageTypes() {
	}

	public static DamageSource of(ServerWorld world, RegistryKey<DamageType> key, @Nullable Entity attacker) {
		RegistryEntry<DamageType> entry = world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(key);
		return attacker != null ? new DamageSource(entry, attacker) : new DamageSource(entry);
	}

	public static DamageSource of(ServerWorld world, RegistryKey<DamageType> key, @Nullable Entity source, @Nullable Entity attacker) {
		RegistryEntry<DamageType> entry = world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(key);
		return new DamageSource(entry, source, attacker);
	}
}
