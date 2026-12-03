package net.arna.jcraft.client.util;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;

public class AlphaVertexConsumer implements VertexConsumer {
   private final VertexConsumer delegate;
   private final float alpha;

   public AlphaVertexConsumer(VertexConsumer delegate, float alpha) {
      this.delegate = delegate;
      this.alpha = Mth.clamp(alpha, 0.0F, 1.0F);
   }

   public VertexConsumer vertex(double x, double y, double z) {
      this.delegate.vertex(x, y, z);
      return this;
   }

   public VertexConsumer color(int red, int green, int blue, int alpha) {
      this.delegate.color(red, green, blue, (int)((float)alpha * this.alpha));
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

   public void defaultColor(int red, int green, int blue, int alpha) {
      this.delegate.defaultColor(red, green, blue, (int)((float)alpha * this.alpha));
   }

   public void unsetDefaultColor() {
      this.delegate.unsetDefaultColor();
   }
}
