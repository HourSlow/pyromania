package net.hour.pyromania.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.hour.pyromania.Pyromania;
import net.hour.pyromania.entity.OilArrowEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.ProjectileEntityRenderer;
import net.minecraft.util.Identifier;

@Environment(EnvType.CLIENT)
public class OilArrowEntityRenderer extends ProjectileEntityRenderer<OilArrowEntity> {
	private static final Identifier TEXTURE = Pyromania.id("textures/entity/projectiles/oil_arrow.png");

	public OilArrowEntityRenderer(EntityRendererFactory.Context context) {
		super(context);
	}

	@Override
	public Identifier getTexture(OilArrowEntity entity) {
		return TEXTURE;
	}
}
