package net.hour.pyromania.mixin;

import net.hour.pyromania.Pyromania;
import net.hour.pyromania.registry.ModItems;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemModels;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemRenderer.class)
public class ItemRendererMixin {
	@Unique
	private static final Identifier PYROMANIA$FLAMETHROWER_3D = Pyromania.id("item/flamethrower_3d");

	@Shadow
	@Final
	private ItemModels models;

	@ModifyVariable(
			method = "renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;IILnet/minecraft/client/render/model/BakedModel;)V",
			at = @At("HEAD"),
			argsOnly = true
	)
	private BakedModel pyromania$useFlamethrower3dModel(
			BakedModel model,
			ItemStack stack,
			ModelTransformationMode renderMode,
			boolean leftHanded,
			MatrixStack matrices,
			VertexConsumerProvider vertexConsumers,
			int light,
			int overlay
	) {
		if (stack.isOf(ModItems.FLAMETHROWER)) {
			BakedModel model3d = this.models.getModelManager().getModel(PYROMANIA$FLAMETHROWER_3D);
			if (model3d != null && model3d != this.models.getModelManager().getMissingModel()) {
				return model3d;
			}
		}
		return model;
	}
}
