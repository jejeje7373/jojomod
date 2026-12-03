package net.arna.jcraft.client.rendering;

import com.mojang.blaze3d.vertex.VertexConsumer;

public class AlphaForcingVertexConsumer implements VertexConsumer {
   private final VertexConsumer delegate;
   private final int alpha;

   public AlphaForcingVertexConsumer(VertexConsumer delegate, int alpha) {
      this.delegate = delegate;
      this.alpha = alpha;
   }

   public VertexConsumer vertex(double x, double y, double z) {
      this.delegate.vertex(x, y, z);
      return this;
   }

   public VertexConsumer color(int red, int green, int blue, int a) {
      this.delegate.color(red, green, blue, this.alpha);
      return this;
   }

   public VertexConsumer uv(float u, float v) {
      this.delegate.uv(u, v);
      return this;
   }

   public VertexConsumer overlayCoords(int u, int v) {
      this.delegate.overlayCoords(u, v);
      return this;
   }

   public VertexConsumer uv2(int u, int v) {
      this.delegate.uv2(u, v);
      return this;
   }

   public VertexConsumer normal(float x, float y, float z) {
      this.delegate.normal(x, y, z);
      return this;
   }

   public void endVertex() {
      this.delegate.endVertex();
   }

   public void defaultColor(int red, int green, int blue, int a) {
      this.delegate.defaultColor(red, green, blue, this.alpha);
   }

   public void unsetDefaultColor() {
      this.delegate.unsetDefaultColor();
   }
}
