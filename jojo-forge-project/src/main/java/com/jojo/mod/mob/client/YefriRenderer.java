package com.jojo.mod.mob.client;

import com.jojo.mod.mob.YefriEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;

public class YefriRenderer extends HumanoidMobRenderer<YefriEntity, PlayerModel<YefriEntity>> {
   private static final ResourceLocation TEXTURE = new ResourceLocation("jojo", "textures/entity/yefri.png");

   public YefriRenderer(Context var1) {
      super(var1, new PlayerModel(var1.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
   }

   public ResourceLocation getTextureLocation(YefriEntity var1) {
      return TEXTURE;
   }
}
