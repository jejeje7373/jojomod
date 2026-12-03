package com.jojo.mod.client.renderer.stand;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class TuskAct1SphereVfxGeometry {
   private static final int SPHERE_LATITUDE_SEGMENTS = 12;
   private static final int SPHERE_LONGITUDE_SEGMENTS = 24;
   private static final int SPHERE_GRADIENT_SHELLS = 14;
   private static final double[][] SPOTS = new double[][]{
      {0.22, 0.74, 0.64, 0.026, 0.021},
      {-0.38, 0.57, 0.72, 0.018, 0.018},
      {0.61, 0.31, 0.68, 0.034, 0.027},
      {-0.72, 0.16, 0.58, 0.02, 0.015},
      {0.05, -0.04, 0.99, 0.014, 0.014},
      {0.44, -0.23, 0.87, 0.024, 0.018},
      {-0.51, -0.35, 0.78, 0.032, 0.023},
      {0.75, -0.48, 0.45, 0.017, 0.014},
      {-0.18, -0.76, 0.62, 0.022, 0.017},
      {0.9, 0.02, 0.42, 0.013, 0.013},
      {-0.86, 0.43, 0.27, 0.015, 0.012},
      {0.28, 0.91, -0.31, 0.019, 0.015},
      {-0.42, -0.84, -0.34, 0.016, 0.013},
      {0.73, 0.53, -0.43, 0.025, 0.019}
   };

   private TuskAct1SphereVfxGeometry() {
   }

   public static void renderChargeSphere(PoseStack poseStack, VertexConsumer consumer, float alpha) {
      float clampedAlpha = Mth.clamp(alpha, 0.0F, 1.0F);
      if (!(clampedAlpha <= 0.001F)) {
         sphere(poseStack.last().pose(), consumer, 0.245F, 0.035F, 0.145F, 0.58F, clampedAlpha);
         radialGradientSphere(
            poseStack.last().pose(),
            consumer,
            0.222F,
            0.128F,
            new TuskAct1SphereVfxGeometry.Color(0.085F, 0.255F, 0.72F, clampedAlpha * 0.99F),
            new TuskAct1SphereVfxGeometry.Color(0.31F, 0.91F, 1.0F, clampedAlpha * 0.98F),
            new TuskAct1SphereVfxGeometry.Color(0.985F, 1.0F, 1.0F, clampedAlpha * 0.97F)
         );
         renderSpots(poseStack.last().pose(), consumer, 0.2245F, 0.025F, 0.12F, 0.5F, clampedAlpha);
      }
   }

   private static void sphere(Matrix4f pose, VertexConsumer consumer, float radius, float red, float green, float blue, float alpha) {
      for (int latitude = 0; latitude < 12; latitude++) {
         double theta0 = -1.5707963267948966 + 3.141592653589793 * (double)latitude / 12.0;
         double theta1 = -1.5707963267948966 + 3.141592653589793 * (double)(latitude + 1) / 12.0;

         for (int longitude = 0; longitude < 24; longitude++) {
            double phi0 = (double)(6.2831855F * (float)longitude / 24.0F);
            double phi1 = (double)(6.2831855F * (float)(longitude + 1) / 24.0F);
            Vec3 a = spherePoint(theta0, phi0, (double)radius);
            Vec3 b = spherePoint(theta1, phi0, (double)radius);
            Vec3 c = spherePoint(theta1, phi1, (double)radius);
            Vec3 d = spherePoint(theta0, phi1, (double)radius);
            coloredOutwardQuad(pose, consumer, a, b, c, d, new TuskAct1SphereVfxGeometry.Color(red, green, blue, alpha));
         }
      }
   }

   private static void radialGradientSphere(
      Matrix4f pose,
      VertexConsumer consumer,
      float outerRadius,
      float innerRadius,
      TuskAct1SphereVfxGeometry.Color lightBlue,
      TuskAct1SphereVfxGeometry.Color cyan,
      TuskAct1SphereVfxGeometry.Color white
   ) {
      for (int shell = 0; shell < 14; shell++) {
         float t = (float)shell / 13.0F;
         float eased = t * t * (3.0F - 2.0F * t);
         float radius = Mth.lerp(eased, outerRadius, innerRadius);
         TuskAct1SphereVfxGeometry.Color color;
         if (t <= 0.42F) {
            color = TuskAct1SphereVfxGeometry.Color.lerp(lightBlue, cyan, t / 0.42F);
         } else {
            color = TuskAct1SphereVfxGeometry.Color.lerp(cyan, white, (t - 0.42F) / 0.58F);
         }

         sphere(pose, consumer, radius, color.red, color.green, color.blue, color.alpha);
      }
   }

   private static Vec3 spherePoint(double theta, double phi, double radius) {
      double ring = Math.cos(theta) * radius;
      return new Vec3(Math.cos(phi) * ring, Math.sin(theta) * radius, Math.sin(phi) * ring);
   }

   private static void renderSpots(Matrix4f pose, VertexConsumer consumer, float radius, float red, float green, float blue, float alpha) {
      TuskAct1SphereVfxGeometry.Color color = new TuskAct1SphereVfxGeometry.Color(red, green, blue, alpha);

      for (double[] spot : SPOTS) {
         Vec3 normal = safeDirection(new Vec3(spot[0], spot[1], spot[2]));
         Vec3 tangentA = normal.cross(new Vec3(0.0, 1.0, 0.0));
         if (tangentA.lengthSqr() < 1.0E-6) {
            tangentA = normal.cross(new Vec3(1.0, 0.0, 0.0));
         }

         tangentA = tangentA.normalize();
         Vec3 tangentB = normal.cross(tangentA).normalize();
         Vec3 center = normal.scale((double)radius);
         Vec3 a = center.subtract(tangentA.scale(spot[3])).subtract(tangentB.scale(spot[4]));
         Vec3 b = center.add(tangentA.scale(spot[3])).subtract(tangentB.scale(spot[4]));
         Vec3 c = center.add(tangentA.scale(spot[3])).add(tangentB.scale(spot[4]));
         Vec3 d = center.subtract(tangentA.scale(spot[3])).add(tangentB.scale(spot[4]));
         coloredOutwardQuad(pose, consumer, a, b, c, d, color);
      }
   }

   private static void coloredOutwardQuad(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, TuskAct1SphereVfxGeometry.Color color) {
      if (!pointsOutward(a, b, c, d)) {
         Vec3 swap = b;
         b = d;
         d = swap;
      }

      gradientQuad(pose, consumer, a, b, c, d, color, color, color, color);
   }

   private static boolean pointsOutward(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
      Vec3 normal = b.subtract(a).cross(c.subtract(a));
      Vec3 center = a.add(b).add(c).add(d).scale(0.25);
      return normal.dot(center) >= 0.0;
   }

   private static void gradientQuad(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 a,
      Vec3 b,
      Vec3 c,
      Vec3 d,
      TuskAct1SphereVfxGeometry.Color colorA,
      TuskAct1SphereVfxGeometry.Color colorB,
      TuskAct1SphereVfxGeometry.Color colorC,
      TuskAct1SphereVfxGeometry.Color colorD
   ) {
      vertex(pose, consumer, a, colorA);
      vertex(pose, consumer, b, colorB);
      vertex(pose, consumer, c, colorC);
      vertex(pose, consumer, d, colorD);
   }

   private static void vertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, TuskAct1SphereVfxGeometry.Color color) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z)
         .color(color.red, color.green, color.blue, color.alpha)
         .endVertex();
   }

   private static Vec3 safeDirection(Vec3 direction) {
      return direction != null && !(direction.lengthSqr() < 1.0E-8) ? direction.normalize() : new Vec3(0.0, 1.0, 0.0);
   }

   private static record Color(float red, float green, float blue, float alpha) {
      private static TuskAct1SphereVfxGeometry.Color lerp(TuskAct1SphereVfxGeometry.Color from, TuskAct1SphereVfxGeometry.Color to, float progress) {
         float t = Mth.clamp(progress, 0.0F, 1.0F);
         return new TuskAct1SphereVfxGeometry.Color(
            Mth.lerp(t, from.red, to.red),
            Mth.lerp(t, from.green, to.green),
            Mth.lerp(t, from.blue, to.blue),
            Mth.lerp(t, from.alpha, to.alpha)
         );
      }
   }
}
