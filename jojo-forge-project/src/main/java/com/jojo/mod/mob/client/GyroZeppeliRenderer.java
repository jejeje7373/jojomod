package com.jojo.mod.mob.client;

import com.jojo.mod.mob.GyroZeppeliEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;

public class GyroZeppeliRenderer extends HumanoidMobRenderer<GyroZeppeliEntity, PlayerModel<GyroZeppeliEntity>> {
   private static final ResourceLocation TEXTURE = new ResourceLocation("jojo", "textures/entity/gyro_zeppeli.png");

   public GyroZeppeliRenderer(Context var1) {
      super(var1, new PlayerModel<>(var1.bakeLayer(ModelLayers.PLAYER_SLIM), true), 0.5F);
   }

   public ResourceLocation getTextureLocation(GyroZeppeliEntity var1) {
      return TEXTURE;
   }
}
