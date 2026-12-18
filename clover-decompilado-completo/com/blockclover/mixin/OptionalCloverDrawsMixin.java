package com.blockclover.mixin;

import com.blockclover.client.render.CloverPipelineHealth;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderPassBackend;
import java.nio.IntBuffer;
import java.util.Collection;
import org.lwjgl.PointerBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({RenderPass.class})
abstract class OptionalCloverDrawsMixin {
   @Unique
   private static final String BLOCKCLOVER_BACKEND = "Lcom/mojang/blaze3d/systems/RenderPassBackend;";
   @Unique
   private boolean blockclover$skip;

   @WrapWithCondition(
      method = {"setPipeline"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderPassBackend;setPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)V"
      )}
   )
   private boolean blockclover$bind(RenderPassBackend backend, RenderPipeline pipeline) {
      this.blockclover$skip = !CloverPipelineHealth.available(pipeline);
      return !this.blockclover$skip;
   }

   @WrapWithCondition(
      method = {"draw"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderPassBackend;draw(IIII)V"
      )}
   )
   private boolean blockclover$draw(RenderPassBackend backend, int count, int instances, int first, int base) {
      return !this.blockclover$skip;
   }

   @WrapWithCondition(
      method = {"drawIndexed"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderPassBackend;drawIndexed(IIIII)V"
      )}
   )
   private boolean blockclover$drawIndexed(RenderPassBackend backend, int count, int instances, int first, int offset, int base) {
      return !this.blockclover$skip;
   }

   @WrapWithCondition(
      method = {"drawIndirect"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderPassBackend;drawIndirect(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;I)V"
      )}
   )
   private boolean blockclover$drawIndirect(RenderPassBackend backend, GpuBufferSlice commands, int count) {
      return !this.blockclover$skip;
   }

   @WrapWithCondition(
      method = {"drawIndexedIndirect"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderPassBackend;drawIndexedIndirect(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;I)V"
      )}
   )
   private boolean blockclover$drawIndexedIndirect(RenderPassBackend backend, GpuBufferSlice commands, int count) {
      return !this.blockclover$skip;
   }

   @WrapWithCondition(
      method = {"drawMultipleIndexed"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderPassBackend;drawMultipleIndexed(Ljava/util/Collection;Lcom/mojang/blaze3d/buffers/GpuBuffer;Lcom/mojang/blaze3d/IndexType;Ljava/util/Collection;Ljava/lang/Object;)V"
      )}
   )
   private boolean blockclover$drawMultipleIndexed(
      RenderPassBackend backend, Collection<?> draws, GpuBuffer indices, IndexType type, Collection<String> uniforms, Object argument
   ) {
      return !this.blockclover$skip;
   }

   @WrapWithCondition(
      method = {"multiDraw(Ljava/nio/IntBuffer;III)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderPassBackend;multiDraw(Ljava/nio/IntBuffer;III)V"
      )}
   )
   private boolean blockclover$multiDraw(RenderPassBackend backend, IntBuffer draws, int instances, int first, int count) {
      return !this.blockclover$skip;
   }

   @WrapWithCondition(
      method = {"multiDraw(Ljava/nio/IntBuffer;Ljava/nio/IntBuffer;I)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderPassBackend;multiDraw(Ljava/nio/IntBuffer;Ljava/nio/IntBuffer;I)V"
      )}
   )
   private boolean blockclover$multiDraw(RenderPassBackend backend, IntBuffer first, IntBuffer counts, int count) {
      return !this.blockclover$skip;
   }

   @WrapWithCondition(
      method = {"multiDrawIndexed(Ljava/nio/IntBuffer;III)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderPassBackend;multiDrawIndexed(Ljava/nio/IntBuffer;III)V"
      )}
   )
   private boolean blockclover$multiDrawIndexed(RenderPassBackend backend, IntBuffer draws, int instances, int first, int count) {
      return !this.blockclover$skip;
   }

   @WrapWithCondition(
      method = {"multiDrawIndexed(Lorg/lwjgl/PointerBuffer;Ljava/nio/IntBuffer;Ljava/nio/IntBuffer;I)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderPassBackend;multiDrawIndexed(Lorg/lwjgl/PointerBuffer;Ljava/nio/IntBuffer;Ljava/nio/IntBuffer;I)V"
      )}
   )
   private boolean blockclover$multiDrawIndexed(RenderPassBackend backend, PointerBuffer first, IntBuffer counts, IntBuffer offsets, int count) {
      return !this.blockclover$skip;
   }
}
