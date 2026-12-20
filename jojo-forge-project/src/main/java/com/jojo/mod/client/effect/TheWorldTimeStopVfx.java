package com.jojo.mod.client.effect;

import com.jojo.mod.JojoMod;
import com.jojo.mod.client.camera.TuskAct4VHitCutsceneCamera;
import com.jojo.mod.client.camera.TuskAct4VIntroCutsceneCamera;
import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.network.S2CTheWorldTimeStopVfxPacket;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.io.IOException;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderStateShard.TextureStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.RenderGuiEvent.Pre;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.minecraftforge.client.event.ViewportEvent.ComputeFov;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TheWorldTimeStopVfx {
   private static final long NANOS_PER_TICK = 50000000L;
   private static final float INTRO_TICKS = 30.0F;
   private static final float REFERENCE_INTRO_TICKS = 10.0F;
   private static final float RELEASE_TICKS = 20.0F;
   private static final float GRAY_CIRCLE_FULL_RADIUS = 1.35F;
   public static float ROAD_ROLLER_GRAY_AT_9_SECONDS = 0.71F;
   public static float ROAD_ROLLER_QUICK_RESTORE_TICKS = 5.0F;
   private static final float TIME_STOP_SHADER_MAX_GRAY = 0.94F;
   private static boolean roadRollerFullColorLatched;
   private static final double SEARCH_RADIUS = 192.0;
   private static final float SEQUENCE_CLOCK_START = 0.45F;
   private static final float SEQUENCE_GROUND_CLOCK_LOCK = 4.0F;
   private static final float SEQUENCE_AIR_START = 4.55F;
   private static final float SEQUENCE_DISTORTION_START = 6.15F;
   private static final float SEQUENCE_SECOND_INVERSION_START = 7.4F;
   private static final float SEQUENCE_FREEZE = 9.65F;
   public static float MINUTE_HAND_LENGTH_SCALE = 1.18F;
   public static float MINUTE_HAND_WIDTH_SCALE = 0.32F;
   public static float MINUTE_HAND_PIVOT_V = 0.65F;
   public static float HOUR_HAND_LENGTH_SCALE = 0.98F;
   public static float HOUR_HAND_WIDTH_SCALE = 0.42F;
   public static float HOUR_HAND_PIVOT_V = 0.61F;
   public static float GROUND_HAND_SIZE_MULTIPLIER = 1.0F;
   public static float SKY_HAND_SIZE_MULTIPLIER = 1.0F;
   public static float BODY_HAND_SIZE_MULTIPLIER = 1.0F;
   public static float GROUND_CLOCK_MAX_RADIUS = 14.25F;
   public static float SKY_CLOCK_MAX_RADIUS = 50.0F;
   public static double SKY_CLOCK_HEIGHT = 19.0;
   public static double SKY_CLOCK_DISTANCE = 60.0;
   private static final float SKY_CLOCK_TILT_RAD = 0.28F;
   public static float FOOT_AIR_QUAKE_MAX_RADIUS = 13.7F;
   public static float BODY_AIR_OUTER_RADIUS = 14.25F;
   public static float BODY_AIR_INNER_RADIUS = 9.25F;
   public static float CAMERA_SHAKE_MAX_YAW = 2.8F;
   public static float CAMERA_SHAKE_MAX_PITCH = 2.1F;
   public static float CAMERA_SHAKE_MAX_ROLL = 1.45F;
   public static float CAMERA_FOV_MAX_BOOST = 50.0F;
   private static final ResourceLocation CLOCK_TEXTURE = new ResourceLocation("jojo", "textures/effect/the_world_clock_black.png");
   private static final ResourceLocation FOOT_SHOCKWAVE_TEXTURE = new ResourceLocation("jojo", "textures/effect/the_world_foot_shockwave.png");
   private static final ResourceLocation BODY_AIR_RING_TEXTURE = new ResourceLocation("jojo", "textures/effect/the_world_body_air_ring.png");
   private static final ResourceLocation MINUTE_HAND_TEXTURE = new ResourceLocation("jojo", "textures/effect/the_world_minute_hand_clean.png");
   private static final ResourceLocation HOUR_HAND_TEXTURE = new ResourceLocation("jojo", "textures/effect/the_world_hour_hand_clean.png");
   private static final ResourceLocation STAR_TEXTURE = new ResourceLocation("jojo", "textures/effect/the_world_star.png");
   private static final RenderType FOOT_AIR_TYPE = TheWorldTimeStopVfx.VfxRenderType.createDepthSafeTranslucent(
      "jojo_the_world_time_stop_foot_air", FOOT_SHOCKWAVE_TEXTURE
   );
   private static final RenderType BODY_AIR_TYPE = TheWorldTimeStopVfx.VfxRenderType.createDepthSafeTranslucent(
      "jojo_the_world_time_stop_body_air", BODY_AIR_RING_TEXTURE
   );
   private static final Vec3 WORLD_UP = new Vec3(0.0, 1.0, 0.0);
   private static final Vec3 WORLD_X = new Vec3(1.0, 0.0, 0.0);
   private static final Vec3 WORLD_Z = new Vec3(0.0, 0.0, 1.0);
   private static final BufferSource CLOCK_BUFFERS = createBufferSource();
   private static final BufferSource SKY_CLOCK_BACKDROP_BUFFERS = createBufferSource();
   private static final BufferSource FOOT_AIR_BUFFERS = createBufferSource();
   private static final BufferSource BODY_AIR_BUFFERS = createBufferSource();
   private static final BufferSource DISTORTION_BUFFERS = createBufferSource();
   private static final BufferSource MINUTE_HAND_BUFFERS = createBufferSource();
   private static final BufferSource HOUR_HAND_BUFFERS = createBufferSource();
   private static final BufferSource STAR_BUFFERS = createBufferSource();
   private static final BufferSource SUPER_ARMOR_FOOT_AIR_BUFFERS = createBufferSource();
   private static final BufferSource SUPER_ARMOR_BODY_AIR_BUFFERS = createBufferSource();
   private static final BufferSource SUPER_ARMOR_STAR_BUFFERS = createBufferSource();
   private static volatile TheWorldTimeStopVfx.ActiveEffect active;
   private static final ResourceLocation SCREEN_CHAIN = new ResourceLocation("jojo", "shaders/post/the_world_time_stop_chain.json");
   private static PostChain screenChain;
   private static PostPass screenEffectPass;
   private static int screenChainWidth = -1;
   private static int screenChainHeight = -1;
   private static boolean screenChainFailed;
   private static boolean screenChainCloseRequested;

   private static BufferSource createBufferSource() {
      return MultiBufferSource.immediate(new BufferBuilder(32768));
   }

   private TheWorldTimeStopVfx() {
   }

   public static void start(S2CTheWorldTimeStopVfxPacket packet) {
      if (packet != null) {
         if (!packet.longCast() && packet.stoppedDurationTicks() == 1) {
            finishTimeStop();
         } else {
            roadRollerFullColorLatched = false;
            active = new TheWorldTimeStopVfx.ActiveEffect(
               packet.casterEntityId(),
               packet.standEntityId(),
               packet.longCast(),
               packet.stoppedDurationTicks(),
               new Vec3(packet.originX(), packet.originY(), packet.originZ()),
               packet.casterYaw(),
               packet.seed(),
               System.nanoTime(),
               false
            );
         }
      }
   }

   public static void startCounterScreenEffect(UUID ownerUuid, int casterEntityId, int standEntityId, int stoppedDurationTicks) {
      if (active == null) {
         roadRollerFullColorLatched = false;
         Minecraft minecraft = Minecraft.getInstance();
         Entity caster = minecraft.level != null && casterEntityId >= 0 ? minecraft.level.getEntity(casterEntityId) : null;
         if (caster == null && minecraft.level != null && ownerUuid != null) {
            for (Player player : minecraft.level.players()) {
               if (ownerUuid.equals(player.getUUID())) {
                  caster = player;
                  break;
               }
            }
         }

         Vec3 origin = caster == null ? Vec3.ZERO : caster.position();
         float yaw = caster == null ? 0.0F : caster.getYRot();
         int resolvedCasterId = caster == null ? casterEntityId : caster.getId();
         long seed = System.nanoTime() ^ (ownerUuid == null ? 0L : ownerUuid.getLeastSignificantBits());
         active = new TheWorldTimeStopVfx.ActiveEffect(
            resolvedCasterId, standEntityId, false, Math.max(1, stoppedDurationTicks), origin, yaw, seed, System.nanoTime(), true
         );
      }
   }

   public static void finishTimeStop() {
      TheWorldTimeStopVfx.ActiveEffect effect = active;
      if (effect != null && effect.releaseStartedNanos == 0L) {
         effect.releaseStartedNanos = System.nanoTime();
      }
   }

   public static void syncRemainingTicks(int remainingTicks) {
      TheWorldTimeStopVfx.ActiveEffect effect = active;
      if (effect != null) {
         effect.syncRemainingTicks(remainingTicks);
      }
   }

   public static void reset() {
      active = null;
      screenChainCloseRequested = true;
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         StandMobSupport.tickClientTimeStopVfx();
         TheWorldTimeStopVfx.ActiveEffect effect = active;
         if (effect != null && effect.releaseAgeTicks() > 22.0F) {
            active = null;
            screenChainCloseRequested = true;
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onCameraAngles(ComputeCameraAngles event) {
      TheWorldTimeStopVfx.ActiveEffect effect = active;
      if (effect != null && !effect.screenOnly && effect.releaseStartedNanos == 0L) {
         float progress = Mth.clamp(effect.ageTicks() / Math.max(1.0F, 30.0F), 0.0F, 1.0F);
         if (!(progress <= 0.0F) && !(progress >= 1.0F)) {
            float envelope = activationCameraEnvelope(progress);
            float age = effect.ageTicks();
            float seedPhase = noise01(effect.seed, 912) * 6.2831855F;
            float yawWave = Mth.sin(age * 1.78F + seedPhase) * 0.67F + Mth.sin(age * 4.91F - seedPhase * 0.37F) * 0.33F;
            float pitchWave = Mth.sin(age * 2.23F - seedPhase * 0.61F) * 0.72F + Mth.sin(age * 5.63F + seedPhase) * 0.28F;
            float rollWave = Mth.sin(age * 1.43F + seedPhase * 0.48F) * 0.76F + Mth.sin(age * 4.07F - seedPhase) * 0.24F;
            event.setYaw(event.getYaw() + yawWave * CAMERA_SHAKE_MAX_YAW * envelope);
            event.setPitch(event.getPitch() + pitchWave * CAMERA_SHAKE_MAX_PITCH * envelope);
            event.setRoll(event.getRoll() + rollWave * CAMERA_SHAKE_MAX_ROLL * envelope);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onComputeFov(ComputeFov event) {
      TheWorldTimeStopVfx.ActiveEffect effect = active;
      if (effect != null && !effect.screenOnly && effect.releaseStartedNanos == 0L && event.usedConfiguredFov()) {
         float progress = Mth.clamp(effect.ageTicks() / Math.max(1.0F, 30.0F), 0.0F, 1.0F);
         if (!(progress <= 0.0F) && !(progress >= 1.0F)) {
            event.setFOV(event.getFOV() + (double)(CAMERA_FOV_MAX_BOOST * activationCameraEnvelope(progress)));
         }
      }
   }

   private static float activationCameraEnvelope(float progress) {
      return smoothStep(Mth.sin(Mth.clamp(progress, 0.0F, 1.0F) * 3.1415927F));
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && minecraft.player != null) {
            TheWorldTimeStopVfx.ActiveEffect effect = active;
            boolean hasSuperArmor = hasVisibleSuperArmorCaster(minecraft);
            float partialTick = event.getPartialTick();
            boolean hasCutsceneIntroClock = effect == null && TuskAct4VHitClientState.isInEnemyTimeStopIntro(partialTick);
            if (effect != null || hasSuperArmor || hasCutsceneIntroClock) {
               Camera camera = minecraft.gameRenderer.getMainCamera();
               Vec3 cameraPosition = camera.getPosition();
               if (effect != null) {
                  updateEffectScreenCenter(minecraft, camera, effect, partialTick);
               }

               PoseStack stack = event.getPoseStack();
               RenderType clockType = RenderType.entityCutoutNoCull(CLOCK_TEXTURE);
               RenderType footAirType = FOOT_AIR_TYPE;
               RenderType bodyAirType = BODY_AIR_TYPE;
               RenderType distortionType = RenderType.lightning();
               RenderType minuteHandType = RenderType.entityTranslucentEmissive(MINUTE_HAND_TEXTURE);
               RenderType hourHandType = RenderType.entityTranslucentEmissive(HOUR_HAND_TEXTURE);
               RenderType starType = RenderType.entityTranslucent(STAR_TEXTURE);
               stack.pushPose();
               stack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);

               try {
                  Matrix4f pose = stack.last().pose();
                  Matrix3f normal = stack.last().normal();
                  if (hasSuperArmor) {
                     VertexConsumer superArmorFootConsumer = SUPER_ARMOR_FOOT_AIR_BUFFERS.getBuffer(footAirType);
                     VertexConsumer superArmorBodyConsumer = SUPER_ARMOR_BODY_AIR_BUFFERS.getBuffer(bodyAirType);
                     VertexConsumer superArmorStarConsumer = SUPER_ARMOR_STAR_BUFFERS.getBuffer(starType);
                     renderSuperArmorCasters(
                        minecraft, pose, normal, superArmorFootConsumer, superArmorBodyConsumer, superArmorStarConsumer, partialTick, cameraPosition
                     );
                  }

                  if (effect != null && !effect.screenOnly) {
                     VertexConsumer skyBackdropConsumer = SKY_CLOCK_BACKDROP_BUFFERS.getBuffer(distortionType);
                     VertexConsumer clockConsumer = CLOCK_BUFFERS.getBuffer(clockType);
                     VertexConsumer footAirConsumer = FOOT_AIR_BUFFERS.getBuffer(footAirType);
                     VertexConsumer bodyAirConsumer = BODY_AIR_BUFFERS.getBuffer(bodyAirType);
                     VertexConsumer distortionConsumer = DISTORTION_BUFFERS.getBuffer(distortionType);
                     VertexConsumer minuteHandConsumer = MINUTE_HAND_BUFFERS.getBuffer(minuteHandType);
                     VertexConsumer hourHandConsumer = HOUR_HAND_BUFFERS.getBuffer(hourHandType);
                     VertexConsumer starConsumer = STAR_BUFFERS.getBuffer(starType);
                     renderActiveEffect(
                        pose,
                        normal,
                        skyBackdropConsumer,
                        clockConsumer,
                        footAirConsumer,
                        bodyAirConsumer,
                        distortionConsumer,
                        minuteHandConsumer,
                        hourHandConsumer,
                        starConsumer,
                        effect,
                        cameraPosition
                     );
                  } else if (hasCutsceneIntroClock) {
                     VertexConsumer skyBackdropConsumer = SKY_CLOCK_BACKDROP_BUFFERS.getBuffer(distortionType);
                     VertexConsumer clockConsumer = CLOCK_BUFFERS.getBuffer(clockType);
                     VertexConsumer minuteHandConsumer = MINUTE_HAND_BUFFERS.getBuffer(minuteHandType);
                     VertexConsumer hourHandConsumer = HOUR_HAND_BUFFERS.getBuffer(hourHandType);
                     renderCutsceneIntroSkyClock(
                        pose,
                        normal,
                        skyBackdropConsumer,
                        clockConsumer,
                        minuteHandConsumer,
                        hourHandConsumer,
                        partialTick
                     );
                  }
               } finally {
                  if (hasSuperArmor) {
                     SUPER_ARMOR_FOOT_AIR_BUFFERS.endBatch(footAirType);
                     SUPER_ARMOR_BODY_AIR_BUFFERS.endBatch(bodyAirType);
                     SUPER_ARMOR_STAR_BUFFERS.endBatch(starType);
                  }

                  if ((effect != null && !effect.screenOnly) || hasCutsceneIntroClock) {
                     SKY_CLOCK_BACKDROP_BUFFERS.endBatch(distortionType);
                     CLOCK_BUFFERS.endBatch(clockType);
                     MINUTE_HAND_BUFFERS.endBatch(minuteHandType);
                     HOUR_HAND_BUFFERS.endBatch(hourHandType);
                  }

                  if (effect != null && !effect.screenOnly) {
                     FOOT_AIR_BUFFERS.endBatch(footAirType);
                     BODY_AIR_BUFFERS.endBatch(bodyAirType);
                     DISTORTION_BUFFERS.endBatch(distortionType);
                     STAR_BUFFERS.endBatch(starType);
                  }

                  stack.popPose();
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderGuiPre(Pre event) {
      Minecraft minecraft = Minecraft.getInstance();
      TuskAct4VHitClientState.EnemyTimeStopShaderState enemyTs = TuskAct4VHitClientState.getEnemyTimeStopShaderState(event.getPartialTick());
      if (enemyTs != null && minecraft.level != null && !screenChainFailed) {
         if (ensureScreenChain(minecraft)) {
            int width = minecraft.getWindow().getWidth();
            int height = minecraft.getWindow().getHeight();
            if (width != screenChainWidth || height != screenChainHeight) {
               screenChain.resize(width, height);
               screenChainWidth = width;
               screenChainHeight = height;
            }

            EffectInstance shader = screenEffectPass.getEffect();
            shader.safeGetUniform("Activation").set(enemyTs.activation());
            shader.safeGetUniform("Hold").set(enemyTs.hold());
            shader.safeGetUniform("Release").set(enemyTs.release());
            shader.safeGetUniform("GrayRadius").set(1.35F);
            shader.safeGetUniform("GrayStrength").set(enemyTs.grayStrength());
            shader.safeGetUniform("ScreenOnly").set(0.0F);
            shader.safeGetUniform("TimeSeconds").set(enemyTs.age() / 20.0F);
            shader.safeGetUniform("EffectCenter").set(0.5F, 0.5F);
            screenChain.process(event.getPartialTick());
            minecraft.getMainRenderTarget().bindWrite(true);
         }

         return;
      }

      TheWorldTimeStopVfx.ActiveEffect effect = active;
      if (effect == null) {
         roadRollerFullColorLatched = false;
         if (screenChainCloseRequested || screenChain != null) {
            closeScreenChain();
         }
      } else if (minecraft.level != null && !screenChainFailed) {
         if (shouldSuppressTimeStopScreenShader()) {
            return;
         }

         if (ensureScreenChain(minecraft)) {
            int width = minecraft.getWindow().getWidth();
            int height = minecraft.getWindow().getHeight();
            if (width != screenChainWidth || height != screenChainHeight) {
               screenChain.resize(width, height);
               screenChainWidth = width;
               screenChainHeight = height;
            }

            float age = effect.ageTicks();
            float releaseAge = effect.releaseAgeTicks();
            float activation = Mth.clamp(age / Math.max(1.0F, 30.0F), 0.0F, 1.0F);
            float hold = smoothStep(Mth.clamp((age - 28.25F) / 1.75F, 0.0F, 1.0F));
            float release = releaseAge < 0.0F ? 0.0F : smoothStep(Mth.clamp(releaseAge / 20.0F, 0.0F, 1.0F));
            EffectInstance shader = screenEffectPass.getEffect();
            shader.safeGetUniform("Activation").set(activation);
            shader.safeGetUniform("Hold").set(hold);
            shader.safeGetUniform("Release").set(release);
            shader.safeGetUniform("GrayRadius").set(effect.grayCircleRadius());
            shader.safeGetUniform("GrayStrength").set(roadRollerGrayStrength(event.getPartialTick()));
            shader.safeGetUniform("ScreenOnly").set(effect.screenOnly ? 1.0F : 0.0F);
            shader.safeGetUniform("TimeSeconds").set(age / 20.0F);
            shader.safeGetUniform("EffectCenter").set(effect.screenCenterU, effect.screenCenterV);
            screenChain.process(event.getPartialTick());
            minecraft.getMainRenderTarget().bindWrite(true);
         }
      }
   }

   private static float roadRollerGrayStrength(float partialTick) {
      if (roadRollerFullColorLatched) {
         return 0.0F;
      } else {
         RoadRollerClientMovement.VisualFrame frame = RoadRollerClientMovement.getLocalVisualFrame(Mth.clamp(partialTick, 0.0F, 1.0F));
         if (frame == null) {
            return 1.0F;
         } else {
            float age = Mth.clamp(frame.age(), 0.0F, 460.0F);
            float explosionTick = 420.0F;
            if (age >= explosionTick) {
               roadRollerFullColorLatched = true;
               return 0.0F;
            } else {
               float quickTicks = Math.max(1.0F, ROAD_ROLLER_QUICK_RESTORE_TICKS);
               float quickStart = explosionTick - quickTicks;
               float tick9Seconds = 180.0F;
               float heldGray = Mth.clamp(ROAD_ROLLER_GRAY_AT_9_SECONDS, 0.0F, 0.94F);
               float effectiveGray;
               if (age <= 180.0F) {
                  float t = smootherStep(age / 180.0F);
                  effectiveGray = Mth.lerp(t, 0.94F, heldGray);
               } else if (age < quickStart) {
                  effectiveGray = heldGray;
               } else {
                  float quickProgress = Mth.clamp((age - quickStart) / quickTicks, 0.0F, 1.0F);
                  effectiveGray = Mth.lerp(smoothStep(quickProgress), heldGray, 0.0F);
               }

               return Mth.clamp(effectiveGray / 0.94F, 0.0F, 1.0F);
            }
         }
      }
   }

   private static float smootherStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
   }

   private static boolean ensureScreenChain(Minecraft minecraft) {
      if (screenChain != null && screenEffectPass != null) {
         return true;
      } else {
         try {
            RenderTarget mainTarget = minecraft.getMainRenderTarget();
            PostChain chain = new PostChain(minecraft.getTextureManager(), minecraft.getResourceManager(), mainTarget, SCREEN_CHAIN);
            RenderTarget swapTarget = chain.getTempTarget("swap");
            if (swapTarget == null) {
               chain.close();
               throw new IOException("Missing 'swap' target in " + SCREEN_CHAIN);
            } else {
               PostPass effectPass = chain.addPass("jojo_the_world_time_stop", mainTarget, swapTarget);
               chain.addPass("blit", swapTarget, mainTarget);
               screenChain = chain;
               screenEffectPass = effectPass;
               screenChainWidth = minecraft.getWindow().getWidth();
               screenChainHeight = minecraft.getWindow().getHeight();
               screenChain.resize(screenChainWidth, screenChainHeight);
               screenChainCloseRequested = false;
               return true;
            }
         } catch (RuntimeException | IOException var5) {
            screenChainFailed = true;
            closeScreenChain();
            JojoMod.LOGGER.error("Failed to create The World time-stop post shader", var5);
            return false;
         }
      }
   }

   private static void closeScreenChain() {
      if (screenChain != null) {
         screenChain.close();
      }

      screenChain = null;
      screenEffectPass = null;
      screenChainWidth = -1;
      screenChainHeight = -1;
      screenChainCloseRequested = false;
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      reset();
   }

   public static boolean hasActiveEffect() {
      return active != null;
   }

   public static boolean shouldSuppressTimeStopScreenShader() {
      return TuskAct4VHitClientState.isLocalSequenceActorLocked()
         || TuskAct4VHitCutsceneCamera.isActive()
         || TuskAct4VIntroCutsceneCamera.isActive()
         || TuskAct4VTimeStopClientData.isLocalOwner()
         || TuskAct4VHitClientState.getLocalCinematicView(0.0F) != null;
   }

   private static void renderActiveEffect(
      Matrix4f var0,
      Matrix3f var1,
      VertexConsumer skyBackdropConsumer,
      VertexConsumer var2,
      VertexConsumer var3,
      VertexConsumer var4,
      VertexConsumer var5,
      VertexConsumer var6,
      VertexConsumer var7,
      VertexConsumer var8,
      TheWorldTimeStopVfx.ActiveEffect var9,
      Vec3 var10
   ) {
      if (!shouldSuppressTimeStopScreenShader() || TuskAct4VHitClientState.isInEnemyTimeStopIntro(0.0F)) {
         float var11 = var9.ageTicks();
         float var12 = introSequenceAge(var11);
         float var13 = var9.releaseAgeTicks();
         float var14 = var13 < 0.0F ? 1.0F : 1.0F - smoothStep(Mth.clamp(var13 / 20.0F, 0.0F, 1.0F));
         if (!(var14 <= 0.001F)) {
            float var15 = var13 < 0.0F ? 0.0F : easeOutCubic(Mth.clamp(var13 / 20.0F, 0.0F, 1.0F));
            Vec3 var16 = var9.bodyCenter;
            TheWorldTimeStopVfx.Basis var17 = bodyBasis(var9.casterYaw);
            float var18 = easeOutCubic(Mth.clamp((var12 - 0.45F) / 3.55F, 0.0F, 1.0F));
            if (var18 > 0.001F) {
               float skyRadius = Mth.lerp(var18, 4.0F, SKY_CLOCK_MAX_RADIUS);
               skyRadius *= Mth.lerp(var15, 1.0F, 0.08F);
               float var20 = Mth.clamp(var18 * var14, 0.0F, 1.0F);
               Vec3 anchorOrigin = var9.origin;
               Vec3 awayDir;
               TuskAct4VHitClientState.CinematicView view = TuskAct4VHitClientState.isInEnemyTimeStopIntro(0.0F)
                  ? TuskAct4VHitClientState.getLocalCinematicView(0.0F)
                  : null;
               if (view != null && view.victim() != null) {
                  anchorOrigin = view.victim().position();
                  awayDir = bodyBasis(view.victim().getYRot()).forward.scale(-1.0);
               } else {
                  Minecraft mc = Minecraft.getInstance();
                  boolean localIsCaster = mc.player != null && mc.player.getId() == var9.casterEntityId;
                  awayDir = computeSkyClockAwayDir(var17.forward, localIsCaster);
               }
               Vec3 skyCenter = anchorOrigin.add(awayDir.scale(SKY_CLOCK_DISTANCE)).add(0.0, SKY_CLOCK_HEIGHT, 0.0);
               renderAncientSkyClock(var0, var1, skyBackdropConsumer, var2, var6, var7, skyCenter, awayDir, skyRadius, var20, var12, var9);
            }

            renderFootShockwave(var0, var1, var3, var9.origin.add(0.0, 0.245, 0.0), var12, var15, var14, var9.seed);
            renderBodyAirRings(var0, var1, var4, var16, var12, var15, var14, var9.seed);
            float var29 = smoothStep(Mth.clamp((var12 - 0.45F) / 0.85F, 0.0F, 1.0F));
            float var30 = smoothStep(Mth.clamp((var12 - 7.4F) / 2.2499995F, 0.0F, 1.0F));
            float var21 = 1.0F - smoothStep(Mth.clamp((var12 - 8.0F) / 1.6499996F, 0.0F, 1.0F));
            float var22 = var29 * var21 * var14;
            if (var22 > 0.001F) {
               float var23 = easeOutCubic(Mth.clamp((var12 - 0.45F) / 3.55F, 0.0F, 1.0F));
               float var24 = Mth.lerp(var23, 0.38F, 2.2F) + var30 * 2.55F;
               renderBodyClock(var0, var1, var2, var6, var7, var16.add(var17.forward.scale(0.54)), var17, var24, var22, var12);
            }

            float var31 = smoothStep(Mth.clamp((var12 - 6.15F) / 0.55F, 0.0F, 1.0F));
            float var32 = 1.0F - smoothStep(Mth.clamp((var12 - 9.18F) / 0.4699993F, 0.0F, 1.0F));
            float var25 = var31 * var32 * var14;
            if (var25 > 0.001F) {
               float var26 = Mth.clamp((var12 - 6.15F) / 3.4999995F, 0.0F, 1.0F);
               renderConvergingDistortion(var0, var5, var16, var17, var26, var25, var12, var9.seed);
            }

            float var33 = burstEnvelope(var12, 0.0F, 4.65F) * var14;
            if (var33 > 0.001F) {
               renderBodyStarBurst(var0, var1, var8, var16, var17, var33, var12, var9.seed, var10);
            }

            float var27 = burstEnvelope(var12, 7.4F, 9.65F) * var14;
            if (var27 > 0.001F) {
               renderBodyStarBurst(var0, var1, var8, var16, var17, var27, var12 + 2.35F, var9.seed + 10833L, var10);
            }
         }
      }
   }

   private static void renderSuperArmorCasters(
      Minecraft var0, Matrix4f var1, Matrix3f var2, VertexConsumer var3, VertexConsumer var4, VertexConsumer var5, float var6, Vec3 var7
   ) {
      if (!TuskAct4VHitClientState.isLocalSequenceActorLocked() && !TuskAct4VHitCutsceneCamera.isActive() && !TuskAct4VIntroCutsceneCamera.isActive()) {
         if (var0.level != null && var0.player != null) {
            AABB var8 = var0.player.getBoundingBox().inflate(192.0);

            for (AbstractStandEntity var11 : var0.level
               .getEntitiesOfClass(AbstractStandEntity.class, var8, stand -> stand.getActionState() == StandActionState.TIME_STOP_CAST)) {
               float var12 = (float)var11.getActionTick() + var6;
               if (!(var12 < 60.0F) && !(var12 > 95.75F)) {
                  Player var13 = var11.getOwnerPlayer();
                  if (var13 != null) {
                     Vec3 var14 = interpolatedPosition(var13, var6);
                     Vec3 var15 = var14.add(0.0, Math.max(0.9, (double)var13.getBbHeight() * 0.58), 0.0);
                     TheWorldTimeStopVfx.Basis var16 = bodyBasis(var13.getYRot());
                     float var17 = smoothStep(Mth.clamp((var12 - 60.0F) / 2.0F, 0.0F, 1.0F));
                     float var18 = 1.0F - smoothStep(Mth.clamp((var12 - 92.0F) / 3.0F, 0.0F, 1.0F));
                     renderSuperArmorTextureAura(
                        var1, var2, var3, var4, var5, var14, var15, var16, var12, var17 * var18, var13.getUUID().getLeastSignificantBits(), var7
                     );
                  }
               }
            }
         }
      }
   }

   private static boolean hasVisibleSuperArmorCaster(Minecraft minecraft) {
      if (minecraft.level != null && minecraft.player != null) {
         AABB search = minecraft.player.getBoundingBox().inflate(192.0);
         return !minecraft.level
            .getEntitiesOfClass(
               AbstractStandEntity.class,
               search,
               stand -> stand.getActionState() == StandActionState.TIME_STOP_CAST && stand.getActionTick() >= 60 && stand.getActionTick() <= 96
            )
            .isEmpty();
      } else {
         return false;
      }
   }

   private static void renderSuperArmorTextureAura(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer footAirConsumer,
      VertexConsumer bodyAirConsumer,
      VertexConsumer starConsumer,
      Vec3 feet,
      Vec3 center,
      TheWorldTimeStopVfx.Basis basis,
      float age,
      float alpha,
      long seed,
      Vec3 cameraPosition
   ) {
      if (!(alpha <= 0.001F)) {
         float pulse = 0.91F + 0.09F * Mth.sin(age * 1.35F);
         float spin = age * 0.085F;
         Vec3 cameraNormal = safeDirection(cameraPosition.subtract(center));
         Vec3 cameraRight = safeDirection(WORLD_UP.cross(cameraNormal));
         Vec3 cameraUp = safeDirection(cameraNormal.cross(cameraRight));
         texturedQuadNoCull(
            pose,
            normal,
            footAirConsumer,
            feet.add(0.0, 0.055, 0.0),
            WORLD_X,
            WORLD_Z,
            2.3F * pulse,
            2.3F * pulse,
            spin,
            1.0F,
            0.78F,
            0.22F,
            0.56F * alpha
         );
         texturedQuadNoCull(
            pose,
            normal,
            footAirConsumer,
            feet.add(0.0, 0.072, 0.0),
            WORLD_X,
            WORLD_Z,
            1.68F * pulse,
            1.68F * pulse,
            -spin * 1.45F,
            0.82F,
            0.4F,
            1.0F,
            0.44F * alpha
         );
         texturedQuadNoCull(
            pose,
            normal,
            bodyAirConsumer,
            center.add(basis.forward.scale(0.28)),
            cameraRight,
            cameraUp,
            1.68F * pulse,
            1.68F * pulse,
            spin * 0.72F,
            0.92F,
            0.48F,
            1.0F,
            0.68F * alpha
         );
         texturedQuadNoCull(pose, normal, bodyAirConsumer, center, basis.right, WORLD_UP, 1.88F * pulse, 1.88F * pulse, -spin, 1.0F, 0.8F, 0.3F, 0.54F * alpha);
         TheWorldTimeStopVfx.Basis tilted = tiltedBasis(basis, 0.41887903F);
         texturedQuadNoCull(
            pose, normal, bodyAirConsumer, center, tilted.right, tilted.up, 2.08F * pulse, 2.08F * pulse, spin * 1.18F, 0.94F, 0.92F, 1.0F, 0.38F * alpha
         );
         texturedQuadNoCull(
            pose,
            normal,
            starConsumer,
            center.add(basis.forward.scale(0.58)),
            cameraRight,
            cameraUp,
            0.96F * pulse,
            0.96F * pulse,
            noiseSigned(seed, 32) * 0.16F,
            1.0F,
            0.92F,
            0.68F,
            0.9F * alpha
         );
      }
   }

   private static Vec3 computeSkyClockAwayDir(Vec3 casterForward, boolean placeAhead) {
      Vec3 dir = safeDirection(new Vec3(casterForward.x, 0.0, casterForward.z));
      return placeAhead ? dir : dir.scale(-1.0);
   }

   private static void renderCutsceneIntroSkyClock(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer skyBackdropConsumer,
      VertexConsumer clockConsumer,
      VertexConsumer minuteHandConsumer,
      VertexConsumer hourHandConsumer,
      float partialTick
   ) {
      TuskAct4VHitClientState.CinematicView view = TuskAct4VHitClientState.getLocalCinematicView(partialTick);
      if (view != null && view.victim() != null) {
         float age = view.age();
         float snapTick = (float)TuskAct4VHitClientState.ENEMY_SNAP_TICK;
         float shatterStart = (float)TuskAct4VHitClientState.ENEMY_SHATTER_TICK;
         if (age >= snapTick && age < shatterStart + 7.5F) {
            float grow = easeOutCubic(Mth.clamp((age - snapTick) / 14.0F, 0.0F, 1.0F));
            float fadeOut = age < shatterStart
               ? 1.0F
               : 1.0F - smoothStep(Mth.clamp((age - shatterStart) / 7.0F, 0.0F, 1.0F));
            float alpha = Mth.clamp(grow * fadeOut, 0.0F, 1.0F);
            if (alpha > 0.002F) {
               float shrink = age < shatterStart ? 0.0F : easeOutCubic(Mth.clamp((age - shatterStart) / 7.0F, 0.0F, 1.0F));
               float radius = Mth.lerp(grow, 4.0F, SKY_CLOCK_MAX_RADIUS) * Mth.lerp(shrink, 1.0F, 0.14F);
               Entity victim = view.victim();
               Vec3 victimPos = interpolatedPosition(victim, partialTick);
               Vec3 awayDir = computeSkyClockAwayDir(bodyBasis(victim.getYRot()).forward, false);
               Vec3 center = victimPos.add(awayDir.scale(SKY_CLOCK_DISTANCE)).add(0.0, SKY_CLOCK_HEIGHT, 0.0);
               float phase = grow * 6.2831855F * 2.5F + shrink * 6.2831855F * 1.5F;
               int wholeSeconds = (int)(age / 12.0F);
               float steppedDegrees = (float)wholeSeconds * 30.0F;
               drawSkyClockGeometry(
                  pose, normal, skyBackdropConsumer, clockConsumer, minuteHandConsumer, hourHandConsumer,
                  center, awayDir, radius, alpha, age * 0.35F, phase, steppedDegrees
               );
            }
         }
      }
   }

   private static void renderAncientSkyClock(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer skyBackdropConsumer,
      VertexConsumer clockConsumer,
      VertexConsumer minuteHandConsumer,
      VertexConsumer hourHandConsumer,
      Vec3 center,
      Vec3 awayDir,
      float radius,
      float alpha,
      float age,
      TheWorldTimeStopVfx.ActiveEffect effect
   ) {
      float activationSpin = easeOutCubic(Mth.clamp((age - 0.45F) / 3.55F, 0.0F, 1.0F));
      float releaseAge = effect.releaseAgeTicks();
      float releaseSpin = releaseAge < 0.0F ? 0.0F : easeOutCubic(Mth.clamp(releaseAge / 20.0F, 0.0F, 1.0F));
      float phase = activationSpin * 6.2831855F * 4.0F + releaseSpin * 6.2831855F * 2.0F;
      float steppedDegrees = effect.steppedClockDegrees();
      drawSkyClockGeometry(
         pose, normal, skyBackdropConsumer, clockConsumer, minuteHandConsumer, hourHandConsumer,
         center, awayDir, radius, alpha, age, phase, steppedDegrees
      );
   }

   private static void drawSkyClockGeometry(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer skyBackdropConsumer,
      VertexConsumer clockConsumer,
      VertexConsumer minuteHandConsumer,
      VertexConsumer hourHandConsumer,
      Vec3 center,
      Vec3 awayDir,
      float radius,
      float alpha,
      float age,
      float phase,
      float steppedDegrees
   ) {
      Vec3 horizAway = safeDirection(new Vec3(awayDir.x, 0.0, awayDir.z));
      Vec3 skyRight = safeDirection(new Vec3(-horizAway.z, 0.0, horizAway.x));
      Vec3 skyUp = safeDirection(new Vec3(0.0, (double)Mth.cos(SKY_CLOCK_TILT_RAD), 0.0).add(horizAway.scale((double)(-Mth.sin(SKY_CLOCK_TILT_RAD)))));
      Vec3 faceNormal = safeDirection(skyRight.cross(skyUp));
      renderSkyClockBackdrop(pose, skyBackdropConsumer, center, skyRight, skyUp, faceNormal, radius, alpha, age);
      texturedQuadSingleSided(pose, normal, clockConsumer, center, skyRight, skyUp, radius, radius, -phase, 1.0F, 0.96F, 0.84F, 0.99F * alpha);
      float longHandAngle = phase + steppedDegrees * 0.017453292F;
      float shortHandAngle = phase + steppedDegrees * 0.017453292F / 12.0F;
      float skyMinuteLength = radius * MINUTE_HAND_LENGTH_SCALE * SKY_HAND_SIZE_MULTIPLIER;
      float skyMinuteWidth = radius * MINUTE_HAND_WIDTH_SCALE * SKY_HAND_SIZE_MULTIPLIER;
      float skyHourLength = radius * HOUR_HAND_LENGTH_SCALE * SKY_HAND_SIZE_MULTIPLIER;
      float skyHourWidth = radius * HOUR_HAND_WIDTH_SCALE * SKY_HAND_SIZE_MULTIPLIER;
      texturedPivotedHandDoubleSided(
         pose,
         normal,
         minuteHandConsumer,
         center.add(faceNormal.scale(0.45)),
         skyUp,
         skyRight,
         longHandAngle,
         skyMinuteLength,
         skyMinuteWidth,
         MINUTE_HAND_PIVOT_V,
         1.0F,
         1.0F,
         1.0F,
         0.99F * alpha
      );
      texturedPivotedHandDoubleSided(
         pose,
         normal,
         hourHandConsumer,
         center.add(faceNormal.scale(0.90)),
         skyUp,
         skyRight,
         shortHandAngle,
         skyHourLength,
         skyHourWidth,
         HOUR_HAND_PIVOT_V,
         1.0F,
         1.0F,
         1.0F,
         0.98F * alpha
      );
   }

   private static void renderSkyClockBackdrop(
      Matrix4f pose,
      VertexConsumer backdropConsumer,
      Vec3 center,
      Vec3 skyRight,
      Vec3 skyUp,
      Vec3 faceNormal,
      float radius,
      float alpha,
      float age
   ) {
      if (backdropConsumer == null || radius <= 0.01F || alpha <= 0.001F) {
         return;
      }

      int segments = 56;
      float pulse = 0.92F + 0.08F * Mth.sin(age * 0.65F);
      Vec3 discCenter = center.add(faceNormal.scale(-0.70));
      float innerR = radius * 0.96F;
      float rimOuterR = radius * 1.05F;
      float haloOuterR = radius * 1.24F;

      for (int i = 0; i < segments; i++) {
         float a0 = 6.2831855F * (float)i / (float)segments;
         float a1 = 6.2831855F * (float)(i + 1) / (float)segments;
         float c0 = Mth.cos(a0);
         float s0 = Mth.sin(a0);
         float c1 = Mth.cos(a1);
         float s1 = Mth.sin(a1);

         Vec3 dir0 = skyRight.scale((double)c0).add(skyUp.scale((double)s0));
         Vec3 dir1 = skyRight.scale((double)c1).add(skyUp.scale((double)s1));

         Vec3 p0Inner = discCenter.add(dir0.scale((double)innerR));
         Vec3 p1Inner = discCenter.add(dir1.scale((double)innerR));
         Vec3 p0Rim = discCenter.add(dir0.scale((double)rimOuterR));
         Vec3 p1Rim = discCenter.add(dir1.scale((double)rimOuterR));
         Vec3 p0Halo = discCenter.add(dir0.scale((double)haloOuterR));
         Vec3 p1Halo = discCenter.add(dir1.scale((double)haloOuterR));

         // Luminous moonlit dial face behind black Roman numerals
         quadDoubleSidedVertexAlpha(
            pose, backdropConsumer,
            discCenter, discCenter, p1Inner, p0Inner,
            0.97F, 0.94F, 0.84F, 0.48F * alpha * pulse,
            0.97F, 0.94F, 0.84F, 0.48F * alpha * pulse,
            0.95F, 0.91F, 0.78F, 0.36F * alpha * pulse,
            0.95F, 0.91F, 0.78F, 0.36F * alpha * pulse
         );
         // Crisp outer golden-moonlight rim ring
         quadDoubleSidedVertexAlpha(
            pose, backdropConsumer,
            p0Inner, p1Inner, p1Rim, p0Rim,
            1.0F, 0.96F, 0.82F, 0.72F * alpha * pulse,
            1.0F, 0.96F, 0.82F, 0.72F * alpha * pulse,
            0.96F, 0.95F, 0.88F, 0.62F * alpha * pulse,
            0.96F, 0.95F, 0.88F, 0.62F * alpha * pulse
         );
         // Soft outer celestial halo falloff
         quadDoubleSidedVertexAlpha(
            pose, backdropConsumer,
            p0Rim, p1Rim, p1Halo, p0Halo,
            0.86F, 0.92F, 1.0F, 0.38F * alpha * pulse,
            0.86F, 0.92F, 1.0F, 0.38F * alpha * pulse,
            0.86F, 0.92F, 1.0F, 0.0F,
            0.86F, 0.92F, 1.0F, 0.0F
         );
      }
   }

   private static void quadDoubleSidedVertexAlpha(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 a, Vec3 b, Vec3 c, Vec3 d,
      float ar, float ag, float ab, float aa,
      float br, float bg, float bb, float ba,
      float cr, float cg, float cb, float ca,
      float dr, float dg, float db, float da
   ) {
      vertex(pose, consumer, a, ar, ag, ab, aa);
      vertex(pose, consumer, b, br, bg, bb, ba);
      vertex(pose, consumer, c, cr, cg, cb, ca);
      vertex(pose, consumer, d, dr, dg, db, da);
      vertex(pose, consumer, d, dr, dg, db, da);
      vertex(pose, consumer, c, cr, cg, cb, ca);
      vertex(pose, consumer, b, br, bg, bb, ba);
      vertex(pose, consumer, a, ar, ag, ab, aa);
   }

   private static void renderFootShockwave(
      Matrix4f pose, Matrix3f normal, VertexConsumer footAirConsumer, Vec3 fixedFootCenter, float age, float releaseSpread, float releaseFade, long seed
   ) {
      float progress = Mth.clamp((age - 4.55F) / 5.0999994F, 0.0F, 1.0F);
      float envelope = smoothStep(progress) * releaseFade;
      if (!(progress <= 0.001F) && !(envelope <= 0.001F)) {
         float radius = Mth.lerp(easeOutCubic(progress), 0.28F, FOOT_AIR_QUAKE_MAX_RADIUS);
         radius *= 1.0F + releaseSpread * 0.34F;
         float rotation = noise01(seed, 130) * 6.2831855F;
         texturedQuadSingleSided(
            pose, normal, footAirConsumer, fixedFootCenter, WORLD_Z, WORLD_X, radius, radius, rotation, 0.92F, 0.95F, 1.0F, 0.68F * envelope
         );
      }
   }

   private static void renderBodyAirRings(
      Matrix4f pose, Matrix3f normal, VertexConsumer bodyAirConsumer, Vec3 fixedBodyCenter, float age, float releaseSpread, float releaseFade, long seed
   ) {
      for (int i = 0; i < 2; i++) {
         float startAge = 4.8300004F + (float)i * 0.46F;
         float growth = Mth.clamp((age - startAge) / (9.65F - startAge), 0.0F, 1.0F);
         if (!(growth <= 0.001F)) {
            float finalRadius = i == 0 ? BODY_AIR_OUTER_RADIUS : BODY_AIR_INNER_RADIUS;
            float radius = Mth.lerp(easeOutCubic(growth), 0.12F, finalRadius);
            radius *= 1.0F + releaseSpread * (i == 0 ? 0.42F : 0.56F);
            float yaw = noise01(seed, 180 + i) * 6.2831855F;
            Vec3 horizontal = safeDirection(new Vec3((double)Mth.cos(yaw), 0.0, (double)Mth.sin(yaw)));
            Vec3 verticalPlaneNormal = safeDirection(horizontal.cross(WORLD_UP));
            float tilt = noiseSigned(seed, 190 + i) * 30.0F * 0.017453292F;
            Vec3 tiltedUp = safeDirection(WORLD_UP.scale((double)Mth.cos(tilt)).add(verticalPlaneNormal.scale((double)Mth.sin(tilt))));
            float spread = easeOutCubic(growth);
            double travelDistance = (i == 0 ? 2.25 : 1.38) + (double)noise01(seed, 200 + i) * 0.55;
            double releaseDistance = (double)releaseSpread * (i == 0 ? 3.2 : 2.35);
            double verticalOffset = (double)noiseSigned(seed, 220 + i) * (0.28 + (double)spread * 0.52);
            Vec3 center = fixedBodyCenter.add(horizontal.scale(travelDistance * (double)spread + releaseDistance)).add(0.0, verticalOffset, 0.0);
            float spriteRotation = 3.1415927F + noiseSigned(seed, 230 + i) * 0.24F;
            float ringAlpha = (i == 0 ? 0.58F : 0.68F) * smoothStep(growth) * releaseFade;
            texturedQuadNoCull(pose, normal, bodyAirConsumer, center, horizontal, tiltedUp, radius, radius, spriteRotation, 0.9F, 0.93F, 0.98F, ringAlpha);
         }
      }
   }

   private static void renderBodyClock(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer clockConsumer,
      VertexConsumer minuteHandConsumer,
      VertexConsumer hourHandConsumer,
      Vec3 center,
      TheWorldTimeStopVfx.Basis basis,
      float radius,
      float alpha,
      float age
   ) {
      float openingSpin = easeOutCubic(Mth.clamp((age - 0.45F) / 3.55F, 0.0F, 1.0F));
      float collapseSpin = smoothStep(Mth.clamp((age - 7.4F) / 2.2499995F, 0.0F, 1.0F));
      float spin = (openingSpin - collapseSpin) * 6.2831855F;
      texturedQuadSingleSided(pose, normal, clockConsumer, center, basis.right, WORLD_UP, radius, radius, spin, 1.0F, 0.96F, 0.82F, 0.96F * alpha);
      texturedPivotedHandSingleSided(
         pose,
         normal,
         minuteHandConsumer,
         center.add(basis.forward.scale(0.085)),
         WORLD_UP,
         basis.right,
         spin,
         radius * MINUTE_HAND_LENGTH_SCALE * BODY_HAND_SIZE_MULTIPLIER,
         radius * MINUTE_HAND_WIDTH_SCALE * BODY_HAND_SIZE_MULTIPLIER,
         MINUTE_HAND_PIVOT_V,
         1.0F,
         1.0F,
         1.0F,
         0.99F * alpha
      );
      texturedPivotedHandSingleSided(
         pose,
         normal,
         hourHandConsumer,
         center.add(basis.forward.scale(0.165)),
         WORLD_UP,
         basis.right,
         spin,
         radius * HOUR_HAND_LENGTH_SCALE * BODY_HAND_SIZE_MULTIPLIER,
         radius * HOUR_HAND_WIDTH_SCALE * BODY_HAND_SIZE_MULTIPLIER,
         HOUR_HAND_PIVOT_V,
         1.0F,
         1.0F,
         1.0F,
         0.98F * alpha
      );
   }

   private static void renderConvergingDistortion(
      Matrix4f pose, VertexConsumer distortionConsumer, Vec3 bodyCenter, TheWorldTimeStopVfx.Basis basis, float progress, float alpha, float age, long seed
   ) {
      for (int i = 0; i < 9; i++) {
         float local = Mth.clamp(progress * 1.22F - (float)i * 0.027F, 0.0F, 1.0F);
         float outsideRadius = GROUND_CLOCK_MAX_RADIUS * (1.08F + (float)i * 0.075F);
         float radius = Mth.lerp(smoothStep(local), outsideRadius, 0.22F + (float)i * 0.045F);
         float phase = age * (0.42F + (float)i * 0.038F) + noise01(seed, i) * 6.2831855F;
         Vec3 axisA;
         Vec3 axisB;
         if (i % 3 == 0) {
            axisA = basis.right;
            axisB = WORLD_UP;
         } else if (i % 3 == 1) {
            axisA = WORLD_X;
            axisB = WORLD_Z;
         } else {
            TheWorldTimeStopVfx.Basis tilted = tiltedBasis(basis, -0.94F + (float)i * 0.27F);
            axisA = tilted.right;
            axisB = tilted.up;
         }

         renderWarpedRing(
            pose,
            distortionConsumer,
            bodyCenter,
            axisA,
            axisB,
            radius,
            0.034F + (float)i * 0.0045F,
            phase,
            0.82F,
            0.88F,
            1.0F,
            alpha * (0.15F + (float)i * 0.014F),
            72,
            seed + (long)i * 43L
         );
      }
   }

   private static void renderBodyStarBurst(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer starConsumer,
      Vec3 center,
      TheWorldTimeStopVfx.Basis basis,
      float alpha,
      float age,
      long seed,
      Vec3 cameraPosition
   ) {
      float pulse = 0.72F + 0.28F * Mth.sin(age * 2.2F);
      Vec3 front = center.add(basis.forward.scale(0.62));
      Vec3 cameraNormal = safeDirection(cameraPosition.subtract(front));
      Vec3 cameraRight = safeDirection(WORLD_UP.cross(cameraNormal));
      Vec3 cameraUp = safeDirection(cameraNormal.cross(cameraRight));
      texturedQuadNoCull(
         pose, normal, starConsumer, front, cameraRight, cameraUp, 1.56F * pulse, 1.56F * pulse, noise01(seed, 80) * 0.18F, 1.0F, 1.0F, 1.0F, 0.98F * alpha
      );

      for (int i = 0; i < 4; i++) {
         float angle = 6.2831855F * (float)i / 4.0F + noise01(seed, i + 84) * 0.42F;
         Vec3 sparkle = front.add(cameraRight.scale((double)Mth.cos(angle) * (1.1 + (double)i * 0.16)))
            .add(cameraUp.scale((double)Mth.sin(angle) * (0.78 + (double)i * 0.09)));
         float size = 0.34F + noise01(seed, i + 90) * 0.22F;
         texturedQuadNoCull(pose, normal, starConsumer, sparkle, cameraRight, cameraUp, size, size, angle * 0.18F, 0.92F, 0.95F, 1.0F, 0.58F * alpha);
      }
   }

   private static void texturedQuadSingleSided(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      float halfWidth,
      float halfHeight,
      float rotation,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      if (!(halfWidth <= 0.001F) && !(halfHeight <= 0.001F) && !(alpha <= 0.001F)) {
         Vec3 baseA = safeDirection(axisA);
         Vec3 baseB = safeDirection(axisB);
         Vec3 right = safeDirection(baseA.scale((double)Mth.cos(rotation)).add(baseB.scale((double)Mth.sin(rotation))));
         Vec3 up = safeDirection(baseB.scale((double)Mth.cos(rotation)).subtract(baseA.scale((double)Mth.sin(rotation))));
         Vec3 faceNormal = safeDirection(right.cross(up));
         Vec3 rightSize = right.scale((double)halfWidth);
         Vec3 upSize = up.scale((double)halfHeight);
         Vec3 topLeft = center.subtract(rightSize).add(upSize);
         Vec3 topRight = center.add(rightSize).add(upSize);
         Vec3 bottomRight = center.add(rightSize).subtract(upSize);
         Vec3 bottomLeft = center.subtract(rightSize).subtract(upSize);
         texturedVertex(pose, normalMatrix, consumer, topLeft, 0.0F, 0.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, topRight, 1.0F, 0.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, bottomRight, 1.0F, 1.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, bottomLeft, 0.0F, 1.0F, faceNormal, red, green, blue, alpha);
      }
   }

   private static void texturedQuadNoCull(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      float halfWidth,
      float halfHeight,
      float rotation,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      if (!(halfWidth <= 0.001F) && !(halfHeight <= 0.001F) && !(alpha <= 0.001F)) {
         texturedQuadSingleSided(pose, normalMatrix, consumer, center, axisA, axisB, halfWidth, halfHeight, rotation, red, green, blue, alpha);
      }
   }

   private static void texturedVertex(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 point,
      float u,
      float v,
      Vec3 faceNormal,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z)
         .color(Mth.clamp(red, 0.0F, 1.0F), Mth.clamp(green, 0.0F, 1.0F), Mth.clamp(blue, 0.0F, 1.0F), Mth.clamp(alpha, 0.0F, 1.0F))
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(15728880)
         .normal(normalMatrix, (float)faceNormal.x, (float)faceNormal.y, (float)faceNormal.z)
         .endVertex();
   }

   private static void texturedPivotedHandSingleSided(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 pivot,
      Vec3 axisA,
      Vec3 axisB,
      float angle,
      float canvasHeight,
      float canvasWidth,
      float pivotV,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      if (!(canvasHeight <= 0.001F) && !(canvasWidth <= 0.001F) && !(alpha <= 0.001F)) {
         Vec3 baseA = safeDirection(axisA);
         Vec3 baseB = safeDirection(axisB);
         Vec3 direction = safeDirection(baseA.scale((double)Mth.cos(angle)).add(baseB.scale((double)Mth.sin(angle))));
         Vec3 tangent = safeDirection(baseA.scale((double)(-Mth.sin(angle))).add(baseB.scale((double)Mth.cos(angle))));
         Vec3 faceNormal = safeDirection(tangent.cross(direction));
         float clampedPivotV = Mth.clamp(pivotV, 0.0F, 1.0F);
         Vec3 top = pivot.add(direction.scale((double)(canvasHeight * clampedPivotV)));
         Vec3 bottom = pivot.subtract(direction.scale((double)(canvasHeight * (1.0F - clampedPivotV))));
         Vec3 side = tangent.scale((double)(canvasWidth * 0.5F));
         Vec3 topLeft = top.subtract(side);
         Vec3 topRight = top.add(side);
         Vec3 bottomRight = bottom.add(side);
         Vec3 bottomLeft = bottom.subtract(side);
         texturedVertex(pose, normalMatrix, consumer, topLeft, 0.0F, 0.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, topRight, 1.0F, 0.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, bottomRight, 1.0F, 1.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, bottomLeft, 0.0F, 1.0F, faceNormal, red, green, blue, alpha);
      }
   }

   private static void texturedPivotedHandDoubleSided(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 pivot,
      Vec3 axisA,
      Vec3 axisB,
      float angle,
      float canvasHeight,
      float canvasWidth,
      float pivotV,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      if (!(canvasHeight <= 0.001F) && !(canvasWidth <= 0.001F) && !(alpha <= 0.001F)) {
         Vec3 baseA = safeDirection(axisA);
         Vec3 baseB = safeDirection(axisB);
         Vec3 direction = safeDirection(baseA.scale((double)Mth.cos(angle)).add(baseB.scale((double)Mth.sin(angle))));
         Vec3 tangent = safeDirection(baseA.scale((double)(-Mth.sin(angle))).add(baseB.scale((double)Mth.cos(angle))));
         Vec3 faceNormal = safeDirection(tangent.cross(direction));
         float clampedPivotV = Mth.clamp(pivotV, 0.0F, 1.0F);
         Vec3 top = pivot.add(direction.scale((double)(canvasHeight * clampedPivotV)));
         Vec3 bottom = pivot.subtract(direction.scale((double)(canvasHeight * (1.0F - clampedPivotV))));
         Vec3 side = tangent.scale((double)(canvasWidth * 0.5F));
         Vec3 topLeft = top.subtract(side);
         Vec3 topRight = top.add(side);
         Vec3 bottomRight = bottom.add(side);
         Vec3 bottomLeft = bottom.subtract(side);
         texturedVertex(pose, normalMatrix, consumer, topLeft, 0.0F, 0.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, topRight, 1.0F, 0.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, bottomRight, 1.0F, 1.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, bottomLeft, 0.0F, 1.0F, faceNormal, red, green, blue, alpha);
         Vec3 oppositeNormal = faceNormal.scale(-1.0);
         texturedVertex(pose, normalMatrix, consumer, bottomLeft, 0.0F, 1.0F, oppositeNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, bottomRight, 1.0F, 1.0F, oppositeNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, topRight, 1.0F, 0.0F, oppositeNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, topLeft, 0.0F, 0.0F, oppositeNormal, red, green, blue, alpha);
      }
   }

   private static void renderWarpedRing(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      float radius,
      float width,
      float phase,
      float red,
      float green,
      float blue,
      float alpha,
      int segments,
      long seed
   ) {
      if (!(radius <= 0.001F) && !(width <= 1.0E-4F) && !(alpha <= 0.001F)) {
         Vec3 a = safeDirection(axisA);
         Vec3 b = safeDirection(axisB);
         int count = Math.max(16, segments);

         for (int i = 0; i < count; i++) {
            if ((i + (int)(noise01(seed, 400) * 9.0F)) % 19 != 0) {
               float angle0 = 6.2831855F * (float)i / (float)count;
               float angle1 = 6.2831855F * (float)(i + 1) / (float)count;
               float wobble0 = 1.0F + 0.074F * Mth.sin(angle0 * 3.0F + phase) + 0.032F * Mth.sin(angle0 * 7.0F - phase * 1.7F);
               float wobble1 = 1.0F + 0.074F * Mth.sin(angle1 * 3.0F + phase) + 0.032F * Mth.sin(angle1 * 7.0F - phase * 1.7F);
               float localWidth0 = width * (0.72F + 0.55F * noise01(seed, 410 + i));
               float localWidth1 = width * (0.72F + 0.55F * noise01(seed, 411 + i));
               Vec3 direction0 = a.scale((double)Mth.cos(angle0)).add(b.scale((double)Mth.sin(angle0)));
               Vec3 direction1 = a.scale((double)Mth.cos(angle1)).add(b.scale((double)Mth.sin(angle1)));
               float radius0 = radius * wobble0;
               float radius1 = radius * wobble1;
               Vec3 p0o = center.add(direction0.scale((double)(radius0 + localWidth0)));
               Vec3 p1o = center.add(direction1.scale((double)(radius1 + localWidth1)));
               Vec3 p1i = center.add(direction1.scale((double)Math.max(0.001F, radius1 - localWidth1)));
               Vec3 p0i = center.add(direction0.scale((double)Math.max(0.001F, radius0 - localWidth0)));
               float shimmer = 0.58F + 0.42F * noise01(seed, 430 + i);
               quadDoubleSided(pose, consumer, p0o, p1o, p1i, p0i, red, green, blue, alpha * shimmer);
            }
         }
      }
   }

   private static void quadDoubleSided(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      quad(pose, consumer, a, b, c, d, red, green, blue, alpha);
      quad(pose, consumer, d, c, b, a, red, green, blue, alpha);
   }

   private static void quad(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      vertex(pose, consumer, a, red, green, blue, alpha);
      vertex(pose, consumer, b, red, green, blue, alpha);
      vertex(pose, consumer, c, red, green, blue, alpha);
      vertex(pose, consumer, d, red, green, blue, alpha);
   }

   private static void vertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z)
         .color(Mth.clamp(red, 0.0F, 1.0F), Mth.clamp(green, 0.0F, 1.0F), Mth.clamp(blue, 0.0F, 1.0F), Mth.clamp(alpha, 0.0F, 1.0F))
         .endVertex();
   }

   private static TheWorldTimeStopVfx.Basis bodyBasis(float yawDegrees) {
      float yaw = yawDegrees * 0.017453292F;
      Vec3 forward = safeDirection(new Vec3((double)(-Mth.sin(yaw)), 0.0, (double)Mth.cos(yaw)));
      Vec3 right = safeDirection(new Vec3(forward.z, 0.0, -forward.x));
      return new TheWorldTimeStopVfx.Basis(right, WORLD_UP, forward);
   }

   private static TheWorldTimeStopVfx.Basis tiltedBasis(TheWorldTimeStopVfx.Basis basis, float tilt) {
      Vec3 right = safeDirection(basis.right.scale((double)Mth.cos(tilt)).add(basis.up.scale((double)Mth.sin(tilt))));
      Vec3 up = safeDirection(basis.up.scale((double)Mth.cos(tilt)).subtract(basis.right.scale((double)Mth.sin(tilt))));
      return new TheWorldTimeStopVfx.Basis(right, up, safeDirection(right.cross(up)));
   }

   private static Vec3 rotateInPlane(Vec3 axisA, Vec3 axisB, float angle) {
      return safeDirection(axisA.scale((double)Mth.cos(angle)).add(axisB.scale((double)Mth.sin(angle))));
   }

   private static Vec3 interpolatedPosition(Entity entity, float partialTick) {
      float partial = Mth.clamp(partialTick, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)partial, entity.xOld, entity.getX()),
         Mth.lerp((double)partial, entity.yOld, entity.getY()),
         Mth.lerp((double)partial, entity.zOld, entity.getZ())
      );
   }

   private static void updateEffectScreenCenter(Minecraft minecraft, Camera camera, TheWorldTimeStopVfx.ActiveEffect effect, float partialTick) {
      if (minecraft.level != null) {
         Entity caster = minecraft.level.getEntity(effect.casterEntityId);
         Vec3 worldBodyCenter = caster == null
            ? effect.bodyCenter
            : interpolatedPosition(caster, partialTick).add(0.0, (double)caster.getBbHeight() * 0.52, 0.0);
         Vec3 relative = worldBodyCenter.subtract(camera.getPosition());
         Quaternionf inverseCameraRotation = new Quaternionf(camera.rotation()).conjugate();
         Vector3f viewPosition = new Vector3f((float)relative.x, (float)relative.y, (float)relative.z).rotate(inverseCameraRotation);
         float depth = -viewPosition.z();
         if (depth <= 0.05F) {
            effect.screenCenterU = 0.5F;
            effect.screenCenterV = 0.5F;
         } else {
            int width = Math.max(1, minecraft.getWindow().getWidth());
            int height = Math.max(1, minecraft.getWindow().getHeight());
            float aspect = (float)width / (float)height;
            double fovDegrees = (double)((Integer)minecraft.options.fov().get()).intValue();
            float tanHalfFov = Math.max(0.001F, (float)Math.tan(Math.toRadians(fovDegrees) * 0.5));
            float ndcX = viewPosition.x() / (depth * tanHalfFov * aspect);
            float ndcY = viewPosition.y() / (depth * tanHalfFov);
            effect.screenCenterU = Mth.clamp(0.5F + ndcX * 0.5F, -0.25F, 1.25F);
            effect.screenCenterV = Mth.clamp(0.5F - ndcY * 0.5F, -0.25F, 1.25F);
         }
      }
   }

   private static Vec3 safeDirection(Vec3 value) {
      return value != null && !(value.lengthSqr() < 1.0E-10) ? value.normalize() : WORLD_UP;
   }

   private static float burstEnvelope(float age, float start, float end) {
      if (!(age < start) && !(age > end)) {
         float p = (age - start) / Math.max(0.001F, end - start);
         float in = smoothStep(Mth.clamp(p / 0.2F, 0.0F, 1.0F));
         float out = smoothStep(Mth.clamp((1.0F - p) / 0.3F, 0.0F, 1.0F));
         return in * out;
      } else {
         return 0.0F;
      }
   }

   private static float introSequenceAge(float realAgeTicks) {
      return Math.max(0.0F, realAgeTicks) * 10.0F / Math.max(1.0F, 30.0F);
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static float easeOutCubic(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      float u = 1.0F - t;
      return 1.0F - u * u * u;
   }

   private static float easeOutBack(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F) - 1.0F;
      float c1 = 1.70158F;
      float c3 = c1 + 1.0F;
      return 1.0F + c3 * t * t * t + c1 * t * t;
   }

   private static float noiseSigned(long seed, int index) {
      return noise01(seed, index) * 2.0F - 1.0F;
   }

   private static float noise01(long seed, int index) {
      long x = seed + -7046029254386353131L * ((long)index + 1L);
      x ^= x >>> 30;
      x *= -4658895280553007687L;
      x ^= x >>> 27;
      x *= -7723592293110705685L;
      x ^= x >>> 31;
      return (float)(x & 16777215L) / 1.6777215E7F;
   }

   private static final class ActiveEffect {
      private final int casterEntityId;
      private final int standEntityId;
      private final boolean longCast;
      private final int stoppedDurationTicks;
      private final Vec3 origin;
      private final Vec3 bodyCenter;
      private final float casterYaw;
      private final long seed;
      private final long startedNanos;
      private final boolean screenOnly;
      private final int clockStepCount;
      private final float clockStartDegrees;
      private volatile long releaseStartedNanos;
      private volatile int clockWholeSecond;
      private volatile int remainingTicks;
      private volatile float clockFromDegrees;
      private volatile float clockTargetDegrees;
      private volatile long clockStepStartedNanos;
      private volatile float screenCenterU = 0.5F;
      private volatile float screenCenterV = 0.5F;

      private ActiveEffect(
         int casterEntityId,
         int standEntityId,
         boolean longCast,
         int stoppedDurationTicks,
         Vec3 origin,
         float casterYaw,
         long seed,
         long startedNanos,
         boolean screenOnly
      ) {
         this.casterEntityId = casterEntityId;
         this.standEntityId = standEntityId;
         this.longCast = longCast;
         this.stoppedDurationTicks = Math.max(1, stoppedDurationTicks);
         this.origin = origin;
         this.bodyCenter = origin.add(0.0, 1.05, 0.0);
         this.casterYaw = casterYaw;
         this.seed = seed;
         this.startedNanos = startedNanos;
         this.screenOnly = screenOnly;
         this.clockStepCount = Math.max(0, (this.stoppedDurationTicks - 1) / 20);
         this.clockStartDegrees = (float)(-this.clockStepCount) * 30.0F;
         this.clockFromDegrees = this.clockStartDegrees;
         this.clockTargetDegrees = this.clockStartDegrees;
         this.remainingTicks = this.stoppedDurationTicks;
      }

      private synchronized void syncRemainingTicks(int remainingTicks) {
         int remaining = Mth.clamp(remainingTicks, 0, this.stoppedDurationTicks);
         this.remainingTicks = remaining;
         int elapsedTicks = Math.max(0, this.stoppedDurationTicks - remaining);
         int wholeSecond = Math.min(this.clockStepCount, elapsedTicks / 20);
         if (wholeSecond > this.clockWholeSecond) {
            long now = System.nanoTime();
            this.clockFromDegrees = this.steppedClockDegrees(now);
            this.clockWholeSecond = wholeSecond;
            this.clockTargetDegrees = this.clockStartDegrees + (float)wholeSecond * 30.0F;
            this.clockStepStartedNanos = now;
         }
      }

      private float steppedClockDegrees() {
         return this.steppedClockDegrees(System.nanoTime());
      }

      private float steppedClockDegrees(long now) {
         long stepStarted = this.clockStepStartedNanos;
         if (stepStarted == 0L) {
            return this.clockTargetDegrees;
         } else {
            float stepAgeTicks = Math.max(0.0F, (float)(now - stepStarted) / 5.0E7F);
            float progress = Mth.clamp(stepAgeTicks / 6.0F, 0.0F, 1.0F);
            return Mth.lerp(TheWorldTimeStopVfx.easeOutBack(progress), this.clockFromDegrees, this.clockTargetDegrees);
         }
      }

      private float ageTicks() {
         return Math.max(0.0F, (float)(System.nanoTime() - this.startedNanos) / 5.0E7F);
      }

      private float releaseAgeTicks() {
         long release = this.releaseStartedNanos;
         return release == 0L ? -1.0F : Math.max(0.0F, (float)(System.nanoTime() - release) / 5.0E7F);
      }

      private float grayCircleRadius() {
         if (!this.screenOnly) {
            return 1.35F;
         } else {
            float expansion = TheWorldTimeStopVfx.smoothStep(Mth.clamp(this.ageTicks() / 2.5F, 0.0F, 1.0F));
            float shrinkWindow = Math.max(1.0F, Math.min(8.0F, (float)this.stoppedDurationTicks));
            float preRelease = TheWorldTimeStopVfx.smoothStep(Mth.clamp((float)this.remainingTicks / shrinkWindow, 0.0F, 1.0F));
            float releaseAge = this.releaseAgeTicks();
            float releaseEnvelope = releaseAge < 0.0F ? 1.0F : 1.0F - TheWorldTimeStopVfx.smoothStep(Mth.clamp(releaseAge / 20.0F, 0.0F, 1.0F));
            return 1.35F * expansion * preRelease * releaseEnvelope;
         }
      }
   }

   private static record Basis(Vec3 right, Vec3 up, Vec3 forward) {
   }

   private static final class VfxRenderType extends RenderType {
      private VfxRenderType(
         String name, VertexFormat format, Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState
      ) {
         super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
         throw new IllegalStateException("VfxRenderType is a static RenderType factory");
      }

      private static RenderType createDepthSafeTranslucent(String name, ResourceLocation texture) {
         CompositeState state = CompositeState.builder()
            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
            .setTextureState(new TextureStateShard(texture, true, false))
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setLightmapState(LIGHTMAP)
            .setOverlayState(OVERLAY)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, 512, false, true, state);
      }
   }
}
