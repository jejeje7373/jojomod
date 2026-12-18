package com.blockclover.client.magic.vfx;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverMoveDef;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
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
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class CloverVfxHalo {
   public static final CloverVfxHalo INSTANCE = new CloverVfxHalo();
   static final long IDLE_NANOS = 90000000000L;
   private static final Vector4f BLACK = new Vector4f(0.0F, 0.0F, 0.0F, 1.0F);
   private static final int SLOTS = 5;
   private static final BindGroupLayout MASK_LAYOUT = BindGroupLayout.builder()
      .withUniform("CloverVfx", UniformType.UNIFORM_BUFFER)
      .withSampler("VfxSheet")
      .build();
   private static final DepthStencilState TEST_ONLY = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false);
   public static final RenderPipeline MASK = mask("halo_mask", Optional.empty(), false);
   public static final RenderPipeline MASK_BLEND = mask("halo_mask_blend", Optional.of(BlendFunction.TRANSLUCENT), true);
   public static final RenderPipeline MASK_ADD = mask("halo_mask_add", Optional.of(BlendFunction.LIGHTNING), true);
   private static final RenderPipeline BLUR = post(
      "halo_blur",
      "halo_blur",
      Optional.empty(),
      15,
      null,
      BindGroupLayout.builder().withSampler("HaloSource").withUniform("HaloBlur", UniformType.UNIFORM_BUFFER).build()
   );
   private static final RenderPipeline OVER = post(
      "halo_over",
      "halo_over",
      Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA),
      7,
      null,
      BindGroupLayout.builder()
         .withSampler("HaloNear")
         .withSampler("HaloWide")
         .withSampler("HaloCore")
         .withUniform("HaloOver", UniformType.UNIFORM_BUFFER)
         .build()
   );
   private static final RenderPipeline HIDE = post(
      "halo_hide", "halo_hide", Optional.empty(), 15, null, BindGroupLayout.builder().withSampler("HaloDepth").build()
   );
   private static final RenderPipeline DIM = post(
      "halo_dim",
      "halo_dim",
      Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA),
      7,
      null,
      BindGroupLayout.builder().withUniform("HaloDim", UniformType.UNIFORM_BUFFER).build()
   );
   private static final RenderPipeline DIM_HAND = post(
      "halo_dim_hand",
      "halo_dim",
      Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA),
      7,
      "HAND",
      BindGroupLayout.builder().withSampler("HaloDepth").withUniform("HaloDim", UniformType.UNIFORM_BUFFER).build()
   );
   @Nullable
   private TextureTarget coverage;
   private final TextureTarget[] levels = new TextureTarget[4];
   @Nullable
   private MappableRingBuffer steps;
   @Nullable
   private MappableRingBuffer dimBuffer;
   private int stride;
   private long idleSince = Long.MIN_VALUE;
   private boolean active;
   private boolean dimmed;
   @Nullable
   private CloverMoveDef.Halo halo;
   private double projY;
   private double distance;
   @Nullable
   private Runnable handPrepare;
   @Nullable
   private Consumer<RenderPass> hand;
   private long frames;

   private CloverVfxHalo() {
   }

   private static RenderPipeline mask(String name, Optional<BlendFunction> blend, boolean blended) {
      Builder b = RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id("pipeline/" + name))
         .withVertexShader(BlockClover.id("core/move_vfx"))
         .withFragmentShader(BlockClover.id("core/halo_mask"))
         .withBindGroupLayout(MASK_LAYOUT)
         .withColorTargetState(new ColorTargetState(blend, GpuFormat.RGBA8_UNORM, 15))
         .withDepthStencilState(TEST_ONLY)
         .withCull(false)
         .withVertexBinding(0, CloverVfxPipelines.FORMAT)
         .withPrimitiveTopology(PrimitiveTopology.QUADS);
      if (blended) {
         b.withShaderDefine("HALO_BLEND");
      }

      return b.build();
   }

   private static RenderPipeline post(String name, String shader, Optional<BlendFunction> blend, int writeMask, @Nullable String define, BindGroupLayout layout) {
      Builder b = RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id("pipeline/" + name))
         .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
         .withFragmentShader(BlockClover.id("post/" + shader))
         .withBindGroupLayout(layout)
         .withColorTargetState(new ColorTargetState(blend, GpuFormat.RGBA8_UNORM, writeMask))
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
      if (define != null) {
         b.withShaderDefine(define);
      }

      return b.build();
   }

   public static void register(RegisterRenderPipelinesEvent event) {
      for (RenderPipeline p : new RenderPipeline[]{MASK, MASK_BLEND, MASK_ADD, BLUR, OVER, HIDE, DIM, DIM_HAND}) {
         event.registerPipeline(p);
      }
   }

   private static RenderTarget main() {
      return Minecraft.getInstance().gameRenderer.mainRenderTarget();
   }

   public void dim(double intensity, double falloffNear, double falloffFar, Vec3 anchor, boolean awakening) {
      if (!this.dimmed) {
         Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
         double k = CloverHaloRules.dimWeight(intensity, falloffNear, falloffFar, cam.distanceTo(anchor));
         RenderTarget main = main();
         if (!(k <= 0.0) && main.getColorTextureView() != null) {
            if (this.dimBuffer == null) {
               this.dimBuffer = new MappableRingBuffer(() -> "Block Clover halo dim", 130, 16);
            }

            MappedView view = this.dimBuffer.currentBuffer().map(false, true);

            try {
               float f = (float)k;
               Std140Builder.intoBuffer(view.data())
                  .putVec4(
                     f * (awakening ? 0.42F : 0.04F), f * (awakening ? 0.34F : 0.12F), f * (awakening ? 0.22F : 0.08F), (float)CloverHaloRules.dimAlpha(k)
                  );
            } catch (Throwable var19) {
               if (view != null) {
                  try {
                     view.close();
                  } catch (Throwable var17) {
                     var19.addSuppressed(var17);
                  }
               }

               throw var19;
            }

            if (view != null) {
               view.close();
            }

            RenderPass pass = RenderSystem.getDevice()
               .createCommandEncoder()
               .createRenderPass(() -> "Block Clover dim", main.getColorTextureView(), Optional.empty());

            try {
               pass.setPipeline(DIM);
               pass.setUniform("HaloDim", this.dimBuffer.currentBuffer());
               pass.draw(3, 1, 0, 0);
            } catch (Throwable var18) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var16) {
                     var18.addSuppressed(var16);
                  }
               }

               throw var18;
            }

            if (pass != null) {
               pass.close();
            }

            this.dimmed = true;
         }
      }
   }

   public boolean begin(CloverMoveDef.Halo halo, double projY, double distance) {
      RenderTarget main = main();
      int w = main.width;
      int h = main.height;
      if (halo != null && w >= 4 && h >= 4 && main.getDepthTextureView() != null && Double.isFinite(projY) && Double.isFinite(distance)) {
         if (this.coverage == null || this.coverage.width != w || this.coverage.height != h) {
            this.freeTargets();
            this.coverage = new TextureTarget("Block Clover halo coverage", w, h, false, GpuFormat.RGBA8_UNORM);

            for (int i = 0; i < 4; i++) {
               int s = i < 2 ? 2 : 4;
               this.levels[i] = new TextureTarget("Block Clover halo blur " + i, Math.max(1, w / s), Math.max(1, h / s), false, GpuFormat.RGBA8_UNORM);
            }
         }

         RenderSystem.getDevice().createCommandEncoder().clearColorTexture(this.coverage.getColorTexture(), BLACK);
         this.halo = halo;
         this.projY = projY;
         this.distance = distance;
         this.active = true;
         this.idleSince = Long.MIN_VALUE;
         return true;
      } else {
         return false;
      }
   }

   public void coverage(Consumer<RenderPass> drawer) {
      if (this.active) {
         this.coveragePass(drawer, "Block Clover halo coverage");
      }
   }

   public void handCoverage(@Nullable Consumer<RenderPass> drawer) {
      this.handCoverage(null, drawer);
   }

   public void handCoverage(@Nullable Runnable prepare, @Nullable Consumer<RenderPass> drawer) {
      this.handPrepare = prepare;
      this.hand = drawer;
   }

   private void coveragePass(Consumer<RenderPass> drawer, String label) {
      RenderTarget main = main();
      RenderPass pass = RenderSystem.getDevice()
         .createCommandEncoder()
         .createRenderPass(() -> label, this.coverage.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty());

      try {
         drawer.accept(pass);
      } catch (Throwable var8) {
         if (pass != null) {
            try {
               pass.close();
            } catch (Throwable var7) {
               var8.addSuppressed(var7);
            }
         }

         throw var8;
      }

      if (pass != null) {
         pass.close();
      }
   }

   public void afterHand() {
      Runnable handPrep = this.handPrepare;
      Consumer<RenderPass> handDrawer = this.hand;
      boolean dimHand = this.dimmed;
      this.handPrepare = null;
      this.hand = null;
      this.dimmed = false;
      if (!this.active) {
         if (!dimHand && this.coverage != null) {
            long now = System.nanoTime();
            if (this.idleSince == Long.MIN_VALUE) {
               this.idleSince = now;
            } else if (now - this.idleSince >= 90000000000L) {
               this.free();
            }
         }

         if (!dimHand) {
            return;
         }
      }

      RenderTarget main = main();
      boolean firstPerson = Minecraft.getInstance().options.getCameraType().isFirstPerson();
      GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
      if (dimHand && firstPerson && this.dimBuffer != null && main.getDepthTextureView() != null) {
         RenderPass pass = encoder.createRenderPass(() -> "Block Clover dim hand", main.getColorTextureView(), Optional.empty());

         try {
            pass.setPipeline(DIM_HAND);
            pass.bindTexture("HaloDepth", main.getDepthTextureView(), nearest);
            pass.setUniform("HaloDim", this.dimBuffer.currentBuffer());
            pass.draw(3, 1, 0, 0);
         } catch (Throwable var14) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var12) {
                  var14.addSuppressed(var12);
               }
            }

            throw var14;
         }

         if (pass != null) {
            pass.close();
         }
      }

      if (this.dimBuffer != null && dimHand) {
         this.dimBuffer.rotate();
      }

      if (this.active) {
         this.active = false;
         if (this.coverage != null && main.width == this.coverage.width && main.height == this.coverage.height && main.getDepthTextureView() != null) {
            if (firstPerson) {
               RenderPass pass = encoder.createRenderPass(() -> "Block Clover halo hand hide", this.coverage.getColorTextureView(), Optional.empty());

               try {
                  pass.setPipeline(HIDE);
                  pass.bindTexture("HaloDepth", main.getDepthTextureView(), nearest);
                  pass.draw(3, 1, 0, 0);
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

               if (handDrawer != null) {
                  if (handPrep != null) {
                     handPrep.run();
                  }

                  this.coveragePass(handDrawer, "Block Clover halo hand coverage");
               }
            }

            this.composite(main);
            this.frames++;
         }
      }
   }

   private void composite(RenderTarget main) {
      CloverMoveDef.Halo cfg = this.halo;
      int w = main.width;
      int h = main.height;
      CloverHaloRules.Sizes s = CloverHaloRules.sizes(cfg.radius(), cfg.rim() == null ? 0.0 : cfg.rim().width(), h, this.projY, this.distance);
      if (this.steps == null) {
         this.stride = Math.max(64, RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment());
         this.steps = new MappableRingBuffer(() -> "Block Clover halo uniforms", 130, this.stride * 5);
      }

      GpuBuffer buffer = this.steps.currentBuffer();
      MappedView view = buffer.map(false, true);

      try {
         for (int i = 0; i < 4; i++) {
            double sigma = i < 2 ? s.sigma() : 3.0 * s.sigma();
            Std140Builder.intoBuffer(view.data().position(i * this.stride))
               .putVec4(i % 2 == 0 ? (float)(sigma / w) : 0.0F, i % 2 == 1 ? (float)(sigma / h) : 0.0F, 0.0F, 0.0F);
         }

         int tint = cfg.tint();
         int rim = cfg.rim() == null ? 0 : cfg.rim().tint();
         Std140Builder.intoBuffer(view.data().position(4 * this.stride))
            .putVec4(r(tint), g(tint), b(tint), (float)cfg.strength())
            .putVec4(r(rim), g(rim), b(rim), 0.0F)
            .putVec4((float)(s.rim() / w), (float)(s.rim() / h), 0.0F, 0.0F);
      } catch (Throwable var18) {
         if (view != null) {
            try {
               view.close();
            } catch (Throwable var16) {
               var18.addSuppressed(var16);
            }
         }

         throw var18;
      }

      if (view != null) {
         view.close();
      }

      GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
      TextureTarget nearA = this.levels[0];
      TextureTarget nearB = this.levels[1];
      TextureTarget wideA = this.levels[2];
      TextureTarget wideB = this.levels[3];
      this.blur(this.coverage, nearB, buffer, 0, linear);
      this.blur(nearB, nearA, buffer, 1, linear);
      this.blur(nearA, wideB, buffer, 2, linear);
      this.blur(wideB, wideA, buffer, 3, linear);
      RenderPass pass = RenderSystem.getDevice()
         .createCommandEncoder()
         .createRenderPass(() -> "Block Clover halo", main.getColorTextureView(), Optional.empty());

      try {
         pass.setPipeline(OVER);
         pass.bindTexture("HaloNear", nearA.getColorTextureView(), linear);
         pass.bindTexture("HaloWide", wideA.getColorTextureView(), linear);
         pass.bindTexture("HaloCore", this.coverage.getColorTextureView(), linear);
         pass.setUniform("HaloOver", buffer.slice(4L * this.stride, 48L));
         pass.draw(3, 1, 0, 0);
      } catch (Throwable var17) {
         if (pass != null) {
            try {
               pass.close();
            } catch (Throwable var15) {
               var17.addSuppressed(var15);
            }
         }

         throw var17;
      }

      if (pass != null) {
         pass.close();
      }

      this.steps.rotate();
   }

   private void blur(TextureTarget from, TextureTarget to, GpuBuffer buffer, int slot, GpuSampler sampler) {
      RenderPass pass = RenderSystem.getDevice()
         .createCommandEncoder()
         .createRenderPass(() -> "Block Clover halo blur", to.getColorTextureView(), Optional.empty());

      try {
         pass.setPipeline(BLUR);
         pass.setUniform("HaloBlur", buffer.slice((long)slot * this.stride, 16L));
         pass.bindTexture("HaloSource", from.getColorTextureView(), sampler);
         pass.draw(3, 1, 0, 0);
      } catch (Throwable var10) {
         if (pass != null) {
            try {
               pass.close();
            } catch (Throwable var9) {
               var10.addSuppressed(var9);
            }
         }

         throw var10;
      }

      if (pass != null) {
         pass.close();
      }
   }

   private static float r(int rgb) {
      return (rgb >> 16 & 0xFF) / 255.0F;
   }

   private static float g(int rgb) {
      return (rgb >> 8 & 0xFF) / 255.0F;
   }

   private static float b(int rgb) {
      return (rgb & 0xFF) / 255.0F;
   }

   public long frames() {
      return this.frames;
   }

   public boolean allocated() {
      return this.coverage != null || this.steps != null || this.dimBuffer != null;
   }

   private void freeTargets() {
      if (this.coverage != null) {
         this.coverage.destroyBuffers();
         this.coverage = null;
      }

      for (int i = 0; i < this.levels.length; i++) {
         if (this.levels[i] != null) {
            this.levels[i].destroyBuffers();
            this.levels[i] = null;
         }
      }
   }

   public void free() {
      this.freeTargets();
      if (this.steps != null) {
         this.steps.close();
         this.steps = null;
      }

      if (this.dimBuffer != null) {
         this.dimBuffer.close();
         this.dimBuffer = null;
      }

      this.active = false;
      this.dimmed = false;
      this.handPrepare = null;
      this.hand = null;
      this.halo = null;
      this.idleSince = Long.MIN_VALUE;
   }
}
