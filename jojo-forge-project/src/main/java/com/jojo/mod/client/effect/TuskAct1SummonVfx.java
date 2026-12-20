package com.jojo.mod.client.effect;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderStateShard.ShaderStateShard;
import net.minecraft.client.renderer.RenderStateShard.TextureStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderGuiEvent.Post;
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
public final class TuskAct1SummonVfx {
   private static final int FLIPBOOK_COLUMNS = 4;
   private static final int FLIPBOOK_ROWS = 4;
   private static final int FLIPBOOK_FRAME_COUNT = 16;
   private static final int SECONDARY_FLIPBOOK_FRAME_COUNT = 10;
   private static final float FLIPBOOK_FRAME_TICKS = 1.0F;
   private static final float FLIPBOOK_DURATION_TICKS = 16.0F;
   private static final float BURST_START_TICKS = 16.0F;
   private static final float BURST_DURATION_TICKS = 7.0F;
   private static final float STAND_REVEAL_START_TICKS = 18.25F;
   private static final float STAND_REVEAL_DURATION_TICKS = 4.0F;
   private static final float FLIPBOOK_HALF_SIZE = 0.92F;
   private static final float SECONDARY_START_HALF_SIZE = 1.92F;
   private static final float SECONDARY_END_HALF_SIZE = 0.002F;
   private static final float SECONDARY_CLOCKWISE_ROTATIONS = 1.0F;
   private static final float BURST_START_HALF_SIZE = 0.018F;
   private static final float BURST_END_HALF_SIZE = 1.52F;
   private static final float ACT2_ACCENT_COUNTER_ROTATIONS = 0.14F;
   private static final float ACT3_ACCENT_GROW_START_TICKS = 16.0F;
   private static final float ACT3_ACCENT_GROW_DURATION_TICKS = 5.0F;
   private static final float ACT3_ACCENT_SHRINK_START_TICKS = 21.0F;
   private static final float ACT3_ACCENT_SHRINK_DURATION_TICKS = 7.0F;
   private static final float ACT3_ACCENT_END_TICKS = 28.0F;
   private static final float ACT3_FRAGMENT_START_TICKS = 21.0F;
   private static final float ACT3_FRAGMENT_EMISSION_TICKS = 4.0F;
   private static final float ACT3_FRAGMENT_LIFETIME_TICKS = 7.0F;
   private static final float ACT3_FRAGMENT_END_TICKS = 32.0F;
   private static final float ACT3_EXPAND_START_TICKS = 32.0F;
   private static final float ACT3_EXPAND_DURATION_TICKS = 6.0F;
   private static final float ACT3_FINAL_EARLY_OVERLAP_TICKS = 2.0F;
   private static final float ACT3_FINAL_FLIPBOOK_START_TICKS = 36.0F;
   private static final float ACT3_FINAL_FRAME_TICKS = 1.0F;
   private static final float ACT3_FINAL_PLAYBACK_TICKS = 16.0F;
   private static final float ACT3_FINAL_FADE_TICKS = 4.0F;
   private static final float ACT3_FINAL_RESIDUAL_TICKS = 40.0F;
   private static final float ACT3_FINAL_DURATION_TICKS = 20.0F;
   private static final float ACT3_FINAL_VISIBLE_DURATION_TICKS = 60.0F;
   private static final float ACT3_FRAGMENT_START_HALF_SIZE = 0.014F;
   private static final float ACT3_FRAGMENT_END_HALF_SIZE = 0.082F;
   private static final float ACT3_FRAGMENT_MIN_DISTANCE = 0.02F;
   private static final float ACT3_FRAGMENT_MAX_DISTANCE = 1.02F;
   private static final float ACT3_EXPAND_START_HALF_SIZE = 0.025F;
   private static final float ACT3_EXPAND_END_HALF_SIZE = 1.72F;
   private static final float ACT3_EXPAND_ASPECT = 1.0690789F;
   private static final float ACT3_FINAL_START_HALF_SIZE = 0.36F;
   private static final float ACT3_FINAL_END_HALF_SIZE = 1.09F;
   private static final float ACT3_FINAL_TAIL_END_SCALE = 0.92F;
   private static final float ACT3_FINAL_TAIL_REMAINING_ALPHA = 0.42F;
   private static final float ACT3_FINAL_TAIL_ROTATIONS = -0.72F;
   private static final float ACT3_FINAL_RESIDUAL_END_SCALE = 0.16F;
   private static final float ACT3_FINAL_RESIDUAL_ROTATIONS = -0.95F;
   private static final float ACT4_SPARKLE_START_TICKS = 21.0F;
   private static final float ACT4_SPARKLE_DURATION_TICKS = 11.0F;
   private static final float ACT4_SPARKLE_START_HALF_SIZE = 0.88F;
   private static final float ACT4_SPARKLE_END_HALF_SIZE = 1.16F;
   private static final float ACT4_SPARKLE_FLASH_CYCLES = 3.0F;
   public static double ACT1_VFX_CENTER_RIGHT = 0.0;
   public static double ACT1_VFX_CENTER_UP = 1.36;
   public static double ACT1_VFX_CENTER_FORWARD = 0.0;
   public static double ACT2_VFX_CENTER_RIGHT = 0.03439946055;
   public static double ACT2_VFX_CENTER_UP = 1.10157534023;
   public static double ACT2_VFX_CENTER_FORWARD = 0.1146954543;
   public static double ACT3_VFX_CENTER_RIGHT = 0.0;
   public static double ACT3_VFX_CENTER_UP = 1.45;
   public static double ACT3_VFX_CENTER_FORWARD = 0.0;
   public static double ACT4_VFX_CENTER_RIGHT = -0.32;
   public static double ACT4_VFX_CENTER_UP = 1.65;
   public static double ACT4_VFX_CENTER_FORWARD = 0.0;
   private static final Map<Integer, TuskAct1SummonVfx.CapturedModelCenter> ACT4_V_MODEL_CENTERS = new HashMap<>();
   private static final long ACT4_V_CAPTURE_MAX_AGE_TICKS = 2L;
   private static final double ACT4_V_CAPTURE_MAX_DEVIATION = 1.75;
   private static final double SEARCH_RADIUS = 192.0;
   private static final List<TuskAct1SummonVfx.ScreenQuad> SCREEN_OVERLAY_QUADS = new ArrayList<>();
   private static int screenOverlaySequence;
   private static final ResourceLocation FLIPBOOK_TEXTURE = new ResourceLocation("jojo", "textures/effect/tusk/tusk1.png");
   private static final ResourceLocation SECONDARY_FLIPBOOK_TEXTURE = new ResourceLocation("jojo", "textures/effect/tusk/tusk1-2.png");
   private static final ResourceLocation BURST_TEXTURE = new ResourceLocation("jojo", "textures/effect/tusk/tusk1-1.png");
   private static final ResourceLocation ACT2_ACCENT_TEXTURE = new ResourceLocation("jojo", "textures/effect/tusk/tusk2.png");
   private static final ResourceLocation ACT3_FRAGMENT_TEXTURE = new ResourceLocation("jojo", "textures/effect/tusk/tusk3.png");
   private static final ResourceLocation ACT3_EXPAND_TEXTURE = new ResourceLocation("jojo", "textures/effect/tusk/tusk3-1.png");
   private static final ResourceLocation ACT3_FINAL_TEXTURE = new ResourceLocation("jojo", "textures/effect/tusk/tusk3-2.png");
   private static final ResourceLocation ACT4_SPARKLE_TEXTURE = new ResourceLocation("jojo", "textures/effect/tusk/tusk4.png");
   private static final BufferSource UNDER_FRAGMENT_BUFFERS = MultiBufferSource.immediate(new BufferBuilder(4096));
   private static final BufferSource UNDER_FINAL_BUFFERS = MultiBufferSource.immediate(new BufferBuilder(4096));
   private static final RenderType UNDER_FRAGMENT_TYPE = TuskAct1SummonVfx.WorldDepthVfxRenderType.create(
      "jojo_tusk_summon_fragments_under", ACT3_FRAGMENT_TEXTURE
   );
   private static final RenderType UNDER_FINAL_TYPE = TuskAct1SummonVfx.WorldDepthVfxRenderType.create("jojo_tusk_summon_final_under", ACT3_FINAL_TEXTURE);
   private static final Set<UUID> ACT4_V_STENCIL_OWNERS = new HashSet<>();
   private static final BufferBuilder ACT4_V_STENCIL_BUILDER = new BufferBuilder(262144);
   private static final float ORIGINAL_R = 1.0F;
   private static final float ORIGINAL_G = 1.0F;
   private static final float ORIGINAL_B = 1.0F;
   private static final float MAIN_FLIPBOOK_ALPHA = 1.0F;
   private static final float SECONDARY_FLIPBOOK_ALPHA = 1.0F;

   private TuskAct1SummonVfx() {
   }

   public static boolean isPresentationActive(TuskStandEntity stand) {
      return stand != null && stand.getAct() >= 1 && stand.getAct() <= 4 && stand.isSummonPresentationActive();
   }

   private static boolean isVisualPresentationActive(TuskStandEntity stand) {
      if (stand != null && stand.getAct() >= 1 && stand.getAct() <= 4) {
         float visualDuration = stand.getSummonPresentationDurationTicks();
         if (stand.getAct() >= 3) {
            visualDuration += 40.0F;
         }

         return stand.isSummonPresentationActive(visualDuration);
      } else {
         return false;
      }
   }

   public static float getStandRevealAlpha(TuskStandEntity stand, float partialTick) {
      if (!isPresentationActive(stand)) {
         return 1.0F;
      } else {
         float age = summonAge(stand, partialTick);
         float reveal = Mth.clamp((age - 18.25F) / 4.0F, 0.0F, 1.0F);
         return smootherStep(reveal);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      Stage stage = event.getStage();
      if (stage == Stage.AFTER_SKY || stage == Stage.AFTER_ENTITIES || stage == Stage.AFTER_PARTICLES) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null || minecraft.player == null) {
            ACT4_V_STENCIL_OWNERS.clear();
            if (stage == Stage.AFTER_PARTICLES) {
               SCREEN_OVERLAY_QUADS.clear();
            }
         } else if (stage == Stage.AFTER_SKY) {
            prepareAct4VPlayerStencil(minecraft);
         } else {
            List<TuskStandEntity> stands = minecraft.level
               .getEntitiesOfClass(
                  TuskStandEntity.class,
                  minecraft.player.getBoundingBox().inflate(192.0),
                  stand -> stand.isAlive()
                        && !stand.isRemoved()
                        && (!stand.isVisuallyHidden() || stand.usesAct4VSummonPresentationAnchor())
                        && isVisualPresentationActive(stand)
               );
            if (stands.isEmpty()) {
               if (stage == Stage.AFTER_PARTICLES) {
                  SCREEN_OVERLAY_QUADS.clear();
               }
            } else {
               if (stage == Stage.AFTER_ENTITIES) {
                  renderDepthOccludedUnderLayers(event, stands);
               } else {
                  captureScreenOverlay(event, minecraft, stands);
               }
            }
         }
      }
   }

   private static void prepareAct4VPlayerStencil(Minecraft minecraft) {
      ACT4_V_STENCIL_OWNERS.clear();

      for (TuskStandEntity stand : minecraft.level
         .getEntitiesOfClass(
            TuskStandEntity.class,
            minecraft.player.getBoundingBox().inflate(192.0),
            standx -> standx.isAlive() && !standx.isRemoved() && isVisualPresentationActive(standx) && usesAct4VForegroundPass(standx)
         )) {
         Player owner = stand.getOwnerPlayer();
         if (owner != null && !owner.isRemoved()) {
            ACT4_V_STENCIL_OWNERS.add(owner.getUUID());
         }
      }

      if (!ACT4_V_STENCIL_OWNERS.isEmpty()) {
         RenderTarget mainTarget = minecraft.getMainRenderTarget();
         mainTarget.enableStencil();
         int previousDrawFramebuffer = GL11.glGetInteger(36006);
         int previousReadFramebuffer = GL11.glGetInteger(36010);
         mainTarget.bindWrite(false);

         try {
            GL11.glEnable(2960);
            GL11.glStencilMask(255);
            GL11.glClearStencil(0);
            GL11.glClear(1024);
            GL11.glStencilMask(0);
            GL11.glDisable(2960);
         } finally {
            GL30.glBindFramebuffer(36009, previousDrawFramebuffer);
            GL30.glBindFramebuffer(36008, previousReadFramebuffer);
         }
      }
   }

   public static boolean shouldWriteAct4VPlayerStencil(AbstractClientPlayer player) {
      return player != null && !player.isRemoved() && ACT4_V_STENCIL_OWNERS.contains(player.getUUID());
   }

   public static void writeAct4VPlayerStencil(PlayerModel<AbstractClientPlayer> model, PoseStack poseStack, AbstractClientPlayer player, int packedLight) {
      if (shouldWriteAct4VPlayerStencil(player)) {
         Minecraft minecraft = Minecraft.getInstance();
         RenderTarget mainTarget = minecraft.getMainRenderTarget();
         if (mainTarget.isStencilEnabled()) {
            int previousDrawFramebuffer = GL11.glGetInteger(36006);
            int previousReadFramebuffer = GL11.glGetInteger(36010);
            mainTarget.bindWrite(false);
            GL11.glEnable(2960);
            GL11.glStencilMask(255);
            GL11.glStencilFunc(519, 1, 255);
            GL11.glStencilOp(7680, 7680, 7681);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getRendertypeEntityCutoutNoCullShader);
            RenderSystem.setShaderTexture(0, player.getSkinTextureLocation());
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            try {
               ACT4_V_STENCIL_BUILDER.begin(Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
               model.renderToBuffer(poseStack, ACT4_V_STENCIL_BUILDER, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
               BufferUploader.drawWithShader(ACT4_V_STENCIL_BUILDER.end());
            } finally {
               RenderSystem.colorMask(true, true, true, true);
               RenderSystem.depthMask(true);
               RenderSystem.enableDepthTest();
               RenderSystem.enableCull();
               RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
               GL11.glStencilMask(0);
               GL11.glStencilFunc(519, 0, 255);
               GL11.glStencilOp(7680, 7680, 7680);
               GL11.glDisable(2960);
               GL30.glBindFramebuffer(36009, previousDrawFramebuffer);
               GL30.glBindFramebuffer(36008, previousReadFramebuffer);
            }
         }
      }
   }

   private static boolean usesAct4VForegroundPass(TuskStandEntity stand) {
      return stand != null && stand.getAct() == 4 && stand.usesAct4VSummonPresentationAnchor();
   }

   private static void renderDepthOccludedUnderLayers(RenderLevelStageEvent event, List<TuskStandEntity> stands) {
      Camera camera = event.getCamera();
      Vec3 cameraPosition = camera.getPosition();
      Vec3 cameraRight = rotatedCameraAxis(camera, 1.0F, 0.0F, 0.0F);
      Vec3 cameraUp = rotatedCameraAxis(camera, 0.0F, 1.0F, 0.0F);
      float partialTick = event.getPartialTick();
      PoseStack stack = event.getPoseStack();
      stack.pushPose();
      stack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);

      try {
         Matrix4f pose = stack.last().pose();
         VertexConsumer fragmentConsumer = UNDER_FRAGMENT_BUFFERS.getBuffer(UNDER_FRAGMENT_TYPE);
         VertexConsumer finalConsumer = UNDER_FINAL_BUFFERS.getBuffer(UNDER_FINAL_TYPE);

         for (TuskStandEntity stand : stands) {
            if (stand.getAct() >= 3 && stand.getAct() <= 4) {
               Player owner = stand.getOwnerPlayer();
               if (owner != null) {
                  float age = summonAge(stand, partialTick);
                  Vec3 center = getCurrentFrameBodyCenter(stand, owner, partialTick);
                  renderAct3Fragments(pose, fragmentConsumer, stand, owner, center, cameraRight, cameraUp, age, partialTick);
                  renderAct3FinalFlipbook(pose, finalConsumer, center, cameraRight, cameraUp, age);
               }
            }
         }
      } finally {
         UNDER_FRAGMENT_BUFFERS.endBatch(UNDER_FRAGMENT_TYPE);
         UNDER_FINAL_BUFFERS.endBatch(UNDER_FINAL_TYPE);
         stack.popPose();
      }
   }

   private static void captureScreenOverlay(RenderLevelStageEvent event, Minecraft minecraft, List<TuskStandEntity> stands) {
      List<TuskAct1SummonVfx.ScreenQuad> captured = new ArrayList<>();
      screenOverlaySequence = 0;
      Matrix4f projection = new Matrix4f(event.getProjectionMatrix());
      int guiWidth = minecraft.getWindow().getGuiScaledWidth();
      int guiHeight = minecraft.getWindow().getGuiScaledHeight();
      float stableVerticalScale = stableVerticalProjectionScale(minecraft);
      float stableHorizontalScale = stableVerticalScale / Math.max(0.001F, (float)guiWidth / (float)Math.max(1, guiHeight));
      if (RaceCinematicClientState.isActive()) {
         if (Math.abs(projection.m11()) > 1.0E-4F && Math.abs(projection.m00()) > 1.0E-4F) {
            stableVerticalScale = Math.abs(projection.m11());
            stableHorizontalScale = Math.abs(projection.m00());
         }
      }
      Camera camera = event.getCamera();
      Vec3 cameraPosition = camera.getPosition();
      Vec3 cameraRight = rotatedCameraAxis(camera, 1.0F, 0.0F, 0.0F);
      Vec3 cameraUp = rotatedCameraAxis(camera, 0.0F, 1.0F, 0.0F);
      float partialTick = event.getPartialTick();
      PoseStack stack = event.getPoseStack();
      stack.pushPose();

      try {
         stack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
         Matrix4f pose = stack.last().pose();

         for (TuskStandEntity stand : stands) {
            Player owner = stand.getOwnerPlayer();
            if (owner != null) {
               boolean usePlayerStencil = usesAct4VForegroundPass(stand);
               TuskAct1SummonVfx.ScreenCaptureConsumer secondaryConsumer = new TuskAct1SummonVfx.ScreenCaptureConsumer(
                  captured, SECONDARY_FLIPBOOK_TEXTURE, 0, projection, stableHorizontalScale, stableVerticalScale, guiWidth, guiHeight, usePlayerStencil
               );
               TuskAct1SummonVfx.ScreenCaptureConsumer flipbookConsumer = new TuskAct1SummonVfx.ScreenCaptureConsumer(
                  captured, FLIPBOOK_TEXTURE, 1, projection, stableHorizontalScale, stableVerticalScale, guiWidth, guiHeight, usePlayerStencil
               );
               TuskAct1SummonVfx.ScreenCaptureConsumer burstConsumer = new TuskAct1SummonVfx.ScreenCaptureConsumer(
                  captured, BURST_TEXTURE, 2, projection, stableHorizontalScale, stableVerticalScale, guiWidth, guiHeight, usePlayerStencil
               );
               TuskAct1SummonVfx.ScreenCaptureConsumer act2AccentConsumer = new TuskAct1SummonVfx.ScreenCaptureConsumer(
                  captured, ACT2_ACCENT_TEXTURE, 3, projection, stableHorizontalScale, stableVerticalScale, guiWidth, guiHeight, usePlayerStencil
               );
               TuskAct1SummonVfx.ScreenCaptureConsumer expandConsumer = new TuskAct1SummonVfx.ScreenCaptureConsumer(
                  captured, ACT3_EXPAND_TEXTURE, 4, projection, stableHorizontalScale, stableVerticalScale, guiWidth, guiHeight, usePlayerStencil
               );
               TuskAct1SummonVfx.ScreenCaptureConsumer act4SparkleConsumer = new TuskAct1SummonVfx.ScreenCaptureConsumer(
                  captured, ACT4_SPARKLE_TEXTURE, 5, projection, stableHorizontalScale, stableVerticalScale, guiWidth, guiHeight, usePlayerStencil
               );
               renderSummon(
                  pose,
                  flipbookConsumer,
                  secondaryConsumer,
                  act2AccentConsumer,
                  burstConsumer,
                  expandConsumer,
                  act4SparkleConsumer,
                  stand,
                  cameraRight,
                  cameraUp,
                  partialTick
               );
            }
         }
      } finally {
         stack.popPose();
      }

      captured.sort(Comparator.comparingInt(TuskAct1SummonVfx.ScreenQuad::layer).thenComparingInt(TuskAct1SummonVfx.ScreenQuad::sequence));
      SCREEN_OVERLAY_QUADS.clear();
      SCREEN_OVERLAY_QUADS.addAll(captured);
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderGuiPre(Pre event) {
      if (!RaceCinematicClientState.isActive()) {
         renderCapturedScreenOverlay(event.getGuiGraphics());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderGuiPost(Post event) {
      if (RaceCinematicClientState.isActive()) {
         renderCapturedScreenOverlay(event.getGuiGraphics());
      }
   }

   private static void renderCapturedScreenOverlay(GuiGraphics graphics) {
      if (!SCREEN_OVERLAY_QUADS.isEmpty()) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            SCREEN_OVERLAY_QUADS.clear();
         } else {
            int previousDrawFramebuffer = GL11.glGetInteger(36006);
            int previousReadFramebuffer = GL11.glGetInteger(36010);
            minecraft.getMainRenderTarget().bindWrite(false);
            boolean stencilAvailable = minecraft.getMainRenderTarget().isStencilEnabled() && !ACT4_V_STENCIL_OWNERS.isEmpty();
            boolean stencilTestEnabled = false;
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            try {
               Matrix4f guiPose = graphics.pose().last().pose();
               BufferBuilder builder = Tesselator.getInstance().getBuilder();

               for (TuskAct1SummonVfx.ScreenQuad quad : SCREEN_OVERLAY_QUADS) {
                  boolean needsStencil = stencilAvailable && quad.usePlayerStencil();
                  if (needsStencil != stencilTestEnabled) {
                     if (needsStencil) {
                        GL11.glEnable(2960);
                        GL11.glStencilMask(0);
                        GL11.glStencilFunc(517, 1, 255);
                        GL11.glStencilOp(7680, 7680, 7680);
                     } else {
                        GL11.glStencilMask(255);
                        GL11.glStencilFunc(519, 0, 255);
                        GL11.glStencilOp(7680, 7680, 7680);
                        GL11.glDisable(2960);
                     }

                     stencilTestEnabled = needsStencil;
                  }

                  drawScreenQuad(builder, guiPose, quad);
               }
            } finally {
               if (stencilTestEnabled) {
                  GL11.glStencilMask(255);
                  GL11.glStencilFunc(519, 0, 255);
                  GL11.glStencilOp(7680, 7680, 7680);
                  GL11.glDisable(2960);
               }

               RenderSystem.depthMask(true);
               RenderSystem.enableDepthTest();
               RenderSystem.enableCull();
               RenderSystem.disableBlend();
               RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
               GL30.glBindFramebuffer(36009, previousDrawFramebuffer);
               GL30.glBindFramebuffer(36008, previousReadFramebuffer);
               SCREEN_OVERLAY_QUADS.clear();
            }
         }
      }
   }

   private static void drawScreenQuad(BufferBuilder builder, Matrix4f guiPose, TuskAct1SummonVfx.ScreenQuad quad) {
      RenderSystem.setShaderTexture(0, quad.texture());
      builder.begin(Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

      for (TuskAct1SummonVfx.ScreenVertex vertex : quad.vertices()) {
         builder.vertex(guiPose, vertex.x(), vertex.y(), 0.0F)
            .uv(vertex.u(), vertex.v())
            .color(vertex.red(), vertex.green(), vertex.blue(), vertex.alpha())
            .endVertex();
      }

      BufferUploader.drawWithShader(builder.end());
   }

   private static void renderSummon(
      Matrix4f pose,
      VertexConsumer flipbookConsumer,
      VertexConsumer secondaryConsumer,
      VertexConsumer act2AccentConsumer,
      VertexConsumer burstConsumer,
      VertexConsumer act3ExpandConsumer,
      VertexConsumer act4SparkleConsumer,
      TuskStandEntity stand,
      Vec3 cameraRight,
      Vec3 cameraUp,
      float partialTick
   ) {
      Player owner = stand.getOwnerPlayer();
      if (owner != null) {
         float age = summonAge(stand, partialTick);
         Vec3 center = getCurrentFrameBodyCenter(stand, owner, partialTick);
         if (age < 16.0F) {
            int frame = Math.min(15, Math.max(0, Mth.floor(age / 1.0F)));
            TuskAct1SummonVfx.FrameUv mainUv = frameUv(frame, 4, 4);
            float intro = smootherStep(Mth.clamp(age / 1.15F, 0.0F, 1.0F));
            texturedQuad(pose, flipbookConsumer, center, cameraRight, cameraUp, 0.92F, 0.92F, 0.0F, mainUv, 1.0F, 1.0F, 1.0F, intro * 1.0F);
            float secondaryProgress = Mth.clamp(age / 16.0F, 0.0F, 1.0F);
            float shrinkProgress = smootherStep(secondaryProgress);
            float secondaryHalfSize = Mth.lerp(shrinkProgress, 1.92F, 0.002F);
            float secondaryRotation = -6.2831855F * secondaryProgress;
            float secondaryDisappear = 1.0F - smootherStep(Mth.clamp((secondaryProgress - 0.88F) / 0.12F, 0.0F, 1.0F));
            int secondaryFrame = Math.min(9, Math.max(0, Mth.floor(secondaryProgress * 10.0F)));
            TuskAct1SummonVfx.FrameUv secondaryUv = frameUv(secondaryFrame, 4, 4);
            texturedQuad(
               pose,
               secondaryConsumer,
               center,
               cameraRight,
               cameraUp,
               secondaryHalfSize,
               secondaryHalfSize,
               secondaryRotation,
               secondaryUv,
               1.0F,
               1.0F,
               1.0F,
               intro * secondaryDisappear * 1.0F
            );
         }

         float burstAge = age - 16.0F;
         if (burstAge >= 0.0F && burstAge < 7.0F) {
            float progress = Mth.clamp(burstAge / 7.0F, 0.0F, 1.0F);
            float halfSize = Mth.lerp(easeOutCubic(progress), 0.018F, 1.52F);
            float appear = smootherStep(Mth.clamp(progress / 0.08F, 0.0F, 1.0F));
            float disappear = 1.0F - smootherStep(Mth.clamp((progress - 0.18F) / 0.82F, 0.0F, 1.0F));
            if (stand.getAct() == 2) {
               float accentRotation = 0.87964594F * smootherStep(progress);
               texturedQuad(
                  pose,
                  act2AccentConsumer,
                  center,
                  cameraRight,
                  cameraUp,
                  halfSize,
                  halfSize,
                  accentRotation,
                  TuskAct1SummonVfx.FrameUv.FULL,
                  1.0F,
                  1.0F,
                  1.0F,
                  appear * disappear
               );
            }

            texturedQuad(
               pose,
               burstConsumer,
               center,
               cameraRight,
               cameraUp,
               halfSize,
               halfSize,
               0.0F,
               TuskAct1SummonVfx.FrameUv.FULL,
               1.0F,
               1.0F,
               1.0F,
               appear * disappear
            );
         }

         if (stand.getAct() >= 3 && stand.getAct() <= 4) {
            renderAct3Accent(pose, act2AccentConsumer, center, cameraRight, cameraUp, age);
            renderAct3Expand(pose, act3ExpandConsumer, center, cameraRight, cameraUp, age);
         }

         if (stand.getAct() == 4) {
            renderAct4Sparkle(pose, act4SparkleConsumer, center, cameraRight, cameraUp, age);
         }
      }
   }

   private static void renderAct3Accent(Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 cameraRight, Vec3 cameraUp, float age) {
      if (!(age < 16.0F) && !(age >= 28.0F)) {
         float totalProgress = Mth.clamp((age - 16.0F) / 12.0F, 0.0F, 1.0F);
         float halfSize;
         float alpha;
         if (age < 21.0F) {
            float grow = Mth.clamp((age - 16.0F) / 5.0F, 0.0F, 1.0F);
            halfSize = Mth.lerp(easeOutCubic(grow), 0.018F, 1.52F);
            alpha = smootherStep(Mth.clamp(grow / 0.1F, 0.0F, 1.0F));
         } else {
            float shrink = Mth.clamp((age - 21.0F) / 7.0F, 0.0F, 1.0F);
            halfSize = Mth.lerp(smootherStep(shrink), 1.52F, 0.002F);
            alpha = 1.0F - smootherStep(Mth.clamp((shrink - 0.68F) / 0.32F, 0.0F, 1.0F));
         }

         float rotation = 0.87964594F * smootherStep(totalProgress);
         texturedQuad(pose, consumer, center, cameraRight, cameraUp, halfSize, halfSize, rotation, TuskAct1SummonVfx.FrameUv.FULL, 1.0F, 1.0F, 1.0F, alpha);
      }
   }

   private static void renderAct3Fragments(
      Matrix4f pose, VertexConsumer consumer, TuskStandEntity stand, Player owner, Vec3 center, Vec3 cameraRight, Vec3 cameraUp, float age, float partialTick
   ) {
      if (!(age < 21.0F) && !(age >= 32.0F)) {
         int count = stand.getAct() == 4 ? 12 : 8;
         int sequence = stand.getSummonPresentationSequence();
         float p = Mth.clamp(partialTick, 0.0F, 1.0F);
         float ownerYaw = Mth.rotLerp(p, owner.yRotO, owner.getYRot());
         float yawRadians = ownerYaw * 0.017453292F;
         Vec3 ownerForward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
         Vec3 ownerRight = new Vec3(-ownerForward.z, 0.0, ownerForward.x);

         for (int index = 0; index < count; index++) {
            int seed = mixSeed(stand.getId(), sequence, index);
            float delay = hash01(seed ^ 681887187) * 4.0F;
            float localAge = age - 21.0F - delay;
            if (!(localAge < 0.0F) && !(localAge >= 7.0F)) {
               float life = Mth.clamp(localAge / 7.0F, 0.0F, 1.0F);
               float lifeEase = smootherStep(life);
               float ringAngle = 6.2831855F * ((float)index / (float)count + hash01(seed ^ 1821285621) * 0.24F);
               float vertical = Mth.lerp(hash01(seed ^ 324508639), -0.42F, 0.72F);
               Vec3 direction = safeDirection(
                  ownerRight.scale((double)Mth.cos(ringAngle))
                     .add(ownerForward.scale((double)Mth.sin(ringAngle)))
                     .add(0.0, (double)vertical, 0.0)
               );
               float maximumDistance = Mth.lerp(hash01(seed ^ 1374496523), 0.73440003F, 1.02F);
               float distance = Mth.lerp(easeOutCubic(life), 0.02F, maximumDistance);
               Vec3 fragmentCenter = center.add(direction.scale((double)distance));
               float orderScale = Mth.lerp((float)index / (float)Math.max(1, count - 1), 1.0F, 0.72F);
               float randomScale = Mth.lerp(hash01(seed ^ 2135587861), 0.82F, 1.1F);
               float halfSize = Mth.lerp(lifeEase, 0.014F, 0.082F) * orderScale * randomScale;
               int frame = Math.min(15, Math.max(0, Mth.floor(life * 16.0F)));
               TuskAct1SummonVfx.FrameUv uv = frameUv(frame, 4, 4);
               float appear = smootherStep(Mth.clamp(life / 0.1F, 0.0F, 1.0F));
               float disappear = 1.0F - smootherStep(Mth.clamp((life - 0.64F) / 0.36F, 0.0F, 1.0F));
               float rotation = 6.2831855F * (hash01(seed ^ 1123082731) + life * Mth.lerp(hash01(seed ^ 461845907), -0.12F, 0.12F));
               texturedQuad(pose, consumer, fragmentCenter, cameraRight, cameraUp, halfSize, halfSize, rotation, uv, 1.0F, 1.0F, 1.0F, appear * disappear);
            }
         }
      }
   }

   private static void renderAct3Expand(Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 cameraRight, Vec3 cameraUp, float age) {
      float localAge = age - 32.0F;
      if (!(localAge < 0.0F) && !(localAge >= 6.0F)) {
         float progress = Mth.clamp(localAge / 6.0F, 0.0F, 1.0F);
         float halfSize = Mth.lerp(easeOutCubic(progress), 0.025F, 1.72F);
         float disappear = 1.0F - smootherStep(Mth.clamp((progress - 0.16F) / 0.84F, 0.0F, 1.0F));
         texturedQuad(
            pose, consumer, center, cameraRight, cameraUp, halfSize, halfSize / 1.0690789F, 0.0F, TuskAct1SummonVfx.FrameUv.FULL, 1.0F, 1.0F, 1.0F, disappear
         );
      }
   }

   private static void renderAct3FinalFlipbook(Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 cameraRight, Vec3 cameraUp, float age) {
      float localAge = age - 36.0F;
      if (!(localAge < 0.0F) && !(localAge >= 60.0F)) {
         float playbackAge = Math.min(localAge, 15.9999F);
         int frame = Math.min(15, Math.max(0, Mth.floor(playbackAge / 1.0F)));
         float playbackProgress = Mth.clamp(Math.min(localAge, 16.0F) / 16.0F, 0.0F, 1.0F);
         float tailProgress = Mth.clamp((localAge - 16.0F) / 4.0F, 0.0F, 1.0F);
         float residualProgress = Mth.clamp((localAge - 20.0F) / 40.0F, 0.0F, 1.0F);
         float halfSize = Mth.lerp(easeOutCubic(playbackProgress), 0.36F, 1.09F);
         if (tailProgress > 0.0F) {
            halfSize = Mth.lerp(smootherStep(tailProgress), 1.09F, 1.0028001F);
         }

         if (residualProgress > 0.0F) {
            halfSize = Mth.lerp(smootherStep(residualProgress), 1.0028001F, 0.1744F);
         }

         float appear = smootherStep(Mth.clamp(localAge / 0.65F, 0.0F, 1.0F));
         float tailAlpha = Mth.lerp(smootherStep(tailProgress), 1.0F, 0.42F);
         float residualAlpha = 1.0F - smootherStep(residualProgress);
         float rotation = 6.2831855F * (-0.72F * smootherStep(tailProgress) + -0.95F * smootherStep(residualProgress));
         texturedQuad(
            pose,
            consumer,
            center,
            cameraRight,
            cameraUp,
            halfSize,
            halfSize,
            rotation,
            frameUv(frame, 4, 4),
            1.0F,
            1.0F,
            1.0F,
            appear * tailAlpha * residualAlpha
         );
      }
   }

   private static void renderAct4Sparkle(Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 cameraRight, Vec3 cameraUp, float age) {
      float localAge = age - 21.0F;
      if (!(localAge < 0.0F) && !(localAge >= 11.0F)) {
         float progress = Mth.clamp(localAge / 11.0F, 0.0F, 1.0F);
         float halfSize = Mth.lerp(smootherStep(progress), 0.88F, 1.16F);
         float appear = smootherStep(Mth.clamp(progress / 0.12F, 0.0F, 1.0F));
         float disappear = 1.0F - smootherStep(Mth.clamp((progress - 0.62F) / 0.38F, 0.0F, 1.0F));
         float flash = 0.52F + 0.48F * Math.abs(Mth.sin(progress * 3.1415927F * 3.0F));
         texturedQuad(
            pose,
            consumer,
            center,
            cameraRight,
            cameraUp,
            halfSize,
            halfSize,
            0.0F,
            TuskAct1SummonVfx.FrameUv.FULL,
            1.0F,
            1.0F,
            1.0F,
            appear * disappear * flash
         );
      }
   }

   private static int mixSeed(int entityId, int sequence, int index) {
      int value = entityId * 521288629;
      value ^= sequence * 1597334677;
      value ^= index * 1663821211;
      value ^= value >>> 16;
      value *= 2146121005;
      value ^= value >>> 15;
      value *= -2073254261;
      return value ^ value >>> 16;
   }

   private static float hash01(int value) {
      int mixed = value ^ value >>> 16;
      mixed *= 2146121005;
      mixed ^= mixed >>> 15;
      mixed *= -2073254261;
      mixed ^= mixed >>> 16;
      return (float)(mixed & 16777215) / 1.6777215E7F;
   }

   public static void captureModelBodyCenter(TuskStandEntity stand, Vec3 modelBodyCenter, float partialTick) {
      if (stand != null
         && modelBodyCenter != null
         && stand.getAct() == 4
         && stand.usesAct4VSummonPresentationAnchor()
         && isVisualPresentationActive(stand)
         && isFinite(modelBodyCenter)) {
         ACT4_V_MODEL_CENTERS.put(
            stand.getId(),
            new TuskAct1SummonVfx.CapturedModelCenter(
               stand.getUUID(), stand.getSummonPresentationSequence(), stand.level().getGameTime(), Mth.clamp(partialTick, 0.0F, 1.0F), modelBodyCenter
            )
         );
         if (ACT4_V_MODEL_CENTERS.size() > 64) {
            long now = stand.level().getGameTime();
            ACT4_V_MODEL_CENTERS.entrySet().removeIf(entry -> now - entry.getValue().gameTime() > 2L);
         }
      }
   }

   private static Vec3 getCurrentFrameBodyCenter(TuskStandEntity stand, Player owner, float partialTick) {
      if (stand.getAct() == 4 && stand.usesAct4VSummonPresentationAnchor()) {
         Vec3 fallback = getAct4VFallbackBodyCenter(owner, partialTick);
         Vec3 captured = getCapturedAct4VBodyCenter(stand);
         return captured != null && captured.distanceToSqr(fallback) <= 3.0625 ? captured : fallback;
      } else {
         return getFallbackBodyCenter(stand, owner, partialTick);
      }
   }

   private static Vec3 getAct4VFallbackBodyCenter(Player owner, float partialTick) {
      float p = Mth.clamp(partialTick, 0.0F, 1.0F);
      float yaw = Mth.rotLerp(p, owner.yRotO, owner.getYRot());
      float yawRadians = yaw * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
      return TuskStandEntity.getAct4VReadyAnchor(owner, p)
         .add(right.scale(ACT4_VFX_CENTER_RIGHT))
         .add(forward.scale(ACT4_VFX_CENTER_FORWARD))
         .add(0.0, ACT4_VFX_CENTER_UP, 0.0);
   }

   private static Vec3 getCapturedAct4VBodyCenter(TuskStandEntity stand) {
      TuskAct1SummonVfx.CapturedModelCenter captured = ACT4_V_MODEL_CENTERS.get(stand.getId());
      if (captured == null) {
         return null;
      } else {
         long age = stand.level().getGameTime() - captured.gameTime();
         if (captured.entityUuid().equals(stand.getUUID()) && captured.sequence() == stand.getSummonPresentationSequence() && age >= 0L && age <= 2L) {
            return captured.center();
         } else {
            ACT4_V_MODEL_CENTERS.remove(stand.getId());
            return null;
         }
      }
   }

   private static boolean isFinite(Vec3 value) {
      return Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static Vec3 getFallbackBodyCenter(TuskStandEntity stand, Player owner, float partialTick) {
      float p = Mth.clamp(partialTick, 0.0F, 1.0F);
      int act = Mth.clamp(stand.getAct(), 1, 4);

      double localRight = switch (act) {
         case 2 -> ACT2_VFX_CENTER_RIGHT;
         case 3 -> ACT3_VFX_CENTER_RIGHT;
         case 4 -> ACT4_VFX_CENTER_RIGHT;
         default -> ACT1_VFX_CENTER_RIGHT;
      };

      double localUp = switch (act) {
         case 2 -> ACT2_VFX_CENTER_UP;
         case 3 -> ACT3_VFX_CENTER_UP;
         case 4 -> ACT4_VFX_CENTER_UP;
         default -> ACT1_VFX_CENTER_UP;
      };

      double localForward = switch (act) {
         case 2 -> ACT2_VFX_CENTER_FORWARD;
         case 3 -> ACT3_VFX_CENTER_FORWARD;
         case 4 -> ACT4_VFX_CENTER_FORWARD;
         default -> ACT1_VFX_CENTER_FORWARD;
      };
      float yaw = Mth.rotLerp(p, owner.yRotO, owner.getYRot());
      float yawRadians = yaw * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
      return stand.getRenderAnchor(owner, p).add(right.scale(localRight)).add(forward.scale(localForward)).add(0.0, localUp, 0.0);
   }

   private static float stableVerticalProjectionScale(Minecraft minecraft) {
      double baseFovDegrees = (double)Mth.clamp((Integer)minecraft.options.fov().get(), 1, 179);
      double tangent = Math.tan(Math.toRadians(baseFovDegrees) * 0.5);
      return (float)(1.0 / Math.max(1.0E-4, tangent));
   }

   private static float summonAge(TuskStandEntity stand, float partialTick) {
      return Math.max(0.0F, stand.getSummonPresentationAge(partialTick));
   }

   private static TuskAct1SummonVfx.FrameUv frameUv(int frame, int columns, int rows) {
      int safeFrame = Math.max(0, Math.min(columns * rows - 1, frame));
      int column = safeFrame % columns;
      int row = safeFrame / columns;
      return new TuskAct1SummonVfx.FrameUv(
         (float)column / (float)columns, (float)row / (float)rows, (float)(column + 1) / (float)columns, (float)(row + 1) / (float)rows
      );
   }

   private static Vec3 rotatedCameraAxis(Camera camera, float x, float y, float z) {
      Vector3f vector = new Vector3f(x, y, z);
      vector.rotate(camera.rotation());
      return safeDirection(new Vec3((double)vector.x(), (double)vector.y(), (double)vector.z()));
   }

   private static void texturedQuad(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      float halfWidth,
      float halfHeight,
      float rotation,
      TuskAct1SummonVfx.FrameUv uv,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      if (!(halfWidth <= 0.001F) && !(halfHeight <= 0.001F) && !(alpha <= 0.001F)) {
         if (consumer instanceof TuskAct1SummonVfx.ScreenCaptureConsumer screenCaptureConsumer) {
            screenCaptureConsumer.setNextAuthoredGeometry(halfWidth, halfHeight, rotation);
         }

         Vec3 baseA = safeDirection(axisA);
         Vec3 baseB = safeDirection(axisB);
         Vec3 right = safeDirection(baseA.scale((double)Mth.cos(rotation)).add(baseB.scale((double)Mth.sin(rotation))));
         Vec3 up = safeDirection(baseB.scale((double)Mth.cos(rotation)).subtract(baseA.scale((double)Mth.sin(rotation))));
         Vec3 rightSize = right.scale((double)halfWidth);
         Vec3 upSize = up.scale((double)halfHeight);
         texturedVertex(pose, consumer, center.subtract(rightSize).add(upSize), uv.u0(), uv.v0(), red, green, blue, alpha);
         texturedVertex(pose, consumer, center.add(rightSize).add(upSize), uv.u1(), uv.v0(), red, green, blue, alpha);
         texturedVertex(pose, consumer, center.add(rightSize).subtract(upSize), uv.u1(), uv.v1(), red, green, blue, alpha);
         texturedVertex(pose, consumer, center.subtract(rightSize).subtract(upSize), uv.u0(), uv.v1(), red, green, blue, alpha);
      }
   }

   private static void texturedVertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, float u, float v, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z)
         .uv(u, v)
         .color(Mth.clamp(red, 0.0F, 1.0F), Mth.clamp(green, 0.0F, 1.0F), Mth.clamp(blue, 0.0F, 1.0F), Mth.clamp(alpha, 0.0F, 1.0F))
         .endVertex();
   }

   private static Vec3 safeDirection(Vec3 vector) {
      return vector.lengthSqr() < 1.0E-8 ? new Vec3(1.0, 0.0, 0.0) : vector.normalize();
   }

   private static float smootherStep(float value) {
      float clamped = Mth.clamp(value, 0.0F, 1.0F);
      return clamped * clamped * clamped * (clamped * (clamped * 6.0F - 15.0F) + 10.0F);
   }

   private static float easeOutCubic(float value) {
      float inverse = 1.0F - Mth.clamp(value, 0.0F, 1.0F);
      return 1.0F - inverse * inverse * inverse;
   }

   private static record CapturedModelCenter(UUID entityUuid, int sequence, long gameTime, float partialTick, Vec3 center) {
   }

   private static record CapturedScreenVertex(float x, float y, float z, float u, float v, int red, int green, int blue, int alpha) {
   }

   private static record FrameUv(float u0, float v0, float u1, float v1) {
      private static final TuskAct1SummonVfx.FrameUv FULL = new TuskAct1SummonVfx.FrameUv(0.0F, 0.0F, 1.0F, 1.0F);
   }

   private static final class ScreenCaptureConsumer implements VertexConsumer {
      private final List<TuskAct1SummonVfx.ScreenQuad> output;
      private final ResourceLocation texture;
      private final int layer;
      private final Matrix4f liveProjection;
      private final float stableHorizontalScale;
      private final float stableVerticalScale;
      private final int guiWidth;
      private final int guiHeight;
      private final boolean usePlayerStencil;
      private final TuskAct1SummonVfx.CapturedScreenVertex[] vertices = new TuskAct1SummonVfx.CapturedScreenVertex[4];
      private float x;
      private float y;
      private float z;
      private float u;
      private float v;
      private int red = 255;
      private int green = 255;
      private int blue = 255;
      private int alpha = 255;
      private int vertexIndex;
      private boolean invalidQuad;
      private boolean hasAuthoredGeometry;
      private float authoredHalfWidth;
      private float authoredHalfHeight;
      private float authoredRotation;
      private boolean defaultColor;
      private int defaultRed = 255;
      private int defaultGreen = 255;
      private int defaultBlue = 255;
      private int defaultAlpha = 255;

      private ScreenCaptureConsumer(
         List<TuskAct1SummonVfx.ScreenQuad> output,
         ResourceLocation texture,
         int layer,
         Matrix4f liveProjection,
         float stableHorizontalScale,
         float stableVerticalScale,
         int guiWidth,
         int guiHeight,
         boolean usePlayerStencil
      ) {
         this.output = output;
         this.texture = texture;
         this.layer = layer;
         this.liveProjection = liveProjection;
         this.stableHorizontalScale = stableHorizontalScale;
         this.stableVerticalScale = stableVerticalScale;
         this.guiWidth = Math.max(1, guiWidth);
         this.guiHeight = Math.max(1, guiHeight);
         this.usePlayerStencil = usePlayerStencil;
      }

      private void setNextAuthoredGeometry(float halfWidth, float halfHeight, float rotation) {
         this.authoredHalfWidth = Math.max(0.0F, halfWidth);
         this.authoredHalfHeight = Math.max(0.0F, halfHeight);
         this.authoredRotation = rotation;
         this.hasAuthoredGeometry = true;
      }

      public VertexConsumer vertex(double x, double y, double z) {
         this.x = (float)x;
         this.y = (float)y;
         this.z = (float)z;
         if (this.defaultColor) {
            this.red = this.defaultRed;
            this.green = this.defaultGreen;
            this.blue = this.defaultBlue;
            this.alpha = this.defaultAlpha;
         }

         return this;
      }

      public VertexConsumer color(int red, int green, int blue, int alpha) {
         this.red = Mth.clamp(red, 0, 255);
         this.green = Mth.clamp(green, 0, 255);
         this.blue = Mth.clamp(blue, 0, 255);
         this.alpha = Mth.clamp(alpha, 0, 255);
         return this;
      }

      public VertexConsumer uv(float u, float v) {
         this.u = u;
         this.v = v;
         return this;
      }

      public VertexConsumer overlayCoords(int u, int v) {
         return this;
      }

      public VertexConsumer uv2(int u, int v) {
         return this;
      }

      public VertexConsumer normal(float x, float y, float z) {
         return this;
      }

      public void endVertex() {
         if (Float.isFinite(this.x) && Float.isFinite(this.y) && Float.isFinite(this.z)) {
            this.vertices[this.vertexIndex] = new TuskAct1SummonVfx.CapturedScreenVertex(
               this.x, this.y, this.z, this.u, this.v, this.red, this.green, this.blue, this.alpha
            );
         } else {
            this.invalidQuad = true;
         }

         this.vertexIndex++;
         if (this.vertexIndex >= 4) {
            this.emitStableQuad();
            this.vertexIndex = 0;
            this.invalidQuad = false;
            this.hasAuthoredGeometry = false;
            this.authoredHalfWidth = 0.0F;
            this.authoredHalfHeight = 0.0F;
            this.authoredRotation = 0.0F;

            for (int index = 0; index < this.vertices.length; index++) {
               this.vertices[index] = null;
            }
         }
      }

      private void emitStableQuad() {
         if (!this.invalidQuad && this.vertices[0] != null && this.vertices[1] != null && this.vertices[2] != null && this.vertices[3] != null) {
            float centerX = 0.0F;
            float centerY = 0.0F;
            float centerZ = 0.0F;

            for (TuskAct1SummonVfx.CapturedScreenVertex vertex : this.vertices) {
               centerX += vertex.x();
               centerY += vertex.y();
               centerZ += vertex.z();
            }

            centerX *= 0.25F;
            centerY *= 0.25F;
            centerZ *= 0.25F;
            Vector4f centerClip = new Vector4f(centerX, centerY, centerZ, 1.0F);
            this.liveProjection.transform(centerClip);
            if (Float.isFinite(centerClip.x) && Float.isFinite(centerClip.y) && Float.isFinite(centerClip.w) && !(centerClip.w <= 1.0E-4F)) {
               float inverseW = 1.0F / centerClip.w;
               float centerNdcX = centerClip.x * inverseW;
               float centerNdcY = centerClip.y * inverseW;
               float centerScreenX = (centerNdcX * 0.5F + 0.5F) * (float)this.guiWidth;
               float centerScreenY = (0.5F - centerNdcY * 0.5F) * (float)this.guiHeight;
               float depth = -centerZ;
               if (Float.isFinite(centerScreenX) && Float.isFinite(centerScreenY) && Float.isFinite(depth) && !(depth <= 1.0E-4F)) {
                  TuskAct1SummonVfx.ScreenVertex[] projected = new TuskAct1SummonVfx.ScreenVertex[4];
                  if (this.usePlayerStencil && this.hasAuthoredGeometry) {
                     float pixelScaleX = this.stableHorizontalScale / depth * (float)this.guiWidth * 0.5F;
                     float pixelScaleY = this.stableVerticalScale / depth * (float)this.guiHeight * 0.5F;
                     float cosine = Mth.cos(this.authoredRotation);
                     float sine = Mth.sin(this.authoredRotation);
                     float[] localX = new float[]{-this.authoredHalfWidth, this.authoredHalfWidth, this.authoredHalfWidth, -this.authoredHalfWidth};
                     float[] localY = new float[]{this.authoredHalfHeight, this.authoredHalfHeight, -this.authoredHalfHeight, -this.authoredHalfHeight};

                     for (int index = 0; index < this.vertices.length; index++) {
                        TuskAct1SummonVfx.CapturedScreenVertex vertex = this.vertices[index];
                        float alignedX = localX[index] * cosine - localY[index] * sine;
                        float alignedY = localX[index] * sine + localY[index] * cosine;
                        float screenX = centerScreenX + alignedX * pixelScaleX;
                        float screenY = centerScreenY - alignedY * pixelScaleY;
                        if (!Float.isFinite(screenX) || !Float.isFinite(screenY)) {
                           return;
                        }

                        projected[index] = new TuskAct1SummonVfx.ScreenVertex(
                           screenX, screenY, vertex.u(), vertex.v(), vertex.red(), vertex.green(), vertex.blue(), vertex.alpha()
                        );
                     }
                  } else {
                     for (int index = 0; index < this.vertices.length; index++) {
                        TuskAct1SummonVfx.CapturedScreenVertex vertex = this.vertices[index];
                        float relativeX = vertex.x() - centerX;
                        float relativeY = vertex.y() - centerY;
                        float screenX = centerScreenX + relativeX * this.stableHorizontalScale / depth * (float)this.guiWidth * 0.5F;
                        float screenY = centerScreenY - relativeY * this.stableVerticalScale / depth * (float)this.guiHeight * 0.5F;
                        if (!Float.isFinite(screenX) || !Float.isFinite(screenY)) {
                           return;
                        }

                        projected[index] = new TuskAct1SummonVfx.ScreenVertex(
                           screenX, screenY, vertex.u(), vertex.v(), vertex.red(), vertex.green(), vertex.blue(), vertex.alpha()
                        );
                     }
                  }

                  this.output
                     .add(
                        new TuskAct1SummonVfx.ScreenQuad(this.texture, this.layer, TuskAct1SummonVfx.screenOverlaySequence++, projected, this.usePlayerStencil)
                     );
               }
            }
         }
      }

      public void defaultColor(int red, int green, int blue, int alpha) {
         this.defaultColor = true;
         this.defaultRed = Mth.clamp(red, 0, 255);
         this.defaultGreen = Mth.clamp(green, 0, 255);
         this.defaultBlue = Mth.clamp(blue, 0, 255);
         this.defaultAlpha = Mth.clamp(alpha, 0, 255);
      }

      public void unsetDefaultColor() {
         this.defaultColor = false;
      }
   }

   private static record ScreenQuad(ResourceLocation texture, int layer, int sequence, TuskAct1SummonVfx.ScreenVertex[] vertices, boolean usePlayerStencil) {
   }

   private static record ScreenVertex(float x, float y, float u, float v, int red, int green, int blue, int alpha) {
   }

   private static final class WorldDepthVfxRenderType extends RenderType {
      private WorldDepthVfxRenderType(
         String name, VertexFormat format, Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState
      ) {
         super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
         throw new IllegalStateException("WorldDepthVfxRenderType is a static RenderType factory");
      }

      private static RenderType create(String name, ResourceLocation texture) {
         CompositeState state = CompositeState.builder()
            .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
            .setTextureState(new TextureStateShard(texture, true, false))
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR, Mode.QUADS, 256, false, true, state);
      }
   }
}
