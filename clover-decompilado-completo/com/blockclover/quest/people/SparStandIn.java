package com.blockclover.quest.people;

import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.worldgen.HageWorld;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class SparStandIn {
   private static final int POLL_TICKS = 10;
   private static final double RETIRE_DISTANCE = 28.0;
   private static final Map<UUID, Map<String, SparStandIn.Entry>> STANDING = new HashMap<>();
   private static boolean registered;

   private SparStandIn() {
   }

   static void register() {
      if (!registered) {
         registered = true;
         FighterEvents.onSparSettled(SparStandIn::onSparSettled);
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getServer().getTickCount() % 10 == 0) {
               poll(e.getServer());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               clear(player);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               clear(player);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               clear(player);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            for (Map<String, SparStandIn.Entry> byNpc : STANDING.values()) {
               for (SparStandIn.Entry entry : byNpc.values()) {
                  entry.person.discard();
               }
            }

            STANDING.clear();
         });
      }
   }

   private static boolean onSparSettled(ServerPlayer player, Mob rival, String npc, String questId, String stepId, boolean playerWon) {
      if (playerWon
         && rival instanceof CloverPerson person
         && !person.isRemoved()
         && person.isAlive()
         && npc != null
         && !npc.isEmpty()
         && player.level().dimension() == HageWorld.LEVEL) {
         QuestData.Step now = QuestService.currentStep(player, questId);
         if (now != null && stepId.equals(now.id)) {
            return false;
         } else {
            FighterKits.yieldFight(person);
            person.setBrain(null);
            person.clearHome();
            person.getNavigation().stop();
            person.setDeltaMovement(Vec3.ZERO);
            person.setHealth(person.getMaxHealth());
            person.setSilent(true);
            person.setNpc(npc);
            person.setLook(npc);
            person.setStoryOwner(player.getUUID());
            person.setTalkerId(-1);
            float facePlayer = (float)Math.toDegrees(Math.atan2(person.getX() - player.getX(), player.getZ() - person.getZ()));
            person.setYRot(facePlayer);
            person.setYHeadRot(facePlayer);
            person.setYBodyRot(facePlayer);
            String fallbackPlace = now != null && now.place != null ? now.place : placeForStep(questId, stepId);
            Map<String, SparStandIn.Entry> byNpc = STANDING.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
            SparStandIn.Entry previous = byNpc.put(npc, new SparStandIn.Entry(person, npc, questId, fallbackPlace));
            if (previous != null && previous.person != person) {
               previous.person.discard();
            }

            return true;
         }
      } else {
         return false;
      }
   }

   private static String placeForStep(String questId, String stepId) {
      QuestData data = QuestLoader.data();
      QuestData.Quest quest = data == null ? null : data.quest(questId);
      if (quest != null) {
         for (QuestData.Step st : quest.steps) {
            if (stepId.equals(st.id) && st.place != null) {
               return st.place;
            }
         }
      }

      return "square";
   }

   static Set<String> hiddenFor(ServerPlayer player) {
      Map<String, SparStandIn.Entry> byNpc = STANDING.get(player.getUUID());
      if (byNpc != null && !byNpc.isEmpty()) {
         Set<String> out = new HashSet<>();

         for (SparStandIn.Entry entry : byNpc.values()) {
            if (!entry.person.isRemoved() && entry.person.isAlive()) {
               out.add(entry.npc);
            }
         }

         return out;
      } else {
         return Set.of();
      }
   }

   @Nullable
   static Vec3 locate(ServerPlayer player, String npc) {
      Map<String, SparStandIn.Entry> byNpc = STANDING.get(player.getUUID());
      SparStandIn.Entry entry = byNpc == null ? null : byNpc.get(npc);
      return entry != null && !entry.person.isRemoved() && entry.person.isAlive() ? entry.person.position() : null;
   }

   @Nullable
   static String talkPlace(ServerPlayer player, CloverPerson person) {
      Map<String, SparStandIn.Entry> byNpc = STANDING.get(player.getUUID());
      if (byNpc == null) {
         return null;
      } else {
         for (SparStandIn.Entry entry : byNpc.values()) {
            if (entry.person == person && !person.isRemoved() && person.isAlive() && !NpcExit.exiting(person)) {
               String activeTalk = activeTalkPlace(player, entry.npc);
               return activeTalk != null ? activeTalk : entry.fallbackPlace;
            }
         }

         return null;
      }
   }

   static void setTalking(ServerPlayer player, CloverPerson person, boolean talking) {
      Map<String, SparStandIn.Entry> byNpc = STANDING.get(player.getUUID());
      if (byNpc != null) {
         for (SparStandIn.Entry entry : byNpc.values()) {
            if (entry.person == person) {
               entry.talking = talking;
               person.setTalkerId(talking ? player.getId() : -1);
               if (talking) {
                  float face = (float)Math.toDegrees(Math.atan2(person.getX() - player.getX(), player.getZ() - person.getZ()));
                  person.setYRot(face);
                  person.setYHeadRot(face);
                  person.setYBodyRot(face);
               }

               return;
            }
         }
      }
   }

   static void clearTalking(ServerPlayer player, String npc) {
      Map<String, SparStandIn.Entry> byNpc = STANDING.get(player.getUUID());
      SparStandIn.Entry entry = byNpc == null ? null : byNpc.get(npc);
      if (entry != null) {
         entry.talking = false;
         if (!entry.person.isRemoved() && entry.person.talkerId() == player.getId()) {
            entry.person.setTalkerId(-1);
         }
      }
   }

   @Nullable
   public static CloverPerson claimForRematch(ServerPlayer player, String npc, Vec3 near, double maxDist) {
      Map<String, SparStandIn.Entry> byNpc = STANDING.get(player.getUUID());
      SparStandIn.Entry entry = byNpc == null ? null : byNpc.get(npc);
      if (entry == null) {
         return null;
      } else {
         CloverPerson person = entry.person;
         if (!person.isRemoved()
            && person.isAlive()
            && !NpcExit.exiting(person)
            && person.level() == player.level()
            && !(person.position().distanceToSqr(near) > maxDist * maxDist)) {
            byNpc.remove(npc);
            if (byNpc.isEmpty()) {
               STANDING.remove(player.getUUID());
            }

            person.setTalkerId(-1);
            person.setSilent(false);
            person.setNpc("fighter_" + npc);
            person.setLook(npc);
            return person;
         } else {
            return null;
         }
      }
   }

   @Nullable
   public static CloverPerson standing(ServerPlayer player, String npc) {
      Map<String, SparStandIn.Entry> byNpc = STANDING.get(player.getUUID());
      SparStandIn.Entry entry = byNpc == null ? null : byNpc.get(npc);
      return entry != null && !entry.person.isRemoved() && entry.person.isAlive() ? entry.person : null;
   }

   @Nullable
   private static String activeTalkPlace(ServerPlayer player, String npc) {
      QuestData data = QuestLoader.data();
      QuestState state = QuestService.state(player);
      if (data != null && state != null && state.started) {
         for (QuestData.Quest quest : QuestRules.activeQuests(data, state)) {
            QuestData.Step step = QuestRules.currentStep(data, state, quest.id);
            if (step != null && "talk".equals(step.type) && npc.equals(step.npc) && step.place != null) {
               return step.place;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static void poll(MinecraftServer server) {
      if (!STANDING.isEmpty()) {
         for (UUID playerId : List.copyOf(STANDING.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            Map<String, SparStandIn.Entry> byNpc = STANDING.get(playerId);
            if (byNpc != null) {
               if (player != null && player.isAlive() && player.level().dimension() == HageWorld.LEVEL) {
                  for (String npc : List.copyOf(byNpc.keySet())) {
                     SparStandIn.Entry entry = byNpc.get(npc);
                     if (entry != null) {
                        CloverPerson person = entry.person;
                        if (person.isRemoved() || !person.isAlive()) {
                           byNpc.remove(npc);
                        } else if (!NpcExit.exiting(person)) {
                           if (entry.talking) {
                              person.setTalkerId(player.getId());
                           } else if (activeTalkPlace(player, npc) == null) {
                              boolean away = person.position().distanceToSqr(player.position()) > 784.0;
                              if (away || PeopleDirector.unseen(player, person.position())) {
                                 NpcExit.begin(person);
                              }
                           }
                        }
                     }
                  }

                  if (byNpc.isEmpty()) {
                     STANDING.remove(playerId);
                  }
               } else {
                  byNpc.values().forEach(entryx -> entryx.person.discard());
                  STANDING.remove(playerId);
               }
            }
         }
      }
   }

   private static void clear(ServerPlayer player) {
      Map<String, SparStandIn.Entry> byNpc = STANDING.remove(player.getUUID());
      if (byNpc != null) {
         byNpc.values().forEach(entry -> entry.person.discard());
      }
   }

   private static final class Entry {
      final CloverPerson person;
      final String npc;
      final String questId;
      final String fallbackPlace;
      boolean talking;

      Entry(CloverPerson person, String npc, String questId, String fallbackPlace) {
         this.person = person;
         this.npc = npc;
         this.questId = questId;
         this.fallbackPlace = fallbackPlace;
      }
   }
}
