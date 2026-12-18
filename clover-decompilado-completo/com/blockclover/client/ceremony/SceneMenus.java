package com.blockclover.client.ceremony;

import com.blockclover.client.magic.unlock.UnlockMoment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

final class SceneMenus {
   private SceneMenus() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, event -> {
         if (ownsInput() && gameplayMenu(event.getNewScreen())) {
            event.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         Minecraft mc = Minecraft.getInstance();
         Screen screen = mc.gui.screen();
         if (ownsInput() && mc.gui.canInterruptScreen()) {
            if (mc.player.containerMenu != mc.player.inventoryMenu) {
               mc.player.closeContainer();
            } else if (screen != null && gameplayMenu(screen)) {
               mc.gui.setScreen(null);
            }
         }
      });
   }

   private static boolean ownsInput() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player != null && mc.player.isAlive() && (ClientCeremony.storyActive() || UnlockMoment.active());
   }

   private static boolean gameplayMenu(Screen screen) {
      return screen.isInGameUi()
         || screen instanceof PauseScreen
         || screen instanceof ChatScreen
         || screen instanceof OptionsScreen
         || screen instanceof OptionsSubScreen
         || screen instanceof StatsScreen
         || screen instanceof SocialInteractionsScreen
         || screen instanceof AdvancementsScreen
         || screen.getClass().getPackageName().startsWith("com.blockclover.client.");
   }
}
