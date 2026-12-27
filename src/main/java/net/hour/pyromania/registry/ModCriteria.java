package net.hour.pyromania.registry;

import net.hour.pyromania.Pyromania;
import net.hour.pyromania.advancement.PyromaniaCriterion;
import net.minecraft.advancement.criterion.Criteria;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

public final class ModCriteria {
	public static final String EVENT_AIRBLAST_REFLECT = "airblast_reflect";
	public static final String EVENT_AIRBLAST_EXTINGUISH = "airblast_extinguish";
	public static final String EVENT_BACKBURNER_CRIT_KILL = "backburner_crit_kill";
	public static final String EVENT_FURY_BURNING_KILL = "fury_burning_kill";
	public static final String EVENT_NOVA_MULTI_HIT = "nova_multi_hit";
	public static final String EVENT_OIL_CHAIN = "oil_chain";

	public static final PyromaniaCriterion PYROMANIA_EVENT = Criteria.register(new PyromaniaCriterion());

	private ModCriteria() {
	}

	public static void trigger(@Nullable Entity entity, String event) {
		if (entity instanceof ServerPlayerEntity serverPlayer) {
			PYROMANIA_EVENT.trigger(serverPlayer, event);
		}
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania advancement criteria");
	}
}
