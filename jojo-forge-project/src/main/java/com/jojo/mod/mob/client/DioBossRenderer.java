package com.jojo.mod.mob.client;

import com.jojo.mod.mob.DioBossEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;

public class DioBossRenderer extends HumanoidMobRenderer<DioBossEntity, PlayerModel<DioBossEntity>> {
   private static final ResourceLocation TEXTURE = new ResourceLocation("jojo", "textures/entity/dio_boss.png");

   public DioBossRenderer(Context var1) {
      super(var1, new PlayerModel(var1.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
      this.addLayer(new DioCutsceneEyeLayer(this));
   }

   public ResourceLocation getTextureLocation(DioBossEntity var1) {
      return TEXTURE;
   }
}
