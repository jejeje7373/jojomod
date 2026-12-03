package com.jojo.mod.client.renderer;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public final class TuskWormholeClippingVertexConsumer implements VertexConsumer {
   private static final double CLIP_EPSILON = 1.0E-4;
   private final VertexConsumer delegate;
   private final Vec3 planePoint;
   private final Vec3 planeNormal;
   private final double clipRadius;
   private final List<TuskWormholeClippingVertexConsumer.BufferedVertex> quad = new ArrayList<>(4);
   private TuskWormholeClippingVertexConsumer.BufferedVertex current;
   private boolean hasDefaultColor;
   private int defaultRed = 255;
   private int defaultGreen = 255;
   private int defaultBlue = 255;
   private int defaultAlpha = 255;

   public TuskWormholeClippingVertexConsumer(VertexConsumer delegate, Vec3 planePoint, Vec3 planeNormal) {
      this(delegate, planePoint, planeNormal, 0.0);
   }

   public TuskWormholeClippingVertexConsumer(VertexConsumer delegate, Vec3 planePoint, Vec3 planeNormal, double clipRadius) {
      this.delegate = delegate;
      this.planePoint = planePoint;
      this.planeNormal = planeNormal.normalize();
      this.clipRadius = Math.max(0.0, clipRadius);
   }

   public VertexConsumer vertex(double x, double y, double z) {
      this.current = new TuskWormholeClippingVertexConsumer.BufferedVertex();
      this.current.x = x;
      this.current.y = y;
      this.current.z = z;
      if (this.hasDefaultColor) {
         this.current.red = this.defaultRed;
         this.current.green = this.defaultGreen;
         this.current.blue = this.defaultBlue;
         this.current.alpha = this.defaultAlpha;
         this.current.hasColor = true;
      }

      return this;
   }

   public VertexConsumer color(int red, int green, int blue, int alpha) {
      if (this.current != null) {
         this.current.red = red;
         this.current.green = green;
         this.current.blue = blue;
         this.current.alpha = alpha;
         this.current.hasColor = true;
      }

      return this;
   }

   public VertexConsumer uv(float u, float v) {
      if (this.current != null) {
         this.current.u = u;
         this.current.v = v;
      }

      return this;
   }

   public VertexConsumer overlayCoords(int u, int v) {
      if (this.current != null) {
         this.current.overlayU = u;
         this.current.overlayV = v;
      }

      return this;
   }

   public VertexConsumer uv2(int u, int v) {
      if (this.current != null) {
         this.current.lightU = u;
         this.current.lightV = v;
      }

      return this;
   }

   public VertexConsumer normal(float x, float y, float z) {
      if (this.current != null) {
         this.current.normalX = x;
         this.current.normalY = y;
         this.current.normalZ = z;
      }

      return this;
   }

   public void endVertex() {
      if (this.current != null) {
         if (!this.current.hasColor) {
            this.current.red = 255;
            this.current.green = 255;
            this.current.blue = 255;
            this.current.alpha = 255;
         }

         this.quad.add(this.current);
         this.current = null;
         if (this.quad.size() == 4) {
            this.clipAndEmitQuad();
            this.quad.clear();
         }
      }
   }

   public void defaultColor(int red, int green, int blue, int alpha) {
      this.hasDefaultColor = true;
      this.defaultRed = red;
      this.defaultGreen = green;
      this.defaultBlue = blue;
      this.defaultAlpha = alpha;
      this.delegate.defaultColor(red, green, blue, alpha);
   }

   public void unsetDefaultColor() {
      this.hasDefaultColor = false;
      this.delegate.unsetDefaultColor();
   }

   private void clipAndEmitQuad() {
      if (this.clipRadius > 0.0 && !this.isQuadInsideClipRadius()) {
         for (TuskWormholeClippingVertexConsumer.BufferedVertex vertex : this.quad) {
            this.emit(vertex);
         }
      } else {
         boolean allVisible = true;
         boolean anyVisible = false;

         for (TuskWormholeClippingVertexConsumer.BufferedVertex vertex : this.quad) {
            boolean visible = this.signedDistance(vertex) >= -1.0E-4;
            allVisible &= visible;
            anyVisible |= visible;
         }

         if (allVisible) {
            for (TuskWormholeClippingVertexConsumer.BufferedVertex vertex : this.quad) {
               this.emit(vertex);
            }
         } else if (anyVisible) {
            List<TuskWormholeClippingVertexConsumer.BufferedVertex> clipped = new ArrayList<>(5);
            TuskWormholeClippingVertexConsumer.BufferedVertex previous = this.quad.get(this.quad.size() - 1);
            double previousDistance = this.signedDistance(previous);
            boolean previousVisible = previousDistance >= -1.0E-4;

            for (TuskWormholeClippingVertexConsumer.BufferedVertex next : this.quad) {
               double nextDistance = this.signedDistance(next);
               boolean nextVisible = nextDistance >= -1.0E-4;
               if (previousVisible != nextVisible) {
                  double denominator = previousDistance - nextDistance;
                  double amount = Math.abs(denominator) <= 1.0E-9 ? 0.5 : previousDistance / denominator;
                  clipped.add(TuskWormholeClippingVertexConsumer.BufferedVertex.lerp(previous, next, clamp01(amount)));
               }

               if (nextVisible) {
                  clipped.add(next);
               }

               previous = next;
               previousDistance = nextDistance;
               previousVisible = nextVisible;
            }

            if (clipped.size() >= 3) {
               TuskWormholeClippingVertexConsumer.BufferedVertex origin = clipped.get(0);

               for (int index = 1; index < clipped.size() - 1; index++) {
                  TuskWormholeClippingVertexConsumer.BufferedVertex second = clipped.get(index);
                  TuskWormholeClippingVertexConsumer.BufferedVertex third = clipped.get(index + 1);
                  this.emit(origin);
                  this.emit(second);
                  this.emit(third);
                  this.emit(third);
               }
            }
         }
      }
   }

   private boolean isQuadInsideClipRadius() {
      double centerX = 0.0;
      double centerY = 0.0;
      double centerZ = 0.0;

      for (TuskWormholeClippingVertexConsumer.BufferedVertex vertex : this.quad) {
         centerX += vertex.x;
         centerY += vertex.y;
         centerZ += vertex.z;
      }

      double inverse = 1.0 / (double)this.quad.size();
      Vec3 offset = new Vec3(
         centerX * inverse - this.planePoint.x, centerY * inverse - this.planePoint.y, centerZ * inverse - this.planePoint.z
      );
      Vec3 tangent = offset.subtract(this.planeNormal.scale(offset.dot(this.planeNormal)));
      return tangent.lengthSqr() <= this.clipRadius * this.clipRadius;
   }

   private double signedDistance(TuskWormholeClippingVertexConsumer.BufferedVertex vertex) {
      return (vertex.x - this.planePoint.x) * this.planeNormal.x
         + (vertex.y - this.planePoint.y) * this.planeNormal.y
         + (vertex.z - this.planePoint.z) * this.planeNormal.z;
   }

   private void emit(TuskWormholeClippingVertexConsumer.BufferedVertex vertex) {
      this.delegate
         .vertex(vertex.x, vertex.y, vertex.z)
         .color(vertex.red, vertex.green, vertex.blue, vertex.alpha)
         .uv(vertex.u, vertex.v)
         .overlayCoords(vertex.overlayU, vertex.overlayV)
         .uv2(vertex.lightU, vertex.lightV)
         .normal(vertex.normalX, vertex.normalY, vertex.normalZ)
         .endVertex();
   }

   private static double clamp01(double value) {
      return Math.max(0.0, Math.min(1.0, value));
   }

   private static final class BufferedVertex {
      private double x;
      private double y;
      private double z;
      private int red;
      private int green;
      private int blue;
      private int alpha;
      private float u;
      private float v;
      private int overlayU;
      private int overlayV;
      private int lightU;
      private int lightV;
      private float normalX;
      private float normalY;
      private float normalZ;
      private boolean hasColor;

      private static TuskWormholeClippingVertexConsumer.BufferedVertex lerp(
         TuskWormholeClippingVertexConsumer.BufferedVertex first, TuskWormholeClippingVertexConsumer.BufferedVertex second, double amount
      ) {
         float floatAmount = (float)amount;
         TuskWormholeClippingVertexConsumer.BufferedVertex result = new TuskWormholeClippingVertexConsumer.BufferedVertex();
         result.x = mix(first.x, second.x, amount);
         result.y = mix(first.y, second.y, amount);
         result.z = mix(first.z, second.z, amount);
         result.red = mix(first.red, second.red, amount);
         result.green = mix(first.green, second.green, amount);
         result.blue = mix(first.blue, second.blue, amount);
         result.alpha = mix(first.alpha, second.alpha, amount);
         result.u = mix(first.u, second.u, floatAmount);
         result.v = mix(first.v, second.v, floatAmount);
         result.overlayU = mix(first.overlayU, second.overlayU, amount);
         result.overlayV = mix(first.overlayV, second.overlayV, amount);
         result.lightU = mix(first.lightU, second.lightU, amount);
         result.lightV = mix(first.lightV, second.lightV, amount);
         Vec3 normal = new Vec3(
            mix((double)first.normalX, (double)second.normalX, amount),
            mix((double)first.normalY, (double)second.normalY, amount),
            mix((double)first.normalZ, (double)second.normalZ, amount)
         );
         if (normal.lengthSqr() > 1.0E-8) {
            normal = normal.normalize();
         }

         result.normalX = (float)normal.x;
         result.normalY = (float)normal.y;
         result.normalZ = (float)normal.z;
         result.hasColor = true;
         return result;
      }

      private static double mix(double first, double second, double amount) {
         return first + (second - first) * amount;
      }

      private static float mix(float first, float second, float amount) {
         return first + (second - first) * amount;
      }

      private static int mix(int first, int second, double amount) {
         return (int)Math.round((double)first + (double)(second - first) * amount);
      }
   }
}
