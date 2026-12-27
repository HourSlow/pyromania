package net.hour.pyromania.registry;

import net.fabricmc.fabric.api.loot.v2.LootTableEvents;
import net.hour.pyromania.Pyromania;
import net.minecraft.item.Items;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTables;
import net.minecraft.loot.condition.RandomChanceLootCondition;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.loot.function.EnchantRandomlyLootFunction;
import net.minecraft.loot.function.SetCountLootFunction;
import net.minecraft.loot.provider.number.ConstantLootNumberProvider;
import net.minecraft.loot.provider.number.UniformLootNumberProvider;
import net.minecraft.util.Identifier;

public final class ModLootTables {
	private ModLootTables() {
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania loot table modifiers");
		LootTableEvents.MODIFY.register((resourceManager, lootManager, id, tableBuilder, source) -> {
			if (!source.isBuiltin()) {
				return;
			}
			if (LootTables.NETHER_BRIDGE_CHEST.equals(id)) {
				addFlamethrowerBookPool(tableBuilder, 0.30f);
				addFlaskPool(tableBuilder, 0.40f, 2, 5);
			} else if (LootTables.BASTION_TREASURE_CHEST.equals(id)) {
				addFlamethrowerBookPool(tableBuilder, 0.55f);
				addFlaskPool(tableBuilder, 0.50f, 3, 6);
			} else if (isStandardBastionChest(id)) {
				addFlamethrowerBookPool(tableBuilder, 0.22f);
				addFlaskPool(tableBuilder, 0.30f, 2, 4);
			} else if (LootTables.RUINED_PORTAL_CHEST.equals(id)) {
				addFlamethrowerBookPool(tableBuilder, 0.15f);
				addFlaskPool(tableBuilder, 0.25f, 1, 3);
			}
		});
	}

	private static boolean isStandardBastionChest(Identifier id) {
		return LootTables.BASTION_OTHER_CHEST.equals(id)
				|| LootTables.BASTION_BRIDGE_CHEST.equals(id)
				|| LootTables.BASTION_HOGLIN_STABLE_CHEST.equals(id);
	}

	private static void addFlamethrowerBookPool(net.minecraft.loot.LootTable.Builder tableBuilder, float chance) {
		LootPool.Builder pool = LootPool.builder()
				.rolls(ConstantLootNumberProvider.create(1))
				.conditionally(RandomChanceLootCondition.builder(chance))
				.with(ItemEntry.builder(Items.BOOK)
						.apply(new EnchantRandomlyLootFunction.Builder()
								.add(ModEnchantments.DEGREASER)
								.add(ModEnchantments.BACKBURNER)
								.add(ModEnchantments.DRAGONS_FURY)
								.add(ModEnchantments.PHLOGISTINATOR)
								.add(ModEnchantments.BACKDRAFT)));
		tableBuilder.pool(pool);
	}

	private static void addFlaskPool(net.minecraft.loot.LootTable.Builder tableBuilder, float chance, int min, int max) {
		LootPool.Builder pool = LootPool.builder()
				.rolls(ConstantLootNumberProvider.create(1))
				.conditionally(RandomChanceLootCondition.builder(chance))
				.with(ItemEntry.builder(ModItems.ACCELERANT_FLASK)
						.apply(SetCountLootFunction.builder(UniformLootNumberProvider.create(min, max))));
		tableBuilder.pool(pool);
	}
}
