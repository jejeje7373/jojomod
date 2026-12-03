package com.jojo.mod.mob.client;

import com.jojo.mod.mob.SbrStableMasterEntity;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;

public class SbrStableMasterRenderer extends MobRenderer<SbrStableMasterEntity, VillagerModel<SbrStableMasterEntity>> {
   private static final ResourceLocation TEXTURE = new ResourceLocation("minecraft", "textures/entity/villager/villager.png");

   public SbrStableMasterRenderer(Context var1) {
      super(var1, new VillagerModel(var1.bakeLayer(ModelLayers.VILLAGER)), 0.5F);
   }

   public ResourceLocation getTextureLocation(SbrStableMasterEntity var1) {
      return TEXTURE;
   }
}
