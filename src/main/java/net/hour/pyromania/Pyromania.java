package net.hour.pyromania;

import net.fabricmc.api.ModInitializer;
import net.hour.pyromania.block.FuelDrumBlock;
import net.hour.pyromania.combat.BurnEscalationManager;
import net.hour.pyromania.combat.ConvectionHeatManager;
import net.hour.pyromania.combat.FlameStreamManager;
import net.hour.pyromania.combat.OilManager;
import net.hour.pyromania.combat.WildfireManager;
import net.hour.pyromania.network.FlamethrowerNetworking;
import net.hour.pyromania.network.WildfireSmokeNetworking;
import net.hour.pyromania.registry.ModBlocks;
import net.hour.pyromania.registry.ModCriteria;
import net.hour.pyromania.registry.ModEffects;
import net.hour.pyromania.registry.ModEnchantments;
import net.hour.pyromania.registry.ModEntities;
import net.hour.pyromania.registry.ModGameRules;
import net.hour.pyromania.registry.ModItems;
import net.hour.pyromania.registry.ModLootTables;
import net.hour.pyromania.registry.ModParticles;
import net.hour.pyromania.registry.ModRecipes;
import net.hour.pyromania.registry.ModSounds;
import net.hour.pyromania.world.ModWorldGen;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Pyromania implements ModInitializer {
	public static final String MOD_ID = "pyromania";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);


	@Override
	public void onInitialize() {
		ModGameRules.register();
		ModCriteria.register();

		ModBlocks.register();
		ModEffects.register();
		ModItems.register();

		ModEnchantments.register();
		ModEntities.register();

		ModParticles.register();
		ModSounds.register();
		ModWorldGen.register();

		ModRecipes.register();
		ModLootTables.register();

		FlamethrowerNetworking.registerServerReceivers();
		WildfireSmokeNetworking.registerServerLifecycle();
		FlameStreamManager.register();

		OilManager.register();
		BurnEscalationManager.register();
		ConvectionHeatManager.register();
		WildfireManager.register();

		FuelDrumBlock.registerLifecycle();
	}

	public static Identifier id(String path) {
		return new Identifier(MOD_ID, path);
	}
}
