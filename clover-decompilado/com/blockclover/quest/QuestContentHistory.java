package com.blockclover.quest;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Map.Entry;
import java.util.stream.Collectors;

final class QuestContentHistory {
   private final List<QuestContentHistory.Revision> releases;
   private static final Set<String> PROGRESS_KEYS = Arrays.stream(QuestState.Progress.class.getFields())
      .map(Field::getName)
      .collect(Collectors.toUnmodifiableSet());
   static final QuestContentHistory RELEASED = load();
   static final String RESOURCE = "/data/blockclover/quests/content_history.json";

   private static QuestContentHistory load() {
      try {
         QuestContentHistory var1;
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(QuestContentHistory.class.getResourceAsStream("/data/blockclover/quests/content_history.json")), StandardCharsets.UTF_8
            )) {
            var1 = new QuestContentHistory(JsonParser.parseReader(in));
         }

         return var1;
      } catch (IOException var5) {
         throw new IllegalStateException("Cannot load the released story manifest", var5);
      }
   }

   QuestContentHistory(JsonElement json) {
      this.releases = List.of((QuestContentHistory.Revision[])new Gson().fromJson(json, QuestContentHistory.Revision[].class));
      if (this.releases.isEmpty()) {
         throw new IllegalArgumentException("Empty quest content history");
      }
   }

   int version() {
      return this.releases.size();
   }

   static int versionOf(JsonObject save) {
      return number(save, "contentVersion", 0);
   }

   private static int number(JsonObject row, String name, int missing) {
      return row.has(name) ? row.get(name).getAsInt() : missing;
   }

   private static String string(JsonObject row, String name) {
      return row.has(name) && !row.get(name).isJsonNull() ? row.get(name).getAsString() : "";
   }

   private static JsonObject object(JsonObject row, String name) {
      if (!row.has(name) || row.get(name).isJsonNull()) {
         row.add(name, new JsonObject());
      }

      return row.getAsJsonObject(name);
   }

   private static boolean open(JsonObject row) {
      return List.of("active", "paused").contains(string(row, "status"));
   }

   private static int find(List<List<String>> steps, String id) {
      for (int i = 0; i < steps.size(); i++) {
         if (steps.get(i).getFirst().equals(id)) {
            return i;
         }
      }

      return -1;
   }

   private static int position(JsonObject row, List<List<String>> steps, String index, String key) {
      String id = string(row, key);
      int result = id.isEmpty() ? number(row, index, 0) : find(steps, id);
      if (result < 0) {
         throw new IllegalStateException("Unknown saved quest objective " + id);
      } else {
         return Math.min(result, steps.size());
      }
   }

   private static void stamp(JsonObject row, List<List<String>> steps, String index, String key, boolean keep) {
      int at = number(row, index, 0);
      if (keep && at >= 0 && at < steps.size()) {
         row.addProperty(key, steps.get(at).getFirst());
      } else {
         row.remove(key);
      }
   }

   private static void stampRow(JsonObject row, List<List<String>> steps) {
      stamp(row, steps, "step", "stepId", open(row));
      stamp(row, steps, "checkpointStep", "checkpointStepId", row.has("checkpointStep"));
   }

   void stamp(JsonObject save) {
      save.addProperty("contentVersion", this.version());
      if (save.has("quests")) {
         Map<String, List<List<String>>> layout = this.releases.getLast().quests;
         save.getAsJsonObject("quests").entrySet().forEach(e -> {
            if (layout.containsKey(e.getKey())) {
               stampRow(((JsonElement)e.getValue()).getAsJsonObject(), layout.get(e.getKey()));
            }
         });
      }
   }

   void validateLoaded(QuestData data) {
      Map<String, List<List<String>>> layout = this.releases.getLast().quests;
      if (data.quests.size() != layout.size()) {
         throw new IllegalArgumentException("Quest list differs from content manifest");
      } else {
         for (QuestData.Quest quest : data.quests) {
            List<List<String>> steps = layout.get(quest.id);
            if (steps == null || !steps.stream().map(List::getFirst).toList().equals(quest.steps.stream().map(s -> s.id).toList())) {
               throw new IllegalArgumentException("Step list differs from content manifest for " + quest.id);
            }
         }
      }
   }

   private static void redirect(JsonObject record, String field, String from, String to) {
      if (from.equals(string(record, field))) {
         if (to == null) {
            record.remove(field);
         } else {
            record.addProperty(field, to);
         }
      }
   }

   private static void redirect(JsonObject save, JsonObject quests, String from, String to) {
      redirect(save, "tracked", "discover:" + from, to == null ? null : "discover:" + to);
      redirect(save, "tracked", from, to);
      redirect(save, "trainingSide", from, to);

      for (Entry<String, JsonElement> entry : quests.entrySet()) {
         JsonObject row = entry.getValue().getAsJsonObject();
         if (from.equals(string(row, "resumeAfter")) && to == null && "paused".equals(string(row, "status"))) {
            row.addProperty("status", "active");
         }

         redirect(row, "resumeAfter", from, to);
      }
   }

   private static Set<String> strings(JsonObject obj, String key) {
      Set<String> values = new LinkedHashSet<>();
      if (obj.has(key)) {
         obj.getAsJsonArray(key).forEach(v -> values.add(v.getAsString()));
      }

      return values;
   }

   private static void strings(JsonObject obj, String key, Set<String> values) {
      if (values.isEmpty()) {
         obj.remove(key);
      } else {
         JsonArray array = new JsonArray();
         values.forEach(array::add);
         obj.add(key, array);
      }
   }

   private static JsonObject mergeRows(JsonObject migrated, JsonObject existing, List<List<String>> steps) {
      int oldRank = rank(migrated);
      int newRank = rank(existing);
      int oldIndex = knownIndex(migrated, steps);
      int newIndex = knownIndex(existing, steps);
      boolean keepExisting = newRank > oldRank
         || newRank == oldRank && (newIndex > oldIndex || newIndex == oldIndex && number(existing, "count", 0) > number(migrated, "count", 0));
      JsonObject winner = keepExisting ? existing : migrated;
      JsonObject other = keepExisting ? migrated : existing;
      other.entrySet().forEach(e -> {
         String key = (String)e.getKey();
         if (!winner.has(key) && !PROGRESS_KEYS.contains(key) && !List.of("stepId", "checkpointStepId", "practice").contains(key)) {
            winner.add(key, (JsonElement)e.getValue());
         }
      });
      if (other.has("paid") && other.get("paid").getAsBoolean()) {
         winner.addProperty("paid", true);
      }

      for (String k : List.of("completions", "roadPaidXp")) {
         if (other.has(k)) {
            long current = winner.has(k) ? winner.get(k).getAsLong() : 0L;
            winner.addProperty(k, Math.max(current, other.get(k).getAsLong()));
         }
      }

      if (oldIndex == newIndex && other.has("roadBits")) {
         winner.addProperty("roadBits", number(winner, "roadBits", 0) | number(other, "roadBits", 0));
      }

      Set<String> passed = strings(winner, "contentPassed");
      passed.addAll(strings(other, "contentPassed"));
      strings(winner, "contentPassed", passed);
      if ("done".equals(string(winner, "status"))) {
         winner.addProperty("step", steps.size());
         winner.remove("stepId");
      }

      return winner;
   }

   private static int rank(JsonObject p) {
      return "done".equals(string(p, "status")) ? 2 : (open(p) ? 1 : 0);
   }

   private static int knownIndex(JsonObject p, List<List<String>> steps) {
      return string(p, "stepId").isEmpty() ? number(p, "step", 0) : find(steps, string(p, "stepId"));
   }

   List<String> upgrade(JsonObject save) {
      int version = versionOf(save);
      if (version >= 0 && version <= this.version()) {
         List<String> changes = new ArrayList<>();
         JsonObject quests = object(save, "quests");

         for (int i = Math.max(1, version); i < this.releases.size(); i++) {
            Map<String, List<List<String>>> before = this.releases.get(i - 1).quests;
            QuestContentHistory.Revision next = this.releases.get(i);
            LinkedHashMap<String, JsonObject> collisions = new LinkedHashMap<>();
            Set<String> introduced = strings(save, "contentIntroduced");
            JsonObject flags = object(save, "flags");
            next.questAliases.forEach((qx, dest) -> {
               if (introduced.remove(qx)) {
                  introduced.add(dest);
               }

               JsonElement flag = flags.get(QuestRules.doneFlag(qx));
               if (flag != null && flag.getAsBoolean()) {
                  flags.addProperty(QuestRules.doneFlag(dest), true);
               }

               redirect(save, quests, qx, dest);
            });
            next.retired.forEach((qx, dest) -> {
               introduced.remove(qx);
               if (quests.has(qx) && open(quests.getAsJsonObject(qx))) {
                  quests.getAsJsonObject(qx).addProperty("status", "lapsed");
                  changes.add("retired " + qx);
               }

               redirect(save, quests, qx, dest);
            });

            for (String q : next.quests.keySet()) {
               if (!before.containsKey(q) && !next.questAliases.containsValue(q)) {
                  introduced.add(q);
               }
            }

            strings(save, "contentIntroduced", introduced);
            before.forEach((qx, steps) -> {
               String dest = next.questAliases.getOrDefault(qx, qx);
               List<List<String>> newSteps = next.quests.get(dest);
               if (newSteps != null && quests.has(qx)) {
                  JsonObject row = quests.getAsJsonObject(qx);
                  if (!dest.equals(qx)) {
                     if (quests.has(dest)) {
                        collisions.put(dest, quests.getAsJsonObject(dest));
                     }

                     quests.remove(qx);
                     quests.add(dest, row);
                     changes.add(qx + " -> " + dest);
                  }

                  if ("done".equals(string(row, "status"))) {
                     row.addProperty("step", newSteps.size());
                     row.remove("stepId");
                  }

                  if (open(row)) {
                     Map<String, String> aliases = next.stepAliases;
                     int from = position(row, (List<List<String>>)steps, "step", "stepId");
                     String oldId = from < steps.size() ? steps.get(from).getFirst() : "<end>";
                     String ref = qx + "#" + oldId;
                     String target = aliases.getOrDefault(ref, oldId);
                     int to = from != steps.size() && !"$end".equals(target) ? find(newSteps, target) : newSteps.size();
                     if (to < 0) {
                        throw new IllegalStateException("Missing saved objective destination for " + ref);
                     } else {
                        if (next.reset.contains(ref)) {
                           for (String field : List.of("count", "roadBits", "routeIndex")) {
                              row.addProperty(field, 0);
                           }

                           row.addProperty("stepDay", number(save, "day", 1));
                           row.addProperty("opened", false);
                           row.addProperty("checkpointStep", -1);
                           row.addProperty("retryEscort", false);
                           changes.add("reset local credit for " + ref);
                        }

                        if (number(row, "checkpointStep", -1) >= 0) {
                           int index = position(row, (List<List<String>>)steps, "checkpointStep", "checkpointStepId");
                           String checkpoint = index < steps.size() ? steps.get(index).getFirst() : "";
                           row.addProperty("checkpointStep", find(newSteps, aliases.getOrDefault(qx + "#" + checkpoint, checkpoint)));
                        }

                        Set<String> cleared = new HashSet<>();
                        Set<String> passed = strings(row, "contentPassed");
                        steps.subList(0, from).forEach(s -> passed.add(s.getFirst()));

                        for (String p : passed) {
                           cleared.add(aliases.getOrDefault(qx + "#" + p, p));
                        }

                        passed.clear();

                        for (int j = to + 1; j < newSteps.size(); j++) {
                           if (cleared.contains(newSteps.get(j).getFirst())) {
                              passed.add(newSteps.get(j).getFirst());
                           }
                        }

                        strings(row, "contentPassed", passed);
                        if (from != to || aliases.containsKey(ref)) {
                           changes.add(ref + " -> " + dest + "#" + (to < newSteps.size() ? newSteps.get(to).getFirst() : "<end>"));
                        }

                        row.addProperty("step", to);
                        stampRow(row, newSteps);
                     }
                  }
               }
            });
            collisions.forEach((id, existing) -> quests.add(id, mergeRows(quests.getAsJsonObject(id), existing, next.quests.get(id))));
         }

         quests.entrySet().forEach(e -> {
            List<List<String>> steps = this.releases.getLast().quests.get(e.getKey());
            JsonObject p = ((JsonElement)e.getValue()).getAsJsonObject();
            if (steps != null && open(p)) {
               p.addProperty("step", position(p, steps, "step", "stepId"));
               if (number(p, "checkpointStep", -1) >= 0) {
                  p.addProperty("checkpointStep", position(p, steps, "checkpointStep", "checkpointStepId"));
               }
            }
         });
         this.stamp(save);
         return changes;
      } else {
         throw new IllegalStateException("Unsupported quest content version " + version);
      }
   }

   private record Revision(
      Map<String, List<List<String>>> quests, Map<String, String> questAliases, Map<String, String> retired, Map<String, String> stepAliases, Set<String> reset
   ) {
   }
}
