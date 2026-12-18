package com.blockclover.client.world;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.lwjgl.system.MemoryUtil;

public final class CloverOculusMotes {
   private static final Identifier SEEDS = BlockClover.id("world/oculus_motes.bin");
   private static final int MOTE_COUNT = 1008;
   private static final int FLOATS_PER_SEED = 7;
   private static final int INDEX_COUNT = 6048;
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Origin", GpuFormat.RGB32_FLOAT)
      .addAttribute("Seed", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Corner", GpuFormat.RG32_FLOAT)
      .build();
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/oculus_motes"))
      .withVertexShader(BlockClover.id("core/oculus_motes"))
      .withFragmentShader(BlockClover.id("core/oculus_motes"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("CloverOculus", UniformType.UNIFORM_BUFFER).withSampler("Aperture").build())
      .withColorTargetState(
         new ColorTargetState(
            Optional.of(new BlendFunction(BlendFactor.ONE_MINUS_DST_COLOR, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)), GpuFormat.RGBA8_UNORM, 7
         )
      )
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
      .withCull(false)
      .withVertexBinding(0, FORMAT)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .build();
   private static byte[] seedBytes;
   private static GpuBuffer vertices;
   private static GpuBuffer indexBuffer;
   private static IndexType indexFormat;

   private CloverOculusMotes() {
   }

   public static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(PIPELINE);
   }

   public static void registerReloadListener(AddClientReloadListenersEvent event) {
      event.addListener(BlockClover.id("oculus_mote_seeds"), new SimplePreparableReloadListener<byte[]>() {
         protected byte[] prepare(ResourceManager manager, ProfilerFiller profiler) {
            int size = 28224;

            try {
               byte[] var6;
               try (InputStream input = manager.open(CloverOculusMotes.SEEDS)) {
                  byte[] bytes = input.readNBytes(size + 1);
                  if (bytes.length != size) {
                     throw new IOException("Unexpected seed table length for " + CloverOculusMotes.SEEDS);
                  }

                  var6 = bytes;
               }

               return var6;
            } catch (IOException var9) {
               throw new UncheckedIOException("Failed to read the tower's mote seeds", var9);
            }
         }

         protected void apply(byte[] bytes, ResourceManager manager, ProfilerFiller profiler) {
            CloverOculusMotes.close();
            CloverOculusMotes.seedBytes = bytes;
         }
      });
   }

   public static void prepare(Minecraft mc) {
      if (seedBytes != null) {
         if (vertices == null) {
            ByteBuffer rows = ByteBuffer.wrap(seedBytes).order(ByteOrder.LITTLE_ENDIAN);
            ByteBuffer data = MemoryUtil.memAlloc(4032 * FORMAT.getVertexSize()).order(ByteOrder.nativeOrder());

            try {
               for (int mote = 0; mote < 1008; mote++) {
                  for (int corner = 0; corner < 4; corner++) {
                     for (int f = 0; f < 7; f++) {
                        data.putFloat(rows.getFloat((mote * 7 + f) * 4));
                     }

                     data.putFloat(corner != 0 && corner != 3 ? 1.0F : -1.0F);
                     data.putFloat(corner < 2 ? -1.0F : 1.0F);
                  }
               }

               vertices = RenderSystem.getDevice().createBuffer(() -> "Block Clover tower motes", 32, data.flip());
            } finally {
               MemoryUtil.memFree(data);
            }
         }

         AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
         indexBuffer = indices.getBuffer(6048);
         indexFormat = indices.type();
      }
   }

   public static void draw(RenderPass pass, GpuBuffer uniform, GpuTextureView aperture, GpuSampler sampler) {
      if (vertices != null) {
         pass.setPipeline(PIPELINE);
         pass.setUniform("CloverOculus", uniform);
         pass.bindTexture("Aperture", aperture, sampler);
         pass.setVertexBuffer(0, vertices.slice());
         pass.setIndexBuffer(indexBuffer, indexFormat);
         pass.drawIndexed(6048, 1, 0, 0, 0);
      }
   }

   public static void close() {
      if (vertices != null) {
         vertices.close();
         vertices = null;
      }

      indexBuffer = null;
   }
}
