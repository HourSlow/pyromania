package net.hour.pyromania.recipe;

import net.hour.pyromania.item.FlamethrowerItem;
import net.hour.pyromania.registry.ModRecipes;
import net.minecraft.inventory.RecipeInputInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.SpecialCraftingRecipe;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

public class FlamethrowerRefuelRecipe extends SpecialCraftingRecipe {
	public FlamethrowerRefuelRecipe(Identifier id, CraftingRecipeCategory category) {
		super(id, category);
	}

	@Override
	public boolean matches(RecipeInputInventory inventory, World world) {
		ItemStack flamethrower = ItemStack.EMPTY;
		int fuelAdded = 0;

		for (int i = 0; i < inventory.size(); i++) {
			ItemStack stack = inventory.getStack(i);
			if (stack.isEmpty()) {
				continue;
			}

			if (stack.getItem() instanceof FlamethrowerItem) {
				if (!flamethrower.isEmpty()) {
					return false;
				}
				flamethrower = stack;
			} else {
				int value = FlamethrowerItem.getRefuelValue(stack);
				if (value <= 0) {
					return false;
				}
				fuelAdded += value;
			}
		}

		return !flamethrower.isEmpty()
				&& fuelAdded > 0
				&& FlamethrowerItem.getFuel(flamethrower) < FlamethrowerItem.MAX_FUEL;
	}

	@Override
	public ItemStack craft(RecipeInputInventory inventory, DynamicRegistryManager registryManager) {
		ItemStack flamethrower = ItemStack.EMPTY;
		int fuelAdded = 0;

		for (int i = 0; i < inventory.size(); i++) {
			ItemStack stack = inventory.getStack(i);
			if (stack.isEmpty()) {
				continue;
			}
			if (stack.getItem() instanceof FlamethrowerItem) {
				flamethrower = stack;
			} else {
				fuelAdded += FlamethrowerItem.getRefuelValue(stack);
			}
		}

		if (flamethrower.isEmpty() || fuelAdded <= 0) {
			return ItemStack.EMPTY;
		}

		ItemStack result = flamethrower.copy();
		result.setCount(1);
		FlamethrowerItem.addFuel(result, fuelAdded);
		return result;
	}

	@Override
	public boolean fits(int width, int height) {
		return width * height >= 2;
	}

	@Override
	public RecipeSerializer<?> getSerializer() {
		return ModRecipes.FLAMETHROWER_REFUEL;
	}
}
