package net.arna.jcraft.client.renderer.effects;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.client.ClientTickEvent.Client;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import net.arna.jcraft.client.JCraftClient;
import net.arna.jcraft.client.util.RenderUtils;
import net.arna.jcraft.common.attack.moves.kingcrimson.PredictionMove;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public class TimeErasePredictionEffectRenderer {
   private static int ticksLeft = 0;
   private static final Map<Entity, Vec3> predictions = new WeakHashMap<>();
   private static RenderTarget predictionsBuffer = Minecraft.getInstance().getMainRenderTarget();

   public static void init() {
      ClientTickEvent.CLIENT_POST.register((Client)client -> {
         if (ticksLeft < 0) {
            predictions.clear();
         } else {
            if (!Minecraft.getInstance().isPaused()) {
               ticksLeft--;
            }

            synchronized (predictions) {
               updatePredictions();
            }
         }
      });
      RenderSystem.recordRenderCall(() -> {
         Window window = Minecraft.getInstance().getWindow();
         predictionsBuffer = new TextureTarget(window.getWidth(), window.getHeight(), true, true);
      });
   }

   public static void startEffect(int length) {
      if (length <= 0) {
         throw new IllegalArgumentException("Length must be at least 1.");
      } else {
         ticksLeft = length;
         Minecraft client = Minecraft.getInstance();

         for (Entity entity : PredictionMove.getEntitiesToCatch(client.level, JCraftClient.getStandEntity(), client.player)) {
            predictions.put(entity, entity.position());
         }
      }
   }

   public static void stopEffect() {
      ticksLeft = -1;
      predictions.clear();
   }

   public static void render(PoseStack stack, Vec3 camPos, ClientLevel world, float tickDelta, MultiBufferSource pConsumers) {
      if (ticksLeft < 0) {
         if (ticksLeft == -1) {
            predictionsBuffer.clear(false);
            ticksLeft--;
         }
      } else {
         BufferSource consumers = (BufferSource)Objects.requireNonNull(pConsumers);
         consumers.endBatch(Sheets.solidBlockSheet());
         consumers.endBatch(Sheets.cutoutBlockSheet());
         predictionsBuffer.clear(false);
         predictionsBuffer.bindWrite(true);
         EntityRenderDispatcher entityRenderDispatcher = Minecraft.getInstance().getEntityRenderDispatcher();

         for (Entry<Entity, Vec3> prediction : predictions.entrySet()) {
            Entity entity = prediction.getKey();
            if (entity != null && entity.isAlive()) {
               Vec3 pos = prediction.getValue().subtract(camPos);
               BlockPos bPos = BlockPos.containing((Position)prediction.getValue());
               int blockLight = Math.max(entity.isOnFire() ? 15 : entity.level().getBrightness(LightLayer.BLOCK, bPos), 7);
               int skyLight = Math.max(entity.level().getBrightness(LightLayer.SKY, bPos), 7);
               entityRenderDispatcher.render(
                  entity,
                  pos.x,
                  pos.y - 0.1,
                  pos.z,
                  entity.getYRot(),
                  tickDelta,
                  stack,
                  consumers,
                  LightTexture.pack(blockLight, skyLight)
               );
            }
         }

         consumers.endLastBatch();
         consumers.endBatch(RenderType.entitySolid(TextureAtlas.LOCATION_BLOCKS));
         consumers.endBatch(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
         consumers.endBatch(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
         consumers.endBatch(RenderType.entitySmoothCutout(TextureAtlas.LOCATION_BLOCKS));
         consumers.endBatch(Sheets.solidBlockSheet());
         consumers.endBatch(Sheets.cutoutBlockSheet());
         Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
         Window window = Minecraft.getInstance().getWindow();
         RenderSystem.enableBlend();
         RenderSystem.disableCull();
         RenderSystem.disableDepthTest();
         RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
         RenderSystem.setShaderTexture(0, predictionsBuffer.getColorTextureId());
         RenderUtils.startOverlayRender();
         Tesselator tess = Tesselator.getInstance();
         BufferBuilder buffer = tess.getBuilder();
         buffer.begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
         Matrix4f projMatrix = RenderSystem.getProjectionMatrix();
         VertexSorting vSort = RenderSystem.getVertexSorting();
         Matrix4f flatProjMatrix = new Matrix4f().setOrtho(0.0F, (float)window.getWidth(), 0.0F, (float)window.getHeight(), 1000.0F, 20000.0F);
         RenderSystem.setProjectionMatrix(flatProjMatrix, VertexSorting.ORTHOGRAPHIC_Z);
         float r = 1.0F;
         float g = 0.0F;
         float b = 0.0F;
         float a = 0.33F;
         double width = (double)window.getWidth();
         double height = (double)window.getHeight();
         buffer.vertex(0.0, 0.0, 0.0).color(1.0F, 0.0F, 0.0F, 0.33F).uv(0.0F, 0.0F).endVertex();
         buffer.vertex(width, 0.0, 0.0).color(1.0F, 0.0F, 0.0F, 0.33F).uv(1.0F, 0.0F).endVertex();
         buffer.vertex(width, height, 0.0).color(1.0F, 0.0F, 0.0F, 0.33F).uv(1.0F, 1.0F).endVertex();
         buffer.vertex(0.0, height, 0.0).color(1.0F, 0.0F, 0.0F, 0.33F).uv(0.0F, 1.0F).endVertex();
         BufferUploader.drawWithShader(buffer.end());
         RenderSystem.setProjectionMatrix(projMatrix, vSort);
         RenderSystem.disableBlend();
         RenderSystem.enableDepthTest();
         RenderUtils.endOverlayRender();
      }
   }

   private static void updatePredictions() {
      PredictionMove.updatePredictions(predictions, ticksLeft);
   }
}
