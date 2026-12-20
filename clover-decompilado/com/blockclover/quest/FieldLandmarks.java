package com.blockclover.quest;

import com.blockclover.quest.site.SiteGround;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class FieldLandmarks {
   @Nullable
   private static QuestData loadedData;
   @Nullable
   private static Map<String, QuestLoader.Site> loadedSites;
   private static List<FieldLandmarks.Marker> markers = List.of();

   private FieldLandmarks() {
   }

   static boolean visit(QuestData data, QuestState traveler, Vec3 feet) {
      if (traveler.started && !traveler.chapterDone && QuestRules.isDone(traveler, "prelude/m4")) {
         Map<String, QuestLoader.Site> sites = QuestLoader.sites();
         if (loadedData != data || loadedSites != sites) {
            Map<String, FieldLandmarks.Marker> distinct = new LinkedHashMap<>();

            for (QuestData.Quest quest : data.quests) {
               if (quest.trigger != null) {
                  add(distinct, quest.trigger.place, quest.trigger.anchor);
               }

               for (QuestData.Step step : quest.steps) {
                  if ("reach".equals(step.type)) {
                     add(distinct, step.place, step.anchor);
                  } else if ("field_deed".equals(step.type)) {
                     if (step.waypoint != null) {
                        add(distinct, step.place, step.waypoint.anchor);
                     }

                     for (String anchor : step.landmarks) {
                        add(distinct, step.place, anchor);
                     }
                  }
               }
            }

            loadedData = data;
            loadedSites = sites;
            markers = List.copyOf(distinct.values());
         }

         return visit(markers, traveler, feet);
      } else {
         return false;
      }
   }

   static boolean visit(List<FieldLandmarks.Marker> markers, QuestState traveler, Vec3 feet) {
      boolean changed = false;

      for (FieldLandmarks.Marker marker : markers) {
         if (feet.distanceToSqr(marker.position) <= 36.0 && !traveler.flags.getOrDefault(marker.flag, false)) {
            traveler.flags.put(marker.flag, true);
            changed = true;
         }
      }

      return changed;
   }

   private static void add(Map<String, FieldLandmarks.Marker> result, @Nullable String place, @Nullable String anchor) {
      if (place != null && anchor != null) {
         Vec3 position = SiteGround.anchor(place, anchor);
         if (position != null) {
            String flag = "hage.site." + place + "." + anchor;
            result.putIfAbsent(flag, new FieldLandmarks.Marker(flag, position));
         }
      }
   }

   record Marker(String flag, Vec3 position) {
   }
}
