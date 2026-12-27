package net.hour.pyromania.registry;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.hour.pyromania.Pyromania;
import net.hour.pyromania.entity.AccelerantFlaskEntity;
import net.hour.pyromania.entity.OilArrowEntity;
import net.hour.pyromania.item.AccelerantFlaskItem;
import net.hour.pyromania.item.FlamethrowerItem;
import net.hour.pyromania.item.OilArrowItem;
import net.minecraft.block.DispenserBlock;
import net.minecraft.block.dispenser.ProjectileDispenserBehavior;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.math.Position;
import net.minecraft.world.World;

public final class ModItems {

	public static final Item FLAMETHROWER = register("flamethrower",
			new FlamethrowerItem(new FabricItemSettings().maxDamage(FlamethrowerItem.MAX_FUEL)));
	public static final Item ACCELERANT_FLASK = register("accelerant_flask",
			new AccelerantFlaskItem(new FabricItemSettings().maxCount(16)));
	public static final Item OIL_ARROW = register("oil_arrow",
			new OilArrowItem(new FabricItemSettings()));
	public static final Item FUEL_DRUM = register("fuel_drum",
			new BlockItem(ModBlocks.FUEL_DRUM, new FabricItemSettings()));

	private ModItems() {
	}

	private static Item register(String name, Item item) {
		return Registry.register(Registries.ITEM, Pyromania.id(name), item);
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania items");
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
			entries.add(FLAMETHROWER);
			entries.add(ACCELERANT_FLASK);
			entries.add(OIL_ARROW);
			entries.add(FUEL_DRUM);
		});
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.REDSTONE).register(entries -> entries.add(FUEL_DRUM));
		DispenserBlock.registerBehavior(ACCELERANT_FLASK, new ProjectileDispenserBehavior() {
			@Override
			protected ProjectileEntity createProjectile(World world, Position position, ItemStack stack) {
				AccelerantFlaskEntity flask = new AccelerantFlaskEntity(world, position.getX(), position.getY(), position.getZ());
				flask.setItem(stack);
				return flask;
			}

			@Override
			protected float getVariation() {
				return super.getVariation() * 0.5f;
			}

			@Override
			protected float getForce() {
				return super.getForce() * 1.15f;
			}
		});
		DispenserBlock.registerBehavior(OIL_ARROW, new ProjectileDispenserBehavior() {
			@Override
			protected ProjectileEntity createProjectile(World world, Position position, ItemStack stack) {
				OilArrowEntity arrow = new OilArrowEntity(world, position.getX(), position.getY(), position.getZ());
				arrow.pickupType = PersistentProjectileEntity.PickupPermission.ALLOWED;
				return arrow;
			}
		});
	}
}
