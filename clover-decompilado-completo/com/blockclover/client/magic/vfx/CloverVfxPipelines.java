package com.blockclover.client.magic.vfx;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

public final class CloverVfxPipelines {
   public static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("UV0", GpuFormat.RG32_FLOAT)
      .addAttribute("Frame", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Pal", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Dis", GpuFormat.RGBA32_FLOAT)
      .addAttribute("GlowFrom", GpuFormat.R32_FLOAT)
      .build();
   public static final int VERTEX_BYTES = FORMAT.getVertexSize();
   private static final BindGroupLayout FX_LAYOUT = BindGroupLayout.builder()
      .withUniform("CloverVfx", UniformType.UNIFORM_BUFFER)
      .withSampler("VfxSheet")
      .withSampler("VfxPalette")
      .build();
   public static final RenderPipeline FX = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/move_vfx"))
      .withVertexShader(BlockClover.id("core/move_vfx"))
      .withFragmentShader(BlockClover.id("core/move_vfx"))
      .withBindGroupLayout(FX_LAYOUT)
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(DepthStencilState.DEFAULT)
      .withCull(false)
      .withVertexBinding(0, FORMAT)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .build();
   public static final RenderPipeline FX_GLOW = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/move_vfx_glow_mask"))
      .withVertexShader(BlockClover.id("core/move_vfx"))
      .withFragmentShader(BlockClover.id("core/move_vfx"))
      .withShaderDefine("GLOW_PASS")
      .withBindGroupLayout(FX_LAYOUT)
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 15))
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
      .withCull(false)
      .withVertexBinding(0, FORMAT)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .build();
   public static final RenderPipeline FX_BLEND = blended("move_vfx_blend", BlendFunction.TRANSLUCENT, false);
   public static final RenderPipeline FX_ADD = blended("move_vfx_add", BlendFunction.LIGHTNING, false);
   public static final RenderPipeline FX_GLOW_BLEND = blended("move_vfx_glow_blend", BlendFunction.TRANSLUCENT, true);
   public static final RenderPipeline FP_WORN = RenderPipeline.builder(new Snippet[]{RenderPipelines.MATRICES_FOG_SNIPPET})
      .withLocation(BlockClover.id("pipeline/move_vfx_fp_worn"))
      .withVertexShader("core/entity")
      .withFragmentShader("core/entity")
      .withShaderDefine("EMISSIVE")
      .withShaderDefine("NO_OVERLAY")
      .withShaderDefine("NO_CARDINAL_LIGHTING")
      .withShaderDefine("ALPHA_CUTOUT", 0.5F)
      .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
      .withVertexBinding(0, DefaultVertexFormat.ENTITY)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .withDepthStencilState(DepthStencilState.DEFAULT)
      .withCull(false)
      .build();
   public static final RenderPipeline BLUR = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/move_vfx_blur"))
      .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
      .withFragmentShader(BlockClover.id("post/move_vfx_blur"))
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("VfxSource").withUniform("VfxBlur", UniformType.UNIFORM_BUFFER).build())
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 15))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   public static final RenderPipeline GLOW_COMPOSITE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/move_vfx_glow"))
      .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
      .withFragmentShader(BlockClover.id("post/move_vfx_glow"))
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("VfxGlow0").withSampler("VfxGlow1").build())
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.ADDITIVE), GpuFormat.RGBA8_UNORM, 7))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   public static final RenderPipeline GLOW_COMPOSITE_CAP = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/move_vfx_glow_cap"))
      .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
      .withFragmentShader(BlockClover.id("post/move_vfx_glow"))
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("VfxGlow0").withSampler("VfxGlow1").build())
      .withColorTargetState(
         new ColorTargetState(
            Optional.of(new BlendFunction(BlendFactor.ONE_MINUS_DST_COLOR, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)), GpuFormat.RGBA8_UNORM, 7
         )
      )
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();

   private static RenderPipeline blended(String name, BlendFunction blend, boolean glowMask) {
      Builder pipeline = RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id("pipeline/" + name))
         .withVertexShader(BlockClover.id("core/move_vfx"))
         .withFragmentShader(BlockClover.id("core/move_vfx"))
         .withShaderDefine("BLEND")
         .withBindGroupLayout(FX_LAYOUT)
         .withColorTargetState(new ColorTargetState(Optional.of(blend), GpuFormat.RGBA8_UNORM, 7))
         .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
         .withCull(false)
         .withVertexBinding(0, FORMAT)
         .withPrimitiveTopology(PrimitiveTopology.QUADS);
      if (glowMask) {
         pipeline.withShaderDefine("GLOW_PASS");
      }

      return pipeline.build();
   }

   private CloverVfxPipelines() {
   }

   static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(FX);
      event.registerPipeline(FX_GLOW);
      event.registerPipeline(FX_GLOW_BLEND);
      event.registerPipeline(FX_BLEND);
      event.registerPipeline(FX_ADD);
      event.registerPipeline(FP_WORN);
      event.registerPipeline(BLUR);
      event.registerPipeline(GLOW_COMPOSITE);
      event.registerPipeline(GLOW_COMPOSITE_CAP);
   }
}
