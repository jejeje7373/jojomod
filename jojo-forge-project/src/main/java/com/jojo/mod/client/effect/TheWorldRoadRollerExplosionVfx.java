package com.jojo.mod.client.effect;

import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.entity.RoadRollerEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderGuiEvent.Pre;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TheWorldRoadRollerExplosionVfx {
   private static final double SEARCH_RADIUS = 128.0;
   private static final float START_TICK = 420.0F;
   private static final float END_TICK = 460.0F;
   private static final int FRAME_COUNT = 17;
   private static final float FRAME_TICKS = 2.0F;
   private static final float GIF_DURATION_TICKS = 34.0F;
   public static final float WORLD_SIZE = 12.6F;
   public static final float BOTTOM_OFFSET_Y = 0.1F;
   private static final int SOURCE_FRAME_SIZE = 200;
   private static final int ATLAS_PADDING = 2;
   private static final int ATLAS_CELL_SIZE = 204;
   private static final int ATLAS_COLUMNS = 5;
   private static final int ATLAS_ROWS = 4;
   private static final int ATLAS_WIDTH = 1020;
   private static final int ATLAS_HEIGHT = 816;
   private static final ResourceLocation EXPLOSION_ATLAS = new ResourceLocation("jojo", "textures/effect/road_roller_explosion_gif_atlas.png");
   private static TheWorldRoadRollerExplosionVfx.ScreenQuad pendingQuad;

   private TheWorldRoadRollerExplosionVfx() {
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_PARTICLES) {
         pendingQuad = null;
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && minecraft.player != null) {
            float partialTick = Mth.clamp(event.getPartialTick(), 0.0F, 1.0F);
            RoadRollerClientMovement.VisualFrame cinematicFrame = RoadRollerClientMovement.getLocalVisualFrame(partialTick);
            RoadRollerEntity roadRoller = null;
            float sequenceAge;
            Vec3 impactBase;
            if (cinematicFrame != null && cinematicFrame.age() >= 420.0F && cinematicFrame.age() < 454.0F) {
               sequenceAge = cinematicFrame.age();
               impactBase = cinematicFrame.roadRollerPosition();
            } else {
               roadRoller = findActiveExplosion(minecraft, partialTick);
               if (roadRoller == null) {
                  return;
               }

               sequenceAge = roadRoller.getVisualSequenceAge(partialTick);
               impactBase = roadRoller.getPosition(partialTick);
            }

            float age = sequenceAge - 420.0F;
            if (!(age < 0.0F) && !(age >= 34.0F) && !(age > 40.0F)) {
               int frame = Mth.clamp((int)Math.floor((double)(age / 2.0F)), 0, 16);
               TheWorldRoadRollerExplosionVfx.FrameUv uv = frameUv(frame);
               Camera camera = event.getCamera();
               Vec3 cameraPosition = camera.getPosition();
               Vec3 cameraRight = rotatedCameraAxis(camera, 1.0F, 0.0F, 0.0F);
               Vec3 cameraUp = rotatedCameraAxis(camera, 0.0F, 1.0F, 0.0F);
               Vec3 impact = impactBase.add(0.0, 0.10000000149011612, 0.0);
               Vec3 center = impact.add(0.0, 6.300000190734863, 0.0);
               Vec3 halfRight = cameraRight.scale(6.300000190734863);
               Vec3 halfUp = cameraUp.scale(6.300000190734863);
               Vec3 topLeft = center.subtract(halfRight).add(halfUp);
               Vec3 topRight = center.add(halfRight).add(halfUp);
               Vec3 bottomRight = center.add(halfRight).subtract(halfUp);
               Vec3 bottomLeft = center.subtract(halfRight).subtract(halfUp);
               PoseStack poseStack = event.getPoseStack();
               poseStack.pushPose();

               try {
                  poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
                  Matrix4f view = new Matrix4f(poseStack.last().pose());
                  Matrix4f projection = new Matrix4f(event.getProjectionMatrix());
                  int guiWidth = minecraft.getWindow().getGuiScaledWidth();
                  int guiHeight = minecraft.getWindow().getGuiScaledHeight();
                  if (guiWidth <= 0 || guiHeight <= 0) {
                     return;
                  }

                  TheWorldRoadRollerExplosionVfx.ScreenVertex v0 = project(view, projection, topLeft, guiWidth, guiHeight, uv.u0, uv.v0);
                  TheWorldRoadRollerExplosionVfx.ScreenVertex v1 = project(view, projection, topRight, guiWidth, guiHeight, uv.u1, uv.v0);
                  TheWorldRoadRollerExplosionVfx.ScreenVertex v2 = project(view, projection, bottomRight, guiWidth, guiHeight, uv.u1, uv.v1);
                  TheWorldRoadRollerExplosionVfx.ScreenVertex v3 = project(view, projection, bottomLeft, guiWidth, guiHeight, uv.u0, uv.v1);
                  if (v0 != null && v1 != null && v2 != null && v3 != null) {
                     pendingQuad = new TheWorldRoadRollerExplosionVfx.ScreenQuad(v0, v1, v2, v3);
                     return;
                  }
               } finally {
                  poseStack.popPose();
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderGuiPre(Pre event) {
      TheWorldRoadRollerExplosionVfx.ScreenQuad quad = pendingQuad;
      if (quad != null) {
         pendingQuad = null;
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null) {
            int previousDrawFramebuffer = GL11.glGetInteger(36006);
            int previousReadFramebuffer = GL11.glGetInteger(36010);
            minecraft.getMainRenderTarget().bindWrite(false);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, EXPLOSION_ATLAS);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            try {
               GuiGraphics graphics = event.getGuiGraphics();
               Matrix4f guiPose = graphics.pose().last().pose();
               BufferBuilder builder = Tesselator.getInstance().getBuilder();
               builder.begin(Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
               putVertex(builder, guiPose, quad.topLeft);
               putVertex(builder, guiPose, quad.topRight);
               putVertex(builder, guiPose, quad.bottomRight);
               putVertex(builder, guiPose, quad.bottomLeft);
               BufferUploader.drawWithShader(builder.end());
            } finally {
               RenderSystem.depthMask(true);
               RenderSystem.enableDepthTest();
               RenderSystem.enableCull();
               RenderSystem.disableBlend();
               RenderSystem.defaultBlendFunc();
               RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
               GL30.glBindFramebuffer(36009, previousDrawFramebuffer);
               GL30.glBindFramebuffer(36008, previousReadFramebuffer);
            }
         }
      }
   }

   private static RoadRollerEntity findActiveExplosion(Minecraft minecraft, float partialTick) {
      List<RoadRollerEntity> rollers = minecraft.level
         .getEntitiesOfClass(
            RoadRollerEntity.class,
            minecraft.player.getBoundingBox().inflate(128.0),
            roller -> roller.isAlive()
                  && !roller.isRemoved()
                  && roller.isSequenceActive()
                  && roller.getVisualSequenceAge(partialTick) >= 420.0F
                  && roller.getVisualSequenceAge(partialTick) < 454.0F
         );
      return rollers.isEmpty() ? null : rollers.stream().min(Comparator.comparingDouble(roller -> roller.distanceToSqr(minecraft.player))).orElse(null);
   }

   private static TheWorldRoadRollerExplosionVfx.ScreenVertex project(
      Matrix4f view, Matrix4f projection, Vec3 world, int guiWidth, int guiHeight, float u, float v
   ) {
      Vector4f clip = new Vector4f((float)world.x, (float)world.y, (float)world.z, 1.0F);
      view.transform(clip);
      projection.transform(clip);
      if (Float.isFinite(clip.x) && Float.isFinite(clip.y) && Float.isFinite(clip.z) && Float.isFinite(clip.w) && !(clip.w <= 1.0E-4F)) {
         float invW = 1.0F / clip.w;
         float ndcX = clip.x * invW;
         float ndcY = clip.y * invW;
         float screenX = (ndcX * 0.5F + 0.5F) * (float)guiWidth;
         float screenY = (0.5F - ndcY * 0.5F) * (float)guiHeight;
         return Float.isFinite(screenX) && Float.isFinite(screenY) ? new TheWorldRoadRollerExplosionVfx.ScreenVertex(screenX, screenY, u, v) : null;
      } else {
         return null;
      }
   }

   private static void putVertex(BufferBuilder builder, Matrix4f pose, TheWorldRoadRollerExplosionVfx.ScreenVertex vertex) {
      builder.vertex(pose, vertex.x, vertex.y, 0.0F).uv(vertex.u, vertex.v).color(255, 255, 255, 255).endVertex();
   }

   private static TheWorldRoadRollerExplosionVfx.FrameUv frameUv(int frame) {
      int col = frame % 5;
      int row = frame / 5;
      float leftPx = (float)(col * 204 + 2);
      float topPx = (float)(row * 204 + 2);
      float rightPx = leftPx + 200.0F;
      float bottomPx = topPx + 200.0F;
      return new TheWorldRoadRollerExplosionVfx.FrameUv(leftPx / 1020.0F, topPx / 816.0F, rightPx / 1020.0F, bottomPx / 816.0F);
   }

   private static Vec3 rotatedCameraAxis(Camera camera, float x, float y, float z) {
      Vector3f axis = new Vector3f(x, y, z);
      axis.rotate(camera.rotation());
      return new Vec3((double)axis.x(), (double)axis.y(), (double)axis.z()).normalize();
   }

   private static record FrameUv(float u0, float v0, float u1, float v1) {
   }

   private static final class ScreenQuad {
      private final TheWorldRoadRollerExplosionVfx.ScreenVertex topLeft;
      private final TheWorldRoadRollerExplosionVfx.ScreenVertex topRight;
      private final TheWorldRoadRollerExplosionVfx.ScreenVertex bottomRight;
      private final TheWorldRoadRollerExplosionVfx.ScreenVertex bottomLeft;

      private ScreenQuad(
         TheWorldRoadRollerExplosionVfx.ScreenVertex topLeft,
         TheWorldRoadRollerExplosionVfx.ScreenVertex topRight,
         TheWorldRoadRollerExplosionVfx.ScreenVertex bottomRight,
         TheWorldRoadRollerExplosionVfx.ScreenVertex bottomLeft
      ) {
         this.topLeft = topLeft;
         this.topRight = topRight;
         this.bottomRight = bottomRight;
         this.bottomLeft = bottomLeft;
      }
   }

   private static final class ScreenVertex {
      private final float x;
      private final float y;
      private final float u;
      private final float v;

      private ScreenVertex(float x, float y, float u, float v) {
         this.x = x;
         this.y = y;
         this.u = u;
         this.v = v;
      }
   }
}
