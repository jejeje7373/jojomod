package com.blockclover.quest.people;

import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestServiceRules;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.RoadDays;
import com.google.gson.JsonArray;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Function;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PeoplePlan {
   public static final String FOLLOW = "@follow";
   private static final Set<String> EVENT_PEOPLE = Set.of("merchant", "knight", "child");
   private static final String CHILD = "child";
   private static final String JUL_WOLVES = "prelude/jul_wolves";
   private static final Map<String, Double> FALLBACK_Y = Map.ofEntries(
      Map.entry("hill_camp_south", 77.0),
      Map.entry("hill_camp_southwest", 83.0),
      Map.entry("hill_camp_north", 79.0),
      Map.entry("skull_clue_cache", 55.0),
      Map.entry("skull_bandit_nook", 55.0),
      Map.entry("skull_crypt", 55.0),
      Map.entry("rib_bandit_hideout", 55.0),
      Map.entry("rib_captain_arena", 55.0),
      Map.entry("rib_spine_overlook", 61.0),
      Map.entry("hill_stronghold", 90.0)
   );
   static final Map<String, PeoplePlan.Spot> SPOTS = Map.ofEntries(
      spot("orsi", "church", 81.5, 75.0, 37.5, 90.0F),
      spot("lily", "orphanage", 82.5, 73.0, 63.5, 0.0F),
      spot("nash", "orphanage", 84.5, 73.0, 66.5, 90.0F),
      spot("hollo", "orphanage", 78.5, 73.0, 67.5, -90.0F),
      spot("aruru", "orphanage", 78.5, 73.0, 64.5, -90.0F),
      spot("recca", "orphanage", 84.5, 73.0, 68.5, 90.0F),
      spot("lily", "stove", 77.5, 73.0, 47.5, 90.0F),
      spot("asta", "fence", 60.5, 73.0, 35.5, 0.0F),
      spot("yuno", "fence", 60.5, 73.0, 33.5, 0.0F),
      spot("recca", "f_s1", -9.371, 73.0, 167.158, -90.0F),
      spot("recca", "laundry", 106.5, 73.0, 63.5, 90.0F),
      spot("yuno", "laundry", 101.5, 73.0, 64.5, -90.0F),
      spot("asta", "yard", 123.5, 73.0, 57.5, 90.0F),
      spot("yuno", "yard", 115.5, 73.0, 52.5, -90.0F),
      spot("nash", "yard", 119.5, 73.0, 47.5, -90.0F),
      spot("recca", "yard", 125.5, 73.0, 59.5, 150.0F),
      spot("nash", "yard_gate", 112.5, 73.0, 57.5, -90.0F),
      spot("merchant", "well", 0.5, 73.0, 4.5, 0.0F),
      spot("knight", "well", 3.5, 73.0, 3.5, 0.0F),
      spot("recca", "well", -2.5, 73.0, 4.5, 0.0F),
      spot("child", "well", -1.5, 73.0, 6.5, 0.0F),
      spot("asta", "square", 29.5, 74.0, -3.5, 140.0F),
      spot("yuno", "square", 21.5, 74.0, -16.5, -20.0F),
      spot("drouot", "tower", 237.5, 114.0, -199.5, 90.0F)
   );

   private PeoplePlan() {
   }

   private static Entry<String, PeoplePlan.Spot> spot(String npc, String place, double x, double y, double z, float yaw) {
      return Map.entry(npc + "@" + place, new PeoplePlan.Spot(new Vec3(x, y, z), yaw));
   }

   private static boolean in(QuestData data, @Nullable List<String> windows, int hour) {
      return windows == null || windows.contains("any") || windows.contains(QuestRules.periodOf(data, hour));
   }

   private static List<QuestData.Quest> quests(QuestData data, @Nullable QuestState state) {
      if (state != null && state.started) {
         List<QuestData.Quest> out = new ArrayList<>(QuestRules.activeQuests(data, state));
         out.sort((a, b) -> Boolean.compare(b.id.equals(state.tracked), a.id.equals(state.tracked)));
         return out;
      } else {
         return List.of();
      }
   }

   public static Map<String, String> of(QuestData data, @Nullable QuestState state, int hour, Set<String> hidden, PeoplePlan.Anchored anchored) {
      List<QuestData.Quest> quests = quests(data, state);
      Map<String, String> out = new LinkedHashMap<>();

      for (QuestData.Npc npc : data.npcs) {
         String place = hidden.contains(npc.id) ? null : place(data, state, quests, npc, hour, anchored);
         if (place != null) {
            out.put(npc.id, place);
         }
      }

      return out;
   }

   static boolean ceremonyAhead(QuestData data, @Nullable QuestState state) {
      return quests(data, state)
         .stream()
         .anyMatch(q -> q.steps.subList(state.quests.get(q.id).step, q.steps.size()).stream().anyMatch(step -> step.type.equals("ceremony_received")));
   }

   @Nullable
   private static String place(
      QuestData data, @Nullable QuestState state, List<QuestData.Quest> quests, QuestData.Npc npc, int hour, PeoplePlan.Anchored anchored
   ) {
      if (npc.id.equals("road_voice")) {
         return null;
      } else {
         for (QuestData.Quest q : quests) {
            QuestData.Step step = QuestRules.currentStep(data, state, q.id);
            if (step != null
               && !RoadDays.waiting(state, q, step)
               && step.type.equals("talk")
               && (npc.id.equals(step.npc) || speaks(data, step.dialogue, npc.id))
               && QuestRules.talkOpen(data, state, state.quests.get(q.id), step, hour)) {
               return step.place;
            }
         }

         if (npc.id.startsWith("road_")) {
            return null;
         } else {
            if (npc.id.equals("nash")) {
               for (QuestData.Quest qx : quests) {
                  if (qx.id.equals("prelude/m4")) {
                     QuestData.Step step = QuestRules.currentStep(data, state, qx.id);
                     if (step != null && "yard".equals(step.place)) {
                        int current = state.quests.get(qx.id).step;
                        QuestData.Step nextTalk = qx.steps.stream().skip(current + 1L).filter(s -> s.type.equals("talk")).findFirst().orElse(null);
                        if (nextTalk != null && npc.id.equals(nextTalk.npc) && "yard_gate".equals(nextTalk.place)) {
                           return nextTalk.place;
                        }
                     }
                  }
               }
            }

            boolean night = QuestRules.periodOf(data, hour).equals("night");

            for (QuestData.Quest qxx : quests) {
               QuestData.Step step = QuestRules.currentStep(data, state, qxx.id);
               if (step != null) {
                  for (QuestData.Step before : qxx.steps.subList(0, state.quests.get(qxx.id).step)) {
                     if (before.type.equals("talk") && !before.leaveAfterTalk && npc.id.equals(before.npc)) {
                        if (npc.id.equals("child")) {
                           return "@follow";
                        }

                        boolean julWolvesCompanion = "prelude/jul_wolves".equals(qxx.id) && "yuno".equals(npc.id);
                        if (step.place != null
                           && (
                              julWolvesCompanion
                                 || (!night || npc.id.equals(step.feeder())) && (step.place.equals(before.place) || anchored.has(step.place, npc.id))
                           )) {
                           return step.place;
                        }
                     }
                  }
               }
            }

            if (state != null && !state.started && quests.isEmpty()) {
               QuestData.Quest open = QuestServiceRules.opening(data, state);
               if (open != null && npc.id.equals(open.giver)) {
                  return open.steps.get(0).place;
               }
            }

            return !EVENT_PEOPLE.contains(npc.id) && in(data, npc.windows, hour) ? npc.home : null;
         }
      }
   }

   static boolean speaks(QuestData data, @Nullable String dialogue, String npc) {
      QuestData.Dialogue d = dialogue == null ? null : data.dialogues.get(dialogue);
      return d != null && d.nodes.values().stream().anyMatch(n -> npc.equals(n.speaker));
   }

   static boolean hasAnchor(@Nullable QuestLoader.Site site, String name) {
      return site != null && site.anchors() != null && site.anchors().isJsonObject() && site.anchors().getAsJsonObject().has(name);
   }

   @Nullable
   static PeoplePlan.Spot spot(String npc, String place, int order, Function<String, QuestLoader.Site> sites) {
      return spot(npc, place, order, sites, QuestLoader.data());
   }

   @Nullable
   static PeoplePlan.Spot spot(String npc, String place, int order, Function<String, QuestLoader.Site> sites, @Nullable QuestData data) {
      PeoplePlan.Spot own = SPOTS.get(npc + "@" + place);
      if (own != null) {
         return own;
      } else {
         double turn = order * Math.PI * 2.0 / 13.0;
         QuestLoader.Site site = sites.apply(place);
         if (site != null) {
            if (hasAnchor(site, npc) && site.anchors().getAsJsonObject().get(npc) instanceof JsonArray a && a.size() == 3) {
               return new PeoplePlan.Spot(new Vec3(a.get(0).getAsDouble() + 0.5, a.get(1).getAsDouble(), a.get(2).getAsDouble() + 0.5), 90.0F);
            } else {
               double out = Math.min(2.5, site.radius() > 0.0 ? site.radius() / 2.0 : 2.0);
               return new PeoplePlan.Spot(new Vec3(site.x() + 0.5 + Math.cos(turn) * out, site.y(), site.z() + 0.5 + Math.sin(turn) * out), 90.0F);
            }
         } else {
            QuestData.Place authored = data == null ? null : data.place(place);
            if (authored == null) {
               return null;
            } else {
               double out = 2.0;
               double y = FALLBACK_Y.getOrDefault(place, !place.startsWith("rib_") && !place.startsWith("skull") ? 73.0 : 55.0);
               return new PeoplePlan.Spot(new Vec3(authored.x + 0.5 + Math.cos(turn) * out, y, authored.z + 0.5 + Math.sin(turn) * out), 90.0F);
            }
         }
      }
   }

   @FunctionalInterface
   public interface Anchored {
      boolean has(String var1, String var2);
   }

   public record Spot(Vec3 at, float yaw) {
   }
}
