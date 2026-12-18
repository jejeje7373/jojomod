package com.blockclover.client.worldevent;

import com.blockclover.worldevent.EventAlliesPayload;
import com.blockclover.worldevent.WorldEvents;
import java.util.Set;
import java.util.UUID;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientWorldEventAllies {
   private static volatile Set<UUID> allies = Set.of();

   private ClientWorldEventAllies() {
   }

   public static void register(IEventBus modBus) {
      WorldEvents.clientAllied = (a, b) -> !a.equals(b) && allies.contains(a) && allies.contains(b);
      modBus.addListener(
         RegisterClientPayloadHandlersEvent.class, event -> event.register(EventAlliesPayload.TYPE, (data, ctx) -> allies = Set.copyOf(data.enlisted()))
      );
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, event -> allies = Set.of());
   }

   public static Set<UUID> allies() {
      return allies;
   }

   public static boolean allied(UUID a, UUID b) {
      return !a.equals(b) && allies.contains(a) && allies.contains(b);
   }
}
