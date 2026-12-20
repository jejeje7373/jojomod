package com.blockclover.quest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import org.jspecify.annotations.Nullable;

public record QuestSave(JsonObject json, @Nullable String unreadable) {
   public static final QuestSave EMPTY = new QuestSave(new JsonObject());
   static final Codec<QuestSave> READABLE = Codec.STRING.comapFlatMap(QuestSave::parse, save -> save.json.toString());
   public static final MapCodec<QuestSave> CODEC = Codec.either(READABLE, Codec.STRING)
      .xmap(
         e -> (QuestSave)e.map(Function.identity(), s -> new QuestSave(new JsonObject(), s)),
         save -> save.unreadable == null ? Either.left(save) : Either.right(save.unreadable)
      )
      .fieldOf("state");
   private static final List<Consumer<JsonObject>> MIGRATIONS = List.of(
      json -> {},
      QuestSave::raceBeforeHillLoop,
      QuestSave::firstSparkInM4,
      QuestSave::towerFirst,
      QuestSave::breadAfterLily,
      QuestSave::juneSkullApproach,
      QuestSave::fieldTraining,
      QuestSave::fieldPatrols,
      QuestSave::wave2Fixes,
      QuestSave::reworkPrelude,
      QuestSave::yunoYardSpar,
      json -> {}
   );
   static final Map<String, String> RENAMED_QUESTS = Map.of();
   static final Map<String, String> RENAMED_FLAGS = Map.of();

   public QuestSave(JsonObject json) {
      this(json, null);
   }

   private static DataResult<QuestSave> parse(String text) {
      try {
         QuestSave save = new QuestSave(JsonParser.parseString(text).getAsJsonObject());
         save.schema();
         return DataResult.success(save);
      } catch (RuntimeException var2) {
         return DataResult.error(() -> "Not a quest save: " + var2.getMessage());
      }
   }

   public boolean isEmpty() {
      return this.json.isEmpty() && this.unreadable == null;
   }

   private int schema() {
      return this.json.has("schema") ? this.json.get("schema").getAsInt() : 0;
   }

   public boolean newer() {
      return this.schema() > 12 || QuestContentHistory.versionOf(this.json) > QuestContentHistory.RELEASED.version();
   }

   public QuestState state() {
      return QuestState.fromJson(this.upgrade().record.json);
   }

   boolean needsUpgrade() {
      return !this.isEmpty()
         && this.unreadable == null
         && !this.newer()
         && (this.schema() < 12 || QuestContentHistory.versionOf(this.json) < QuestContentHistory.RELEASED.version());
   }

   String revision() {
      return "schema-" + this.schema() + "-content-" + QuestContentHistory.versionOf(this.json);
   }

   Map<String, String> backup(Map<String, String> previous) {
      String key = this.revision();
      String snapshot = this.json.toString();
      if (snapshot.equals(previous.get(key))) {
         return previous;
      } else {
         if (previous.containsKey(key)) {
            byte[] bytes = snapshot.getBytes(StandardCharsets.UTF_8);
            key = key + "-" + UUID.nameUUIDFromBytes(bytes);
         }

         if (snapshot.equals(previous.get(key))) {
            return previous;
         } else {
            LinkedHashMap<String, String> next = new LinkedHashMap<>(previous);
            if (next.putIfAbsent(key, snapshot) != null) {
               throw new IllegalStateException("Conflicting quest migration backups for " + key);
            } else {
               return Map.copyOf(next);
            }
         }
      }
   }

   QuestSave.Upgrade upgrade() {
      if (!this.newer() && this.unreadable == null) {
         JsonObject copy = this.json.deepCopy();

         for (int schema = this.schema(); schema < 12; schema++) {
            MIGRATIONS.get(schema).accept(copy);
         }

         copy.addProperty("schema", 12);
         rename(copy, "quests", RENAMED_QUESTS);
         rename(copy, "flags", RENAMED_FLAGS);
         List<String> changes = QuestContentHistory.RELEASED.upgrade(copy);
         if (this.needsUpgrade()) {
            JsonObject oldRows = object(this.json, "quests");
            JsonObject newRows = object(copy, "quests");
            int identified = 0;

            for (Entry<String, JsonElement> entry : newRows.entrySet()) {
               JsonObject row = entry.getValue().getAsJsonObject();
               JsonObject old = object(oldRows, entry.getKey());
               if (row.has("stepId") && !old.has("stepId")) {
                  identified++;
               }

               if (row.has("status") && !row.get("status").equals(old.get("status")) || row.has("step") && !row.get("step").equals(old.get("step"))) {
                  changes.add(entry.getKey() + " " + old.get("status") + "/" + old.get("step") + " -> " + row.get("status") + "/" + row.get("step"));
               }
            }

            if (identified > 0) {
               changes.add("bound " + identified + " saved objectives to stable IDs");
            }
         }

         return new QuestSave.Upgrade(new QuestSave(copy), changes);
      } else {
         return new QuestSave.Upgrade(this, List.of());
      }
   }

   private static void raceBeforeHillLoop(JsonObject record) {
      JsonObject m4 = record.has("quests") && record.get("quests").isJsonObject() && record.getAsJsonObject("quests").has("prelude/m4")
         ? record.getAsJsonObject("quests").getAsJsonObject("prelude/m4")
         : null;
      if (m4 != null && m4.has("step") && m4.get("step").getAsInt() >= 3) {
         m4.addProperty("step", m4.get("step").getAsInt() + 1);
      }
   }

   private static void firstSparkInM4(JsonObject record) {
      JsonObject quests = record.has("quests") && record.get("quests").isJsonObject() ? record.getAsJsonObject("quests") : new JsonObject();
      JsonObject m4 = quests.has("prelude/m4") ? quests.getAsJsonObject("prelude/m4") : null;
      int step = m4 != null && m4.has("step") ? m4.get("step").getAsInt() : 0;
      if (step >= 2) {
         m4.addProperty("step", step + (step >= 4 ? 3 : 2));
      }

      if (quests.remove("prelude/m4b") != null && record.has("flags") && record.get("flags").isJsonObject()) {
         record.getAsJsonObject("flags").addProperty("prelude.m4.done", true);
      }
   }

   private static void towerFirst(JsonObject record) {
      JsonObject quests = object(record, "quests");
      JsonObject flags = object(record, "flags");
      if (record.has("month")) {
         record.addProperty("month", Math.max(0, record.get("month").getAsInt() - 1));
      }

      moveStep(quests, "prelude/m4", step -> step >= 4 ? step + 2 : step);
      moveStep(quests, "prelude/m6", step -> Math.max(0, step - 1));
      moveStep(quests, "prelude/m7", step -> step + 1);
      if (record.has("tracked") && "prelude/m8".equals(record.get("tracked").getAsString())) {
         record.remove("tracked");
      }

      boolean received = set(flags, "prelude.m6.done")
         || set(flags, "grimoire.received")
         || done(quests, "prelude/m6")
         || quests.has("prelude/m7")
         || set(flags, "prelude.m7.done");
      if (received) {
         flags.addProperty("prelude.m6.done", true);
      } else if (record.has("started") && record.get("started").getAsBoolean()) {
         flags.addProperty("prelude.tower.owed", true);
         if (!record.has("untracked") || !record.get("untracked").getAsBoolean()) {
            record.addProperty("tracked", "prelude/m6");
         }
      }

      record.add("quests", quests);
      record.add("flags", flags);
   }

   private static void breadAfterLily(JsonObject record) {
      moveStep(object(record, "quests"), "prelude/m1", step -> step >= 1 ? step + 1 : step);
   }

   private static void juneSkullApproach(JsonObject record) {
      JsonObject progress = object(object(record, "quests"), "prelude/jun_grow");
      if (progress.has("step") && (!progress.has("status") || "active".equals(progress.get("status").getAsString()))) {
         int step = progress.get("step").getAsInt();
         if (step >= 2) {
            progress.addProperty("step", step >= 3 ? 5 : 2);
            progress.addProperty("count", 0);
            progress.remove("opened");
         }
      }
   }

   private static void fieldTraining(JsonObject record) {
      JsonObject quests = object(record, "quests");
      JsonObject m4 = object(quests, "prelude/m4");
      if (m4.has("status") && "active".equals(m4.get("status").getAsString()) && m4.has("step") && m4.get("step").getAsInt() == 4) {
         m4.addProperty("count", 0);
         JsonObject hits = object(record, "drillHits");
         hits.remove("mana_rest");
         hits.remove("moving_target");
      }

      for (String name : List.of("er_practice", "er_tatoes", "er_carrots", "er_wheat", "er_tempura", "er_stew", "er_firewood", "ev_crops", "ev_storm")) {
         String id = "prelude/" + name;
         JsonObject row = object(quests, id);
         if (row.has("status") && "active".equals(row.get("status").getAsString())) {
            row.addProperty("status", "lapsed");
         }

         if (record.has("tracked") && record.get("tracked").isJsonPrimitive() && id.equals(record.get("tracked").getAsString())) {
            record.remove("tracked");
            record.addProperty("waitDetour", false);
         }
      }
   }

   private static void fieldPatrols(JsonObject record) {
      JsonObject quests = object(record, "quests");
      JsonObject flags = object(record, "flags");
      int day = record.has("day") && record.get("day").isJsonPrimitive() ? record.get("day").getAsInt() : 1;
      Map<String, String> retiredSides = Map.of("prelude/may_chores", "prelude/may_waybill", "prelude/jun_festival", "prelude/jun_fence_prowler");

      for (Entry<String, String> entry : retiredSides.entrySet()) {
         String oldId = entry.getKey();
         String newId = entry.getValue();
         if (quests.has(oldId) && quests.get(oldId).isJsonObject()) {
            JsonObject old = quests.getAsJsonObject(oldId);
            if (old.has("status") && "active".equals(old.get("status").getAsString())) {
               old.addProperty("status", "lapsed");
               boolean accepted = old.has("step") && old.get("step").getAsInt() > 0 || matches(record, "trainingSide", oldId);
               if (accepted && !quests.has(newId)) {
                  JsonObject fresh = new JsonObject();
                  fresh.addProperty("status", "active");
                  fresh.addProperty("step", 0);
                  fresh.addProperty("count", 0);
                  fresh.addProperty("stepDay", day);
                  fresh.addProperty("completions", 0);
                  quests.add(newId, fresh);
               }

               if (matches(record, "tracked", oldId)) {
                  record.addProperty("tracked", newId);
               }

               if (matches(record, "trainingSide", oldId)) {
                  record.addProperty("trainingSide", newId);
               }
            }
         }
      }

      String matriarchId = "prelude/jul_matriarch";
      if (quests.has(matriarchId) && quests.get(matriarchId).isJsonObject()) {
         JsonObject matriarch = quests.getAsJsonObject(matriarchId);
         boolean active = matriarch.has("status") && "active".equals(matriarch.get("status").getAsString());
         int step = matriarch.has("step") ? matriarch.get("step").getAsInt() : 0;
         if (active && step == 0 && !set(flags, "hage.site.skull.wallow") && !set(flags, "hage.field.matriarch")) {
            quests.remove(matriarchId);
            if (matches(record, "tracked", matriarchId)) {
               record.remove("tracked");
               record.addProperty("waitDetour", false);
            }

            if (matches(record, "trainingSide", matriarchId)) {
               record.remove("trainingSide");
            }
         }
      }

      JsonObject hits = record.has("drillHits") && record.get("drillHits").isJsonObject() ? record.getAsJsonObject("drillHits") : null;

      for (Entry<String, Integer> replaced : Map.of(
            "prelude/apr_water", 1, "prelude/may_mark", 1, "prelude/may_first_to_yield", 1, "prelude/jul_wolves", 3, matriarchId, 1
         )
         .entrySet()) {
         String id = replaced.getKey();
         if (quests.has(id) && quests.get(id).isJsonObject()) {
            JsonObject q = quests.getAsJsonObject(id);
            if (q.has("status") && "active".equals(q.get("status").getAsString()) && q.has("step") && q.get("step").getAsInt() == replaced.getValue()) {
               q.addProperty("count", 0);
               if (q.has("roadBits")) {
                  q.addProperty("roadBits", 0);
               }

               if (hits != null && "prelude/apr_water".equals(id)) {
                  hits.remove("cast_range");
               }

               if (hits != null && "prelude/may_mark".equals(id)) {
                  hits.remove("moving_target");
               }

               if (matriarchId.equals(id)) {
                  q.addProperty("step", 0);
               }
            }
         }
      }

      if (record.has("quests") || !quests.isEmpty()) {
         record.add("quests", quests);
      }
   }

   private static void wave2Fixes(JsonObject record) {
      JsonObject quests = object(record, "quests");
      JsonObject flags = object(record, "flags");
      JsonObject hits = record.has("drillHits") && record.get("drillHits").isJsonObject() ? record.getAsJsonObject("drillHits") : null;
      if (quests.has("prelude/m4") && quests.get("prelude/m4").isJsonObject()) {
         JsonObject m4 = quests.getAsJsonObject("prelude/m4");
         if (matches(m4, "status", "active") && m4.has("step")) {
            int step = m4.get("step").getAsInt();
            if (step == 9) {
               m4.addProperty("count", 0);
               if (hits != null) {
                  hits.remove("log_carry");
               }
            } else if (step >= 10) {
               m4.addProperty("step", step - 1);
            }
         }
      }

      if (quests.has("prelude/apr_water") && quests.get("prelude/apr_water").isJsonObject()) {
         JsonObject april = quests.getAsJsonObject("prelude/apr_water");
         if (matches(april, "status", "active") && april.has("step")) {
            int step = april.get("step").getAsInt();
            if (step <= 1) {
               april.addProperty("step", 0);
               april.addProperty("count", 0);
            } else if (step == 2) {
               april.addProperty("step", 1);
               april.addProperty("count", 0);
            } else {
               april.addProperty("step", 3);
               april.addProperty("count", 0);
            }
         }
      }

      if (quests.has("prelude/may_waybill") && quests.get("prelude/may_waybill").isJsonObject()) {
         JsonObject bill = quests.getAsJsonObject("prelude/may_waybill");
         if (matches(bill, "status", "active") && bill.has("step")) {
            int step = bill.get("step").getAsInt();
            if (step == 1) {
               if (set(flags, "hage.site.bandit_camp.trail_ash") || set(flags, "hage.field.waybill")) {
                  bill.addProperty("step", 2);
               }
            } else if (step >= 2) {
               bill.addProperty("step", step + 1);
            }
         }
      }

      if (record.has("quests") || !quests.isEmpty()) {
         record.add("quests", quests);
      }
   }

   private static void reworkPrelude(JsonObject record) {
      JsonObject quests = object(record, "quests");
      int day = record.has("day") && record.get("day").isJsonPrimitive() ? record.get("day").getAsInt() : 1;
      String oldId = "prelude/apr_laundry";
      String newId = "prelude/apr_ridge_scouts";
      if (quests.has(oldId) && quests.get(oldId).isJsonObject()) {
         JsonObject old = quests.getAsJsonObject(oldId);
         if (matches(old, "status", "active")) {
            old.addProperty("status", "lapsed");
            boolean accepted = old.has("step") && old.get("step").getAsInt() > 0 || matches(record, "trainingSide", oldId);
            if (accepted && !quests.has(newId)) {
               JsonObject fresh = new JsonObject();
               fresh.addProperty("status", "active");
               fresh.addProperty("step", 0);
               fresh.addProperty("count", 0);
               fresh.addProperty("stepDay", day);
               fresh.addProperty("completions", 0);
               quests.add(newId, fresh);
            }

            if (matches(record, "tracked", oldId)) {
               record.addProperty("tracked", newId);
            }

            if (matches(record, "trainingSide", oldId)) {
               record.addProperty("trainingSide", newId);
            }
         }
      }

      if (quests.has("prelude/jun_grow") && quests.get("prelude/jun_grow").isJsonObject()) {
         JsonObject grow = quests.getAsJsonObject("prelude/jun_grow");
         if (matches(grow, "status", "active") && grow.has("step") && grow.get("step").getAsInt() >= 3) {
            grow.addProperty("step", grow.get("step").getAsInt() + 1);
         }
      }

      if (quests.has("prelude/jun_whisper") && quests.get("prelude/jun_whisper").isJsonObject()) {
         JsonObject whisper = quests.getAsJsonObject("prelude/jun_whisper");
         if (matches(whisper, "status", "active")) {
            whisper.addProperty("step", 0);
            whisper.addProperty("count", 0);
         }
      }

      if (quests.has("prelude/jul_wolves") && quests.get("prelude/jul_wolves").isJsonObject()) {
         JsonObject wolves = quests.getAsJsonObject("prelude/jul_wolves");
         if (matches(wolves, "status", "active") && wolves.has("step") && wolves.get("step").getAsInt() >= 4) {
            wolves.addProperty("step", 4);
            wolves.addProperty("count", 0);
         }
      }

      if (record.has("quests") || !quests.isEmpty()) {
         record.add("quests", quests);
      }
   }

   private static void yunoYardSpar(JsonObject record) {
      JsonObject quests = object(record, "quests");
      JsonObject flags = object(record, "flags");
      String id = "prelude/jul_yuno_practice";
      if (quests.has(id) && quests.get(id).isJsonObject()) {
         JsonObject yuno = quests.getAsJsonObject(id);
         if (matches(yuno, "status", "active")) {
            int step = yuno.has("step") && yuno.get("step").isJsonPrimitive() ? yuno.get("step").getAsInt() : 0;
            if (set(flags, "hage.field.wind_spar") && step < 2) {
               yuno.addProperty("step", 2);
               yuno.addProperty("count", 0);
               yuno.remove("opened");
            } else if (step <= 0) {
               yuno.addProperty("step", 0);
               yuno.addProperty("count", 0);
               yuno.remove("opened");
            }
         }
      }

      String fortId = "prelude/aug_stronghold";
      if (quests.has(fortId) && quests.get(fortId).isJsonObject()) {
         JsonObject fort = quests.getAsJsonObject(fortId);
         if (matches(fort, "status", "active")) {
            int step = fort.has("step") && fort.get("step").isJsonPrimitive() ? fort.get("step").getAsInt() : 0;
            if (step == 2) {
               fort.addProperty("step", 2);
               fort.addProperty("count", 0);
               fort.remove("opened");
            } else if (step == 3) {
               fort.addProperty("step", 4);
               fort.addProperty("count", 0);
               fort.remove("opened");
            } else if (step >= 4) {
               fort.addProperty("step", 5);
               fort.addProperty("count", 0);
               fort.remove("opened");
            }
         }
      }

      if (record.has("quests") || !quests.isEmpty()) {
         record.add("quests", quests);
      }
   }

   private static boolean matches(JsonObject record, String field, String value) {
      return record.has(field) && record.get(field).isJsonPrimitive() && value.equals(record.get(field).getAsString());
   }

   private static JsonObject object(JsonObject record, String name) {
      return record.has(name) && record.get(name).isJsonObject() ? record.getAsJsonObject(name) : new JsonObject();
   }

   private static boolean set(JsonObject flags, String flag) {
      return flags.has(flag) && flags.get(flag).getAsBoolean();
   }

   private static boolean done(JsonObject quests, String quest) {
      return quests.has(quest) && quests.getAsJsonObject(quest).has("status") && "done".equals(quests.getAsJsonObject(quest).get("status").getAsString());
   }

   private static void moveStep(JsonObject quests, String quest, IntUnaryOperator to) {
      if (quests.has(quest) && !done(quests, quest) && quests.getAsJsonObject(quest).has("step")) {
         JsonObject progress = quests.getAsJsonObject(quest);
         progress.addProperty("step", to.applyAsInt(progress.get("step").getAsInt()));
      }
   }

   private static void rename(JsonObject record, String table, Map<String, String> renames) {
      if (record.has(table) && record.get(table).isJsonObject()) {
         JsonObject entries = record.getAsJsonObject(table);
         renames.forEach((from, to) -> {
            if (entries.has(from)) {
               JsonElement value = entries.remove(from);
               if (!entries.has(to)) {
                  entries.add(to, value);
               }
            }
         });
      }
   }

   public QuestSave with(QuestState state) {
      if (!this.newer() && this.unreadable == null) {
         JsonObject next = this.json.deepCopy();
         JsonObject current = state.toJson();
         JsonObject quests = object(next, "quests");

         for (Entry<String, JsonElement> entry : current.getAsJsonObject("quests").entrySet()) {
            JsonObject row = entry.getValue().getAsJsonObject();
            JsonObject original = object(quests, entry.getKey());
            original.entrySet().forEach(field -> {
               if (!row.has((String)field.getKey()) && !List.of("resumeAfter", "stepId", "checkpointStepId", "contentPassed").contains(field.getKey())) {
                  row.add((String)field.getKey(), (JsonElement)field.getValue());
               }
            });
         }

         current.entrySet().forEach(e -> next.add((String)e.getKey(), (JsonElement)e.getValue()));

         for (String nullable : List.of("tracked", "trainingSide", "montage", "monthStart", "contentIntroduced")) {
            if (!current.has(nullable)) {
               next.remove(nullable);
            }
         }

         QuestContentHistory.RELEASED.stamp(next);
         return new QuestSave(next);
      } else {
         return this;
      }
   }

   record Upgrade(QuestSave record, List<String> changes) {
   }
}
