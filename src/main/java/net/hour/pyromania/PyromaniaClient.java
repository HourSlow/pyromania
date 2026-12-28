package net.hour.pyromania;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.hour.pyromania.client.FlamethrowerSoundManager;
import net.hour.pyromania.client.HeatHazeRenderer;
import net.hour.pyromania.client.HeatOverlayRenderer;
import net.hour.pyromania.client.OilArrowEntityRenderer;
import net.hour.pyromania.client.OilBurnRenderer;
import net.hour.pyromania.client.OilDropletParticle;
import net.hour.pyromania.client.OilOverlayRenderer;
import net.hour.pyromania.client.ScorchDecalRenderer;
import net.hour.pyromania.client.SupernovaRenderer;
import net.hour.pyromania.client.WildfireFogManager;
import net.hour.pyromania.client.WildfireSmokeParticle;
import net.hour.pyromania.combat.FlameStreamManager;
import net.hour.pyromania.item.FlamethrowerAnimationState;
import net.hour.pyromania.item.FlamethrowerItem;
import net.hour.pyromania.network.FlamethrowerNetworking;
import net.hour.pyromania.network.WildfireSmokeNetworking;
import net.hour.pyromania.registry.ModBlocks;
import net.hour.pyromania.registry.ModEntities;
import net.hour.pyromania.registry.ModParticles;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.EmptyEntityRenderer;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;

public class PyromaniaClient implements ClientModInitializer {
	private static boolean wasFiring = false;

	@Override
	public void onInitializeClient() {
		ModelLoadingPlugin.register(pluginContext -> pluginContext.addModels(Pyromania.id("item/flamethrower_3d")));
		BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.OIL_LAYER, RenderLayer.getTranslucent());
		ParticleFactoryRegistry.getInstance().register(ModParticles.OIL_DROPLET, OilDropletParticle.Factory::new);
		ParticleFactoryRegistry.getInstance().register(ModParticles.WILDFIRE_SMOKE, WildfireSmokeParticle.Factory::new);
		WildfireSmokeNetworking.registerClientReceiver();
		OilBurnRenderer.register();
		ScorchDecalRenderer.register();
		SupernovaRenderer.register();
		HeatHazeRenderer.register();
		FlamethrowerSoundManager.register();
		OilOverlayRenderer.register();
		HeatOverlayRenderer.register();
		WildfireFogManager.register();
		EntityRendererRegistry.register(ModEntities.DRAGONS_FURY_FIREBALL,
				ctx -> new FlyingItemEntityRenderer<>(ctx, 1.35f, true));
		EntityRendererRegistry.register(ModEntities.ACCELERANT_FLASK,
				FlyingItemEntityRenderer::new);
		EntityRendererRegistry.register(ModEntities.OIL_ARROW,
				OilArrowEntityRenderer::new);
		EntityRendererRegistry.register(ModEntities.FLAMETHROWER_FLAME,
				EmptyEntityRenderer::new);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			FlamethrowerAnimationState.tickClient();
			if (client.player == null || client.world == null) {
				wasFiring = false;
				FlameStreamManager.setLocalFiring(false);
				return;
			}

			boolean shouldFire = client.currentScreen == null
					&& client.options.attackKey.isPressed()
					&& !client.player.isSpectator()
					&& client.player.getMainHandStack().getItem() instanceof FlamethrowerItem;

			if (shouldFire != wasFiring) {
				wasFiring = shouldFire;
				FlameStreamManager.setLocalFiring(shouldFire);
				FlamethrowerNetworking.sendFiringState(shouldFire);
			}

			boolean loopActive = shouldFire
					&& !client.player.isSubmergedInWater()
					&& FlamethrowerItem.hasFuel(client.player, client.player.getMainHandStack(), 1);
			FlamethrowerSoundManager.setLocalPlayerSoundActive(client, loopActive);
		});
	}
}
