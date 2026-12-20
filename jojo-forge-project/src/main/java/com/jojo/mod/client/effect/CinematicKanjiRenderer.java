package com.jojo.mod.client.effect;

import com.jojo.mod.cinematic.TuskAct2CinematicTiming;
import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.util.GoldenRatioGeometry;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Renderizador 3D en mundo de kanjis JoJo flotantes (ゴゴゴ / ドドド) y anillos dorados
 * de rotacion durante las cinematicas de Silas Vance, aldea misteriosa y evoluciones de Tusk.
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class CinematicKanjiRenderer {
   public static final ResourceLocation KANJI_GO_PURPLE = new ResourceLocation("jojo", "textures/effect/kanji_go_purple.png");
   public static final ResourceLocation KANJI_DO_CRIMSON = new ResourceLocation("jojo", "textures/effect/kanji_do_crimson.png");
   public static final ResourceLocation KANJI_GO_GOLD = new ResourceLocation("jojo", "textures/effect/kanji_go_gold.png");

   private CinematicKanjiRenderer() {
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() != Stage.AFTER_PARTICLES) {
         return;
      }
      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      if (view == null) {
         return;
      }
      byte s = view.sceneId();
      if (s != 3 && s != 6 && s != 7 && s != 8 && s != 9 && s != 10 && s != 11) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) {
         return;
      }

      float partialTick = event.getPartialTick();
      float age = RaceCinematicClientState.getAge(partialTick);
      Camera camera = mc.gameRenderer.getMainCamera();
      Vec3 camPos = camera.getPosition();

      PoseStack poseStack = event.getPoseStack();
      poseStack.pushPose();
      poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

      BufferSource buffers = mc.renderBuffers().bufferSource();
      try {
         switch (s) {
            case 3 -> renderScene3LaunchWindVfx(poseStack, buffers, mc, view, camera, partialTick, age);
            case 6 -> renderScene6SilasKanjis(poseStack, buffers, mc, view, camera, partialTick, age);
            case 7 -> renderScene7VillageMysteryKanjis(poseStack, buffers, view, camera, age);
            case 8 -> renderScene8Act2GoldenSpin(poseStack, buffers, mc, view, camera, partialTick, age);
            case 9 -> renderScene9Act3PurpleKanjis(poseStack, buffers, mc, view, camera, partialTick, age);
            case 10 -> renderScene10Act1AwakenVfx(poseStack, buffers, mc, view, camera, partialTick, age);
            case 11 -> renderScene11RaceFinishVfx(poseStack, buffers, mc, view, camera, partialTick, age);
            default -> {
            }
         }
      } finally {
         poseStack.popPose();
      }
   }

   private static void renderScene6SilasKanjis(
      PoseStack poseStack,
      BufferSource buffers,
      Minecraft mc,
      RaceCinematicClientState.ActiveView view,
      Camera camera,
      float partialTick,
      float age
   ) {
      if (age < 80.0F) {
         return;
      }
      Vec3 center = livePosOrAnchor(mc, view.entityId0(), view.anchorA(), partialTick);
      float fadeIn = Mth.clamp((age - 80.0F) / 7.0F, 0.0F, 1.0F);
      float fadeOut = Mth.clamp((180.0F - age) / 14.0F, 0.0F, 1.0F);
      float alpha = fadeIn * fadeOut;
      if (alpha <= 0.02F) {
         return;
      }

      float popT = Mth.clamp((age - 80.0F) / 7.0F, 0.0F, 1.0F);
      float popScale = popT < 1.0F ? Mth.lerp(popT, 0.35F, 1.18F) : 1.0F + 0.06F * Mth.sin(age * 0.35F);

      Matrix4f pose = poseStack.last().pose();
      Matrix3f normal = poseStack.last().normal();

      if (age < 108.0F) {
         float burstT = (age - 80.0F) / 28.0F;
         RenderType lightType = RenderType.lightning();
         VertexConsumer ringBuf = buffers.getBuffer(lightType);
         Vec3 up = new Vec3(0.0, 1.0, 0.0);
         drawColoredSpinRing(
            pose,
            ringBuf,
            center.add(0.0, 1.05, 0.0),
            up,
            Mth.lerp(burstT, 0.45F, 2.55F),
            0.030F,
            age * 0.35F,
            0.86F,
            0.12F,
            0.34F,
            1.0F,
            0.48F,
            0.78F,
            (1.0F - burstT) * 0.90F
         );
         buffers.endBatch(lightType);
      }

      RenderType crimsonType = RenderType.entityTranslucent(KANJI_DO_CRIMSON);
      VertexConsumer crimsonBuf = buffers.getBuffer(crimsonType);
      for (int i = 0; i < 8; i++) {
         double theta = (Math.PI * 2.0 * i / 8.0) + age * 0.032;
         double radius = 1.20 + (i % 2) * 0.45;
         float cycle = ((age - 80.0F) * 0.022F + i * 0.15F) % 1.0F;
         double yOff = 0.38 + cycle * 2.35;
         float trembleX = Mth.sin(age * 2.5F + i * 1.9F) * 0.045F;
         float trembleY = Mth.cos(age * 2.9F + i * 2.3F) * 0.045F;
         Vec3 pos = center.add(Math.cos(theta) * radius + trembleX, yOff + trembleY, Math.sin(theta) * radius);
         float size = (0.46F + (i % 3) * 0.11F) * popScale * (0.88F + 0.12F * Mth.sin(age * 0.45F + i));
         float itemAlpha = alpha * (1.0F - cycle * 0.42F);
         drawKanjiQuad(pose, normal, crimsonBuf, camera, pos, size, Mth.sin(age * 0.15F + i) * 0.14F, 1.0F, 0.85F, 0.92F, itemAlpha);
      }
      buffers.endBatch(crimsonType);

      RenderType purpleType = RenderType.entityTranslucent(KANJI_GO_PURPLE);
      VertexConsumer purpleBuf = buffers.getBuffer(purpleType);
      for (int i = 0; i < 8; i++) {
         double theta = (Math.PI * 2.0 * i / 8.0) + Math.PI / 8.0 - age * 0.026;
         double radius = 1.50 + (i % 2) * 0.40;
         float cycle = ((age - 80.0F) * 0.019F + i * 0.19F + 0.35F) % 1.0F;
         double yOff = 0.50 + cycle * 2.45;
         float trembleX = Mth.cos(age * 2.2F + i * 2.1F) * 0.045F;
         float trembleY = Mth.sin(age * 2.6F + i * 1.7F) * 0.045F;
         Vec3 pos = center.add(Math.cos(theta) * radius + trembleX, yOff + trembleY, Math.sin(theta) * radius);
         float size = (0.44F + (i % 2) * 0.12F) * popScale;
         float itemAlpha = alpha * (1.0F - cycle * 0.42F);
         drawKanjiQuad(pose, normal, purpleBuf, camera, pos, size, Mth.cos(age * 0.12F + i) * 0.14F, 0.96F, 0.78F, 1.0F, itemAlpha);
      }
      buffers.endBatch(purpleType);
   }

   private static void renderScene7VillageMysteryKanjis(
      PoseStack poseStack, BufferSource buffers, RaceCinematicClientState.ActiveView view, Camera camera, float age
   ) {
      float fadeIn = Mth.clamp(age / 16.0F, 0.0F, 1.0F);
      float fadeOut = Mth.clamp((180.0F - age) / 18.0F, 0.0F, 1.0F);
      float alpha = fadeIn * fadeOut * 0.92F;
      if (alpha <= 0.02F) {
         return;
      }

      Vec3 center = view.anchorA();
      Matrix4f pose = poseStack.last().pose();
      Matrix3f normal = poseStack.last().normal();

      RenderType purpleType = RenderType.entityTranslucent(KANJI_GO_PURPLE);
      VertexConsumer buf = buffers.getBuffer(purpleType);
      for (int i = 0; i < 18; i++) {
         double theta = (Math.PI * 2.0 * i / 18.0) + age * 0.012;
         double radius = 4.5 + (i % 5) * 3.2;
         float cycle = (age * 0.011F + i * 0.13F) % 1.0F;
         double yOff = 1.6 + (i % 3) * 1.8 + cycle * 4.5;
         float trembleX = Mth.sin(age * 1.8F + i * 1.3F) * 0.06F;
         float trembleY = Mth.cos(age * 1.6F + i * 2.1F) * 0.06F;
         Vec3 pos = center.add(Math.cos(theta) * radius + trembleX, yOff + trembleY, Math.sin(theta) * radius);
         float size = 0.72F + (i % 4) * 0.22F;
         float itemAlpha = alpha * (0.45F + 0.55F * Mth.sin(cycle * (float)Math.PI));
         drawKanjiQuad(pose, normal, buf, camera, pos, size, Mth.sin(age * 0.08F + i) * 0.16F, 0.92F, 0.66F, 1.0F, itemAlpha);
      }
      buffers.endBatch(purpleType);
   }

   private static void renderScene8Act2GoldenSpin(
      PoseStack poseStack,
      BufferSource buffers,
      Minecraft mc,
      RaceCinematicClientState.ActiveView view,
      Camera camera,
      float partialTick,
      float age
   ) {
      float sec = age / 20.0F;
      float p2End = TuskAct2CinematicTiming.PHASE2_END;
      float p3End = TuskAct2CinematicTiming.PHASE3_END;
      float totalEnd = TuskAct2CinematicTiming.TOTAL_SECONDS;
      // Fases 1 y 2 mantienen calma visual sin rectangulo dorado ni efectos sobrecargados
      if (sec < p2End || sec >= totalEnd - 0.15F) {
         return;
      }

      Vec3 horsePos = livePosOrAnchor(mc, view.entityId1(), view.anchorA(), partialTick);
      Vec3 riderPos = livePosOrAnchor(mc, view.entityId0(), view.anchorC(), partialTick);
      Vec3 riderEyePos = mc.player != null ? mc.player.getEyePosition(partialTick) : riderPos.add(0.0, 2.35, 0.0);
      double eyeOffsetY = Math.max(2.15, riderEyePos.y - horsePos.y);
      riderEyePos = new Vec3(horsePos.x, horsePos.y + eyeOffsetY, horsePos.z);

      Vec3 forward = safeVecNorm(view.anchorB().multiply(1.0, 0.0, 1.0), new Vec3(0.0, 0.0, 1.0));
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
      Vec3 up = new Vec3(0.0, 1.0, 0.0);
      Vec3 handPos = riderEyePos.add(forward.scale(0.76)).add(right.scale(0.29)).add(0.0, -0.20, 0.0);

      Matrix4f pose = poseStack.last().pose();
      Tesselator tesselator = Tesselator.getInstance();
      BufferBuilder builder = tesselator.getBuilder();

      RenderSystem.enableBlend();
      RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
      RenderSystem.depthMask(false);
      RenderSystem.disableCull();
      RenderSystem.setShader(GameRenderer::getPositionColorShader);

      boolean ended = false;
      builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
      try {
         // 1. Fase 3 (p2End -> p3End): UNICO Rectangulo Dorado + espiral convergiendo a la mano apuntando
         if (sec < p3End + 0.05F) {
            float fibW = 3.45F;
            float fibH = (float)(fibW / GoldenRatioGeometry.PHI);
            Vec3 rectUp = up.scale(-1.0);
            Vec3 planeOrigin = horsePos.add(right.scale(0.62));
            Vec3 camPos = camera.getPosition();
            Vec3 rayDir = handPos.subtract(camPos);
            double denom = rayDir.dot(right);
            Vec3 eyeTarget = handPos.add(right.scale(0.62 - 0.29));
            if (Math.abs(denom) > 0.2) {
               double t = planeOrigin.subtract(camPos).dot(right) / denom;
               if (t >= 0.5 && t <= 1.25) {
                  eyeTarget = camPos.add(rayDir.scale(t));
               }
            }
            double eyeRatio = GoldenRatioGeometry.EYE_OFFSET_RATIO;
            Vec3 rectCenter = eyeTarget
               .subtract(forward.scale((double)fibW * eyeRatio))
               .subtract(up.scale((double)fibH * eyeRatio));
            Vec3 rectNormal = safeVecNorm(forward.cross(up), right);

            float drawProgress = easeOutCubic(Mth.clamp((sec - (p2End + 0.04F)) / 1.06F, 0.0F, 1.0F));
            float rectFadeIn = smoothStep((sec - (p2End + 0.04F)) / 0.22F);
            float rectFadeOut = sec > (p3End - 0.70F) ? 1.0F - smoothStep((sec - (p3End - 0.70F)) / 0.65F) : 1.0F;
            float rectAlpha = rectFadeIn * rectFadeOut * 0.90F;

            if (rectAlpha > 0.01F && drawProgress > 0.001F) {
               drawProgressiveSingleGoldenRectangle(pose, builder, rectCenter, forward, rectUp, rectNormal, fibW, fibH, drawProgress, rectAlpha);
            }

            float spiralStart = p2End + 0.45F;
            if (sec >= spiralStart) {
               float spiralProgress = easeOutCubic(Mth.clamp((sec - spiralStart) / 1.15F, 0.0F, 1.0F));
               float contractStart = p3End - 0.60F;
               float contractT = sec >= contractStart ? easeInCubic(Mth.clamp((sec - contractStart) / 0.60F, 0.0F, 1.0F)) : 0.0F;
               float spiralFade = sec >= (p3End - 0.05F) ? 1.0F - smoothStep((sec - (p3End - 0.05F)) / 0.10F) : 1.0F;
               float spiralAlpha = Mth.clamp(smoothStep((sec - spiralStart) / 0.20F) * spiralFade * (0.92F + contractT * 0.20F), 0.0F, 1.0F);

               if (spiralAlpha > 0.01F && spiralProgress > 0.001F) {
                  List<Vec3> spiralPts = buildHorseToHandFibonacciSpiral(rectCenter, forward, rectUp, handPos, fibW, fibH, contractT);
                  drawProgressiveAdditiveRibbonPath(pose, builder, spiralPts, spiralProgress, camera.getPosition(), 0.022F, 0.009F, spiralAlpha, contractT);
               }
            }
         }

         // 2. Una dorada giratoria en la punta de la mano + 2 anillos veloces + lens flare creciente (Fase 3)
         if (sec >= p2End + 0.25F && sec < p3End + 0.10F) {
            drawSpinningGoldenNailAtHand(pose, builder, camera, handPos, forward, right, up, sec, p2End + 0.25F, p3End);
         }

         // 3. Proyectil visual de una dorada + estela espiral brillante en Fase 4 (climax)
         if (sec >= p3End && sec < p3End + 1.15F) {
            drawFiredGoldenNailAndSpiralTrail(pose, builder, camera, handPos, forward, right, up, sec, p3End);
         }

         // 4. Espiral aurea unica de emergencia de Tusk ACT 2 detras del rastro del disparo (Fase 4)
         float standStart = p3End + 0.12F;
         float standEnd = totalEnd - 0.20F;
         if (sec >= standStart && sec < standEnd) {
            float standDraw = easeOutCubic(Mth.clamp((sec - standStart) / 0.55F, 0.0F, 1.0F));
            float standFade = sec > (standEnd - 0.60F) ? 1.0F - smoothStep((sec - (standEnd - 0.60F)) / 0.60F) : 1.0F;
            float standAlpha = smoothStep((sec - standStart) / 0.20F) * standFade * 0.90F;
            if (standAlpha > 0.01F && standDraw > 0.001F) {
               Vec3 standOrigin = riderPos.add(forward.scale(0.25)).subtract(right.scale(0.32)).add(0.0, 1.38, 0.0);
               Vec3 standRight = safeVecNorm(right.scale(0.84).add(forward.scale(-0.54)), right);
               Vec3 standUp = safeVecNorm(up.scale(0.97).add(forward.scale(0.18)), up);
               float spinAngle = (sec - standStart) * 0.95F;
               float cosS = Mth.cos(spinAngle);
               float sinS = Mth.sin(spinAngle);
               Vec3 rotRight = standRight.scale(cosS).add(standUp.scale(sinS));
               Vec3 rotUp = standUp.scale(cosS).subtract(standRight.scale(sinS));
               float standW = 2.05F * (0.85F + 0.15F * standDraw);
               float standH = (float)(standW / GoldenRatioGeometry.PHI);
               List<Vec3> standSpiral = buildPlanarFibonacciSpiral(standOrigin, rotRight, rotUp, standW, standH);
               drawProgressiveAdditiveRibbonPath(pose, builder, standSpiral, standDraw, camera.getPosition(), 0.019F, 0.008F, standAlpha, 0.25F);
            }
         }

         BufferUploader.drawWithShader(builder.end());
         ended = true;
      } finally {
         if (!ended && builder.building()) {
            builder.discard();
         }
         RenderSystem.enableCull();
         RenderSystem.depthMask(true);
         RenderSystem.defaultBlendFunc();
         RenderSystem.disableBlend();
      }
   }

   private static void drawSpinningGoldenNailAtHand(
      Matrix4f pose, VertexConsumer buf, Camera camera, Vec3 handPos, Vec3 forward, Vec3 right, Vec3 up, float sec, float startSec, float fireSec
   ) {
      float span = Math.max(0.2F, fireSec - startSec);
      float charge = easeOutCubic(Mth.clamp((sec - startSec) / span, 0.0F, 1.0F));
      float fadeOut = sec > fireSec ? 1.0F - smoothStep((sec - fireSec) / 0.10F) : 1.0F;
      float alpha = Mth.clamp(smoothStep((sec - startSec) / 0.22F) * fadeOut, 0.0F, 1.0F);
      if (alpha <= 0.01F) {
         return;
      }

      // 1) Pequeno nucleo dorado brillante en la punta de los dedos
      float haloR = Mth.lerp(charge, 0.055F, 0.105F);
      float coreR = Mth.lerp(charge, 0.024F, 0.050F);
      drawAdditiveCameraDisc(pose, buf, camera, handPos, haloR, 1.0F, 0.64F, 0.10F, 0.72F * alpha, sec * 8.0F);
      drawAdditiveCameraDisc(pose, buf, camera, handPos, coreR, 1.0F, 0.98F, 0.72F, 0.98F * alpha, -sec * 12.0F);

      // 2) 2 anillos diminutos de rotacion aurea girando rapido a alta velocidad
      Vec3 axis1 = safeVecNorm(forward.scale(0.75).add(up.scale(0.50 * Mth.sin(sec * 4.2F))).add(right.scale(0.42 * Mth.cos(sec * 4.2F))), forward);
      Vec3 axis2 = safeVecNorm(forward.scale(0.70).subtract(right.scale(0.58 * Mth.sin(sec * 5.0F))).add(up.scale(0.40 * Mth.cos(sec * 5.0F))), right);
      float r1 = Mth.lerp(charge, 0.135F, 0.095F);
      float r2 = Mth.lerp(charge, 0.195F, 0.140F);
      drawFastSpinningSegmentedRing(pose, buf, handPos, axis1, r1, 0.013F, sec * 22.0F, 0.92F * alpha);
      drawFastSpinningSegmentedRing(pose, buf, handPos, axis2, r2, 0.011F, -sec * 27.0F, 0.80F * alpha);

      // 3) Lens flare / star glints crecientes justo antes del disparo
      float flareStart = Math.max(startSec + 0.2F, fireSec - 1.05F);
      if (sec >= flareStart) {
         float flareRamp = sec < fireSec ? easeInCubic(Mth.clamp((sec - flareStart) / Math.max(0.2F, fireSec - flareStart), 0.0F, 1.0F)) : 1.0F;
         float flareFade = sec >= fireSec ? 1.0F - smoothStep((sec - fireSec) / 0.10F) : 1.0F;
         float flareAlpha = flareRamp * flareFade;
         if (flareAlpha > 0.01F) {
            float starSize = Mth.lerp(flareRamp, 0.14F, 0.56F);
            drawAdditiveCameraStar(pose, buf, camera, handPos, starSize, flareAlpha * 0.95F, sec * 3.2F);

            Vector3f leftV = camera.getLeftVector();
            Vector3f upV = camera.getUpVector();
            Vec3 camR = new Vec3(-leftV.x, -leftV.y, -leftV.z);
            Vec3 camU = new Vec3(upV.x, upV.y, upV.z);
            Vec3 camN = safeVecNorm(camR.cross(camU), new Vec3(0.0, 1.0, 0.0));
            float hSpan = Mth.lerp(flareRamp, 0.20F, 0.85F);
            drawOrientedRibbon(pose, buf, handPos.subtract(camR.scale(hSpan)), handPos.add(camR.scale(hSpan)), camN, 0.014F, 1.0F, 0.92F, 0.52F, 0.78F * flareAlpha);
            Vec3 glintA = handPos.add(camR.scale(0.18F)).add(camU.scale(0.10F));
            Vec3 glintB = handPos.subtract(camR.scale(0.24F)).subtract(camU.scale(0.13F));
            drawAdditiveCameraDisc(pose, buf, camera, glintA, 0.032F * flareRamp + 0.012F, 1.0F, 0.94F, 0.60F, 0.65F * flareAlpha, sec * 4.0F);
            drawAdditiveCameraDisc(pose, buf, camera, glintB, 0.024F * flareRamp + 0.010F, 1.0F, 0.85F, 0.38F, 0.52F * flareAlpha, -sec * 3.0F);
         }
      }
   }

   private static void drawFiredGoldenNailAndSpiralTrail(
      Matrix4f pose, VertexConsumer buf, Camera camera, Vec3 handPos, Vec3 forward, Vec3 right, Vec3 up, float sec, float fireSec
   ) {
      float localSec = sec - fireSec;
      float hitStop = TuskAct2CinematicTiming.HIT_STOP_SECONDS;
      float fadeOut = localSec > 0.78F ? 1.0F - smoothStep((localSec - 0.78F) / 0.37F) : 1.0F;
      if (fadeOut <= 0.01F) {
         return;
      }

      // Hit-stop breve + aceleracion frontal explosiva
      double dist = localSec < hitStop
         ? Mth.lerp((double)(localSec / Math.max(0.05F, hitStop)), 0.06, 0.85)
         : 0.85 + (double)easeOutCubic((localSec - hitStop) / 0.82F) * 16.0;
      Vec3 tipPos = handPos.add(forward.scale(dist));

      // Destello breve de boca de disparo en la mano
      if (localSec < 0.24F) {
         float muzzleAlpha = (1.0F - smoothStep(localSec / 0.24F)) * 0.95F;
         drawAdditiveCameraStar(pose, buf, camera, handPos, 0.48F * (1.0F - localSec * 1.5F), muzzleAlpha, sec * 6.0F);
      }

      // Dardo luminoso de la una dorada + aro de choque girando en su punta
      Vec3 dartBack = tipPos.subtract(forward.scale(Math.min(0.65, dist * 0.75)));
      Vec3 viewN = safeVecNorm(camera.getPosition().subtract(tipPos), up);
      drawOrientedRibbon(pose, buf, dartBack, tipPos, viewN, 0.044F, 1.0F, 0.62F, 0.12F, 0.82F * fadeOut);
      drawOrientedRibbon(pose, buf, dartBack.add(forward.scale(0.08)), tipPos, viewN, 0.022F, 1.0F, 0.98F, 0.78F, 0.98F * fadeOut);
      drawFastSpinningSegmentedRing(pose, buf, tipPos.subtract(forward.scale(0.18)), forward, 0.14F, 0.014F, sec * 32.0F, 0.90F * fadeOut);

      // Estela espiral helicoidal brillante detras del disparo
      double trailStart = Math.max(0.0, dist - 7.8);
      double span = Math.max(0.25, dist - trailStart);
      int segs = 54;
      Vec3 prevHelix = null;
      for (int i = 0; i <= segs; i++) {
         float u = (float)i / (float)segs;
         double d = trailStart + span * (double)u;
         double ang = (double)(u * 3.5F * (float)(Math.PI * 2.0)) - (double)(sec * 24.0F);
         double radius = Mth.lerp((double)u, 0.25, 0.045);
         Vec3 helixPt = handPos
            .add(forward.scale(d))
            .add(right.scale(Math.cos(ang) * radius))
            .add(up.scale(Math.sin(ang) * radius));
         if (prevHelix != null) {
            float tailFade = smoothStep(u / 0.30F) * fadeOut;
            Vec3 segN = safeVecNorm(camera.getPosition().subtract(helixPt), up);
            drawOrientedRibbon(pose, buf, prevHelix, helixPt, segN, 0.024F, 1.0F, 0.60F, 0.10F, 0.65F * tailFade);
            drawOrientedRibbon(pose, buf, prevHelix, helixPt, segN, 0.011F, 1.0F, 0.96F, 0.68F, 0.94F * tailFade);
         }
         prevHelix = helixPt;
      }
      Vec3 centerStart = handPos.add(forward.scale(trailStart));
      drawOrientedRibbon(pose, buf, centerStart, tipPos, viewN, 0.014F, 1.0F, 0.92F, 0.45F, 0.78F * fadeOut);
   }

   private static void drawAdditiveCameraDisc(
      Matrix4f pose, VertexConsumer buf, Camera camera, Vec3 center, float radius, float r, float g, float b, float a, float rotRad
   ) {
      if (a <= 0.01F || radius <= 0.002F) {
         return;
      }
      Vector3f left = camera.getLeftVector();
      Vector3f up = camera.getUpVector();
      Vec3 rBase = new Vec3(-left.x, -left.y, -left.z);
      Vec3 uBase = new Vec3(up.x, up.y, up.z);
      float c = Mth.cos(rotRad);
      float s = Mth.sin(rotRad);
      Vec3 ax = rBase.scale(c).add(uBase.scale(s)).scale(radius);
      Vec3 ay = uBase.scale(c).subtract(rBase.scale(s)).scale(radius);
      emitDualQuad(
         buf,
         pose,
         center.subtract(ax).subtract(ay),
         center.add(ax).subtract(ay),
         center.add(ax).add(ay),
         center.subtract(ax).add(ay),
         r,
         g,
         b,
         a
      );
   }

   private static void drawFastSpinningSegmentedRing(
      Matrix4f pose, VertexConsumer buf, Vec3 center, Vec3 axisNormal, float radius, float halfWidth, float spinPhase, float alpha
   ) {
      if (alpha <= 0.01F || radius <= 0.01F) {
         return;
      }
      Vec3 norm = safeVecNorm(axisNormal, new Vec3(0.0, 1.0, 0.0));
      Vec3 seed = Math.abs(norm.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
      Vec3 u = norm.cross(seed).normalize();
      Vec3 v = norm.cross(u).normalize();

      int segs = 28;
      for (int i = 0; i < segs; i++) {
         float arcMod = 0.55F + 0.45F * Mth.sin((float)i * 0.9F + spinPhase * 0.3F);
         float t0 = spinPhase + (float)(Math.PI * 2.0 * i / segs);
         float t1 = spinPhase + (float)(Math.PI * 2.0 * (i + 1) / segs);
         Vec3 p0 = u.scale(Mth.cos(t0)).add(v.scale(Mth.sin(t0)));
         Vec3 p1 = u.scale(Mth.cos(t1)).add(v.scale(Mth.sin(t1)));
         Vec3 c0 = center.add(p0.scale(radius));
         Vec3 c1 = center.add(p1.scale(radius));
         emitDualQuad(buf, pose, c0.add(p0.scale(halfWidth)), c1.add(p1.scale(halfWidth)), c1.subtract(p1.scale(halfWidth)), c0.subtract(p0.scale(halfWidth)), 1.0F, 0.82F, 0.24F, alpha * arcMod);
      }
   }

   private static void drawProgressiveSingleGoldenRectangle(
      Matrix4f pose,
      VertexConsumer buf,
      Vec3 center,
      Vec3 right,
      Vec3 up,
      Vec3 planeNormal,
      float width,
      float height,
      float drawProgress,
      float alpha
   ) {
      Vec3 topLeft = planePoint(center, right, up, -width * 0.5, height * 0.5);
      Vec3 topRight = planePoint(center, right, up, width * 0.5, height * 0.5);
      Vec3 bottomRight = planePoint(center, right, up, width * 0.5, -height * 0.5);
      Vec3 bottomLeft = planePoint(center, right, up, -width * 0.5, -height * 0.5);
      Vec3[] starts = new Vec3[]{topLeft, topRight, bottomRight, bottomLeft};
      Vec3[] ends = new Vec3[]{topRight, bottomRight, bottomLeft, topLeft};

      GoldenRatioGeometry.Construction frameCons = GoldenRatioGeometry.build((double)width, (double)height, 6);
      int divCount = frameCons.divisions().size();
      float outerHalf = 0.020F;
      float coreHalf = 0.008F;

      // Primeros 65% trazan el marco exterior; ultimos 35% trazan las divisiones aureas
      float frameStage = Mth.clamp(drawProgress / 0.65F, 0.0F, 1.0F) * 4.0F;
      for (int edge = 0; edge < 4; edge++) {
         float ep = Mth.clamp(frameStage - (float)edge, 0.0F, 1.0F);
         if (ep > 0.001F) {
            drawAdditiveGoldenSegment(pose, buf, starts[edge], starts[edge].lerp(ends[edge], (double)ep), planeNormal, outerHalf, coreHalf, alpha);
         }
      }
      if (drawProgress > 0.55F && divCount > 0) {
         float divStage = Mth.clamp((drawProgress - 0.55F) / 0.45F, 0.0F, 1.0F) * (float)divCount;
         for (int i = 0; i < divCount; i++) {
            float dp = Mth.clamp(divStage - (float)i, 0.0F, 1.0F);
            if (dp > 0.001F) {
               GoldenRatioGeometry.Line line = frameCons.divisions().get(i);
               Vec3 s = planePoint(center, right, up, line.x0(), line.y0());
               Vec3 e = planePoint(center, right, up, line.x1(), line.y1());
               float divScale = i < 3 ? 0.72F : Math.max(0.38F, 0.72F * (float)Math.pow(0.84, i - 2));
               drawAdditiveGoldenSegment(pose, buf, s, s.lerp(e, (double)dp), planeNormal, outerHalf * divScale, coreHalf * divScale, alpha * 0.68F);
            }
         }
      }
   }

   private static List<Vec3> buildHorseToHandFibonacciSpiral(
      Vec3 center, Vec3 right, Vec3 up, Vec3 handPos, float width, float height, float contractT
   ) {
      List<Vec3> basePts = buildPlanarFibonacciSpiral(center, right, up, width, height, 8);
      if (contractT <= 0.001F) {
         return basePts;
      }
      List<Vec3> out = new ArrayList<>(basePts.size());
      for (Vec3 pt : basePts) {
         out.add(pt.lerp(handPos, (double)contractT));
      }
      return out;
   }

   private static List<Vec3> buildPlanarFibonacciSpiral(Vec3 center, Vec3 right, Vec3 up, float width, float height) {
      return buildPlanarFibonacciSpiral(center, right, up, width, height, 7);
   }

   private static List<Vec3> buildPlanarFibonacciSpiral(Vec3 center, Vec3 right, Vec3 up, float width, float height, int depth) {
      GoldenRatioGeometry.Construction arcCons = GoldenRatioGeometry.build((double)width, (double)height, depth);
      List<GoldenRatioGeometry.Arc> arcs = arcCons.arcs();
      List<Vec3> pts = new ArrayList<>(128);
      for (int a = 0; a < arcs.size(); a++) {
         GoldenRatioGeometry.Arc arc = arcs.get(a);
         int segs = Math.max(12, Math.min(26, Mth.ceil((float)(arc.radius() * 22.0))));
         int startIdx = (a == 0) ? 0 : 1;
         for (int s = startIdx; s <= segs; s++) {
            double lp = (double)s / (double)segs;
            double ang = Mth.lerp(lp, arc.startRadians(), arc.endRadians());
            pts.add(planePoint(center, right, up, arc.centerX() + Math.cos(ang) * arc.radius(), arc.centerY() + Math.sin(ang) * arc.radius()));
         }
      }
      return pts;
   }

   private static void drawProgressiveAdditiveRibbonPath(
      Matrix4f pose,
      VertexConsumer buf,
      List<Vec3> pts,
      float drawProgress,
      Vec3 camPos,
      float outerHalf,
      float coreHalf,
      float alpha,
      float whiteHotMix
   ) {
      int n = pts.size();
      if (n < 2 || drawProgress <= 0.001F || alpha <= 0.01F) {
         return;
      }
      float maxFloat = Mth.clamp(drawProgress, 0.0F, 1.0F) * (float)(n - 1);
      int fullSegs = Mth.floor(maxFloat);
      float frac = maxFloat - (float)fullSegs;

      for (int i = 0; i <= Math.min(fullSegs, n - 2); i++) {
         Vec3 a = pts.get(i);
         Vec3 b = (i == fullSegs && frac > 0.001F) ? a.lerp(pts.get(i + 1), (double)frac) : pts.get(i + 1);
         if (i == fullSegs && frac <= 0.001F) {
            break;
         }
         Vec3 viewNormal = safeVecNorm(camPos.subtract(a), new Vec3(0.0, 1.0, 0.0));
         float segRatio = (float)(i + 1) / (float)Math.max(1, n - 1);
         float tipBoost = Mth.lerp(segRatio, 1.0F, 0.52F);
         float coreR = 1.0F;
         float coreG = Mth.lerp(whiteHotMix, 0.86F, 0.97F);
         float coreB = Mth.lerp(whiteHotMix, 0.22F, 0.78F);
         drawOrientedRibbon(pose, buf, a, b, viewNormal, outerHalf * tipBoost, 1.0F, 0.56F, 0.08F, 0.55F * alpha);
         drawOrientedRibbon(pose, buf, a, b, viewNormal, coreHalf * tipBoost, coreR, coreG, coreB, 0.92F * alpha);
      }
   }

   private static void drawAdditiveGoldenSegment(
      Matrix4f pose, VertexConsumer buf, Vec3 start, Vec3 end, Vec3 planeNormal, float outerHalf, float coreHalf, float alpha
   ) {
      drawOrientedRibbon(pose, buf, start, end, planeNormal, outerHalf, 1.0F, 0.58F, 0.08F, 0.56F * alpha);
      drawOrientedRibbon(pose, buf, start, end, planeNormal, coreHalf, 1.0F, 0.92F, 0.38F, 0.94F * alpha);
   }

   private static void drawAdditiveCameraStar(
      Matrix4f pose, VertexConsumer buf, Camera camera, Vec3 center, float size, float alpha, float rotRad
   ) {
      if (alpha <= 0.01F || size <= 0.01F) {
         return;
      }
      Vector3f left = camera.getLeftVector();
      Vector3f up = camera.getUpVector();
      Vec3 rBase = new Vec3(-left.x, -left.y, -left.z);
      Vec3 uBase = new Vec3(up.x, up.y, up.z);
      Vec3 camDir = safeVecNorm(rBase.cross(uBase), new Vec3(0.0, 1.0, 0.0));

      float c = Mth.cos(rotRad);
      float s = Mth.sin(rotRad);
      Vec3 axisA = rBase.scale(c).add(uBase.scale(s));
      Vec3 axisB = uBase.scale(c).subtract(rBase.scale(s));

      // Dos destellos cruzados largos + nucleo brillante
      drawOrientedRibbon(pose, buf, center.subtract(axisA.scale(size)), center.add(axisA.scale(size)), camDir, size * 0.085F, 1.0F, 0.95F, 0.65F, 0.95F * alpha);
      drawOrientedRibbon(pose, buf, center.subtract(axisB.scale(size)), center.add(axisB.scale(size)), camDir, size * 0.085F, 1.0F, 0.95F, 0.65F, 0.95F * alpha);
      float coreHalf = size * 0.22F;
      Vec3 c0 = center.subtract(axisA.scale(coreHalf)).subtract(axisB.scale(coreHalf));
      Vec3 c1 = center.add(axisA.scale(coreHalf)).subtract(axisB.scale(coreHalf));
      Vec3 c2 = center.add(axisA.scale(coreHalf)).add(axisB.scale(coreHalf));
      Vec3 c3 = center.subtract(axisA.scale(coreHalf)).add(axisB.scale(coreHalf));
      emitDualQuad(buf, pose, c0, c1, c2, c3, 1.0F, 0.98F, 0.86F, alpha);
   }

   private static float easeOutCubic(float v) {
      float t = 1.0F - Mth.clamp(v, 0.0F, 1.0F);
      return 1.0F - t * t * t;
   }

   private static float easeInCubic(float v) {
      float t = Mth.clamp(v, 0.0F, 1.0F);
      return t * t * t;
   }

   private static void renderScene9Act3PurpleKanjis(
      PoseStack poseStack,
      BufferSource buffers,
      Minecraft mc,
      RaceCinematicClientState.ActiveView view,
      Camera camera,
      float partialTick,
      float age
   ) {
      if (age < 44.0F || age > 248.0F) {
         return;
      }
      Vec3 center = view.anchorA();
      float fadeOut = Mth.clamp((248.0F - age) / 18.0F, 0.0F, 1.0F);
      if (fadeOut <= 0.02F) {
         return;
      }

      Matrix4f pose = poseStack.last().pose();
      Matrix3f normal = poseStack.last().normal();

      // Base orientada a la camara para colocar todos los kanjis detras y a los lados
      // del jugador sentado, evitando tapar la lente de la camara
      Vec3 toCam = camera.getPosition().subtract(center).multiply(1.0, 0.0, 1.0);
      toCam = toCam.lengthSqr() > 1.0E-5 ? toCam.normalize() : new Vec3(0.0, 0.0, 1.0);
      Vec3 camBack = toCam.scale(-1.0);
      Vec3 camRight = new Vec3(-toCam.z, 0.0, toCam.x);

      RenderType purpleType = RenderType.entityTranslucent(KANJI_GO_PURPLE);
      VertexConsumer buf = buffers.getBuffer(purpleType);
      for (int i = 0; i < 14; i++) {
         float itemStart = 44.0F + i * 3.4F;
         float itemAppear = smoothStep((age - itemStart) / 14.0F);
         if (itemAppear <= 0.01F) {
            continue;
         }
         double arcFraction = ((double)i / 13.0) * 2.0 - 1.0;
         double angle = arcFraction * Math.toRadians(105.0) + Math.sin(age * 0.04 + i) * 0.14;
         double baseRadius = 1.75 + (i % 4) * 0.25;
         double radius = age >= 158.0F && age < 200.0F
            ? Mth.lerp((age - 158.0F) / 42.0F, baseRadius, 1.25 + (i % 3) * 0.25)
            : baseRadius;
         float cycle = ((age - 44.0F) * 0.018F + i * 0.14F) % 1.0F;
         double yOff = age >= 158.0F && age < 200.0F
            ? Mth.lerp((age - 158.0F) / 42.0F, 0.95, 0.25) + (i % 3) * 0.22
            : 0.28 + cycle * 1.48;
         float trembleX = Mth.sin(age * 2.5F + i * 1.7F) * 0.036F;
         float trembleY = Mth.cos(age * 2.9F + i * 2.2F) * 0.036F;
         Vec3 radial = camBack.scale(Math.cos(angle)).add(camRight.scale(Math.sin(angle)));
         Vec3 pos = center.add(radial.scale(radius)).add(trembleX, yOff + trembleY, 0.0);
         float size = (0.27F + (i % 3) * 0.04F) * (0.55F + 0.45F * itemAppear);
         float itemAlpha = fadeOut * itemAppear * (1.0F - cycle * 0.30F);
         drawKanjiQuad(pose, normal, buf, camera, pos, size, Mth.sin(age * 0.15F + i) * 0.14F, 0.94F, 0.72F, 1.0F, itemAlpha);
      }
      buffers.endBatch(purpleType);

      if (age >= 158.0F && age < 170.0F) {
         Vec3 forward = view.anchorB().multiply(1.0, 0.0, 1.0);
         forward = forward.lengthSqr() > 1.0E-5 ? forward.normalize() : new Vec3(0.0, 0.0, 1.0);
         Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
         double sideSign = view.entityId1() != 0 ? 1.0 : -1.0;
         Vec3 templePos = center.add(right.scale(0.28 * sideSign)).add(0.0, 1.12, 0.0);

         RenderType lightType = RenderType.lightning();
         VertexConsumer ringBuf = buffers.getBuffer(lightType);
         float outerT = Mth.clamp((age - 158.0F) / 12.0F, 0.0F, 1.0F);
         drawColoredSpinRing(
            pose,
            ringBuf,
            templePos,
            right,
            Mth.lerp(outerT, 0.06F, 0.56F),
            0.022F * (1.0F - outerT * 0.5F),
            age * 0.6F,
            0.22F,
            0.90F,
            1.0F,
            0.85F,
            0.98F,
            1.0F,
            (1.0F - outerT) * 0.92F
         );
         if (age < 164.0F) {
            float flashT = Mth.clamp((age - 158.0F) / 6.0F, 0.0F, 1.0F);
            drawColoredSpinRing(
               pose,
               ringBuf,
               templePos,
               right,
               Mth.lerp(flashT, 0.04F, 0.30F),
               0.028F * (1.0F - flashT * 0.4F),
               -age * 0.7F,
               0.85F,
               0.98F,
               1.0F,
               1.0F,
               1.0F,
               1.0F,
               (1.0F - flashT) * 0.98F
            );
         }
         buffers.endBatch(lightType);
      }

      if (age >= 156.0F && age < 204.0F) {
         float popT = Mth.clamp((age - 156.0F) / 6.0F, 0.0F, 1.0F);
         float shotAlpha = popT * Mth.clamp((204.0F - age) / 12.0F, 0.0F, 1.0F);
         RenderType crimsonType = RenderType.entityTranslucent(KANJI_DO_CRIMSON);
         VertexConsumer cBuf = buffers.getBuffer(crimsonType);
         for (int i = 0; i < 6; i++) {
            double arcFraction = ((double)i / 5.0) * 2.0 - 1.0;
            double angle = arcFraction * Math.toRadians(98.0) - Math.sin(age * 0.05 + i) * 0.12;
            double r = 1.65 + (i % 2) * 0.35;
            double yOff = 0.45 + (i % 3) * 0.42;
            Vec3 radial = camBack.scale(Math.cos(angle)).add(camRight.scale(Math.sin(angle)));
            Vec3 pos = center.add(radial.scale(r)).add(0.0, yOff, 0.0);
            float scale = Mth.lerp(popT, 0.40F, 1.12F);
            drawKanjiQuad(pose, normal, cBuf, camera, pos, (0.28F + (i % 2) * 0.05F) * scale, Mth.cos(age * 0.22F + i) * 0.16F, 1.0F, 0.80F, 0.96F, shotAlpha * 0.92F);
         }
         buffers.endBatch(crimsonType);
      }

      if (age >= 200.0F && age < 248.0F) {
         float popT = Mth.clamp((age - 200.0F) / 8.0F, 0.0F, 1.0F);
         float emergeAlpha = popT * Mth.clamp((248.0F - age) / 14.0F, 0.0F, 1.0F);
         RenderType goldType = RenderType.entityTranslucent(KANJI_GO_GOLD);
         VertexConsumer gBuf = buffers.getBuffer(goldType);
         for (int i = 0; i < 6; i++) {
            double arcFraction = ((double)i / 5.0) * 2.0 - 1.0;
            double angle = arcFraction * Math.toRadians(100.0) + Math.cos(age * 0.04 + i) * 0.12;
            double r = Mth.lerp(popT, 1.45, 2.25) + (i % 2) * 0.28;
            double yOff = 0.38 + (i % 3) * 0.48;
            Vec3 radial = camBack.scale(Math.cos(angle)).add(camRight.scale(Math.sin(angle)));
            Vec3 pos = center.add(radial.scale(r)).add(0.0, yOff, 0.0);
            float scale = Mth.lerp(popT, 0.42F, 1.10F);
            drawKanjiQuad(pose, normal, gBuf, camera, pos, (0.28F + (i % 2) * 0.05F) * scale, Mth.sin(age * 0.20F + i) * 0.14F, 1.0F, 0.90F, 0.65F, emergeAlpha * 0.90F);
         }
         buffers.endBatch(goldType);
      }
   }

   private static void renderScene10Act1AwakenVfx(
      PoseStack poseStack,
      BufferSource buffers,
      Minecraft mc,
      RaceCinematicClientState.ActiveView view,
      Camera camera,
      float partialTick,
      float age
   ) {
      Vec3 center = livePosOrAnchor(mc, view.entityId0(), view.anchorA(), partialTick);
      float alpha = Mth.clamp(age / 8.0F, 0.0F, 1.0F) * Mth.clamp((90.0F - age) / 12.0F, 0.0F, 1.0F);
      if (alpha <= 0.02F) {
         return;
      }

      Matrix4f pose = poseStack.last().pose();
      Matrix3f normal = poseStack.last().normal();
      RenderType goldType = RenderType.entityTranslucent(KANJI_GO_GOLD);
      VertexConsumer buf = buffers.getBuffer(goldType);
      for (int i = 0; i < 6; i++) {
         double theta = (Math.PI * 2.0 * i / 6.0) + age * 0.04;
         float cycle = (age * 0.025F + i * 0.21F) % 1.0F;
         Vec3 pos = center.add(Math.cos(theta) * 1.15, 0.6 + cycle * 1.8, Math.sin(theta) * 1.15);
         drawKanjiQuad(pose, normal, buf, camera, pos, 0.38F, Mth.sin(age * 0.2F + i) * 0.12F, 1.0F, 0.92F, 0.68F, alpha * 0.85F);
      }
      buffers.endBatch(goldType);
   }

   private static void renderScene3LaunchWindVfx(
      PoseStack poseStack,
      BufferSource buffers,
      Minecraft mc,
      RaceCinematicClientState.ActiveView view,
      Camera camera,
      float partialTick,
      float age
   ) {
      if (age < 412.0F) {
         return;
      }
      Vec3 dir = safeVecNorm(view.anchorB().subtract(view.anchorA()), new Vec3(0.0, 0.0, 1.0));
      Vec3 right = new Vec3(-dir.z, 0.0, dir.x);
      Vec3 packCenter = computePackCenter6(mc, view, partialTick, view.anchorA());
      float alpha = smoothStep((age - 412.0F) / 8.0F) * Mth.clamp((450.0F - age) / 10.0F, 0.0F, 1.0F);
      if (alpha <= 0.02F) {
         return;
      }
      Matrix4f pose = poseStack.last().pose();
      RenderType windType = RenderType.lightning();
      VertexConsumer wBuf = buffers.getBuffer(windType);
      renderWhiteWindStreaks3D(pose, wBuf, camera.getPosition(), packCenter, dir, right, age, 28, 1.0F, alpha * 0.72F);
      buffers.endBatch(windType);
   }

   private static void renderScene11RaceFinishVfx(
      PoseStack poseStack,
      BufferSource buffers,
      Minecraft mc,
      RaceCinematicClientState.ActiveView view,
      Camera camera,
      float partialTick,
      float age
   ) {
      Vec3 dir = safeVecNorm(view.anchorC(), safeVecNorm(view.anchorB().subtract(view.anchorA()), new Vec3(0.0, 0.0, 1.0)));
      Vec3 right = new Vec3(-dir.z, 0.0, dir.x);
      int winnerSlot = Mth.clamp(view.extraFlags(), 0, 5);
      Vec3 winnerPos = livePosOrAnchor(mc, view.entityIdForSlot(winnerSlot), view.anchorB(), partialTick);
      Vec3 packCenter = computePackCenter6(mc, view, partialTick, winnerPos);
      Vec3 camPos = camera.getPosition();

      Vec3 windAnchor = age >= 1440.0F ? winnerPos : packCenter;
      if (age >= 270.0F && age < 365.0F) {
         windAnchor = livePosOrAnchor(mc, view.entityIdForSlot(0), packCenter, partialTick);
      } else if (age >= 365.0F && age < 455.0F) {
         windAnchor = livePosOrAnchor(mc, view.entityIdForSlot(1), packCenter, partialTick);
      } else if (age >= 455.0F && age < 545.0F) {
         windAnchor = livePosOrAnchor(mc, view.entityIdForSlot(2), packCenter, partialTick);
      } else if (age >= 665.0F && age < 745.0F) {
         windAnchor = livePosOrAnchor(mc, view.entityIdForSlot(3), packCenter, partialTick);
      } else if (age >= 745.0F && age < 825.0F) {
         windAnchor = livePosOrAnchor(mc, view.entityIdForSlot(4), packCenter, partialTick);
      } else if (age >= 825.0F && age < 905.0F) {
         windAnchor = livePosOrAnchor(mc, view.entityIdForSlot(5), packCenter, partialTick);
      } else if (age >= 1245.0F && age < 1310.0F) {
         windAnchor = livePosOrAnchor(mc, view.entityIdForSlot((winnerSlot + 1) % 6), packCenter, partialTick);
      } else if (age >= 1310.0F && age < 1375.0F) {
         windAnchor = livePosOrAnchor(mc, view.entityIdForSlot((winnerSlot + 2) % 6), packCenter, partialTick);
      } else if (age >= 1375.0F && age < 1440.0F) {
         windAnchor = winnerPos;
      }

      Matrix4f pose = poseStack.last().pose();
      Matrix3f normal = poseStack.last().normal();

      // 1) Lineas blancas aerodinamicas 3D simulando viento real alrededor de caballos y rostros (0..1690)
      if (age < 1690.0F) {
         float windAlpha = smoothStep(age / 20.0F) * (age > 1645.0F ? Mth.clamp((1690.0F - age) / 45.0F, 0.0F, 1.0F) : 1.0F);
         int streakCount = age >= 1440.0F ? 44 : (age >= 1180.0F ? 38 : 28);
         float speedScale = age >= 1440.0F ? 1.55F : (age >= 1180.0F ? 1.25F : 1.0F);
         if (windAlpha > 0.02F) {
            RenderType windType = RenderType.lightning();
            VertexConsumer wBuf = buffers.getBuffer(windType);
            renderWhiteWindStreaks3D(pose, wBuf, camPos, windAnchor, dir, right, age, streakCount, speedScale, windAlpha * 0.78F);

            // 2) Estela organica de aire blanco-dorado-cian desprendiendose del #1 durante el rebase (1440..1665)
            if (age >= 1440.0F && age < 1665.0F) {
               float wakeAlpha = smoothStep(Mth.clamp((age - 1440.0F) / 14.0F, 0.0F, 1.0F))
                  * Mth.clamp((1665.0F - age) / 22.0F, 0.0F, 1.0F);
               if (wakeAlpha > 0.02F) {
                  renderOrganicWinnerWake(pose, wBuf, camPos, winnerPos, dir, right, age, wakeAlpha);
               }
            }
            buffers.endBatch(windType);
         }
      }

      // 3) Kanjis pixel-art 16x16 ubicados DETRAS/FLANQUEANDO al sujeto (nunca enfrente de la lente)
      if (age >= 1180.0F) {
         Vec3 subj = age >= 1375.0F ? winnerPos : windAnchor;
         Vec3 camToSubj = safeVecNorm(subj.subtract(camPos).multiply(1.0, 0.0, 1.0), dir);
         Vec3 camSide = new Vec3(-camToSubj.z, 0.0, camToSubj.x);

         if (age < 1645.0F) {
            float clashAlpha = smoothStep(Mth.clamp((age - 1180.0F) / 16.0F, 0.0F, 1.0F))
               * Mth.clamp((1645.0F - age) / 14.0F, 0.0F, 1.0F);
            if (clashAlpha > 0.02F) {
               RenderType purpleType = RenderType.entityTranslucent(KANJI_GO_PURPLE);
               VertexConsumer pBuf = buffers.getBuffer(purpleType);
               for (int i = 0; i < 6; i++) {
                  double back = 3.6 + (double)(i % 3) * 1.3;
                  double sideDist = ((i % 2 == 0) ? 1.0 : -1.0) * (3.0 + (double)(i / 2) * 1.25);
                  float rise = (age * 0.028F + i * 0.21F) % 1.0F;
                  Vec3 pos = subj.add(camToSubj.scale(back)).add(camSide.scale(sideDist)).add(0.0, 1.1 + rise * 2.2, 0.0);
                  if (pos.distanceToSqr(camPos) > 16.0) {
                     drawKanjiQuad(pose, normal, pBuf, camera, pos, 0.28F + (i % 2) * 0.04F, Mth.sin(age * 0.14F + i) * 0.10F, 1.0F, 0.92F, 1.0F, clashAlpha * 0.88F);
                  }
               }
               buffers.endBatch(purpleType);

               RenderType crimsonType = RenderType.entityTranslucent(KANJI_DO_CRIMSON);
               VertexConsumer cBuf = buffers.getBuffer(crimsonType);
               for (int i = 0; i < 6; i++) {
                  double back = 4.1 + (double)((i + 1) % 3) * 1.25;
                  double sideDist = ((i % 2 == 0) ? -1.0 : 1.0) * (3.2 + (double)(i / 2) * 1.2);
                  float rise = (age * 0.032F + i * 0.26F) % 1.0F;
                  Vec3 pos = subj.add(camToSubj.scale(back)).add(camSide.scale(sideDist)).add(0.0, 1.3 + rise * 2.3, 0.0);
                  if (pos.distanceToSqr(camPos) > 16.0) {
                     drawKanjiQuad(pose, normal, cBuf, camera, pos, 0.27F + (i % 2) * 0.04F, Mth.cos(age * 0.16F + i) * 0.12F, 1.0F, 0.90F, 0.92F, clashAlpha * 0.86F);
                  }
               }
               buffers.endBatch(crimsonType);
            }
         } else {
            float winAlpha = smoothStep(Mth.clamp((age - 1645.0F) / 12.0F, 0.0F, 1.0F))
               * Mth.clamp((1750.0F - age) / 20.0F, 0.0F, 1.0F);
            if (winAlpha > 0.02F) {
               RenderType goldType = RenderType.entityTranslucent(KANJI_GO_GOLD);
               VertexConsumer gBuf = buffers.getBuffer(goldType);
               for (int i = 0; i < 8; i++) {
                  double back = 3.8 + (double)(i % 3) * 1.4;
                  double sideDist = ((i % 2 == 0) ? 1.0 : -1.0) * (2.9 + (double)(i / 2) * 1.15);
                  float rise = (age * 0.024F + i * 0.18F) % 1.0F;
                  Vec3 pos = winnerPos.add(camToSubj.scale(back)).add(camSide.scale(sideDist)).add(0.0, 1.4 + rise * 2.4, 0.0);
                  if (pos.distanceToSqr(camPos) > 18.0) {
                     drawKanjiQuad(pose, normal, gBuf, camera, pos, 0.30F + (i % 2) * 0.04F, Mth.sin(age * 0.16F + i) * 0.10F, 1.0F, 0.96F, 0.78F, winAlpha * 0.90F);
                  }
               }
               buffers.endBatch(goldType);
            }
         }
      }
   }

   private static void renderWhiteWindStreaks3D(
      Matrix4f pose,
      VertexConsumer buf,
      Vec3 camPos,
      Vec3 anchor,
      Vec3 dir,
      Vec3 right,
      float age,
      int count,
      float speedScale,
      float alpha
   ) {
      for (int i = 0; i < count; i++) {
         double seed1 = Math.sin((double)(i * 12.9898 + 1.3));
         double seed2 = Math.cos((double)(i * 78.233 + 4.7));
         double sideOff = seed1 * 4.6;
         double heightOff = 0.35 + (seed2 * 0.5 + 0.5) * 2.55;
         float cycle = (age * (0.095F * speedScale) + (float)i * 0.173F) % 1.0F;
         double alongStart = 5.5 - (double)cycle * 14.5;
         double streakLen = (2.6 + (double)(i % 4) * 0.95) * (double)speedScale;

         Vec3 head = anchor.add(right.scale(sideOff)).add(dir.scale(alongStart)).add(0.0, heightOff, 0.0);
         Vec3 mid = head.subtract(dir.scale(streakLen * 0.5))
            .add(right.scale(0.07 * Math.sin((double)(age * 0.25F + i))))
            .add(0.0, 0.05 * Math.cos((double)(age * 0.22F + i)), 0.0);
         Vec3 tail = head.subtract(dir.scale(streakLen));

         if (head.distanceToSqr(camPos) < 1.9 || mid.distanceToSqr(camPos) < 1.9) {
            continue;
         }

         float lifeFade = (float)Math.sin((double)cycle * Math.PI);
         float a = alpha * Mth.clamp(lifeFade * 1.35F, 0.0F, 1.0F);
         if (a <= 0.02F) {
            continue;
         }
         Vec3 camDir = safeVecNorm(camPos.subtract(mid), new Vec3(0.0, 1.0, 0.0));
         drawTaperedWindSegment(pose, buf, head, mid, camDir, 0.004F, 0.022F, 1.0F, 1.0F, 1.0F, a * 0.45F, a);
         drawTaperedWindSegment(pose, buf, mid, tail, camDir, 0.022F, 0.002F, 0.96F, 0.98F, 1.0F, a, 0.0F);
      }
   }

   private static void renderOrganicWinnerWake(
      Matrix4f pose,
      VertexConsumer buf,
      Vec3 camPos,
      Vec3 winnerPos,
      Vec3 dir,
      Vec3 right,
      float age,
      float alpha
   ) {
      // 1) 6 cintas organicas fluidas que nacen de hombros, pecho y cascos del caballo #1
      double[][] originOffsets = {
         {-0.52, 1.05, 0.95},
         { 0.52, 1.05, 0.95},
         {-0.42, 0.22, 0.65},
         { 0.42, 0.22, 0.65},
         {-0.36, 1.88, 0.15},
         { 0.36, 1.88, 0.15}
      };

      int segs = 12;
      double totalLen = 9.5;
      for (int sIdx = 0; sIdx < originOffsets.length; sIdx++) {
         double sideSign = originOffsets[sIdx][0] < 0.0 ? -1.0 : 1.0;
         Vec3 origin = winnerPos
            .add(right.scale(originOffsets[sIdx][0]))
            .add(dir.scale(originOffsets[sIdx][2]))
            .add(0.0, originOffsets[sIdx][1], 0.0);

         Vec3 prev = origin;
         float prevW = 0.065F;
         float prevA = alpha * 0.90F;

         for (int k = 1; k <= segs; k++) {
            float u = (float)k / (float)segs;
            float env = smoothStep(u / 0.18F) * (1.0F - u);
            double waveSide = sideSign * (double)u * 1.15
               + Math.sin((double)(u * 5.2F - age * 0.52F + sIdx * 1.3F)) * (0.28 * (double)u + 0.05);
            double waveUp = Math.cos((double)(u * 4.4F - age * 0.45F + sIdx * 0.9F)) * (0.22 * (double)u)
               + (double)(u * u) * 0.45;
            Vec3 cur = origin
               .subtract(dir.scale((double)u * totalLen))
               .add(right.scale(waveSide))
               .add(0.0, waveUp, 0.0);

            float w = 0.082F * (0.35F + 0.65F * (1.0F - u));
            float a = alpha * Mth.clamp(env * 1.15F, 0.0F, 0.95F);
            float r = Mth.lerp(u, 1.0F, 0.85F);
            float g = Mth.lerp(u, 0.95F, 0.96F);
            float b = Mth.lerp(u, 0.65F, 1.0F);
            Vec3 camN = safeVecNorm(camPos.subtract(cur), new Vec3(0.0, 1.0, 0.0));
            if (cur.distanceToSqr(camPos) > 1.4 && prev.distanceToSqr(camPos) > 1.4) {
               drawTaperedWindSegment(pose, buf, prev, cur, camN, prevW, w, r, g, b, prevA, a);
            }
            prev = cur;
            prevW = w;
            prevA = a;
         }
      }

      // 2) 3 arcos parabolicos de ruptura aerodinamica abriendo el aire frente al pecho del caballo
      for (int arc = 0; arc < 3; arc++) {
         double forwardLead = 1.25 - (double)arc * 0.45;
         double arcHeight = 0.85 + (double)arc * 0.42;
         double arcSpread = 1.35 + (double)arc * 0.35;
         float pulse = 0.75F + 0.25F * Mth.sin(age * 0.42F - arc * 1.1F);
         int arcSegs = 12;
         Vec3 prevPt = null;
         for (int k = 0; k <= arcSegs; k++) {
            float t = -1.0F + 2.0F * ((float)k / (float)arcSegs); // -1..+1
            float edgeFade = 1.0F - t * t;
            Vec3 pt = winnerPos
               .add(dir.scale(forwardLead - (double)(t * t) * 2.15))
               .add(right.scale((double)t * arcSpread))
               .add(0.0, arcHeight - (double)(t * t) * 0.25 + 0.06 * Math.sin((double)(age * 0.4F + k)), 0.0);
            if (prevPt != null && pt.distanceToSqr(camPos) > 1.8 && prevPt.distanceToSqr(camPos) > 1.8) {
               Vec3 camN = safeVecNorm(camPos.subtract(pt), new Vec3(0.0, 1.0, 0.0));
               float a = alpha * pulse * Mth.clamp(edgeFade * 1.25F, 0.0F, 0.82F);
               drawTaperedWindSegment(pose, buf, prevPt, pt, camN, 0.028F, 0.028F, 0.96F, 0.98F, 1.0F, a, a);
            }
            prevPt = pt;
         }
      }
   }

   private static void drawTaperedWindSegment(
      Matrix4f pose,
      VertexConsumer buf,
      Vec3 start,
      Vec3 end,
      Vec3 planeNormal,
      float startHalfW,
      float endHalfW,
      float r,
      float g,
      float b,
      float aStart,
      float aEnd
   ) {
      Vec3 tangent = end.subtract(start);
      if (tangent.lengthSqr() < 1.0E-8) {
         return;
      }
      tangent = tangent.normalize();
      Vec3 side = planeNormal.cross(tangent);
      if (side.lengthSqr() < 1.0E-8) {
         return;
      }
      side = side.normalize();
      Vec3 s0 = side.scale(startHalfW);
      Vec3 s1 = side.scale(endHalfW);

      Vec3 p0 = start.add(s0);
      Vec3 p1 = end.add(s1);
      Vec3 p2 = end.subtract(s1);
      Vec3 p3 = start.subtract(s0);

      buf.vertex(pose, (float)p0.x, (float)p0.y, (float)p0.z).color(r, g, b, aStart).endVertex();
      buf.vertex(pose, (float)p1.x, (float)p1.y, (float)p1.z).color(r, g, b, aEnd).endVertex();
      buf.vertex(pose, (float)p2.x, (float)p2.y, (float)p2.z).color(r, g, b, aEnd).endVertex();
      buf.vertex(pose, (float)p3.x, (float)p3.y, (float)p3.z).color(r, g, b, aStart).endVertex();

      buf.vertex(pose, (float)p3.x, (float)p3.y, (float)p3.z).color(r, g, b, aStart).endVertex();
      buf.vertex(pose, (float)p2.x, (float)p2.y, (float)p2.z).color(r, g, b, aEnd).endVertex();
      buf.vertex(pose, (float)p1.x, (float)p1.y, (float)p1.z).color(r, g, b, aEnd).endVertex();
      buf.vertex(pose, (float)p0.x, (float)p0.y, (float)p0.z).color(r, g, b, aStart).endVertex();
   }

   private static Vec3 computePackCenter6(
      Minecraft mc, RaceCinematicClientState.ActiveView view, float partialTick, Vec3 fallback
   ) {
      double sx = 0.0;
      double sy = 0.0;
      double sz = 0.0;
      int count = 0;
      for (int slot = 0; slot < 6; slot++) {
         int id = view.entityIdForSlot(slot);
         if (id >= 0 && mc.level != null) {
            Entity e = mc.level.getEntity(id);
            if (e != null && e.isAlive()) {
               Vec3 p = e.getPosition(partialTick);
               sx += p.x;
               sy += p.y;
               sz += p.z;
               count++;
            }
         }
      }
      return count > 0 ? new Vec3(sx / (double)count, sy / (double)count, sz / (double)count) : fallback;
   }

   private static void drawKanjiQuad(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer buf,
      Camera camera,
      Vec3 center,
      float halfSize,
      float rollRadians,
      float r,
      float g,
      float b,
      float a
   ) {
      Vector3f left = camera.getLeftVector();
      Vector3f up = camera.getUpVector();
      float cos = Mth.cos(rollRadians);
      float sin = Mth.sin(rollRadians);

      Vector3f rightVec = new Vector3f(
         -left.x * cos + up.x * sin,
         -left.y * cos + up.y * sin,
         -left.z * cos + up.z * sin
      ).mul(halfSize);
      Vector3f upVec = new Vector3f(
         left.x * sin + up.x * cos,
         left.y * sin + up.y * cos,
         left.z * sin + up.z * cos
      ).mul(halfSize);

      double x0 = center.x - rightVec.x - upVec.x;
      double y0 = center.y - rightVec.y - upVec.y;
      double z0 = center.z - rightVec.z - upVec.z;

      double x1 = center.x + rightVec.x - upVec.x;
      double y1 = center.y + rightVec.y - upVec.y;
      double z1 = center.z + rightVec.z - upVec.z;

      double x2 = center.x + rightVec.x + upVec.x;
      double y2 = center.y + rightVec.y + upVec.y;
      double z2 = center.z + rightVec.z + upVec.z;

      double x3 = center.x - rightVec.x + upVec.x;
      double y3 = center.y - rightVec.y + upVec.y;
      double z3 = center.z - rightVec.z + upVec.z;

      int light = LightTexture.FULL_BRIGHT;
      buf.vertex(pose, (float)x0, (float)y0, (float)z0).color(r, g, b, a).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normalMatrix, 0.0F, 1.0F, 0.0F).endVertex();
      buf.vertex(pose, (float)x1, (float)y1, (float)z1).color(r, g, b, a).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normalMatrix, 0.0F, 1.0F, 0.0F).endVertex();
      buf.vertex(pose, (float)x2, (float)y2, (float)z2).color(r, g, b, a).uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normalMatrix, 0.0F, 1.0F, 0.0F).endVertex();
      buf.vertex(pose, (float)x3, (float)y3, (float)z3).color(r, g, b, a).uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normalMatrix, 0.0F, 1.0F, 0.0F).endVertex();
   }

   private static void renderFibonacciGoldenSymbol(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 horizontal,
      Vec3 vertical,
      float width,
      float height,
      float frameProgress,
      float spiralProgress,
      float alpha,
      float thicknessScale
   ) {
      if (alpha <= 0.01F || (frameProgress <= 0.001F && spiralProgress <= 0.001F)) {
         return;
      }
      Vec3 right = safeVecNorm(horizontal, new Vec3(1.0, 0.0, 0.0));
      Vec3 up = safeVecNorm(vertical, new Vec3(0.0, 1.0, 0.0));
      Vec3 planeNormal = safeVecNorm(right.cross(up), new Vec3(0.0, 0.0, 1.0));

      float outerHalf = 0.022F * thicknessScale;
      float coreHalf = 0.009F * thicknessScale;

      if (frameProgress > 0.001F) {
         Vec3 topLeft = planePoint(center, right, up, -width * 0.5, height * 0.5);
         Vec3 topRight = planePoint(center, right, up, width * 0.5, height * 0.5);
         Vec3 bottomRight = planePoint(center, right, up, width * 0.5, -height * 0.5);
         Vec3 bottomLeft = planePoint(center, right, up, -width * 0.5, -height * 0.5);
         Vec3[] starts = new Vec3[]{topLeft, topRight, bottomRight, bottomLeft};
         Vec3[] ends = new Vec3[]{topRight, bottomRight, bottomLeft, topLeft};

         GoldenRatioGeometry.Construction frameCons = GoldenRatioGeometry.build((double)width, (double)height, 8);
         int divCount = frameCons.divisions().size();
         int segCount = 4 + divCount;
         float scaled = Mth.clamp(frameProgress, 0.0F, 1.0F) * (float)segCount;

         for (int edge = 0; edge < 4; edge++) {
            float ep = Mth.clamp(scaled - (float)edge, 0.0F, 1.0F);
            if (ep > 0.0F) {
               drawGoldenPlanarSegment(pose, consumer, starts[edge], starts[edge].lerp(ends[edge], (double)ep), planeNormal, outerHalf, coreHalf, alpha);
            }
         }
         if (scaled > 4.0F) {
            float divProgress = scaled - 4.0F;
            for (int i = 0; i < divCount; i++) {
               float lp = Mth.clamp(divProgress - (float)i, 0.0F, 1.0F);
               if (lp > 0.0F) {
                  GoldenRatioGeometry.Line line = frameCons.divisions().get(i);
                  Vec3 s = planePoint(center, right, up, line.x0(), line.y0());
                  Vec3 e = planePoint(center, right, up, line.x1(), line.y1());
                  drawGoldenPlanarSegment(pose, consumer, s, s.lerp(e, (double)lp), planeNormal, outerHalf * 0.88F, coreHalf * 0.88F, alpha * 0.82F);
               }
            }
         }
      }

      if (spiralProgress > 0.001F) {
         GoldenRatioGeometry.Construction arcCons = GoldenRatioGeometry.build((double)width, (double)height, 12);
         int arcCount = arcCons.arcs().size();
         if (arcCount > 0) {
            float scaledArc = Mth.clamp(spiralProgress, 0.0F, 1.0F) * (float)arcCount;
            for (int a = 0; a < arcCount; a++) {
               float ap = Mth.clamp(scaledArc - (float)a, 0.0F, 1.0F);
               if (ap > 0.0F) {
                  GoldenRatioGeometry.Arc arc = arcCons.arcs().get(a);
                  int totalSegs = Math.max(48, Mth.ceil((float)(arc.radius() * 96.0)));
                  int visibleSegs = Math.max(1, Mth.ceil((float)totalSegs * ap));
                  Vec3 prev = null;
                  for (int s = 0; s <= visibleSegs; s++) {
                     double lp = Math.min((double)ap, (double)s / (double)totalSegs);
                     double ang = Mth.lerp(lp, arc.startRadians(), arc.endRadians());
                     Vec3 pt = planePoint(center, right, up, arc.centerX() + Math.cos(ang) * arc.radius(), arc.centerY() + Math.sin(ang) * arc.radius());
                     if (prev != null) {
                        drawGoldenPlanarSegment(pose, consumer, prev, pt, planeNormal, outerHalf, coreHalf, alpha);
                     }
                     prev = pt;
                     if (lp >= (double)ap) {
                        break;
                     }
                  }
               }
            }
         }
      }
   }

   private static Vec3 planePoint(Vec3 center, Vec3 right, Vec3 up, double x, double y) {
      return center.add(right.scale(x)).add(up.scale(y));
   }

   private static void drawGoldenPlanarSegment(
      Matrix4f pose, VertexConsumer buf, Vec3 start, Vec3 end, Vec3 planeNormal, float outerHalf, float coreHalf, float alpha
   ) {
      drawOrientedRibbon(pose, buf, start, end, planeNormal, outerHalf, 1.0F, 0.29F, 0.035F, 0.92F * alpha);
      drawOrientedRibbon(pose, buf, start, end, planeNormal, coreHalf, 1.0F, 0.84F, 0.18F, 0.98F * alpha);
   }

   private static void drawOrientedRibbon(
      Matrix4f pose, VertexConsumer buf, Vec3 start, Vec3 end, Vec3 planeNormal, float halfWidth, float r, float g, float b, float a
   ) {
      Vec3 tangent = end.subtract(start);
      if (tangent.lengthSqr() < 1.0E-8) {
         return;
      }
      tangent = tangent.normalize();
      Vec3 side = planeNormal.cross(tangent);
      if (side.lengthSqr() < 1.0E-8) {
         return;
      }
      side = side.normalize().scale(halfWidth);
      Vec3 p0 = start.add(side);
      Vec3 p1 = end.add(side);
      Vec3 p2 = end.subtract(side);
      Vec3 p3 = start.subtract(side);
      buf.vertex(pose, (float)p0.x, (float)p0.y, (float)p0.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p1.x, (float)p1.y, (float)p1.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p2.x, (float)p2.y, (float)p2.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p3.x, (float)p3.y, (float)p3.z).color(r, g, b, a).endVertex();

      buf.vertex(pose, (float)p3.x, (float)p3.y, (float)p3.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p2.x, (float)p2.y, (float)p2.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p1.x, (float)p1.y, (float)p1.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p0.x, (float)p0.y, (float)p0.z).color(r, g, b, a).endVertex();
   }

   private static void drawDualGoldenRing(
      Matrix4f pose, VertexConsumer buf, Vec3 center, Vec3 axisNormal, float radius, float halfWidth, float spinPhase, float alpha
   ) {
      drawColoredSpinRing(pose, buf, center, axisNormal, radius, halfWidth, spinPhase, 1.0F, 0.29F, 0.035F, 1.0F, 0.84F, 0.18F, alpha);
   }

   private static void drawColoredSpinRing(
      Matrix4f pose,
      VertexConsumer buf,
      Vec3 center,
      Vec3 axisNormal,
      float radius,
      float halfWidth,
      float spinPhase,
      float outR,
      float outG,
      float outB,
      float coreR,
      float coreG,
      float coreB,
      float a
   ) {
      if (a <= 0.01F || radius <= 0.02F) {
         return;
      }
      Vec3 norm = safeVecNorm(axisNormal, new Vec3(0.0, 1.0, 0.0));
      Vec3 seed = Math.abs(norm.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
      Vec3 u = norm.cross(seed).normalize();
      Vec3 v = norm.cross(u).normalize();

      int segs = 48;
      float coreHW = halfWidth * 0.48F;
      float depthHW = halfWidth * 0.72F;
      Vec3 depthOff = norm.scale(depthHW);
      Vec3 coreDepthOff = norm.scale(depthHW * 0.50F);

      for (int i = 0; i < segs; i++) {
         float t0 = spinPhase + (float)(Math.PI * 2.0 * i / segs);
         float t1 = spinPhase + (float)(Math.PI * 2.0 * (i + 1) / segs);
         Vec3 p0 = u.scale(Mth.cos(t0)).add(v.scale(Mth.sin(t0)));
         Vec3 p1 = u.scale(Mth.cos(t1)).add(v.scale(Mth.sin(t1)));

         Vec3 c0 = center.add(p0.scale(radius));
         Vec3 c1 = center.add(p1.scale(radius));

         emitDualQuad(buf, pose, c0.add(p0.scale(halfWidth)), c1.add(p1.scale(halfWidth)), c1.subtract(p1.scale(halfWidth)), c0.subtract(p0.scale(halfWidth)), outR, outG, outB, 0.76F * a);
         emitDualQuad(buf, pose, c0.add(depthOff), c1.add(depthOff), c1.subtract(depthOff), c0.subtract(depthOff), outR, outG, outB, 0.62F * a);

         emitDualQuad(buf, pose, c0.add(p0.scale(coreHW)), c1.add(p1.scale(coreHW)), c1.subtract(p1.scale(coreHW)), c0.subtract(p0.scale(coreHW)), coreR, coreG, coreB, 0.96F * a);
         emitDualQuad(buf, pose, c0.add(coreDepthOff), c1.add(coreDepthOff), c1.subtract(coreDepthOff), c0.subtract(coreDepthOff), coreR, coreG, coreB, 0.82F * a);
      }
   }

   private static void emitDualQuad(
      VertexConsumer buf, Matrix4f pose, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a
   ) {
      buf.vertex(pose, (float)p0.x, (float)p0.y, (float)p0.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p1.x, (float)p1.y, (float)p1.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p2.x, (float)p2.y, (float)p2.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p3.x, (float)p3.y, (float)p3.z).color(r, g, b, a).endVertex();

      buf.vertex(pose, (float)p3.x, (float)p3.y, (float)p3.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p2.x, (float)p2.y, (float)p2.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p1.x, (float)p1.y, (float)p1.z).color(r, g, b, a).endVertex();
      buf.vertex(pose, (float)p0.x, (float)p0.y, (float)p0.z).color(r, g, b, a).endVertex();
   }

   private static Vec3 safeVecNorm(Vec3 v, Vec3 fallback) {
      return v != null && v.lengthSqr() > 1.0E-8 ? v.normalize() : fallback;
   }

   private static float smoothStep(float v) {
      float t = Mth.clamp(v, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static void drawGoldenRing(
      Matrix4f pose,
      VertexConsumer buf,
      Vec3 center,
      Vec3 axisNormal,
      float radius,
      float halfWidth,
      float spinPhase,
      float r,
      float g,
      float b,
      float a
   ) {
      Vec3 norm = axisNormal.lengthSqr() > 1.0E-6 ? axisNormal.normalize() : new Vec3(0.0, 1.0, 0.0);
      Vec3 seed = Math.abs(norm.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
      Vec3 u = norm.cross(seed).normalize();
      Vec3 v = norm.cross(u).normalize();

      int segs = 36;
      for (int i = 0; i < segs; i++) {
         float t0 = spinPhase + (float)(Math.PI * 2.0 * i / segs);
         float t1 = spinPhase + (float)(Math.PI * 2.0 * (i + 1) / segs);
         Vec3 p0 = u.scale(Mth.cos(t0)).add(v.scale(Mth.sin(t0)));
         Vec3 p1 = u.scale(Mth.cos(t1)).add(v.scale(Mth.sin(t1)));

         Vec3 outer0 = center.add(p0.scale(radius + halfWidth));
         Vec3 outer1 = center.add(p1.scale(radius + halfWidth));
         Vec3 inner1 = center.add(p1.scale(Math.max(0.02F, radius - halfWidth)));
         Vec3 inner0 = center.add(p0.scale(Math.max(0.02F, radius - halfWidth)));

         buf.vertex(pose, (float)outer0.x, (float)outer0.y, (float)outer0.z).color(r, g, b, a).endVertex();
         buf.vertex(pose, (float)outer1.x, (float)outer1.y, (float)outer1.z).color(r, g, b, a).endVertex();
         buf.vertex(pose, (float)inner1.x, (float)inner1.y, (float)inner1.z).color(r, g, b, a).endVertex();
         buf.vertex(pose, (float)inner0.x, (float)inner0.y, (float)inner0.z).color(r, g, b, a).endVertex();

         buf.vertex(pose, (float)inner0.x, (float)inner0.y, (float)inner0.z).color(r, g, b, a).endVertex();
         buf.vertex(pose, (float)inner1.x, (float)inner1.y, (float)inner1.z).color(r, g, b, a).endVertex();
         buf.vertex(pose, (float)outer1.x, (float)outer1.y, (float)outer1.z).color(r, g, b, a).endVertex();
         buf.vertex(pose, (float)outer0.x, (float)outer0.y, (float)outer0.z).color(r, g, b, a).endVertex();
      }
   }

   private static Vec3 livePosOrAnchor(Minecraft mc, int entityId, Vec3 fallback, float partialTick) {
      if (mc.level != null && entityId >= 0) {
         Entity e = mc.level.getEntity(entityId);
         if (e != null && e.isAlive()) {
            return e.getPosition(partialTick);
         }
      }
      return fallback;
   }
}
