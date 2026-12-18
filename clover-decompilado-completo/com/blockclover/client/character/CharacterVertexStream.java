package com.blockclover.client.character;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.nio.ByteOrder;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class CharacterVertexStream {
   private static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
   private static final int STRIDE = 36;
   private static long written;
   static boolean reference;

   private CharacterVertexStream() {
   }

   public static long written() {
      return written;
   }

   public static void referenceForQa(boolean enabled) {
      reference = enabled;
   }

   static boolean write(VertexConsumer out, int[] indices, float[] posed, float[] uv, @Nullable float[] cornerV, int color, int overlay, int light) {
      if (!reference
         && LITTLE_ENDIAN
         && out.getClass() == BufferBuilder.class
         && !CharacterOutline.packInUse()
         && out instanceof CharacterVertexStream.Reservation buffer) {
         long dst = buffer.blockclover$reserveEntityQuads(indices.length);
         if (dst == 0L) {
            return false;
         } else {
            int rgba = ARGB.toABGR(color);

            for (int i = 0; i < indices.length; dst += 36L) {
               int index = indices[i];
               int b = index * 6;
               MemoryUtil.memPutFloat(dst, posed[b]);
               MemoryUtil.memPutFloat(dst + 4L, posed[b + 1]);
               MemoryUtil.memPutFloat(dst + 8L, posed[b + 2]);
               MemoryUtil.memPutInt(dst + 12L, rgba);
               MemoryUtil.memPutFloat(dst + 16L, cornerV == null ? uv[index * 2] : uv[i]);
               MemoryUtil.memPutFloat(dst + 20L, cornerV == null ? uv[index * 2 + 1] : cornerV[i]);
               MemoryUtil.memPutInt(dst + 24L, overlay);
               MemoryUtil.memPutInt(dst + 28L, light);
               MemoryUtil.memPutInt(dst + 32L, normal(posed[b + 3]) | normal(posed[b + 4]) << 8 | normal(posed[b + 5]) << 16);
               i++;
            }

            written += indices.length;
            return true;
         }
      } else {
         return false;
      }
   }

   private static int normal(float value) {
      return (int)(Mth.clamp(value, -1.0F, 1.0F) * 127.0F) & 0xFF;
   }

   public interface Reservation {
      long blockclover$reserveEntityQuads(int var1);
   }
}
