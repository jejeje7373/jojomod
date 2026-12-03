package net.arna.jcraft.common.tickable;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class Revivables {
   protected static final List<Revivables.ReviveData> revivables = new ArrayList<>();
   private static final Queue<Revivables.ReviveData> queuedAdditions = new LinkedList<>();
   private static final Queue<Revivables.ReviveData> queuedRemovals = new LinkedList<>();
   private static boolean ticking = false;

   public static void addRevivable(EntityType<?> type, Vec3 pos, ResourceKey<Level> worldKey) {
      Revivables.ReviveData newReviveData = new Revivables.ReviveData(type, pos, worldKey);
      if (ticking) {
         queuedAdditions.add(newReviveData);
      } else {
         revivables.add(newReviveData);
      }
   }

   public static void removeRevivable(Revivables.ReviveData reviveData) {
      if (ticking) {
         queuedRemovals.add(reviveData);
      } else {
         revivables.remove(reviveData);
      }
   }

   public static void revive(@NonNull MinecraftServer server, @NonNull Revivables.ReviveData revivable) {
      if (server == null) {
         throw new NullPointerException("server is marked non-null but is null");
      } else if (revivable == null) {
         throw new NullPointerException("revivable is marked non-null but is null");
      } else {
         ServerLevel serverWorld = server.getLevel(revivable.worldKey);
         if (serverWorld == null) {
            JCraft.LOGGER.fatal("Tried to revive entity from invalid ServerWorld!");
         } else {
            Entity entity = revivable.type.create(serverWorld);
            if (entity == null) {
               JCraft.LOGGER.warn("Failed to create entity from EntityType: " + revivable.type);
            } else {
               entity.setPos(revivable.pos);
               serverWorld.addFreshEntity(entity);
               removeRevivable(revivable);
            }
         }
      }
   }

   public static boolean removeRevivableAt(Vec3 pos) {
      for (Revivables.ReviveData revivable : revivables) {
         if (revivable.pos == pos) {
            return revivables.remove(revivable);
         }
      }

      return false;
   }

   public static List<Revivables.ReviveData> getAround(Vec3 pos, double distance) {
      List<Revivables.ReviveData> out = new ArrayList<>();

      for (Revivables.ReviveData revivable : revivables) {
         if (revivable.pos.distanceToSqr(pos) <= distance * distance) {
            out.add(revivable);
         }
      }

      return out;
   }

   public static void tick(MinecraftServer server) {
      if (ticking) {
         JCraft.LOGGER.error("Tried to tick Revivables while already ticking!");
      } else {
         ticking = true;
         revivables.addAll(queuedAdditions);
         revivables.removeAll(queuedRemovals);
         queuedAdditions.clear();
         queuedRemovals.clear();
         List<Revivables.ReviveData> newRevivables = new ArrayList<>();

         for (Revivables.ReviveData revivable : revivables) {
            if (--revivable.timer > 1) {
               newRevivables.add(revivable);
            }
         }

         revivables.clear();
         revivables.addAll(newRevivables);
         ticking = false;
      }
   }

   public static class ReviveData {
      @NonNull
      final EntityType<?> type;
      @NonNull
      final Vec3 pos;
      @NonNull
      final ResourceKey<Level> worldKey;
      public int timer = 1200;

      private ReviveData(@NonNull EntityType<?> type, @NonNull Vec3 pos, @NonNull ResourceKey<Level> worldKey) {
         if (type == null) {
            throw new NullPointerException("type is marked non-null but is null");
         } else if (pos == null) {
            throw new NullPointerException("pos is marked non-null but is null");
         } else if (worldKey == null) {
            throw new NullPointerException("worldKey is marked non-null but is null");
         } else {
            this.type = type;
            this.pos = pos;
            this.worldKey = worldKey;
         }
      }

      @NonNull
      public EntityType<?> getType() {
         return this.type;
      }

      @NonNull
      public Vec3 getPos() {
         return this.pos;
      }
   }
}
