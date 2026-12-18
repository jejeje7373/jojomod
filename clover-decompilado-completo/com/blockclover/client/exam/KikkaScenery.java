package com.blockclover.client.exam;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.CompletableFuture;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

public final class KikkaScenery {
   private static final VertexFormat VERTEX = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("SurfaceUv", GpuFormat.RG16_FLOAT)
      .addAttribute("Paint", GpuFormat.RGBA8_UNORM)
      .build();
   private static final VertexFormat INSTANCE = VertexFormat.builder(1)
      .addAttribute("OriginYaw", GpuFormat.RGBA32_FLOAT)
      .addAttribute("SizeLayer", GpuFormat.RGBA32_FLOAT)
      .build();
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/kikka_scenery"))
      .withVertexShader(BlockClover.id("core/kikka_scenery"))
      .withFragmentShader(BlockClover.id("core/kikka_scenery"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("KikkaStage", UniformType.UNIFORM_BUFFER).withSampler("StageAtlas").build())
      .withVertexBinding(0, VERTEX)
      .withVertexBinding(1, INSTANCE)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withCull(false)
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 7))
      .build();
   private static String scene;
   private static CompletableFuture<KikkaScenery.Source> pending;
   private static GpuBuffer vertices;
   private static GpuBuffer indices;
   private static GpuBuffer instances;
   private static KikkaScenery.Range[] ranges;
   private static Identifier texture;
   private static DynamicUniformStorage<KikkaScenery.Material> uniforms;
   private static int lastDraws;

   private KikkaScenery() {
   }

   public static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(PIPELINE);
   }

   public static int lastDraws() {
      return lastDraws;
   }

   public static void prepare(String requested) {
      if (!"arrival".equals(requested) && !"arena".equals(requested)) {
         throw new IllegalArgumentException("Unknown Kikka stage " + requested);
      } else if (!requested.equals(scene)) {
         close();
         scene = requested;
         texture = BlockClover.id("textures/exam/scenery_" + requested + ".png");
         ResourceManager resources = Minecraft.getInstance().getResourceManager();
         Identifier id = BlockClover.id("exam/scenery_" + requested + ".bin.gz");
         pending = CompletableFuture.supplyAsync(() -> read(resources, id));
      }
   }

   private static KikkaScenery.Source read(ResourceManager resources, Identifier id) {
      try {
         KikkaScenery.Source var16;
         try (GZIPInputStream input = new GZIPInputStream(resources.open(id), 65536)) {
            ByteBuffer header = ByteBuffer.wrap(input.readNBytes(20)).order(ByteOrder.LITTLE_ENDIAN);
            if (header.remaining() != 20 || header.getInt() != 827540811) {
               throw new IOException("Invalid scenery header");
            }

            int nv = header.getInt();
            int ni = header.getInt();
            int np = header.getInt();
            int n = header.getInt();
            if (nv <= 0 || nv % 20 != 0 || ni <= 0 || ni % 4 != 0 || np <= 0 || np % 32 != 0 || (long)nv + ni + np > 100663296L || n <= 0 || n > 4096) {
               throw new IOException("Invalid scenery sizes");
            }

            ByteBuffer records = ByteBuffer.wrap(input.readNBytes(n * 32)).order(ByteOrder.LITTLE_ENDIAN);
            if (records.remaining() != n * 32) {
               throw new IOException("Short scenery table");
            }

            KikkaScenery.Range[] ranges = new KikkaScenery.Range[n];

            for (int j = 0; j < n; j++) {
               KikkaScenery.Range r = new KikkaScenery.Range(
                  records.getInt(),
                  records.getInt(),
                  records.getInt(),
                  records.getInt(),
                  records.getInt(),
                  records.getInt(),
                  records.getInt(),
                  records.getInt()
               );
               if (r.firstIndex < 0
                  || r.indexCount < 1
                  || (long)r.firstIndex + r.indexCount > ni / 4
                  || r.vertex < 0
                  || r.vertex >= nv / 20
                  || r.instance < 0
                  || r.count < 1
                  || (long)r.instance + r.count > np / 32
                  || r.mode < 0
                  || r.mode > 8
                  || r.palette < 0) {
                  throw new IOException("Invalid scenery draw " + j);
               }

               ranges[j] = r;
            }

            KikkaScenery.Source src = new KikkaScenery.Source(ranges, input.readNBytes(nv), input.readNBytes(ni), input.readNBytes(np));
            if (src.vertices.length != nv || src.indices.length != ni || src.instances.length != np || input.read() != -1) {
               throw new IOException("Incomplete scenery");
            }

            var16 = src;
         }

         return var16;
      } catch (IOException var14) {
         throw new UncheckedIOException("Could not load " + id, var14);
      }
   }

   public static boolean ready() {
      if (ranges != null) {
         return true;
      } else if (pending != null && pending.isDone()) {
         KikkaScenery.Source src = pending.join();

         try {
            vertices = upload("geometry", 32, src.vertices);
            indices = upload("indices", 64, src.indices);
            instances = upload("placements", 32, src.instances);
            Minecraft.getInstance().getTextureManager().getTexture(texture).getTextureView();
            uniforms = new DynamicUniformStorage("Kikka scenery materials", 96, 16);
            ranges = src.ranges;
            pending = null;
            return true;
         } catch (RuntimeException var2) {
            close();
            throw var2;
         }
      } else {
         return false;
      }
   }

   private static GpuBuffer upload(String part, int usage, byte[] bytes) {
      ByteBuffer buffer = MemoryUtil.memAlloc(bytes.length);

      GpuBuffer var4;
      try {
         buffer.put(bytes).flip();
         var4 = RenderSystem.getDevice().createBuffer(() -> "Kikka " + part, usage, buffer);
      } finally {
         MemoryUtil.memFree(buffer);
      }

      return var4;
   }

   public static void draw(String requested, String shotName, Matrix4f clip, Vec3 eye) {
      lastDraws = 0;
      if (requested.equals(scene) && ranges != null) {
         byte var10000;
         if ("arena".equals(scene)) {
            var10000 = 8;
         } else {
            switch (shotName) {
               case "rooftops":
                  var10000 = 2;
                  break;
               case "capital":
                  var10000 = 4;
                  break;
               default:
                  var10000 = 1;
            }
         }

         int shot = var10000;
         Minecraft mc = Minecraft.getInstance();
         RenderTarget target = mc.gameRenderer.mainRenderTarget();
         if (target.getColorTextureView() != null && target.getDepthTextureView() != null) {
            Map<Integer, Integer> materials = new LinkedHashMap<>();

            for (KikkaScenery.Range r : ranges) {
               if ((r.mask & shot) != 0) {
                  materials.computeIfAbsent(r.material(), key -> materials.size());
               }
            }

            KikkaScenery.Material[] states = materials.keySet()
               .stream()
               .map(key -> new KikkaScenery.Material(clip, eye, key, shot))
               .toArray(KikkaScenery.Material[]::new);
            GpuBufferSlice[] slices = uniforms.writeUniforms(states);
            GpuTextureView atlas = mc.getTextureManager().getTexture(texture).getTextureView();
            GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

            try {
               RenderPass pass = RenderSystem.getDevice()
                  .createCommandEncoder()
                  .createRenderPass(() -> "Kikka scenery", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty());

               try {
                  pass.setPipeline(PIPELINE);
                  pass.bindTexture("StageAtlas", atlas, sampler);
                  pass.setVertexBuffer(0, vertices.slice());
                  pass.setIndexBuffer(indices, IndexType.INT);

                  for (KikkaScenery.Range rx : ranges) {
                     if ((rx.mask & shot) != 0) {
                        pass.setUniform("KikkaStage", slices[materials.get(rx.material())]);
                        pass.setVertexBuffer(1, instances.slice(rx.instance * 32L, rx.count * 32L));
                        pass.drawIndexed(rx.indexCount, rx.count, rx.firstIndex, rx.vertex, 0);
                        lastDraws++;
                     }
                  }
               } catch (Throwable var22) {
                  if (pass != null) {
                     try {
                        pass.close();
                     } catch (Throwable var21) {
                        var22.addSuppressed(var21);
                     }
                  }

                  throw var22;
               }

               if (pass != null) {
                  pass.close();
               }
            } finally {
               uniforms.endFrame();
            }
         }
      }
   }

   public static void close() {
      if (pending != null) {
         pending.cancel(false);
      }

      if (uniforms != null) {
         uniforms.close();
      }

      if (vertices != null) {
         vertices.close();
      }

      if (indices != null) {
         indices.close();
      }

      if (instances != null) {
         instances.close();
      }

      if (texture != null && ranges != null) {
         Minecraft.getInstance().getTextureManager().release(texture);
      }

      pending = null;
      uniforms = null;
      vertices = null;
      indices = null;
      instances = null;
      ranges = null;
      texture = null;
      scene = null;
      lastDraws = 0;
   }

   private record Material(Matrix4f clip, Vec3 eye, int key, int shot) implements DynamicUniform {
      public void write(ByteBuffer destination) {
         Std140Builder.intoBuffer(destination)
            .putMat4f(this.clip)
            .putVec4((float)this.eye.x, (float)this.eye.y, (float)this.eye.z, this.shot)
            .putIVec4(this.key & 15, this.key >> 4, RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? 1 : 0, 0);
      }
   }

   private record Range(int firstIndex, int indexCount, int vertex, int instance, int count, int mode, int palette, int mask) {
      int material() {
         return this.palette << 4 | this.mode;
      }
   }

   private record Source(KikkaScenery.Range[] ranges, byte[] vertices, byte[] indices, byte[] instances) {
   }
}
