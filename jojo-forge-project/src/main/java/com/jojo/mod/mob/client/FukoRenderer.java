package com.jojo.mod.mob.client;

import com.jojo.mod.mob.FukoEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;

public class FukoRenderer extends HumanoidMobRenderer<FukoEntity, PlayerModel<FukoEntity>> {
   private static final ResourceLocation TEXTURE = new ResourceLocation("jojo", "textures/entity/fuko.png");

   public FukoRenderer(Context var1) {
      super(var1, new PlayerModel(var1.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
   }

   public ResourceLocation getTextureLocation(FukoEntity var1) {
      return TEXTURE;
   }
}
