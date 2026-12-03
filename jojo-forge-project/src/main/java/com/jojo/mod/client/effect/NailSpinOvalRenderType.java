package com.jojo.mod.client.effect;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderStateShard.TextureStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.resources.ResourceLocation;

final class NailSpinOvalRenderType extends RenderType {
   private static final ResourceLocation TEX = new ResourceLocation("jojo", "textures/effect/tusk/nail_spin_oval.png");
   private static RenderType instance;

   private NailSpinOvalRenderType(String var1, VertexFormat var2, Mode var3, int var4, boolean var5, boolean var6, Runnable var7, Runnable var8) {
      super(var1, var2, var3, var4, var5, var6, var7, var8);
   }

   static RenderType get() {
      if (instance == null) {
         CompositeState var0 = CompositeState.builder()
            .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
            .setTextureState(new TextureStateShard(TEX, true, false))
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setCullState(RenderStateShard.NO_CULL)
            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .createCompositeState(false);
         instance = RenderType.create("jojo_nail_spin_oval_overlay", DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, 256, false, true, var0);
      }

      return instance;
   }
}
