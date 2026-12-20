package com.jojo.mod.client.finale;

import com.jojo.mod.cinematic.RaceFinaleSpline;
import com.jojo.mod.cinematic.RaceFinaleTimeline;
import com.jojo.mod.client.animation.ClientPlayerAnimationHandler;
import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.effect.JojoAnimePaletteVfx;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.GyroZeppeliEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HumanStandUserEntity;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.network.S2CRaceFinaleStartPacket;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.RenderTickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * Director principal puramente client-side para la cinematica del tramo final de la Steel Ball Run:
 * - Reloj en milisegundos sincronizado al audio (audioElapsedSeconds).
 * - Oculta HUD vanilla y entidades reales, bloquea controles y orquesta PlayerAnimator + actores.
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class RaceFinaleClientDirector {
   private static boolean active = false;
   private static String winnerName = "Johnny";
   private static int winnerSlot = 0;
   private static float startOffsetSeconds = 0.0F;
   private static Vec3 originPos = Vec3.ZERO;
   private static Vec3 raceDir = new Vec3(0.0, 0.0, 1.0);
   private static Vec3 finishPos = Vec3.ZERO;
   private static RaceFinaleSpline activeSpline = null;
   private static boolean debugMode = false;

   private static long lastClockNanos = 0L;
   private static float audioElapsedSeconds = 0.0F;
   private static boolean wasPaused = false;
   private static boolean effortAnimTriggered = false;
   private static SoundInstance activeMusic = null;

   private static final RaceFinaleActorPool ACTOR_POOL = new RaceFinaleActorPool();

   private RaceFinaleClientDirector() {
   }

   public static void handlePacket(S2CRaceFinaleStartPacket pkt) {
      if (pkt == null || !pkt.active()) {
         stop();
         return;
      }
      start(pkt);
   }

   private static void start(S2CRaceFinaleStartPacket pkt) {
      stop();
      RaceCinematicClientState.clear();
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.level == null || mc.player == null) {
         return;
      }

      active = true;
      winnerName = pkt.winnerName();
      winnerSlot = Mth.clamp(pkt.winnerSlot(), 0, 5);
      startOffsetSeconds = Mth.clamp(pkt.startSeconds(), 0.0F, RaceFinaleTimeline.TOTAL_DURATION_SEC - 1.5F);
      originPos = pkt.originPos();
      raceDir = pkt.raceDir().lengthSqr() > 1.0E-5 ? pkt.raceDir().normalize() : new Vec3(0.0, 0.0, 1.0);
      finishPos = pkt.finishPos();
      debugMode = pkt.debugMode();
      List<Vec3> wps = pkt.splineWaypoints();
      activeSpline = (wps != null && wps.size() >= 2)
         ? new RaceFinaleSpline(wps)
         : new RaceFinaleSpline(List.of(originPos, finishPos.lengthSqr() > 1.0 ? finishPos : originPos.add(raceDir.scale(80.0))));

      audioElapsedSeconds = startOffsetSeconds;
      lastClockNanos = System.nanoTime();
      wasPaused = false;
      effortAnimTriggered = audioElapsedSeconds >= RaceFinaleTimeline.DROP_SEC;

      ACTOR_POOL.init(mc, activeSpline, winnerSlot, startOffsetSeconds);
      RaceFinaleWinnerTrailRenderer.reset();

      if (ACTOR_POOL.getRider(0) instanceof RemotePlayer rp) {
         String anim = effortAnimTriggered ? "jockey_effort" : "jockey_ride";
         ClientPlayerAnimationHandler.playRaceFinaleAnimation(rp, anim, 6);
      }

      mc.getMusicManager().stopPlaying();
      SeekingOggSoundInstance sound = new SeekingOggSoundInstance(startOffsetSeconds);
      mc.getSoundManager().play(sound);
      activeMusic = sound;
   }

   public static void stop() {
      if (activeMusic != null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc != null && mc.getSoundManager() != null) {
            mc.getSoundManager().stop(activeMusic);
         }
         activeMusic = null;
      }
      if (ACTOR_POOL.getRider(0) instanceof RemotePlayer rp) {
         ClientPlayerAnimationHandler.stopRaceFinaleAnimation(rp, 0);
      }
      ACTOR_POOL.clear();
      RaceFinaleWinnerTrailRenderer.reset();
      JojoAnimePaletteVfx.forceCleanup();
      RaceFinaleCamera.forceRestore(Minecraft.getInstance());
      active = false;
      activeSpline = null;
      debugMode = false;
      audioElapsedSeconds = 0.0F;
      effortAnimTriggered = false;
   }

   public static boolean isActive() {
      return active;
   }

   public static float getAudioElapsedSeconds() {
      return audioElapsedSeconds;
   }

   public static String getWinnerName() {
      return winnerName;
   }

   public static int getWinnerSlot() {
      return winnerSlot;
   }

   public static Vec3 getOriginPos() {
      return originPos;
   }

   public static Vec3 getFinishPos() {
      return finishPos;
   }

   public static RaceFinaleSpline getSpline() {
      return activeSpline;
   }

   public static boolean isDebugMode() {
      return debugMode;
   }

   public static RaceFinaleActorPool getActorPool() {
      return ACTOR_POOL;
   }

   @SubscribeEvent
   public static void onRenderTick(RenderTickEvent event) {
      if (event.phase != Phase.START || !active) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) {
         stop();
         return;
      }
      long now = System.nanoTime();
      if (mc.isPaused()) {
         wasPaused = true;
         lastClockNanos = now;
         return;
      }
      if (wasPaused) {
         wasPaused = false;
         lastClockNanos = now;
         return;
      }
      float deltaSec = Math.min(0.1F, Math.max(0.0F, (float)(now - lastClockNanos) / 1.0E9F));
      lastClockNanos = now;
      audioElapsedSeconds += deltaSec;

      if (audioElapsedSeconds >= RaceFinaleTimeline.TOTAL_DURATION_SEC) {
         stop();
         return;
      }

      if (!effortAnimTriggered && audioElapsedSeconds >= RaceFinaleTimeline.DROP_SEC) {
         effortAnimTriggered = true;
         if (ACTOR_POOL.getRider(0) instanceof RemotePlayer rp) {
            ClientPlayerAnimationHandler.playRaceFinaleAnimation(rp, "jockey_effort", 7);
         }
      }

      float deltaTicks = deltaSec * 20.0F;
      ACTOR_POOL.updateFrame(mc, audioElapsedSeconds, deltaSec, deltaTicks);
      RaceFinaleWinnerTrailRenderer.sampleFrame(mc, audioElapsedSeconds, deltaSec);
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase != Phase.END || !active) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) {
         stop();
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
      if (!active) {
         return;
      }
      LivingEntity entity = event.getEntity();
      if (!ACTOR_POOL.isActor(entity)) {
         Minecraft mc = Minecraft.getInstance();
         if (entity == mc.player
            || entity instanceof Horse
            || entity instanceof GyroZeppeliEntity
            || entity instanceof FukoEntity
            || entity instanceof YefriEntity
            || entity instanceof HabitantEntity
            || entity instanceof HumanStandUserEntity) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (!active || event.getStage() != Stage.AFTER_ENTITIES) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return;
      }
      Vec3 camPos = event.getCamera().getPosition();
      BufferSource buffers = mc.renderBuffers().bufferSource();
      event.getPoseStack().pushPose();
      event.getPoseStack().translate(-camPos.x, -camPos.y, -camPos.z);
      try {
         ACTOR_POOL.renderAll(mc, event.getPoseStack(), buffers, event.getPartialTick());
      } finally {
         event.getPoseStack().popPose();
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onMovementInput(MovementInputUpdateEvent event) {
      if (!active) {
         return;
      }
      Input in = event.getInput();
      if (in != null) {
         in.leftImpulse = 0.0F;
         in.forwardImpulse = 0.0F;
         in.up = false;
         in.down = false;
         in.left = false;
         in.right = false;
         in.jumping = false;
         in.shiftKeyDown = false;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onInteractionKey(InteractionKeyMappingTriggered event) {
      if (active) {
         event.setCanceled(true);
         event.setSwingHand(false);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onOverlayPre(RenderGuiOverlayEvent.Pre event) {
      if (active) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      stop();
   }
}
