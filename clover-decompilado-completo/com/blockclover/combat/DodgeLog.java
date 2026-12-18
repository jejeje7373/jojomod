package com.blockclover.combat;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@EventBusSubscriber(
   modid = "blockclover"
)
public final class DodgeLog {
   private static final Map<UUID, Long> STARTS = new ConcurrentHashMap<>();

   private DodgeLog() {
   }

   public static void started(Entity who, long tick) {
      STARTS.put(who.getUUID(), tick);
   }

   public static boolean since(Entity who, long since) {
      Long tick = STARTS.get(who.getUUID());
      return tick != null && tick > since && tick <= who.level().getGameTime();
   }

   public static long last(Entity who) {
      Long tick = STARTS.get(who.getUUID());
      return tick != null && tick <= who.level().getGameTime() ? tick : Long.MIN_VALUE;
   }

   @SubscribeEvent
   static void loggedOut(PlayerLoggedOutEvent event) {
      STARTS.remove(event.getEntity().getUUID());
   }

   @SubscribeEvent
   static void stopped(ServerStoppedEvent event) {
      STARTS.clear();
   }
}
