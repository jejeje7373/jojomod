package com.blockclover.worldevent;

import com.blockclover.combat.TellShape;
import com.blockclover.npc.CloverPerson;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class WorldEventPerfBridge {
   private WorldEventPerfBridge() {
   }

   private static void requireAudit() {
      if (!Boolean.getBoolean("blockclover.serverAudit")) {
         throw new IllegalStateException("QA audit property required");
      }
   }

   public static Vec3 firstSiteCenter() {
      requireAudit();
      return EventSite.load().getFirst().center();
   }

   public static Vec3 startAuditRally(MinecraftServer server, String kind, long occurrence) {
      requireAudit();
      WorldEvents.Rally rally = WorldEvents.auditRally(server, kind, occurrence);
      return rally.site.center();
   }

   public static int enlist(ServerPlayer player) {
      requireAudit();
      return WorldEvents.enlist(player);
   }

   public static TellShape witchCast(CloverPerson witch, String moveId, Vec3 ground) {
      return WitchRaiderBrain.begin(witch, moveId, ground, witch.level().getGameTime());
   }

   public static int activeActorCount() {
      requireAudit();
      return WorldEvents.auditActorCount();
   }

   public static void clear() {
      requireAudit();
      WorldEvents.clearAuditRally();
   }
}
