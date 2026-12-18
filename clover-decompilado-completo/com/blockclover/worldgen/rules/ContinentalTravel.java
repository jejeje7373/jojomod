package com.blockclover.worldgen.rules;

import com.blockclover.worldgen.ContinentalTerrain;
import com.blockclover.worldgen.HageWorld;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;

@EventBusSubscriber(
   modid = "blockclover"
)
public final class ContinentalTravel {
   private static final WeakHashMap<ServerPlayer, Vec3> LAST_INSIDE = new WeakHashMap<>();

   private ContinentalTravel() {
   }

   public static ContinentalTerrain.TravelMask mask() {
      return ContinentalTerrain.TravelMask.load();
   }

   public static boolean contains(int x, int z) {
      return mask().contains(x, z);
   }

   @SubscribeEvent
   static void onMove(Post event) {
      if (event.getEntity() instanceof ServerPlayer player && player.level().dimension() == HageWorld.LEVEL) {
         Vec3 now = player.position();
         Vec3 last = LAST_INSIDE.get(player);
         if (!now.equals(last)) {
            if (contains(Mth.floor(now.x), Mth.floor(now.z))) {
               LAST_INSIDE.put(player, now);
            } else {
               Vec3 safe = last == null ? HageSpawn.position() : last;
               Entity vehicle = player.getRootVehicle();
               if (vehicle != player) {
                  vehicle.setDeltaMovement(Vec3.ZERO);
                  vehicle.snapTo(
                     safe.x + vehicle.getX() - now.x, safe.y + vehicle.getY() - now.y, safe.z + vehicle.getZ() - now.z, vehicle.getYRot(), vehicle.getXRot()
                  );
               }

               player.setDeltaMovement(Vec3.ZERO);
               player.teleportTo(player.level(), safe.x, safe.y, safe.z, Set.of(), player.getYRot(), player.getXRot(), false);
               LAST_INSIDE.put(player, safe);
            }
         }
      }
   }

   @SubscribeEvent
   static void onLeave(PlayerChangedDimensionEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         LAST_INSIDE.remove(player);
      }
   }

   @SubscribeEvent
   static void onLogout(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         LAST_INSIDE.remove(player);
      }
   }
}
