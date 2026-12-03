package com.jojo.mod.client.model;

import com.jojo.mod.item.StoneMaskItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class StoneMaskModel extends GeoModel<StoneMaskItem> {
   public ResourceLocation getModelResource(StoneMaskItem animatable) {
      return new ResourceLocation("jojo", "geo/stone_mask.geo.json");
   }

   public ResourceLocation getTextureResource(StoneMaskItem animatable) {
      return new ResourceLocation("jojo", "textures/item/stone_mask_model.png");
   }

   public ResourceLocation getAnimationResource(StoneMaskItem animatable) {
      return new ResourceLocation("jojo", "animations/stone_mask.animation.json");
   }
}
