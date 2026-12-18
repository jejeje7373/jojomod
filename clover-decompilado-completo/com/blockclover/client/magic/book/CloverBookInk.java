package com.blockclover.client.magic.book;

import com.blockclover.BlockClover;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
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
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class CloverBookInk {
   private static final int STRIDE = 6;
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("InkUv", GpuFormat.RG32_FLOAT)
      .addAttribute("InkAmount", GpuFormat.R32_FLOAT)
      .build();
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/book_ink"))
      .withVertexShader(BlockClover.id("core/book_ink"))
      .withFragmentShader(BlockClover.id("core/book_ink"))
      .withVertexBinding(0, FORMAT)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("CloverInkView", UniformType.UNIFORM_BUFFER).withSampler("BookInk").build())
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1.0F, 1.0F))
      .withCull(true)
      .build();
   @Nullable
   private static MappableRingBuffer vertexBuffer;
   @Nullable
   private static MappableRingBuffer viewBuffer;
   private static int vertexCapacity;

   private CloverBookInk() {
   }

   public static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(PIPELINE);
   }

   static CloverBookInk.Mesh capture(RenderPassInfo<GeoRenderState> info, Identifier glowMap, float strength, @Nullable float[] skip) {
      CloverBookInk.InkVertices writer = new CloverBookInk.InkVertices(Math.clamp(strength, 0.0F, 1.0F), skip);
      info.model().render(info, writer, 0, 0, -1);
      return new CloverBookInk.Mesh(glowMap, writer.values, writer.size);
   }

   public static void draw(RenderTarget target, Matrix4fc clip, List<CloverBookAuraPose> visible) {
      List<CloverBookInk.Mesh> meshes = new ArrayList<>(visible.size() + 1);
      int count = 0;

      for (CloverBookAuraPose pose : visible) {
         for (CloverBookInk.Mesh mesh = pose.ink(); mesh != null; mesh = mesh.over()) {
            if (mesh.vertices() > 0) {
               meshes.add(mesh);
               count += mesh.vertices();
            }
         }
      }

      if (count != 0) {
         if (vertexBuffer == null || count > vertexCapacity) {
            if (vertexBuffer != null) {
               vertexBuffer.close();
            }

            vertexCapacity = Integer.highestOneBit(Math.max(255, count - 1)) << 1;
            vertexBuffer = new MappableRingBuffer(() -> "Clover posed book ink", 34, vertexCapacity * FORMAT.getVertexSize());
         }

         if (viewBuffer == null) {
            viewBuffer = new MappableRingBuffer(() -> "Clover ink view", 130, 64);
         }

         GpuBuffer vb = vertexBuffer.currentBuffer();
         MappedView mapped = vb.map(false, true);

         try {
            FloatBuffer floats = mapped.data().order(ByteOrder.nativeOrder()).asFloatBuffer();

            for (CloverBookInk.Mesh meshx : meshes) {
               floats.put(meshx.data(), 0, meshx.vertices() * 6);
            }
         } catch (Throwable var30) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var26) {
                  var30.addSuppressed(var26);
               }
            }

            throw var30;
         }

         if (mapped != null) {
            mapped.close();
         }

         GpuBuffer view = viewBuffer.currentBuffer();
         MappedView mappedx = view.map(false, true);

         try {
            Std140Builder.intoBuffer(mappedx.data()).putMat4f(clip);
         } catch (Throwable var27) {
            if (mappedx != null) {
               try {
                  mappedx.close();
               } catch (Throwable var25) {
                  var27.addSuppressed(var25);
               }
            }

            throw var27;
         }

         if (mappedx != null) {
            mappedx.close();
         }

         TextureManager textures = Minecraft.getInstance().getTextureManager();
         GpuTextureView[] maps = new GpuTextureView[meshes.size()];
         GpuSampler[] samplers = new GpuSampler[meshes.size()];

         for (int i = 0; i < maps.length; i++) {
            AbstractTexture print = textures.getTexture(meshes.get(i).map());
            maps[i] = print.getTextureView();
            samplers[i] = print.getSampler();
         }

         AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
         GpuBuffer indexBuffer = indices.getBuffer(count / 4 * 6);

         try {
            RenderPass pass = RenderSystem.getDevice()
               .createCommandEncoder()
               .createRenderPass(() -> "Clover book ink", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty());

            try {
               pass.setPipeline(PIPELINE);
               pass.setUniform("CloverInkView", view);
               pass.setVertexBuffer(0, vb.slice());
               pass.setIndexBuffer(indexBuffer, indices.type());
               int first = 0;

               for (int i = 0; i < maps.length; i++) {
                  CloverBookInk.Mesh meshx = meshes.get(i);
                  pass.bindTexture("BookInk", maps[i], samplers[i]);
                  pass.drawIndexed(meshx.vertices() / 4 * 6, 1, 0, first, 0);
                  first += meshx.vertices();
               }
            } catch (Throwable var28) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var24) {
                     var28.addSuppressed(var24);
                  }
               }

               throw var28;
            }

            if (pass != null) {
               pass.close();
            }
         } finally {
            vertexBuffer.rotate();
            viewBuffer.rotate();
         }
      }
   }

   public static void close() {
      if (vertexBuffer != null) {
         vertexBuffer.close();
      }

      if (viewBuffer != null) {
         viewBuffer.close();
      }

      vertexBuffer = null;
      viewBuffer = null;
      vertexCapacity = 0;
   }

   private static final class InkVertices implements VertexConsumer {
      private final float amount;
      @Nullable
      private final float[] skip;
      private float[] values = new float[1152];
      private int size;

      InkVertices(float amount, @Nullable float[] skip) {
         this.amount = amount;
         this.skip = skip;
      }

      private boolean skipped() {
         for (int k = this.size - 4; k < this.size; k++) {
            float p = (this.values[k * 6 + 3] - this.skip[0]) / this.skip[2];
            float q = (this.values[k * 6 + 4] - this.skip[1]) / this.skip[3];
            if (p < -1.0E-4F || p > 1.0001F || q < -1.0E-4F || q > 1.0001F) {
               return false;
            }
         }

         return true;
      }

      public VertexConsumer addVertex(float x, float y, float z) {
         int i = this.size++ * 6;
         if (i == this.values.length) {
            this.values = Arrays.copyOf(this.values, this.values.length * 2);
         }

         this.values[i] = x;
         this.values[i + 1] = y;
         this.values[i + 2] = z;
         this.values[i + 5] = this.amount;
         return this;
      }

      public VertexConsumer setUv(float u, float v) {
         int i = (this.size - 1) * 6;
         this.values[i + 3] = u;
         this.values[i + 4] = v;
         if (this.skip != null && this.size % 4 == 0 && this.skipped()) {
            this.size -= 4;
         }

         return this;
      }

      public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
         this.addVertex(x, y, z).setUv(u, v);
      }

      public VertexConsumer setColor(int rgba) {
         return this;
      }

      public VertexConsumer setColor(int r, int g, int b, int a) {
         return this;
      }

      public VertexConsumer setUv1(int u, int v) {
         return this;
      }

      public VertexConsumer setUv2(int u, int v) {
         return this;
      }

      public VertexConsumer setNormal(float x, float y, float z) {
         return this;
      }

      public VertexConsumer setLineWidth(float width) {
         return this;
      }
   }

   public record Mesh(Identifier map, float[] data, int vertices, @Nullable CloverBookInk.Mesh over) {
      public Mesh(Identifier map, float[] data, int vertices) {
         this(map, data, vertices, null);
      }
   }
}
