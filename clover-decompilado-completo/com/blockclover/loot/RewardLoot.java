package com.blockclover.loot;

import com.blockclover.BlockClover;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

public final class RewardLoot {
   @Nullable
   private static RewardLoot.Hook hook;

   private RewardLoot() {
   }

   public static void setHook(@Nullable RewardLoot.Hook gear) {
      hook = gear;
   }

   public static boolean realPiece(@Nullable LootSlot slot) {
      String id = slot == null ? null : slot.firstClear();
      return id != null && !id.startsWith("gear_tbd_") && (RoadTrinkets.source(id).isPresent() || RoadTrinkets.PIECES.containsKey(id));
   }

   public static LootLedger ledger(ServerPlayer player) {
      return (LootLedger)player.getData(CloverAttachments.LOOT_LEDGER);
   }

   public static List<QuestState.Notice> settle(ServerPlayer player, QuestState state, List<QuestState.Notice> notices) {
      LootLedger ledger = ledger(player);
      LootLedger before = ledger;
      List<QuestState.Notice> out = new ArrayList<>();

      for (QuestState.Notice n : notices) {
         LootSlot slot = n.kind().equals("quest_done") ? LootSlot.ofQuest(n.quest()) : null;
         if (slot != null) {
            LootLedger.Result r = ledger.complete(slot, state.day, player.getRandom().nextDouble());
            ledger = r.ledger();
            if (r.piece() != null && realPiece(slot)) {
               out.add(new QuestState.Notice("loot", slot.tier(), slot.source(), slot.slot(), null, null, 0L, slot.itemLevel()));
            }
         }
      }

      for (LootSlot slot : LootSlot.all()) {
         if (slot.flag() != null && !ledger.cleared().contains(slot.source()) && state.flags.getOrDefault(slot.flag(), false)) {
            ledger = ledger.complete(slot, state.day, 1.0).ledger();
         }
      }

      RewardLoot.Hook gear = hook;
      if (gear != null && ledger.earned().stream().anyMatch(ex -> !ex.granted())) {
         for (LootLedger.Earned e : ledger.earned()) {
            LootSlot slotx = e.granted() ? null : LootSlot.all().stream().filter(s -> s.source().equals(e.source())).findFirst().orElse(null);
            if (slotx != null) {
               gear.grant(player, slotx, e.repeat() ? RewardLoot.Grant.REPEAT : RewardLoot.Grant.FIRST_CLEAR);
            }
         }

         ledger = ledger.allGranted();
      }

      if (!ledger.equals(before)) {
         player.setData(CloverAttachments.LOOT_LEDGER, ledger);
         BlockClover.LOGGER.debug("Loot: {} has {} pieces earned", player.getPlainTextName(), ledger.earned().size());
      }

      return out;
   }

   public static enum Grant {
      FIRST_CLEAR,
      REPEAT;
   }

   @FunctionalInterface
   public interface Hook {
      void grant(ServerPlayer var1, LootSlot var2, RewardLoot.Grant var3);
   }
}
