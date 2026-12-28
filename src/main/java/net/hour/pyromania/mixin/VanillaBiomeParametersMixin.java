package net.hour.pyromania.mixin;

import com.mojang.datafixers.util.Pair;
import net.hour.pyromania.world.ModBiomes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import net.minecraft.world.biome.source.util.VanillaBiomeParameters;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(VanillaBiomeParameters.class)
public class VanillaBiomeParametersMixin {
	@Shadow
	@Final
	private MultiNoiseUtil.ParameterRange[] temperatureParameters;

	@Shadow
	@Final
	private MultiNoiseUtil.ParameterRange[] erosionParameters;

	@Inject(method = "writeBiomeParameters", at = @At("HEAD"), cancellable = true)
	private void pyromania$injectCalderaBiome(
			Consumer<Pair<MultiNoiseUtil.NoiseHypercube, RegistryKey<Biome>>> parameters,
			MultiNoiseUtil.ParameterRange temperature,
			MultiNoiseUtil.ParameterRange humidity,
			MultiNoiseUtil.ParameterRange continentalness,
			MultiNoiseUtil.ParameterRange erosion,
			MultiNoiseUtil.ParameterRange weirdness,
			float offset,
			RegistryKey<Biome> biome,
			CallbackInfo ci
	) {
		if (biome == BiomeKeys.STONY_PEAKS) {
			long split = MultiNoiseUtil.toLong(0.40f);
			if (split > temperature.min() && split < temperature.max()) {
				emitSplit(parameters, temperature, split, humidity, continentalness, erosion, weirdness, offset, biome);
				ci.cancel();
			}
			return;
		}

		boolean mountainBadlands = biome == BiomeKeys.BADLANDS
				|| biome == BiomeKeys.WOODED_BADLANDS
				|| biome == BiomeKeys.ERODED_BADLANDS;
		if (!mountainBadlands) {
			return;
		}

		if (erosion.max() > this.erosionParameters[2].max()) {
			return;
		}

		MultiNoiseUtil.ParameterRange hot = this.temperatureParameters[4];
		if (temperature.min() < hot.min() || temperature.max() > hot.max()) {
			return;
		}

		long split = MultiNoiseUtil.toLong(0.82f);
		if (split <= temperature.min() || split >= temperature.max()) {
			return;
		}

		emitSplit(parameters, temperature, split, humidity, continentalness, erosion, weirdness, offset, biome);
		ci.cancel();
	}

	private static void emitSplit(
			Consumer<Pair<MultiNoiseUtil.NoiseHypercube, RegistryKey<Biome>>> parameters,
			MultiNoiseUtil.ParameterRange temperature,
			long split,
			MultiNoiseUtil.ParameterRange humidity,
			MultiNoiseUtil.ParameterRange continentalness,
			MultiNoiseUtil.ParameterRange erosion,
			MultiNoiseUtil.ParameterRange weirdness,
			float offset,
			RegistryKey<Biome> vanillaBiome
	) {
		MultiNoiseUtil.ParameterRange vanillaTemp = new MultiNoiseUtil.ParameterRange(temperature.min(), split);
		MultiNoiseUtil.ParameterRange calderaTemp = new MultiNoiseUtil.ParameterRange(split, temperature.max());

		parameters.accept(Pair.of(
				MultiNoiseUtil.createNoiseHypercube(vanillaTemp, humidity, continentalness, erosion, MultiNoiseUtil.ParameterRange.of(0.0f), weirdness, offset),
				vanillaBiome
		));
		parameters.accept(Pair.of(
				MultiNoiseUtil.createNoiseHypercube(vanillaTemp, humidity, continentalness, erosion, MultiNoiseUtil.ParameterRange.of(1.0f), weirdness, offset),
				vanillaBiome
		));
		parameters.accept(Pair.of(
				MultiNoiseUtil.createNoiseHypercube(calderaTemp, humidity, continentalness, erosion, MultiNoiseUtil.ParameterRange.of(0.0f), weirdness, offset),
				ModBiomes.CALDERA
		));
		parameters.accept(Pair.of(
				MultiNoiseUtil.createNoiseHypercube(calderaTemp, humidity, continentalness, erosion, MultiNoiseUtil.ParameterRange.of(1.0f), weirdness, offset),
				ModBiomes.CALDERA
		));
	}
}
