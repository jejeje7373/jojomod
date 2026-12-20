package com.jojo.mod.mob.client;

import com.jojo.mod.mob.SbrStableMasterEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class SbrStableMasterRenderer extends HumanoidMobRenderer<SbrStableMasterEntity, PlayerModel<SbrStableMasterEntity>> {
   private static final ResourceLocation TEXTURE = new ResourceLocation("jojo", "textures/entity/habitant/sbr_stable_master.png");

   public SbrStableMasterRenderer(Context context) {
      super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
   }

   @Override
   public ResourceLocation getTextureLocation(SbrStableMasterEntity entity) {
      return TEXTURE;
   }
}
