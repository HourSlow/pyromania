package net.hour.pyromania.registry;

import net.hour.pyromania.Pyromania;
import net.hour.pyromania.recipe.FlamethrowerRefuelRecipe;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.SpecialRecipeSerializer;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModRecipes {
	public static final RecipeSerializer<FlamethrowerRefuelRecipe> FLAMETHROWER_REFUEL = Registry.register(
			Registries.RECIPE_SERIALIZER,
			Pyromania.id("flamethrower_refuel"),
			new SpecialRecipeSerializer<>(FlamethrowerRefuelRecipe::new)
	);

	private ModRecipes() {
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania recipes");
	}
}
