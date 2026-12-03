package com.jojo.mod.client.model.stand;

import com.jojo.mod.client.stand.ClientTimeStopState;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

public final class TheWorldStandModel extends GeoModel<TheWorldStandEntity> {
   public ResourceLocation getModelResource(TheWorldStandEntity animatable) {
      return new ResourceLocation("jojo", "geo/stand/the_world.geo.json");
   }

   public ResourceLocation getTextureResource(TheWorldStandEntity animatable) {
      return new ResourceLocation("jojo", "textures/entity/stand/the_world.png");
   }

   public ResourceLocation getAnimationResource(TheWorldStandEntity animatable) {
      return new ResourceLocation("jojo", "animations/stand/the_world.animation.json");
   }

   public void handleAnimations(TheWorldStandEntity animatable, long instanceId, AnimationState<TheWorldStandEntity> animationState) {
      if (ClientTimeStopState.shouldFreezeEntity(animatable)) {
         float capturedPartial = ClientTimeStopState.getFrozenRenderPartialTick(animatable, Minecraft.getInstance().getFrameTime());
         animationState.setData(DataTickets.TICK, (double)animatable.tickCount + (double)capturedPartial - (double)Minecraft.getInstance().getFrameTime());
      }

      super.handleAnimations(animatable, instanceId, animationState);
   }
}
