package com.blockclover.appearance;

import com.blockclover.BlockClover;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;

public final class AppearanceEvents {
   private AppearanceEvents() {
   }

   public static void register() {
      AppearanceCatalog catalog = AppearanceCatalog.get();
      if (!catalog.fieldIds().equals(CloverAppearance.FIELD_IDS)) {
         BlockClover.LOGGER
            .error("Appearance catalog fields {} do not match the record's {}: export the character lab again", catalog.fieldIds(), CloverAppearance.FIELD_IDS);
      }

      BlockClover.LOGGER.info("Appearance catalog: {} fields, variants {}, record v{}", new Object[]{catalog.fields().size(), catalog.variants(), 1});
      NeoForge.EVENT_BUS.addListener(AppearanceEvents::onLogin);
      NeoForge.EVENT_BUS.addListener(AppearanceEvents::onRespawn);
      NeoForge.EVENT_BUS.addListener(AppearanceEvents::onChangedDimension);
      NeoForge.EVENT_BUS.addListener(AppearanceEvents::onStartTracking);
   }

   private static void onLogin(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         CloverAppearances.sendTo(player, player);
      }
   }

   private static void onRespawn(PlayerRespawnEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         CloverAppearances.sendTo(player, player);
      }
   }

   private static void onChangedDimension(PlayerChangedDimensionEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         CloverAppearances.sendTo(player, player);
      }
   }

   private static void onStartTracking(StartTracking event) {
      if (event.getEntity() instanceof ServerPlayer tracker && CloverAppearances.hasLook(event.getTarget())) {
         CloverAppearances.sendTo(tracker, event.getTarget());
      }
   }
}
