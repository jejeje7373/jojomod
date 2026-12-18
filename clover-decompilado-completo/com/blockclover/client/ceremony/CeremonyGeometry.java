package com.blockclover.client.ceremony;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.BindGroupLayout.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

final class CeremonyGeometry {
   static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Normal", GpuFormat.RGB32_FLOAT)
      .addAttribute("Uv", GpuFormat.RG32_FLOAT)
      .addAttribute("Extra", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Other", GpuFormat.RGB32_FLOAT)
      .addAttribute("Next", GpuFormat.RGB32_FLOAT)
      .addAttribute("NextNormal", GpuFormat.RGB32_FLOAT)
      .build();
   private final List<CeremonyGeometry.Draw> draws = new ArrayList<>();
   private final Matrix4f view;
   private final Matrix4f projection;
   private final CeremonyVisualData assets;
   private static GpuBuffer vertices;
   private static DynamicUniformStorage<CeremonyGeometry.Draw> uniforms;
   static CeremonyGeometry.SparkleProbe sparkleProbe;

   void fade(float amount) {
      for (CeremonyGeometry.Draw draw : this.draws) {
         draw.lighting.w = amount;
         if (amount > 0.0F && draw.material == CeremonyGeometry.Material.SOLID) {
            draw.material = CeremonyGeometry.Material.FADING_SOLID;
         }
      }
   }

   CeremonyGeometry(AfterLevel event, CeremonyVisualData assets) {
      this.assets = assets;
      this.view = new Matrix4f(event.getModelViewMatrix());
      this.projection = new Matrix4f(CloverBookViewProjection.worldProjection());
   }

   static void register(RegisterRenderPipelinesEvent event) {
      for (CeremonyGeometry.Material m : CeremonyGeometry.Material.values()) {
         event.registerPipeline(m.pipeline);
      }
   }

   CeremonyGeometry.Draw add(CeremonyGeometry.Material mat, CeremonyVisualData.Mesh mesh, Matrix4f model) {
      CeremonyGeometry.Draw draw = new CeremonyGeometry.Draw(mat, mesh, model, this.view, this.projection);
      this.draws.add(draw);
      return draw;
   }

   CeremonyGeometry.Draw add(CeremonyGeometry.Material mat, String mesh, Matrix4f model) {
      return this.add(mat, this.assets.props.get(mesh), model);
   }

   int flush() {
      if (this.draws.isEmpty()) {
         return 0;
      } else {
         Minecraft mc = Minecraft.getInstance();
         RenderTarget target = mc.gameRenderer.mainRenderTarget();
         if (target.getDepthTextureView() != null && target.getColorTextureView() != null) {
            GpuDevice device = RenderSystem.getDevice();
            if (vertices == null) {
               ByteBuffer buffer = MemoryUtil.memAlloc(this.assets.vertices.length);

               try {
                  buffer.put(this.assets.vertices).flip();
                  vertices = device.createBuffer(() -> "Hage ceremony geometry", 32, buffer);
               } finally {
                  MemoryUtil.memFree(buffer);
               }
            }

            if (uniforms == null) {
               uniforms = new DynamicUniformStorage("Hage ceremony materials", 544, 96);
            }

            this.draws.sort(Comparator.<CeremonyGeometry.Draw>comparingInt(d -> d.material.ordinal()).thenComparingDouble(d -> d.modelView.m32()));

            for (CeremonyGeometry.Draw d : this.draws) {
               if (d.map != null) {
                  d.texture = mc.getTextureManager().getTexture(d.map).getTextureView();
               }

               if (d.foil != null) {
                  d.foilTexture = mc.getTextureManager().getTexture(d.foil).getTextureView();
               }
            }

            GpuBufferSlice[] slices = uniforms.writeUniforms(this.draws.toArray(CeremonyGeometry.Draw[]::new));

            try {
               if (sparkleProbe != null) {
                  for (int i = 0; i < this.draws.size(); i++) {
                     if (this.draws.get(i).material == CeremonyGeometry.Material.SPARKLES) {
                        CeremonyGeometry.SparkleProbe probe = sparkleProbe;
                        sparkleProbe = null;
                        this.drawRange(target, slices, 0, i);
                        probe.before().run();
                        int count = this.drawRange(target, slices, i, i + 1);
                        probe.after().run();
                        this.drawRange(target, slices, i + 1, this.draws.size());
                        return count;
                     }
                  }
               }

               return this.drawRange(target, slices, 0, this.draws.size());
            } finally {
               uniforms.endFrame();
            }
         } else {
            return 0;
         }
      }
   }

   private int drawRange(RenderTarget target, GpuBufferSlice[] slices, int from, int end) {
      if (from == end) {
         return 0;
      } else {
         GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
         GpuSampler noise = RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);
         int sparkles = 0;
         RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Hage ceremony", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty());

         try {
            pass.setVertexBuffer(0, vertices.slice());

            for (int i = from; i < end; i++) {
               CeremonyGeometry.Draw d = this.draws.get(i);
               pass.setPipeline(d.material.pipeline);
               pass.setUniform("CeremonyVisual", slices[i]);
               if (d.material.shader.equals("solid")) {
                  pass.bindTexture("BookMap", d.texture, nearest);
                  pass.bindTexture("FoilMap", d.foilTexture, nearest);
               } else if (d.material.shader.equals("soot")) {
                  pass.bindTexture("field", d.texture, noise);
               }

               pass.draw(d.mesh.count(), 1, d.mesh.first(), 0);
               if (d.material == CeremonyGeometry.Material.SPARKLES) {
                  sparkles += d.mesh.count() / 6;
               }
            }
         } catch (Throwable var12) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var11) {
                  var12.addSuppressed(var11);
               }
            }

            throw var12;
         }

         if (pass != null) {
            pass.close();
         }

         return sparkles;
      }
   }

   static void close() {
      if (uniforms != null) {
         uniforms.close();
      }

      if (vertices != null) {
         vertices.close();
      }

      uniforms = null;
      vertices = null;
      sparkleProbe = null;
   }

   static final class Draw implements DynamicUniform {
      CeremonyGeometry.Material material;
      final CeremonyVisualData.Mesh mesh;
      final Matrix4f model;
      final Matrix4f modelView;
      final Matrix4f projection;
      final Matrix4f back = new Matrix4f();
      final Matrix4f front = new Matrix4f();
      final Matrix4f spine = new Matrix4f();
      final Vector4f state = new Vector4f();
      final Vector4f viewport = new Vector4f();
      final Vector4f dye = new Vector4f();
      final Vector4f dims = new Vector4f();
      final Vector4f eye = new Vector4f();
      final Vector4f spineMin = new Vector4f();
      final Vector4f spineMax = new Vector4f();
      final Vector4f paper = new Vector4f();
      final Vector4f lighting = new Vector4f();
      final Vector4f window = new Vector4f();
      Identifier map;
      Identifier foil;
      GpuTextureView texture;
      GpuTextureView foilTexture;

      Draw(CeremonyGeometry.Material m, CeremonyVisualData.Mesh mesh, Matrix4f matrix, Matrix4f view, Matrix4f projection) {
         this.material = m;
         this.mesh = mesh;
         this.model = matrix;
         this.modelView = new Matrix4f(view).mul(matrix);
         this.projection = projection;
      }

      public void write(ByteBuffer destination) {
         Std140Builder.intoBuffer(destination)
            .putMat4f(this.modelView)
            .putMat4f(this.projection)
            .putMat4f(this.model)
            .putMat4f(this.back)
            .putMat4f(this.front)
            .putMat4f(this.spine)
            .putVec4(this.state)
            .putVec4(this.viewport)
            .putVec4(this.dye)
            .putVec4(this.dims)
            .putVec4(this.eye)
            .putVec4(this.spineMin)
            .putVec4(this.spineMax)
            .putVec4(this.paper)
            .putVec4(this.lighting)
            .putVec4(this.window);
      }
   }

   static enum Material {
      SOLID("solid", null, true),
      FADING_SOLID("solid", BlendFunction.TRANSLUCENT, true),
      SHADOW("contact", BlendFunction.TRANSLUCENT, false),
      HALO("contact", BlendFunction.LIGHTNING, false),
      POOL("pool", BlendFunction.TRANSLUCENT, false),
      MIST("soot", BlendFunction.TRANSLUCENT, false),
      SOOT("soot", BlendFunction.TRANSLUCENT, false),
      FLARE("soot", BlendFunction.LIGHTNING, false),
      SCATTER("scatter", BlendFunction.LIGHTNING, false),
      SHAFTS("shafts", BlendFunction.LIGHTNING, false),
      DUST("dust", BlendFunction.LIGHTNING, false),
      SPARKLES("sparkles", BlendFunction.LIGHTNING, false),
      DARK_GRADE("grade", BlendFunction.GLINT, false),
      LIGHT_GRADE("grade", BlendFunction.ADDITIVE, false);

      final RenderPipeline pipeline;
      final String shader;

      private Material(String shader, BlendFunction blend, boolean write) {
         this.shader = shader;
         Builder layout = BindGroupLayout.builder().withUniform("CeremonyVisual", UniformType.UNIFORM_BUFFER);
         if (shader.equals("solid")) {
            layout.withSampler("BookMap").withSampler("FoilMap");
         }

         if (shader.equals("soot")) {
            layout.withSampler("field");
         }

         boolean grade = shader.equals("grade");
         if (this.name().equals("DARK_GRADE")) {
            blend = new BlendFunction(BlendFactor.DST_COLOR, BlendFactor.ZERO);
         }

         com.mojang.blaze3d.pipeline.RenderPipeline.Builder builder = RenderPipeline.builder(new Snippet[0])
            .withLocation(BlockClover.id("pipeline/ceremony_" + this.name().toLowerCase(Locale.ROOT)))
            .withVertexShader(BlockClover.id("core/ceremony_" + shader))
            .withFragmentShader(BlockClover.id("core/ceremony_" + shader))
            .withBindGroupLayout(layout.build())
            .withVertexBinding(0, CeremonyGeometry.FORMAT)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withCull(shader.equals("solid") || shader.equals("shafts"))
            .withColorTargetState(new ColorTargetState(Optional.ofNullable(blend), GpuFormat.RGBA8_UNORM, 7));
         if (!grade) {
            builder.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, write));
         }

         this.pipeline = builder.build();
      }
   }

   record SparkleProbe(Runnable before, Runnable after) {
   }
}
