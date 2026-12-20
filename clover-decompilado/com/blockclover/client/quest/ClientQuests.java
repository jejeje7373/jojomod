package com.blockclover.client.quest;

import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestSyncPayload;
import com.blockclover.quest.QuestWaypointPayload;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientQuests {
   private ClientQuests() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> {
         e.register(QuestSyncPayload.TYPE, (p, ctx) -> live(() -> QuestClientModel.sync(p)));
         e.register(QuestNoticesPayload.TYPE, (p, ctx) -> live(() -> QuestClientModel.addNotices(p.notices())));
         e.register(QuestWaypointPayload.TYPE, (p, ctx) -> live(() -> QuestClientModel.setWaypoint(p)));
         e.register(QuestDialoguePayload.TYPE, (p, ctx) -> live(() -> QuestClientModel.setDialogue(p)));
         e.register(QuestDialogueEndPayload.TYPE, (p, ctx) -> live(() -> QuestClientModel.endDialogue(p.reason())));
      });
      QuestHud.register(modBus);
      NeoForge.EVENT_BUS.addListener(e -> QuestClientModel.clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getToast() instanceof RecipeToast) {
            e.setCanceled(true);
         }
      });
   }

   private static void live(Runnable apply) {
      if (!QuestClientModel.qaHold) {
         apply.run();
      }
   }
}
