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
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteOrder;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public final class ComboOneTrailGpu {
   private static final Identifier ATLAS = BlockClover.id("textures/moves/unreal_sword_combo_one/trail.png");
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Pigment", GpuFormat.RGBA32_FLOAT)
      .addAttribute("PaintUv", GpuFormat.RG32_FLOAT)
      .addAttribute("Brush", GpuFormat.RGB32_FLOAT)
      .addAttribute("Kind", GpuFormat.R32_FLOAT)
      .addAttribute("Fringe", GpuFormat.RG32_FLOAT)
      .build();
   private static final RenderPipeline PAINT = paint(false);
   private static final RenderPipeline EMISSION = paint(true);
   private static final RenderPipeline BLUR = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/combo_one_blur"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(BlockClover.id("post/move_vfx_blur"))
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("VfxSource").withUniform("VfxBlur", UniformType.UNIFORM_BUFFER).build())
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA16_FLOAT, 15))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   private static final RenderPipeline ADD = add("pipeline/combo_one_glow", 0.7F);
   private static final RenderPipeline ADD_FIRST_PERSON = add("pipeline/combo_one_glow_first_person", 0.36F);
   private static final Vector4f BLACK = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
   private static final float[][] OFFSETS = new float[][]{{0.0F, 0.0F}, {1.0F, 0.0F}, {0.0F, 1.0F}, {2.2F, 0.0F}, {0.0F, 2.2F}};
   private static final long IDLE_NANOS = 90000000000L;
   private static MappableRingBuffer vertices;
   private static MappableRingBuffer matrices;
   private static MappableRingBuffer steps;
   private static TextureTarget mask;
   private static TextureTarget ping;
   private static TextureTarget pong;
   private static int vertexCapacity;
   private static int stride;
   private static long idleSince = Long.MIN_VALUE;

   private ComboOneTrailGpu() {
   }

   private static RenderPipeline paint(boolean glow) {
      Builder builder = RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id(glow ? "pipeline/combo_one_emission" : "pipeline/combo_one_paint"))
         .withVertexShader(BlockClover.id("core/combo_one_paint"))
         .withFragmentShader(BlockClover.id("core/combo_one_paint"))
         .withBindGroupLayout(BindGroupLayout.builder().withSampler("PaintAtlas").withUniform("SwordView", UniformType.UNIFORM_BUFFER).build())
         .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), glow ? GpuFormat.RGBA16_FLOAT : GpuFormat.RGBA8_UNORM, 7))
         .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
         .withCull(true)
         .withVertexBinding(0, FORMAT)
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
      if (glow) {
         builder.withShaderDefine("EMISSION");
      }

      return builder.build();
   }

   private static RenderPipeline add(String location, float strength) {
      return RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id(location))
         .withVertexShader("core/screenquad")
         .withFragmentShader(BlockClover.id("post/combo_one_glow"))
         .withShaderDefine("GLOW_STRENGTH", strength)
         .withBindGroupLayout(BindGroupLayout.builder().withSampler("InkLight").build())
         .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.ADDITIVE), GpuFormat.RGBA8_UNORM, 7))
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
         .build();
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> {
         e.registerPipeline(PAINT);
         e.registerPipeline(EMISSION);
         e.registerPipeline(BLUR);
         e.registerPipeline(ADD);
         e.registerPipeline(ADD_FIRST_PERSON);
         CloverAstaStrainAura.register(e);
      });
   }

   static boolean draw(AfterLevel event, float[] data, int count, @Nullable ComboOneTrailRenderer.PassProbe probe) {
      CloverAstaStrainAura.startPaint();
      if (count == 0 && !CloverAstaStrainAura.visible()) {
         if (matrices != null) {
            long now = System.nanoTime();
            if (idleSince == Long.MIN_VALUE) {
               idleSince = now;
            } else if (now - idleSince >= 90000000000L) {
               clear();
            }
         }

         return false;
      } else {
         idleSince = Long.MIN_VALUE;
         Minecraft mc = Minecraft.getInstance();
         RenderTarget main = mc.gameRenderer.mainRenderTarget();
         if (main.width >= 2 && main.height >= 2 && main.getDepthTextureView() != null && main.getColorTextureView() != null) {
            GpuTextureView atlas = mc.getTextureManager().getTexture(ATLAS).getTextureView();
            if (count > 0 && (vertices == null || vertexCapacity < count)) {
               if (vertices != null) {
                  vertices.close();
               }

               vertexCapacity = Integer.highestOneBit(Math.max(2, count - 1)) << 1;
               vertices = new MappableRingBuffer(() -> "Greatsword ink vertices", 34, vertexCapacity * FORMAT.getVertexSize());
            }

            if (matrices == null) {
               matrices = new MappableRingBuffer(() -> "Greatsword camera", 130, 128);
               stride = Math.max(16, RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment());
               steps = new MappableRingBuffer(() -> "Greatsword glow radii", 130, stride * OFFSETS.length);
            }

            if (mask == null || mask.width != main.width || mask.height != main.height) {
               releaseTargets();
               mask = new TextureTarget("Greatsword emission", main.width, main.height, false, GpuFormat.RGBA16_FLOAT);
               ping = new TextureTarget("Greatsword glow A", main.width / 2, main.height / 2, false, GpuFormat.RGBA16_FLOAT);
               pong = new TextureTarget("Greatsword glow B", ping.width, ping.height, false, GpuFormat.RGBA16_FLOAT);
            }

            CloverAstaStrainAura.upload();
            if (count > 0) {
               MappedView mapped = vertices.currentBuffer().map(false, true);

               try {
                  mapped.data().order(ByteOrder.nativeOrder()).asFloatBuffer().put(data, 0, count * FORMAT.getVertexSize() / 4);
               } catch (Throwable var23) {
                  if (mapped != null) {
                     try {
                        mapped.close();
                     } catch (Throwable var19) {
                        var23.addSuppressed(var19);
                     }
                  }

                  throw var23;
               }

               if (mapped != null) {
                  mapped.close();
               }
            }

            MappedView mapped = matrices.currentBuffer().map(false, true);

            try {
               Std140Builder.intoBuffer(mapped.data()).putMat4f(CloverBookViewProjection.worldProjection()).putMat4f(event.getModelViewMatrix());
            } catch (Throwable var22) {
               if (mapped != null) {
                  try {
                     mapped.close();
                  } catch (Throwable var18) {
                     var22.addSuppressed(var18);
                  }
               }

               throw var22;
            }

            if (mapped != null) {
               mapped.close();
            }

            mapped = steps.currentBuffer().map(false, true);

            try {
               for (int i = 0; i < OFFSETS.length; i++) {
                  Std140Builder.intoBuffer(mapped.data().position(i * stride)).putVec4(OFFSETS[i][0] / ping.width, OFFSETS[i][1] / ping.height, 0.0F, 0.0F);
               }
            } catch (Throwable var24) {
               if (mapped != null) {
                  try {
                     mapped.close();
                  } catch (Throwable var17) {
                     var24.addSuppressed(var17);
                  }
               }

               throw var24;
            }

            if (mapped != null) {
               mapped.close();
            }

            if (probe != null) {
               probe.before();
            }

            paint(main, main, atlas, count, false);
            if (probe != null) {
               probe.afterPaint();
            }

            paint(mask, main, atlas, count, true);
            RenderTarget source = mask;
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

            for (int i = 0; i < OFFSETS.length; i++) {
               RenderTarget dest = (i & 1) == 0 ? ping : pong;
               RenderPass pass = encoder.createRenderPass(() -> "Greatsword blur", dest.getColorTextureView(), Optional.empty());

               try {
                  pass.setPipeline(BLUR);
                  pass.setUniform("VfxBlur", steps.currentBuffer().slice((long)i * stride, 16L));
                  pass.bindTexture("VfxSource", source.getColorTextureView(), linear);
                  pass.draw(3, 1, 0, 0);
               } catch (Throwable var21) {
                  if (pass != null) {
                     try {
                        pass.close();
                     } catch (Throwable var16) {
                        var21.addSuppressed(var16);
                     }
                  }

                  throw var21;
               }

               if (pass != null) {
                  pass.close();
               }

               source = dest;
            }

            RenderPipeline glow = mc.options.getCameraType().isFirstPerson() ? ADD_FIRST_PERSON : ADD;
            RenderPass pass = encoder.createRenderPass(() -> "Greatsword glow", main.getColorTextureView(), Optional.empty());

            try {
               pass.setPipeline(glow);
               pass.bindTexture("InkLight", source.getColorTextureView(), linear);
               pass.draw(3, 1, 0, 0);
            } catch (Throwable var20) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var15) {
                     var20.addSuppressed(var15);
                  }
               }

               throw var20;
            }

            if (pass != null) {
               pass.close();
            }

            if (count > 0) {
               vertices.rotate();
            }

            matrices.rotate();
            steps.rotate();
            CloverAstaStrainAura.finishPaint();
            if (probe != null) {
               probe.afterGlow(glow);
            }

            return true;
         } else {
            return false;
         }
      }
   }

   private static void paint(RenderTarget dest, RenderTarget scene, GpuTextureView atlas, int count, boolean emission) {
      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
      Optional<Vector4fc> clear = emission ? Optional.of(BLACK) : Optional.empty();
      if (count > 0) {
         RenderPass pass = encoder.createRenderPass(
            () -> "Greatsword paint", dest.getColorTextureView(), clear, scene.getDepthTextureView(), OptionalDouble.empty()
         );

         try {
            pass.setPipeline(emission ? EMISSION : PAINT);
            pass.setVertexBuffer(0, vertices.currentBuffer().slice());
            pass.setUniform("SwordView", matrices.currentBuffer());
            pass.bindTexture("PaintAtlas", atlas, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.draw(count, 1, 0, 0);
         } catch (Throwable var13) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var11) {
                  var13.addSuppressed(var11);
               }
            }

            throw var13;
         }

         if (pass != null) {
            pass.close();
         }

         clear = Optional.empty();
      }

      if (CloverAstaStrainAura.visible()) {
         RenderPass pass = encoder.createRenderPass(
            () -> "Demon-Slayer strain aura", dest.getColorTextureView(), clear, scene.getDepthTextureView(), OptionalDouble.empty()
         );

         try {
            CloverAstaStrainAura.draw(pass, matrices.currentBuffer(), emission);
         } catch (Throwable var12) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var10) {
                  var12.addSuppressed(var10);
               }
            }

            throw var12;
         }

         if (pass != null) {
            pass.close();
         }
      }
   }

   private static void releaseTargets() {
      if (mask != null) {
         mask.destroyBuffers();
      }

      if (ping != null) {
         ping.destroyBuffers();
      }

      if (pong != null) {
         pong.destroyBuffers();
      }

      pong = null;
      ping = null;
      mask = null;
   }

   public static void clear() {
      releaseTargets();
      CloverAstaStrainAura.clear();
      if (vertices != null) {
         vertices.close();
      }

      if (matrices != null) {
         matrices.close();
      }

      if (steps != null) {
         steps.close();
      }

      steps = null;
      matrices = null;
      vertices = null;
      vertexCapacity = 0;
      idleSince = Long.MIN_VALUE;
   }
}
