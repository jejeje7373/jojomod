package net.arna.jcraft.client.renderer.effects;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.function.Function;
import net.arna.jcraft.api.splatter.JSplatterManager;
import net.arna.jcraft.api.splatter.SplatterRotation;
import net.arna.jcraft.common.splatter.SplatterSection;
import net.arna.jcraft.common.util.JUtils;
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
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

public class SplatterEffectRenderer {
   private static final Function<ResourceLocation, RenderType> SPLATTER_RENDER_TYPE = Util.memoize(SplatterEffectRenderer::createRenderType);

   public static void render(PoseStack matrices, Vec3 camPos, ClientLevel world, float tickDelta, MultiBufferSource bufferSource) {
      JSplatterManager splatterManager = JUtils.getSplatterManager(world);
      splatterManager.iterateSplatters(splatter -> {
         if (!splatter.isRemoved()) {
            VertexConsumer vc = bufferSource.getBuffer(SPLATTER_RENDER_TYPE.apply(splatter.getTexture()));
            float alpha = splatter.getStrength(tickDelta);

            for (SplatterSection section : splatter.getSections()) {
               if (!section.isRemoved()) {
                  renderSection(section, vc, matrices, camPos, alpha, splatter.getOffset(), splatter.getRotation());
               }
            }
         }
      });
   }

   private static void renderSection(
      SplatterSection section, VertexConsumer vc, PoseStack matrices, Vec3 camPos, float alpha, float offset, SplatterRotation rotation
   ) {
      matrices.pushPose();
      Vector3f offsetVec = section.getDirection().step();
      offsetVec.mul(offset, offset, offset);
      matrices.translate(offsetVec.x(), offsetVec.y(), offsetVec.z());
      Matrix4f m = matrices.last().pose();
      int blockLight = section.getWorld().getBrightness(LightLayer.BLOCK, section.getBlockPos());
      int skyLight = section.getWorld().getBrightness(LightLayer.SKY, section.getBlockPos());
      int light = LightTexture.pack(blockLight, skyLight);
      Vec2 minUv = section.getMinUv();
      Vec2 maxUv = section.getMaxUv();
      float[] rTL = rotation.rotateUv(minUv.x, minUv.y);
      float[] rTR = rotation.rotateUv(maxUv.x, minUv.y);
      float[] rBR = rotation.rotateUv(maxUv.x, maxUv.y);
      float[] rBL = rotation.rotateUv(minUv.x, maxUv.y);
      Vector3d min = new Vector3d(section.getMinPos()).sub(camPos.x(), camPos.y(), camPos.z());
      float minX = (float)min.x();
      float minY = (float)min.y();
      float minZ = (float)min.z();
      Vector3d max = new Vector3d(section.getMaxPos()).sub(camPos.x(), camPos.y(), camPos.z());
      float maxX = (float)max.x();
      float maxY = (float)max.y();
      float maxZ = (float)max.z();
      Vector3f normal = section.getDirection().step();
      float nx = normal.x();
      float ny = normal.y();
      float nz = normal.z();
      switch (section.getDirection()) {
         case UP:
            vertex(vc, m, minX, minY, minZ, rTL[0], rTL[1], alpha, light, nx, ny, nz);
            vertex(vc, m, maxX, minY, minZ, rTR[0], rTR[1], alpha, light, nx, ny, nz);
            vertex(vc, m, maxX, minY, maxZ, rBR[0], rBR[1], alpha, light, nx, ny, nz);
            vertex(vc, m, minX, minY, maxZ, rBL[0], rBL[1], alpha, light, nx, ny, nz);
            break;
         case DOWN:
            vertex(vc, m, maxX, minY, minZ, rTR[0], rTR[1], alpha, light, nx, ny, nz);
            vertex(vc, m, minX, minY, minZ, rTL[0], rTL[1], alpha, light, nx, ny, nz);
            vertex(vc, m, minX, minY, maxZ, rBL[0], rBL[1], alpha, light, nx, ny, nz);
            vertex(vc, m, maxX, minY, maxZ, rBR[0], rBR[1], alpha, light, nx, ny, nz);
            break;
         case NORTH:
            vertex(vc, m, minX, minY, minZ, rTL[0], rTL[1], alpha, light, nx, ny, nz);
            vertex(vc, m, minX, maxY, minZ, rBL[0], rBL[1], alpha, light, nx, ny, nz);
            vertex(vc, m, maxX, maxY, minZ, rBR[0], rBR[1], alpha, light, nx, ny, nz);
            vertex(vc, m, maxX, minY, minZ, rTR[0], rTR[1], alpha, light, nx, ny, nz);
            break;
         case EAST:
            vertex(vc, m, maxX, minY, minZ, rTR[0], rTR[1], alpha, light, nx, ny, nz);
            vertex(vc, m, maxX, maxY, minZ, rTL[0], rTL[1], alpha, light, nx, ny, nz);
            vertex(vc, m, maxX, maxY, maxZ, rBL[0], rBL[1], alpha, light, nx, ny, nz);
            vertex(vc, m, maxX, minY, maxZ, rBR[0], rBR[1], alpha, light, nx, ny, nz);
            break;
         case SOUTH:
            vertex(vc, m, minX, minY, maxZ, rBL[0], rBL[1], alpha, light, nx, ny, nz);
            vertex(vc, m, maxX, minY, maxZ, rBR[0], rBR[1], alpha, light, nx, ny, nz);
            vertex(vc, m, maxX, maxY, maxZ, rTR[0], rTR[1], alpha, light, nx, ny, nz);
            vertex(vc, m, minX, maxY, maxZ, rTL[0], rTL[1], alpha, light, nx, ny, nz);
            break;
         case WEST:
            vertex(vc, m, minX, minY, minZ, rTL[0], rTL[1], alpha, light, nx, ny, nz);
            vertex(vc, m, minX, minY, maxZ, rBL[0], rBL[1], alpha, light, nx, ny, nz);
            vertex(vc, m, minX, maxY, maxZ, rBR[0], rBR[1], alpha, light, nx, ny, nz);
            vertex(vc, m, minX, maxY, minZ, rTR[0], rTR[1], alpha, light, nx, ny, nz);
      }

      matrices.popPose();
   }

   private static void vertex(
      VertexConsumer vc, Matrix4f matrix, float x, float y, float z, float u, float v, float alpha, int light, float nx, float ny, float nz
   ) {
      vc.vertex(matrix, x, y, z)
         .color(1.0F, 1.0F, 1.0F, alpha)
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(light)
         .normal(nx, ny, nz)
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
      return RenderType.create("jcraft_splatter", DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, 256, true, true, state);
   }
}
