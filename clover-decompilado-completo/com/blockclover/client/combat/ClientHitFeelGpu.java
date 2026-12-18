package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.GpuBufferSlice.MappedView;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;

final class ClientHitFeelGpu {
   static final int STRIDE = 10;
   static final int BOX_VERTS = 36;
   private static final int MAX_VERTS = 147456;
   private static final int WARM_VERTS = 32768;
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Tint", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Disc", GpuFormat.RGB32_FLOAT)
      .build();
   private static final RenderPipeline VOXELS = pipeline("voxels", null, Optional.empty(), true);
   private static final RenderPipeline SOFT = pipeline("soft", "SOFT", Optional.of(BlendFunction.ADDITIVE), false);
   private static final RenderPipeline SCREEN = pipeline("screen", "SCREEN", Optional.of(BlendFunction.TRANSLUCENT), false);
   private static final byte[] CUBE = new byte[]{
      1,
      -1,
      -1,
      1,
      1,
      -1,
      1,
      1,
      1,
      1,
      -1,
      -1,
      1,
      1,
      1,
      1,
      -1,
      1,
      -1,
      -1,
      -1,
      -1,
      1,
      1,
      -1,
      1,
      -1,
      -1,
      -1,
      -1,
      -1,
      -1,
      1,
      -1,
      1,
      1,
      -1,
      1,
      -1,
      -1,
      1,
      1,
      1,
      1,
      1,
      -1,
      1,
      -1,
      1,
      1,
      1,
      1,
      1,
      -1,
      -1,
      -1,
      -1,
      1,
      -1,
      1,
      -1,
      -1,
      1,
      -1,
      -1,
      -1,
      1,
      -1,
      -1,
      1,
      -1,
      1,
      -1,
      -1,
      1,
      1,
      -1,
      1,
      1,
      1,
      1,
      -1,
      -1,
      1,
      1,
      1,
      1,
      -1,
      1,
      1,
      -1,
      -1,
      -1,
      1,
      1,
      -1,
      1,
      -1,
      -1,
      -1,
      -1,
      -1,
      -1,
      1,
      -1,
      1,
      1,
      -1
   };
   private static final float[] SHADE = new float[]{0.92F, 0.8F, 1.0F, 0.72F, 0.86F, 0.86F};
   private static float[] data = new float[0];
   private static int at;
   private static MappableRingBuffer vertices;
   private static MappableRingBuffer matrices;
   private static int capacity;

   private ClientHitFeelGpu() {
   }

   private static RenderPipeline pipeline(String name, String define, Optional<BlendFunction> blend, boolean solid) {
      Builder b = RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id("pipeline/hit_feel_" + name))
         .withVertexShader(BlockClover.id("core/hit_feel"))
         .withFragmentShader(BlockClover.id("core/hit_feel"))
         .withBindGroupLayout(BindGroupLayout.builder().withUniform("HitFeelView", UniformType.UNIFORM_BUFFER).build())
         .withColorTargetState(new ColorTargetState(blend, GpuFormat.RGBA8_UNORM, 7))
         .withCull(solid)
         .withVertexBinding(0, FORMAT)
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
      if (!"SCREEN".equals(define)) {
         b.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, solid));
      }

      if (define != null) {
         b.withShaderDefine(define);
      }

      return b.build();
   }

   static void register(IEventBus modBus) {
      modBus.addListener(e -> {
         e.registerPipeline(VOXELS);
         e.registerPipeline(SOFT);
         e.registerPipeline(SCREEN);
      });
   }

   static void begin() {
      at = 0;
   }

   static int count() {
      return at / 10;
   }

   private static boolean room(int verts) {
      int need = at + verts * 10;
      if (need > 1474560) {
         return false;
      } else {
         if (need > data.length) {
            data = Arrays.copyOf(data, Math.max(need, data.length * 2));
         }

         return true;
      }
   }

   private static void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, float w) {
      float[] d = data;
      int i = at;
      d[i] = x;
      d[i + 1] = y;
      d[i + 2] = z;
      d[i + 3] = r;
      d[i + 4] = g;
      d[i + 5] = b;
      d[i + 6] = a;
      d[i + 7] = u;
      d[i + 8] = v;
      d[i + 9] = w;
      at = i + 10;
   }

   static void voxel(float x, float y, float z, float half, float grow, float[] rgb, float[] ink) {
      if (room(72)) {
         float h = half + grow;

         for (int i = 0; i < 108; i += 9) {
            vertex(x + CUBE[i] * h, y + CUBE[i + 1] * h, z + CUBE[i + 2] * h, ink[0], ink[1], ink[2], 1.0F, 0.0F, 0.0F, 0.0F);
            vertex(x + CUBE[i + 6] * h, y + CUBE[i + 7] * h, z + CUBE[i + 8] * h, ink[0], ink[1], ink[2], 1.0F, 0.0F, 0.0F, 0.0F);
            vertex(x + CUBE[i + 3] * h, y + CUBE[i + 4] * h, z + CUBE[i + 5] * h, ink[0], ink[1], ink[2], 1.0F, 0.0F, 0.0F, 0.0F);
         }

         for (int i = 0; i < 108; i += 3) {
            float s = SHADE[i / 18];
            vertex(x + CUBE[i] * half, y + CUBE[i + 1] * half, z + CUBE[i + 2] * half, rgb[0] * s, rgb[1] * s, rgb[2] * s, 1.0F, 0.0F, 0.0F, 0.0F);
         }
      }
   }

   static void soft(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz, float[] rgb, float k) {
      quad(
         x - ax - bx,
         y - ay - by,
         z - az - bz,
         x + ax - bx,
         y + ay - by,
         z + az - bz,
         x + ax + bx,
         y + ay + by,
         z + az + bz,
         x - ax + bx,
         y - ay + by,
         z - az + bz,
         rgb,
         k,
         0.0F
      );
   }

   static void quad(
      float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, float[] rgb, float a, float w
   ) {
      if (room(6)) {
         vertex(x0, y0, z0, rgb[0], rgb[1], rgb[2], a, -1.0F, -1.0F, w);
         vertex(x1, y1, z1, rgb[0], rgb[1], rgb[2], a, 1.0F, -1.0F, w);
         vertex(x2, y2, z2, rgb[0], rgb[1], rgb[2], a, 1.0F, 1.0F, w);
         vertex(x0, y0, z0, rgb[0], rgb[1], rgb[2], a, -1.0F, -1.0F, w);
         vertex(x2, y2, z2, rgb[0], rgb[1], rgb[2], a, 1.0F, 1.0F, w);
         vertex(x3, y3, z3, rgb[0], rgb[1], rgb[2], a, -1.0F, 1.0F, w);
      }
   }

   static boolean flat(float x, float y, float z, float[] rgb, float a) {
      if (!room(1)) {
         return false;
      } else {
         vertex(x, y, z, rgb[0], rgb[1], rgb[2], a, 0.0F, 0.0F, -1.0F);
         return true;
      }
   }

   static void draw(AfterLevel event, int voxels, int soft, int screen) {
      int count = voxels + soft + screen;
      RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
      if (count != 0 && main.width >= 2 && main.height >= 2 && main.getDepthTextureView() != null && main.getColorTextureView() != null) {
         if (vertices == null || capacity < count) {
            if (vertices != null) {
               vertices.close();
            }

            capacity = Math.max(32768, Integer.highestOneBit(Math.max(2, count - 1)) << 1);
            vertices = new MappableRingBuffer(() -> "Hit feel vertices", 34, capacity * FORMAT.getVertexSize());
         }

         if (matrices == null) {
            matrices = new MappableRingBuffer(() -> "Hit feel camera", 130, 128);
         }

         MappedView mapped = vertices.currentBuffer().map(false, true);

         try {
            mapped.data().order(ByteOrder.nativeOrder()).asFloatBuffer().put(data, 0, count * 10);
         } catch (Throwable var16) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var13) {
                  var16.addSuppressed(var13);
               }
            }

            throw var16;
         }

         if (mapped != null) {
            mapped.close();
         }

         mapped = matrices.currentBuffer().map(false, true);

         try {
            Std140Builder.intoBuffer(mapped.data()).putMat4f(CloverBookViewProjection.worldProjection()).putMat4f(event.getModelViewMatrix());
         } catch (Throwable var15) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var12) {
                  var15.addSuppressed(var12);
               }
            }

            throw var15;
         }

         if (mapped != null) {
            mapped.close();
         }

         CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
         if (voxels + soft > 0) {
            RenderPass pass = encoder.createRenderPass(
               () -> "Hit feel burst", main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty()
            );

            try {
               pass.setVertexBuffer(0, vertices.currentBuffer().slice());
               if (voxels > 0) {
                  pass.setPipeline(VOXELS);
                  pass.setUniform("HitFeelView", matrices.currentBuffer());
                  pass.draw(voxels, 1, 0, 0);
               }

               if (soft > 0) {
                  pass.setPipeline(SOFT);
                  pass.setUniform("HitFeelView", matrices.currentBuffer());
                  pass.draw(soft, 1, voxels, 0);
               }
            } catch (Throwable var17) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var11) {
                     var17.addSuppressed(var11);
                  }
               }

               throw var17;
            }

            if (pass != null) {
               pass.close();
            }
         }

         if (screen > 0) {
            RenderPass pass = encoder.createRenderPass(() -> "Hit feel impact frame", main.getColorTextureView(), Optional.empty());

            try {
               pass.setPipeline(SCREEN);
               pass.setVertexBuffer(0, vertices.currentBuffer().slice());
               pass.setUniform("HitFeelView", matrices.currentBuffer());
               pass.draw(screen, 1, voxels + soft, 0);
            } catch (Throwable var14) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var10) {
                     var14.addSuppressed(var10);
                  }
               }

               throw var14;
            }

            if (pass != null) {
               pass.close();
            }
         }

         vertices.rotate();
         matrices.rotate();
      }
   }

   static boolean ready() {
      return vertices != null;
   }

   static void warm(AfterLevel event) {
      if (data.length < 327680) {
         data = new float[327680];
      }

      begin();
      float[] none = new float[3];

      for (int i = 0; i < 9; i++) {
         flat(0.0F, 0.0F, 0.0F, none, 0.0F);
      }

      draw(event, 3, 3, 3);
      begin();
   }

   static void clear() {
      if (vertices != null) {
         vertices.close();
      }

      if (matrices != null) {
         matrices.close();
      }

      matrices = null;
      vertices = null;
      capacity = 0;
   }
}
