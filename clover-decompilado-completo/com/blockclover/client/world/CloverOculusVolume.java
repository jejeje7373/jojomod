package com.blockclover.client.world;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverBlocks;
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
import com.mojang.blaze3d.pipeline.BindGroupLayout.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public final class CloverOculusVolume {
   private static final Identifier AURA_TEXTURE = BlockClover.id("textures/effect/oculus_aura.png");
   private static final Identifier APERTURE_TEXTURE = BlockClover.id("textures/effect/oculus_aperture.png");
   private static final Identifier GOLD_TEXTURE = BlockClover.id("textures/block/oculus_light.png");
   private static final int SLICE_COUNT = 128;
   private static final int FRAME_BYTES = 288;
   private static final long TILE_REFRESH_NANOS = 500000000L;
   private static final long MISSING_CHUNK_RETRY_NANOS = 100000000L;
   private static final RenderPipeline HALO = pipeline("oculus_halo", GpuFormat.RGBA8_UNORM, 7, "Halo", "Aperture", "Gold");
   private static final RenderPipeline SHAFTS = pipeline("oculus_rays", GpuFormat.RGBA16_FLOAT, 15, "Aperture");
   private static final RenderPipeline COMPOSITE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/oculus_composite"))
      .withVertexShader("core/screenquad")
      .withFragmentShader("core/blit_screen")
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("InSampler").build())
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   private static final Optional<Vector4fc> CLEAR_AIR = Optional.of(new Vector4f(0.0F, 0.0F, 0.0F, 0.0F));
   @Nullable
   private static TextureTarget shaftTarget;
   @Nullable
   private static MappableRingBuffer frames;
   private static final int[] TILE_ROWS = new int[16];
   @Nullable
   private static ClientLevel tileLevel;
   private static long nextTileSample;

   private CloverOculusVolume() {
   }

   private static RenderPipeline pipeline(String name, GpuFormat format, int writeMask, String... samplers) {
      Identifier shader = BlockClover.id("core/" + name);
      Builder layout = BindGroupLayout.builder().withUniform("CloverOculus", UniformType.UNIFORM_BUFFER);

      for (String sampler : samplers) {
         layout.withSampler(sampler);
      }

      return RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id("pipeline/" + name))
         .withVertexShader(shader)
         .withFragmentShader(shader)
         .withBindGroupLayout(layout.build())
         .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), format, writeMask))
         .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
         .withCull(false)
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
         .build();
   }

   public static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(HALO);
      event.registerPipeline(SHAFTS);
      event.registerPipeline(COMPOSITE);
      CloverOculusMotes.register(event);
   }

   static void draw(
      Minecraft mc, Matrix4fc projection, Matrix4fc modelView, float seconds, float hallFade, boolean halo, boolean rays, boolean motes, CloverOculus.Seal seal
   ) {
      boolean seeSeal = modelView.m10() * modelView.m30() + modelView.m11() * modelView.m31() + modelView.m12() * modelView.m32() > 0.0F;
      boolean seeMotes = motes && hallFade > 0.0F;
      if (seeSeal || rays || seeMotes) {
         RenderTarget target = mc.gameRenderer.mainRenderTarget();
         if (target.getColorTextureView() != null && target.getDepthTextureView() != null) {
            if (seeSeal && mc.level != null) {
               sampleTiles(mc.level, seal.block());
            }

            if (frames == null) {
               frames = new MappableRingBuffer(() -> "Clover tower light frame", 130, 288);
            }

            GpuBuffer frame = frames.currentBuffer();
            MappedView mapped = frame.map(false, true);

            try {
               Std140Builder data = Std140Builder.intoBuffer(mapped.data())
                  .putMat4f(projection)
                  .putMat4f(modelView)
                  .putVec4(seconds, target.width, target.height, hallFade);

               for (int i = 0; i < TILE_ROWS.length; i += 4) {
                  data.putIVec4(TILE_ROWS[i], TILE_ROWS[i + 1], TILE_ROWS[i + 2], TILE_ROWS[i + 3]);
               }

               data.putIVec4(seal.turn() & 3, halo ? 1 : 0, 0, 0);
               data.putVec4(seal.upperLeaf().x(), seal.upperLeaf().y(), seal.bottomScale().x(), seal.bottomScale().y());
               data.putVec4(seal.podium().x(), seal.podium().y(), seal.fadeRange().x(), seal.fadeRange().y());
               data.putVec4(seal.centre().x(), seal.centre().y(), seal.centre().z(), 0.05F);
               data.putVec4(seal.halfSize().x(), seal.halfSize().y(), seal.halfSize().z(), 128.0F);
            } catch (Throwable var28) {
               if (mapped != null) {
                  try {
                     mapped.close();
                  } catch (Throwable var25) {
                     var28.addSuppressed(var25);
                  }
               }

               throw var28;
            }

            if (mapped != null) {
               mapped.close();
            }

            GpuTextureView haloTexture = mc.getTextureManager().getTexture(AURA_TEXTURE).getTextureView();
            GpuTextureView aperture = mc.getTextureManager().getTexture(APERTURE_TEXTURE).getTextureView();
            GpuTextureView gold = mc.getTextureManager().getTexture(GOLD_TEXTURE).getTextureView();
            GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            if (seeMotes) {
               CloverOculusMotes.prepare(mc);
            }

            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            GpuTextureView shafts = null;
            if (rays) {
               if (shaftTarget == null) {
                  shaftTarget = new TextureTarget("Clover tower shafts", target.width, target.height, false, GpuFormat.RGBA16_FLOAT);
               } else if (shaftTarget.width != target.width || shaftTarget.height != target.height) {
                  shaftTarget.resize(target.width, target.height);
               }

               shafts = shaftTarget.getColorTextureView();
               RenderPass air = encoder.createRenderPass(() -> "Clover tower air", shafts, CLEAR_AIR, target.getDepthTextureView(), OptionalDouble.empty());

               try {
                  air.setPipeline(SHAFTS);
                  air.setUniform("CloverOculus", frame);
                  air.bindTexture("Aperture", aperture, linear);
                  air.draw(768, 1, 0, 0);
               } catch (Throwable var26) {
                  if (air != null) {
                     try {
                        air.close();
                     } catch (Throwable var24) {
                        var26.addSuppressed(var24);
                     }
                  }

                  throw var26;
               }

               if (air != null) {
                  air.close();
               }
            }

            RenderPass pass = encoder.createRenderPass(
               () -> "Clover tower light", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()
            );

            try {
               if (seeSeal) {
                  pass.setPipeline(HALO);
                  pass.setUniform("CloverOculus", frame);
                  pass.bindTexture("Halo", haloTexture, linear);
                  pass.bindTexture("Aperture", aperture, linear);
                  pass.bindTexture("Gold", gold, nearest);
                  pass.draw(6, 1, 0, 0);
               }

               if (shafts != null) {
                  pass.setPipeline(COMPOSITE);
                  pass.bindTexture("InSampler", shafts, nearest);
                  pass.draw(3, 1, 0, 0);
               }

               if (seeMotes) {
                  CloverOculusMotes.draw(pass, frame, aperture, linear);
               }
            } catch (Throwable var27) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var23) {
                     var27.addSuppressed(var23);
                  }
               }

               throw var27;
            }

            if (pass != null) {
               pass.close();
            }

            frames.rotate();
         }
      }
   }

   private static void sampleTiles(ClientLevel level, BlockPos seal) {
      long now = System.nanoTime();
      if (level != tileLevel || now - nextTileSample >= 0L) {
         tileLevel = level;
         nextTileSample = now + 500000000L;
         Arrays.fill(TILE_ROWS, 0);
         int x0 = seal.getX() - 7;
         int z0 = seal.getZ() - 7;
         int x1 = x0 + 14;
         int z1 = z0 + 14;
         int y = seal.getY();
         int sectionIndex = level.getSectionIndex(y);
         Block inlay = (Block)CloverBlocks.BY_ID.get("oculus_inlay").get();

         for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
            for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
               LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
               if (chunk == null) {
                  nextTileSample = now + 100000000L;
               } else {
                  LevelChunkSection section = chunk.getSection(sectionIndex);

                  for (int z = Math.max(z0, cz * 16); z <= Math.min(z1, cz * 16 + 15); z++) {
                     for (int x = Math.max(x0, cx * 16); x <= Math.min(x1, cx * 16 + 15); x++) {
                        if (section.getBlockState(x & 15, y & 15, z & 15).is(inlay)) {
                           TILE_ROWS[z - z0] = TILE_ROWS[z - z0] | 1 << x - x0;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public static void close() {
      tileLevel = null;
      CloverOculusMotes.close();
      if (shaftTarget != null) {
         shaftTarget.destroyBuffers();
         shaftTarget = null;
      }

      if (frames != null) {
         frames.close();
         frames = null;
      }
   }
}
