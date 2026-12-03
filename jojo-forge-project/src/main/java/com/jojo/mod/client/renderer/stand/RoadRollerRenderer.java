package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.client.model.RoadRollerModel;
import com.jojo.mod.entity.RoadRollerEntity;
import com.jojo.mod.stand.theworld.RoadRollerRigTransform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public final class RoadRollerRenderer extends GeoEntityRenderer<RoadRollerEntity> {
   public RoadRollerRenderer(Context context) {
      super(context, new RoadRollerModel());
      this.shadowRadius = 0.0F;
   }

   public boolean shouldRender(RoadRollerEntity entity, Frustum frustum, double cameraX, double cameraY, double cameraZ) {
      return entity.isModelVisible() && super.shouldRender(entity, frustum, cameraX, cameraY, cameraZ);
   }

   public Vec3 getRenderOffset(RoadRollerEntity entity, float partialTick) {
      RoadRollerClientMovement.VisualFrame frame = RoadRollerClientMovement.getVisualFrame(entity, partialTick);
      if (frame == null) {
         return super.getRenderOffset(entity, partialTick);
      } else {
         float p = Mth.clamp(partialTick, 0.0F, 1.0F);
         Vec3 interpolatedEntityPosition = new Vec3(
            Mth.lerp((double)p, entity.xo, entity.getX()),
            Mth.lerp((double)p, entity.yo, entity.getY()),
            Mth.lerp((double)p, entity.zo, entity.getZ())
         );
         return frame.roadRollerPosition().subtract(interpolatedEntityPosition);
      }
   }

   protected void applyRotations(RoadRollerEntity entity, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTick) {
      RoadRollerClientMovement.VisualFrame frame = RoadRollerClientMovement.getVisualFrame(entity, partialTick);
      float visualYaw = frame == null ? rotationYaw : frame.visualYaw();
      super.applyRotations(entity, poseStack, ageInTicks, visualYaw + 180.0F, partialTick);
      float visualAge = frame == null ? entity.getVisualSequenceAge(partialTick) : frame.age();
      Vec3 rigPivot = RoadRollerRigTransform.rigPivotLocal();
      poseStack.translate(rigPivot.x, rigPivot.y, rigPivot.z);
      poseStack.mulPose(Axis.ZP.rotationDegrees(RoadRollerRigTransform.rootRollDegrees(visualAge)));
      poseStack.mulPose(Axis.XP.rotationDegrees(RoadRollerRigTransform.rootPitchDegrees(visualAge)));
      poseStack.translate(-rigPivot.x, -rigPivot.y, -rigPivot.z);
      poseStack.translate(0.0, 1.6, 0.6);
   }

   public void render(RoadRollerEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
      if (entity.isModelVisible()) {
         super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
      }
   }
}
