package net.arna.jcraft.client.registry;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import dev.architectury.platform.Platform;
import net.arna.jcraft.client.rendering.Phases;
import net.arna.jcraft.client.rendering.RenderHandler;
import net.arna.jcraft.platform.JPlatformUtils;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderStateShard.CullStateShard;
import net.minecraft.client.renderer.RenderStateShard.EmptyTextureStateShard;
import net.minecraft.client.renderer.RenderStateShard.ShaderStateShard;
import net.minecraft.client.renderer.RenderStateShard.TextureStateShard;
import net.minecraft.client.renderer.RenderStateShard.TransparencyStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class JRenderLayerRegistry extends RenderStateShard {
   public static final RenderType TRANSPARENT_BLOCK = createGenericRenderLayer(
      "jcraft",
      "transparent_block",
      DefaultVertexFormat.POSITION,
      Mode.QUADS,
      new ShaderStateShard(JPlatformUtils::getTest),
      Phases.NORMAL_TRANSPARENCY,
      TextureAtlas.LOCATION_PARTICLES
   );
   public static final RenderType RRRE = createGenericRenderLayer(
      "jcraft", "rrre", DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, new ShaderStateShard(JPlatformUtils::getRred), RenderStateShard.TRANSLUCENT_TRANSPARENCY
   );

   public JRenderLayerRegistry(String name, Runnable beginAction, Runnable endAction) {
      super(name, beginAction, endAction);
   }

   public static void init() {
   }

   public static RenderType createGenericRenderLayer(
      String modId, String name, VertexFormat format, Mode mode, ShaderStateShard shader, TransparencyStateShard transparency, ResourceLocation texture
   ) {
      return createGenericRenderLayer(modId + ":" + name, format, mode, shader, transparency, new TextureStateShard(texture, false, false));
   }

   public static RenderType createGenericRenderLayer(
      String modId, String name, VertexFormat format, Mode mode, ShaderStateShard shader, TransparencyStateShard transparency, EmptyTextureStateShard texture
   ) {
      return createGenericRenderLayer(modId + ":" + name, format, mode, shader, transparency, texture);
   }

   public static RenderType createGenericRenderLayer(
      String modId, String name, VertexFormat format, Mode mode, ShaderStateShard shader, TransparencyStateShard transparency
   ) {
      return createGenericRenderLayer(modId + ":" + name, format, mode, shader, transparency, NO_TEXTURE);
   }

   public static RenderType createGenericRenderLayer(
      String name, VertexFormat format, Mode mode, ShaderStateShard shader, TransparencyStateShard transparency, EmptyTextureStateShard texture
   ) {
      RenderType type = RenderType.create(
         name,
         format,
         mode,
         Platform.isModLoaded("sodium") ? 262144 : 256,
         false,
         false,
         CompositeState.builder().setShaderState(shader).setTransparencyState(transparency).setTextureState(texture).setCullState(new CullStateShard(true)).createCompositeState(true)
      );
      RenderHandler.addRenderLayer(type);
      return type;
   }
}
