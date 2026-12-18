package com.blockclover.client.encounter;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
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
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

final class ManaBarrierRenderer {
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("GateData", GpuFormat.RGBA32_FLOAT)
      .build();
   private static final RenderPipeline SOLID = pipeline("filaments", DepthStencilState.DEFAULT, Optional.empty());
   private static final DepthStencilState TEST = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false);
   private static final RenderPipeline VEIL = pipeline("veil", TEST, Optional.of(BlendFunction.TRANSLUCENT));
   private static final RenderPipeline GLOW = pipeline("ground", TEST, Optional.of(BlendFunction.LIGHTNING));
   private static ManaBarrierMesh mesh;
   private static DynamicUniformStorage<ManaBarrierRenderer.Frame> uniforms;

   private ManaBarrierRenderer() {
   }

   private static RenderPipeline pipeline(String name, DepthStencilState depth, Optional<BlendFunction> blend) {
      return RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id("pipeline/encounter_" + name))
         .withVertexShader(BlockClover.id("core/mana_gate"))
         .withFragmentShader(BlockClover.id("core/mana_gate"))
         .withBindGroupLayout(BindGroupLayout.builder().withUniform("Gate", UniformType.UNIFORM_BUFFER).build())
         .withVertexBinding(0, FORMAT)
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
         .withColorTargetState(new ColorTargetState(blend, GpuFormat.RGBA8_UNORM, 7))
         .withDepthStencilState(depth)
         .withCull(false)
         .build();
   }

   static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(SOLID);
      event.registerPipeline(VEIL);
      event.registerPipeline(GLOW);
   }

   static void render(Matrix4f matrix, float seconds, FightPresentation.Gate gate) {
      RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
      if (target.getColorTextureView() != null && target.getDepthTextureView() != null) {
         if (mesh == null) {
            mesh = new ManaBarrierMesh(gate);
         }

         if (uniforms == null) {
            uniforms = new DynamicUniformStorage("Encounter gate", 256, 2);
         }

         GpuBufferSlice slot = uniforms.writeUniforms(new ManaBarrierRenderer.Frame[]{new ManaBarrierRenderer.Frame(matrix, seconds, gate)})[0];

         try {
            RenderPass pass = RenderSystem.getDevice()
               .createCommandEncoder()
               .createRenderPass(
                  () -> "Personal fight threshold", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()
               );

            try {
               pass.setPipeline(SOLID);
               pass.setVertexBuffer(0, mesh.gpu.slice());
               pass.setUniform("Gate", slot);
               pass.draw(mesh.solids, 1, 0, 0);
               pass.setPipeline(GLOW);
               pass.draw(mesh.glowEnd - mesh.solids, 1, mesh.solids, 0);
               pass.setPipeline(VEIL);
               pass.draw(mesh.total - mesh.glowEnd, 1, mesh.glowEnd, 0);
            } catch (Throwable var13) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var12) {
                     var13.addSuppressed(var12);
                  }
               }

               throw var13;
            }

            if (pass != null) {
               pass.close();
            }
         } finally {
            uniforms.endFrame();
         }
      }
   }

   static void close() {
      if (mesh != null) {
         mesh.close();
      }

      if (uniforms != null) {
         uniforms.close();
      }

      mesh = null;
      uniforms = null;
   }

   private record Frame(Matrix4f matrix, float seconds, FightPresentation.Gate style) implements DynamicUniform {
      public void write(ByteBuffer bytes) {
         FightPresentation.Pulse pulse = this.style.pulse();
         FightPresentation.Veil veil = this.style.veil();
         FightPresentation.Glow glow = this.style.groundGlow();
         FightPresentation.Bands bands = veil.bands();
         float stepped = (float)Math.floor(this.seconds * 20.0F / pulse.stepTicks()) * pulse.stepTicks() / 20.0F;
         Std140Builder data = Std140Builder.intoBuffer(bytes)
            .putMat4f(this.matrix)
            .putVec4(new Vector4f(this.seconds, stepped, this.style.height(), this.style.motes().riseBlocksPerSecond()))
            .putVec4(new Vector4f(pulse.periodBlocks(), pulse.blocksPerSecond(), pulse.duty(), pulse.strandOffset()))
            .putVec4(new Vector4f(veil.alpha(), veil.edgeGlow().alpha(), veil.edgeGlow().falloff(), this.style.width() / 2.0F))
            .putVec4(new Vector4f(bands.perBlock(), bands.speed(), bands.gain(), this.style.motes().tone()))
            .putVec4(new Vector4f(FightPresentation.rgb(veil.color()), 1.0F))
            .putVec4(new Vector4f(glow.alpha(), glow.halfWidth(), glow.halfDepth(), 0.0F))
            .putVec4(new Vector4f(FightPresentation.rgb(glow.color()), 1.0F));

         for (String color : this.style.palette()) {
            data.putVec4(new Vector4f(FightPresentation.rgb(color), 1.0F));
         }
      }
   }
}
