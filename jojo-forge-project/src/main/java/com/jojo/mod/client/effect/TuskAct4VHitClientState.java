package com.jojo.mod.client.effect;

import com.jojo.mod.client.render.UniversalLivingEntityRenderOverride;
import com.jojo.mod.client.stand.ClientTimeStopState;
import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.network.S2CTuskAct4VHitSequencePacket;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.arna.jcraft.api.stand.StandEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.RenderLivingEvent.Post;
import net.minecraftforge.client.event.RenderLivingEvent.Pre;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Quaternionf;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskAct4VHitClientState {
   public static final int ENEMY_INTRO_TICKS = TuskCombatHandler.ACT4_V_HIT_ENEMY_INTRO_TICKS;
   public static final int ENEMY_SNAP_TICK = TuskCombatHandler.ACT4_V_HIT_ENEMY_SNAP_TICK;
   public static final int ENEMY_SHATTER_TICK = TuskCombatHandler.ACT4_V_HIT_ENEMY_SHATTER_TICK;
   public static final int PLAYER_INTRO_START_TICK = TuskCombatHandler.ACT4_V_HIT_PLAYER_INTRO_START_TICK;
   public static final int PLAYER_CLOSEUP_ARRIVE_TICK = TuskCombatHandler.ACT4_V_HIT_PLAYER_CLOSEUP_ARRIVE_TICK;
   public static final int INTRO_FIRE_TICK = TuskCombatHandler.ACT4_V_HIT_INTRO_FIRE_TICK;
   public static final int INTRO_NAIL_IMPACT_TICK = TuskCombatHandler.ACT4_V_HIT_INTRO_NAIL_IMPACT_TICK;
   public static final int EMERGENCE_START_TICK = TuskCombatHandler.ACT4_V_HIT_EMERGENCE_START_TICK;
   public static final int STEP_IN_START_TICK = TuskCombatHandler.ACT4_V_HIT_STEP_IN_START_TICK;
   public static final int STEP_IN_PLANT_TICK = TuskCombatHandler.ACT4_V_HIT_STEP_IN_PLANT_TICK;
   public static final int NANI_START_TICK = TuskCombatHandler.ACT4_V_HIT_NANI_START_TICK;
   public static final int BARRAGE_START_TICK = TuskCombatHandler.ACT4_V_HIT_BARRAGE_START_TICK;
   public static final int VFX_START_TICK = TuskCombatHandler.ACT4_V_HIT_VFX_START_TICK;
   public static final int PLAYER_SHOT_START_TICK = TuskCombatHandler.ACT4_V_HIT_PLAYER_CAMERA_TICK;
   public static final int SKY_START_TICK = TuskCombatHandler.ACT4_V_HIT_SKY_CAMERA_TICK;
   public static final int END_TICK = TuskCombatHandler.ACT4_V_HIT_END_TICK;
   public static final int EXECUTION_END_TICK = TuskCombatHandler.ACT4_V_HIT_EXECUTION_END_TICK;
   public static int CINEMATIC_BAR_ENTER_TICKS = 12;
   public static int CINEMATIC_BAR_EXIT_TICKS = 18;
   public static float CINEMATIC_BAR_HEIGHT_RATIO = 0.115F;
   private static final float CINEMATIC_BAR_GUI_Z = 540.0F;
   private static final Map<Integer, TuskAct4VHitClientState.Sequence> ACTIVE = new HashMap<>();

   private TuskAct4VHitClientState() {
   }

   public static void handle(S2CTuskAct4VHitSequencePacket packet) {
      TuskLoveTrainRaysVfx.onSequencePacket(packet);
      TuskTimeStopHitClientSupport.onSequencePacket(packet);
      if (packet != null) {
         if (packet.durationTicks() > 0 && packet.victimId() >= 0) {
            TuskLoveTrainPhotonVfx.clearActiveGoldenShots();
            TuskAct1ShotClientEffects.clear();
            Minecraft minecraft = Minecraft.getInstance();
            long clientStartGameTime = minecraft.level == null ? packet.startGameTime() : minecraft.level.getGameTime();
            ACTIVE.put(
               packet.ownerId(),
               new TuskAct4VHitClientState.Sequence(
                  packet.ownerId(),
                  packet.victimId(),
                  packet.standId(),
                  packet.holeId(),
                  packet.durationTicks(),
                  clientStartGameTime,
                  packet.victimLockX(),
                  packet.victimLockY(),
                  packet.victimLockZ(),
                  packet.victimLockYaw(),
                  packet.victimLockPitch()
               )
            );
         } else {
            ACTIVE.remove(packet.ownerId());
         }
      }
   }

   public static boolean isLocalVictimLocked() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null) {
         return false;
      } else {
         int localId = minecraft.player.getId();

         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            if (sequence.victimId == localId && age(sequence, 0.0F) < (float)sequence.durationTicks) {
               return true;
            }
         }

         return false;
      }
   }

   public static boolean isLocalSequenceActorLocked() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null) {
         return false;
      } else {
         int localId = minecraft.player.getId();

         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            float age = age(sequence, 0.0F);
            if ((sequence.victimId == localId && age < (float)sequence.durationTicks) || (sequence.ownerId == localId && age < (float)END_TICK)) {
               return true;
            }
         }

         return false;
      }
   }

   public static boolean isSoundNearActiveVictim(double x, double y, double z, double radius) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         return false;
      } else {
         double radiusSqr = Math.max(0.25, radius) * Math.max(0.25, radius);

         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            float sequenceAge = age(sequence, 0.0F);
            if (!(sequenceAge < 0.0F) && !(sequenceAge >= (float)sequence.durationTicks)) {
               Entity victim = minecraft.level.getEntity(sequence.victimId);
               double victimX = victim == null ? sequence.victimLockX : victim.getX();
               double victimY = victim == null ? sequence.victimLockY + 0.9 : victim.getY() + (double)victim.getBbHeight() * 0.5;
               double victimZ = victim == null ? sequence.victimLockZ : victim.getZ();
               double dx = x - victimX;
               double dy = y - victimY;
               double dz = z - victimZ;
               if (dx * dx + dy * dy + dz * dz <= radiusSqr) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   public static TuskAct4VHitClientState.IntroOwnerPose getIntroOwnerPose(LivingEntity entity, float partialTick) {
      if (entity == null) {
         return null;
      } else {
         TuskAct4VHitClientState.Sequence sequence = ACTIVE.get(entity.getId());
         if (sequence == null) {
            return null;
         } else {
            float age = age(sequence, partialTick);
            if (age < 0.0F || age >= (float)BARRAGE_START_TICK) {
               return null;
            } else {
               Minecraft minecraft = Minecraft.getInstance();
               if (minecraft.level == null) {
                  return null;
               } else {
                  float p = Mth.clamp(partialTick, 0.0F, 1.0F);
                  Vec3 ownerPos = new Vec3(
                     Mth.lerp((double)p, entity.xOld, entity.getX()),
                     Mth.lerp((double)p, entity.yOld, entity.getY()),
                     Mth.lerp((double)p, entity.zOld, entity.getZ())
                  );
                  Entity victim = minecraft.level.getEntity(sequence.victimId);
                  Vec3 victimPos = victim != null
                     ? new Vec3(Mth.lerp((double)p, victim.xOld, victim.getX()), Mth.lerp((double)p, victim.yOld, victim.getY()), Mth.lerp((double)p, victim.zOld, victim.getZ()))
                     : new Vec3(sequence.victimLockX, sequence.victimLockY, sequence.victimLockZ);
                  Entity hole = minecraft.level.getEntity(sequence.holeId);
                  float yawRad = sequence.victimLockYaw * 0.017453292F;
                  Vec3 victimFacing = new Vec3((double)(-Mth.sin(yawRad)), 0.0, (double)Mth.cos(yawRad));
                  Vec3 holePos = hole != null
                     ? new Vec3(Mth.lerp((double)p, hole.xOld, hole.getX()), Mth.lerp((double)p, hole.yOld, hole.getY()), Mth.lerp((double)p, hole.zOld, hole.getZ()))
                     : victimPos.add(victimFacing.scale(TuskCombatHandler.ACT4_V_HIT_HOLE_FORWARD));
                  Vec3 forward = victimPos.subtract(holePos).multiply(1.0, 0.0, 1.0);
                  forward = forward.lengthSqr() > 1.0E-6 ? forward.normalize() : victimFacing.scale(-1.0);
                  Vec3 targetPos = holePos.add(forward.scale(0.52)).add(0.0, 1.15, 0.0);
                  Vec3 toTarget = targetPos.subtract(ownerPos.add(0.0, 0.82, 0.0));
                  double horiz = Math.hypot(toTarget.x, toTarget.z);
                  float aimYawDeg = horiz > 1.0E-4 ? (float)(Mth.atan2(-toTarget.x, toTarget.z) * 57.2957763671875) : entity.getYRot();
                  float aimPitchRad = horiz > 1.0E-4 ? (float)Mth.atan2(-toTarget.y, horiz) : 0.0F;
                  return new TuskAct4VHitClientState.IntroOwnerPose(ownerPos, targetPos, aimYawDeg, aimPitchRad, age);
               }
            }
         }
      }
   }

   public static boolean shouldHideSequenceStand(Entity stand, float partialTick) {
      if (stand == null) {
         return false;
      } else {
         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            if (sequence.standId == stand.getId()) {
               float age = age(sequence, partialTick);
               return age >= 0.0F && age < (float)EMERGENCE_START_TICK;
            }
         }

         return false;
      }
   }

   public static boolean isActiveForAttacker(Player player) {
      if (player == null) {
         return false;
      } else {
         TuskAct4VHitClientState.Sequence sequence = ACTIVE.get(player.getId());
         return sequence != null && age(sequence, 0.0F) < (float)END_TICK;
      }
   }

   public static boolean shouldBoostCutsceneActorLight(LivingEntity entity) {
      if (entity == null) {
         return false;
      } else if (entity instanceof Player player && TuskAct4VTimeStopClientData.isOwner(player.getUUID())) {
         return true;
      } else {
         int entityId = entity.getId();

         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            if ((sequence.ownerId == entityId || sequence.victimId == entityId) && age(sequence, 0.0F) < (float)END_TICK) {
               return true;
            }
         }

         return false;
      }
   }

   public static boolean shouldPlayLastAnimation(Player player) {
      if (player == null) {
         return false;
      } else {
         TuskAct4VHitClientState.Sequence sequence = ACTIVE.get(player.getId());
         if (sequence == null) {
            return false;
         } else {
            float age = age(sequence, 0.0F);
            return age >= (float)BARRAGE_START_TICK && age < (float)END_TICK;
         }
      }
   }

   public static boolean isArmAfterimageActive(Entity stand) {
      if (stand == null) {
         return false;
      } else {
         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            if (sequence.standId == stand.getId()) {
               float age = age(sequence, 0.0F);
               return age >= (float)BARRAGE_START_TICK && age < (float)END_TICK;
            }
         }

         return false;
      }
   }

   public static boolean isBarrageVfxActive(Entity stand) {
      if (stand == null) {
         return false;
      } else {
         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            if (sequence.standId == stand.getId()) {
               float age = age(sequence, 0.0F);
               return age >= (float)BARRAGE_START_TICK && age < (float)END_TICK;
            }
         }

         return false;
      }
   }

   public static TuskAct4VHitClientState.CinematicView getLocalCinematicView(float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         int localId = minecraft.player.getId();

         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            if (sequence.ownerId == localId || sequence.victimId == localId) {
               float age = age(sequence, partialTick);
               if (!(age < 0.0F) && !(age >= (float)END_TICK)) {
                  Entity owner = minecraft.level.getEntity(sequence.ownerId);
                  Entity victim = minecraft.level.getEntity(sequence.victimId);
                  Entity stand = minecraft.level.getEntity(sequence.standId);
                  Entity hole = minecraft.level.getEntity(sequence.holeId);
                  if (owner instanceof LivingEntity livingOwner && victim instanceof LivingEntity livingVictim) {
                     return new TuskAct4VHitClientState.CinematicView(livingOwner, livingVictim, stand, hole, age, sequence.durationTicks);
                  }
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public static float getLocalCinematicBarAmount(float partialTick) {
      TuskAct4VHitClientState.CinematicView view = getLocalCinematicView(partialTick);
      if (view == null) {
         return 0.0F;
      } else {
         float age = view.age();
         int enterTicks = Math.max(1, CINEMATIC_BAR_ENTER_TICKS);
         int exitTicks = Math.max(1, Math.min(CINEMATIC_BAR_EXIT_TICKS, END_TICK));
         if (age < (float)enterTicks) {
            return smoothStep(age / (float)enterTicks);
         } else {
            float exitStart = (float)(END_TICK - exitTicks);
            return age < exitStart ? 1.0F : 1.0F - smoothStep((age - exitStart) / (float)exitTicks);
         }
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            ACTIVE.clear();
            TuskLoveTrainRaysVfx.clearAll();
            TuskTimeStopHitClientSupport.clearAll();
         } else {
            Iterator<TuskAct4VHitClientState.Sequence> iterator = ACTIVE.values().iterator();

            while (iterator.hasNext()) {
               TuskAct4VHitClientState.Sequence sequence = iterator.next();
               if (age(sequence, 0.0F) >= (float)sequence.durationTicks + 2.0F) {
                  iterator.remove();
               }
            }

            TuskTimeStopHitClientSupport.onClientTickEnd();
            TuskLoveTrainRaysVfx.onClientTickEnd();
         }
      }
   }

   public static UniversalLivingEntityRenderOverride.Transform getUniversalRenderTransform(LivingEntity entity, float partialTick) {
      if (entity != null && shouldHideStandForLocalAttacker(entity, partialTick)) {
         return UniversalLivingEntityRenderOverride.Transform.hidden(entity.getYRot(), entity.getXRot(), entity.getYRot(), entity.getYRot());
      } else if (entity == null) {
         return null;
      } else {
         TuskAct4VHitClientState.Sequence matched = null;
         float matchedAge = 0.0F;

         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            if (sequence.victimId == entity.getId()) {
               float sequenceAge = age(sequence, partialTick);
               if (!(sequenceAge < 0.0F) && !(sequenceAge >= (float)sequence.durationTicks)) {
                  matched = sequence;
                  matchedAge = sequenceAge;
                  break;
               }
            }
         }

         if (matched == null) {
            return null;
         } else {
            float yRot = matched.victimLockYaw;
            entity.deathTime = 0;
            if (entity.getPose() != Pose.STANDING) {
               entity.setPose(Pose.STANDING);
            }

            float xRot = 0.0F;
            float bodyRot = matched.victimLockYaw;
            float headRot = matched.victimLockYaw;
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null && matched.ownerId == minecraft.player.getId() && matchedAge >= (float)EMERGENCE_START_TICK && matchedAge < (float)STEP_IN_START_TICK) {
               return UniversalLivingEntityRenderOverride.Transform.hidden(yRot, xRot, bodyRot, headRot);
            } else {
               if (matchedAge >= (float)NANI_START_TICK && matchedAge < (float)VFX_START_TICK) {
                  float shockProgress = smoothStep(Mth.clamp((matchedAge - (float)NANI_START_TICK) / 5.0F, 0.0F, 1.0F));
                  xRot = -5.5F * shockProgress;
                  headRot = matched.victimLockYaw + Mth.sin((matchedAge - (float)NANI_START_TICK) * 3.9F) * 2.2F;
               }

               TuskAct4VHitClientState.BodyShake shake = bodyShakeFor(entity, partialTick);
               Quaternionf rotation = new Quaternionf();
               Vec3 pivot = Vec3.ZERO;
               if (shake != null) {
                  rotation.rotateY(shake.yaw * 0.017453292F).rotateX(shake.pitch * 0.017453292F).rotateZ(shake.roll * 0.017453292F).normalize();
                  pivot = new Vec3(0.0, (double)entity.getBbHeight() * 0.52, 0.0);
               }

               return new UniversalLivingEntityRenderOverride.Transform(
                  new Vec3(matched.victimLockX, matched.victimLockY, matched.victimLockZ), pivot, rotation, yRot, xRot, bodyRot, headRot, false
               );
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderLivingPre(Pre<?, ?> event) {
      if (!UniversalLivingEntityRenderOverride.isDispatcherMixinActive()) {
         if (shouldHideVictimForLocalAttacker(event.getEntity(), event.getPartialTick())) {
            event.setCanceled(true);
         } else {
            LivingEntity var10000 = event.getEntity();
            float var10001 = event.getPartialTick();
            forceVictimUprightIfActive(var10000, var10001);
            TuskAct4VHitClientState.BodyShake shake = bodyShakeFor(var10000, var10001);
            if (shake != null) {
               double pivotY = (double)event.getEntity().getBbHeight() * 0.52;
               event.getPoseStack().pushPose();
               event.getPoseStack().translate(0.0, pivotY, 0.0);
               event.getPoseStack().mulPose(Axis.YP.rotationDegrees(shake.yaw));
               event.getPoseStack().mulPose(Axis.XP.rotationDegrees(shake.pitch));
               event.getPoseStack().mulPose(Axis.ZP.rotationDegrees(shake.roll));
               event.getPoseStack().translate(0.0, -pivotY, 0.0);
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderLivingPost(Post<?, ?> event) {
      if (!UniversalLivingEntityRenderOverride.isDispatcherMixinActive()) {
         if (bodyShakeFor(event.getEntity(), event.getPartialTick()) != null) {
            event.getPoseStack().popPose();
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderGuiPost(net.minecraftforge.client.event.RenderGuiEvent.Post event) {
      float amount = getLocalCinematicBarAmount(Minecraft.getInstance().getFrameTime());
      if (!(amount <= 0.001F)) {
         renderCinematicBars(event.getGuiGraphics(), amount);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onOverlayPre(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre event) {
      if ((getLocalCinematicView(event.getPartialTick()) != null || isLocalVictimLocked()) && event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      TuskLoveTrainRaysVfx.clearAll();
      TuskTimeStopHitClientSupport.clearAll();
      ACTIVE.clear();
   }

   private static boolean shouldHideVictimForLocalAttacker(LivingEntity var0, float var1) {
      if (var0 != null) {
         LocalPlayer var2 = Minecraft.getInstance().player;
         if (var2 != null) {
            for (TuskAct4VHitClientState.Sequence var4 : ACTIVE.values()) {
               if (var4.ownerId == var2.getId()) {
                  float var5 = age(var4, var1);
                  if (var4.victimId == var0.getId() && var5 >= (float)EMERGENCE_START_TICK && var5 < (float)STEP_IN_START_TICK) {
                     return true;
                  }

                  if (isVictimStand(var0, var4.victimId) && var5 >= (float)PLAYER_INTRO_START_TICK && var5 < (float)END_TICK) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private static TuskAct4VHitClientState.BodyShake bodyShakeFor(LivingEntity entity, float partialTick) {
      if (entity == null) {
         return null;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            return null;
         } else {
            for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
               if (sequence.victimId == entity.getId()) {
                  float age = age(sequence, partialTick);
                  if (age >= (float)NANI_START_TICK && age < (float)VFX_START_TICK) {
                     float shockT = age - (float)NANI_START_TICK;
                     float ramp = smoothStep(Mth.clamp(shockT / 4.0F, 0.0F, 1.0F));
                     return new TuskAct4VHitClientState.BodyShake(
                        (float)(Math.sin((double)shockT * 3.8) * 1.6 * (double)ramp),
                        -3.2F * ramp + (float)(Math.sin((double)shockT * 4.6 + 0.5) * 0.9 * (double)ramp),
                        (float)(Math.sin((double)shockT * 3.3 + 1.1) * 1.1 * (double)ramp)
                     );
                  }

                  if (!(age < (float)VFX_START_TICK) && !(age >= (float)sequence.durationTicks)) {
                     if (age < (float)END_TICK) {
                        float t = age - (float)VFX_START_TICK;
                        return new TuskAct4VHitClientState.BodyShake(
                           (float)(Math.sin((double)t * 1.31) * 8.0 + Math.sin((double)t * 0.47) * 4.0),
                           (float)(Math.sin((double)t * 1.73 + 0.8) * 6.5),
                           (float)(Math.sin((double)t * 1.09 + 1.7) * 3.0)
                        );
                     }

                     float duration = Math.max(1.0F, (float)(sequence.durationTicks - END_TICK));
                     float progress = Mth.clamp((age - (float)END_TICK) / duration, 0.0F, 1.0F);
                     float accelerated = progress * progress;
                     float rotation = 360.0F * Math.max(1.0F, TuskCombatHandler.ACT4_V_HIT_EXECUTION_ROTATIONS) * accelerated;
                     return new TuskAct4VHitClientState.BodyShake(
                        rotation, Mth.sin(progress * 23.0F) * 18.0F * progress, Mth.sin(progress * 17.0F + 0.8F) * 3.0F * progress
                     );
                  }

                  return null;
               }
            }

            return null;
         }
      }
   }

   private static void renderCinematicBars(GuiGraphics graphics, float amount) {
      Minecraft minecraft = Minecraft.getInstance();
      int width = minecraft.getWindow().getGuiScaledWidth();
      int height = minecraft.getWindow().getGuiScaledHeight();
      int fullHeight = Math.max(1, Math.round((float)height * Math.max(0.0F, CINEMATIC_BAR_HEIGHT_RATIO)));
      float progress = smoothStep(amount);
      int topY = Math.round((float)(-fullHeight) + (float)fullHeight * progress);
      int bottomY = Math.round((float)height - (float)fullHeight * progress);
      graphics.pose().pushPose();
      graphics.pose().translate(0.0F, 0.0F, 540.0F);
      graphics.fill(0, topY, width, topY + fullHeight, -16777216);
      graphics.fill(0, bottomY, width, bottomY + fullHeight, -16777216);
      graphics.pose().popPose();
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static float age(TuskAct4VHitClientState.Sequence sequence, float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         return 1.0F / 0.0F;
      } else {
         float var3 = TuskTimeStopHitClientSupport.getTrackedAgeOrNegative(sequence.ownerId(), partialTick);
         return var3 >= 0.0F
            ? var3
            : (float)Math.max(0L, minecraft.level.getGameTime() - sequence.clientStartGameTime) + Math.max(0.0F, Math.min(1.0F, partialTick));
      }
   }

   private static boolean isVictimStand(LivingEntity var0, int var1) {
      if (var0 != null) {
         if (var0 instanceof AbstractStandEntity var2) {
            Player var3 = var2.getOwnerPlayer();
            if (var3 != null && var3.getId() == var1) {
               return true;
            }

            LivingEntity var4 = StandMobSupport.getMobOwner(var2);
            if (var4 != null && var4.getId() == var1) {
               return true;
            }
         }

         if (!(var0 instanceof StandEntity)) {
            return false;
         } else {
            LivingEntity var5 = ((StandEntity)var0).getUser();
            return var5 != null && var5.getId() == var1;
         }
      } else {
         return false;
      }
   }

   private static boolean shouldHideStandForLocalAttacker(LivingEntity var0, float var1) {
      if (var0 != null) {
         for (TuskAct4VHitClientState.Sequence var4 : ACTIVE.values()) {
            if (isVictimStand(var0, var4.victimId)) {
               float var5 = age(var4, var1);
               if (var5 >= (float)PLAYER_INTRO_START_TICK && var5 < (float)END_TICK) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static void forceVictimUprightIfActive(LivingEntity var0, float var1) {
      if (var0 != null) {
         for (TuskAct4VHitClientState.Sequence var3 : ACTIVE.values()) {
            if (var3.victimId == var0.getId()) {
               float var4 = age(var3, var1);
               if (!(var4 < 0.0F) && !(var4 >= (float)var3.durationTicks)) {
                  var0.deathTime = 0;
                  if (var0.getPose() != Pose.STANDING) {
                     var0.setPose(Pose.STANDING);
                  }

                  return;
               }
            }
         }
      }
   }

   private static record BodyShake(float yaw, float pitch, float roll) {
   }

   public static TuskAct4VHitClientState.IntroEnemyPose getEnemyIntroPose(LivingEntity entity, float partialTick) {
      if (entity == null) {
         return null;
      } else {
         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            if (sequence.victimId == entity.getId()) {
               float age = age(sequence, partialTick);
               if (age >= 0.0F && age < (float)ENEMY_INTRO_TICKS) {
                  return new TuskAct4VHitClientState.IntroEnemyPose(age, entity instanceof com.jojo.mod.mob.DioBossEntity);
               }
            }
         }

         return null;
      }
   }

   public static boolean isTimeStopEnemyIntroVictim(Entity victim) {
      return victim instanceof com.jojo.mod.mob.DioBossEntity
         || ClientTimeStopState.isActive()
         || TheWorldTimeStopVfx.hasActiveEffect();
   }

   public static boolean isInEnemyTimeStopIntro(float partialTick) {
      return getEnemyTimeStopShaderState(partialTick) != null;
   }

   public static TuskAct4VHitClientState.EnemyTimeStopShaderState getEnemyTimeStopShaderState(float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && minecraft.player != null) {
         int localId = minecraft.player.getId();

         for (TuskAct4VHitClientState.Sequence sequence : ACTIVE.values()) {
            if (sequence.ownerId == localId || sequence.victimId == localId) {
               float age = age(sequence, partialTick);
               float snapTick = (float)ENEMY_SNAP_TICK;
               float shatterStart = (float)ENEMY_SHATTER_TICK;
               float colorRestoreEnd = (float)ENEMY_INTRO_TICKS - 2.5F;
               if (age >= snapTick - 0.15F && age < colorRestoreEnd) {
                  Entity victim = minecraft.level.getEntity(sequence.victimId);
                  if (isTimeStopEnemyIntroVictim(victim)) {
                     float sinceSnap = Math.max(0.0F, age - snapTick);
                     float activation = Mth.clamp(sinceSnap / 20.0F, 0.0F, 1.0F);
                     float hold = smoothStep(Mth.clamp((sinceSnap - 14.0F) / 4.0F, 0.0F, 1.0F));
                     float release;
                     float grayStrength;
                     if (age < shatterStart) {
                        release = 0.0F;
                        grayStrength = 0.94F;
                     } else if (age < shatterStart + 5.0F) {
                        float crack1 = smoothStep(Mth.clamp((age - shatterStart) / 5.0F, 0.0F, 1.0F));
                        release = crack1 * 0.55F;
                        grayStrength = Mth.lerp(crack1, 0.94F, 0.42F);
                     } else {
                        float crack2 = smoothStep(Mth.clamp((age - (shatterStart + 5.0F)) / Math.max(1.0F, colorRestoreEnd - (shatterStart + 5.0F)), 0.0F, 1.0F));
                        release = 0.55F + crack2 * 0.45F;
                        grayStrength = Mth.lerp(crack2, 0.42F, 0.0F);
                     }
                     return new TuskAct4VHitClientState.EnemyTimeStopShaderState(age, activation, hold, release, grayStrength);
                  }
               }
            }
         }
      }

      return null;
   }

   public static record EnemyTimeStopShaderState(float age, float activation, float hold, float release, float grayStrength) {
   }

   public static record IntroEnemyPose(float age, boolean dioTimeStop) {
   }

   public static record IntroOwnerPose(Vec3 ownerPos, Vec3 targetPos, float aimYawDeg, float aimPitchRad, float age) {
   }

   public static record CinematicView(LivingEntity owner, LivingEntity victim, Entity stand, Entity hole, float age, int durationTicks) {
   }

   private static record Sequence(
      int ownerId,
      int victimId,
      int standId,
      int holeId,
      int durationTicks,
      long clientStartGameTime,
      double victimLockX,
      double victimLockY,
      double victimLockZ,
      float victimLockYaw,
      float victimLockPitch
   ) {
   }
}
