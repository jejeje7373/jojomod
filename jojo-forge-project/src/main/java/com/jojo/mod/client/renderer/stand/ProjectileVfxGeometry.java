package com.jojo.mod.client.renderer.stand;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

final class ProjectileVfxGeometry {
   private ProjectileVfxGeometry() {
   }

   static void ring(PoseStack poseStack, MultiBufferSource buffers, float radius, float thickness, float angle, float red, float green, float blue, float alpha) {
      VertexConsumer consumer = buffers.getBuffer(RenderType.lightning());
      Matrix4f pose = poseStack.last().pose();
      int segments = 28;

      for (int i = 0; i < segments; i++) {
         float a0 = angle + 6.2831855F * (float)i / (float)segments;
         float a1 = angle + 6.2831855F * (float)(i + 1) / (float)segments;
         Vec3 outer0 = point(a0, radius + thickness);
         Vec3 outer1 = point(a1, radius + thickness);
         Vec3 inner1 = point(a1, Math.max(0.001F, radius - thickness));
         Vec3 inner0 = point(a0, Math.max(0.001F, radius - thickness));
         quad(pose, consumer, outer0, outer1, inner1, inner0, red, green, blue, alpha);
         quad(pose, consumer, inner0, inner1, outer1, outer0, red, green, blue, alpha);
      }
   }

   static void streak(PoseStack poseStack, MultiBufferSource buffers, float length, float halfWidth, float red, float green, float blue, float alpha) {
      VertexConsumer consumer = buffers.getBuffer(RenderType.lightning());
      Matrix4f pose = poseStack.last().pose();
      Vec3 a = new Vec3((double)(-halfWidth), 0.0, 0.02);
      Vec3 b = new Vec3((double)halfWidth, 0.0, 0.02);
      Vec3 c = new Vec3((double)halfWidth * 0.15, 0.0, (double)length);
      Vec3 d = new Vec3((double)(-halfWidth) * 0.15, 0.0, (double)length);
      quad(pose, consumer, a, b, c, d, red, green, blue, alpha);
      quad(pose, consumer, d, c, b, a, red, green, blue, alpha);
   }

   private static Vec3 point(float angle, float radius) {
      return new Vec3((double)(Mth.cos(angle) * radius), (double)(Mth.sin(angle) * radius), 0.0);
   }

   private static void quad(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      vertex(pose, consumer, a, red, green, blue, alpha);
      vertex(pose, consumer, b, red, green, blue, alpha);
      vertex(pose, consumer, c, red, green, blue, alpha);
      vertex(pose, consumer, d, red, green, blue, alpha);
   }

   private static void vertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z).color(red, green, blue, alpha).endVertex();
   }
}
