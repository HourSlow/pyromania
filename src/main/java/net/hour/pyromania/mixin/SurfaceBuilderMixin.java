package net.hour.pyromania.mixin;

import net.hour.pyromania.world.ModBiomes;
import net.minecraft.block.Blocks;
import net.minecraft.world.gen.YOffset;
import net.minecraft.world.gen.noise.NoiseParametersKeys;
import net.minecraft.world.gen.surfacebuilder.MaterialRules;
import net.minecraft.world.gen.surfacebuilder.SurfaceBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SurfaceBuilder.class)
public class SurfaceBuilderMixin {
	@Unique
	private static final MaterialRules.MaterialRule PYROMANIA$CALDERA_RULE = pyromania$createCalderaRule();

	@ModifyVariable(method = "buildSurface", at = @At("HEAD"), argsOnly = true)
	private MaterialRules.MaterialRule pyromania$prependCalderaSurfaceRule(MaterialRules.MaterialRule materialRule) {
		return MaterialRules.sequence(PYROMANIA$CALDERA_RULE, materialRule);
	}

	@Unique
	private static MaterialRules.MaterialRule pyromania$createCalderaRule() {
		MaterialRules.MaterialRule basalt = MaterialRules.block(Blocks.BASALT.getDefaultState());
		MaterialRules.MaterialRule smoothBasalt = MaterialRules.block(Blocks.SMOOTH_BASALT.getDefaultState());
		MaterialRules.MaterialRule blackstone = MaterialRules.block(Blocks.BLACKSTONE.getDefaultState());
		MaterialRules.MaterialRule tuff = MaterialRules.block(Blocks.TUFF.getDefaultState());
		MaterialRules.MaterialRule magma = MaterialRules.block(Blocks.MAGMA_BLOCK.getDefaultState());

		return MaterialRules.condition(
				MaterialRules.biome(ModBiomes.CALDERA),
				MaterialRules.condition(
						MaterialRules.aboveY(YOffset.fixed(-50), 0),
						MaterialRules.condition(
								MaterialRules.surface(),
								MaterialRules.sequence(
										MaterialRules.condition(
												MaterialRules.STONE_DEPTH_FLOOR,
												MaterialRules.sequence(
														MaterialRules.condition(
																MaterialRules.water(0, 0),
																MaterialRules.condition(MaterialRules.noiseThreshold(NoiseParametersKeys.NETHERRACK, 0.56, 1.0), magma)
														),
														MaterialRules.condition(MaterialRules.noiseThreshold(NoiseParametersKeys.SURFACE, 0.36, 1.0), blackstone),
														MaterialRules.condition(MaterialRules.noiseThreshold(NoiseParametersKeys.SURFACE, 0.04, 0.36), smoothBasalt),
														MaterialRules.condition(MaterialRules.noiseThreshold(NoiseParametersKeys.SURFACE, -0.42, 0.04), basalt),
														MaterialRules.condition(MaterialRules.noiseThreshold(NoiseParametersKeys.SURFACE, -0.68, -0.42), tuff),
														blackstone
												)
										),
										MaterialRules.condition(
												MaterialRules.STONE_DEPTH_FLOOR_WITH_SURFACE_DEPTH,
												MaterialRules.sequence(
														MaterialRules.condition(MaterialRules.noiseThreshold(NoiseParametersKeys.SURFACE, 0.0, 1.0), basalt),
														blackstone
												)
										),
										MaterialRules.condition(
												MaterialRules.STONE_DEPTH_FLOOR_WITH_SURFACE_DEPTH_RANGE_6,
												MaterialRules.sequence(
														MaterialRules.condition(MaterialRules.noiseThreshold(NoiseParametersKeys.SURFACE, 0.1, 1.0), blackstone),
														basalt
												)
										),
										MaterialRules.condition(
												MaterialRules.steepSlope(),
												MaterialRules.sequence(
														MaterialRules.condition(MaterialRules.noiseThreshold(NoiseParametersKeys.SURFACE, 0.15, 1.0), blackstone),
														basalt
												)
										)
								)
						)
				)
		);
	}
}
