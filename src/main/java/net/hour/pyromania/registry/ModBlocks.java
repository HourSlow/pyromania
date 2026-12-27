package net.hour.pyromania.registry;

import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.hour.pyromania.Pyromania;
import net.hour.pyromania.block.FuelDrumBlock;
import net.hour.pyromania.block.OilLayerBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;

public final class ModBlocks {
	public static final Block OIL_LAYER = Registry.register(
			Registries.BLOCK,
			Pyromania.id("oil_layer"),
			new OilLayerBlock(FabricBlockSettings.create()
					.mapColor(MapColor.BLACK)
					.noCollision()
					.replaceable()
					.strength(0.05f)
					.sounds(BlockSoundGroup.SLIME)
					.pistonBehavior(PistonBehavior.DESTROY)
					.dropsNothing()
					.nonOpaque())
	);

	public static final Block FUEL_DRUM = Registry.register(
			Registries.BLOCK,
			Pyromania.id("fuel_drum"),
			new FuelDrumBlock(FabricBlockSettings.create()
					.mapColor(MapColor.BRIGHT_RED)
					.strength(1.0f, 1.5f)
					.sounds(BlockSoundGroup.METAL))
	);

	private ModBlocks() {
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania blocks");
	}
}
