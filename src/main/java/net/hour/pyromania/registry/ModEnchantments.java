package net.hour.pyromania.registry;

import net.hour.pyromania.Pyromania;
import net.hour.pyromania.enchantment.BackdraftEnchantment;
import net.hour.pyromania.enchantment.FlamethrowerEnchantment;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModEnchantments {
	public static final Enchantment DEGREASER = register("degreaser",
			new FlamethrowerEnchantment(Enchantment.Rarity.UNCOMMON));
	public static final Enchantment BACKBURNER = register("backburner",
			new FlamethrowerEnchantment(Enchantment.Rarity.UNCOMMON));
	public static final Enchantment DRAGONS_FURY = register("dragons_fury",
			new FlamethrowerEnchantment(Enchantment.Rarity.RARE));
	public static final Enchantment PHLOGISTINATOR = register("phlogistinator",
			new FlamethrowerEnchantment(Enchantment.Rarity.RARE));
	public static final Enchantment BACKDRAFT = register("backdraft",
			new BackdraftEnchantment());

	private ModEnchantments() {
	}

	private static Enchantment register(String name, Enchantment enchantment) {
		return Registry.register(Registries.ENCHANTMENT, Pyromania.id(name), enchantment);
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania enchantments");
	}
}
