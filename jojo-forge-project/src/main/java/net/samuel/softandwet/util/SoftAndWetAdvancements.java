package net.samuel.softandwet.util;

import net.arna.jcraft.api.stand.StandType;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.server.level.ServerPlayer;
import net.samuel.softandwet.SoftAndWetAddon;
import net.samuel.softandwet.registry.SoftAndWetRegistries;

public final class SoftAndWetAdvancements {
   private SoftAndWetAdvancements() {
   }

   public static void obtained(ServerPlayer player, StandType type) {
      if (SpinSoftAndWetSwapHandler.isSoftAndWetType(type)) {
         award(player, "equivalent_exchange");
         if (type == SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get()) {
            award(player, "go_beyond");
         }
      }
   }

   private static void award(ServerPlayer player, String name) {
      Advancement advancement = player.server.getAdvancements().getAdvancement(SoftAndWetAddon.jcraftId(name));
      if (advancement != null) {
         AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
         if (!progress.isDone()) {
            for (String criterion : progress.getRemainingCriteria()) {
               player.getAdvancements().award(advancement, criterion);
            }
         }
      }
   }
}
