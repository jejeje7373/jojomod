package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.client.effect.TuskAct1SummonVfx;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

public final class TuskSummonVfxAnchorLayer extends GeoRenderLayer<TuskStandEntity> {
   private static final String TORSO_BONE = "torso";
   private static final String UPPER_REFERENCE_BONE = "bone21";
   private static final String LOWER_RIGHT_REFERENCE_BONE = "that";
   private static final String LOWER_LEFT_REFERENCE_BONE = "bone11";
   private static final double UPPER_WEIGHT = 0.73327639276;
   private static final double LOWER_RIGHT_WEIGHT = -0.208241520798;
   private static final double LOWER_LEFT_WEIGHT = 0.222326577458;

   public TuskSummonVfxAnchorLayer(GeoRenderer<TuskStandEntity> renderer) {
      super(renderer);
   }

   public void render(
      PoseStack poseStack,
      TuskStandEntity stand,
      BakedGeoModel bakedModel,
      RenderType renderType,
      MultiBufferSource bufferSource,
      VertexConsumer buffer,
      float partialTick,
      int packedLight,
      int packedOverlay
   ) {
      if (stand.getAct() == 4 && stand.usesAct4VSummonPresentationAnchor() && TuskAct1SummonVfx.isPresentationActive(stand)) {
         GeoBone torso = (GeoBone)bakedModel.getBone("torso").orElse(null);
         GeoBone upper = (GeoBone)bakedModel.getBone("bone21").orElse(null);
         GeoBone lowerRight = (GeoBone)bakedModel.getBone("that").orElse(null);
         GeoBone lowerLeft = (GeoBone)bakedModel.getBone("bone11").orElse(null);
         if (torso != null && upper != null && lowerRight != null && lowerLeft != null) {
            Vec3 origin = worldPosition(torso);
            Vec3 upperBasis = worldPosition(upper).subtract(origin);
            Vec3 lowerRightBasis = worldPosition(lowerRight).subtract(origin);
            Vec3 lowerLeftBasis = worldPosition(lowerLeft).subtract(origin);
            Vec3 torsoCenter = origin.add(upperBasis.scale(0.73327639276))
               .add(lowerRightBasis.scale(-0.208241520798))
               .add(lowerLeftBasis.scale(0.222326577458));
            TuskAct1SummonVfx.captureModelBodyCenter(stand, torsoCenter, partialTick);
         }
      }
   }

   private static Vec3 worldPosition(GeoBone bone) {
      Vector3d value = bone.getWorldPosition();
      return new Vec3(value.x, value.y, value.z);
   }
}
