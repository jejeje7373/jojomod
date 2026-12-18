package com.blockclover.client.camera;

import com.blockclover.BlockClover;
import com.blockclover.client.BlockCloverClient;
import com.blockclover.client.CloverPressGate;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.magic.ClientMarsEffects;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class CloverShoulderCamera {
   public static final KeyMapping SWAP_SHOULDER = new KeyMapping("key.blockclover.swap_shoulder", -1, BlockCloverClient.KEYS);
   private static boolean qaDisableShoulder;
   @Nullable
   private static Entity qaDefender;

   private CloverShoulderCamera() {
   }

   public static void setQaDisableShoulder(boolean disable) {
      qaDefender = null;
      qaDisableShoulder = disable;
      CloverFollowCamera.reset();
   }

   public static void setQaDefender(Entity defender) {
      qaDefender = defender;
   }

   public static boolean qaDefenderShoulder(Entity entity) {
      return qaDefender != null && entity == qaDefender;
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(event -> event.register(SWAP_SHOULDER));
      modBus.addListener(e -> e.registerAbove(VanillaGuiLayers.CROSSHAIR, BlockClover.id("shoulder_crosshair"), CloverCrosshair::draw));
      CloverFacing.register(modBus);
      ComboOneCamera.register(modBus);
      CloverTaskCamera.register();
      NeoForge.EVENT_BUS.addListener(CloverShoulderCamera::onCameraAngles);
      NeoForge.EVENT_BUS.addListener(CloverShoulderCamera::onCameraDistance);
      NeoForge.EVENT_BUS.addListener(e -> {
         qaDisableShoulder = false;
         qaDefender = null;
         CloverClientConfig.clearFramingPreview();
         CloverFollowCamera.reset();
         CloverShoulderAim.reset();
         CloverDodgeCamera.reset();
         CloverFacing.reset();
         CloverTaskCamera.reset();
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (CloverPressGate.fresh(SWAP_SHOULDER) && Minecraft.getInstance().gui.screen() == null) {
            CloverClientConfig.swapShoulder();
         }
      });
   }

   public static boolean applies(@Nullable Entity entity) {
      Minecraft mc = Minecraft.getInstance();
      return !qaDisableShoulder
         && CloverClientConfig.shoulderCamera()
         && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
         && entity instanceof LocalPlayer player
         && player == mc.player
         && mc.getCameraEntity() == player
         && !player.isPassenger()
         && !player.isSleeping()
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active();
   }

   private static void onCameraAngles(ComputeCameraAngles event) {
      float tilt = CloverClientConfig.cameraTilt();
      if (tilt > 0.0F && applies(event.getCamera().entity())) {
         double scale = 1.0 - CloverTaskCamera.easedZoom(event.getCamera().entity());
         if (scale > 0.0) {
            event.setPitch(CloverCameraMath.cameraPitch(event.getPitch(), (float)(tilt * scale)));
         }
      }
   }

   private static void onCameraDistance(CalculateDetachedCameraDistanceEvent event) {
      if (!event.isCameraFlipped() && applies(event.getCamera().entity())) {
         float distance = CloverCameraMath.distance(event.getDistance(), (float)CloverClientConfig.cameraDistance());
         if (event.getCamera().entity() instanceof LivingEntity rider) {
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            distance += (float)(1.6 * (ClientMarsEffects.riderHeight(rider, partial) + ClientMarsEffects.swordCamera(rider, partial)));
         }

         event.setDistance(distance);
      }
   }
}
