package net.hour.pyromania.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.hour.pyromania.Pyromania;
import net.hour.pyromania.entity.AccelerantFlaskEntity;
import net.hour.pyromania.entity.DragonsFuryFireballEntity;
import net.hour.pyromania.entity.FlamethrowerFlameEntity;
import net.hour.pyromania.entity.OilArrowEntity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModEntities {
	public static final EntityType<DragonsFuryFireballEntity> DRAGONS_FURY_FIREBALL = Registry.register(
			Registries.ENTITY_TYPE,
			Pyromania.id("dragons_fury_fireball"),
			FabricEntityTypeBuilder.<DragonsFuryFireballEntity>create(SpawnGroup.MISC, DragonsFuryFireballEntity::new)
					.dimensions(EntityDimensions.fixed(0.55f, 0.55f))
					.trackRangeBlocks(64)
					.trackedUpdateRate(1)
					.build()
	);

	public static final EntityType<AccelerantFlaskEntity> ACCELERANT_FLASK = Registry.register(
			Registries.ENTITY_TYPE,
			Pyromania.id("accelerant_flask"),
			FabricEntityTypeBuilder.<AccelerantFlaskEntity>create(SpawnGroup.MISC, AccelerantFlaskEntity::new)
					.dimensions(EntityDimensions.fixed(0.25f, 0.25f))
					.trackRangeBlocks(64)
					.trackedUpdateRate(10)
					.build()
	);

	public static final EntityType<OilArrowEntity> OIL_ARROW = Registry.register(
			Registries.ENTITY_TYPE,
			Pyromania.id("oil_arrow"),
			FabricEntityTypeBuilder.<OilArrowEntity>create(SpawnGroup.MISC, OilArrowEntity::new)
					.dimensions(EntityDimensions.fixed(0.5f, 0.5f))
					.trackRangeBlocks(64)
					.trackedUpdateRate(20)
					.build()
	);

	public static final EntityType<FlamethrowerFlameEntity> FLAMETHROWER_FLAME = Registry.register(
			Registries.ENTITY_TYPE,
			Pyromania.id("flamethrower_flame"),
			FabricEntityTypeBuilder.<FlamethrowerFlameEntity>create(SpawnGroup.MISC, FlamethrowerFlameEntity::new)
					.dimensions(EntityDimensions.fixed(0.42f, 0.42f))
					.trackRangeBlocks(48)
					.trackedUpdateRate(4)
					.build()
	);

	private ModEntities() {
	}

	public static void register() {
		Pyromania.LOGGER.info("Registering Pyromania entities");
	}
}
