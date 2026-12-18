package com.blockclover.client.cutscene;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

final class SceneTransfer {
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[]{RenderPipelines.POST_PROCESSING_SNIPPET})
      .withLocation(BlockClover.id("pipeline/scene_transfer"))
      .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
      .withFragmentShader(BlockClover.id("post/scene_transfer"))
      .withBindGroupLayout(
         BindGroupLayout.builder().withSampler("Landscape").withSampler("Incoming").withUniform("Transfer", UniformType.UNIFORM_BUFFER).build()
      )
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7))
      .build();
   private static TextureTarget landscape;
   private static TextureTarget incoming;
   private static DynamicUniformStorage<SceneTransfer.Transfer> uniforms;
   private static float savedExposure = 1.0F;
   private static String presented = "";

   private SceneTransfer() {
   }

   static void register(IEventBus bus) {
      bus.addListener(e -> e.registerPipeline(PIPELINE));
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, e -> draw());
   }

   static String presentedShot() {
      return presented;
   }

   static boolean captured() {
      return landscape != null;
   }

   private static void draw() {
      boolean returning = ClientOverlookCutscene.returnVeil();
      if (!returning && !ClientOverlookCutscene.active()) {
         if (landscape != null) {
            close();
         }
      } else {
         Minecraft mc = Minecraft.getInstance();
         RenderTarget target = mc.gameRenderer.mainRenderTarget();
         if (target.getColorTextureView() != null && target.width > 0 && target.height > 0) {
            double opacity = returning ? 1.0 : ClientOverlookCutscene.outgoingOpacity(mc);
            if (landscape != null
               || !returning && ClientOverlookCutscene.currentFrame() != null && SceneWarmup.eyeClear(mc, ClientOverlookCutscene.currentFrame().eye())) {
               if (opacity > 0.0 && landscape != null) {
                  float exposure = opacity < 1.0 ? ClientOverlookCutscene.exposure() : 1.0F;
                  if (exposure != 1.0F) {
                     incoming = snapshot(target, incoming, "Scene incoming");
                  }

                  composite(target, new SceneTransfer.Transfer((float)opacity, savedExposure, exposure));
                  if (opacity >= 1.0) {
                     return;
                  }
               } else {
                  landscape = snapshot(target, landscape, "Scene landscape");
                  savedExposure = ClientOverlookCutscene.exposure();
                  if (savedExposure != 1.0F) {
                     composite(target, new SceneTransfer.Transfer(1.0F, savedExposure, 1.0F));
                  }
               }

               presented = ClientOverlookCutscene.shot();
            }
         }
      }
   }

   private static TextureTarget snapshot(RenderTarget target, TextureTarget copy, String label) {
      if (copy == null || copy.width != target.width || copy.height != target.height) {
         if (copy != null) {
            copy.destroyBuffers();
         }

         copy = new TextureTarget(label, target.width, target.height, false, GpuFormat.RGBA8_UNORM);
      }

      RenderSystem.getDevice()
         .createCommandEncoder()
         .copyTextureToTexture(target.getColorTexture(), copy.getColorTexture(), 0, 0, 0, 0, 0, target.width, target.height);
      return copy;
   }

   private static void composite(RenderTarget target, SceneTransfer.Transfer transfer) {
      if (uniforms == null) {
         uniforms = new DynamicUniformStorage("Scene transfer", 16, 2);
      }

      GpuBufferSlice slot = uniforms.writeUniform(transfer);

      try {
         RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Scene dissolve", target.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty());

         try {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            pass.bindTexture("Landscape", landscape.getColorTextureView(), sampler);
            pass.bindTexture("Incoming", (transfer.incomingExposure == 1.0F ? landscape : incoming).getColorTextureView(), sampler);
            pass.setUniform("Transfer", slot);
            pass.draw(3, 1, 0, 0);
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

   static void close() {
      if (landscape != null) {
         landscape.destroyBuffers();
      }

      if (incoming != null) {
         incoming.destroyBuffers();
      }

      if (uniforms != null) {
         uniforms.close();
      }

      landscape = null;
      incoming = null;
      uniforms = null;
      presented = "";
      savedExposure = 1.0F;
   }

   private record Transfer(float opacity, float outgoingExposure, float incomingExposure) implements DynamicUniform {
      public void write(ByteBuffer bytes) {
         Std140Builder.intoBuffer(bytes).putVec4(this.opacity, this.outgoingExposure, this.incomingExposure, 0.0F);
      }
   }
}
