package net.arna.jcraft.common.tickable;

import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.stand.tusk.TuskTimeStopResistance;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.stand.GEREntity;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;
import net.arna.jcraft.common.util.DimensionData;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class Timestops {
   protected static final List<DimensionData> TIMESTOPS = new ArrayList<>();
   public static final Predicate<Entity> TIMESTOP_PREDICATE = entity -> {
      if (TuskTimeStopResistance.isResistant(entity)) {
         return false;
      } else {
         if (entity instanceof Player player) {
            if (entity.isSpectator()) {
               return false;
            }

            if (player.isCreative()) {
               return false;
            }
         }

         if (entity instanceof LivingEntity living) {
            StandEntity<?, ?> stand = null;
            if (living instanceof StandEntity<?, ?> livingStand) {
               stand = livingStand;
            } else {
               CommonStandComponent standComponent = JComponentPlatformUtils.getStandComponent(living);
               if (standComponent.getStand() != null) {
                  stand = standComponent.getStand();
               }
            }

            if (stand != null) {
               if (stand instanceof KingCrimsonEntity kingCrimson && kingCrimson.getTETime() > 0) {
                  return false;
               }

               if (stand instanceof GEREntity requiem && requiem.getState() == GEREntity.State.COUNTER) {
                  return false;
               }
            }
         }

         return true;
      }
   };

   public static void enqueue(DimensionData dimensionData) {
      TIMESTOPS.add(dimensionData);
   }

   public static void remove(DimensionData dimensionData) {
      TIMESTOPS.remove(dimensionData);
   }

   public static void tick(MinecraftServer server) {
      List<DimensionData> newActiveTimestops = new ArrayList<>();

      for (DimensionData timestop : TIMESTOPS) {
         Entity user = timestop.getUser();
         int timer = timestop.getTimer();
         if (user != null && user.isAlive() && timer > 0) {
            timestop.decreaseTimer();
            if (user instanceof LivingEntity livingUser) {
               StandMobSupport.onJCraftTimestopTick(livingUser, timer);
            }
            ServerLevel world = server.getLevel(timestop.getWorldKey());
            if (world == null) {
               JCraft.LOGGER.warn("World that timestop belongs to no longer exists! Key: " + timestop.getWorldKey() + " Timestopper: " + user);
            } else {
               Vec3 pos = timestop.getPos();

               for (Entity entity : world.getEntitiesOfClass(Entity.class, new AABB(pos.add(96.0, 96.0, 96.0), pos.subtract(96.0, 96.0, 96.0)), TIMESTOP_PREDICATE)) {
                  if (!entity.isPassenger() && entity != user && !user.isPassengerOfSameVehicle(entity) && JComponentPlatformUtils.getTimeStopData(entity).isPresent()) {
                     JComponentPlatformUtils.getTimeStopData(entity).get().setTicks(2);
                  }
               }

               newActiveTimestops.add(timestop);
            }
         }
      }

      TIMESTOPS.clear();
      TIMESTOPS.addAll(newActiveTimestops);
   }

   public static boolean isInTSRange(Vec3 pos) {
      for (DimensionData timeStop : TIMESTOPS) {
         if (timeStop != null && timeStop.getPos().distanceToSqr(pos.x(), pos.y(), pos.z()) <= 65536.0) {
            return true;
         }
      }

      return false;
   }

   public static boolean isInTSRange(BlockPos pos) {
      for (DimensionData timeStop : TIMESTOPS) {
         if (timeStop != null && timeStop.getPos().distanceToSqr((double)pos.getX(), (double)pos.getY(), (double)pos.getZ()) <= 65536.0) {
            return true;
         }
      }

      return false;
   }

   public static int getTicksIfInTSRange(BlockPos pos) {
      for (DimensionData timeStop : TIMESTOPS) {
         if (timeStop != null && timeStop.getUser().distanceToSqr((double)pos.getX(), (double)pos.getY(), (double)pos.getZ()) <= 65536.0) {
            return timeStop.getTimer();
         }
      }

      return 0;
   }

   @Nullable
   public static DimensionData getTimestop(Entity entity) {
      for (DimensionData data : TIMESTOPS) {
         if (data.getUser() == entity) {
            return data;
         }
      }

      return null;
   }

   public static void clearDimensionTimeStops(ServerLevel level) {
      if (level == null) {
         return;
      }

      TIMESTOPS.removeIf(ts -> ts == null || level.dimension().equals(ts.getWorldKey()));
   }
}
