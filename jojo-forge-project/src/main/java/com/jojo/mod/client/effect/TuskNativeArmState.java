package com.jojo.mod.client.effect;

import com.jojo.mod.client.spin.SpinPlayerPresentationData;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.TuskStandEntity;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * Control de estado cliente para el brazo nativo de Johnny Joestar / Tusk.
 * Expone el flag booleano {@code isTuskActive()} e interpola suavemente el
 * progreso visual de activacion/desactivacion y apuntado por jugador a 60+ FPS.
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskNativeArmState {
   private static final float ACTIVATE_STEP = 0.12F;
   private static final float DEACTIVATE_STEP = 0.08F;
   private static final Map<UUID, PlayerVisualState> PLAYER_STATES = new HashMap<>();

   private static volatile Boolean manualTuskActiveOverride = null;
   private static float previousAimProgress = 0.0F;
   private static float aimProgress = 0.0F;
   private static float prevRecoilProgress = 0.0F;
   private static float recoilProgress = 0.0F;
   public static final float NAIL_FIRE_FLASH_DURATION_TICKS = 6.0F;

   private static final class PlayerVisualState {
      float prevTuskVisualProgress;
      float tuskVisualProgress;
      float prevSpinPhase;
      float spinPhase;
      boolean activeLastTick;
      float deactivationTick = -1.0F;
      float prevRightFireFlashAge = -1.0F;
      float rightFireFlashAge = -1.0F;
      boolean rightFireBlue = true;
      float prevLeftFireFlashAge = -1.0F;
      float leftFireFlashAge = -1.0F;
      boolean leftFireBlue = true;

      boolean hasActiveFireFlash() {
         return this.rightFireFlashAge >= 0.0F
            || this.prevRightFireFlashAge >= 0.0F
            || this.leftFireFlashAge >= 0.0F
            || this.prevLeftFireFlashAge >= 0.0F;
      }
   }

   private TuskNativeArmState() {
   }

   public static boolean isTuskActive() {
      if (manualTuskActiveOverride != null) {
         return manualTuskActiveOverride.booleanValue();
      }
      return StandClientState.isLocalStandDeployed() && TuskClientData.isOwned();
   }

   public static void setTuskActive(boolean active) {
      manualTuskActiveOverride = Boolean.valueOf(active);
   }

   public static void setTuskActiveOverride(Boolean override) {
      manualTuskActiveOverride = override;
   }

   public static boolean isTuskActiveFor(AbstractClientPlayer player) {
      if (player == null || player.isSpectator() || player.isInvisible()) {
         return false;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc != null && player == mc.player) {
         return isTuskActive();
      }
      return SpinPlayerPresentationData.isTuskOwned(player) && hasActiveTuskStand(player);
   }

   private static boolean hasActiveTuskStand(AbstractClientPlayer player) {
      Level level = player.level();
      if (level == null) {
         return false;
      }
      List<TuskStandEntity> stands = level.getEntitiesOfClass(TuskStandEntity.class, player.getBoundingBox().inflate(32.0));
      for (int i = 0; i < stands.size(); i++) {
         TuskStandEntity stand = stands.get(i);
         if (stand != null && stand.isAlive() && stand.getOwnerPlayer() == player && stand.getActionState() != StandActionState.DESUMMONING) {
            return true;
         }
      }
      return false;
   }

   public static float smoothStep(float raw) {
      float t = Mth.clamp(raw, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   public static float getVisualProgressRaw(AbstractClientPlayer player, float partialTick) {
      if (player == null) {
         return 0.0F;
      }
      PlayerVisualState state = PLAYER_STATES.get(player.getUUID());
      if (state == null) {
         return 0.0F;
      }
      return Mth.clamp(Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), state.prevTuskVisualProgress, state.tuskVisualProgress), 0.0F, 1.0F);
   }

   public static float getVisualProgress(AbstractClientPlayer player, float partialTick) {
      return smoothStep(getVisualProgressRaw(player, partialTick));
   }

   public static float getSpinPhase(AbstractClientPlayer player, float partialTick) {
      if (player == null) {
         return 0.0F;
      }
      float pt = Mth.clamp(partialTick, 0.0F, 1.0F);
      PlayerVisualState state = PLAYER_STATES.get(player.getUUID());
      if (state == null) {
         return (float)player.tickCount + pt;
      }
      return Mth.lerp(pt, state.prevSpinPhase, state.spinPhase);
   }

   public static boolean isSpawningSparks(AbstractClientPlayer player) {
      return isTuskActiveFor(player);
   }

   public static float getDeactivationTick(AbstractClientPlayer player) {
      if (player == null) {
         return -1.0F;
      }
      PlayerVisualState state = PLAYER_STATES.get(player.getUUID());
      return state != null ? state.deactivationTick : -1.0F;
   }

   public static float getAimProgress(float partialTick) {
      float raw = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), previousAimProgress, aimProgress);
      return smoothStep(raw);
   }

   public static void triggerShotRecoil() {
      triggerShotRecoil(true);
   }

   public static void triggerShotRecoil(boolean bluePalette) {
      Minecraft mc = Minecraft.getInstance();
      triggerNailFireFlash(mc != null ? mc.player : null, HumanoidArm.RIGHT, bluePalette);
   }

   public static void triggerNailFireFlash(Player shooter, HumanoidArm arm, boolean bluePalette) {
      Minecraft mc = Minecraft.getInstance();
      if (shooter != null) {
         PlayerVisualState state = PLAYER_STATES.computeIfAbsent(shooter.getUUID(), id -> new PlayerVisualState());
         boolean right = arm != HumanoidArm.LEFT;
         if (right) {
            state.prevRightFireFlashAge = 0.0F;
            state.rightFireFlashAge = 0.0F;
            state.rightFireBlue = bluePalette;
         } else {
            state.prevLeftFireFlashAge = 0.0F;
            state.leftFireFlashAge = 0.0F;
            state.leftFireBlue = bluePalette;
         }
         if (mc != null && shooter == mc.player) {
            recoilProgress = 1.0F;
            if (!right && mc.options != null && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
               state.prevRightFireFlashAge = 0.0F;
               state.rightFireFlashAge = 0.0F;
               state.rightFireBlue = bluePalette;
            }
         }
      } else if (mc != null && mc.player != null) {
         PlayerVisualState state = PLAYER_STATES.computeIfAbsent(mc.player.getUUID(), id -> new PlayerVisualState());
         state.prevRightFireFlashAge = 0.0F;
         state.rightFireFlashAge = 0.0F;
         state.rightFireBlue = bluePalette;
         recoilProgress = 1.0F;
      }
   }

   public static float getNailFireFlashProgress(Player player, HumanoidArm arm, float partialTick) {
      if (player == null) {
         return -1.0F;
      }
      PlayerVisualState state = PLAYER_STATES.get(player.getUUID());
      if (state == null) {
         return -1.0F;
      }
      boolean right = arm != HumanoidArm.LEFT;
      float prevAge = right ? state.prevRightFireFlashAge : state.prevLeftFireFlashAge;
      float age = right ? state.rightFireFlashAge : state.leftFireFlashAge;
      if (age < 0.0F && prevAge < 0.0F) {
         return -1.0F;
      }
      float p0 = Math.max(0.0F, prevAge);
      float p1 = age < 0.0F ? NAIL_FIRE_FLASH_DURATION_TICKS : age;
      float progress = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), p0, p1) / NAIL_FIRE_FLASH_DURATION_TICKS;
      return progress >= 1.0F ? -1.0F : Mth.clamp(progress, 0.0F, 1.0F);
   }

   public static boolean isNailFireFlashBlue(Player player, HumanoidArm arm) {
      if (player == null) {
         return true;
      }
      PlayerVisualState state = PLAYER_STATES.get(player.getUUID());
      if (state == null) {
         return true;
      }
      return arm != HumanoidArm.LEFT ? state.rightFireBlue : state.leftFireBlue;
   }

   public static boolean hasActiveFireFlash(Player player, float partialTick) {
      return getNailFireFlashProgress(player, HumanoidArm.RIGHT, partialTick) >= 0.0F
         || getNailFireFlashProgress(player, HumanoidArm.LEFT, partialTick) >= 0.0F;
   }

   public static float getMuzzleFlashProgress(float partialTick) {
      Minecraft mc = Minecraft.getInstance();
      return mc == null ? -1.0F : getNailFireFlashProgress(mc.player, HumanoidArm.RIGHT, partialTick);
   }

   public static boolean isMuzzleFlashBlue() {
      Minecraft mc = Minecraft.getInstance();
      return mc == null || isNailFireFlashBlue(mc.player, HumanoidArm.RIGHT);
   }

   public static float getRecoilProgress(float partialTick) {
      return Mth.clamp(Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), prevRecoilProgress, recoilProgress), 0.0F, 1.0F);
   }

   public static boolean isLocalPlayerAiming(LivingEntity entity) {
      Minecraft mc = Minecraft.getInstance();
      return mc != null && mc.player == entity && getAimProgress(mc.getFrameTime()) > 0.01F;
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase != Phase.END) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.player == null || mc.level == null) {
         PLAYER_STATES.clear();
         previousAimProgress = 0.0F;
         aimProgress = 0.0F;
         prevRecoilProgress = 0.0F;
         recoilProgress = 0.0F;
         return;
      }
      if (mc.isPaused()) {
         return;
      }

      Set<UUID> seen = new HashSet<>();
      List<? extends AbstractClientPlayer> players = mc.level.players();
      for (int i = 0; i < players.size(); i++) {
         AbstractClientPlayer player = players.get(i);
         if (player == null) {
            continue;
         }
         UUID uuid = player.getUUID();
         seen.add(uuid);
         boolean active = isTuskActiveFor(player);
         PlayerVisualState state = PLAYER_STATES.get(uuid);
         if (state == null && !active) {
            continue;
         }
         if (state == null) {
            state = new PlayerVisualState();
            PLAYER_STATES.put(uuid, state);
         }

         state.prevTuskVisualProgress = state.tuskVisualProgress;
         state.prevSpinPhase = state.spinPhase;

         if (active) {
            state.tuskVisualProgress = Mth.clamp(state.tuskVisualProgress + ACTIVATE_STEP, 0.0F, 1.0F);
            state.activeLastTick = true;
            state.deactivationTick = -1.0F;
         } else {
            if (state.activeLastTick) {
               state.activeLastTick = false;
               state.deactivationTick = (float)player.tickCount;
            }
            state.tuskVisualProgress = Mth.clamp(state.tuskVisualProgress - DEACTIVATE_STEP, 0.0F, 1.0F);
         }

         state.spinPhase += smoothStep(state.tuskVisualProgress);
         if (state.tuskVisualProgress <= 0.0F && state.prevTuskVisualProgress <= 0.0F) {
            state.spinPhase = 0.0F;
            state.prevSpinPhase = 0.0F;
         }

         if (state.rightFireFlashAge >= 0.0F) {
            state.prevRightFireFlashAge = state.rightFireFlashAge;
            state.rightFireFlashAge += 1.0F;
            if (state.prevRightFireFlashAge >= NAIL_FIRE_FLASH_DURATION_TICKS) {
               state.prevRightFireFlashAge = -1.0F;
               state.rightFireFlashAge = -1.0F;
            }
         } else {
            state.prevRightFireFlashAge = -1.0F;
         }

         if (state.leftFireFlashAge >= 0.0F) {
            state.prevLeftFireFlashAge = state.leftFireFlashAge;
            state.leftFireFlashAge += 1.0F;
            if (state.prevLeftFireFlashAge >= NAIL_FIRE_FLASH_DURATION_TICKS) {
               state.prevLeftFireFlashAge = -1.0F;
               state.leftFireFlashAge = -1.0F;
            }
         } else {
            state.prevLeftFireFlashAge = -1.0F;
         }
      }

      Iterator<Map.Entry<UUID, PlayerVisualState>> it = PLAYER_STATES.entrySet().iterator();
      while (it.hasNext()) {
         Map.Entry<UUID, PlayerVisualState> entry = it.next();
         PlayerVisualState state = entry.getValue();
         if (!seen.contains(entry.getKey())
            || (!state.activeLastTick && state.tuskVisualProgress <= 0.0F && state.prevTuskVisualProgress <= 0.0F && !state.hasActiveFireFlash())) {
            it.remove();
         }
      }

      previousAimProgress = aimProgress;
      boolean aiming = isTuskActive() && TuskAct1ClientEffects.isLocalSharedArmAimActive(mc);
      aimProgress = Mth.clamp(aimProgress + (aiming ? 0.22F : -0.18F), 0.0F, 1.0F);

      prevRecoilProgress = recoilProgress;
      recoilProgress = Math.max(0.0F, recoilProgress * 0.62F - 0.04F);
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      PLAYER_STATES.clear();
      manualTuskActiveOverride = null;
      previousAimProgress = 0.0F;
      aimProgress = 0.0F;
      prevRecoilProgress = 0.0F;
      recoilProgress = 0.0F;
   }
}
