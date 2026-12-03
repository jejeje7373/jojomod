package net.arna.jcraft.client.rendering.post;

import java.util.function.BiConsumer;
import net.arna.jcraft.client.rendering.api.DynamicShaderFxInstance;
import org.joml.Vector3f;

public class TimestopShaderFX extends DynamicShaderFxInstance {
   public Vector3f center;
   public float virtualRadius = 0.0F;

   public TimestopShaderFX(Vector3f center) {
      this.center = center;
   }

   @Override
   public void writeDataToBuffer(BiConsumer<Integer, Float> writer) {
      writer.accept(0, this.center.x());
      writer.accept(1, this.center.y());
      writer.accept(2, this.center.z());
      writer.accept(3, this.virtualRadius);
   }
}
