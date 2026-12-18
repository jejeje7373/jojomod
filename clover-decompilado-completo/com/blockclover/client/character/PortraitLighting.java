package com.blockclover.client.character;

import com.blockclover.BlockClover;
import com.blockclover.client.render.CloverPipelineHealth;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup.OutlineProperty;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

final class PortraitLighting {
   static final RenderPipeline CUTOUT = overhead("cutout").build();
   private static final RenderPipeline TRANSLUCENT = overhead("translucent")
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 15))
      .build();
   private static final Map<Identifier, RenderType> CUTOUT_TYPES = new HashMap<>();
   private static final Map<PortraitLighting.Order, RenderType> TRANSLUCENT_TYPES = new HashMap<>();

   private static Builder overhead(String name) {
      return RenderPipeline.builder(new Snippet[]{RenderPipelines.ENTITY_SNIPPET})
         .withLocation(BlockClover.id("pipeline/portrait_overhead_" + name))
         .withVertexShader(BlockClover.id("core/portrait_overhead"))
         .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
         .withShaderDefine("ALPHA_CUTOUT", 0.1F);
   }

   private PortraitLighting() {
   }

   static boolean available() {
      return CloverPipelineHealth.available(CUTOUT) && CloverPipelineHealth.available(TRANSLUCENT);
   }

   static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(CUTOUT);
      event.registerPipeline(TRANSLUCENT);
   }

   static RenderType cutout(CharacterGpuTextures.Gpu gpu) {
      return CUTOUT_TYPES.computeIfAbsent(
         gpu.id(),
         id -> RenderType.create(
            "blockclover_portrait_overhead",
            RenderSetup.builder(CUTOUT)
               .withTexture("Sampler0", id)
               .useLightmap()
               .useOverlay()
               .affectsCrumbling()
               .setOutline(OutlineProperty.AFFECTS_OUTLINE)
               .createRenderSetup()
         )
      );
   }

   static RenderType translucent(CharacterGpuTextures.Gpu gpu, int layer) {
      return TRANSLUCENT_TYPES.computeIfAbsent(
         new PortraitLighting.Order(gpu.id(), layer),
         order -> RenderType.create(
            "blockclover_portrait_overhead_translucent",
            RenderSetup.builder(TRANSLUCENT)
               .withTexture("Sampler0", order.texture())
               .setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET)
               .useLightmap()
               .useOverlay()
               .affectsCrumbling()
               .sortOnUpload()
               .setOutline(OutlineProperty.AFFECTS_OUTLINE)
               .createRenderSetup()
         )
      );
   }

   private record Order(Identifier texture, int layer) {
   }
}
