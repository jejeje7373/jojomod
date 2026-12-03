package com.jojo.mod.mixin.client;

import com.jojo.mod.client.render.UniversalLivingEntityRenderOverride;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({EntityRenderDispatcher.class})
public abstract class EntityRenderDispatcherForcedTransformMixin {
   @Redirect(
      method = {"render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
      ),
      require = 1
   )
   private void jojo$renderWithForcedTransform(
      EntityRenderer renderer, Entity entity, float dispatcherYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight
   ) {
      UniversalLivingEntityRenderOverride.markDispatcherMixinActive();
      if (entity instanceof LivingEntity living) {
         UniversalLivingEntityRenderOverride.Transform transform = UniversalLivingEntityRenderOverride.resolve(living, partialTick);
         if (transform == null) {
            renderer.render(entity, dispatcherYaw, partialTick, poseStack, bufferSource, packedLight);
         } else if (!transform.hidden()) {
            EntityRenderDispatcherForcedTransformMixin.RotationSnapshot saved = EntityRenderDispatcherForcedTransformMixin.RotationSnapshot.capture(living);
            poseStack.pushPose();

            try {
               Vec3 desiredFeet = transform.worldFeet();
               if (desiredFeet != null) {
                  Vec3 renderedFeet = interpolatedPosition(living, partialTick);
                  Vec3 delta = desiredFeet.subtract(renderedFeet);
                  poseStack.translate(delta.x, delta.y, delta.z);
               }

               Vec3 pivot = transform.pivotOffset();
               Quaternionf rotation = transform.rotation();
               if (rotation != null && !isIdentity(rotation)) {
                  poseStack.translate(pivot.x, pivot.y, pivot.z);
                  poseStack.mulPose(new Quaternionf(rotation));
                  poseStack.translate(-pivot.x, -pivot.y, -pivot.z);
               }

               applyRotation(living, transform);
               renderer.render(entity, transform.yRot(), partialTick, poseStack, bufferSource, packedLight);
            } finally {
               saved.restore(living);
               poseStack.popPose();
            }
         }
      } else {
         renderer.render(entity, dispatcherYaw, partialTick, poseStack, bufferSource, packedLight);
      }
   }

   private static Vec3 interpolatedPosition(Entity entity, float partialTick) {
      float p = Mth.clamp(partialTick, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)p, entity.xo, entity.getX()),
         Mth.lerp((double)p, entity.yo, entity.getY()),
         Mth.lerp((double)p, entity.zo, entity.getZ())
      );
   }

   private static boolean isIdentity(Quaternionf rotation) {
      return Math.abs(rotation.x) < 1.0E-6F && Math.abs(rotation.y) < 1.0E-6F && Math.abs(rotation.z) < 1.0E-6F && Math.abs(rotation.w - 1.0F) < 1.0E-6F;
   }

   private static void applyRotation(LivingEntity entity, UniversalLivingEntityRenderOverride.Transform transform) {
      entity.setYRot(transform.yRot());
      entity.yRotO = transform.yRot();
      entity.setXRot(transform.xRot());
      entity.xRotO = transform.xRot();
      entity.setYBodyRot(transform.bodyRot());
      entity.yBodyRotO = transform.bodyRot();
      entity.setYHeadRot(transform.headRot());
      entity.yHeadRotO = transform.headRot();
   }

   private static record RotationSnapshot(float yRot, float yRotO, float xRot, float xRotO, float bodyRot, float bodyRotO, float headRot, float headRotO) {
      private static EntityRenderDispatcherForcedTransformMixin.RotationSnapshot capture(LivingEntity entity) {
         return new EntityRenderDispatcherForcedTransformMixin.RotationSnapshot(
            entity.getYRot(), entity.yRotO, entity.getXRot(), entity.xRotO, entity.yBodyRot, entity.yBodyRotO, entity.getYHeadRot(), entity.yHeadRotO
         );
      }

      private void restore(LivingEntity entity) {
         entity.setYRot(this.yRot);
         entity.yRotO = this.yRotO;
         entity.setXRot(this.xRot);
         entity.xRotO = this.xRotO;
         entity.setYBodyRot(this.bodyRot);
         entity.yBodyRotO = this.bodyRotO;
         entity.setYHeadRot(this.headRot);
         entity.yHeadRotO = this.headRotO;
      }
   }
}
