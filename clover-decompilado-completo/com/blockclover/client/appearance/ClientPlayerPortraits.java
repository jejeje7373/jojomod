package com.blockclover.client.appearance;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.network.PlayerPortraitPayloads;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public final class ClientPlayerPortraits {
   private static final int MAX_KEYS = 4096;
   private static final Map<UUID, PlayerPortraitKey> KEYS = new LinkedHashMap<UUID, PlayerPortraitKey>(64, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(Entry<UUID, PlayerPortraitKey> eldest) {
         return this.size() > 4096;
      }
   };

   private ClientPlayerPortraits() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(ClientPlayerPortraits::registerHandlers);
      NeoForge.EVENT_BUS.addListener(ClientPlayerPortraits::onLoggingOut);
      PlayerPortraitFaces.register(modBus);
   }

   private static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
      event.register(PlayerPortraitPayloads.Snapshot.TYPE, ClientPlayerPortraits::onSnapshot);
      event.register(PlayerPortraitPayloads.Update.TYPE, ClientPlayerPortraits::onUpdate);
   }

   private static void onSnapshot(PlayerPortraitPayloads.Snapshot payload, IPayloadContext context) {
      KEYS.clear();

      for (Entry<UUID, PlayerPortraitKey> entry : payload.keys().entrySet()) {
         put(entry.getKey(), entry.getValue());
      }
   }

   private static void onUpdate(PlayerPortraitPayloads.Update payload, IPayloadContext context) {
      put(payload.player(), payload.key());
   }

   public static void put(@Nullable UUID playerId, @Nullable PlayerPortraitKey key) {
      if (playerId != null && key != null && key.isValid()) {
         KEYS.put(playerId, key);
      }
   }

   public static PlayerPortraitKey keyOf(@Nullable UUID playerId) {
      if (playerId == null) {
         return PlayerPortraitKey.defaultKey();
      } else {
         PlayerPortraitKey synced = KEYS.get(playerId);
         if (synced != null && synced.isValid()) {
            return synced;
         } else {
            CloverAppearance tracked = ClientAppearances.stored(playerId);
            if (tracked != null) {
               PlayerPortraitKey key = PlayerPortraitKey.of(tracked, ClientAppearances.race(playerId), playerId, ClientAppearances.squad(playerId));
               KEYS.put(playerId, key);
               return key;
            } else {
               return PlayerPortraitKey.defaultKey();
            }
         }
      }
   }

   public static void clear() {
      KEYS.clear();
   }

   private static void onLoggingOut(LoggingOut event) {
      clear();
   }
}
