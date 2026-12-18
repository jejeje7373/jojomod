package com.blockclover.client.world;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.client.event.ScreenEvent.Opening;
import net.neoforged.neoforge.common.NeoForge;

public final class CreateWorldDefaults {
   private static final Set<CreateWorldScreen> SEEN = Collections.newSetFromMap(new WeakHashMap<>());

   private CreateWorldDefaults() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(CreateWorldDefaults::onOpening);
   }

   private static void onOpening(Opening event) {
      if (event.getNewScreen() instanceof CreateWorldScreen screen && SEEN.add(screen)) {
         screen.getUiState().getGameRules().set(GameRules.KEEP_INVENTORY, true, null);
      }
   }
}
