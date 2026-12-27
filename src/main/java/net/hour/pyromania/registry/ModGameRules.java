package net.hour.pyromania.registry;

import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.hour.pyromania.Pyromania;
import net.minecraft.world.GameRules;

public final class ModGameRules {
	public static final GameRules.Key<GameRules.BooleanRule> OIL_DECAY = GameRuleRegistry.register(
			"oilDecay",
			GameRules.Category.MISC,
			GameRuleFactory.createBooleanRule(true)
	);

	private ModGameRules() {
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania game rules");
	}
}
