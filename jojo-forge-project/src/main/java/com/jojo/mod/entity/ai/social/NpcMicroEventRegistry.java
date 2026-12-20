package com.jojo.mod.entity.ai.social;

import com.jojo.mod.entity.ai.social.events.BriefArgumentEvent;
import com.jojo.mod.entity.ai.social.events.GossipChatEvent;
import com.jojo.mod.entity.ai.social.events.GroupSuspicionEvent;
import com.jojo.mod.entity.ai.social.events.QuickInterviewEvent;
import com.jojo.mod.entity.ai.social.events.RaceDebateEvent;
import com.jojo.mod.entity.ai.social.events.ShelterGatheringEvent;
import com.jojo.mod.entity.ai.social.events.StreetBetEvent;
import com.jojo.mod.entity.ai.social.events.VillageBondMicroEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Registry of all extensible NPC-to-NPC micro-events grouped by trigger category.
 */
public final class NpcMicroEventRegistry {
   private static final List<NpcMicroEvent> WORLD_CONDITION_EVENTS = new ArrayList<>();
   private static final List<NpcMicroEvent> RANDOM_IDLE_EVENTS = new ArrayList<>();

   static {
      register(new GroupSuspicionEvent());
      register(new RaceDebateEvent());
      register(new ShelterGatheringEvent());
      register(new StreetBetEvent());
      register(new QuickInterviewEvent());
      register(new GossipChatEvent());
      register(new BriefArgumentEvent());
      register(new VillageBondMicroEvent());
   }

   private NpcMicroEventRegistry() {
   }

   public static void register(NpcMicroEvent event) {
      if (event == null) {
         return;
      }
      if (event.category() == NpcMicroEvent.Category.WORLD_CONDITION) {
         WORLD_CONDITION_EVENTS.add(event);
      } else {
         RANDOM_IDLE_EVENTS.add(event);
      }
   }

   public static List<NpcMicroEvent> worldConditionEvents() {
      return Collections.unmodifiableList(WORLD_CONDITION_EVENTS);
   }

   public static List<NpcMicroEvent> randomIdleEvents() {
      return Collections.unmodifiableList(RANDOM_IDLE_EVENTS);
   }
}
