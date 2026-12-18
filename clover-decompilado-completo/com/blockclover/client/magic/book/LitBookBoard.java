package com.blockclover.client.magic.book;

import com.geckolib.cache.model.GeoBone;
import com.geckolib.cache.model.GeoQuad;
import com.geckolib.cache.model.cuboid.CuboidGeoBone;
import com.geckolib.cache.model.cuboid.GeoCube;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Vector3f;

final class LitBookBoard extends GeoBone {
   final GeoCube[] cubes;
   private final Direction outside;
   private final int lightFloor;

   LitBookBoard(CuboidGeoBone src, GeoBone parent, GeoBone[] children, int lightFloor) {
      super(parent, src.name(), children, src.locators(), src.pivotX(), src.pivotY(), src.pivotZ(), src.baseRotX(), src.baseRotY(), src.baseRotZ());
      this.cubes = src.cubes;
      this.outside = src.name().equals("cover_front") ? Direction.NORTH : Direction.SOUTH;
      this.lightFloor = lightFloor;
   }

   static int packedLight(int original, int floor) {
      return LightCoordsUtil.pack(Math.max(LightCoordsUtil.block(original), floor), LightCoordsUtil.sky(original));
   }

   public <R extends GeoRenderState> void render(RenderPassInfo<R> info, PoseStack stack, VertexConsumer out, int light, int overlay, int color) {
      if (this.frameSnapshot == null || !this.frameSnapshot.isHidden()) {
         int boardLight = packedLight(light, this.lightFloor);

         for (GeoCube cube : this.cubes) {
            stack.pushPose();
            cube.translateToPivotPoint(stack);
            cube.rotate(stack);
            cube.translateAwayFromPivotPoint(stack);
            Pose pose = stack.last();

            for (GeoQuad face : cube.quads()) {
               if (face != null) {
                  Vector3f normal = pose.normal().transform(face.normalVec());
                  RenderUtil.fixInvertedFlatCube(cube, normal);
                  boolean board = face.direction() == this.outside;
                  if (board) {
                     normal.set(0.0F, 1.0F, 0.0F);
                  }

                  face.render(pose.pose(), normal, out, board ? boardLight : light, overlay, color);
               }
            }

            stack.popPose();
         }
      }
   }
}
