package com.blockclover.worldevent;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class WorldEventGuideQaHelper {
   @Nullable
   private static WorldEvents.Rally active;

   private WorldEventGuideQaHelper() {
   }

   public static Vec3 startHoldPoint(MinecraftServer server, long occurrence) {
      if (Boolean.getBoolean("blockclover.serverAudit") && server.isDedicatedServer()) {
         active = WorldEvents.auditRally(server, "hold_point", occurrence);
         return active.site.center();
      } else {
         throw new IllegalStateException("Dedicated QA world required");
      }
   }

   public static boolean battleLive() {
      return active != null && active.battle != null;
   }

   public static String phase() {
      return active == null ? "" : active.phase();
   }

   public static void clear() {
      active = null;
      WorldEvents.clearAuditRally();
   }
}
