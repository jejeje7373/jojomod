package com.blockclover.relic;

import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestState;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class RelicNotices {
   public static final String STORED = "relic_stored";

   private RelicNotices() {
   }

   public static void stored(ServerPlayer player, String id, int count) {
      QuestState.Notice notice = new QuestState.Notice("relic_stored", id, null, null, null, null, count, 0);
      PacketDistributor.sendToPlayer(player, new QuestNoticesPayload(List.of(notice)), new CustomPacketPayload[0]);
   }

   public static String refusedKey(@Nullable Slot slot, RelicRules.Refusal refusal) {
      return switch (refusal) {
         case CASTING -> "blockclover.screen.relics.refused.casting";
         case NOT_OWNED -> "blockclover.screen.relics.refused.not_owned";
         case NO_SCROLLS -> "blockclover.screen.relics.refused.none_held";
         case UNKNOWN -> slot == Slot.TOME
            ? "blockclover.screen.relics.refused.not_owned"
            : (slot == Slot.SCROLL ? "blockclover.screen.relics.refused.none_held" : "blockclover.screen.relics.refused.server");
         case DEAD, SPECTATOR, CUTSCENE, STUNNED, COOLDOWN, NOTHING_EQUIPPED, FULL, OWNED, GONE, SPELL_BLOCKED, BUSY, NO_ROOM, ALREADY_ACTIVE, CAST_LIMIT -> "blockclover.relic.refused."
            + refusal.name().toLowerCase(Locale.ROOT);
         case BAD_SLOT -> "blockclover.screen.relics.refused.server";
         case UNREADABLE -> slot == Slot.SCROLL ? "blockclover.relic.refused.unreadable_scroll" : "blockclover.relic.refused.unreadable";
      };
   }
}
