package com.jojo.mod.client.camera;

import com.jojo.mod.JojoMod;
import com.jojo.mod.client.animation.TuskWormholeClientState;
import com.jojo.mod.client.hud.JCraftHudBridge;
import com.jojo.mod.client.key.ModKeyMappings;
import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.mixin.client.CameraPositionInvoker;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class CombatShoulderCamera {
   private static final String CONFIG_FILE_NAME = "jojo-combat-camera.properties";
   private static final String LEGACY_CONFIG_FILE_NAME = "jojo-vampire-camera.properties";
   private static final String CONFIG_SIDE_KEY = "side";
   private static final double CAMERA_BACK_OFFSET = 3.85;
   private static final double CAMERA_SIDE_OFFSET = 0.78;
   private static final double CAMERA_UP_OFFSET = -0.03;
   private static final double HEAD_FOCUS_FORWARD_OFFSET = 0.08;
   private static final double WALL_PADDING = 0.12;
   private static final double POSITION_SMOOTHING = 0.62;
   private static final double WORMHOLE_POSITION_SMOOTHING = 0.34;
   private static boolean active = false;
   private static boolean cameraOnRightShoulder = false;
   private static boolean settingsLoaded = false;
   private static CameraType previousCameraType = null;
   private static Vec3 smoothedCameraPosition = null;
   private static int cinematicHandoffFrames = 0;

   private CombatShoulderCamera() {
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         loadSettingsIfNeeded(minecraft);
         if (!isCinematicCameraActive()) {
            handleCameraSideToggleKey(minecraft);
            if (!shouldUseShoulderCamera(minecraft)) {
               stop(minecraft);
            } else {
               if (!active) {
                  start(minecraft);
               }

               keepSafeThirdPersonState(minecraft);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onCameraAngles(ComputeCameraAngles event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (active && shouldUseShoulderCamera(minecraft) && !isCinematicCameraActive()) {
         if (minecraft.player != null && minecraft.level != null) {
            LocalPlayer player = minecraft.player;
            float partialTick = (float)event.getPartialTick();
            float yaw = event.getYaw();
            float pitch = event.getPitch();
            Vec3 safePosition = computeCameraTargetForView(minecraft, yaw, pitch, partialTick);
            if (safePosition != null) {
               Vec3 finalPosition = smoothCameraPosition(safePosition);
               setCameraPosition(event.getCamera(), finalPosition);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      saveSettings(Minecraft.getInstance());
      stop(Minecraft.getInstance());
      settingsLoaded = false;
   }

   public static boolean isActive() {
      return active;
   }

   public static boolean isCameraOnRightShoulder() {
      return cameraOnRightShoulder;
   }

   public static boolean shouldUseShoulderCamera(Minecraft minecraft) {
      if (minecraft == null || minecraft.options == null || minecraft.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
         return false;
      } else if (minecraft != null && minecraft.player != null && minecraft.level != null && !StoneMaskUseSequence.isActive()) {
         boolean hasSupportedCombatPower = VampireClientData.isVampire() || SpinClientData.isSpinUser() || StandClientState.isLocalStandOwned();
         if (!hasSupportedCombatPower) {
            hasSupportedCombatPower = JCraftHudBridge.hasJCraftPower();
         }

         return StandArrowUseSequence.isActive() || hasSupportedCombatPower && VampireClientData.isCombatMode();
      } else {
         return false;
      }
   }

   public static Vec3 computeCameraTargetForView(Minecraft minecraft, float yaw, float pitch, float partialTick) {
      if (minecraft != null && minecraft.player != null && minecraft.level != null) {
         LocalPlayer player = minecraft.player;
         float clampedPartialTick = Mth.clamp(partialTick, 0.0F, 1.0F);
         Vec3 wormholeFocus = TuskWormholeClientState.getDoingCameraFocus(player, clampedPartialTick);
         Vec3 head = wormholeFocus != null ? wormholeFocus : player.getEyePosition(clampedPartialTick);
         Vec3 look = viewVector(yaw, pitch);
         Vec3 right = rightVectorFromYaw(yaw);
         Vec3 up = new Vec3(0.0, 1.0, 0.0);
         double sideSign = cameraOnRightShoulder ? 1.0 : -1.0;
         Vec3 focus = head.add(look.scale(0.08));
         Vec3 desiredPosition = focus.add(look.scale(-3.85)).add(right.scale(0.78 * sideSign)).add(up.scale(-0.03));
         return clipCameraToWorld(minecraft, player, focus, desiredPosition);
      } else {
         return null;
      }
   }

   public static void acceptCinematicHandoff(Vec3 cameraPosition, CameraType originalCameraType) {
      if (cameraPosition != null) {
         Minecraft minecraft = Minecraft.getInstance();
         if (shouldUseShoulderCamera(minecraft)) {
            if (!active) {
               previousCameraType = originalCameraType != null ? originalCameraType : minecraft.options.getCameraType();
               active = true;
            }

            smoothedCameraPosition = cameraPosition;
            cinematicHandoffFrames = 12;
            keepSafeThirdPersonState(minecraft);
         }
      }
   }

   private static void start(Minecraft minecraft) {
      if (minecraft != null && minecraft.player != null) {
         previousCameraType = minecraft.options.getCameraType();
         Camera currentCamera = minecraft.gameRenderer.getMainCamera();
         smoothedCameraPosition = currentCamera == null ? null : currentCamera.getPosition();
         cinematicHandoffFrames = 12;
         active = true;
         keepSafeThirdPersonState(minecraft);
      }
   }

   private static void stop(Minecraft minecraft) {
      if (active) {
         if (minecraft != null) {
            if (minecraft.player != null && minecraft.getCameraEntity() != minecraft.player) {
               minecraft.setCameraEntity(minecraft.player);
            }

            if (previousCameraType != null) {
               ;
            }
         }

         previousCameraType = null;
         smoothedCameraPosition = null;
         cinematicHandoffFrames = 0;
         active = false;
      }
   }

   private static void keepSafeThirdPersonState(Minecraft var0) {
   }

   private static void handleCameraSideToggleKey(Minecraft minecraft) {
      if (minecraft != null && minecraft.screen == null) {
         while (ModKeyMappings.COMBAT_CAMERA_SIDE_TOGGLE.consumeClick()) {
            cameraOnRightShoulder = !cameraOnRightShoulder;
            smoothedCameraPosition = null;
            cinematicHandoffFrames = 0;
            saveSettings(minecraft);
         }
      }
   }

   private static Vec3 viewVector(float yawDegrees, float pitchDegrees) {
      float yaw = yawDegrees * 0.017453292F;
      float pitch = pitchDegrees * 0.017453292F;
      float cosPitch = Mth.cos(pitch);
      Vec3 vector = new Vec3((double)(-Mth.sin(yaw) * cosPitch), (double)(-Mth.sin(pitch)), (double)(Mth.cos(yaw) * cosPitch));
      return vector.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : vector.normalize();
   }

   private static Vec3 rightVectorFromYaw(float yawDegrees) {
      float yaw = yawDegrees * 0.017453292F;
      Vec3 vector = new Vec3((double)Mth.cos(yaw), 0.0, (double)Mth.sin(yaw));
      return vector.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : vector.normalize();
   }

   private static Vec3 clipCameraToWorld(Minecraft minecraft, LocalPlayer player, Vec3 focus, Vec3 desiredPosition) {
      HitResult hitResult = minecraft.level.clip(new ClipContext(focus, desiredPosition, Block.VISUAL, Fluid.NONE, player));
      if (hitResult.getType() != Type.BLOCK) {
         return desiredPosition;
      } else {
         Vec3 hit = hitResult.getLocation();
         Vec3 awayFromWall = focus.subtract(hit);
         return awayFromWall.lengthSqr() < 1.0E-6 ? hit : hit.add(awayFromWall.normalize().scale(0.12));
      }
   }

   private static Vec3 smoothCameraPosition(Vec3 target) {
      if (smoothedCameraPosition == null) {
         smoothedCameraPosition = target;
         return target;
      } else if (cinematicHandoffFrames <= 0 && smoothedCameraPosition.distanceToSqr(target) > 16.0) {
         smoothedCameraPosition = target;
         return target;
      } else {
         LocalPlayer player = Minecraft.getInstance().player;
         double smoothing;
         if (cinematicHandoffFrames > 0) {
            smoothing = 0.38;
         } else if (player != null && TuskWormholeClientState.isActive(player)) {
            smoothing = 0.34;
         } else {
            smoothing = 0.62;
         }

         smoothedCameraPosition = smoothedCameraPosition.lerp(target, smoothing);
         if (cinematicHandoffFrames > 0) {
            cinematicHandoffFrames--;
         }

         return smoothedCameraPosition;
      }
   }

   private static void loadSettingsIfNeeded(Minecraft minecraft) {
      if (!settingsLoaded && minecraft != null) {
         settingsLoaded = true;
         Path path = configPath(minecraft);
         if (path != null) {
            if (!Files.isRegularFile(path)) {
               Path legacyPath = legacyConfigPath(minecraft);
               if (legacyPath == null || !Files.isRegularFile(legacyPath)) {
                  return;
               }

               path = legacyPath;
            }

            Properties properties = new Properties();

            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
               properties.load(reader);
               String side = properties.getProperty("side", "left").trim();
               cameraOnRightShoulder = !"left".equalsIgnoreCase(side);
            } catch (RuntimeException | IOException var8) {
               JojoMod.LOGGER.warn("Failed to load combat shoulder camera config", var8);
            }
         }
      }
   }

   private static void saveSettings(Minecraft minecraft) {
      if (minecraft != null) {
         Path path = configPath(minecraft);
         if (path != null) {
            Properties properties = new Properties();
            properties.setProperty("side", cameraOnRightShoulder ? "right" : "left");

            try {
               Files.createDirectories(path.getParent());

               try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                  properties.store(writer, "JOJO shared combat shoulder camera client settings");
               }
            } catch (RuntimeException | IOException var8) {
               JojoMod.LOGGER.warn("Failed to save combat shoulder camera config", var8);
            }
         }
      }
   }

   private static Path configPath(Minecraft minecraft) {
      return minecraft != null && minecraft.gameDirectory != null ? minecraft.gameDirectory.toPath().resolve("config").resolve("jojo-combat-camera.properties") : null;
   }

   private static Path legacyConfigPath(Minecraft minecraft) {
      return minecraft != null && minecraft.gameDirectory != null ? minecraft.gameDirectory.toPath().resolve("config").resolve("jojo-vampire-camera.properties") : null;
   }

   private static boolean isCinematicCameraActive() {
      return VampireBloodsuckingCutsceneCamera.isActive()
         || VampireWeakUltimateCutsceneCamera.isActive()
         || TuskAct4VIntroCutsceneCamera.isActive()
         || TuskAct4VHitCutsceneCamera.isActive()
         || TheWorldRoadRollerCutsceneCamera.isActive()
         || RaceCutsceneCamera.isActive();
   }

   private static void setCameraPosition(Camera camera, Vec3 position) {
      if (camera != null && position != null) {
         if (camera instanceof CameraPositionInvoker invoker) {
            invoker.jojo$setPosition(position);
         }
      }
   }
}
