package net.arna.jcraft.client.rendering.api;

import java.util.function.BiConsumer;

public abstract class DynamicShaderFxInstance {
   private float time = 0.0F;
   private boolean removed;

   public void update(double deltaTime) {
      this.time += (float)(deltaTime / 20.0);
   }

   public abstract void writeDataToBuffer(BiConsumer<Integer, Float> var1);

   public final void remove() {
      this.removed = true;
   }

   public float getTime() {
      return this.time;
   }

   public boolean isRemoved() {
      return this.removed;
   }
}
