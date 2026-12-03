package com.jojo.mod.mob.client;

import com.jojo.mod.mob.SbrRegistrarEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;

public class SbrRegistrarRenderer extends HumanoidMobRenderer<SbrRegistrarEntity, PlayerModel<SbrRegistrarEntity>> {
   private static final ResourceLocation TEXTURE = new ResourceLocation("jojo", "textures/entity/sbr_registrar.png");

   public SbrRegistrarRenderer(Context var1) {
      super(var1, new PlayerModel(var1.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
   }

   public ResourceLocation getTextureLocation(SbrRegistrarEntity var1) {
      return TEXTURE;
   }
}
