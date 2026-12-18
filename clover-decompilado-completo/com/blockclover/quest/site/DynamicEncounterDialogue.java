package com.blockclover.quest.site;

import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestReplyPayload;
import com.blockclover.quest.QuestService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

public final class DynamicEncounterDialogue {
   private static final double TALK_RANGE = 8.0;
   private static final int POLL_TICKS = 10;
   private static final int TOKEN_BASE = -1000000;
   private static final Map<UUID, DynamicEncounterDialogue.Session> SESSIONS = new HashMap<>();
   private static int tokenSeq = -1000000;
   private static boolean registered;

   private DynamicEncounterDialogue() {
   }

   static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getServer().getTickCount() % 10 == 0) {
               poll(e.getServer());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               close(player, QuestDialogueEndPayload.Reason.LOGOUT);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               close(player, QuestDialogueEndPayload.Reason.DIMENSION);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               close(player, QuestDialogueEndPayload.Reason.DEATH);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            SESSIONS.clear();
            tokenSeq = -1000000;
         });
      }
   }

   static boolean openOffer(ServerPlayer player, DynamicEncounterRules.Encounter spec, CloverPerson speaker) {
      return spec.npc() != null && spec.promptKey() != null && spec.acceptKey() != null && spec.declineKey() != null
         ? open(
            player,
            spec,
            speaker,
            DynamicEncounterDialogue.Phase.OFFER,
            spec.promptKey(),
            List.of(new QuestDialoguePayload.Reply(0, spec.acceptKey()), new QuestDialoguePayload.Reply(1, spec.declineKey()))
         )
         : false;
   }

   static boolean openLine(ServerPlayer player, DynamicEncounterRules.Encounter spec, CloverPerson speaker, String lineKey, String replyKey) {
      return spec.npc() == null
         ? false
         : open(player, spec, speaker, DynamicEncounterDialogue.Phase.LINE, lineKey, List.of(new QuestDialoguePayload.Reply(0, replyKey)));
   }

   private static boolean open(
      ServerPlayer player,
      DynamicEncounterRules.Encounter spec,
      CloverPerson speaker,
      DynamicEncounterDialogue.Phase phase,
      String lineKey,
      List<QuestDialoguePayload.Reply> replies
   ) {
      if (!canTalk(player, speaker)) {
         return false;
      } else {
         QuestService.endDialogue(player, QuestDialogueEndPayload.Reason.REPLACED);
         close(player, QuestDialogueEndPayload.Reason.REPLACED);
         speaker.getNavigation().stop();
         speaker.getLookControl().setLookAt(player, 30.0F, 30.0F);
         speaker.setTalkerId(player.getId());
         int token = tokenSeq--;
         SESSIONS.put(player.getUUID(), new DynamicEncounterDialogue.Session(token, spec, speaker, phase));
         PacketDistributor.sendToPlayer(
            player,
            new QuestDialoguePayload(token, spec.npc().id(), speaker.getId(), spec.npc().id(), spec.npc().nameKey(), lineKey, replies),
            new CustomPacketPayload[0]
         );
         return true;
      }
   }

   public static boolean onReply(ServerPlayer player, QuestReplyPayload request) {
      DynamicEncounterDialogue.Session session = SESSIONS.get(player.getUUID());
      if (session == null || session.token() != request.token()) {
         return false;
      } else if (!canTalk(player, session.speaker())) {
         close(player, QuestDialogueEndPayload.Reason.FAR);
         return true;
      } else {
         DynamicEncounterRules.Encounter spec = session.spec();
         if (session.phase() == DynamicEncounterDialogue.Phase.OFFER && (request.index() == 0 || request.index() == 1)) {
            boolean accept = request.index() == 0;
            if (!DynamicEncounterDirector.answerOffer(player, spec.id(), accept)) {
               close(player, QuestDialogueEndPayload.Reason.DONE);
               return true;
            } else {
               String line = accept
                  ? (spec.acceptedAckKey() != null ? spec.acceptedAckKey() : "blockclover.dynamic.common.continue")
                  : (spec.declinedKey() != null ? spec.declinedKey() : "blockclover.dynamic.common.farewell");
               openLine(player, spec, session.speaker(), line, accept ? "blockclover.dynamic.common.continue" : "blockclover.dynamic.common.farewell");
               return true;
            }
         } else {
            close(player, QuestDialogueEndPayload.Reason.DONE);
            return true;
         }
      }
   }

   public static void close(ServerPlayer player, QuestDialogueEndPayload.Reason reason) {
      DynamicEncounterDialogue.Session session = SESSIONS.remove(player.getUUID());
      if (session != null) {
         if (session.speaker().talkerId() == player.getId()) {
            session.speaker().setTalkerId(-1);
         }

         if (reason != QuestDialogueEndPayload.Reason.LOGOUT && reason != QuestDialogueEndPayload.Reason.REPLACED) {
            PacketDistributor.sendToPlayer(player, new QuestDialogueEndPayload(reason), new CustomPacketPayload[0]);
         }

         DynamicEncounterDirector.touchGrace(player);
      }
   }

   public static boolean open(ServerPlayer player) {
      return SESSIONS.containsKey(player.getUUID());
   }

   private static void poll(MinecraftServer server) {
      if (!SESSIONS.isEmpty()) {
         for (UUID id : List.copyOf(SESSIONS.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            DynamicEncounterDialogue.Session session = SESSIONS.get(id);
            if (session != null) {
               if (player == null) {
                  SESSIONS.remove(id);
               } else if (session.speaker().isRemoved() || !session.speaker().isAlive()) {
                  close(player, QuestDialogueEndPayload.Reason.SPEAKER_GONE);
               } else if (!canTalk(player, session.speaker())) {
                  close(player, QuestDialogueEndPayload.Reason.FAR);
               }
            }
         }
      }
   }

   private static boolean canTalk(ServerPlayer player, CloverPerson speaker) {
      return player.isAlive()
         && !player.isSpectator()
         && !speaker.isRemoved()
         && speaker.isAlive()
         && speaker.level() == player.level()
         && speaker.distanceToSqr(player) <= 64.0;
   }

   static enum Phase {
      OFFER,
      LINE;
   }

   private record Session(int token, DynamicEncounterRules.Encounter spec, CloverPerson speaker, DynamicEncounterDialogue.Phase phase) {
   }
}
