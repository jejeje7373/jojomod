package com.blockclover.admin;

import com.blockclover.config.CloverServerConfig;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class AdminEconomyAccess {
   private static final List<String> INITIAL_NAMES = List.of("Iceeman__", "CrayonsForDinner");

   private AdminEconomyAccess() {
   }

   public static void observe(ServerPlayer player) {
      if (trusted(player)) {
         int slot = pendingSlot(CloverServerConfig.economyViewers(), player.getGameProfile().name(), player.getUUID());
         if (slot >= 0) {
            CloverServerConfig.bindEconomyViewer(slot, player.getUUID());
         }
      }
   }

   public static boolean allowed(ServerPlayer player) {
      return trusted(player) && matches(CloverServerConfig.economyViewers(), player.getUUID());
   }

   private static boolean trusted(ServerPlayer player) {
      if (!(player instanceof FakePlayer) && player.connection != null && player.getGameProfile().id().equals(player.getUUID())) {
         MinecraftServer server = player.level().getServer();
         return trusted(
            server.usesAuthentication(),
            server.isSingleplayerOwner(player.nameAndId()),
            player.connection.getConnection().isMemoryConnection(),
            player.getUUID()
         );
      } else {
         return false;
      }
   }

   static boolean trusted(boolean online, boolean owner, boolean local, UUID uuid) {
      return !owner && !local ? online && uuid.version() == 4 : owner && local;
   }

   static boolean matches(List<String> slots, UUID uuid) {
      String id = uuid.toString();
      return slots.stream().anyMatch(id::equalsIgnoreCase);
   }

   static int pendingSlot(List<String> slots, String name, UUID uuid) {
      if (uuid.version() == 4 && !matches(slots, uuid)) {
         for (int i = 0; i < INITIAL_NAMES.size(); i++) {
            if ("pending".equals(slots.get(i)) && INITIAL_NAMES.get(i).equalsIgnoreCase(name)) {
               return i;
            }
         }

         return -1;
      } else {
         return -1;
      }
   }
}
