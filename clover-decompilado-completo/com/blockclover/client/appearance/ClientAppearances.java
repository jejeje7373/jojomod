package com.blockclover.client.appearance;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.economy.OutfitShop;
import com.blockclover.network.AppearanceSyncPayload;
import com.blockclover.squad.PlayerSquad;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Avatar;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public final class ClientAppearances {
   private static final Map<UUID, CloverAppearance> RECORDS = new HashMap<>();
   private static final Map<UUID, CloverAppearance> EFFECTIVE = new HashMap<>();
   private static final Map<UUID, String> RACES = new HashMap<>();
   private static final Map<UUID, PlayerSquad> SQUADS = new HashMap<>();
   @Nullable
   private static CloverAppearance defaults;

   private ClientAppearances() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(ClientAppearances::registerHandlers);
      modBus.addListener(AppearanceTextures::registerReloadListener);
      NeoForge.EVENT_BUS.addListener(ClientAppearances::onLoggingOut);
      NeoForge.EVENT_BUS.addListener(ClientAppearances::onEntityLeave);
      NeoForge.EVENT_BUS.addListener(ClientAppearances::onLevelUnload);
   }

   private static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
      event.register(AppearanceSyncPayload.TYPE, ClientAppearances::onSync);
   }

   private static void onSync(AppearanceSyncPayload payload, IPayloadContext context) {
      RECORDS.put(payload.player(), payload.appearance());
      RACES.put(payload.player(), payload.race());
      SQUADS.put(payload.player(), new PlayerSquad(payload.squad(), payload.showRobe()));
      EFFECTIVE.put(payload.player(), drawn(payload.appearance(), payload.race(), payload.player()));
   }

   static CloverAppearance drawn(CloverAppearance record, String race, UUID player) {
      return playerOutfit(CloverAppearanceRules.worn(record, race, player, SQUADS.getOrDefault(player, PlayerSquad.NONE)));
   }

   public static CloverAppearance playerOutfit(CloverAppearance look) {
      return OutfitShop.capeOff(look.outfit()) ? look.withShopCut() : look;
   }

   public static CloverAppearance withRaceLook(CloverAppearance record, UUID player) {
      return drawn(record, race(player), player);
   }

   public static String race(UUID player) {
      return RACES.getOrDefault(player, "");
   }

   public static PlayerSquad squad(UUID player) {
      return SQUADS.getOrDefault(player, PlayerSquad.NONE);
   }

   @Nullable
   public static CloverAppearance stored(UUID player) {
      return RECORDS.get(player);
   }

   public static CloverAppearance effective(UUID player) {
      CloverAppearance effective = EFFECTIVE.get(player);
      return effective == null ? defaults() : effective;
   }

   public static CloverAppearance defaults() {
      CloverAppearance d = defaults;
      if (d == null) {
         d = CloverAppearanceRules.defaults();
         defaults = d;
      }

      return d;
   }

   public static int size() {
      return RECORDS.size();
   }

   private static void onLoggingOut(LoggingOut event) {
      RECORDS.clear();
      EFFECTIVE.clear();
      RACES.clear();
      SQUADS.clear();
      AppearanceTextures.clear();
   }

   private static void onEntityLeave(EntityLeaveLevelEvent event) {
      if (event.getLevel().isClientSide() && event.getEntity() instanceof Avatar avatar && !(avatar instanceof LocalPlayer)) {
         RECORDS.remove(avatar.getUUID());
         EFFECTIVE.remove(avatar.getUUID());
         RACES.remove(avatar.getUUID());
         SQUADS.remove(avatar.getUUID());
      }
   }

   private static void onLevelUnload(Unload event) {
      if (event.getLevel().isClientSide()) {
         AppearanceTextures.clear();
      }
   }
}
