package net.arna.jcraft.client.renderer.effects;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.world.CommonShockwaveHandlerComponent;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderStateShard.TextureStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public class ShockwaveEffectRenderer {
   private static final Map<CommonShockwaveHandlerComponent.Shockwave.Type, List<ResourceLocation>> TEXTURES = new EnumMap<>(
      CommonShockwaveHandlerComponent.Shockwave.Type.class
   );
   private static final Function<ResourceLocation, RenderType> SHOCKWAVE_RENDER_TYPE = Util.memoize(ShockwaveEffectRenderer::createRenderType);
   private static final List<CommonShockwaveHandlerComponent.Shockwave> toRender;

   public static void render(PoseStack stack, Vec3 camPos, ClientLevel world, MultiBufferSource consumerProvider) {
      CommonShockwaveHandlerComponent shockwaveHandler = JComponentPlatformUtils.getShockwaveHandler(world);
      toRender.clear();
      toRender.addAll(shockwaveHandler.getShockwaves());

      for (CommonShockwaveHandlerComponent.Shockwave shockwave : toRender) {
         stack.pushPose();
         stack.translate(shockwave.getX() - camPos.x, shockwave.getY() - camPos.y, shockwave.getZ() - camPos.z);
         stack.mulPose(Axis.YP.rotationDegrees(-shockwave.getYaw()));
         stack.mulPose(Axis.XP.rotationDegrees(shockwave.getPitch()));
         Matrix4f mat = stack.last().pose();
         int blockLight = world.getBrightness(LightLayer.BLOCK, shockwave.getBlockPos());
         int skyLight = world.getBrightness(LightLayer.SKY, shockwave.getBlockPos());
         int light = LightTexture.pack(blockLight, skyLight);
         ResourceLocation texture = TEXTURES.get(shockwave.getType()).get(shockwave.getFrame());
         VertexConsumer vc = consumerProvider.getBuffer(SHOCKWAVE_RENDER_TYPE.apply(texture));
         float min = -0.5F * shockwave.getScale();
         float max = 0.5F * shockwave.getScale();
         vertex(vc, mat, min, min, 0.0F, 0.0F, 0.0F, light);
         vertex(vc, mat, max, min, 0.0F, 0.0F, 1.0F, light);
         vertex(vc, mat, max, max, 0.0F, 1.0F, 1.0F, light);
         vertex(vc, mat, min, max, 0.0F, 1.0F, 0.0F, light);
         stack.popPose();
      }
   }

   private static void vertex(VertexConsumer vc, Matrix4f matrix, float x, float y, float z, float u, float v, int light) {
      vc.vertex(matrix, x, y, z)
         .color(1.0F, 1.0F, 1.0F, 1.0F)
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(light)
         .normal(0.0F, 0.0F, 1.0F)
         .endVertex();
   }

   private static RenderType createRenderType(ResourceLocation texture) {
      CompositeState state = CompositeState.builder()
         .setShaderState(RenderType.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
         .setTextureState(new TextureStateShard(texture, false, false))
         .setTransparencyState(RenderType.TRANSLUCENT_TRANSPARENCY)
         .setLightmapState(RenderType.LIGHTMAP)
         .setOverlayState(RenderType.OVERLAY)
         .setCullState(RenderType.NO_CULL)
         .setWriteMaskState(RenderType.COLOR_WRITE)
         .createCompositeState(true);
      return RenderType.create("jcraft_shockwave", DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, 256, false, true, state);
   }

   static {
      for (CommonShockwaveHandlerComponent.Shockwave.Type type : CommonShockwaveHandlerComponent.Shockwave.Type.values()) {
         List<ResourceLocation> list = new ArrayList<>();

         for (int i = 0; i < 6; i++) {
            ResourceLocation id = JCraft.id("textures/effect/shockwave/" + type.getName() + "_" + i + ".png");
            list.add(id);
         }

         TEXTURES.put(type, list);
      }

      toRender = new ArrayList<>();
   }
}
