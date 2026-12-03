package net.arna.jcraft.common.tickable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.util.DimensionData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class PastDimensions {
   protected static final List<DimensionData> dimensions = new ArrayList<>();

   public static void enqueue(DimensionData dimensionData) {
      dimensions.add(dimensionData);
   }

   public static void remove(DimensionData dimensionData) {
      dimensions.remove(dimensionData);
   }

   public static void tick(MinecraftServer server) {
      for (ServerPlayer serverPlayer : JCraft.auWorld.players()) {
         boolean contained = false;

         for (DimensionData dimensionData : dimensions) {
            if (dimensionData.getUser() == serverPlayer) {
               contained = true;
               break;
            }
         }

         if (!contained) {
            safeReturn(serverPlayer);
         }
      }

      List<DimensionData> newDimensions = new ArrayList<>();

      for (DimensionData dimensionDatax : dimensions) {
         Entity user = dimensionDatax.getUser();
         if (user != null && user.isAlive()) {
            ServerLevel original = server.getLevel(dimensionDatax.getWorldKey());
            if (user.level() != original) {
               dimensionDatax.decreaseTimer();
               if (dimensionDatax.getTimer() > 1) {
                  newDimensions.add(dimensionDatax);
               } else {
                  Vec3 dimPos = user.position().add(0.0, (double)((JCraft.auWorld.getHeight() - original.getHeight()) / 2), 0.0);
                  if (user instanceof ServerPlayer player) {
                     player.teleportTo(original, dimPos.x, dimPos.y, dimPos.z, player.getYRot(), player.getXRot());
                  } else {
                     JCraft.teleportToWorld(user, original, dimPos.x, dimPos.y, dimPos.z);
                  }
               }
            }
         }
      }

      if (JCraft.preloadLockTicks <= 0 && newDimensions.isEmpty()) {
         JCraft.clearPreloadedChunks();
      }

      dimensions.clear();
      dimensions.addAll(newDimensions);
   }

   public static void safeReturn(ServerPlayer serverPlayer) {
      JCraft.LOGGER.warn("PastDimensions.safeReturn called on " + serverPlayer);
      BlockPos spawnPos = serverPlayer.getRespawnPosition();
      if (spawnPos == null) {
         spawnPos = serverPlayer.blockPosition();
      }

      enqueue(
         new DimensionData(
            serverPlayer, new Vec3((double)spawnPos.getX(), (double)spawnPos.getY(), (double)spawnPos.getZ()), serverPlayer.getRespawnDimension()
         )
      );
   }

   public static boolean tryExit(LivingEntity user, Set<? extends Entity> targets) {
      boolean isStored = false;

      for (DimensionData dimV : dimensions) {
         if (targets.contains(dimV.getUser())) {
            dimV.setTimer(1);
         } else if (dimV.getUser() == user) {
            isStored = true;
            dimV.setTimer(1);
         }
      }

      return isStored;
   }
}
