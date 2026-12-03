package com.jojo.mod.client.model;

import com.jojo.mod.item.StandArrowItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public final class StandArrowModel extends GeoModel<StandArrowItem> {
   public ResourceLocation getModelResource(StandArrowItem animatable) {
      return new ResourceLocation("jojo", "geo/stand_arrow.geo.json");
   }

   public ResourceLocation getTextureResource(StandArrowItem animatable) {
      return new ResourceLocation("jojo", "textures/item/stand_arrow_3d.png");
   }

   public ResourceLocation getAnimationResource(StandArrowItem animatable) {
      return new ResourceLocation("jojo", "animations/stand_arrow.animation.json");
   }
}
