package com.jojo.mod.client.model;

import com.jojo.mod.entity.RoadRollerEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public final class RoadRollerModel extends GeoModel<RoadRollerEntity> {
   public ResourceLocation getModelResource(RoadRollerEntity animatable) {
      return new ResourceLocation("jojo", "geo/road_roller.geo.json");
   }

   public ResourceLocation getTextureResource(RoadRollerEntity animatable) {
      return new ResourceLocation("jojo", "textures/entity/road_roller.png");
   }

   public ResourceLocation getAnimationResource(RoadRollerEntity animatable) {
      return new ResourceLocation("jojo", "animations/road_roller.animation.json");
   }
}
