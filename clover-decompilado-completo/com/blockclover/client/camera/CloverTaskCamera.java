package com.blockclover.client.camera;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.combat.ComboOneFirstPerson;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.exam.ClientKikka;
import com.blockclover.client.farming.FarmGesture;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.farming.FarmSites;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class CloverTaskCamera {
   private static long lastNanos;
   private static double zoom;
   private static double easedZoom;
   private static boolean taskActive;
   @Nullable
   private static CloverCameraPolicy.Perspective returnPerspective;
   private static boolean converging;
   private static float convergeYawDelta;
   private static float convergePitchDelta;
   private static double convergeStartEased;
   private static boolean qaAllowFirstPerson;

   private CloverTaskCamera() {
   }

   public static void setQaAllowFirstPerson(boolean allow) {
      qaAllowFirstPerson = allow;
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, e -> enforceOnTick());
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, e -> {
         LocalPlayer viewer = Minecraft.getInstance().player;
         if (viewer != null && viewer.getId() == ((AvatarRenderState)e.getRenderState()).id && hidesLocalPlayer(viewer)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, e -> {
         if (e.getName().equals(VanillaGuiLayers.CROSSHAIR) && showsTaskCrosshair(Minecraft.getInstance().player)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, CloverTaskCamera::onRenderHand);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, CloverTaskCamera::onAttackOrPick);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOW, CloverTaskCamera::onUnclaimedUse);
      NeoForge.EVENT_BUS.addListener(e -> reset());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            reset();
         }
      });
   }

   public static boolean inTask() {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      return player != null
            && mc.level != null
            && player.isAlive()
            && !player.isSpectator()
            && !ClientCeremony.active()
            && !ClientRevchiCutscene.active()
            && !ClientKikka.active()
         ? KitchenInput.list() || KitchenCooks.own() != null || UnlockMoment.cameraIn()
         : false;
   }

   public static boolean blocksCombat() {
      return inTask() || UnlockMoment.active();
   }

   public static boolean ownsCustomFirstPerson() {
      Minecraft mc = Minecraft.getInstance();
      return inTask() && !CloverClientConfig.previewingFraming() && mc.player != null && mc.getCameraEntity() == mc.player;
   }

   public static boolean hidesLocalPlayer(@Nullable Entity entity) {
      Minecraft mc = Minecraft.getInstance();
      return entity instanceof LocalPlayer player
            && player == mc.player
            && mc.getCameraEntity() == player
            && !player.isSpectator()
            && !CloverClientConfig.previewingFraming()
            && !ClientCeremony.active()
            && !ClientRevchiCutscene.active()
            && !ClientKikka.active()
         ? CloverCameraPolicy.hidesLocalPlayer(easedZoom)
         : false;
   }

   public static boolean showsTaskCrosshair(@Nullable Entity entity) {
      Minecraft mc = Minecraft.getInstance();
      return entity instanceof LocalPlayer player
         && player == mc.player
         && mc.getCameraEntity() == player
         && !player.isSpectator()
         && !CloverClientConfig.previewingFraming()
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && !ClientKikka.active()
         && (CloverCameraPolicy.settledFirstPerson(zoom, taskActive) || CloverCameraPolicy.transitioning(zoom, taskActive));
   }

   public static double easedZoom(@Nullable Entity entity) {
      Minecraft mc = Minecraft.getInstance();
      return entity instanceof LocalPlayer player
            && player == mc.player
            && mc.getCameraEntity() == player
            && !player.isSpectator()
            && !CloverClientConfig.previewingFraming()
            && !ClientCeremony.active()
            && !ClientRevchiCutscene.active()
            && !ClientKikka.active()
         ? easedZoom
         : 0.0;
   }

   public static boolean transitioning(@Nullable Entity entity) {
      Minecraft mc = Minecraft.getInstance();
      return entity instanceof LocalPlayer player
            && player == mc.player
            && mc.getCameraEntity() == player
            && !player.isSpectator()
            && !CloverClientConfig.previewingFraming()
            && !ClientCeremony.active()
            && !ClientRevchiCutscene.active()
            && !ClientKikka.active()
         ? CloverCameraPolicy.transitioning(zoom, taskActive)
         : false;
   }

   public static void beginFrame() {
      long nanos = System.nanoTime();
      double dt = lastNanos == 0L ? 0.0 : Math.clamp((nanos - lastNanos) * 1.0E-9, 0.0, 0.1);
      lastNanos = nanos;
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player == null || mc.level == null) {
         easedZoom = 0.0;
         zoom = 0.0;
         taskActive = false;
         returnPerspective = null;
         clearConvergence();
      } else if (player.isSpectator()) {
         easedZoom = 0.0;
         zoom = 0.0;
         taskActive = false;
         returnPerspective = null;
         clearConvergence();
      } else if (!qaAllowFirstPerson
         && mc.getCameraEntity() == player
         && !CloverClientConfig.previewingFraming()
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && !ClientKikka.active()) {
         syncTaskTransition(mc, player);
         if (mc.isPaused()) {
            easedZoom = CloverCameraPolicy.ease(zoom);
         } else {
            double prevEased = easedZoom;
            zoom = CloverCameraPolicy.stepZoom(zoom, taskActive, dt);
            easedZoom = CloverCameraPolicy.ease(zoom);
            if (converging && taskActive) {
               double step = CloverCameraPolicy.convergenceStep(prevEased, easedZoom, convergeStartEased);
               if (step > 0.0) {
                  float dYaw = (float)(convergeYawDelta * step);
                  float dPitch = (float)(convergePitchDelta * step);
                  float nextYaw = player.getYRot() + dYaw;
                  float nextPitch = Mth.clamp(player.getXRot() + dPitch, -90.0F, 90.0F);
                  float appliedPitch = nextPitch - player.getXRot();
                  player.setYRot(nextYaw);
                  player.yRotO += dYaw;
                  player.setXRot(nextPitch);
                  player.xRotO += appliedPitch;
               }

               if (easedZoom >= 0.999999) {
                  clearConvergence();
               }
            }

            applyCameraType(mc, player);
         }
      }
   }

   private static void enforceOnTick() {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null
         && mc.level != null
         && !player.isSpectator()
         && !qaAllowFirstPerson
         && mc.getCameraEntity() == player
         && !CloverClientConfig.previewingFraming()
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && !ClientKikka.active()) {
         syncTaskTransition(mc, player);
         applyCameraType(mc, player);
      }
   }

   private static boolean inStoveTask(LocalPlayer player) {
      return player.isAlive()
         && !player.isSpectator()
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && !ClientKikka.active()
         && (KitchenInput.list() || KitchenCooks.own() != null);
   }

   private static void syncTaskTransition(Minecraft mc, LocalPlayer player) {
      boolean nowActive = inTask();
      if (!taskActive && nowActive) {
         if (returnPerspective == null) {
            returnPerspective = CloverCameraPolicy.enforceOutsideTask(toPolicy(mc.options.getCameraType()), false);
         }

         beginStoveConvergence(player);
      } else if (taskActive && !nowActive) {
         clearConvergence();
      }

      taskActive = nowActive;
   }

   private static void beginStoveConvergence(LocalPlayer player) {
      clearConvergence();
      if (inStoveTask(player) && CloverShoulderAim.active(player)) {
         double startEase = CloverCameraPolicy.ease(zoom);
         if (!(1.0 - startEase < 0.05)) {
            Vec3 focus = FarmSites.stoveFocus(player, CloverShoulderAim.ray(player));
            Vec3 toFocus = focus.subtract(player.getEyePosition(1.0F));
            if (!(toFocus.lengthSqr() < 1.0E-4)) {
               float[] target = CloverAimMath.rotation(toFocus);
               double dYaw = CloverCameraPolicy.clampConvergenceDelta(Mth.wrapDegrees(target[0] - player.getYRot()), 120.0);
               double dPitch = CloverCameraPolicy.clampConvergenceDelta(target[1] - player.getXRot(), 85.0);
               if (!(Math.abs(dYaw) < 0.05) || !(Math.abs(dPitch) < 0.05)) {
                  convergeYawDelta = (float)dYaw;
                  convergePitchDelta = (float)dPitch;
                  convergeStartEased = startEase;
                  converging = true;
               }
            }
         }
      }
   }

   private static void clearConvergence() {
      converging = false;
      convergeYawDelta = 0.0F;
      convergePitchDelta = 0.0F;
      convergeStartEased = 0.0;
   }

   private static void applyCameraType(Minecraft mc, LocalPlayer player) {
      CameraType current = mc.options.getCameraType();
      CameraType wanted;
      if (CloverCameraPolicy.settledFirstPerson(zoom, taskActive)) {
         wanted = CameraType.FIRST_PERSON;
      } else if (taskActive || CloverCameraPolicy.transitioning(zoom, taskActive)) {
         wanted = CameraType.THIRD_PERSON_BACK;
      } else if (returnPerspective != null) {
         wanted = fromPolicy(CloverCameraPolicy.restorePerspective(returnPerspective, false));
         returnPerspective = null;
      } else {
         wanted = fromPolicy(CloverCameraPolicy.enforceOutsideTask(toPolicy(current), false));
      }

      if (wanted != current) {
         mc.options.setCameraType(wanted);
         if (wanted.isFirstPerson() != current.isFirstPerson()) {
            mc.gameRenderer.checkEntityPostEffect(wanted.isFirstPerson() ? mc.getCameraEntity() : null);
         }
      }
   }

   public static CameraType togglePerspective(CameraType current) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      boolean spectator = player != null && player.isSpectator();
      boolean locked = !spectator && (inTask() || zoom > 1.0E-6);
      return fromPolicy(CloverCameraPolicy.toggle(toPolicy(current), locked, spectator));
   }

   public static CameraType sanitizeRestore(CameraType candidate) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      boolean spectator = player != null && player.isSpectator();
      return !spectator && !CloverCameraPolicy.settledFirstPerson(zoom, inTask())
         ? fromPolicy(CloverCameraPolicy.enforceOutsideTask(toPolicy(candidate), false))
         : candidate;
   }

   private static void onRenderHand(RenderHandEvent event) {
      if (ownsCustomFirstPerson()) {
         event.setCanceled(true);
         Minecraft mc = Minecraft.getInstance();
         LocalPlayer player = mc.player;
         if (player != null && mc.level != null && !player.isInvisible()) {
            double now = (double)mc.level.getGameTime() + event.getPartialTick();
            FarmGesture farm = FarmGesture.sample(player.getId(), now, player.getMainArm());
            if (farm != null && farm.cook()) {
               boolean main = event.getHand() == InteractionHand.MAIN_HAND;
               HumanoidArm arm = main ? player.getMainArm() : player.getMainArm().getOpposite();
               ComboOneFirstPerson.drawCookingArm(event, player, arm, farm.arm(main));
            }
         }
      }
   }

   private static void onAttackOrPick(InteractionKeyMappingTriggered event) {
      if (blocksCombat() && (event.isAttack() || event.isPickBlock())) {
         event.setSwingHand(false);
         event.setCanceled(true);
      }
   }

   private static void onUnclaimedUse(InteractionKeyMappingTriggered event) {
      if (blocksCombat() && event.isUseItem()) {
         event.setSwingHand(false);
         event.setCanceled(true);
      }
   }

   public static double[] state() {
      return new double[]{zoom, easedZoom, taskActive ? 1.0 : 0.0};
   }

   static void reset() {
      lastNanos = 0L;
      zoom = 0.0;
      easedZoom = 0.0;
      taskActive = false;
      returnPerspective = null;
      qaAllowFirstPerson = false;
      clearConvergence();
      Minecraft mc = Minecraft.getInstance();
      if (mc != null && mc.options != null && mc.options.getCameraType().isFirstPerson()) {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      }
   }

   private static CloverCameraPolicy.Perspective toPolicy(CameraType type) {
      return switch (type) {
         case FIRST_PERSON -> CloverCameraPolicy.Perspective.FIRST;
         case THIRD_PERSON_BACK -> CloverCameraPolicy.Perspective.BACK;
         case THIRD_PERSON_FRONT -> CloverCameraPolicy.Perspective.FRONT;
         default -> throw new MatchException(null, null);
      };
   }

   private static CameraType fromPolicy(CloverCameraPolicy.Perspective perspective) {
      return switch (perspective) {
         case FIRST -> CameraType.FIRST_PERSON;
         case BACK -> CameraType.THIRD_PERSON_BACK;
         case FRONT -> CameraType.THIRD_PERSON_FRONT;
      };
   }
}
