package com.jojo.mod.client.animation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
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
public final class TuskGlideClientState {
   private static final int STALE_TICKS = 5;
   private static final Map<Integer, TuskGlideClientState.GlideState> ACTIVE = new HashMap<>();
   private static int localGravityOwnerId = -2147483648;

   private TuskGlideClientState() {
   }

   public static void update(int playerId, boolean active, Vec3 normal, Vec3 direction, Vec3 velocity) {
      Minecraft minecraft = Minecraft.getInstance();
      if (active && minecraft.level != null) {
         if (isFinite(normal) && !(normal.lengthSqr() < 1.0E-6) && isFinite(direction) && isFinite(velocity)) {
            long gameTime = minecraft.level.getGameTime();
            TuskGlideClientState.GlideState state = new TuskGlideClientState.GlideState(normal.normalize(), safeNormalize(direction), velocity, gameTime);
            ACTIVE.put(playerId, state);
            if (minecraft.player != null && minecraft.player.getId() == playerId) {
               applyLocalMotion(minecraft.player, state);
            }
         }
      } else {
         ACTIVE.remove(playerId);
         releaseLocalGravity(minecraft.player, playerId);
      }
   }

   public static boolean isActive(LivingEntity entity) {
      return getFresh(entity) != null;
   }

   public static float resolveRenderedRootYaw(LivingEntity entity, float fallbackYaw) {
      TuskGlideClientState.GlideState state = getFresh(entity);
      if (!isWallAttached(state)) {
         return fallbackYaw;
      } else {
         Vec3 intoWall = state.normal.scale(-1.0);
         return (float)(Mth.atan2(-intoWall.x, intoWall.z) * 57.2957763671875);
      }
   }

   public static void applyRootPitch(LivingEntity entity, PoseStack poseStack) {
      TuskGlideClientState.GlideState state = getFresh(entity);
      if (isWallAttached(state) && poseStack != null) {
         poseStack.translate(0.0, 0.9, 0.0);
         poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
         poseStack.translate(0.0, -0.9, 0.0);
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            releaseLocalGravity(minecraft.player, localGravityOwnerId);
            ACTIVE.clear();
         } else {
            long gameTime = minecraft.level.getGameTime();
            Iterator<Entry<Integer, TuskGlideClientState.GlideState>> iterator = ACTIVE.entrySet().iterator();

            while (iterator.hasNext()) {
               Entry<Integer, TuskGlideClientState.GlideState> entry = iterator.next();
               if (gameTime - entry.getValue().updatedGameTime > 5L) {
                  int stalePlayerId = entry.getKey();
                  iterator.remove();
                  releaseLocalGravity(minecraft.player, stalePlayerId);
               }
            }

            LocalPlayer player = minecraft.player;
            if (player != null) {
               TuskGlideClientState.GlideState state = ACTIVE.get(player.getId());
               if (state != null) {
                  applyLocalMotion(player, state);
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      Minecraft minecraft = Minecraft.getInstance();
      releaseLocalGravity(minecraft.player, localGravityOwnerId);
      ACTIVE.clear();
   }

   private static TuskGlideClientState.GlideState getFresh(LivingEntity entity) {
      if (entity != null && entity.level() != null) {
         TuskGlideClientState.GlideState state = ACTIVE.get(entity.getId());
         return state != null && entity.level().getGameTime() - state.updatedGameTime <= 5L ? state : null;
      } else {
         return null;
      }
   }

   private static boolean isWallAttached(TuskGlideClientState.GlideState state) {
      return state != null && Math.abs(state.normal.y) < 0.25;
   }

   private static void applyLocalMotion(LocalPlayer player, TuskGlideClientState.GlideState state) {
      acquireLocalGravity(player);
      player.setNoGravity(true);
      player.setDeltaMovement(state.velocity);
      player.fallDistance = 0.0F;
   }

   private static void acquireLocalGravity(LocalPlayer player) {
      if (player != null) {
         if (localGravityOwnerId != player.getId()) {
            releaseLocalGravity(Minecraft.getInstance().player, localGravityOwnerId);
            localGravityOwnerId = player.getId();
         }
      }
   }

   private static void releaseLocalGravity(LocalPlayer player, int playerId) {
      if (player != null && localGravityOwnerId != -2147483648 && localGravityOwnerId == playerId && player.getId() == playerId) {
         if (!player.isSpectator() && !player.getAbilities().flying) {
            player.setNoGravity(false);
         }

         localGravityOwnerId = -2147483648;
      }
   }

   private static Vec3 safeNormalize(Vec3 vector) {
      return vector.lengthSqr() < 1.0E-6 ? Vec3.ZERO : vector.normalize();
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static record GlideState(Vec3 normal, Vec3 direction, Vec3 velocity, long updatedGameTime) {
   }
}
