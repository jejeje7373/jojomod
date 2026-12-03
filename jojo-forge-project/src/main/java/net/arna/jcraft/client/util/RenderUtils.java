package net.arna.jcraft.client.util;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.awt.Color;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.RenderType.CompositeRenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class RenderUtils {
   public static final int FULL_BRIGHT = 15728880;

   public static ShaderInstance getShader(RenderType type) {
      if (type instanceof CompositeRenderType compositeRenderType) {
         Optional<Supplier<ShaderInstance>> shader = compositeRenderType.state.shaderState.shader;
         if (shader.isPresent()) {
            return shader.get().get();
         }
      }

      return null;
   }

   public static void renderGuiQuad(BufferBuilder buffer, int x, int y, int width, int height, int red, int green, int blue, int alpha) {
      RenderSystem.setShader(GameRenderer::getPositionColorShader);
      buffer.begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
      buffer.vertex((double)x, (double)y, 0.0).color(red, green, blue, alpha).endVertex();
      buffer.vertex((double)x, (double)(y + height), 0.0).color(red, green, blue, alpha).endVertex();
      buffer.vertex((double)(x + width), (double)(y + height), 0.0).color(red, green, blue, alpha).endVertex();
      buffer.vertex((double)(x + width), (double)y, 0.0).color(red, green, blue, alpha).endVertex();
      BufferUploader.drawWithShader(buffer.end());
   }

   public static void vertexPos(VertexConsumer vertexConsumer, Matrix4f last, float x, float y, float z) {
      vertexConsumer.vertex(last, x, y, z).endVertex();
   }

   public static void vertexPosUV(VertexConsumer vertexConsumer, Matrix4f last, float x, float y, float z, float u, float v) {
      vertexConsumer.vertex(last, x, y, z).uv(u, v).endVertex();
   }

   public static void vertexPosUVLight(VertexConsumer vertexConsumer, Matrix4f last, float x, float y, float z, float u, float v, int light) {
      vertexConsumer.vertex(last, x, y, z).uv(u, v).uv2(light).endVertex();
   }

   public static void vertexPosColor(VertexConsumer vertexConsumer, Matrix4f last, float x, float y, float z, float r, float g, float b, float a) {
      vertexConsumer.vertex(last, x, y, z).color(r, g, b, a).endVertex();
   }

   public static void vertexPosColorUV(
      VertexConsumer vertexConsumer, Matrix4f last, float x, float y, float z, float r, float g, float b, float a, float u, float v
   ) {
      vertexConsumer.vertex(last, x, y, z).color(r, g, b, a).uv(u, v).endVertex();
   }

   public static void vertexPosColorUVLight(
      VertexConsumer vertexConsumer, Matrix4f last, float x, float y, float z, float r, float g, float b, float a, float u, float v, int light
   ) {
      vertexConsumer.vertex(last, x, y, z).color(r, g, b, a).uv(u, v).uv2(light).endVertex();
   }

   public static float distSqr(float... a) {
      float d = 0.0F;

      for (float f : a) {
         d += f * f;
      }

      return d;
   }

   public static float distance(float... a) {
      return Mth.sqrt(distSqr(a));
   }

   public static void renderBlockAtPosition(PoseStack matrixStack, Camera camera, Vec3 pos, ResourceLocation texture, float alpha) {
      renderBlockAtPosition(matrixStack, camera, pos, texture, alpha, GameRenderer::getPositionColorTexShader);
   }

   public static void renderBlock(PoseStack matrixStack, VertexConsumer vertexConsumer) {
      Matrix4f matrix4f = matrixStack.last().pose();
      renderSide(matrix4f, vertexConsumer, 0.0F, 1.0F, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F);
      renderSide(matrix4f, vertexConsumer, 0.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
      renderSide(matrix4f, vertexConsumer, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F);
      renderSide(matrix4f, vertexConsumer, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, 1.0F, 1.0F, 0.0F);
      renderSide(matrix4f, vertexConsumer, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F);
   }

   private static void renderSide(Matrix4f model, VertexConsumer vertices, float x1, float x2, float y1, float y2, float z1, float z2, float z3, float z4) {
      vertices.vertex(model, x1, y1, z1).endVertex();
      vertices.vertex(model, x2, y1, z2).endVertex();
      vertices.vertex(model, x2, y2, z3).endVertex();
      vertices.vertex(model, x1, y2, z4).endVertex();
   }

   public static void renderBlockAtPosition(
      PoseStack matrixStack, Camera camera, Vec3 pos, ResourceLocation texture, float alpha, Supplier<ShaderInstance> shader
   ) {
      matrixStack.pushPose();
      Vec3 transformedPos = pos.subtract(camera.getPosition());
      matrixStack.translate(transformedPos.x, transformedPos.y, transformedPos.z);
      Matrix4f positionMatrix = matrixStack.last().pose();
      Tesselator tesselator = Tesselator.getInstance();
      BufferBuilder buffer = tesselator.getBuilder();
      buffer.begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
      Color color = new Color(255, 255, 255);
      int intColor = color.getRGB();

      for (Direction direction : Direction.values()) {
         float x1 = direction != Direction.WEST && direction != Direction.DOWN && direction != Direction.NORTH ? 0.0F : 1.0F;
         float x2 = direction != Direction.EAST && direction != Direction.UP && direction != Direction.SOUTH ? 0.0F : 1.0F;
         float y1 = direction != Direction.DOWN && direction != Direction.NORTH && direction != Direction.WEST ? 0.0F : 1.0F;
         float y2 = direction != Direction.UP && direction != Direction.SOUTH && direction != Direction.EAST ? 0.0F : 1.0F;
         float z1 = direction != Direction.NORTH && direction != Direction.UP && direction != Direction.WEST ? 0.0F : 1.0F;
         float z2 = direction != Direction.SOUTH && direction != Direction.DOWN && direction != Direction.EAST ? 0.0F : 1.0F;
         buffer.vertex(positionMatrix, x1, y1, z1).color(intColor).uv(0.0F, 1.0F).endVertex();
         buffer.vertex(positionMatrix, x1, y2, z2).color(intColor).uv(0.0F, 0.0F).endVertex();
         buffer.vertex(positionMatrix, x2, y2, z2).color(intColor).uv(1.0F, 0.0F).endVertex();
         buffer.vertex(positionMatrix, x2, y1, z1).color(intColor).uv(1.0F, 1.0F).endVertex();
      }

      RenderSystem.setShader(shader);
      RenderSystem.setShaderTexture(0, texture);
      tesselator.end();
      matrixStack.popPose();
   }

   public static void startOverlayRender() {
      Window window = Minecraft.getInstance().getWindow();
      RenderSystem.backupProjectionMatrix();
      float fov = (float)Math.toRadians(45.0);
      float aspectRatio = (float)window.getGuiScaledWidth() / (float)window.getGuiScaledHeight();
      float zNear = 1000.0F;
      float zFar = 3000.0F;
      Matrix4f projectionMatrix = new Matrix4f().perspective(fov, aspectRatio, 1000.0F, 3000.0F);
      RenderSystem.setProjectionMatrix(projectionMatrix, VertexSorting.ORTHOGRAPHIC_Z);
      PoseStack mvStack = RenderSystem.getModelViewStack();
      mvStack.pushPose();
      mvStack.setIdentity();
      mvStack.translate(0.0, 0.0, -2000.0);
      RenderSystem.applyModelViewMatrix();
   }

   public static void endOverlayRender() {
      RenderSystem.restoreProjectionMatrix();
      RenderSystem.getModelViewStack().popPose();
   }

   private RenderUtils() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
