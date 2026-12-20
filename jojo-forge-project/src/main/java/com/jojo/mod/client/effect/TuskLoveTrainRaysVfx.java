package com.jojo.mod.client.effect;

import com.jojo.mod.client.animation.TuskAct1PalmAnchor;
import com.jojo.mod.client.stand.ClientTimeStopState;
import com.jojo.mod.entity.TuskRotationHoleEntity;
import com.jojo.mod.network.S2CTuskAct4VHitSequencePacket;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.RenderGuiEvent.Post;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskLoveTrainRaysVfx {
   private static final double MAX_RENDER_DISTANCE_SQR = 9216.0;
   private static final float MAX_SEQUENCE_VFX_TICKS = 580.0F;
   private static final int SIDE_RAY_COUNT = 20;
   private static final int SKY_RAY_COUNT = 12;
   private static final float[] Y_SLICES = new float[]{-0.3F, 0.25F, 0.8F, 1.38F, 2.02F, 2.85F, 3.95F, 5.45F};
   private static final float[] SKY_Y_SLICES = new float[]{-0.25F, 1.4F, 3.6F, 6.4F, 9.6F, 12.2F};
   private static final Map<Integer, TuskLoveTrainRaysVfx.ActiveRaySequence> ACTIVE = new ConcurrentHashMap<>();

   private TuskLoveTrainRaysVfx() {
   }

   public static void onSequencePacket(S2CTuskAct4VHitSequencePacket var0) {
      if (var0 != null) {
         if (var0.durationTicks() <= 0 || var0.victimId() < 0) {
            ACTIVE.remove(var0.ownerId());
            return;
         }

         ACTIVE.put(
            var0.ownerId(),
            new TuskLoveTrainRaysVfx.ActiveRaySequence(
               var0.ownerId(),
               var0.victimId(),
               var0.standId(),
               var0.holeId(),
               var0.durationTicks(),
               new Vec3(var0.victimLockX(), var0.victimLockY(), var0.victimLockZ()),
               var0.victimLockYaw()
            )
         );
      }
   }

   public static void onClientTickEnd() {
      Minecraft var0 = Minecraft.getInstance();
      if (var0.level == null) {
         ACTIVE.clear();
      } else {
         Iterator var1 = ACTIVE.values().iterator();

         while (var1.hasNext()) {
            TuskLoveTrainRaysVfx.ActiveRaySequence var2 = (TuskLoveTrainRaysVfx.ActiveRaySequence)var1.next();
            var2.elapsedTicks++;
            if (var2.elapsedTicks > 1200 || var2.elapsedTicks >= var2.durationTicks) {
               var1.remove();
            }
         }
      }
   }

   public static void clearAll() {
      TuskLoveTrainPhotonVfx.onClearAll();
      TimeStopShatterPhotonVfx.clearAll();
      ACTIVE.clear();
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent var0) {
      if (var0.phase == Phase.END) {
         Minecraft var1 = Minecraft.getInstance();
         if (var1.level == null) {
            ACTIVE.clear();
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut var0) {
      TimeStopShatterPhotonVfx.clearAll();
      ACTIVE.clear();
   }

   @SubscribeEvent(
      priority = EventPriority.HIGH
   )
   public static void onRenderGuiPost(Post var0) {
      if (!ACTIVE.isEmpty()) {
         Minecraft var1 = Minecraft.getInstance();
         if (var1.player != null && var1.level != null) {
            int localId = var1.player.getId();
            TuskLoveTrainRaysVfx.ActiveRaySequence var2 = ACTIVE.get(localId);
            if (var2 == null) {
               for (TuskLoveTrainRaysVfx.ActiveRaySequence candidate : ACTIVE.values()) {
                  if (candidate.victimId == localId) {
                     var2 = candidate;
                     break;
                  }
               }
            }

            if (var2 != null) {
               float var3 = clamp(var1.getFrameTime(), 0.0F, 1.0F);
               float var4 = (float)var2.elapsedTicks + var3;
               if (!(var4 < 0.0F) && !(var4 > (float)TuskCombatHandler.ACT4_V_HIT_END_TICK)) {
                  int var5 = var1.getWindow().getGuiScaledWidth();
                  int var6 = var1.getWindow().getGuiScaledHeight();
                  GuiGraphics var7 = var0.getGuiGraphics();
                  Entity victimEntity = var1.level.getEntity(var2.victimId);
                  String victimName = victimEntity != null ? victimEntity.getDisplayName().getString() : null;
                  boolean allowTimeStopShatter = TuskAct4VHitClientState.isTimeStopEnemyIntroVictim(victimEntity);
                  TuskTimeStopHitClientSupport.renderAnimeOverlayHud(var7, var5, var6, var4, victimName, allowTimeStopShatter);
                  var4 = mapAgeToRaysVfxTick(var4);
                  float var8 = 0.0F;
                  if (var4 <= 66.0F) {
                     var8 = smoothStep(clamp((var4 - 42.0F) / 24.0F, 0.0F, 1.0F)) * 0.22F;
                  } else {
                     var8 = (1.0F - smoothStep(clamp((var4 - 66.0F) / 30.0F, 0.0F, 1.0F))) * 0.22F;
                  }

                  if (var8 > 0.005F) {
                     int var9 = Math.max(16, (int)((float)var5 * 0.1F));
                     int var10 = Math.min(255, Math.round(var8 * 255.0F));
                     int var11 = var10 << 24 | 16767293;
                     var7.fill(0, 0, var9 / 2, var6, var11);
                     var7.fill(var5 - var9 / 2, 0, var5, var6, var11);
                  }

                  if (var4 >= 64.0F && var4 <= 82.0F) {
                     float var14 = (var4 - 64.0F) / 18.0F;
                     float var15 = smoothStep(clamp(var14 / 0.2F, 0.0F, 1.0F)) * (1.0F - smoothStep(clamp((var14 - 0.2F) / 0.8F, 0.0F, 1.0F)));
                     int var16 = Math.min(255, Math.round(var15 * 0.22F * 255.0F));
                     if (var16 > 1) {
                        var7.fill(0, 0, var5, var6, var16 << 24 | 16774328);
                     }
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.NORMAL
   )
   public static void onRenderLevelStage(RenderLevelStageEvent var0) {
      if (var0.getStage() == Stage.AFTER_ENTITIES) {
         Minecraft var1 = Minecraft.getInstance();
         ClientLevel var2 = var1.level;
         if (var2 != null) {
            Camera var3 = var0.getCamera();
            Vec3 var4 = var3.getPosition();
            float var5 = clamp(var0.getPartialTick(), 0.0F, 1.0F);
            boolean var6 = !ACTIVE.isEmpty() || ClientTimeStopState.isActive();
            if (var6) {
               PoseStack var7 = var0.getPoseStack();
               var7.pushPose();
               var7.translate(-var4.x, -var4.y, -var4.z);
               Matrix4f var8 = var7.last().pose();
               BufferSource var9 = var1.renderBuffers().bufferSource();
               RenderType var10 = RenderType.debugQuads();
               RenderType var11 = RenderType.lightning();
               VertexConsumer var12 = var9.getBuffer(var10);
               boolean var13 = false;
               TuskAct4VHitClientState.CinematicView localView = TuskAct4VHitClientState.getLocalCinematicView(var5);
               boolean suppressPreIntroRays = localView != null && localView.age() < (float)TuskCombatHandler.ACT4_V_HIT_PLAYER_INTRO_START_TICK;
               if (!ACTIVE.isEmpty()) {
                  for (TuskLoveTrainRaysVfx.ActiveRaySequence var15 : ACTIVE.values()) {
                     var15.resolveAnchor(var2, var5);
                     if (var15.anchorPos != null && var4.distanceToSqr(var15.anchorPos) <= 9216.0) {
                        float var16 = (float)var15.elapsedTicks + var5;
                        if (var16 >= (float)TuskCombatHandler.ACT4_V_HIT_PLAYER_INTRO_START_TICK && var16 <= (float)(TuskCombatHandler.ACT4_V_HIT_END_TICK + 15)) {
                           var16 = mapAgeToRaysVfxTick(var16);
                           renderCurtainPass(var8, var12, var15.anchorPos, var15.forward, var15.right, var16, true);
                           renderSkyColumns(var8, var12, var15.anchorPos, var15.forward, var15.right, var16, true);
                           var13 = true;
                        }
                     }
                  }
               }

               if (!suppressPreIntroRays && ClientTimeStopState.isActive()) {
                  var13 |= renderPreEntryHoleRays(var2, var4, var5, var8, var12, true);
               }

               if (var13) {
                  var9.endBatch(var10);
               }

               VertexConsumer var19 = var9.getBuffer(var11);
               boolean var20 = false;
               if (!ACTIVE.isEmpty()) {
                  for (TuskLoveTrainRaysVfx.ActiveRaySequence var17 : ACTIVE.values()) {
                     if (var17.anchorPos != null && var4.distanceToSqr(var17.anchorPos) <= 9216.0) {
                        float rawAge = (float)var17.elapsedTicks + var5;
                        if (rawAge >= 0.0F && rawAge <= (float)(TuskCombatHandler.ACT4_V_HIT_END_TICK + 15)) {
                           if (rawAge < (float)TuskCombatHandler.ACT4_V_HIT_PLAYER_INTRO_START_TICK) {
                              renderEnemyTimeStopIntroVfx(var8, var19, var2, var17, rawAge);
                              var20 = true;
                           } else {
                              if (var17.timeStopShatterTriggered && !var17.timeStopShatterStopped) {
                                 Minecraft localMc = Minecraft.getInstance();
                                 if (localMc.player != null && (localMc.player.getId() == var17.ownerId || localMc.player.getId() == var17.victimId)) {
                                    TimeStopShatterPhotonVfx.stopCameraWeb();
                                 }
                                 var17.timeStopShatterStopped = true;
                              }
                              if (rawAge <= (float)(TuskCombatHandler.ACT4_V_HIT_EMERGENCE_START_TICK + 8)) {
                                 renderPrologueGoldenNailAndHoleVfx(var8, var19, var2, var17, var5, rawAge);
                              }

                              float var18 = mapAgeToRaysVfxTick(rawAge);
                              renderCurtainPass(var8, var19, var17.anchorPos, var17.forward, var17.right, var18, false);
                              renderSkyColumns(var8, var19, var17.anchorPos, var17.forward, var17.right, var18, false);
                              renderRisingStreaksAndMotes(var8, var19, var17.anchorPos, var17.forward, var17.right, var18);
                              renderGroundSpinSigil(var8, var19, var17.anchorPos, var17.forward, var17.right, var18);
                              renderHandSpinGrippersAndLightning(var8, var19, var17.anchorPos, var17.forward, var17.right, var18);
                              renderOpeningShockwaveAndShards(var8, var19, var17.anchorPos, var17.forward, var17.right, var18);
                              var20 = true;
                           }
                        }
                     }
                  }
               }

               if (!suppressPreIntroRays && ClientTimeStopState.isActive()) {
                  var20 |= renderPreEntryHoleRays(var2, var4, var5, var8, var19, false);
               }

               if (var20) {
                  var9.endBatch(var11);
               }

               if (!ACTIVE.isEmpty()) {
                  boolean localInCutscene = TuskAct4VHitClientState.getLocalCinematicView(var5) != null;
                  if (!localInCutscene) {
                     boolean drewWorldKanjis = false;
                     for (TuskLoveTrainRaysVfx.ActiveRaySequence seq : ACTIVE.values()) {
                        float rawAge = (float)seq.elapsedTicks + var5;
                        if (rawAge >= (float)TuskCombatHandler.ACT4_V_HIT_NANI_START_TICK && rawAge < (float)TuskCombatHandler.ACT4_V_HIT_BARRAGE_START_TICK && seq.victimPos != null && var4.distanceToSqr(seq.victimPos) <= 4096.0) {
                           Entity victimEnt = var2.getEntity(seq.victimId);
                           renderWorldNaniKanjis(var7, var9, var3, seq, victimEnt, rawAge - (float)TuskCombatHandler.ACT4_V_HIT_EMERGENCE_START_TICK, true);
                           drewWorldKanjis = true;
                        }
                     }

                     if (drewWorldKanjis) {
                        var9.endBatch();
                     }
                  }
               }

               var7.popPose();
            }
         }
      }
   }

   public static boolean renderPreEntryHoleRays(ClientLevel var0, Vec3 var1, float var2, Matrix4f var3, VertexConsumer var4, boolean var5) {
      boolean var6 = false;

      for (Entity var8 : var0.entitiesForRendering()) {
         if (var8 instanceof TuskRotationHoleEntity) {
            TuskRotationHoleEntity var9 = (TuskRotationHoleEntity)var8;
            if (var9.isAlive() && !var9.isAct3Hole() && !var9.isOriginVortex() && !var9.isAct4VRushMarker() && !var9.isAttachedToTarget()) {
               LivingEntity var10 = var9.getOwnerLivingEntity();
               if (var10 == null || !ACTIVE.containsKey(var10.getId())) {
                  LivingEntity var11 = var9.getTargetLivingEntity();
                  if (var11 != null && var11.isAlive()) {
                     Vec3 var12 = var9.getPosition(var2);
                     Vec3 var13 = var11.getPosition(var2);
                     if (!(var1.distanceToSqr(var13) > 9216.0)) {
                        double var14 = var12.subtract(var13).lengthSqr();
                        if (!(var14 > 42.25)) {
                           float var16 = (float)Math.sqrt(var14);
                           float var17 = smoothStep(clamp((6.5F - var16) / 5.5F, 0.0F, 1.0F));
                           if (!(var17 <= 0.02F)) {
                              Vec3 var18 = horizontalUnit(var13.subtract(var12), new Vec3(0.0, 0.0, 1.0));
                              Vec3 var19 = new Vec3(var18.z, 0.0, -var18.x);
                              float var20 = (float)(var9.tickCount % 120) + var2;
                              float var21 = 0.85F * var17;
                              renderPreEntryCageAndCurtain(var3, var4, var13, var18, var19, var20, var21, var5);
                              var6 = true;
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return var6;
   }

   public static void renderPreEntryCageAndCurtain(Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5, float var6, boolean var7) {
      TuskLoveTrainPhotonVfx.onRenderPreEntryCage(var0, var1, var2, var3, var4, var5, var6, var7);
      Vec3 var8 = var2.subtract(var3.scale(0.68));
      byte var9 = 12;

      for (int var10 = -var9; var10 <= var9; var10++) {
         if (var10 != 0) {
            float var11 = (float)Math.abs(var10) / (float)var9;
            float var12 = 1.0F - smoothStep(clamp((var11 - 0.55F) / 0.45F, 0.0F, 1.0F));
            float var13 = (float)var10 * 0.21F;
            float var14 = 0.35F * var11 * var11;
            float var15 = 0.76F + 0.24F * (float)Math.sin((double)(var5 * 0.42F + (float)var10 * 1.15F));
            float var16 = var6 * var12 * var15;
            float var17 = var7 ? 0.12F : 0.075F;
            Vec3 var18 = var8.add(var4.scale((double)var13)).subtract(var3.scale((double)var14));
            drawVerticalRay(
               var0,
               var1,
               var18,
               var4,
               var3,
               0.0F,
               0.0F,
               var17,
               var7 ? 0.98F : 1.0F,
               var7 ? 0.82F : 0.95F,
               var7 ? 0.14F : 0.46F,
               var16 * (var7 ? 0.32F : 0.68F),
               var5,
               var10,
               0.0F,
               Y_SLICES
            );
         }
      }

      if (!var7) {
         byte var19 = 12;
         float var20 = 1.05F + 0.15F * (1.0F - var6);

         for (int var21 = 0; var21 < var19; var21++) {
            double var22 = 6.283185307179586 * (double)var21 / (double)var19 + (double)var5 * 0.045;
            Vec3 var23 = var4.scale(Math.cos(var22)).add(var3.scale(Math.sin(var22)));
            Vec3 var24 = var4.scale(-Math.sin(var22)).add(var3.scale(Math.cos(var22)));
            Vec3 var25 = var2.add(var23.scale((double)var20));
            drawVerticalRay(var0, var1, var25, var24, var23, 0.0F, 0.0F, 0.045F, 1.0F, 0.92F, 0.32F, var6 * 0.48F, var5, var21 + 31, 0.0F, SKY_Y_SLICES);
         }

         drawHorizontalRing(var0, var1, var2.add(0.0, 0.08, 0.0), var4, var3, var20, 0.08F, 24, var5 * 0.06F, 1.0F, 0.88F, 0.3F, var6 * 0.7F);
      }
   }

   public static void renderCurtainPass(Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5, boolean var6) {
      TuskLoveTrainPhotonVfx.onRenderCurtainPass(var0, var1, var2, var3, var4, var5, var6);
      float var7 = smoothStep(clamp((var5 - 0.0F) / 14.0F, 0.0F, 1.0F));
      float var8 = 1.0F - smoothStep(clamp((var5 - 534.0F) / 34.0F, 0.0F, 1.0F));
      float var9 = var7 * var8;
      if (!(var9 <= 0.01F)) {
         float var10 = computeOpenProgress(var5);
         float var11 = 0.03F + 1.56F * var10;
         float var12 = computeBowStrength(var5, var10);
         float var13 = var5 >= 41.0F ? 0.86F + 0.14F * (float)Math.sin((double)((var5 - 41.0F) * 1.45F)) : 1.0F;
         Vec3 var14 = var2.add(var3.scale(0.56));

         for (byte var15 = -1; var15 <= 1; var15 += 2) {
            if (var6) {
               renderCurtainBackdrop(var0, var1, var14, var3, var4, var15, var11, var12, var9 * 0.32F, var5);
            }

            for (int var16 = 0; var16 < 20; var16++) {
               float var17 = (float)var16 / 19.0F;
               float var18 = 1.0F - smoothStep(clamp((var17 - 0.56F) / 0.44F, 0.0F, 1.0F));
               if (!(var18 <= 0.01F)) {
                  float var19 = 1.0F - 0.38F * var10 * (float)Math.exp((double)(-var16) * 0.34);
                  float var20 = (0.04F + (float)var16 * 0.155F * var19) * (float)var15;
                  float var21 = var20 + var11 * (float)var15;
                  int var22 = var16 % 3;
                  float var23 = (float)(var22 - 1) * 0.16F + 0.28F * var17 * var17;
                  Vec3 var24 = var14.subtract(var3.scale((double)var23)).add(var4.scale((double)var21));
                  float var25 = 0.78F + 0.22F * (float)Math.sin((double)(var5 * 0.36F + (float)var16 * 0.92F * (float)var15));
                  float var26 = var16 <= 3 ? 1.0F + 0.65F * smoothStep(clamp((var5 - 38.0F) / 26.0F, 0.0F, 1.0F)) : 1.0F;
                  float var27 = var12 * (float)Math.exp((double)(-var16) * 0.24);
                  if (var6) {
                     float var28 = (var16 <= 2 ? 0.145F : 0.115F) * (1.0F + 0.18F * var10);
                     float var29 = var16 <= 2 ? 1.0F : 0.99F;
                     float var30 = var16 <= 2 ? 0.93F : 0.82F;
                     float var31 = var16 <= 2 ? 0.38F : 0.14F;
                     float var32 = var9 * var18 * var25 * var13 * 0.38F * Math.min(1.35F, var26);
                     drawVerticalRay(
                        var0, var1, var24, var4, var3, (float)var15 * var27, 0.0F, var28, var29, var30, var31, var32, var5, var16 * var15, 0.0F, Y_SLICES
                     );
                  } else {
                     float var35 = var16 <= 3 ? 0.125F : 0.086F;
                     float var36 = var9 * var18 * var25 * var13 * 0.54F * var26;
                     drawVerticalRay(
                        var0, var1, var24, var4, var3, (float)var15 * var27, 0.0F, var35, 1.0F, 0.86F, 0.2F, var36, var5, var16 * var15, 0.0F, Y_SLICES
                     );
                     float var37 = var16 <= 2 ? 0.044F : 0.028F;
                     float var38 = 1.0F;
                     float var39 = var16 <= 2 ? 0.99F : 0.96F;
                     float var33 = var16 <= 2 ? 0.84F : 0.5F;
                     float var34 = var9 * var18 * (0.72F + 0.28F * var25) * var13 * (var16 <= 2 ? 0.95F : 0.62F);
                     drawVerticalRay(
                        var0,
                        var1,
                        var24,
                        var4,
                        var3,
                        (float)var15 * var27,
                        0.018F,
                        var37,
                        var38,
                        var39,
                        var33,
                        var34,
                        var5,
                        var16 * var15 + 11,
                        0.0F,
                        Y_SLICES
                     );
                  }
               }
            }
         }
      }
   }

   public static void renderSkyColumns(Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5, boolean var6) {
      float var7 = smoothStep(clamp((var5 - 24.0F) / 14.0F, 0.0F, 1.0F));
      float var8 = 1.0F - smoothStep(clamp((var5 - 534.0F) / 36.0F, 0.0F, 1.0F));
      float var9 = var7 * var8;
      if (!(var9 <= 0.01F)) {
         float var10 = computeOpenProgress(var5);
         float var11 = 0.05F + 1.56F * var10;
         float var12 = computeBowStrength(var5, var10) * 0.65F;
         Vec3 var13 = var2.add(var3.scale(0.38));

         for (byte var14 = -1; var14 <= 1; var14 += 2) {
            for (int var15 = 0; var15 < 12; var15++) {
               float var16 = (float)var15 / 11.0F;
               float var17 = 1.0F - smoothStep(clamp((var16 - 0.55F) / 0.45F, 0.0F, 1.0F));
               float var18 = (0.14F + (float)var15 * 0.28F) * (float)var14 + var11 * (float)var14;
               float var19 = 0.26F + 0.34F * var16;
               Vec3 var20 = var13.subtract(var3.scale((double)var19)).add(var4.scale((double)var18));
               float var21 = 0.72F + 0.28F * (float)Math.sin((double)(var5 * 0.25F + (float)var15 * 1.4F));
               float var22 = var9 * var17 * var21 * (var6 ? 0.22F : 0.44F);
               float var23 = var6 ? 0.18F : 0.11F;
               drawVerticalRay(
                  var0,
                  var1,
                  var20,
                  var4,
                  var3,
                  (float)var14 * var12 * (float)Math.exp((double)(-var15) * 0.35),
                  0.0F,
                  var23,
                  1.0F,
                  var6 ? 0.85F : 0.94F,
                  var6 ? 0.16F : 0.42F,
                  var22,
                  var5,
                  var15 * 13 * var14,
                  0.0F,
                  SKY_Y_SLICES
               );
            }
         }
      }
   }

   public static void renderRisingStreaksAndMotes(Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5) {
      float var6 = smoothStep(clamp((var5 - 24.0F) / 14.0F, 0.0F, 1.0F));
      float var7 = 1.0F - smoothStep(clamp((var5 - 534.0F) / 32.0F, 0.0F, 1.0F));
      float var8 = var6 * var7;
      if (!(var8 <= 0.01F)) {
         float var9 = computeOpenProgress(var5);
         float var10 = 0.04F + 1.56F * var9;
         Vec3 var11 = var2.add(var3.scale(0.62));
         byte var12 = 34;

         for (int var13 = 0; var13 < var12; var13++) {
            int var14 = var13 % 2 == 0 ? 1 : -1;
            int var15 = var13 / 2;
            float var16 = (var10 + 0.12F + (float)var15 * 0.22F % 2.15F) * (float)var14;
            float var17 = -0.22F + (float)(var13 * 37 % 10) * 0.055F;
            float var18 = (var5 * (0.042F + (float)(var13 % 4) * 0.014F) + (float)var13 * 0.27F) % 1.0F;
            float var19 = -0.2F + var18 * 6.4F;
            float var20 = 0.65F + (float)(var13 % 3) * 0.35F;
            float var21 = smoothStep(clamp(var18 / 0.18F, 0.0F, 1.0F)) * (1.0F - smoothStep(clamp((var18 - 0.62F) / 0.38F, 0.0F, 1.0F)));
            float var22 = var8 * var21 * 0.82F;
            if (!(var22 <= 0.01F)) {
               Vec3 var23 = var11.add(var4.scale((double)var16)).add(var3.scale((double)var17)).add(0.0, (double)var19, 0.0);
               Vec3 var24 = var23.subtract(var4.scale(0.017999999225139618));
               Vec3 var25 = var23.add(var4.scale(0.017999999225139618));
               Vec3 var26 = var23.add(var4.scale(0.00800000037997961)).add(0.0, (double)var20, 0.0);
               Vec3 var27 = var23.subtract(var4.scale(0.00800000037997961)).add(0.0, (double)var20, 0.0);
               boolean var28 = var13 % 3 == 0;
               quadDoubleSidedGradient(
                  var0,
                  var1,
                  var24,
                  var25,
                  var26,
                  var27,
                  1.0F,
                  var28 ? 0.99F : 0.88F,
                  var28 ? 0.74F : 0.26F,
                  0.0F,
                  1.0F,
                  var28 ? 0.99F : 0.88F,
                  var28 ? 0.74F : 0.26F,
                  0.0F,
                  1.0F,
                  var28 ? 0.99F : 0.92F,
                  var28 ? 0.84F : 0.34F,
                  var22,
                  1.0F,
                  var28 ? 0.99F : 0.92F,
                  var28 ? 0.84F : 0.34F,
                  var22
               );
            }
         }

         byte var29 = 28;

         for (int var30 = 0; var30 < var29; var30++) {
            int var31 = var30 % 2 == 0 ? 1 : -1;
            float var32 = (var10 + 0.1F + (float)(var30 * 19 % 14) * 0.15F) * (float)var31;
            float var33 = 0.04F + (float)Math.sin((double)(var5 * 0.12F + (float)var30)) * 0.3F;
            float var34 = (var5 * 0.024F + (float)var30 * 0.15F) % 1.0F;
            float var35 = -0.1F + var34 * 4.5F;
            float var36 = (float)Math.sin((double)(var5 * 0.18F + (float)var30 * 2.1F)) * 0.12F;
            float var37 = var8 * smoothStep(clamp(var34 / 0.2F, 0.0F, 1.0F)) * (1.0F - smoothStep(clamp((var34 - 0.7F) / 0.3F, 0.0F, 1.0F))) * 0.78F;
            Vec3 var38 = var11.add(var4.scale((double)(var32 + var36))).add(var3.scale((double)var33)).add(0.0, (double)var35, 0.0);
            float var39 = var30 % 3 == 0 ? 0.075F : 0.048F;
            drawDiamond(var0, var1, var38, var4, var3, var39, var39 * 1.55F, 1.0F, var30 % 2 == 0 ? 0.95F : 0.84F, var30 % 2 == 0 ? 0.45F : 0.18F, var37);
         }
      }
   }

   public static void renderGroundSpinSigil(Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5) {
      float var6 = smoothStep(clamp(var5 / 10.0F, 0.0F, 1.0F));
      float var7 = 1.0F - smoothStep(clamp((var5 - 534.0F) / 34.0F, 0.0F, 1.0F));
      float var8 = var6 * var7;
      if (!(var8 <= 0.01F)) {
         float var9 = computeOpenProgress(var5);
         float var10 = 1.45F + 1.18F * var9;
         Vec3 var11 = var2.add(0.0, 0.06, 0.0);
         drawHorizontalRing(var0, var1, var11, var4, var3, var10, 0.092F, 32, var5 * 0.05F, 1.0F, 0.88F, 0.22F, var8 * 0.78F);
         drawHorizontalRing(var0, var1, var11.add(0.0, 0.02, 0.0), var4, var3, var10 * 0.68F, 0.064F, 24, -var5 * 0.08F, 1.0F, 0.62F, 0.68F, var8 * 0.68F);

         for (int var12 = 0; var12 < 8; var12++) {
            double var13 = (double)var5 * 0.05 + (double)var12 * 0.7853981633974483;
            double var15 = var13 + 2.356194490192345;
            Vec3 var17 = var11.add(var4.scale(Math.cos(var13) * (double)var10 * 0.9800000190734863))
               .add(var3.scale(Math.sin(var13) * (double)var10 * 0.9800000190734863));
            Vec3 var18 = var11.add(var4.scale(Math.cos(var15) * (double)var10 * 0.9800000190734863))
               .add(var3.scale(Math.sin(var15) * (double)var10 * 0.9800000190734863));
            drawGroundRibbon(var0, var1, var17, var18, 0.036F, 1.0F, 0.92F, 0.36F, var8 * 0.56F);
         }
      }
   }

   public static void renderHandSpinGrippersAndLightning(Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5) {
      if (!(var5 < 18.0F) && !(var5 > 98.0F)) {
         float var6 = smoothStep(clamp((var5 - 18.0F) / 14.0F, 0.0F, 1.0F));
         float var7 = 1.0F - smoothStep(clamp((var5 - 78.0F) / 20.0F, 0.0F, 1.0F));
         float var8 = var6 * var7;
         if (!(var8 <= 0.01F)) {
            float var9 = computeOpenProgress(var5);
            float var10 = 0.03F + 1.56F * var9;
            float var11 = computeBowStrength(var5, var9) * 0.42F;
            Vec3 var12 = var2.add(var3.scale(0.63));
            float var13 = 0.36F + 0.4F * smoothStep(clamp((var5 - 34.0F) / 22.0F, 0.0F, 1.0F));

            for (byte var14 = -1; var14 <= 1; var14 += 2) {
               Vec3 var15 = var12.add(var4.scale((double)((var10 + var11 * 0.55F) * (float)var14))).add(0.0, 1.46, 0.0);
               drawVerticalSpinRing(var0, var1, var15, var4, var3, var13, 0.062F, 20, var5 * 0.26F * (float)var14, 1.0F, 0.93F, 0.44F, var8 * 0.9F);
               drawVerticalSpinRing(
                  var0,
                  var1,
                  var15.add(var3.scale(0.03)),
                  var4,
                  var3,
                  var13 * 0.68F,
                  0.046F,
                  16,
                  -var5 * 0.36F * (float)var14,
                  1.0F,
                  0.65F,
                  0.72F,
                  var8 * 0.84F
               );
            }

            if (var5 >= 28.0F && var5 <= 84.0F) {
               float var20 = smoothStep(clamp((var5 - 28.0F) / 8.0F, 0.0F, 1.0F)) * (1.0F - smoothStep(clamp((var5 - 64.0F) / 18.0F, 0.0F, 1.0F)));
               if (var20 > 0.01F) {
                  int var21 = (int)(var5 * 3.0F);

                  for (int var16 = 0; var16 < 10; var16++) {
                     float var17 = 0.2F + (float)var16 * 0.36F;
                     float var18 = var10 * 1.95F + 0.24F;
                     boolean var19 = var16 % 2 == 0;
                     drawLightningArc(
                        var0,
                        var1,
                        var12.add(0.0, (double)var17, 0.0),
                        var4,
                        var3,
                        var18,
                        var21 + var16 * 17,
                        1.0F,
                        var19 ? 0.99F : 0.9F,
                        var19 ? 0.88F : 0.32F,
                        var20 * 0.92F
                     );
                  }
               }
            }
         }
      }
   }

   public static void renderOpeningShockwaveAndShards(Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5) {
      Vec3 var6 = var2.add(var3.scale(0.62));
      float var7 = computeOpenProgress(var5);
      if (var5 >= 28.0F && var5 <= 92.0F) {
         float var8 = smoothStep(clamp((var5 - 28.0F) / 10.0F, 0.0F, 1.0F));
         float var9 = 1.0F - smoothStep(clamp((var5 - 70.0F) / 22.0F, 0.0F, 1.0F));
         float var10 = var8 * var9;
         if (var10 > 0.01F) {
            float var11 = 0.05F + 1.18F * var7;
            float var12 = 1.42F;
            float var13 = 1.45F + 0.9F * var7;
            Vec3 var14 = var6.add(0.0, (double)(var12 + var13), 0.0);
            Vec3 var15 = var6.add(0.0, (double)(var12 - var13), 0.0);
            Vec3 var16 = var6.add(var4.scale((double)(-var11))).add(0.0, (double)var12, 0.0);
            Vec3 var17 = var6.add(var4.scale((double)var11)).add(0.0, (double)var12, 0.0);
            quadDoubleSidedGradient(
               var0,
               var1,
               var14,
               var17,
               var15,
               var16,
               1.0F,
               0.96F,
               0.65F,
               var10 * 0.38F,
               1.0F,
               0.99F,
               0.88F,
               var10 * 0.82F,
               1.0F,
               0.96F,
               0.65F,
               var10 * 0.38F,
               1.0F,
               0.99F,
               0.88F,
               var10 * 0.82F
            );
            float var18 = 0.045F + 0.095F * (1.0F - clamp(var7, 0.0F, 1.0F));
            Vec3 var19 = var6.add(var4.scale((double)(-var18))).add(0.0, (double)(var12 - 1.25F), 0.0);
            Vec3 var20 = var6.add(var4.scale((double)var18)).add(0.0, (double)(var12 - 1.25F), 0.0);
            Vec3 var21 = var6.add(var4.scale((double)var18)).add(0.0, (double)(var12 + 1.25F), 0.0);
            Vec3 var22 = var6.add(var4.scale((double)(-var18))).add(0.0, (double)(var12 + 1.25F), 0.0);
            quadDoubleSided(var0, var1, var19, var20, var21, var22, 1.0F, 0.99F, 0.9F, var10 * 0.94F);
         }
      }

      if (var5 >= 56.0F && var5 <= 96.0F) {
         float var29 = clamp((var5 - 56.0F) / 40.0F, 0.0F, 1.0F);
         float var30 = smoothStep(clamp(var29 / 0.18F, 0.0F, 1.0F)) * (1.0F - smoothStep(clamp((var29 - 0.22F) / 0.78F, 0.0F, 1.0F)));
         if (var30 > 0.01F) {
            Vec3 var31 = var6.add(0.0, 1.38, 0.0).add(var3.scale(0.12));
            float var32 = 0.35F + 4.4F * (float)Math.pow((double)var29, 0.7);
            float var33 = 0.22F + 2.85F * (float)Math.pow((double)var29, 0.85);
            drawVerticalSpinRing(var0, var1, var31, var4, var3, var32, 0.18F * (1.0F - 0.5F * var29), 32, var5 * 0.12F, 1.0F, 0.92F, 0.38F, var30 * 0.88F);
            drawVerticalSpinRing(
               var0,
               var1,
               var31.add(var3.scale(0.05)),
               var4,
               var3,
               var33,
               0.11F * (1.0F - 0.5F * var29),
               28,
               -var5 * 0.16F,
               1.0F,
               0.99F,
               0.86F,
               var30 * 0.9F
            );
            byte var34 = 24;

            for (int var35 = 0; var35 < var34; var35++) {
               double var36 = 6.283185307179586 * (double)var35 / (double)var34 + (var35 % 2 == 0 ? 0.08 : -0.06);
               float var37 = (float)Math.cos(var36);
               float var38 = (float)Math.sin(var36);
               Vec3 var39 = var4.scale((double)var37).add(0.0, (double)var38, 0.0);
               Vec3 var40 = var4.scale((double)(-var38)).add(0.0, (double)var37, 0.0);
               float var41 = 0.28F + 1.85F * var29;
               float var42 = var41 + 0.95F + 1.35F * (1.0F - var29);
               float var23 = (0.04F + 0.028F * (float)(var35 % 3 == 0 ? 1 : 0)) * (1.0F - 0.6F * var29);
               Vec3 var24 = var31.add(var39.scale((double)var41)).subtract(var40.scale((double)var23));
               Vec3 var25 = var31.add(var39.scale((double)var41)).add(var40.scale((double)var23));
               Vec3 var26 = var31.add(var39.scale((double)var42)).add(var40.scale((double)(var23 * 0.1F)));
               Vec3 var27 = var31.add(var39.scale((double)var42)).subtract(var40.scale((double)(var23 * 0.1F)));
               boolean var28 = var35 % 2 == 0;
               quadDoubleSidedGradient(
                  var0,
                  var1,
                  var24,
                  var25,
                  var26,
                  var27,
                  1.0F,
                  var28 ? 0.99F : 0.9F,
                  var28 ? 0.8F : 0.28F,
                  var30 * 0.9F,
                  1.0F,
                  var28 ? 0.99F : 0.9F,
                  var28 ? 0.8F : 0.28F,
                  var30 * 0.9F,
                  1.0F,
                  0.92F,
                  0.36F,
                  0.0F,
                  1.0F,
                  0.92F,
                  0.36F,
                  0.0F
               );
            }
         }
      }
   }

   public static void renderCurtainBackdrop(
      Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, int var5, float var6, float var7, float var8, float var9
   ) {
   }

   public static void drawVerticalRay(
      Matrix4f var0,
      VertexConsumer var1,
      Vec3 var2,
      Vec3 var3,
      Vec3 var4,
      float var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12,
      int var13,
      float var14,
      float[] var15
   ) {
      if (!(var11 <= 0.008F)) {
         Vec3 var16 = var2.add(var4.scale((double)var6)).add(0.0, (double)var14, 0.0);
         float var17 = 0.82F + 0.18F * (float)Math.sin((double)(var12 * 0.45F + (float)var13 * 1.7F));
         float var18 = var15[var15.length - 1];

         for (int var19 = 0; var19 < var15.length - 1; var19++) {
            float var20 = var15[var19];
            float var21 = var15[var19 + 1];
            float var22 = verticalEnvelope(var20, var18);
            float var23 = verticalEnvelope(var21, var18);
            float var24 = 1.0F + 0.26F * handBell(var20) * Math.min(1.0F, Math.abs(var5) * 2.5F);
            float var25 = 1.0F + 0.26F * handBell(var21) * Math.min(1.0F, Math.abs(var5) * 2.5F);
            float var26 = var5 * handBell(var20);
            float var27 = var5 * handBell(var21);
            float var28 = var7 * (0.72F + 0.28F * var22);
            float var29 = var7 * (0.72F + 0.28F * var23);
            Vec3 var30 = var16.add(var3.scale((double)var26)).add(0.0, (double)var20, 0.0);
            Vec3 var31 = var16.add(var3.scale((double)var27)).add(0.0, (double)var21, 0.0);
            Vec3 var32 = var30.subtract(var3.scale((double)var28));
            Vec3 var33 = var30.add(var3.scale((double)var28));
            Vec3 var34 = var31.add(var3.scale((double)var29));
            Vec3 var35 = var31.subtract(var3.scale((double)var29));
            float var36 = clamp(var11 * var22 * var24 * var17, 0.0F, 1.0F);
            float var37 = clamp(var11 * var23 * var25 * var17, 0.0F, 1.0F);
            quadDoubleSidedGradient(
               var0, var1, var32, var33, var34, var35, var8, var9, var10, var36, var8, var9, var10, var36, var8, var9, var10, var37, var8, var9, var10, var37
            );
         }
      }
   }

   public static void drawHorizontalRing(
      Matrix4f var0,
      VertexConsumer var1,
      Vec3 var2,
      Vec3 var3,
      Vec3 var4,
      float var5,
      float var6,
      int var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12
   ) {
      if (!(var12 <= 0.008F) && !(var5 <= var6)) {
         float var13 = var5 - var6 * 0.5F;
         float var14 = var5 + var6 * 0.5F;

         for (int var15 = 0; var15 < var7; var15++) {
            double var16 = (double)var8 + 6.283185307179586 * (double)var15 / (double)var7;
            double var18 = (double)var8 + 6.283185307179586 * (double)(var15 + 1) / (double)var7;
            Vec3 var20 = var3.scale(Math.cos(var16)).add(var4.scale(Math.sin(var16)));
            Vec3 var21 = var3.scale(Math.cos(var18)).add(var4.scale(Math.sin(var18)));
            Vec3 var22 = var2.add(var20.scale((double)var13));
            Vec3 var23 = var2.add(var20.scale((double)var14));
            Vec3 var24 = var2.add(var21.scale((double)var14));
            Vec3 var25 = var2.add(var21.scale((double)var13));
            quadDoubleSided(var0, var1, var22, var23, var24, var25, var9, var10, var11, var12);
         }
      }
   }

   public static void drawVerticalSpinRing(
      Matrix4f var0,
      VertexConsumer var1,
      Vec3 var2,
      Vec3 var3,
      Vec3 var4,
      float var5,
      float var6,
      int var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12
   ) {
      if (!(var12 <= 0.008F) && !(var5 <= var6 * 0.5F)) {
         float var13 = Math.max(0.02F, var5 - var6 * 0.5F);
         float var14 = var5 + var6 * 0.5F;

         for (int var15 = 0; var15 < var7; var15++) {
            double var16 = (double)var8 + 6.283185307179586 * (double)var15 / (double)var7;
            double var18 = (double)var8 + 6.283185307179586 * (double)(var15 + 1) / (double)var7;
            Vec3 var20 = var3.scale(Math.cos(var16)).add(0.0, Math.sin(var16), 0.0);
            Vec3 var21 = var3.scale(Math.cos(var18)).add(0.0, Math.sin(var18), 0.0);
            Vec3 var22 = var2.add(var20.scale((double)var13));
            Vec3 var23 = var2.add(var20.scale((double)var14));
            Vec3 var24 = var2.add(var21.scale((double)var14));
            Vec3 var25 = var2.add(var21.scale((double)var13));
            quadDoubleSided(var0, var1, var22, var23, var24, var25, var9, var10, var11, var12);
         }
      }
   }

   public static void drawGroundRibbon(Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, float var4, float var5, float var6, float var7, float var8) {
      Vec3 var9 = horizontalUnit(var3.subtract(var2), new Vec3(1.0, 0.0, 0.0));
      Vec3 var10 = new Vec3(-var9.z, 0.0, var9.x).scale((double)var4);
      quadDoubleSided(var0, var1, var2.subtract(var10), var2.add(var10), var3.add(var10), var3.subtract(var10), var5, var6, var7, var8);
   }

   public static void drawLightningArc(
      Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5, int var6, float var7, float var8, float var9, float var10
   ) {
      byte var11 = 6;
      Vec3 var12 = var2.add(var3.scale((double)(-var5 * 0.5F)));

      for (int var13 = 1; var13 <= var11; var13++) {
         float var14 = (float)var13 / (float)var11;
         float var15 = (-0.5F + var14) * var5;
         float var16 = var13 == var11 ? 0.0F : (float)Math.sin((double)((float)var6 * 3.7F + (float)var13 * 5.3F)) * 0.18F;
         float var17 = var13 == var11 ? 0.0F : (float)Math.cos((double)((float)var6 * 2.9F + (float)var13 * 4.1F)) * 0.14F;
         Vec3 var18 = var2.add(var3.scale((double)var15)).add(var4.scale((double)var17)).add(0.0, (double)var16, 0.0);
         float var19 = 0.024F * (1.0F - 0.35F * Math.abs(var14 - 0.5F) * 2.0F);
         Vec3 var20 = var12.add(0.0, (double)(-var19), 0.0);
         Vec3 var21 = var12.add(0.0, (double)var19, 0.0);
         Vec3 var22 = var18.add(0.0, (double)var19, 0.0);
         Vec3 var23 = var18.add(0.0, (double)(-var19), 0.0);
         quadDoubleSided(var0, var1, var20, var21, var22, var23, var7, var8, var9, var10);
         var12 = var18;
      }
   }

   public static void drawDiamond(
      Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, float var5, float var6, float var7, float var8, float var9, float var10
   ) {
      if (!(var10 <= 0.008F)) {
         Vec3 var11 = var2.add(0.0, (double)var6, 0.0);
         Vec3 var12 = var2.add(0.0, (double)(-var6), 0.0);
         Vec3 var13 = var2.subtract(var3.scale((double)var5));
         Vec3 var14 = var2.add(var3.scale((double)var5));
         quadDoubleSided(var0, var1, var11, var14, var12, var13, var7, var8, var9, var10);
      }
   }

   public static float computeOpenProgress(float var0) {
      if (!(var0 > 25.666666F)) {
         return 0.0F;
      } else if (!(var0 < 51.57895F)) {
         return 1.0F;
      } else {
         float var1;
         if (!(var0 > 28.0F)) {
            var1 = 24.0F + (var0 - 14.0F) * 1.7142857F;
         } else {
            var1 = 48.0F + (var0 - 28.0F) * 1.3571428F;
         }

         return smoothStep(clamp((var1 - 44.0F) / 36.0F, 0.0F, 1.0F));
      }
   }

   public static float computeBowStrength(float var0, float var1) {
      if (var0 < 30.0F || var0 > 96.0F) {
         return 0.0F;
      } else if (var0 <= 56.0F) {
         float var4 = smoothStep(clamp((var0 - 30.0F) / 22.0F, 0.0F, 1.0F));
         float var3 = 1.0F + 0.24F * (float)Math.sin((double)((var0 - 34.0F) * 0.75F));
         return 0.88F * var4 * var3;
      } else {
         float var2 = 1.0F - smoothStep(clamp((var0 - 56.0F) / 28.0F, 0.0F, 1.0F));
         return 0.95F * var2 * Math.max(0.3F, 1.12F - 0.5F * var1);
      }
   }

   public static float handBell(float var0) {
      float var1 = (var0 - 1.38F) / 1.05F;
      return (float)Math.exp((double)(-(var1 * var1)));
   }

   public static float verticalEnvelope(float var0, float var1) {
      float var2 = smoothStep(clamp((var0 - -0.3F) / 0.68F, 0.0F, 1.0F));
      float var3 = var1 * 0.62F;
      float var4 = Math.max(0.6F, var1 - var3);
      float var5 = 1.0F - smoothStep(clamp((var0 - var3) / var4, 0.0F, 1.0F));
      return var2 * var5;
   }

   public static float smoothStep(float var0) {
      float var1 = clamp(var0, 0.0F, 1.0F);
      return var1 * var1 * (3.0F - 2.0F * var1);
   }

   public static float clamp(float var0, float var1, float var2) {
      return var0 < var1 ? var1 : (var0 > var2 ? var2 : var0);
   }

   public static Vec3 horizontalUnit(Vec3 var0, Vec3 var1) {
      if (var0 != null) {
         Vec3 var2 = new Vec3(var0.x, 0.0, var0.z);
         if (var2.lengthSqr() > 1.0E-6) {
            return var2.normalize();
         }
      }

      return var1;
   }

   public static void quadDoubleSided(
      Matrix4f var0, VertexConsumer var1, Vec3 var2, Vec3 var3, Vec3 var4, Vec3 var5, float var6, float var7, float var8, float var9
   ) {
      quad(var0, var1, var2, var3, var4, var5, var6, var7, var8, var9, var6, var7, var8, var9, var6, var7, var8, var9, var6, var7, var8, var9);
      quad(var0, var1, var5, var4, var3, var2, var6, var7, var8, var9, var6, var7, var8, var9, var6, var7, var8, var9, var6, var7, var8, var9);
   }

   public static void quadDoubleSidedGradient(
      Matrix4f var0,
      VertexConsumer var1,
      Vec3 var2,
      Vec3 var3,
      Vec3 var4,
      Vec3 var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12,
      float var13,
      float var14,
      float var15,
      float var16,
      float var17,
      float var18,
      float var19,
      float var20,
      float var21
   ) {
      quad(var0, var1, var2, var3, var4, var5, var6, var7, var8, var9, var10, var11, var12, var13, var14, var15, var16, var17, var18, var19, var20, var21);
      quad(var0, var1, var5, var4, var3, var2, var18, var19, var20, var21, var14, var15, var16, var17, var10, var11, var12, var13, var6, var7, var8, var9);
   }

   public static void quad(
      Matrix4f var0,
      VertexConsumer var1,
      Vec3 var2,
      Vec3 var3,
      Vec3 var4,
      Vec3 var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12,
      float var13,
      float var14,
      float var15,
      float var16,
      float var17,
      float var18,
      float var19,
      float var20,
      float var21
   ) {
      vertex(var0, var1, var2, var6, var7, var8, var9);
      vertex(var0, var1, var3, var10, var11, var12, var13);
      vertex(var0, var1, var4, var14, var15, var16, var17);
      vertex(var0, var1, var5, var18, var19, var20, var21);
   }

   public static void vertex(Matrix4f var0, VertexConsumer var1, Vec3 var2, float var3, float var4, float var5, float var6) {
      var1.vertex(var0, (float)var2.x, (float)var2.y, (float)var2.z).color(var3, var4, var5, var6).endVertex();
   }

   private static void renderWorldNaniKanjis(
      PoseStack poseStack,
      BufferSource bufferSource,
      Camera camera,
      TuskLoveTrainRaysVfx.ActiveRaySequence seq,
      Entity victimEntity,
      float rawAge,
      boolean includeWorldSpeechBanner
   ) {
      Font font = Minecraft.getInstance().font;
      if (font != null && seq.victimPos != null) {
         double eyeHeight = victimEntity != null ? Math.max(0.55, (double)victimEntity.getEyeHeight()) : 1.62;
         double halfSpan = Math.max(0.42, (victimEntity != null ? (double)victimEntity.getBbWidth() : 0.6) * 0.72 + 0.14);
         Vec3 headBase = seq.victimPos.add(0.0, eyeHeight, 0.0).add(seq.forward.scale(0.10));

         drawWorldBillboardGlyph(poseStack, bufferSource, camera, font, "ゴ", headBase.subtract(seq.right.scale(halfSpan)).add(0.0, 0.24, 0.0), 0.022F, rawAge, 0.0F, 0xFFE040FB, 0xFF1A0029);
         drawWorldBillboardGlyph(poseStack, bufferSource, camera, font, "ゴ", headBase.subtract(seq.right.scale(halfSpan + 0.10)).add(0.0, -0.08, 0.0), 0.020F, rawAge, 1.5F, 0xFFFF4081, 0xFF1A0029);
         drawWorldBillboardGlyph(poseStack, bufferSource, camera, font, "何!?", headBase.add(seq.right.scale(halfSpan + 0.04)).add(0.0, 0.26, 0.0), 0.021F, rawAge, 0.8F, 0xFFFFEB3B, 0xFFB71C1C);
         drawWorldBillboardGlyph(poseStack, bufferSource, camera, font, "ド", headBase.add(seq.right.scale(halfSpan + 0.12)).add(0.0, -0.06, 0.0), 0.020F, rawAge, 2.3F, 0xFFFF5252, 0xFF1A0000);

         if (includeWorldSpeechBanner) {
            drawWorldBillboardGlyph(poseStack, bufferSource, camera, font, "¡¡NANII!!", headBase.add(0.0, 0.56, 0.0), 0.024F, rawAge, 0.4F, 0xFFFFEB3B, 0xFF000000);
         }
      }
   }

   private static void drawWorldBillboardGlyph(
      PoseStack poseStack,
      BufferSource bufferSource,
      Camera camera,
      Font font,
      String text,
      Vec3 worldPos,
      float baseScale,
      float age,
      float phase,
      int mainColor,
      int outlineColor
   ) {
      double jx = Math.sin((double)(age * 3.9F + phase)) * 0.022;
      double jy = Math.cos((double)(age * 4.4F + phase * 1.3F)) * 0.018 + (double)((age - 67.0F) * 0.0025F);
      poseStack.pushPose();
      poseStack.translate(worldPos.x + jx, worldPos.y + jy, worldPos.z);
      poseStack.mulPose(camera.rotation());
      poseStack.scale(-baseScale, -baseScale, baseScale);
      float x = -(float)font.width(text) * 0.5F;
      poseStack.pushPose();
      poseStack.translate(0.0, 0.0, -0.04);
      font.drawInBatch(text, x + 1.0F, 1.0F, outlineColor, false, poseStack.last().pose(), bufferSource, DisplayMode.NORMAL, 0, 15728880);
      poseStack.popPose();
      font.drawInBatch(text, x, 0.0F, mainColor, false, poseStack.last().pose(), bufferSource, DisplayMode.NORMAL, 0, 15728880);
      poseStack.popPose();
   }

   public static Vec3 computePrologueNailStart(LivingEntity owner, Vec3 holePos, Vec3 forward, float partialTick) {
      if (owner instanceof AbstractClientPlayer clientPlayer) {
         TuskAct1PalmAnchor.Palms palms = TuskAct1PalmAnchor.getFresh(clientPlayer);
         if (palms != null && palms.right() != null && palms.right().distanceToSqr(owner.position()) <= 9.0) {
            Vec3 barrierPos = holePos.add(forward.scale(0.50)).add(0.0, 1.08, 0.0);
            Vec3 aimDir = barrierPos.subtract(palms.right());
            if (aimDir.lengthSqr() > 1.0E-6) {
               return palms.right().add(aimDir.normalize().scale(0.14));
            }

            return palms.right();
         }
      }

      float p = Mth.clamp(partialTick, 0.0F, 1.0F);
      Vec3 ownerPos = owner == null
         ? holePos.subtract(forward.scale(4.0))
         : new Vec3(Mth.lerp((double)p, owner.xOld, owner.getX()), Mth.lerp((double)p, owner.yOld, owner.getY()), Mth.lerp((double)p, owner.zOld, owner.getZ()));
      Vec3 barrierPos = holePos.add(forward.scale(0.50)).add(0.0, 1.08, 0.0);
      Vec3 shoulderApprox = ownerPos.add(0.0, 0.82, 0.0);
      Vec3 toBarrier = barrierPos.subtract(shoulderApprox);
      Vec3 aimDir = toBarrier.lengthSqr() > 1.0E-6 ? toBarrier.normalize() : forward;
      Vec3 horiz = horizontalUnit(aimDir, forward);
      Vec3 playerRight = new Vec3(-horiz.z, 0.0, horiz.x);
      return ownerPos.add(playerRight.scale(0.24)).add(0.0, 0.82, 0.0).add(aimDir.scale(0.68));
   }

   public static Vec3 computePrologueBarrierTarget(Vec3 holePos, Vec3 forward) {
      return holePos.add(forward.scale(0.50)).add(0.0, 1.08, 0.0);
   }

   public static Vec3 computePrologueNailPos(Vec3 startPos, Vec3 holePos, Vec3 forward, float rawAge) {
      Vec3 barrierPos = computePrologueBarrierTarget(holePos, forward);
      float fireTick = (float)TuskCombatHandler.ACT4_V_HIT_INTRO_FIRE_TICK;
      float impactTick = (float)TuskCombatHandler.ACT4_V_HIT_INTRO_NAIL_IMPACT_TICK;
      if (rawAge <= fireTick) {
         return startPos;
      } else if (rawAge < impactTick - 2.0F) {
         float t = clamp((rawAge - fireTick) / Math.max(1.0F, impactTick - 2.0F - fireTick), 0.0F, 1.0F);
         float eased = 0.35F * t + 0.65F * t * t;
         double arcLift = Math.sin((double)t * Math.PI) * 0.08;
         return startPos.lerp(barrierPos, (double)eased).add(0.0, arcLift, 0.0);
      } else {
         float drillT = clamp((rawAge - (impactTick - 2.0F)) / 2.5F, 0.0F, 1.0F);
         Vec3 groundTarget = holePos.add(0.0, 0.06, 0.0);
         return barrierPos.lerp(groundTarget, (double)smoothStep(drillT));
      }
   }

   private static void renderPrologueGoldenNailAndHoleVfx(
      Matrix4f pose, VertexConsumer consumer, ClientLevel level, TuskLoveTrainRaysVfx.ActiveRaySequence seq, float partialTick, float rawAge
   ) {
      Entity ownerEntity = level.getEntity(seq.ownerId);
      LivingEntity owner = ownerEntity instanceof LivingEntity living ? living : null;
      Vec3 holePos = seq.anchorPos;
      Vec3 forward = seq.forward;
      Vec3 right = seq.right;
      Vec3 startPos = computePrologueNailStart(owner, holePos, forward, partialTick);
      Vec3 barrierPos = computePrologueBarrierTarget(holePos, forward);
      Vec3 groundTarget = holePos.add(0.0, 0.06, 0.0);
      float fireTick = (float)TuskCombatHandler.ACT4_V_HIT_INTRO_FIRE_TICK;
      float impactTick = (float)TuskCombatHandler.ACT4_V_HIT_INTRO_NAIL_IMPACT_TICK;

      // 0. Atmospheric wind-blown streaks & glowing moonlight/cyan-gold motes sweeping past Johnny during his dramatic close-up
      renderPlayerCloseupWindAndMoonlightVfx(pose, consumer, owner, holePos, forward, partialTick, rawAge);

      // 1. 3D Faceted Golden Nail + Spinning Gyro Rings (Charging at fingertip 0..18, Flying 18..36.5)
      if (rawAge <= impactTick + 1.0F) {
         Vec3 nailPos = computePrologueNailPos(startPos, holePos, forward, rawAge);
         Vec3 aimTarget = rawAge < impactTick - 2.0F ? barrierPos : groundTarget;
         Vec3 dir = aimTarget.subtract(nailPos);
         if (dir.lengthSqr() <= 1.0E-6) {
            dir = barrierPos.subtract(startPos);
         }

         dir = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : forward;
         Vec3 upRef = Math.abs(dir.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
         Vec3 nailRight = dir.cross(upRef).normalize();
         Vec3 nailUp = nailRight.cross(dir).normalize();

         float playerIntroStart = (float)TuskCombatHandler.ACT4_V_HIT_PLAYER_INTRO_START_TICK;
         float playerLocalAge = Math.max(0.0F, rawAge - playerIntroStart);
         float chargeScale = rawAge < fireTick ? 0.55F + 0.45F * smoothStep(playerLocalAge / 28.0F) : 1.0F;
         float length = (rawAge < fireTick ? 0.25F : 0.36F) * chargeScale;
         float halfRadius = (rawAge < fireTick ? 0.044F : 0.056F) * chargeScale;
         float spinAngle = rawAge * (rawAge < fireTick ? 0.52F : 1.25F);
         render3DGoldenNailMesh(pose, consumer, nailPos, dir, nailRight, nailUp, length, halfRadius, spinAngle);

         // Orbiting Golden Spin Gyro Rings around nail tip
         for (int ring = 0; ring < 3; ring++) {
            float radius = (rawAge < fireTick ? 0.13F : 0.19F) + 0.042F * (float)ring;
            float ringAlpha = (rawAge < fireTick ? 0.65F + 0.25F * chargeScale : 0.92F) - 0.14F * (float)ring;
            float tiltAngle = spinAngle * (0.45F + 0.12F * (float)ring) + (float)ring * 1.0472F;
            Vec3 rAxisA = nailRight.scale(Math.cos((double)tiltAngle)).add(nailUp.scale(Math.sin((double)tiltAngle)));
            Vec3 rAxisB = nailRight.scale(-Math.sin((double)tiltAngle)).add(nailUp.scale(Math.cos((double)tiltAngle)));
            Vec3 ringCenter = nailPos.add(dir.scale(0.04));
            drawHorizontalRing(pose, consumer, ringCenter, rAxisA, dir.lerp(rAxisB, 0.65).normalize(), radius, 0.022F, 18, tiltAngle, 1.0F, 0.91F - 0.06F * (float)ring, 0.28F, ringAlpha);
         }

         // Charging Golden Spiral Arcs at the pointing finger
         if (rawAge < fireTick + 4.0F) {
            float muzzleAlpha = rawAge < fireTick ? smoothStep(playerLocalAge / 6.0F) * 0.85F : (1.0F - smoothStep((rawAge - fireTick) / 4.0F)) * 0.95F;
            drawHorizontalRing(pose, consumer, startPos, nailRight, nailUp, 0.14F + (rawAge >= fireTick ? (rawAge - fireTick) * 0.12F : 0.0F), 0.024F, 20, rawAge * 0.45F, 1.0F, 0.95F, 0.55F, muzzleAlpha);
         }
      }

      // 2. Muzzle Shockwave & Triple Golden Helix Trail Behind the Nail (18..42)
      if (rawAge >= fireTick && rawAge <= impactTick + 6.0F) {
         Vec3 flightEnd = rawAge < impactTick - 2.0F ? computePrologueNailPos(startPos, holePos, forward, rawAge) : barrierPos;
         Vec3 span = flightEnd.subtract(startPos);
         double dist = span.length();
         if (dist > 0.08) {
            Vec3 flightDir = span.scale(1.0 / dist);
            Vec3 upRef = Math.abs(flightDir.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
            Vec3 fRight = flightDir.cross(upRef).normalize();
            Vec3 fUp = fRight.cross(flightDir).normalize();
            float trailFade = rawAge <= impactTick ? 1.0F : 1.0F - smoothStep((rawAge - impactTick) / 6.0F);
            int segs = Math.max(16, Math.min(48, (int)(dist * 6.5)));
            float scroll = (rawAge - fireTick) * 1.15F;

            // Core glowing golden beam
            for (int s = 0; s < segs; s++) {
               float t0 = (float)s / (float)segs;
               float t1 = (float)(s + 1) / (float)segs;
               Vec3 p0 = startPos.lerp(flightEnd, (double)t0);
               Vec3 p1 = startPos.lerp(flightEnd, (double)t1);
               float w = 0.032F * (0.35F + 0.65F * t1);
               float segA = trailFade * (0.35F + 0.60F * t1);
               quadDoubleSided(pose, consumer, p0.subtract(fUp.scale((double)w)), p1.subtract(fUp.scale((double)w)), p1.add(fUp.scale((double)w)), p0.add(fUp.scale((double)w)), 1.0F, 0.96F, 0.62F, segA);
               quadDoubleSided(pose, consumer, p0.subtract(fRight.scale((double)w)), p1.subtract(fRight.scale((double)w)), p1.add(fRight.scale((double)w)), p0.add(fRight.scale((double)w)), 1.0F, 0.96F, 0.62F, segA * 0.85F);
            }

            // 3 orbiting golden helix strands
            for (int strand = 0; strand < 3; strand++) {
               double phaseOff = (double)strand * (Math.PI * 2.0 / 3.0);
               for (int s = 0; s < segs; s++) {
                  float t0 = (float)s / (float)segs;
                  float t1 = (float)(s + 1) / (float)segs;
                  double d0 = dist * (double)t0;
                  double d1 = dist * (double)t1;
                  float env0 = (float)Math.sin((double)t0 * Math.PI);
                  float env1 = (float)Math.sin((double)t1 * Math.PI);
                  float r0 = 0.045F + 0.14F * env0;
                  float r1 = 0.045F + 0.14F * env1;
                  double a0 = d0 * 2.85 - (double)scroll + phaseOff;
                  double a1 = d1 * 2.85 - (double)scroll + phaseOff;
                  Vec3 q0 = startPos.add(flightDir.scale(d0)).add(fRight.scale(Math.cos(a0) * (double)r0)).add(fUp.scale(Math.sin(a0) * (double)r0));
                  Vec3 q1 = startPos.add(flightDir.scale(d1)).add(fRight.scale(Math.cos(a1) * (double)r1)).add(fUp.scale(Math.sin(a1) * (double)r1));
                  float rw = 0.022F + 0.012F * env0;
                  float ra = trailFade * (0.35F + 0.55F * env0);
                  float g = strand == 0 ? 0.92F : (strand == 1 ? 0.82F : 0.72F);
                  float b = strand == 0 ? 0.44F : (strand == 1 ? 0.20F : 0.10F);
                  quadDoubleSided(pose, consumer, q0.subtract(fUp.scale((double)rw)), q1.subtract(fUp.scale((double)rw)), q1.add(fUp.scale((double)rw)), q0.add(fUp.scale((double)rw)), 1.0F, g, b, ra);
               }
            }
         }
      }

      // 3. Golden Prison Impact Shockwave Rings (33.5..43)
      if (rawAge >= impactTick - 2.5F && rawAge <= impactTick + 7.0F) {
         float impT = clamp((rawAge - (impactTick - 2.5F)) / 9.5F, 0.0F, 1.0F);
         float impAlpha = smoothStep(clamp(impT / 0.18F, 0.0F, 1.0F)) * (1.0F - smoothStep(clamp((impT - 0.25F) / 0.75F, 0.0F, 1.0F)));
         if (impAlpha > 0.01F) {
            drawVerticalSpinRing(pose, consumer, barrierPos, right, forward, 0.20F + 2.15F * impT, 0.075F * (1.0F - 0.4F * impT), 24, rawAge * 0.24F, 1.0F, 0.94F, 0.44F, impAlpha * 0.92F);
            drawVerticalSpinRing(pose, consumer, barrierPos, right, forward, 0.12F + 1.35F * impT, 0.048F, 20, -rawAge * 0.30F, 1.0F, 0.98F, 0.78F, impAlpha * 0.85F);
         }
      }

      // 4. Ground Hole Opening & Tusk Rising Golden Vortex (64..84)
      float emergenceTick = (float)TuskCombatHandler.ACT4_V_HIT_EMERGENCE_START_TICK;
      if (rawAge >= impactTick && rawAge <= emergenceTick + 8.0F) {
         float holeT = clamp((rawAge - impactTick) / Math.max(1.0F, emergenceTick - impactTick + 8.0F), 0.0F, 1.0F);
         float holeEnv = smoothStep(clamp((rawAge - impactTick) / 3.0F, 0.0F, 1.0F)) * (1.0F - smoothStep(clamp((rawAge - emergenceTick) / 8.0F, 0.0F, 1.0F)));
         if (holeEnv > 0.01F) {
            Vec3 groundBase = holePos.add(0.0, 0.05, 0.0);
            drawHorizontalRing(pose, consumer, groundBase, right, forward, 0.35F + 1.75F * holeT, 0.085F * (1.0F - 0.3F * holeT), 28, rawAge * 0.16F, 1.0F, 0.88F, 0.24F, holeEnv * 0.88F);
            drawHorizontalRing(pose, consumer, groundBase.add(0.0, 0.03, 0.0), right, forward, 0.20F + 1.05F * holeT, 0.055F, 24, -rawAge * 0.24F, 1.0F, 0.96F, 0.56F, holeEnv * 0.82F);

            for (int r = 0; r < 8; r++) {
               double ang = (double)r * (Math.PI * 2.0 / 8.0) + (double)rawAge * 0.22;
               double rad = 0.42 + 0.55 * (1.0 - (double)holeT);
               Vec3 rStart = groundBase.add(right.scale(Math.cos(ang) * rad)).add(forward.scale(Math.sin(ang) * rad));
               Vec3 rEnd = rStart.add(0.0, 0.95 + 0.85 * (double)holeT, 0.0);
               Vec3 side = right.scale(-Math.sin(ang) * 0.032).add(forward.scale(Math.cos(ang) * 0.032));
               quadDoubleSidedGradient(
                  pose, consumer, rStart.subtract(side), rStart.add(side), rEnd.add(side.scale(0.2)), rEnd.subtract(side.scale(0.2)),
                  1.0F, 0.92F, 0.36F, holeEnv * 0.85F, 1.0F, 0.92F, 0.36F, holeEnv * 0.85F,
                  1.0F, 0.98F, 0.72F, 0.0F, 1.0F, 0.98F, 0.72F, 0.0F
               );
            }
         }
      }
   }

   private static void renderPlayerCloseupWindAndMoonlightVfx(
      Matrix4f pose, VertexConsumer consumer, LivingEntity owner, Vec3 holePos, Vec3 forward, float partialTick, float rawAge
   ) {
      float startTick = (float)TuskCombatHandler.ACT4_V_HIT_PLAYER_INTRO_START_TICK;
      float fireTick = (float)TuskCombatHandler.ACT4_V_HIT_INTRO_FIRE_TICK;
      if (owner == null || rawAge < startTick || rawAge > fireTick + 6.0F) {
         return;
      }

      float p = Mth.clamp(partialTick, 0.0F, 1.0F);
      Vec3 ownerPos = new Vec3(
         Mth.lerp((double)p, owner.xOld, owner.getX()),
         Mth.lerp((double)p, owner.yOld, owner.getY()),
         Mth.lerp((double)p, owner.zOld, owner.getZ())
      );
      Vec3 barrierPos = computePrologueBarrierTarget(holePos, forward);
      Vec3 aimHoriz = horizontalUnit(barrierPos.subtract(ownerPos), forward);
      Vec3 windDir = new Vec3(aimHoriz.z, 0.0, -aimHoriz.x);
      Vec3 up = new Vec3(0.0, 1.0, 0.0);

      float fadeIn = smoothStep(clamp((rawAge - startTick) / 14.0F, 0.0F, 1.0F));
      float fadeOut = 1.0F - smoothStep(clamp((rawAge - (fireTick - 4.0F)) / 10.0F, 0.0F, 1.0F));
      float masterAlpha = fadeIn * fadeOut;
      if (masterAlpha <= 0.015F) {
         return;
      }

      Vec3 headCenter = ownerPos.add(0.0, 0.96, 0.0);

      // 14 flowing curved 3D wind ribbons sweeping past Johnny's shoulders and face
      for (int i = 0; i < 14; i++) {
         float lanePhase = ((rawAge * (0.042F + 0.008F * (float)(i % 3)) + (float)i * 0.21F) % 1.0F);
         double travel = (lanePhase - 0.5) * 3.4;
         double forwardOff = ((i % 5) - 2) * 0.26 + Math.sin((double)(i * 3.1F)) * 0.14;
         double yOff = -0.34 + (double)((i * 7) % 11) * 0.088;
         double ribbonLen = 0.65 + (double)(i % 3) * 0.28;
         float halfThick = 0.011F + (float)(i % 2) * 0.005F;
         float env = (float)Math.sin((double)lanePhase * Math.PI) * masterAlpha;
         if (env > 0.01F) {
            boolean cyanTint = i % 2 == 0;
            float r = cyanTint ? 0.42F : 0.86F;
            float g = cyanTint ? 0.92F : 0.94F;
            float b = 1.0F;
            Vec3 prev = null;
            for (int s = 0; s <= 4; s++) {
               float st = (float)s / 4.0F;
               double d = travel - (double)(1.0F - st) * ribbonLen;
               double waveY = Math.sin(d * 2.4 + (double)rawAge * 0.25 + (double)i) * 0.055;
               double waveZ = Math.cos(d * 1.9 + (double)i * 1.7) * 0.045;
               Vec3 cur = headCenter
                  .add(windDir.scale(d))
                  .add(aimHoriz.scale(forwardOff + waveZ))
                  .add(0.0, yOff + waveY, 0.0);
               if (prev != null) {
                  float segAlpha = env * (0.16F + 0.36F * (1.0F - Math.abs(st - 0.5F) * 1.4F));
                  Vec3 thickVec = up.scale((double)halfThick);
                  quadDoubleSided(
                     pose, consumer,
                     prev.subtract(thickVec), cur.subtract(thickVec),
                     cur.add(thickVec), prev.add(thickVec),
                     r, g, b, segAlpha
                  );
               }
               prev = cur;
            }
         }
      }

      // 26 drifting wind-blown glowing motes / sparks (moonlight silver, neon cyan, subtle gold dust)
      for (int i = 0; i < 26; i++) {
         float phase = ((rawAge * (0.032F + 0.007F * (float)(i % 4)) + (float)i * 0.137F) % 1.0F);
         double travel = (phase - 0.5) * 3.8;
         double forwardOff = ((i % 7) - 3) * 0.24 + Math.cos((double)(i * 2.3F)) * 0.12;
         double yOff = -0.45 + (double)((i * 9) % 13) * 0.085 + (double)phase * 0.16;
         float env = (float)Math.sin((double)phase * Math.PI) * masterAlpha;
         if (env > 0.01F) {
            Vec3 pCenter = headCenter
               .add(windDir.scale(travel))
               .add(aimHoriz.scale(forwardOff))
               .add(0.0, yOff + Math.sin((double)rawAge * 0.22 + (double)i) * 0.04, 0.0);
            float len = 0.038F + (float)(i % 3) * 0.016F;
            float wid = 0.012F + (float)(i % 2) * 0.005F;
            boolean goldMote = i % 5 == 0;
            float r = goldMote ? 1.0F : (i % 2 == 0 ? 0.45F : 0.90F);
            float g = goldMote ? 0.92F : (i % 2 == 0 ? 0.94F : 0.97F);
            float b = goldMote ? 0.36F : 1.0F;
            float moteA = env * (goldMote ? 0.78F : 0.68F);
            Vec3 p0 = pCenter.subtract(windDir.scale((double)len));
            Vec3 p1 = pCenter.add(up.scale((double)wid));
            Vec3 p2 = pCenter.add(windDir.scale((double)len));
            Vec3 p3 = pCenter.subtract(up.scale((double)wid));
            quadDoubleSided(pose, consumer, p0, p1, p2, p3, r, g, b, moteA);
         }
      }
   }

   private static void render3DGoldenNailMesh(
      Matrix4f pose, VertexConsumer consumer, Vec3 pos, Vec3 dir, Vec3 right, Vec3 up, float length, float halfRadius, float spinAngle
   ) {
      Vec3 tip = pos.add(dir.scale((double)(length * 0.65F)));
      Vec3 tail = pos.subtract(dir.scale((double)(length * 0.35F)));
      Vec3 shoulderCenter = pos.add(dir.scale((double)(length * 0.12F)));

      for (int i = 0; i < 4; i++) {
         double a0 = (double)spinAngle + (double)i * (Math.PI * 0.5);
         double a1 = (double)spinAngle + (double)(i + 1) * (Math.PI * 0.5);
         Vec3 outer0 = shoulderCenter.add(right.scale(Math.cos(a0) * (double)halfRadius)).add(up.scale(Math.sin(a0) * (double)halfRadius));
         Vec3 outer1 = shoulderCenter.add(right.scale(Math.cos(a1) * (double)halfRadius)).add(up.scale(Math.sin(a1) * (double)halfRadius));
         Vec3 back0 = tail.add(right.scale(Math.cos(a0) * (double)(halfRadius * 0.65F))).add(up.scale(Math.sin(a0) * (double)(halfRadius * 0.65F)));
         Vec3 back1 = tail.add(right.scale(Math.cos(a1) * (double)(halfRadius * 0.65F))).add(up.scale(Math.sin(a1) * (double)(halfRadius * 0.65F)));

         // Outer golden dart blades
         quadDoubleSided(pose, consumer, outer0, outer1, tip, tip, 1.0F, 0.92F, 0.36F, 0.96F);
         quadDoubleSided(pose, consumer, back0, back1, outer1, outer0, 1.0F, 0.82F, 0.18F, 0.90F);

         // Bright inner core cone
         Vec3 inner0 = shoulderCenter.add(right.scale(Math.cos(a0) * (double)(halfRadius * 0.55F))).add(up.scale(Math.sin(a0) * (double)(halfRadius * 0.55F)));
         Vec3 inner1 = shoulderCenter.add(right.scale(Math.cos(a1) * (double)(halfRadius * 0.55F))).add(up.scale(Math.sin(a1) * (double)(halfRadius * 0.55F)));
         quadDoubleSided(pose, consumer, inner0, inner1, tip, tip, 1.0F, 0.99F, 0.86F, 1.0F);
      }
   }

   private static void renderEnemyTimeStopIntroVfx(
      Matrix4f pose, VertexConsumer consumer, ClientLevel level, TuskLoveTrainRaysVfx.ActiveRaySequence seq, float rawAge
   ) {
      Entity victim = level.getEntity(seq.victimId);
      if (!TuskAct4VHitClientState.isTimeStopEnemyIntroVictim(victim)) {
         return;
      }

      float duration = Math.max(1.0F, (float)TuskCombatHandler.ACT4_V_HIT_PLAYER_INTRO_START_TICK);
      float snapTick = (float)TuskCombatHandler.ACT4_V_HIT_ENEMY_SNAP_TICK;
      float shatterStart = (float)TuskCombatHandler.ACT4_V_HIT_ENEMY_SHATTER_TICK;
      if (rawAge < snapTick - 0.1F) {
         return;
      }

      Vec3 center = (victim != null ? victim.position() : seq.victimPos).add(0.0, 1.08, 0.0);
      Vec3 right = seq.right;
      Vec3 forward = seq.forward;
      Vec3 up = new Vec3(0.0, 1.0, 0.0);
      float sinceSnap = Math.max(0.0F, rawAge - snapTick);

      // 1. Massive Spherical Time-Stop Shockwave Dome erupting outward on the arm snap (20..48)
      if (rawAge < shatterStart + 3.0F) {
         float domeFade = rawAge < shatterStart
            ? smoothStep(clamp(sinceSnap / 2.5F, 0.0F, 1.0F))
            : 1.0F - smoothStep(clamp((rawAge - shatterStart) / 3.0F, 0.0F, 1.0F));
         float expandT = smoothStep(clamp(sinceSnap / 13.5F, 0.0F, 1.0F));
         float domeRadius = Mth.lerp(expandT, 0.42F, 7.60F);

         if (domeFade > 0.01F) {
            // Explosive chromatic/golden wavefront shell during initial eruption (20..29)
            if (sinceSnap <= 9.0F) {
               float waveP = clamp(sinceSnap / 9.0F, 0.0F, 1.0F);
               float waveEnv = smoothStep(clamp(waveP / 0.20F, 0.0F, 1.0F)) * (1.0F - smoothStep(clamp((waveP - 0.25F) / 0.75F, 0.0F, 1.0F)));
               float waveRadius = Mth.lerp(waveP, 0.45F, 8.80F);
               drawHorizontalRing(pose, consumer, center, right, forward, waveRadius, 0.24F * (1.0F - 0.4F * waveP), 36, sinceSnap * 0.14F, 1.0F, 0.90F, 0.34F, waveEnv * 0.90F);
               drawVerticalSpinRing(pose, consumer, center, right, up, waveRadius * 0.96F, 0.20F * (1.0F - 0.4F * waveP), 32, -sinceSnap * 0.16F, 0.56F, 0.92F, 1.0F, waveEnv * 0.72F);
               drawVerticalSpinRing(pose, consumer, center, forward, up, waveRadius * 0.92F, 0.18F * (1.0F - 0.4F * waveP), 32, sinceSnap * 0.12F, 1.0F, 0.82F, 0.22F, waveEnv * 0.68F);
            }

            // Spherical dome latitude rings & meridian arcs holding the stopped dome perimeter
            float domeAlpha = domeFade * (sinceSnap < 10.0F ? 0.62F : 0.36F);
            for (int lat = -2; lat <= 2; lat++) {
               float phi = (float)lat * 0.46F;
               float ringR = domeRadius * Mth.cos(phi);
               float ringY = domeRadius * Mth.sin(phi);
               float thick = lat == 0 ? 0.085F : 0.048F;
               drawHorizontalRing(pose, consumer, center.add(0.0, (double)ringY, 0.0), right, forward, ringR, thick, 32, (float)lat * 0.35F, 1.0F, lat == 0 ? 0.88F : 0.80F, lat == 0 ? 0.32F : 0.22F, domeAlpha);
            }
            for (int lon = 0; lon < 4; lon++) {
               double ang = (double)lon * (Math.PI / 4.0);
               Vec3 axis = right.scale(Math.cos(ang)).add(forward.scale(Math.sin(ang)));
               drawVerticalSpinRing(pose, consumer, center, axis, up, domeRadius, 0.046F, 32, 0.0F, 1.0F, 0.84F, 0.26F, domeAlpha * 0.78F);
            }
         }
      }

      // 2. Three Glowing Golden Clock-Gear Ripples expanding & locking still in frozen time (20..48)
      if (rawAge < shatterStart + 2.0F) {
         float gearT = smoothStep(clamp(sinceSnap / 15.0F, 0.0F, 1.0F));
         float gearEnv = smoothStep(clamp(sinceSnap / 3.0F, 0.0F, 1.0F))
            * (rawAge < shatterStart ? 1.0F : 1.0F - smoothStep(clamp((rawAge - shatterStart) / 2.0F, 0.0F, 1.0F)));
         // Smoothly decelerate rotation to zero as time locks frozen by tick 34
         float lockedSpin = Mth.lerp(gearT, 0.0F, 1.45F);
         if (gearEnv > 0.01F) {
            drawGoldenClockGearRing(pose, consumer, center.add(0.0, -0.58, 0.0), right, forward, Mth.lerp(gearT, 0.55F, 4.95F), 0.14F, 24, 0.24F, lockedSpin, 1.0F, 0.86F, 0.24F, gearEnv * 0.84F);
            drawGoldenClockGearRing(pose, consumer, center.subtract(forward.scale(0.35)), right, up, Mth.lerp(gearT, 0.42F, 3.85F), 0.11F, 18, 0.20F, -lockedSpin * 0.85F, 1.0F, 0.93F, 0.48F, gearEnv * 0.78F);
            Vec3 tiltA = right.scale(0.866).add(up.scale(0.50));
            Vec3 tiltB = forward.scale(0.92).add(up.scale(-0.38)).normalize();
            drawGoldenClockGearRing(pose, consumer, center, tiltA, tiltB, Mth.lerp(gearT, 0.30F, 2.55F), 0.08F, 16, 0.15F, lockedSpin * 1.15F, 1.0F, 0.76F, 0.18F, gearEnv * 0.74F);
         }
      }

      // 3. Frozen Mid-Air Particles (burst 20..26, lock completely stationary 26..48, scatter outward on shatter 48..74)
      float freezeT = 1.0F - (float)Math.pow(1.0 - (double)clamp(sinceSnap / 8.0F, 0.0F, 1.0F), 3.0);
      float resumeScatter = rawAge >= shatterStart ? smoothStep(clamp((rawAge - shatterStart) / 14.0F, 0.0F, 1.0F)) : 0.0F;
      float particleEnv = smoothStep(clamp(sinceSnap / 2.0F, 0.0F, 1.0F))
         * (1.0F - smoothStep(clamp((rawAge - (shatterStart + 10.0F)) / 10.0F, 0.0F, 1.0F)));
      if (particleEnv > 0.01F) {
         for (int i = 0; i < 42; i++) {
            double phi = (double)((i * 137) % 360) * (Math.PI / 180.0);
            double elev = ((double)((i * 29) % 19) / 18.0 - 0.35) * 1.35;
            double maxDist = 1.35 + (double)((i * 17) % 13) * 0.26;
            double dist = maxDist * (0.28 + 0.72 * (double)freezeT + 1.85 * (double)resumeScatter);
            Vec3 pPos = center
               .add(right.scale(Math.cos(phi) * Math.cos(elev) * dist))
               .add(forward.scale(Math.sin(phi) * Math.cos(elev) * dist))
               .add(0.0, Math.sin(elev) * dist + 0.18 * (double)freezeT, 0.0);
            float size = 0.036F + (float)(i % 3) * 0.016F;
            boolean goldMote = (i % 3) != 0;
            float r = goldMote ? 1.0F : 0.78F;
            float g = goldMote ? 0.90F : 0.96F;
            float b = goldMote ? 0.32F : 1.0F;
            drawDiamond(pose, consumer, pPos, right, forward, size, size * 1.45F, r, g, b, particleEnv * (goldMote ? 0.88F : 0.76F));
         }
      }

      // 4. 3D World-Space Golden Fractured Glass Shatter Dome & Tumbling Shards Around DIO (48..74)
      if (rawAge >= shatterStart) {
         if (!seq.timeStopShatterTriggered) {
            seq.timeStopShatterTriggered = true;
            TimeStopShatterPhotonVfx.trigger(level, center, false);
         }

         float shatterSpan = Math.max(1.0F, duration - shatterStart);
         float st = clamp((rawAge - shatterStart) / shatterSpan, 0.0F, 1.0F);
         float sEnv = smoothStep(clamp(st / 0.14F, 0.0F, 1.0F)) * (1.0F - smoothStep(clamp((st - 0.36F) / 0.64F, 0.0F, 1.0F)));
         if (sEnv > 0.01F) {
            // Dual 3D expanding golden-white shockwave rings around DIO
            drawHorizontalRing(pose, consumer, center, right, forward, 0.55F + 5.10F * st, 0.14F * (1.0F - 0.45F * st), 36, rawAge * 0.30F, 1.0F, 0.84F, 0.24F, sEnv * 0.88F);
            drawVerticalSpinRing(pose, consumer, center, right, up, 0.45F + 4.40F * st, 0.11F * (1.0F - 0.45F * st), 32, rawAge * 0.34F, 1.0F, 0.82F, 0.24F, sEnv * 0.92F);
            drawVerticalSpinRing(pose, consumer, center, forward, up, 0.25F + 3.15F * st, 0.06F * (1.0F - 0.35F * st), 26, -rawAge * 0.40F, 1.0F, 0.98F, 0.76F, sEnv * 0.95F);

            // 16 multi-segment 3D spherical dome crack arcs + tangential web links wrapping around DIO in world space
            float domeCrackR = 1.85F + 0.95F * smoothStep(st);
            int arcs = 16;
            Vec3[][] arcNodes = new Vec3[arcs][4];
            for (int i = 0; i < arcs; i++) {
               double baseTheta = (double)i * (Math.PI * 2.0 / (double)arcs) + (i % 2 == 0 ? 0.12 : -0.12);
               double phi0 = -0.32 + (double)(i % 3 - 1) * 0.24;
               double dPhi = (0.34 + (double)((i * 5) % 4) * 0.10) * (i % 2 == 0 ? 1.0 : -1.0);
               for (int step = 0; step < 4; step++) {
                  double tStep = (double)step / 3.0;
                  double theta = baseTheta + Math.sin((double)(i * 7 + step * 11)) * 0.22;
                  double phi = Math.max(-1.05, Math.min(1.20, phi0 + dPhi * tStep));
                  double r = (double)domeCrackR + (double)step * 0.14;
                  arcNodes[i][step] = center
                     .add(right.scale(Math.cos(theta) * Math.cos(phi) * r))
                     .add(forward.scale(Math.sin(theta) * Math.cos(phi) * r))
                     .add(0.0, Math.sin(phi) * r, 0.0);
               }

               for (int step = 0; step < 3; step++) {
                  Vec3 a = arcNodes[i][step];
                  Vec3 b = arcNodes[i][step + 1];
                  Vec3 segDir = b.subtract(a);
                  Vec3 radial = a.subtract(center);
                  Vec3 side = radial.cross(segDir);
                  side = (side.lengthSqr() > 1.0E-6 ? side.normalize() : up).scale(0.036 - (double)step * 0.006);
                  float segA = sEnv * (1.0F - 0.16F * (float)step);
                  quadDoubleSidedGradient(
                     pose, consumer, a.subtract(side), a.add(side), b.add(side.scale(0.65)), b.subtract(side.scale(0.65)),
                     1.0F, 0.80F, 0.22F, segA * 0.90F, 1.0F, 0.80F, 0.22F, segA * 0.90F,
                     1.0F, 0.98F, 0.80F, segA * 0.96F, 1.0F, 0.98F, 0.80F, segA * 0.96F
                  );
               }
            }

            // Tangential spider-web cross-cracks across the 3D dome surface
            for (int i = 0; i < arcs; i++) {
               int next = (i + 1) % arcs;
               for (int ring = 1; ring <= 2; ring++) {
                  Vec3 a = arcNodes[i][ring];
                  Vec3 b = arcNodes[next][ring];
                  Vec3 segDir = b.subtract(a);
                  Vec3 radial = a.subtract(center);
                  Vec3 side = radial.cross(segDir);
                  side = (side.lengthSqr() > 1.0E-6 ? side.normalize() : up).scale(0.020);
                  float webA = sEnv * 0.72F;
                  quadDoubleSided(
                     pose, consumer,
                     a.subtract(side), a.add(side),
                     b.add(side), b.subtract(side),
                     1.0F, 0.88F, 0.36F, webA
                  );
               }
            }

            // 36 3D tumbling faceted glass shards detaching & flying outward from the fractured dome around DIO
            float shardExp = smoothStep(clamp(st / 0.85F, 0.0F, 1.0F));
            for (int i = 0; i < 36; i++) {
               double theta = (double)i * (Math.PI * 2.0 / 36.0) + (double)((i % 5) - 2) * 0.08;
               double phi = -0.45 + (double)((i * 7) % 11) / 10.0 * 1.15;
               double r = 1.85 + (3.35 + (double)(i % 4) * 0.45) * (double)shardExp;
               Vec3 sCenter = center
                  .add(right.scale(Math.cos(theta) * Math.cos(phi) * r))
                  .add(forward.scale(Math.sin(theta) * Math.cos(phi) * r))
                  .add(0.0, Math.sin(phi) * r, 0.0);
               double spin = (double)(rawAge * (i % 2 == 0 ? 0.28F : -0.28F) + (float)i * 0.9F);
               Vec3 sU = right.scale(Math.cos(spin)).add(up.scale(Math.sin(spin))).normalize();
               Vec3 sV = forward.scale(Math.cos(spin * 0.7)).add(right.scale(-Math.sin(spin * 0.7))).normalize();
               float sz = (0.14F + (float)(i % 3) * 0.055F) * (1.0F - 0.35F * st);
               float shardA = sEnv * (0.86F - 0.30F * st);
               Vec3 p0 = sCenter.add(sU.scale((double)sz * 1.35));
               Vec3 p1 = sCenter.add(sV.scale((double)sz * 0.62)).add(sU.scale((double)sz * 0.22));
               Vec3 p2 = sCenter.subtract(sU.scale((double)sz * 0.88));
               Vec3 p3 = sCenter.subtract(sV.scale((double)sz * 0.56)).subtract(sU.scale((double)sz * 0.18));
               quadDoubleSidedGradient(
                  pose, consumer, p0, p1, p2, p3,
                  1.0F, 0.96F, 0.74F, shardA,
                  1.0F, 0.84F, 0.24F, shardA * 0.90F,
                  1.0F, 0.76F, 0.18F, shardA * 0.82F,
                  1.0F, 0.92F, 0.50F, shardA * 0.92F
               );
            }
         }
      }
   }

   private static void drawGoldenClockGearRing(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      float radius,
      float bandWidth,
      int toothCount,
      float toothHeight,
      float spinAngle,
      float r,
      float g,
      float b,
      float alpha
   ) {
      if (alpha <= 0.008F || radius <= bandWidth * 0.6F) {
         return;
      }

      // Main luminous gear rim + delicate inner clock ring
      int segs = Math.max(24, toothCount * 2);
      drawHorizontalRing(pose, consumer, center, axisA, axisB, radius, bandWidth, segs, spinAngle, r, g, b, alpha);
      drawHorizontalRing(pose, consumer, center, axisA, axisB, radius * 0.68F, bandWidth * 0.48F, segs, -spinAngle * 0.5F, 1.0F, 0.96F, 0.68F, alpha * 0.65F);

      // Protruding square/trapezoidal clock gear teeth around the perimeter
      float rBase = radius + bandWidth * 0.42F;
      float rTip = rBase + toothHeight;
      double stepAngle = (Math.PI * 2.0) / (double)Math.max(4, toothCount);
      double toothArc = stepAngle * 0.42;
      double tipArc = stepAngle * 0.28;
      for (int i = 0; i < toothCount; i++) {
         double centerAng = (double)spinAngle + (double)i * stepAngle;
         Vec3 b0 = axisA.scale(Math.cos(centerAng - toothArc)).add(axisB.scale(Math.sin(centerAng - toothArc)));
         Vec3 b1 = axisA.scale(Math.cos(centerAng + toothArc)).add(axisB.scale(Math.sin(centerAng + toothArc)));
         Vec3 t0 = axisA.scale(Math.cos(centerAng - tipArc)).add(axisB.scale(Math.sin(centerAng - tipArc)));
         Vec3 t1 = axisA.scale(Math.cos(centerAng + tipArc)).add(axisB.scale(Math.sin(centerAng + tipArc)));
         quadDoubleSided(
            pose, consumer,
            center.add(b0.scale((double)rBase)),
            center.add(t0.scale((double)rTip)),
            center.add(t1.scale((double)rTip)),
            center.add(b1.scale((double)rBase)),
            r, g, b, alpha * 0.92F
         );
      }

      // Four major Roman-clock cardinal spokes connecting inner ring to outer gear rim
      for (int k = 0; k < 4; k++) {
         double ang = (double)spinAngle + (double)k * (Math.PI * 0.5);
         Vec3 dir = axisA.scale(Math.cos(ang)).add(axisB.scale(Math.sin(ang)));
         Vec3 perp = axisA.scale(-Math.sin(ang)).add(axisB.scale(Math.cos(ang))).scale((double)(bandWidth * 0.34F));
         Vec3 s0 = center.add(dir.scale((double)(radius * 0.68F)));
         Vec3 s1 = center.add(dir.scale((double)(radius - bandWidth * 0.45F)));
         quadDoubleSided(pose, consumer, s0.subtract(perp), s0.add(perp), s1.add(perp), s1.subtract(perp), 1.0F, 0.94F, 0.52F, alpha * 0.58F);
      }
   }

   public static float mapAgeToRaysVfxTick(float var0) {
      if (var0 < (float)TuskCombatHandler.ACT4_V_HIT_PLAYER_INTRO_START_TICK) {
         return 0.0F;
      } else if (var0 < (float)TuskCombatHandler.ACT4_V_HIT_EMERGENCE_START_TICK) {
         float playerLocalAge = var0 - (float)TuskCombatHandler.ACT4_V_HIT_PLAYER_INTRO_START_TICK;
         float fadeIn = Math.min(14.0F, playerLocalAge * 2.2F);
         float pulse = playerLocalAge > 6.5F ? 1.8F * (float)Math.sin((double)playerLocalAge * 0.28) : 0.0F;
         return fadeIn + pulse;
      } else {
         float seqAge = var0 - (float)TuskCombatHandler.ACT4_V_HIT_EMERGENCE_START_TICK;
         if (seqAge < 18.0F) {
            return seqAge;
         } else if (seqAge < 24.0F) {
            return 18.0F + (seqAge - 18.0F) / 6.0F * 8.0F;
         } else if (seqAge < 46.0F) {
            return 26.0F + (seqAge - 24.0F) / 22.0F * 28.0F;
         } else if (seqAge < 90.0F) {
            return 54.0F + (seqAge - 46.0F) / 44.0F * 16.0F;
         } else {
            return seqAge < 617.0F ? 70.0F + (seqAge - 90.0F) / 527.0F * 498.0F : 568.0F + (seqAge - 617.0F);
         }
      }
   }

   private static final class ActiveRaySequence {
      final int ownerId;
      final int victimId;
      final int standId;
      final int holeId;
      final int durationTicks;
      final Vec3 victimLockPos;
      final float victimLockYaw;
      int elapsedTicks;
      boolean holeResolved;
      boolean timeStopShatterTriggered;
      boolean timeStopShatterStopped;
      Vec3 anchorPos;
      Vec3 victimPos;
      Vec3 forward;
      Vec3 right;

      ActiveRaySequence(int var1, int var2, int var3, int var4, int var5, Vec3 var6, float var7) {
         this.ownerId = var1;
         this.victimId = var2;
         this.standId = var3;
         this.holeId = var4;
         this.durationTicks = var5;
         this.victimLockPos = var6;
         this.victimLockYaw = var7;
         float var8 = var7 * 0.017453292F;
         Vec3 var9 = TuskLoveTrainRaysVfx.horizontalUnit(new Vec3(-Math.sin((double)var8), 0.0, Math.cos((double)var8)), new Vec3(0.0, 0.0, 1.0));
         this.forward = var9.scale(-1.0);
         this.right = new Vec3(this.forward.z, 0.0, -this.forward.x);
         this.victimPos = var6;
         this.anchorPos = var6.add(var9.scale(com.jojo.mod.stand.tusk.TuskCombatHandler.ACT4_V_HIT_HOLE_FORWARD));
      }

      void resolveAnchor(ClientLevel var1, float var2) {
         Entity var3 = var1.getEntity(this.holeId);
         Entity var4 = var1.getEntity(this.standId);
         Entity var5 = var1.getEntity(this.victimId);
         Vec3 var6 = var5 != null ? var5.getPosition(var2) : this.victimLockPos;
         this.victimPos = var6;
         if (var3 != null && var3.isAlive()) {
            this.anchorPos = var3.getPosition(var2);
            this.holeResolved = true;
         } else if (!this.holeResolved && var4 != null && var4.isAlive() && this.elapsedTicks < com.jojo.mod.client.effect.TuskAct4VHitClientState.STEP_IN_START_TICK) {
            Vec3 var7 = var4.getPosition(var2);
            this.anchorPos = new Vec3(var7.x, Math.max(var7.y, var6.y), var7.z);
         }

         if (this.anchorPos != null) {
            this.forward = TuskLoveTrainRaysVfx.horizontalUnit(var6.subtract(this.anchorPos), this.forward);
            this.right = new Vec3(this.forward.z, 0.0, -this.forward.x);
         }
      }
   }
}
