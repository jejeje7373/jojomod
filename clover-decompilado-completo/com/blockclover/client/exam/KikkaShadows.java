package com.blockclover.client.exam;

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
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

final class KikkaShadows implements DynamicUniform {
   private static final int CAPACITY = 96;
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/kikka_contact"))
      .withVertexShader(BlockClover.id("core/kikka_contact"))
      .withFragmentShader(BlockClover.id("core/kikka_contact"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("KikkaContact", UniformType.UNIFORM_BUFFER).build())
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withCull(false)
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7))
      .build();
   private static DynamicUniformStorage<KikkaShadows> uniforms;
   private final Matrix4f clip;
   private final List<Vector4f> feet = new ArrayList<>();

   KikkaShadows(Matrix4f clip) {
      this.clip = clip;
   }

   void add(double x, double y, double z) {
      this.feet.add(new Vector4f((float)(x + 0.13), (float)(y + 0.012), (float)(z + 0.04), 1.0F));
   }

   static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(PIPELINE);
   }

   public void write(ByteBuffer out) {
      Std140Builder b = Std140Builder.intoBuffer(out).putMat4f(this.clip);

      for (Vector4f foot : this.feet) {
         b.putVec4(foot);
      }
   }

   void draw() {
      if (!this.feet.isEmpty()) {
         if (this.feet.size() > 96) {
            throw new IllegalStateException("Kikka cast exceeds contact shadow palette");
         } else {
            if (uniforms == null) {
               uniforms = new DynamicUniformStorage("Kikka contact shadows", 1600, 1);
            }

            GpuBufferSlice slice = uniforms.writeUniform(this);
            RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();

            try {
               RenderPass pass = RenderSystem.getDevice()
                  .createCommandEncoder()
                  .createRenderPass(
                     () -> "Kikka contact shadows", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()
                  );

               try {
                  pass.setPipeline(PIPELINE);
                  pass.setUniform("KikkaContact", slice);
                  pass.draw(6, this.feet.size(), 0, 0);
               } catch (Throwable var11) {
                  if (pass != null) {
                     try {
                        pass.close();
                     } catch (Throwable var10) {
                        var11.addSuppressed(var10);
                     }
                  }

                  throw var11;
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

   static void close() {
      if (uniforms != null) {
         uniforms.close();
         uniforms = null;
      }
   }
}
