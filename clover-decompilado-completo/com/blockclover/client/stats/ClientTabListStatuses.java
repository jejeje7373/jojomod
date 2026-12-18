package com.blockclover.client.stats;

import com.blockclover.network.TabListStatusPayloads;
import com.blockclover.squad.PlayerSquad;
import com.blockclover.squad.Squads;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.StatusLabelRules;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientTabListStatuses {
   private static final Map<UUID, TabListStatusPayloads.Entry> ENTRIES = new ConcurrentHashMap<>();
   private static volatile long version;

   private ClientTabListStatuses() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(event -> {
         event.register(TabListStatusPayloads.Snapshot.TYPE, (payload, ctx) -> {
            ENTRIES.clear();
            ENTRIES.putAll(payload.entries());
            version++;
         });
         event.register(TabListStatusPayloads.Update.TYPE, (payload, ctx) -> {
            ENTRIES.put(payload.player(), payload.entry());
            version++;
         });
         event.register(TabListStatusPayloads.Remove.TYPE, (payload, ctx) -> {
            if (ENTRIES.remove(payload.player()) != null) {
               version++;
            }
         });
      });
      NeoForge.EVENT_BUS.addListener(e -> clear());
   }

   public static long version() {
      return version;
   }

   public static TabListStatusPayloads.Entry of(UUID playerId) {
      TabListStatusPayloads.Entry synced = ENTRIES.get(playerId);
      if (synced != null) {
         return synced;
      } else {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null) {
            Player player = mc.level.getPlayerByUUID(playerId);
            if (player != null) {
               String status = StatusLabelRules.status(CloverStats.table(), CloverStats.stats(player));
               String rawSquad = Squads.squad(player);
               return new TabListStatusPayloads.Entry(status, PlayerSquad.valid(rawSquad) ? rawSquad : "");
            }
         }

         return TabListStatusPayloads.Entry.EMPTY;
      }
   }

   public static void clear() {
      ENTRIES.clear();
      version++;
   }
}
