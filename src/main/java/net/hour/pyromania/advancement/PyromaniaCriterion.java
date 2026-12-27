package net.hour.pyromania.advancement;

import com.google.gson.JsonObject;
import net.hour.pyromania.Pyromania;
import net.minecraft.advancement.criterion.AbstractCriterion;
import net.minecraft.advancement.criterion.AbstractCriterionConditions;
import net.minecraft.predicate.entity.AdvancementEntityPredicateDeserializer;
import net.minecraft.predicate.entity.AdvancementEntityPredicateSerializer;
import net.minecraft.predicate.entity.LootContextPredicate;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.JsonHelper;

public class PyromaniaCriterion extends AbstractCriterion<PyromaniaCriterion.Conditions> {
	public static final Identifier ID = Pyromania.id("event");

	@Override
	public Identifier getId() {
		return ID;
	}

	@Override
	protected Conditions conditionsFromJson(
			JsonObject obj,
			LootContextPredicate playerPredicate,
			AdvancementEntityPredicateDeserializer predicateDeserializer
	) {
		String event = JsonHelper.getString(obj, "event", "");
		return new Conditions(playerPredicate, event);
	}

	public void trigger(ServerPlayerEntity player, String event) {
		this.trigger(player, conditions -> conditions.matches(event));
	}

	public static class Conditions extends AbstractCriterionConditions {
		private final String event;

		public Conditions(LootContextPredicate player, String event) {
			super(ID, player);
			this.event = event;
		}

		public boolean matches(String triggeredEvent) {
			return this.event.equals(triggeredEvent);
		}

		@Override
		public JsonObject toJson(AdvancementEntityPredicateSerializer predicateSerializer) {
			JsonObject json = super.toJson(predicateSerializer);
			json.addProperty("event", this.event);
			return json;
		}
	}
}
