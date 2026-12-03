package com.jojo.mod.mixin.client;

import com.jojo.mod.client.stand.ClientTimeStopState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({EntityRenderDispatcher.class})
public abstract class EntityRenderDispatcherTimeStopMixin {
   @ModifyVariable(
      method = {"render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 1,
      require = 1
   )
   private float jojo$freezeEntityRenderPartial(
      float partialTick,
      Entity entity,
      double x,
      double y,
      double z,
      float entityYaw,
      float livePartialTick,
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight
   ) {
      return ClientTimeStopState.getFrozenRenderPartialTick(entity, partialTick);
   }
}
