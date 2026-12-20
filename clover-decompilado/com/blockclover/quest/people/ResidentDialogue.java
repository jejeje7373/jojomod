package com.blockclover.quest.people;

import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestReplyPayload;
import com.blockclover.quest.QuestService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ResidentDialogue {
   private static final double TALK_RANGE = 8.0;
   private static final int POLL_TICKS = 10;
   private static final String RESIDENT_SPEAKER = "resident";
   private static final Map<UUID, ResidentDialogue.Session> SESSIONS = new HashMap<>();
   private static final Map<UUID, Map<String, Integer>> VISITS = new HashMap<>();
   private static int tokenSeq = -1;
   private static boolean registered;

   private ResidentDialogue() {
   }

   static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(ResidentDialogue::onInteract);
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getServer().getTickCount() % 10 == 0) {
               poll(e.getServer());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               close(player, QuestDialogueEndPayload.Reason.LOGOUT);
               VISITS.remove(player.getUUID());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               close(player, QuestDialogueEndPayload.Reason.CLOSED);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               close(player, QuestDialogueEndPayload.Reason.CLOSED);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            SESSIONS.clear();
            VISITS.clear();
            tokenSeq = -1;
         });
      }
   }

   private static void onInteract(EntityInteract event) {
      if (event.getTarget() instanceof TownResidentPerson resident) {
         event.setCanceled(true);
         event.setCancellationResult(InteractionResult.SUCCESS);
         if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player) {
            openResident(player, resident);
         }
      }
   }

   public static boolean openResident(ServerPlayer player, TownResidentPerson resident) {
      if (!canTalk(player, resident)) {
         return false;
      } else {
         QuestService.endDialogue(player, QuestDialogueEndPayload.Reason.REPLACED);
         close(player, QuestDialogueEndPayload.Reason.REPLACED);
         String visitKey = "resident:" + resident.townId() + ":" + resident.slotId();
         int visits = nextVisit(player.getUUID(), visitKey);
         ResidentDialogueRules.Greeting greeting = ResidentDialogueRules.pickResident(
            ResidentDialogueRules.pool(), resident.townId(), resident.slotId(), resident.look(), visits
         );
         boolean setTalker = false;
         if (resident.talkerId() < 0) {
            resident.setTalkerId(player.getId());
            setTalker = true;
         }

         int token = nextToken();
         SESSIONS.put(player.getUUID(), new ResidentDialogue.Session(token, resident, setTalker));
         send(player, token, "resident", resident.getId(), greeting.titleKey(), greeting.lineKey());
         return true;
      }
   }

   public static boolean openStoryFallback(ServerPlayer player, CloverPerson person) {
      if (canTalk(player, person) && !person.npcId().isEmpty()) {
         QuestService.endDialogue(player, QuestDialogueEndPayload.Reason.REPLACED);
         close(player, QuestDialogueEndPayload.Reason.REPLACED);
         String npcId = person.npcId();
         QuestData data = QuestLoader.data();
         QuestData.Npc npc = data == null ? null : data.npc(npcId);
         String titleKey = npc != null && npc.name != null ? npc.name : "entity.blockclover.person";
         int visits = nextVisit(player.getUUID(), "story:" + npcId);
         int leaf = StoryHooks.grimoireLeaf(player);
         ResidentDialogueRules.Greeting greeting = ResidentDialogueRules.pickStoryFallback(ResidentDialogueRules.pool(), npcId, leaf, titleKey, visits);
         boolean setTalker = false;
         if (person instanceof StoryPerson body) {
            body.talker = player;
         } else if (person.talkerId() < 0) {
            person.setTalkerId(player.getId());
            setTalker = true;
         }

         int token = nextToken();
         SESSIONS.put(player.getUUID(), new ResidentDialogue.Session(token, person, setTalker));
         send(player, token, npcId, person.getId(), greeting.titleKey(), greeting.lineKey());
         return true;
      } else {
         return false;
      }
   }

   public static boolean onReply(ServerPlayer player, QuestReplyPayload request) {
      ResidentDialogue.Session session = SESSIONS.get(player.getUUID());
      if (session != null && session.token == request.token()) {
         close(player, QuestDialogueEndPayload.Reason.DONE);
         return true;
      } else {
         return false;
      }
   }

   public static void close(ServerPlayer player, QuestDialogueEndPayload.Reason reason) {
      ResidentDialogue.Session session = SESSIONS.remove(player.getUUID());
      if (session != null) {
         releaseSpeaker(player, session);
         if (reason != QuestDialogueEndPayload.Reason.LOGOUT && reason != QuestDialogueEndPayload.Reason.REPLACED) {
            PacketDistributor.sendToPlayer(player, new QuestDialogueEndPayload(reason), new CustomPacketPayload[0]);
         }
      }
   }

   public static boolean open(ServerPlayer player) {
      return SESSIONS.containsKey(player.getUUID());
   }

   private static void poll(MinecraftServer server) {
      if (!SESSIONS.isEmpty()) {
         for (UUID id : List.copyOf(SESSIONS.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            ResidentDialogue.Session session = SESSIONS.get(id);
            if (session != null) {
               if (player == null) {
                  SESSIONS.remove(id);
               } else if (!canTalk(player, session.speaker)) {
                  close(player, QuestDialogueEndPayload.Reason.FAR);
               }
            }
         }
      }
   }

   private static boolean canTalk(ServerPlayer player, Entity speaker) {
      return player.isAlive()
         && !player.isSpectator()
         && !speaker.isRemoved()
         && speaker.isAlive()
         && speaker.level() == player.level()
         && speaker.distanceToSqr(player) <= 64.0;
   }

   private static void releaseSpeaker(ServerPlayer player, ResidentDialogue.Session session) {
      if (session.setTalker && session.speaker instanceof CloverPerson person && person.talkerId() == player.getId()) {
         person.setTalkerId(-1);
      }

      if (session.speaker instanceof StoryPerson story && story.talker == player) {
         story.talker = null;
      }
   }

   private static void send(ServerPlayer player, int token, String npcKey, int entityId, String titleKey, String lineKey) {
      PacketDistributor.sendToPlayer(
         player,
         new QuestDialoguePayload(
            token, npcKey, entityId, npcKey, titleKey, lineKey, List.of(new QuestDialoguePayload.Reply(0, "blockclover.prelude.ui.farewell"))
         ),
         new CustomPacketPayload[0]
      );
   }

   private static int nextToken() {
      int token = tokenSeq--;
      if (tokenSeq > -1) {
         tokenSeq = -1;
      }

      return token;
   }

   private static int nextVisit(UUID playerId, String key) {
      Map<String, Integer> counts = VISITS.computeIfAbsent(playerId, ignored -> new HashMap<>());
      int current = counts.getOrDefault(key, 0);
      counts.put(key, current + 1);
      return current;
   }

   private record Session(int token, Entity speaker, boolean setTalker) {
   }
}
