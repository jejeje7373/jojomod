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
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.arna.jcraft.api.component.entity.CommonTimeStopComponent;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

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
      renderAnimeOverlayHud(var0, var1, var2, var3, null);
   }

   public static void renderAnimeOverlayHud(GuiGraphics var0, int var1, int var2, float var3, String victimName) {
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

   private static void drawMenacingKanji(
      GuiGraphics graphics, String glyph, float x, float y, float scale, float age, float phase, int mainColor, int outlineColor
   ) {
      Font font = Minecraft.getInstance().font;
      if (font != null) {
         float jx = (float)Math.sin((double)(age * 3.7F + phase)) * 2.2F;
         float jy = (float)Math.cos((double)(age * 4.2F + phase * 1.3F)) * 1.9F - (age - 67.0F) * 0.25F;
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
