package com.jojo.mod.client.effect;

import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.client.event.TuskTimeStopResistanceClientHandler;
import com.jojo.mod.client.stand.ClientTimeStopState;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.entity.TuskRotationHoleEntity;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.jojo.mod.network.S2CTuskAct4VHitSequencePacket;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import net.arna.jcraft.api.component.entity.CommonTimeStopComponent;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class TuskTimeStopHitClientSupport {
   private static final Map<Integer, TuskTimeStopHitClientSupport.TrackedSequence> TRACKED = new ConcurrentHashMap<>();
   private static int liveClientTicks = 0;

   private TuskTimeStopHitClientSupport() {
   }

   public static void onSequencePacket(S2CTuskAct4VHitSequencePacket var0) {
      if (var0 != null) {
         if (var0.durationTicks() > 0 && var0.victimId() >= 0) {
            TRACKED.put(
               var0.ownerId(),
               new TuskTimeStopHitClientSupport.TrackedSequence(var0.ownerId(), var0.victimId(), var0.standId(), var0.holeId(), var0.durationTicks())
            );
         } else {
            TRACKED.remove(var0.ownerId());
         }
      }
   }

   public static void onClientTickEnd() {
      Minecraft var0 = Minecraft.getInstance();
      if (var0.level == null) {
         TRACKED.clear();
      } else if (!var0.isPaused()) {
         liveClientTicks++;
         Iterator var1 = TRACKED.values().iterator();

         while (var1.hasNext()) {
            TuskTimeStopHitClientSupport.TrackedSequence var2 = (TuskTimeStopHitClientSupport.TrackedSequence)var1.next();
            var2.elapsedTicks++;
            int var3 = var2.ownerId;
            if (var3 >= 0) {
               Entity var4 = var0.level.getEntity(var3);
               if (var4 != null) {
                  Optional var10000 = JComponentPlatformUtils.getTimeStopData(var4);
                  if (var10000.isPresent()) {
                     ((CommonTimeStopComponent)var10000.get()).setTicks(0);
                  }
               }
            }

            var3 = var2.victimId;
            if (var3 >= 0) {
               Entity var8 = var0.level.getEntity(var3);
               if (var8 != null) {
                  Optional var11 = JComponentPlatformUtils.getTimeStopData(var8);
                  if (var11.isPresent()) {
                     ((CommonTimeStopComponent)var11.get()).setTicks(0);
                  }
               }
            }

            var3 = var2.standId;
            if (var3 >= 0) {
               Entity var9 = var0.level.getEntity(var3);
               if (var9 != null) {
                  Optional var12 = JComponentPlatformUtils.getTimeStopData(var9);
                  if (var12.isPresent()) {
                     ((CommonTimeStopComponent)var12.get()).setTicks(0);
                  }
               }
            }

            var3 = var2.holeId;
            if (var3 >= 0) {
               Entity var10 = var0.level.getEntity(var3);
               if (var10 != null) {
                  Optional var13 = JComponentPlatformUtils.getTimeStopData(var10);
                  if (var13.isPresent()) {
                     ((CommonTimeStopComponent)var13.get()).setTicks(0);
                  }
               }
            }

            if (var2.elapsedTicks >= var2.durationTicks + 2) {
               var1.remove();
            }
         }
      }
   }

   public static void clearAll() {
      TRACKED.clear();
   }

   public static float getTrackedAgeOrNegative(int var0, float var1) {
      TuskTimeStopHitClientSupport.TrackedSequence var2 = TRACKED.get(var0);
      if (var2 == null) {
         return -1.0F;
      } else {
         float var3 = (float)var2.elapsedTicks + Mth.clamp(var1, 0.0F, 1.0F);
         float skyStart = (float)TuskCombatHandler.ACT4_V_HIT_SKY_CAMERA_TICK;
         return !(var3 < skyStart) && !(var3 > skyStart + 4.0F) ? skyStart : var3;
      }
   }

   private static TuskTimeStopHitClientSupport.TrackedSequence findTrackedByStandId(int var0) {
      if (var0 < 0) {
         return null;
      } else {
         for (TuskTimeStopHitClientSupport.TrackedSequence var2 : TRACKED.values()) {
            if (var2.elapsedTicks < var2.durationTicks && var2.standId == var0) {
               return var2;
            }
         }

         return null;
      }
   }

   public static float getBarrageVfxTime(AbstractStandEntity var0, float var1) {
      float var2 = Mth.clamp(var1, 0.0F, 1.0F);
      if (var0 == null) {
         return (float)liveClientTicks + var2;
      } else {
         return !ClientTimeStopState.isLocalFrozen() && findTrackedByStandId(var0.getId()) == null
            ? (float)var0.tickCount + var2
            : (float)liveClientTicks + var2;
      }
   }

   public static float getBarrageVfxActionAge(AbstractStandEntity var0, float var1) {
      float var2 = Mth.clamp(var1, 0.0F, 1.0F);
      if (var0 == null) {
         return var2;
      } else {
         TuskTimeStopHitClientSupport.TrackedSequence var3 = findTrackedByStandId(var0.getId());
         if (var3 != null) {
            float var4 = (float)Math.max(0, var3.elapsedTicks - TuskCombatHandler.ACT4_V_HIT_BARRAGE_START_TICK);
            return Math.max((float)Math.max(0, var0.getActionTick()), var4) + var2;
         } else {
            return Math.max(0.0F, (float)var0.getActionTick() + var2);
         }
      }
   }

   private static float camSmooth(float var0) {
      float var1 = Mth.clamp(var0, 0.0F, 1.0F);
      return var1 * var1 * (3.0F - 2.0F * var1);
   }

   private static Vec3 lerpVec3(Vec3 var0, Vec3 var1, double var2) {
      return new Vec3(
         var0.x + (var1.x - var0.x) * var2,
         var0.y + (var1.y - var0.y) * var2,
         var0.z + (var1.z - var0.z) * var2
      );
   }

   public static boolean shouldExemptClientEntity(Entity var0) {
      if (var0 == null) {
         return false;
      } else {
         int var1 = var0.getId();

         for (TuskTimeStopHitClientSupport.TrackedSequence var3 : TRACKED.values()) {
            if (var3.elapsedTicks < var3.durationTicks && (var1 == var3.ownerId || var1 == var3.victimId || var1 == var3.standId || var1 == var3.holeId)) {
               return true;
            }
         }

         Minecraft var7 = Minecraft.getInstance();
         if (var7.player == null) {
            return false;
         } else {
            int var8 = var7.player.getId();
            boolean var4 = TuskTimeStopResistanceClientHandler.canLocalPlayerMoveInStoppedTime() || TRACKED.containsKey(var8);
            if (var0 instanceof TuskNailProjectile var5) {
               Entity var6 = var5.getOwner();
               if (var7.player.equals(var6) && (var4 || var5.getMode() == 3 || var5.getMode() == 5)) {
                  return true;
               }
            }

            if (var0 instanceof TuskRotationHoleEntity var9) {
               if (var9.isAct4VRushMarker()) {
                  return true;
               }

               if (var4 && var7.player.equals(var9.getOwnerLivingEntity())) {
                  return true;
               }
            }

            return false;
         }
      }
   }

   public static boolean canPressAct4NailBarrageInTimeStop(Minecraft var0, boolean var1) {
      if (var0 == null || var0.screen != null || var0.player == null || var0.level == null || var1) {
         return false;
      } else if (!ClientTimeStopState.isLocalFrozen()) {
         return false;
      } else if (!VampireClientData.isLocallyStunned()
         && !VampireBloodsuckingClientEffects.isLocalInputLocked()
         && !VampireWeakUltimateClientEffects.isLocalInputLocked()
         && !TuskAct4VHitClientState.isLocalSequenceActorLocked()
         && !RoadRollerClientMovement.isLocalSequenceActive()) {
         if (!VampireClientData.isCombatMode() || TuskClientData.getCurrentAct() != 4) {
            return false;
         } else if (!TuskHerbalTeaClientState.isLocalActive()
            && !TuskClientData.isHerbalTeaSkillLocked()
            && !TuskAct4VTimeStopClientData.isLocalOwner()
            && !TuskClientData.isAct4VSkillLocked()) {
            return StandClientState.getLocalStand() instanceof TuskStandEntity var3 ? !TuskAct1SummonVfx.isPresentationActive(var3) : false;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void renderAnimeOverlayHud(GuiGraphics var0, int var1, int var2, float var3) {
      renderAnimeOverlayHud(var0, var1, var2, var3, null, false);
   }

   public static void renderAnimeOverlayHud(GuiGraphics var0, int var1, int var2, float var3, String victimName) {
      renderAnimeOverlayHud(var0, var1, var2, var3, victimName, false);
   }

   public static void renderAnimeOverlayHud(GuiGraphics var0, int var1, int var2, float var3, String victimName, boolean allowTimeStopShatter) {
      renderEnemyIntroContrastOverlay(var0, var1, var2, var3, allowTimeStopShatter);
      renderTimeStopShatterOverlay(var0, var1, var2, var3, allowTimeStopShatter);
      renderPlayerCloseupAnimeOverlay(var0, var1, var2, var3);
      float seqAge = var3 - (float)TuskCombatHandler.ACT4_V_HIT_EMERGENCE_START_TICK;
      if (seqAge < 0.0F) {
         return;
      }

      if (!(seqAge < 18.0F) && !(seqAge > 53.0F)) {
         PoseStack var4 = var0.pose();
         var4.pushPose();
         float chumiminJitterX = (float)Math.sin((double)seqAge * 2.6) * 1.4F;
         float chumiminJitterY = (float)Math.cos((double)seqAge * 3.1) * 1.1F;
         var4.translate((float)var1 * 0.58F + chumiminJitterX, (float)var2 * 0.24F + chumiminJitterY, 0.0F);
         var4.scale(2.85F, 2.85F, 1.0F);
         Font var5 = Minecraft.getInstance().font;
         var0.drawString(var5, "チュミミ〜ン", 1, 1, -10496, false);
         var0.drawString(var5, "チュミミ〜ン", 0, 0, -60269, true);
         var4.popPose();
      }

      if (!(seqAge < 67.0F) && !(seqAge > 89.8F)) {
         renderEnemyNaniOverlay(var0, var1, var2, seqAge, victimName);
      }

      if (!(seqAge < 90.0F) && !(seqAge > 268.5F)) {
         var0.fill(0, 0, 18, var2, 1442780307);
         var0.fill(var1 - 18, 0, var1, var2, 1442830080);
      }

      if (!(seqAge < 449.0F) && !(seqAge > 453.0F)) {
         var0.fill(0, 0, var1, var2, 1157627903);
      }

      renderJohnnySubtitles(var0, var1, var2, seqAge);
   }

   private static void renderEnemyNaniOverlay(GuiGraphics graphics, int width, int height, float age, String victimName) {
      float localTick = age - 67.0F;
      float enter = jojoSmooth01(localTick / 3.0F);
      float exit = 1.0F - jojoSmooth01((age - 87.5F) / 2.3F);
      float alphaFactor = Math.max(0.0F, Math.min(1.0F, enter * exit));
      if (alphaFactor <= 0.02F) {
         return;
      }

      // Brief cut-in manga impact flash when snapping to the enemy's face
      if (localTick < 4.0F) {
         int flashAlpha = Math.min(120, Math.round((1.0F - localTick / 4.0F) * 95.0F));
         if (flashAlpha > 2) {
            graphics.fill(0, 0, width, height, flashAlpha << 24 | 0xFFF3E0);
         }
      }

      // Dramatic crimson/magenta manga framing bars on left/right edges (center stays completely clear for the face)
      int sideBarWidth = Math.max(12, Math.round((float)width * 0.045F));
      int barAlpha = Math.min(180, Math.round(alphaFactor * 135.0F));
      graphics.fill(0, 0, sideBarWidth, height, barAlpha << 24 | 0x880E4F);
      graphics.fill(width - sideBarWidth, 0, width, height, barAlpha << 24 | 0xB71C1C);

      // Vibrating JoJo menacing & shock Kanjis framing the enemy mob's face
      drawMenacingKanji(graphics, "ゴ", (float)width * 0.16F, (float)height * 0.27F, 3.85F * (0.85F + 0.15F * enter), age, 0.0F, 0xFFE040FB, 0xFF1A0029);
      drawMenacingKanji(graphics, "ゴ", (float)width * 0.22F, (float)height * 0.43F, 3.55F * (0.85F + 0.15F * enter), age, 1.4F, 0xFFFF4081, 0xFF1A0029);
      drawMenacingKanji(graphics, "ゴ", (float)width * 0.17F, (float)height * 0.58F, 4.05F * (0.85F + 0.15F * enter), age, 2.8F, 0xFFE040FB, 0xFF1A0029);

      drawMenacingKanji(graphics, "何!?", (float)width * 0.80F, (float)height * 0.26F, 3.75F * (0.85F + 0.15F * enter), age, 0.7F, 0xFFFFD54F, 0xFFB71C1C);
      drawMenacingKanji(graphics, "ド", (float)width * 0.84F, (float)height * 0.44F, 3.55F * (0.85F + 0.15F * enter), age, 2.1F, 0xFFFF5252, 0xFF1A0000);
      drawMenacingKanji(graphics, "ド", (float)width * 0.78F, (float)height * 0.59F, 3.70F * (0.85F + 0.15F * enter), age, 3.5F, 0xFFFFAB40, 0xFF1A0000);

      // Enemy shocked "NANII!!" speech overlay
      float textJitterX = (float)Math.sin((double)age * 4.3) * 1.8F;
      float textJitterY = (float)Math.cos((double)age * 5.1) * 1.3F;
      drawCenteredText(
         graphics,
         "「なにっ！？」",
         (float)width * 0.5F + textJitterX,
         (float)height * 0.74F + textJitterY,
         2.15F,
         0xFFFFEB3B,
         0xFFB71C1C
      );
      String cleanName = victimName != null && !victimName.isBlank() ? victimName.trim() : null;
      String naniLine = cleanName != null ? cleanName + ": « ¡¡NANII!! »" : "« ¡¡NANII!! »";
      drawCenteredText(
         graphics,
         naniLine,
         (float)width * 0.5F + textJitterX * 0.6F,
         (float)height * 0.83F + textJitterY * 0.6F,
         1.42F,
         0xFFFFFFFF,
         0xFF000000
      );
   }

   private static void renderEnemyIntroContrastOverlay(GuiGraphics graphics, int width, int height, float rawAge, boolean allowTimeStopShatter) {
      if (!allowTimeStopShatter || width <= 0 || height <= 0) {
         return;
      }

      float snapTick = (float)TuskCombatHandler.ACT4_V_HIT_ENEMY_SNAP_TICK;
      float shatterStart = (float)TuskCombatHandler.ACT4_V_HIT_ENEMY_SHATTER_TICK;
      if (rawAge < 0.0F || rawAge > shatterStart + 1.0F) {
         return;
      }

      float enter = jojoSmooth01(rawAge / 4.0F);
      float exit = rawAge < shatterStart - 2.0F ? 1.0F : 1.0F - jojoSmooth01((rawAge - (shatterStart - 2.0F)) / 3.0F);
      float alpha = Math.max(0.0F, Math.min(1.0F, enter * exit));
      if (alpha <= 0.015F) {
         return;
      }

      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableCull();
      RenderSystem.setShader(GameRenderer::getPositionColorShader);
      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

      try {
         Matrix4f pose = graphics.pose().last().pose();
         BufferBuilder builder = Tesselator.getInstance().getBuilder();
         builder.begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

         float w = (float)width;
         float h = (float)height;

         // Harsh comic shadow on left side + silver moonlight & subtle golden edge rim on right (zero text, center clear)
         emitHorizontalGradientQuad(builder, pose, 0.0F, w * 0.34F, 0.0F, h, 0.012F, 0.015F, 0.045F, 0.58F * alpha, 0.0F);
         emitHorizontalGradientQuad(builder, pose, w * 0.72F, w, 0.0F, h, 0.55F, 0.84F, 1.0F, 0.0F, 0.18F * alpha);
         emitHorizontalGradientQuad(builder, pose, w * 0.88F, w, 0.0F, h, 1.0F, 0.88F, 0.42F, 0.0F, (rawAge >= snapTick ? 0.14F : 0.05F) * alpha);
         emitVerticalGradientQuad(builder, pose, 0.0F, w, 0.0F, h * 0.25F, 0.015F, 0.02F, 0.055F, 0.30F * alpha, 0.0F);
         emitVerticalGradientQuad(builder, pose, 0.0F, w, h * 0.75F, h, 0.015F, 0.02F, 0.055F, 0.0F, 0.30F * alpha);

         // Brief golden-white shockwave flash right on the arm snap down!
         if (rawAge >= snapTick - 0.2F && rawAge <= snapTick + 3.5F) {
            float ft = Mth.clamp((rawAge - snapTick) / 3.5F, 0.0F, 1.0F);
            float fAlpha = (1.0F - jojoSmooth01(ft)) * 0.42F;
            if (fAlpha > 0.01F) {
               emitSolidBackdrop(builder, pose, width, height, 1.0F, 0.94F, 0.72F, fAlpha);
            }
         }

         BufferUploader.drawWithShader(builder.end());
      } finally {
         RenderSystem.defaultBlendFunc();
         RenderSystem.enableCull();
         RenderSystem.disableBlend();
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   private static void renderPlayerCloseupAnimeOverlay(GuiGraphics graphics, int width, int height, float rawAge) {
      if (width <= 0 || height <= 0) {
         return;
      }

      float arriveTick = (float)TuskCombatHandler.ACT4_V_HIT_PLAYER_CLOSEUP_ARRIVE_TICK;
      float fireTick = (float)TuskCombatHandler.ACT4_V_HIT_INTRO_FIRE_TICK;
      float start = arriveTick - 5.0F;
      float end = fireTick + 1.5F;
      if (rawAge < start || rawAge > end) {
         return;
      }

      float enter = jojoSmooth01((rawAge - start) / 7.0F);
      float exit = 1.0F - jojoSmooth01((rawAge - (end - 4.0F)) / 4.0F);
      float alpha = Math.max(0.0F, Math.min(1.0F, enter * exit));
      if (alpha <= 0.015F) {
         return;
      }

      // Pass 1: Bold comic-style half-screen contrast shadows, moonlight-cyan rim wash & outer wind speed lines (zero text, center clear)
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableCull();
      RenderSystem.setShader(GameRenderer::getPositionColorShader);
      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

      try {
         Matrix4f pose = graphics.pose().last().pose();
         BufferBuilder builder = Tesselator.getInstance().getBuilder();
         builder.begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

         float w = (float)width;
         float h = (float)height;

         // Left/Shadow side comic chiaroscuro gradient
         emitHorizontalGradientQuad(builder, pose, 0.0F, w * 0.34F, 0.0F, h, 0.015F, 0.02F, 0.06F, 0.56F * alpha, 0.0F);
         emitHorizontalGradientQuad(builder, pose, 0.0F, w * 0.11F, 0.0F, h, 0.01F, 0.012F, 0.035F, 0.28F * alpha, 0.0F);

         // Right/Moonlight side cool neon-cyan rim wash
         emitHorizontalGradientQuad(builder, pose, w * 0.72F, w, 0.0F, h, 0.28F, 0.82F, 1.0F, 0.0F, 0.18F * alpha);
         emitHorizontalGradientQuad(builder, pose, w * 0.88F, w, 0.0F, h, 0.62F, 0.94F, 1.0F, 0.0F, 0.14F * alpha);

         // Subtle top & bottom moody night vignette bordering letterbox bars
         emitVerticalGradientQuad(builder, pose, 0.0F, w, 0.0F, h * 0.26F, 0.02F, 0.03F, 0.08F, 0.28F * alpha, 0.0F);
         emitVerticalGradientQuad(builder, pose, 0.0F, w, h * 0.74F, h, 0.02F, 0.03F, 0.08F, 0.0F, 0.28F * alpha);

         // Subtle wind/speed lines drifting horizontally across outer bands
         for (int i = 0; i < 12; i++) {
            float lanePhase = ((rawAge * (0.095F + 0.015F * (float)(i % 3)) + (float)i * 0.19F) % 1.0F);
            boolean leftBand = (i % 2) == 0;
            float baseX = leftBand
               ? Mth.lerp(lanePhase, -0.05F, 0.30F) * w
               : Mth.lerp(lanePhase, 0.70F, 1.05F) * w;
            float lineLen = w * (0.06F + 0.04F * (float)(i % 3));
            float ly = h * (0.18F + 0.64F * ((float)((i * 5) % 11) / 10.0F));
            float env = (float)Math.sin((double)lanePhase * Math.PI) * alpha;
            float lineAlpha = env * (leftBand ? 0.24F : 0.34F);
            if (lineAlpha > 0.01F) {
               float r = leftBand ? 0.56F : 0.72F;
               float g = leftBand ? 0.78F : 0.95F;
               emitScreenQuadSegment(builder, pose, baseX, ly, baseX + lineLen, ly, 0.9F, r, g, 1.0F, lineAlpha);
            }
         }

         BufferUploader.drawWithShader(builder.end());
      } finally {
         RenderSystem.defaultBlendFunc();
         RenderSystem.enableCull();
         RenderSystem.disableBlend();
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      }

      // Pass 2: Bold vibrating JoJo menacing Kanjis framing Johnny (left & right only, center clear, zero speech text)
      float popScale = 0.82F + 0.18F * enter;
      drawMenacingKanjiWithBase(
         graphics, "ゴ", (float)width * 0.13F, (float)height * 0.27F, 3.95F * popScale, rawAge, arriveTick, 0.0F,
         scaleArgbAlpha(0xFFE040FB, alpha), scaleArgbAlpha(0xFF0A001A, alpha), 0.18F
      );
      drawMenacingKanjiWithBase(
         graphics, "ゴ", (float)width * 0.19F, (float)height * 0.46F, 3.60F * popScale, rawAge, arriveTick, 1.5F,
         scaleArgbAlpha(0xFFCE5BFF, alpha), scaleArgbAlpha(0xFF0A001A, alpha), 0.18F
      );
      drawMenacingKanjiWithBase(
         graphics, "ゴ", (float)width * 0.14F, (float)height * 0.64F, 4.15F * popScale, rawAge, arriveTick, 3.0F,
         scaleArgbAlpha(0xFFB347FF, alpha), scaleArgbAlpha(0xFF0A001A, alpha), 0.18F
      );

      drawMenacingKanjiWithBase(
         graphics, "ゴ", (float)width * 0.86F, (float)height * 0.26F, 3.85F * popScale, rawAge, arriveTick, 0.8F,
         scaleArgbAlpha(0xFF66F2FF, alpha), scaleArgbAlpha(0xFF050B1C, alpha), 0.18F
      );
      drawMenacingKanjiWithBase(
         graphics, "ド", (float)width * 0.80F, (float)height * 0.45F, 3.65F * popScale, rawAge, arriveTick, 2.2F,
         scaleArgbAlpha(0xFFE040FB, alpha), scaleArgbAlpha(0xFF0A001A, alpha), 0.18F
      );
      drawMenacingKanjiWithBase(
         graphics, "ゴ", (float)width * 0.85F, (float)height * 0.63F, 4.00F * popScale, rawAge, arriveTick, 3.7F,
         scaleArgbAlpha(0xFFA8F7FF, alpha), scaleArgbAlpha(0xFF050B1C, alpha), 0.18F
      );
   }

   private static void emitHorizontalGradientQuad(
      BufferBuilder builder, Matrix4f pose, float x0, float x1, float y0, float y1, float r, float g, float b, float leftAlpha, float rightAlpha
   ) {
      builder.vertex(pose, x0, y0, 0.0F).color(r, g, b, leftAlpha).endVertex();
      builder.vertex(pose, x0, y1, 0.0F).color(r, g, b, leftAlpha).endVertex();
      builder.vertex(pose, x1, y1, 0.0F).color(r, g, b, rightAlpha).endVertex();
      builder.vertex(pose, x1, y0, 0.0F).color(r, g, b, rightAlpha).endVertex();
   }

   private static void emitVerticalGradientQuad(
      BufferBuilder builder, Matrix4f pose, float x0, float x1, float y0, float y1, float r, float g, float b, float topAlpha, float bottomAlpha
   ) {
      builder.vertex(pose, x0, y0, 0.0F).color(r, g, b, topAlpha).endVertex();
      builder.vertex(pose, x0, y1, 0.0F).color(r, g, b, bottomAlpha).endVertex();
      builder.vertex(pose, x1, y1, 0.0F).color(r, g, b, bottomAlpha).endVertex();
      builder.vertex(pose, x1, y0, 0.0F).color(r, g, b, topAlpha).endVertex();
   }

   private static int scaleArgbAlpha(int argb, float alphaScale) {
      int baseAlpha = argb >>> 24 & 0xFF;
      int scaledAlpha = Math.max(4, Math.min(255, Math.round((float)baseAlpha * Mth.clamp(alphaScale, 0.0F, 1.0F))));
      return scaledAlpha << 24 | argb & 0xFFFFFF;
   }

   private static void drawMenacingKanji(
      GuiGraphics graphics, String glyph, float x, float y, float scale, float age, float phase, int mainColor, int outlineColor
   ) {
      drawMenacingKanjiWithBase(graphics, glyph, x, y, scale, age, 67.0F, phase, mainColor, outlineColor, 0.25F);
   }

   private static void drawMenacingKanjiWithBase(
      GuiGraphics graphics, String glyph, float x, float y, float scale, float age, float baseAge, float phase, int mainColor, int outlineColor, float riseRate
   ) {
      Font font = Minecraft.getInstance().font;
      if (font != null) {
         float jx = (float)Math.sin((double)(age * 3.7F + phase)) * 2.2F;
         float jy = (float)Math.cos((double)(age * 4.2F + phase * 1.3F)) * 1.9F - (age - baseAge) * riseRate;
         int halfW = -(font.width(glyph) / 2);
         PoseStack pose = graphics.pose();
         pose.pushPose();
         pose.translate(x + jx, y + jy, 548.0F);
         pose.scale(scale, scale, 1.0F);
         graphics.drawString(font, glyph, halfW + 1, -3, outlineColor, false);
         graphics.drawString(font, glyph, halfW - 1, -3, outlineColor, false);
         graphics.drawString(font, glyph, halfW, -2, outlineColor, false);
         graphics.drawString(font, glyph, halfW, -5, outlineColor, false);
         graphics.drawString(font, glyph, halfW, -4, mainColor, true);
         pose.popPose();
      }
   }

   public static int adjustSpinForAct4Sequence(int var0, Player var1) {
      return TuskAct4VHitClientState.shouldPlayLastAnimation(var1) ? 950 : var0;
   }

   private static void renderJohnnySubtitles(GuiGraphics var0, int var1, int var2, float var3) {
      if (!(var3 < 273.0F) && !(var3 > 401.0F)) {
         drawCenteredText(var0, "「本当に回り道だった… 本当に、なんて遠い回り道…」", (float)var1 * 0.5F, (float)var2 * 0.76F, 1.25F, -4104, -16777216);
         drawCenteredText(var0, "« Realmente fue un largo rodeo... »", (float)var1 * 0.5F, (float)var2 * 0.83F, 1.1F, -1, -16777216);
      }

      if (!(var3 < 405.0F) && !(var3 > 545.0F)) {
         drawCenteredText(var0, "「ありがとう… それしか言う言葉が見つからない…」", (float)var1 * 0.5F, (float)var2 * 0.76F, 1.3F, -10496, -16777216);
         drawCenteredText(var0, "« No encuentro otras palabras que decir... »", (float)var1 * 0.5F, (float)var2 * 0.83F, 1.12F, -1, -16777216);
      }

      if (!(var3 < 549.0F) && !(var3 > 615.0F)) {
         drawCenteredText(var0, "ありがとう…ジャイロ", (float)var1 * 0.5F, (float)var2 * 0.74F, 2.2F, -10496, -60269);
         drawCenteredText(var0, "« Arigato, Gyro... »", (float)var1 * 0.5F, (float)var2 * 0.83F, 1.5F, -1, -16777216);
      }
   }

   private static void drawCenteredText(GuiGraphics var0, String var1, float var2, float var3, float var4, int var5, int var6) {
      if (var0 != null && var1 != null) {
         Font var7 = Minecraft.getInstance().font;
         if (var7 != null) {
            int var8 = -(var7.width(var1) / 2);
            PoseStack var9 = var0.pose();
            var9.pushPose();
            var9.translate(var2, var3, 550.0F);
            var9.scale(var4, var4, 1.0F);
            var0.drawString(var7, var1, var8 + 1, -3, var6, false);
            var0.drawString(var7, var1, var8 - 1, -3, var6, false);
            var0.drawString(var7, var1, var8, -4, var5, true);
            var9.popPose();
         }
      }
   }

   private static float jojoSmooth01(float var0) {
      float var1 = Math.max(0.0F, Math.min(1.0F, var0));
      return var1 * var1 * (3.0F - 2.0F * var1);
   }

   private static double jojoLerp(double var0, double var2, double var4) {
      return var2 + (var4 - var2) * var0;
   }

   private static Vec3 jojoLerpVec(Vec3 var0, Vec3 var1, double var2) {
      return new Vec3(jojoLerp(var2, var0.x, var1.x), jojoLerp(var2, var0.y, var1.y), jojoLerp(var2, var0.z, var1.z));
   }

   public static Vec3 computeEmergenceCamPos(Vec3 var0, Vec3 var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5) {
      return computeEmergenceCamPos(var0, var1, var2, var3, var4, var5, 1.62, 0.6);
   }

   public static Vec3 computeEmergenceCamPos(
      Vec3 standPos, Vec3 victimPos, Vec3 holePos, Vec3 forward, Vec3 right, float age, double victimEyeHeight, double victimWidth
   ) {
      double dx = victimPos.x - holePos.x;
      double dz = victimPos.z - holePos.z;
      double dist = Math.hypot(dx, dz);
      // Shot 1 (0..46): Front POV looking at Tusk emerging & prying open the golden prison of light
      double frontStart = !(dist <= 0.35) ? 2.25 : 2.0;
      Vec3 shot1Start = new Vec3(holePos.x + forward.x * frontStart, holePos.y + 1.52, holePos.z + forward.z * frontStart);
      double frontEnd = !(dist <= 0.35) ? 1.95 : 1.75;
      Vec3 shot1End = new Vec3(holePos.x + forward.x * frontEnd, holePos.y + 1.62, holePos.z + forward.z * frontEnd);
      if (age < 46.0F) {
         return jojoLerpVec(shot1Start, shot1End, (double)jojoSmooth01(Math.max(0.0F, age - 18.0F) / 28.0F));
      }

      // Shot 2 (46..67): Clean wide side profile showing Tusk stepping inside the light prison and reaching its right hand toward the enemy
      if (age < 67.0F) {
         Vec3 stepStart = holePos.add(forward.scale(1.28)).subtract(right.scale(2.95)).add(0.0, 1.18, 0.0);
         Vec3 stepEnd = holePos.add(forward.scale(1.62)).subtract(right.scale(2.55)).add(0.0, 1.30, 0.0);
         return jojoLerpVec(stepStart, stepEnd, (double)jojoSmooth01((age - 46.0F) / 21.0F));
      }

      // Shot 3 (67..90): Unobstructed portrait close-up in front of Tusk, framing the enemy mob's full head & face ("¡¡NANII!!" + Kanjis)
      double faceDist = Math.max(1.50, victimWidth * 1.45 + 0.60);
      Vec3 faceCamStart = victimPos.subtract(forward.scale(faceDist * 0.81))
         .add(right.scale(faceDist * 0.59))
         .add(0.0, victimEyeHeight - 0.02, 0.0);
      Vec3 faceCamEnd = victimPos.subtract(forward.scale(faceDist * 0.73))
         .add(right.scale(faceDist * 0.53))
         .add(0.0, victimEyeHeight - 0.05, 0.0);
      if (age < 87.5F) {
         return jojoLerpVec(faceCamStart, faceCamEnd, (double)jojoSmooth01((age - 67.0F) / 20.5F));
      } else {
         Vec3 orbitStartFocus = new Vec3(
            jojoLerp(0.42, standPos.x, victimPos.x), standPos.y * 0.58 + victimPos.y * 0.42 + 1.05, jojoLerp(0.42, standPos.z, victimPos.z)
         );
         Vec3 orbitStartCam = orbitStartFocus.add(right.scale(-3.25)).add(0.0, 1.1, 0.0);
         return jojoLerpVec(faceCamEnd, orbitStartCam, (double)jojoSmooth01((age - 87.5F) / 2.5F));
      }
   }

   public static Vec3 computeEmergenceFocus(Vec3 var0, Vec3 var1, Vec3 var2, float var3) {
      return computeEmergenceFocus(var0, var1, var2, var3, 1.62);
   }

   public static Vec3 computeEmergenceFocus(Vec3 standPos, Vec3 victimPos, Vec3 holePos, float age, double victimEyeHeight) {
      Vec3 shot1FocusHigh = new Vec3(standPos.x, Math.max(holePos.y + 0.92, standPos.y + 1.54), standPos.z);
      Vec3 shot1FocusMid = new Vec3(jojoLerp(0.14, holePos.x, victimPos.x), holePos.y + 1.38, jojoLerp(0.14, holePos.z, victimPos.z));
      if (age < 22.0F) {
         return shot1FocusHigh;
      } else if (age < 46.0F) {
         return jojoLerpVec(shot1FocusHigh, shot1FocusMid, (double)jojoSmooth01((age - 22.0F) / 24.0F));
      } else if (age < 67.0F) {
         Vec3 stepFocusStart = holePos.add((victimPos.x - holePos.x) * 0.42, 1.10, (victimPos.z - holePos.z) * 0.42);
         Vec3 stepFocusEnd = new Vec3(
            jojoLerp(0.67, holePos.x, victimPos.x), victimPos.y + victimEyeHeight * 0.82, jojoLerp(0.67, holePos.z, victimPos.z)
         );
         return jojoLerpVec(stepFocusStart, stepFocusEnd, (double)jojoSmooth01((age - 46.0F) / 21.0F));
      } else {
         Vec3 victimFace = new Vec3(victimPos.x, victimPos.y + victimEyeHeight - 0.08, victimPos.z);
         if (age < 87.5F) {
            return victimFace;
         } else {
            Vec3 orbitFocus = new Vec3(
               jojoLerp(0.42, standPos.x, victimPos.x), standPos.y * 0.58 + victimPos.y * 0.42 + 1.05, jojoLerp(0.42, standPos.z, victimPos.z)
            );
            return jojoLerpVec(victimFace, orbitFocus, (double)jojoSmooth01((age - 87.5F) / 2.5F));
         }
      }
   }

   public static float computeEmergenceRoll(float var0) {
      if (var0 < 46.0F) {
         return 0.0F;
      } else if (var0 < 67.0F) {
         return 1.8F * jojoSmooth01((var0 - 46.0F) / 6.0F);
      } else if (var0 < 90.0F) {
         float fadeOut = 1.0F - jojoSmooth01((var0 - 87.0F) / 3.0F);
         return -3.5F * fadeOut;
      } else {
         return var0 <= 268.0F ? (float)Math.sin((double)(var0 - 90.0F) * 1.65) * 4.0F : 0.0F;
      }
   }

   public static double computeEmergenceFov(float var0) {
      if (var0 < 46.0F) {
         float var3 = jojoSmooth01(var0 / 46.0F);
         return jojoLerp((double)var3, 56.0, 49.0);
      } else if (var0 < 67.0F) {
         float var2 = jojoSmooth01((var0 - 46.0F) / 21.0F);
         return jojoLerp((double)var2, 56.0, 50.0);
      } else if (var0 < 87.0F) {
         float var4 = jojoSmooth01((var0 - 67.0F) / 20.0F);
         return jojoLerp((double)var4, 46.0, 39.0);
      } else if (var0 < 90.0F) {
         float var1 = jojoSmooth01((var0 - 87.0F) / 3.0F);
         return jojoLerp((double)var1, 39.0, 80.0);
      } else {
         return 80.0;
      }
   }

   private record OverlayCrackSegment(
      float x0,
      float y0,
      float x1,
      float y1,
      float halfWidth,
      float startNorm,
      boolean primary
   ) {
   }

   private record OverlayShatterPane(
      float x0,
      float y0,
      float x1,
      float y1,
      float x2,
      float y2,
      float x3,
      float y3,
      float dirX,
      float dirY,
      float startNorm,
      boolean darkPane,
      float shade
   ) {
   }

   private static List<TuskTimeStopHitClientSupport.OverlayCrackSegment> cachedOverlayCracks;
   private static List<TuskTimeStopHitClientSupport.OverlayShatterPane> cachedOverlayPanes;

   private static List<TuskTimeStopHitClientSupport.OverlayCrackSegment> getOrBuildOverlayCracks() {
      if (cachedOverlayCracks != null && cachedOverlayPanes != null) {
         return cachedOverlayCracks;
      }

      List<TuskTimeStopHitClientSupport.OverlayCrackSegment> list = new ArrayList<>(380);
      List<TuskTimeStopHitClientSupport.OverlayShatterPane> panes = new ArrayList<>(48);
      Random random = new Random(0x4A010A4L);

      // 0. Tight pre-crack ring around center (00:00)
      for (int i = 0; i < 14; i++) {
         double ang = (double)i * (Math.PI * 2.0 / 14.0) + (random.nextDouble() - 0.5) * 0.22;
         float r0 = 0.035F + random.nextFloat() * 0.030F;
         float r1 = r0 + 0.105F + random.nextFloat() * 0.075F;
         float x0 = (float)Math.cos(ang) * r0;
         float y0 = (float)Math.sin(ang) * r0;
         float x1 = (float)Math.cos(ang + (random.nextDouble() - 0.5) * 0.14) * r1;
         float y1 = (float)Math.sin(ang + (random.nextDouble() - 0.5) * 0.14) * r1;
         list.add(new TuskTimeStopHitClientSupport.OverlayCrackSegment(x0, y0, x1, y1, 0.75F, 0.0F, false));
      }

      // Wave 1: ALL 14 radial crooked trunks covering full 360 degrees (steps = 6, reaching past screen corners)
      final int trunkCount = 14;
      final int trunkSteps = 6;
      float[][] nodeX = new float[trunkCount][trunkSteps + 1];
      float[][] nodeY = new float[trunkCount][trunkSteps + 1];
      float[][] nodeT = new float[trunkCount][trunkSteps + 1];
      double[][] nodeAng = new double[trunkCount][trunkSteps + 1];

      for (int t = 0; t < trunkCount; t++) {
         double ang = Math.toRadians((double)t * (360.0 / (double)trunkCount) + (random.nextDouble() - 0.5) * 14.0);
         float cx = (float)Math.cos(ang) * 0.035F;
         float cy = (float)Math.sin(ang) * 0.035F;
         float zigSign = t % 2 == 0 ? 1.0F : -1.0F;
         nodeX[t][0] = cx;
         nodeY[t][0] = cy;
         nodeT[t][0] = 0.015F;
         nodeAng[t][0] = ang;

         for (int step = 0; step < trunkSteps; step++) {
            float len = (0.24F + random.nextFloat() * 0.11F) * (step == 0 ? 0.68F : (step >= 4 ? 1.15F : 1.0F));
            double bend = Math.toRadians((10.0 + random.nextDouble() * 14.0) * zigSign);
            double segAng = ang + bend;
            float nx = cx + (float)Math.cos(segAng) * len;
            float ny = cy + (float)Math.sin(segAng) * len;
            float hw = 1.55F - (float)step * 0.16F;
            float startNorm = 0.015F + (float)step * 0.032F;
            list.add(new TuskTimeStopHitClientSupport.OverlayCrackSegment(cx, cy, nx, ny, hw, startNorm, true));

            nodeX[t][step + 1] = nx;
            nodeY[t][step + 1] = ny;
            nodeT[t][step + 1] = startNorm;
            nodeAng[t][step + 1] = segAng;

            ang = segAng;
            cx = nx;
            cy = ny;
            zigSign = -zigSign;
         }
      }

      // Wave 2: Four concentric shattered-glass spiderweb rings (steps 1, 2, 3, 5) with jagged midpoint kinks + glass panes
      int[] ringSteps = new int[]{1, 2, 3, 5};
      float[] ringHW = new float[]{0.85F, 0.75F, 0.65F, 0.55F};
      for (int r = 0; r < ringSteps.length; r++) {
         int s = ringSteps[r];
         for (int t = 0; t < trunkCount; t++) {
            int next = (t + 1) % trunkCount;
            float x0 = nodeX[t][s];
            float y0 = nodeY[t][s];
            float x1 = nodeX[next][s];
            float y1 = nodeY[next][s];
            float mx = (x0 + x1) * 0.5F;
            float my = (y0 + y1) * 0.5F;
            float mLen = Mth.sqrt(mx * mx + my * my);
            if (mLen > 0.001F) {
               float kink = (0.04F + random.nextFloat() * 0.05F) * ((t + r) % 2 == 0 ? 1.0F : -1.0F) * (1.0F + 0.35F * (float)r);
               mx += mx / mLen * kink;
               my += my / mLen * kink;
            }
            float segStart = Math.min(0.24F, Math.max(nodeT[t][s], nodeT[next][s]) + 0.02F);
            list.add(new TuskTimeStopHitClientSupport.OverlayCrackSegment(x0, y0, mx, my, ringHW[r], segStart, false));
            list.add(new TuskTimeStopHitClientSupport.OverlayCrackSegment(mx, my, x1, y1, ringHW[r] * 0.92F, segStart + 0.015F, false));
         }
      }

      int[] bandStartSteps = new int[]{1, 2, 3};
      int[] bandEndSteps = new int[]{2, 3, 5};
      for (int b = 0; b < bandStartSteps.length; b++) {
         int s0 = bandStartSteps[b];
         int s1 = bandEndSteps[b];
         for (int t = 0; t < trunkCount; t++) {
            if ((t + b) % 2 == 0 || random.nextFloat() < 0.30F) {
               int next = (t + 1) % trunkCount;
               float ax = nodeX[t][s0];
               float ay = nodeY[t][s0];
               float bx = nodeX[next][s0];
               float by = nodeY[next][s0];
               float cxP = nodeX[next][s1];
               float cyP = nodeY[next][s1];
               float dxP = nodeX[t][s1];
               float dyP = nodeY[t][s1];
               float midX = (ax + bx + cxP + dxP) * 0.25F;
               float midY = (ay + by + cyP + dyP) * 0.25F;
               float mLen = Mth.sqrt(midX * midX + midY * midY);
               float dirX = mLen > 0.001F ? midX / mLen : 1.0F;
               float dirY = mLen > 0.001F ? midY / mLen : 0.0F;
               boolean darkPane = ((t + b * 3) % 3) != 0;
               float shade = 0.72F + random.nextFloat() * 0.28F;
               float paneStart = Math.max(nodeT[t][s1], nodeT[next][s1]) + 0.025F;
               panes.add(new TuskTimeStopHitClientSupport.OverlayShatterPane(ax, ay, bx, by, cxP, cyP, dxP, dyP, dirX, dirY, paneStart, darkPane, shade));
            }
         }
      }

      // Wave 3: Balanced secondary forks + barbed tertiary twigs across ALL 14 trunks
      for (int t = 0; t < trunkCount; t++) {
         for (int s = 1; s <= 4; s++) {
            if (random.nextFloat() < 0.78F) {
               int forks = (s <= 3 && random.nextFloat() < 0.48F) ? 2 : 1;
               float zigBase = ((t + s) % 2 == 0) ? 1.0F : -1.0F;
               for (int f = 0; f < forks; f++) {
                  double side = (f == 0 ? zigBase : -zigBase);
                  double branchAng = nodeAng[t][s] + side * Math.toRadians(26.0 + random.nextDouble() * 32.0);
                  addOverlayCrackBranch(list, random, nodeX[t][s], nodeY[t][s], branchAng, nodeT[t][s] + 0.025F, 1, 2 + random.nextInt(2));
               }
            }
         }
      }

      cachedOverlayCracks = list;
      cachedOverlayPanes = panes;
      return cachedOverlayCracks;
   }

   private static void addOverlayCrackBranch(
      List<TuskTimeStopHitClientSupport.OverlayCrackSegment> out,
      Random random,
      float startX,
      float startY,
      double startAngle,
      float startNorm,
      int depth,
      int steps
   ) {
      float cx = startX;
      float cy = startY;
      double ang = startAngle;
      float zig = random.nextBoolean() ? 1.0F : -1.0F;

      for (int s = 0; s < steps; s++) {
         float len = depth == 1 ? 0.16F + random.nextFloat() * 0.095F : 0.09F + random.nextFloat() * 0.068F;
         double segAng = ang + zig * Math.toRadians(14.0 + random.nextDouble() * 24.0);
         float nx = cx + (float)Math.cos(segAng) * len;
         float ny = cy + (float)Math.sin(segAng) * len;
         float hw = depth == 1 ? Math.max(0.45F, 0.85F - (float)s * 0.12F) : Math.max(0.28F, 0.50F - (float)s * 0.08F);
         float segStart = Math.min(0.28F, startNorm + (float)s * 0.024F);
         out.add(new TuskTimeStopHitClientSupport.OverlayCrackSegment(cx, cy, nx, ny, hw, segStart, false));

         if (depth == 1 && s >= 0 && s <= 2 && random.nextFloat() < 0.56F) {
            double twigAng = segAng - zig * Math.toRadians(28.0 + random.nextDouble() * 32.0);
            addOverlayCrackBranch(out, random, nx, ny, twigAng, segStart + 0.026F, 2, 2);
         }

         ang = segAng;
         cx = nx;
         cy = ny;
         zig = -zig;
      }
   }

   private static void emitScreenGlowDisc(
      BufferBuilder builder, Matrix4f pose, float cx, float cy, float radius, int segments, float r, float g, float b, float centerAlpha
   ) {
      for (int i = 0; i < segments; i++) {
         double a0 = (double)i * (Math.PI * 2.0 / (double)segments);
         double a1 = (double)(i + 1) * (Math.PI * 2.0 / (double)segments);
         float x0 = cx + (float)Math.cos(a0) * radius;
         float y0 = cy + (float)Math.sin(a0) * radius;
         float x1 = cx + (float)Math.cos(a1) * radius;
         float y1 = cy + (float)Math.sin(a1) * radius;
         builder.vertex(pose, cx, cy, 0.0F).color(r, g, b, centerAlpha).endVertex();
         builder.vertex(pose, x0, y0, 0.0F).color(r * 0.65F, g * 0.65F, b * 0.65F, 0.0F).endVertex();
         builder.vertex(pose, x1, y1, 0.0F).color(r * 0.65F, g * 0.65F, b * 0.65F, 0.0F).endVertex();
         builder.vertex(pose, cx, cy, 0.0F).color(r, g, b, centerAlpha).endVertex();
      }
   }

   private static void emitMangaSpeedSpikes(
      BufferBuilder builder,
      Matrix4f pose,
      float cx,
      float cy,
      float maxR,
      int count,
      float angleSeed,
      float r,
      float g,
      float b,
      float a
   ) {
      for (int i = 0; i < count; i++) {
         double ang = (double)i * (Math.PI * 2.0 / (double)count) + (double)angleSeed + Math.sin((double)(i * 7)) * 0.06;
         float cos = (float)Math.cos(ang);
         float sin = (float)Math.sin(ang);
         float innerR = maxR * (0.04F + 0.08F * ((i * 5) % 4) / 3.0F);
         float outerR = maxR * 1.45F;
         float baseHalfW = (i % 3 == 0 ? 6.5F : 3.0F);
         float nx = -sin * baseHalfW;
         float ny = cos * baseHalfW;
         float tipX = cx + cos * innerR;
         float tipY = cy + sin * innerR;
         float outX = cx + cos * outerR;
         float outY = cy + sin * outerR;
         builder.vertex(pose, tipX, tipY, 0.0F).color(r, g, b, a).endVertex();
         builder.vertex(pose, outX - nx, outY - ny, 0.0F).color(r, g, b, a).endVertex();
         builder.vertex(pose, outX + nx, outY + ny, 0.0F).color(r, g, b, a).endVertex();
         builder.vertex(pose, tipX, tipY, 0.0F).color(r, g, b, a).endVertex();
      }
   }

   private static void emitEdgeMangaSpeedLines(
      BufferBuilder builder,
      Matrix4f pose,
      float cx,
      float cy,
      float maxR,
      int count,
      float phase,
      float alpha,
      boolean includeWhite
   ) {
      for (int i = 0; i < count; i++) {
         double ang = (double)i * (Math.PI * 2.0 / (double)count) + (double)phase * 0.04 + Math.sin((double)(i * 11)) * 0.04;
         float cos = (float)Math.cos(ang);
         float sin = (float)Math.sin(ang);
         float innerRatio = 0.64F + 0.12F * ((i * 3) % 5) / 4.0F;
         float innerR = maxR * innerRatio;
         float outerR = maxR * 1.38F;
         float baseHalfW = i % 3 == 0 ? 3.5F : 1.8F;
         float nx = -sin * baseHalfW;
         float ny = cos * baseHalfW;
         float tipX = cx + cos * innerR;
         float tipY = cy + sin * innerR;
         float outX = cx + cos * outerR;
         float outY = cy + sin * outerR;
         boolean isWhite = includeWhite && (i % 2 == 0);
         float c = isWhite ? 0.98F : 0.015F;
         float lineA = alpha * (isWhite ? 0.72F : 0.85F);
         builder.vertex(pose, tipX, tipY, 0.0F).color(c, c, c, lineA).endVertex();
         builder.vertex(pose, outX - nx, outY - ny, 0.0F).color(c, c, c, lineA).endVertex();
         builder.vertex(pose, outX + nx, outY + ny, 0.0F).color(c, c, c, lineA).endVertex();
         builder.vertex(pose, tipX, tipY, 0.0F).color(c, c, c, lineA).endVertex();
      }
   }

   private static void emitFacetedMonochromeShard(
      BufferBuilder builder, Matrix4f pose, float cx, float cy, float size, float angle, float alpha, boolean darkFace
   ) {
      float cos = Mth.cos(angle);
      float sin = Mth.sin(angle);
      float p0x = cx + cos * size * 1.45F;
      float p0y = cy + sin * size * 1.45F;
      float p1x = cx - sin * size * 0.68F + cos * size * 0.25F;
      float p1y = cy + cos * size * 0.68F + sin * size * 0.25F;
      float p2x = cx - cos * size * 0.85F;
      float p2y = cy - sin * size * 0.85F;
      float p3x = cx + sin * size * 0.56F - cos * size * 0.20F;
      float p3y = cy - cos * size * 0.56F - sin * size * 0.20F;

      float face = darkFace ? 0.02F : 0.98F;
      float rim = darkFace ? 1.0F : 0.015F;
      builder.vertex(pose, p0x, p0y, 0.0F).color(face, face, face, alpha * 0.92F).endVertex();
      builder.vertex(pose, p1x, p1y, 0.0F).color(face, face, face, alpha * 0.86F).endVertex();
      builder.vertex(pose, p2x, p2y, 0.0F).color(face, face, face, alpha * 0.90F).endVertex();
      builder.vertex(pose, p3x, p3y, 0.0F).color(face, face, face, alpha * 0.86F).endVertex();

      // Crisp specular beveled rim along leading shard edges
      float rimHalfW = Math.max(1.1F, size * 0.11F);
      emitScreenQuadSegment(builder, pose, p0x, p0y, p1x, p1y, rimHalfW, rim, rim, rim, alpha * 0.96F);
      emitScreenQuadSegment(builder, pose, p0x, p0y, p3x, p3y, rimHalfW * 0.85F, rim, rim, rim, alpha * 0.90F);
   }

   private static void emitScreenRing(
      BufferBuilder builder, Matrix4f pose, float cx, float cy, float radius, float thickness, int segments, float r, float g, float b, float alpha
   ) {
      if (radius <= 0.5F || thickness <= 0.2F || alpha <= 0.005F) {
         return;
      }
      float rInner = Math.max(0.0F, radius - thickness * 0.5F);
      float rOuter = radius + thickness * 0.5F;
      for (int i = 0; i < segments; i++) {
         double a0 = (double)i * (Math.PI * 2.0 / (double)segments);
         double a1 = (double)(i + 1) * (Math.PI * 2.0 / (double)segments);
         float c0 = (float)Math.cos(a0);
         float s0 = (float)Math.sin(a0);
         float c1 = (float)Math.cos(a1);
         float s1 = (float)Math.sin(a1);
         builder.vertex(pose, cx + c0 * rInner, cy + s0 * rInner, 0.0F).color(r, g, b, alpha).endVertex();
         builder.vertex(pose, cx + c0 * rOuter, cy + s0 * rOuter, 0.0F).color(r, g, b, alpha).endVertex();
         builder.vertex(pose, cx + c1 * rOuter, cy + s1 * rOuter, 0.0F).color(r, g, b, alpha).endVertex();
         builder.vertex(pose, cx + c1 * rInner, cy + s1 * rInner, 0.0F).color(r, g, b, alpha).endVertex();
      }
   }

   private static void emitSolidBackdrop(
      BufferBuilder builder, Matrix4f pose, int width, int height, float r, float g, float b, float a
   ) {
      builder.vertex(pose, 0.0F, 0.0F, 0.0F).color(r, g, b, a).endVertex();
      builder.vertex(pose, 0.0F, (float)height, 0.0F).color(r, g, b, a).endVertex();
      builder.vertex(pose, (float)width, (float)height, 0.0F).color(r, g, b, a).endVertex();
      builder.vertex(pose, (float)width, 0.0F, 0.0F).color(r, g, b, a).endVertex();
   }

   public static void renderTimeStopShatterOverlay(GuiGraphics graphics, int width, int height, float rawAge, boolean allowShatter) {
      if (!allowShatter || width <= 0 || height <= 0) {
         return;
      }

      float shatterStart = (float)TuskCombatHandler.ACT4_V_HIT_ENEMY_SHATTER_TICK;
      float playerStart = (float)TuskCombatHandler.ACT4_V_HIT_PLAYER_INTRO_START_TICK;
      if (rawAge < shatterStart - 0.15F || rawAge > playerStart + 1.4F) {
         return;
      }

      float localTick = rawAge - shatterStart;
      float endLocal = rawAge - (playerStart - 3.8F);
      boolean inStartImpact = localTick >= -0.15F && localTick < 2.6F;
      boolean inEndImpact = endLocal >= 0.0F && rawAge <= playerStart + 1.4F;
      if (!inStartImpact && !inEndImpact) {
         return;
      }

      // All glass cracks & shards render inside the 3D world around DIO; the HUD only flashes clean anime impact frames
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableCull();
      RenderSystem.setShader(GameRenderer::getPositionColorShader);
      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

      try {
         Matrix4f pose = graphics.pose().last().pose();
         BufferBuilder builder = Tesselator.getInstance().getBuilder();
         builder.begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

         if (inStartImpact) {
            if (localTick < 0.85F) {
               emitSolidBackdrop(builder, pose, width, height, 0.01F, 0.01F, 0.015F, 0.72F);
            } else if (localTick < 1.75F) {
               emitSolidBackdrop(builder, pose, width, height, 1.0F, 0.96F, 0.84F, 0.58F);
            } else {
               float rt = 1.0F - Mth.clamp((localTick - 1.75F) / 0.85F, 0.0F, 1.0F);
               if (rt > 0.01F) {
                  emitSolidBackdrop(builder, pose, width, height, 1.0F, 0.94F, 0.72F, rt * 0.40F);
               }
            }
         }

         if (inEndImpact) {
            if (endLocal < 0.95F) {
               emitSolidBackdrop(builder, pose, width, height, 0.01F, 0.01F, 0.015F, 0.74F);
            } else if (endLocal < 2.05F) {
               emitSolidBackdrop(builder, pose, width, height, 1.0F, 0.96F, 0.84F, 0.62F);
            } else {
               float releaseT = Mth.clamp((endLocal - 2.05F) / 3.15F, 0.0F, 1.0F);
               float flashA = (1.0F - jojoSmooth01(releaseT)) * 0.68F;
               if (flashA > 0.01F) {
                  emitSolidBackdrop(builder, pose, width, height, 1.0F, 0.95F, 0.78F, flashA);
               }
            }
         }

         BufferUploader.drawWithShader(builder.end());
      } finally {
         RenderSystem.defaultBlendFunc();
         RenderSystem.enableCull();
         RenderSystem.disableBlend();
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   private static void emitScreenQuadSegment(
      BufferBuilder builder, Matrix4f pose, float x0, float y0, float x1, float y1, float halfWidth, float r, float g, float b, float a
   ) {
      float dx = x1 - x0;
      float dy = y1 - y0;
      float len = Mth.sqrt(dx * dx + dy * dy);
      if (len < 0.001F) {
         return;
      }

      float nx = -dy / len * halfWidth;
      float ny = dx / len * halfWidth;
      builder.vertex(pose, x0 - nx, y0 - ny, 0.0F).color(r, g, b, a).endVertex();
      builder.vertex(pose, x0 + nx, y0 + ny, 0.0F).color(r, g, b, a).endVertex();
      builder.vertex(pose, x1 + nx, y1 + ny, 0.0F).color(r, g, b, a).endVertex();
      builder.vertex(pose, x1 - nx, y1 - ny, 0.0F).color(r, g, b, a).endVertex();
   }

   private static void emitScreenShard(
      BufferBuilder builder, Matrix4f pose, float cx, float cy, float size, float angle, float r, float g, float b, float a
   ) {
      float cos = Mth.cos(angle);
      float sin = Mth.sin(angle);
      float lx = cos * size * 1.4F;
      float ly = sin * size * 1.4F;
      float wx = -sin * size * 0.65F;
      float wy = cos * size * 0.65F;
      builder.vertex(pose, cx + lx, cy + ly, 0.0F).color(r, g, b, a).endVertex();
      builder.vertex(pose, cx + wx, cy + wy, 0.0F).color(r, g, b, a * 0.8F).endVertex();
      builder.vertex(pose, cx - lx * 0.7F, cy - ly * 0.7F, 0.0F).color(1.0F, 1.0F, 1.0F, a).endVertex();
      builder.vertex(pose, cx - wx, cy - wy, 0.0F).color(r, g, b, a * 0.8F).endVertex();
   }

   public static int getLiveClientTicks() {
      return liveClientTicks;
   }

   private static final class TrackedSequence {
      final int ownerId;
      final int victimId;
      final int standId;
      final int holeId;
      final int durationTicks;
      int elapsedTicks;

      TrackedSequence(int var1, int var2, int var3, int var4, int var5) {
         this.ownerId = var1;
         this.victimId = var2;
         this.standId = var3;
         this.holeId = var4;
         this.durationTicks = var5;
         this.elapsedTicks = 0;
      }
   }
}
