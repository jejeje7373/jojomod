package com.blockclover.quest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public final class QuestValidator {
   private static final Pattern HYPHEN = Pattern.compile("[-\\u2013\\u2014]");
   private static final Map<String, List<String>> STEP_TYPES = Map.ofEntries(
      Map.entry("road_fight", List.of("roster", "count", "place")),
      Map.entry("road_action", List.of("place")),
      Map.entry("road_escort", List.of("place", "route")),
      Map.entry("road_scene", List.of("place", "ticks")),
      Map.entry("talk", List.of("npc", "dialogue", "place")),
      Map.entry("reach", List.of("place")),
      Map.entry("field_deed", List.of("place", "deed")),
      Map.entry("farm_visit", List.of("place")),
      Map.entry("recover", List.of("place", "item", "count")),
      Map.entry("gather", List.of("crop", "count", "field")),
      Map.entry("cook", List.of("dish", "place")),
      Map.entry("eat", List.of()),
      Map.entry("kill", List.of("enemy", "levels", "place")),
      Map.entry("drill", List.of("drill", "place")),
      Map.entry("companions_depart", List.of("place")),
      Map.entry("ceremony_received", List.of("place")),
      Map.entry("sleep", List.of()),
      Map.entry("day_passed", List.of()),
      Map.entry("level_at_least", List.of("level")),
      Map.entry("time_window", List.of("window", "place")),
      Map.entry("open_journal", List.of()),
      Map.entry("spend_points", List.of())
   );
   private static final List<String> UI_KEYS = List.of(
      "continue",
      "farewell",
      "level_up",
      "gate_held",
      "sleep_where",
      "rested",
      "wait_person",
      "wait_time",
      "wait_rest",
      "rest_this_evening",
      "rest_next_evening",
      "needs_level",
      "chapter_end",
      "month_gate",
      "month_gate_training",
      "suggested_level",
      "where",
      "montage_xp",
      "montage_levels",
      "montage_points",
      "drill_pays"
   );
   private static final Map<String, List<String>> CONDITIONS = Map.of(
      "flag",
      List.of("flag"),
      "notFlag",
      List.of("flag"),
      "questDone",
      List.of("quest"),
      "questNotStarted",
      List.of("quest"),
      "trustAtLeast",
      List.of("npc", "value"),
      "monthAtLeast",
      List.of("month")
   );
   private static final Set<String> ACTIONS = Set.of("setFlag", "discover", "trust", "giveItem", "race");
   private static final Set<String> KINDS = Set.of("main", "side", "hidden", "event", "errand");
   private static final Set<String> MOVE_KINDS = Set.of("spell", "mode", "melee", "enemy_attack");
   private static final Set<String> MOVE_STATUS = Set.of("in_game", "lab_only", "to_build", "external");
   private static final List<String> LISTS = List.of(
      "parts", "months", "periods", "places", "npcs", "enemies", "moves", "lockedMoves", "drills", "crops", "dishes", "items", "quests"
   );
   private final List<String> errors = new ArrayList<>();
   private final JsonObject d = new JsonObject();
   private final Set<String> cutscenes = new HashSet<>();
   private final Set<String> fieldDeeds = new HashSet<>();

   private QuestValidator() {
   }

   public static List<String> validate(JsonElement json) {
      if (!json.isJsonObject()) {
         return List.of("file: not an object");
      } else {
         QuestValidator v = new QuestValidator();
         json.getAsJsonObject().entrySet().forEach(e -> v.d.add((String)e.getKey(), (JsonElement)e.getValue()));

         try {
            v.run();
         } catch (RuntimeException var3) {
            v.err("file", "could not be read: " + var3);
         }

         return v.errors;
      }
   }

   private void err(String where, String message) {
      this.errors.add(where + ": " + message);
   }

   private static boolean has(JsonObject o, String field) {
      return o.has(field) && !o.get(field).isJsonNull();
   }

   @Nullable
   private static String str(JsonObject o, String field) {
      return has(o, field) && o.get(field).isJsonPrimitive() ? o.get(field).getAsString() : null;
   }

   private static String show(JsonObject o, String field) {
      return !o.has(field) ? "undefined" : (o.get(field).isJsonPrimitive() ? o.get(field).getAsString() : o.get(field).toString());
   }

   private static double num(JsonObject o, String field) {
      return has(o, field) && o.get(field).isJsonPrimitive() && o.getAsJsonPrimitive(field).isNumber() ? o.get(field).getAsDouble() : Double.NaN;
   }

   private static boolean stableId(JsonElement value) {
      return value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && value.getAsString().matches("[a-z][a-z0-9]*(?:_[a-z0-9]+)*");
   }

   private static boolean whole(JsonObject o, String field) {
      return Double.isFinite(num(o, field)) && num(o, field) == Math.rint(num(o, field));
   }

   private static boolean hour(JsonObject o, String field) {
      return whole(o, field) && num(o, field) >= 0.0 && num(o, field) < 24.0;
   }

   private static JsonObject obj(JsonObject o, String field) {
      return has(o, field) && o.get(field).isJsonObject() ? o.getAsJsonObject(field) : new JsonObject();
   }

   private static List<JsonObject> list(JsonObject o, String field) {
      List<JsonObject> out = new ArrayList<>();
      if (has(o, field) && o.get(field).isJsonArray()) {
         for (JsonElement e : o.getAsJsonArray(field)) {
            if (e.isJsonObject()) {
               out.add(e.getAsJsonObject());
            }
         }
      }

      return out;
   }

   private static List<String> strings(JsonObject o, String field) {
      List<String> out = new ArrayList<>();
      if (has(o, field)) {
         JsonElement value = o.get(field);
         if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(e -> out.add(e.isJsonPrimitive() ? e.getAsString() : e.toString()));
         } else if (value.isJsonPrimitive()) {
            out.add(value.getAsString());
         }
      }

      return out;
   }

   @Nullable
   private static JsonObject byId(List<JsonObject> list, @Nullable String id) {
      for (JsonObject o : list) {
         if (id != null && id.equals(str(o, "id"))) {
            return o;
         }
      }

      return null;
   }

   private boolean known(String list, @Nullable String id) {
      return byId(list(this.d, list), id) != null;
   }

   private boolean period(@Nullable String w) {
      return "any".equals(w) || this.known("periods", w);
   }

   public static List<String> checkNoHyphens(JsonObject questJson, Map<String, String> lang) {
      List<String> found = new ArrayList<>();
      BiConsumer<String, String> check = (where, k) -> {
         if (k != null) {
            String value = lang.get(k);
            if (value != null && HYPHEN.matcher(value).find()) {
               found.add(where + ": hyphen in " + k);
            }
         }
      };

      for (JsonObject q : list(questJson, "quests")) {
         String w = "quest " + show(q, "id");
         check.accept(w, str(q, "title"));
         check.accept(w, str(q, "summary"));
         check.accept(w, str(q, "hint"));
         JsonObject t = obj(q, "trigger");
         check.accept(w, str(t, "hint"));

         for (JsonObject st : list(q, "steps")) {
            String sw = w + " step " + show(st, "id");
            check.accept(sw, str(st, "text"));
            check.accept(sw, str(st, "line"));

            for (JsonObject a : list(st, "alt")) {
               check.accept(sw, str(a, "text"));
            }

            for (JsonObject p : list(st, "pauses")) {
               check.accept(sw, str(p, "line"));
            }

            check.accept(sw, str(obj(st, "waypoint"), "hint"));
            check.accept(sw, str(st, "heldHint"));
         }
      }

      for (Entry<String, JsonElement> entry : obj(questJson, "dialogues").entrySet()) {
         if (entry.getValue().isJsonObject()) {
            JsonObject nodes = obj(entry.getValue().getAsJsonObject(), "nodes");

            for (Entry<String, JsonElement> ne : nodes.entrySet()) {
               if (ne.getValue().isJsonObject()) {
                  JsonObject n = ne.getValue().getAsJsonObject();
                  String nw = "dialogue " + entry.getKey() + " " + ne.getKey();
                  check.accept(nw, str(n, "text"));

                  for (JsonObject a : list(n, "alt")) {
                     check.accept(nw, str(a, "text"));
                  }

                  for (JsonObject r : list(n, "replies")) {
                     check.accept(nw, str(r, "text"));
                  }
               }
            }
         }
      }

      return found;
   }

   private void key(String where, JsonObject o, String field) {
      String k = str(o, field);
      if (k == null || !obj(this.d, "lang").has(k)) {
         this.err(where, "missing lang key " + show(o, field));
      }
   }

   private void keyText(String where, JsonObject o, String field) {
      this.key(where, o, field);
      String k = str(o, field);
      if (k != null && obj(this.d, "lang").has(k)) {
         String v = str(obj(this.d, "lang"), k);
         if (v != null && HYPHEN.matcher(v).find()) {
            this.err(where, "hyphen in " + k);
         }
      }
   }

   private void conditions(String w, JsonObject o, String field) {
      for (JsonObject c : list(o, field)) {
         String type = str(c, "type");
         if (type == null || !CONDITIONS.containsKey(type)) {
            this.err(w, "unknown condition " + show(c, "type"));
         }

         if (c.has("quest") && !this.known("quests", str(c, "quest"))) {
            this.err(w, "condition: unknown quest " + show(c, "quest"));
         }

         if (c.has("month") && !this.known("months", str(c, "month"))) {
            this.err(w, "condition: unknown month " + show(c, "month"));
         }

         if (c.has("npc") && !this.known("npcs", str(c, "npc"))) {
            this.err(w, "condition: unknown npc " + show(c, "npc"));
         }

         for (String f : CONDITIONS.getOrDefault(type, List.of())) {
            if (!c.has(f)) {
               this.err(w, "condition " + type + " needs " + f);
            }
         }

         if ("trustAtLeast".equals(type) && Double.isNaN(num(c, "value"))) {
            this.err(w, "condition trustAtLeast: value must be a number");
         }
      }
   }

   private void alts(String w, JsonObject o) {
      for (JsonObject a : list(o, "alt")) {
         this.keyText(w, a, "text");
         if (!has(a, "if") || !a.get("if").isJsonArray() || a.getAsJsonArray("if").isEmpty()) {
            this.err(w, "alt needs if");
         }

         this.conditions(w, a, "if");
      }
   }

   private void cutscene(String w, JsonObject o) {
      if (o.has("cutscene")) {
         JsonObject c = obj(o, "cutscene");
         if (str(c, "id") == null) {
            this.err(w, "cutscene needs id");
         } else if (!this.cutscenes.add(str(c, "id"))) {
            this.err(w, "duplicate cutscene " + str(c, "id"));
         }

         for (String f : List.of("title", "why")) {
            if (str(c, f) == null) {
               this.err(w, "cutscene needs " + f);
            }
         }

         if (!whole(c, "seconds") || num(c, "seconds") <= 0.0) {
            this.err(w, "cutscene seconds must be a whole number above 0");
         }

         if (c.has("at") && !Set.of("start", "end").contains(show(c, "at"))) {
            this.err(w, "cutscene at must be start or end");
         }
      }
   }

   private void run() {
      if (num(this.d, "schema") != 12.0) {
         this.err("file", "schema " + show(this.d, "schema") + " is not 12");
      }

      for (String l : LISTS) {
         if (has(this.d, l) && this.d.get(l).isJsonArray()) {
            if (list(this.d, l).size() != this.d.getAsJsonArray(l).size()) {
               this.err(l, "an entry is not an object");
            }

            Set<String> seen = new HashSet<>();

            for (JsonObject x : list(this.d, l)) {
               if (!seen.add(show(x, "id"))) {
                  this.err(l, "duplicate id " + show(x, "id"));
               }
            }
         } else {
            this.err("file", l + " is not a list");
            this.d.add(l, new JsonArray());
         }
      }

      for (String lx : List.of("parts", "months", "periods", "places")) {
         if (list(this.d, lx).isEmpty()) {
            this.err("file", lx + " is empty");
         }
      }

      this.key("file", this.d, "title");
      JsonObject ui = obj(this.d, "ui");
      ui.keySet().forEach(k -> this.key("ui", ui, k));
      UI_KEYS.stream().filter(k -> !ui.has(k)).forEach(k -> this.err("ui", "needs " + k));
      list(this.d, "parts").forEach(p -> {
         this.key("part " + show(p, "id"), p, "title");
         JsonObject last = byId(list(this.d, "quests"), str(p, "closesOn"));
         if (p.has("closesOn") && (last == null || !"main".equals(str(last, "kind")))) {
            this.err("part " + show(p, "id"), "closesOn needs a main quest: " + show(p, "closesOn"));
         }
      });

      for (JsonObject p : list(this.d, "periods")) {
         this.key("period " + show(p, "id"), p, "name");
         this.key("period " + show(p, "id"), p, "when");
         if (!hour(p, "from") || !hour(p, "to")) {
            this.err("period " + show(p, "id"), "from and to must be hours 0-23");
         }
      }

      for (JsonObject px : list(this.d, "places")) {
         this.key("place " + show(px, "id"), px, "name");
         if (!Double.isFinite(num(px, "x")) || !Double.isFinite(num(px, "z"))) {
            this.err("place " + show(px, "id"), "no x, z");
         }
      }

      for (String lxx : List.of("enemies", "drills", "crops", "dishes", "items")) {
         list(this.d, lxx).forEach(xx -> this.key("entry " + show(xx, "id"), xx, "name"));
      }

      for (JsonObject c : list(this.d, "crops")) {
         this.key("crop " + show(c, "id"), c, "hint");
         this.key("crop " + show(c, "id"), c, "stockTitle");
         if (!this.known("places", str(c, "field"))) {
            this.err("crop " + show(c, "id"), "unknown field " + show(c, "field"));
         }
      }

      for (JsonObject xx : list(this.d, "dishes")) {
         JsonObject needs = obj(xx, "needs");
         if (needs.isEmpty()) {
            this.err("dish " + show(xx, "id"), "needs ingredients");
         }

         needs.keySet()
            .stream()
            .filter(cx -> !this.known("crops", cx) || !whole(needs, cx) || num(needs, cx) <= 0.0)
            .forEach(cx -> this.err("dish " + show(x, "id"), "bad ingredient " + cx));
      }

      list(this.d, "enemies").forEach(this::enemy);
      this.moves();

      for (JsonObject r : list(this.d, "drills")) {
         if (!this.known("places", str(r, "place"))) {
            this.err("drill " + show(r, "id"), "unknown place " + show(r, "place"));
         }

         if (!(num(r, "minutes") >= 0.0)) {
            this.err("drill " + show(r, "id"), "needs minutes");
         }
      }

      this.rules();
      Set<String> dialogues = obj(this.d, "dialogues").keySet();

      for (JsonObject n : list(this.d, "npcs")) {
         String w = "npc " + show(n, "id");
         this.key(w, n, "name");
         this.key(w, n, "hint");
         if (!Set.of("commoner", "asta", "yuno").contains(show(n, "preset"))) {
            this.err(w, "unknown preset " + show(n, "preset"));
         }

         if (!this.known("places", str(n, "home"))) {
            this.err(w, "unknown home " + show(n, "home"));
         }

         strings(n, "windows").stream().filter(xx -> !this.period(xx)).forEach(xx -> this.err(w, "unknown window " + xx));
         if (has(n, "idle") && !dialogues.contains(show(n, "idle"))) {
            this.err(w, "unknown idle dialogue " + show(n, "idle"));
         }
      }

      for (JsonObject m : list(this.d, "months")) {
         String wx = "month " + show(m, "id");
         this.key(wx, m, "name");
         this.key(wx, m, "montage");
         if (!this.known("parts", str(m, "part"))) {
            this.err(wx, "unknown part " + show(m, "part"));
         }

         JsonObject cx = byId(list(this.d, "quests"), str(m, "closesOn"));
         if (cx == null || !"main".equals(str(cx, "kind")) || !show(cx, "month").equals(show(m, "id"))) {
            this.err(wx, "closesOn " + show(m, "closesOn") + " is not a main quest of that month");
         }

         this.cutscene(wx, m);
      }

      JsonObject s = obj(this.d, "start");
      if (!this.known("places", str(s, "place")) || !this.known("months", str(s, "month"))) {
         this.err("start", "bad start place or month");
      }

      if (!whole(s, "day") || !hour(s, "hour") || !whole(s, "level") || num(s, "level") < 1.0) {
         this.err("start", "day, hour (0-23) and level (1+) must be whole numbers");
      }

      list(this.d, "quests").forEach(this::quest);
      list(this.d, "quests").forEach(this::cycle);
      obj(this.d, "dialogues").entrySet().forEach(e -> this.dialogue((String)e.getKey(), ((JsonElement)e.getValue()).getAsJsonObject()));
   }

   private void enemy(JsonObject e) {
      String w = "enemy " + show(e, "id");
      if (!Set.of("standard", "elite", "boss").contains(show(e, "kind"))) {
         this.err(w, "unknown kind " + show(e, "kind"));
      }

      if (!Set.of("external", "to_build", "built").contains(show(e, "owner"))) {
         this.err(w, "unknown owner " + show(e, "owner"));
      }

      Set<String> used = new LinkedHashSet<>();
      List<String> levelErrors = new ArrayList<>();
      List<String> range = strings(e, "levels");

      for (JsonObject q : list(this.d, "quests")) {
         for (JsonObject st : list(q, "steps")) {
            if ("kill".equals(str(st, "type")) && show(e, "id").equals(str(st, "enemy"))) {
               used.add(show(q, "id"));

               for (String l : strings(st, "levels")) {
                  if (range.size() == 2
                     && (Double.parseDouble(l) < Double.parseDouble(range.get(0)) || Double.parseDouble(l) > Double.parseDouble(range.get(1)))) {
                     levelErrors.add(show(q, "id") + " uses level " + l + ", outside " + String.join("-", range));
                  }
               }
            }
         }
      }

      List<String> listed = strings(e, "usedIn");
      if (used.size() != listed.size() || !listed.containsAll(used)) {
         this.err(w, "usedIn should be " + (used.isEmpty() ? "nothing" : String.join(", ", used)));
      }

      if (range.size() != 2) {
         this.err(w, "levels must be [min, max]");
      }

      levelErrors.forEach(m -> this.err(w, m));
   }

   private void moveBase(String w, JsonObject m) {
      if (!MOVE_KINDS.contains(show(m, "kind"))) {
         this.err(w, "unknown kind " + show(m, "kind"));
      }

      if (!MOVE_STATUS.contains(show(m, "status"))) {
         this.err(w, "unknown status " + show(m, "status"));
      }

      if (str(m, "name") == null) {
         this.err(w, "needs a name");
      }

      if (str(m, "source") == null) {
         this.err(w, "needs a source");
      }

      if (has(m, "firstEpisode") && (!whole(m, "firstEpisode") || !(num(m, "firstEpisode") > 0.0))) {
         this.err(w, "firstEpisode must be an episode number or null");
      }

      for (String u : strings(m, "user")) {
         if (u.equals("player") ? str(m, "book") == null : !this.known("npcs", u) && !this.known("enemies", u)) {
            this.err(w, "unknown user " + u);
         }
      }
   }

   private void moves() {
      JsonObject rules = obj(this.d, "rules");
      if (!whole(rules, "canonMaxEpisode")) {
         this.err("rules", "canonMaxEpisode must be a whole number");
      }

      for (JsonObject m : list(this.d, "lockedMoves")) {
         String w = "locked move " + show(m, "id");
         this.moveBase(w, m);
         if (!"true".equals(show(m, "locked"))) {
            this.err(w, "needs locked: true");
         }

         if (str(m, "unlocks") == null) {
            this.err(w, "needs unlocks");
         }

         if (m.has("uses")) {
            this.err(w, "a locked move has no uses");
         }

         if (this.known("moves", str(m, "id"))) {
            this.err(w, "is also in moves");
         }
      }

      for (JsonObject m : list(this.d, "moves")) {
         String wx = "move " + show(m, "id");
         this.moveBase(wx, m);
         boolean locked = "true".equals(show(m, "locked"));
         boolean rolled = "true".equals(show(m, "rolledBook"));
         if (m.has("rolledBook") && (!rolled || !strings(m, "user").contains("player"))) {
            this.err(wx, "rolledBook must be true and the move a player page");
         }

         if (num(m, "firstEpisode") > num(rules, "canonMaxEpisode") && !locked && !rolled) {
            this.err(wx, "first seen in episode " + show(m, "firstEpisode") + ", after canon episode " + show(rules, "canonMaxEpisode"));
         }

         if (locked) {
            this.err(wx, "is locked: list it under lockedMoves, not in a step");
         }

         if (list(m, "uses").isEmpty()) {
            this.err(wx, "used nowhere");
         }

         for (JsonObject x : list(m, "uses")) {
            String at = show(x, "at");
            int cut = Math.max(0, at.lastIndexOf(47));
            JsonObject q = byId(list(this.d, "quests"), at.substring(0, cut));
            JsonObject st = q == null ? null : byId(list(q, "steps"), at.substring(cut + 1));
            if (st == null) {
               this.err(wx, "unknown step " + at);
            } else if (!strings(st, "moves").contains(show(m, "id"))) {
               this.err(wx, at + " does not list it");
            }

            if (str(x, "does") == null) {
               this.err(wx, at + ": needs does");
            }
         }
      }
   }

   private void rules() {
      JsonObject rules = obj(this.d, "rules");
      JsonObject time = obj(rules, "time");
      if (!(num(time, "dayMinutes") > 0.0) || !(num(time, "speedrunShare") > 0.0)) {
         this.err("rules", "time needs dayMinutes and speedrunShare");
      }

      if (!whole(rules, "monthMinDays") || num(rules, "monthMinDays") < 0.0) {
         this.err("rules", "monthMinDays must be a whole number 0 or more");
      }

      if (!whole(rules, "gateLevel") || num(rules, "gateLevel") <= 1.0) {
         this.err("rules", "gateLevel must be a whole number above 1");
      }

      for (String f : List.of("perDay", "paidPerDay")) {
         if (!whole(obj(rules, "errands"), f) || num(obj(rules, "errands"), f) <= 0.0) {
            this.err("rules", "errands." + f + " must be a whole number above 0");
         }
      }

      JsonObject events = obj(rules, "events");
      if (!(num(events, "chancePerDay") >= 0.0) || !(num(events, "chancePerDay") <= 1.0)) {
         this.err("rules", "events.chancePerDay must be 0-1");
      }

      if (!this.known("parts", str(events, "fromPart"))) {
         this.err("rules", "events.fromPart: unknown part " + show(events, "fromPart"));
      }

      if (!this.known("places", str(rules, "endPlace"))) {
         this.err("rules", "endPlace: unknown place " + show(rules, "endPlace"));
      }

      JsonObject sleep = obj(rules, "sleep");
      if (!this.known("places", str(sleep, "place"))) {
         this.err("rules", "bad sleep place");
      }

      if (!hour(sleep, "wakeHour")) {
         this.err("rules", "sleep.wakeHour must be an hour 0-23");
      }

      if (!this.known("periods", str(sleep, "from"))) {
         this.err("rules", "sleep.from must be a known period");
      }

      JsonObject lab = obj(this.d, "lab");
      if (!this.known("places", str(lab, "hub"))) {
         this.err("lab", "unknown hub " + show(lab, "hub"));
      }

      JsonObject grind = byId(list(this.d, "drills"), str(lab, "grindDrill"));
      if (grind == null || !"true".equals(show(grind, "daily"))) {
         this.err("lab", "grindDrill " + show(lab, "grindDrill") + " is not a daily drill");
      }

      if (!this.known("months", str(lab, "drillMonth"))) {
         this.err("lab", "unknown drillMonth " + show(lab, "drillMonth"));
      }
   }

   private void quest(JsonObject q) {
      String w = "quest " + show(q, "id");
      String kind = show(q, "kind");
      if (!KINDS.contains(kind)) {
         this.err(w, "unknown kind " + kind);
      }

      this.keyText(w, q, "title");
      this.keyText(w, q, "summary");
      if (q.has("hint")) {
         this.keyText(w, q, "hint");
      }

      if (kind.equals("main") && has(q, "giver") && !q.has("hint")) {
         this.err(w, "main quest with a giver needs a hint line");
      }

      if (kind.equals("event")) {
         if (strings(q, "months").isEmpty() || strings(q, "months").stream().anyMatch(m -> !this.known("months", m))) {
            this.err(w, "event needs known months");
         }

         if (has(q, "window") && !this.period(str(q, "window"))) {
            this.err(w, "unknown window " + show(q, "window"));
         }
      } else if (!this.known("months", str(q, "month"))) {
         this.err(w, "unknown month " + show(q, "month"));
      }

      if (has(q, "giver") && !this.known("npcs", str(q, "giver"))) {
         this.err(w, "unknown giver " + show(q, "giver"));
      }

      strings(q, "prereq").stream().filter(p -> !this.known("quests", p)).forEach(p -> this.err(w, "bad prerequisite " + p));
      if (q.has("beforeCompletion") && !this.known("quests", str(q, "beforeCompletion"))) {
         this.err(w, "unknown closing quest " + show(q, "beforeCompletion"));
      }

      JsonObject t = obj(q, "trigger");
      if (kind.equals("hidden")) {
         if (t.has("hint")) {
            this.keyText(w, t, "hint");
         }

         if ("reach".equals(str(t, "type"))) {
            if (t.has("anchor") && !stableId(t.get("anchor"))) {
               this.err(w, "invalid trigger anchor");
            }

            if (!this.known("places", str(t, "place"))) {
               this.err(w, "trigger: unknown place " + show(t, "place"));
            }

            if (has(t, "window") && !this.period(str(t, "window"))) {
               this.err(w, "trigger: unknown window " + show(t, "window"));
            }
         } else if ("dialogue".equals(str(t, "type"))) {
            JsonObject dl = obj(obj(this.d, "dialogues"), show(t, "dialogue"));
            if (dl.has("nodes") && this.known("npcs", str(t, "npc"))) {
               if (obj(dl, "nodes")
                  .asMap()
                  .values()
                  .stream()
                  .noneMatch(
                     n -> list(n.getAsJsonObject(), "replies")
                        .stream()
                        .anyMatch(rx -> list(rx, "do").stream().anyMatch(a -> "discover".equals(str(a, "type")) && show(q, "id").equals(str(a, "quest"))))
                  )) {
                  this.err(w, "trigger: dialogue " + show(t, "dialogue") + " never discovers it");
               }
            } else {
               this.err(w, "trigger: unknown npc or dialogue");
            }
         } else {
            this.err(w, "trigger: unknown type " + show(t, "type"));
         }
      } else if (has(q, "trigger")) {
         this.err(w, "only hidden quests have a trigger");
      }

      JsonObject r = obj(q, "reward");
      if (!(num(r, "enemies") >= 0.0)) {
         this.err(w, "reward.enemies missing");
      }

      strings(r, "items").stream().filter(i -> !this.known("items", i)).forEach(i -> this.err(w, "unknown reward item " + i));
      obj(r, "trust").keySet().stream().filter(n -> !this.known("npcs", n)).forEach(n -> this.err(w, "unknown trust npc " + n));
      if (r.has("gift") && !this.known("dishes", str(r, "gift"))) {
         this.err(w, "unknown gift " + show(r, "gift"));
      }

      List<JsonObject> steps = list(q, "steps");
      if (steps.isEmpty()) {
         this.err(w, "no steps");
      } else {
         if (kind.equals("errand")) {
            if (!has(q, "giver")
               || steps.size() < 2
               || List.of(steps.getFirst(), steps.getLast())
                  .stream()
                  .anyMatch(stx -> !"talk".equals(str(stx, "type")) || !show(q, "giver").equals(str(stx, "npc")))) {
               this.err(w, "an errand starts and ends with its giver");
            }

            if (!r.has("gift")) {
               this.err(w, "errand needs a gift");
            }

            if (q.has("minLevel") && !whole(q, "minLevel")) {
               this.err(w, "minLevel must be a whole number");
            }
         }

         Set<String> ids = new HashSet<>();

         for (JsonObject st : list(q, "steps")) {
            String sw = w + " step " + show(st, "id");
            if (!ids.add(show(st, "id"))) {
               this.err(sw, "duplicate step id");
            }

            this.step(q, st, sw);
         }
      }
   }

   private void step(JsonObject q, JsonObject st, String w) {
      List<String> need = STEP_TYPES.get(show(st, "type"));
      if (need == null) {
         this.err(w, "unknown step type " + show(st, "type"));
      } else {
         need.stream().filter(f -> !st.has(f)).forEach(f -> this.err(w, "needs " + f));
         if ("reach".equals(str(st, "type"))) {
            if (st.has("anchor") && !stableId(st.get("anchor"))) {
               this.err(w, "invalid reach anchor");
            }

            if (st.has("skipFlag") && str(st, "skipFlag") == null) {
               this.err(w, "skipFlag must be a string");
            }
         }

         if ("field_deed".equals(str(st, "type"))) {
            JsonElement id = st.get("deed");
            if (id != null && !stableId(id)) {
               this.err(w, "invalid field deed id");
            } else if (id != null && !this.fieldDeeds.add(id.getAsString())) {
               this.err(w, "duplicate field deed " + id.getAsString());
            }

            JsonElement bankable = st.get("bankable");
            if (bankable != null && (!bankable.isJsonPrimitive() || !bankable.getAsJsonPrimitive().isBoolean())) {
               this.err(w, "bankable must be a boolean");
            }

            if (st.has("creditAnchor") && !stableId(st.get("creditAnchor"))) {
               this.err(w, "invalid creditAnchor");
            }

            if (st.has("creditRadius")) {
               double radius = num(st, "creditRadius");
               if (!Double.isFinite(radius) || radius <= 0.0) {
                  this.err(w, "creditRadius must be a finite positive number");
               }
            }

            JsonElement landmarks = st.get("landmarks");
            if (landmarks != null && (!landmarks.isJsonArray() || !landmarks.getAsJsonArray().asList().stream().allMatch(QuestValidator::stableId))) {
               this.err(w, "landmarks must be an array of anchor ids");
            }
         }

         this.keyText(w, st, "text");
         this.alts(w, st);

         for (String[] ref : new String[][]{{"place", "places"}, {"npc", "npcs"}, {"dish", "dishes"}, {"enemy", "enemies"}}) {
            if (ref[0].equals("dish") && st.has("dialogue") && !obj(this.d, "dialogues").has(show(st, "dialogue"))) {
               this.err(w, "unknown dialogue " + show(st, "dialogue"));
            }

            if (st.has(ref[0]) && !this.known(ref[1], str(st, ref[0]))) {
               this.err(w, "unknown " + ref[0] + " " + show(st, ref[0]));
            }
         }

         if ("gather".equals(show(st, "type"))) {
            JsonObject c = byId(list(this.d, "crops"), str(st, "crop"));
            if (c == null) {
               this.err(w, "unknown crop " + show(st, "crop"));
            } else if (!show(c, "field").equals(show(st, "field")) || !show(obj(st, "waypoint"), "place").equals(show(st, "field"))) {
               this.err(w, "crop " + show(st, "crop") + " grows at " + show(c, "field"));
            }
         }

         for (String idx : strings(st, "moves")) {
            JsonObject m = byId(list(this.d, "moves"), idx);
            if (m == null) {
               this.err(w, (this.known("lockedMoves", idx) ? "locked move " : "unknown move ") + idx);
            } else if (list(m, "uses").stream().noneMatch(x -> (show(q, "id") + "/" + show(st, "id")).equals(str(x, "at")))) {
               this.err(w, "move " + idx + " has no use here");
            }
         }

         if (st.has("drill")) {
            JsonObject dr = byId(list(this.d, "drills"), str(st, "drill"));
            if (dr == null) {
               this.err(w, "unknown drill " + show(st, "drill"));
            } else if (!show(dr, "place").equals(show(st, "place"))) {
               this.err(w, "drill " + show(st, "drill") + " is done at " + show(dr, "place"));
            }
         }

         if (st.has("item") && !this.known("items", str(st, "item"))) {
            this.err(w, "unknown item " + show(st, "item"));
         }

         if (st.has("dropChance") && (!st.has("item") || !(num(st, "dropChance") > 0.0) || !(num(st, "dropChance") <= 1.0))) {
            this.err(w, "dropChance needs a trophy and must be in (0, 1]");
         }

         JsonObject gives = obj(st, "gives");
         gives.keySet()
            .stream()
            .filter(idxx -> !this.known("dishes", idxx) || !whole(gives, idxx) || num(gives, idxx) <= 0.0)
            .forEach(idxx -> this.err(w, "gives bad " + idxx));
         List<String> rewardItems = strings(obj(q, "reward"), "items");
         strings(st, "keepsakes")
            .stream()
            .filter(idxx -> !rewardItems.contains(idxx))
            .forEach(idxx -> this.err(w, "keepsake " + idxx + " is not a reward item"));
         JsonObject takes = obj(st, "takes");
         takes.keySet()
            .stream()
            .filter(idxx -> List.of("items", "crops", "dishes").stream().noneMatch(l -> this.known(l, idx)) || !whole(takes, idxx) || num(takes, idxx) <= 0.0)
            .forEach(idxx -> this.err(w, "takes bad " + idxx));

         for (String idxx : takes.keySet()) {
            double amount = num(takes, idxx);
            boolean sourced = list(q, "steps")
               .stream()
               .takeWhile(source -> source != st)
               .anyMatch(
                  source -> (id.equals(str(source, "crop")) || id.equals(str(source, "item"))) && num(source, "count") == amount
                     || id.equals(str(source, "dish")) && amount == 1.0
               );
            if (!sourced) {
               this.err(w, "no preceding source for the required " + show(takes, idxx) + " " + idxx);
            }
         }

         if (st.has("window") && !this.period(str(st, "window"))) {
            this.err(w, "unknown window " + show(st, "window"));
         }

         if (st.has("levels")
            && (
               !st.get("levels").isJsonArray() || strings(st, "levels").isEmpty() || strings(st, "levels").stream().anyMatch(l -> !l.matches("-?\\d+(\\.0+)?"))
            )) {
            this.err(w, "levels must be whole numbers");
         }

         if (st.has("count") && (!whole(st, "count") || !(num(st, "count") > 0.0))) {
            this.err(w, "count must be a whole number above 0");
         }

         if (st.has("level") && !whole(st, "level")) {
            this.err(w, "level must be a whole number");
         }

         if (!(num(st, "minutes") >= 0.0)) {
            this.err(w, "needs minutes (estimated play time)");
         }

         JsonObject wp = obj(st, "waypoint");
         if (wp.has("anchor") && !stableId(wp.get("anchor"))) {
            this.err(w, "invalid waypoint anchor");
         }

         if (!wp.has("place") && !wp.has("npc")) {
            this.err(w, "missing waypoint");
         } else if (wp.has("place") && !this.known("places", str(wp, "place"))) {
            this.err(w, "waypoint: unknown place " + show(wp, "place"));
         } else if (!wp.has("place") && !this.known("npcs", str(wp, "npc"))) {
            this.err(w, "waypoint: unknown npc " + show(wp, "npc"));
         }

         if (wp.has("hint")) {
            this.keyText(w, wp, "hint");
         }

         if (st.has("heldHint")) {
            this.keyText(w, st, "heldHint");
         }

         this.cutscene(w, st);
      }
   }

   private void cycle(JsonObject q) {
      Set<String> seen = new HashSet<>();
      Deque<String> stack = new ArrayDeque<>(strings(q, "prereq"));

      while (!stack.isEmpty()) {
         String p = stack.pollLast();
         if (p.equals(str(q, "id"))) {
            this.err("quest " + p, "prerequisite cycle");
            return;
         }

         JsonObject next = byId(list(this.d, "quests"), p);
         if (seen.add(p) && next != null) {
            stack.addAll(strings(next, "prereq"));
         }
      }
   }

   private void dialogue(String id, JsonObject dl) {
      String w = "dialogue " + id;
      JsonObject nodes = obj(dl, "nodes");
      if (!nodes.has(show(dl, "start"))) {
         this.err(w, "start node " + show(dl, "start") + " missing");
      } else {
         Set<String> reached = new HashSet<>();
         Deque<String> stack = new ArrayDeque<>(List.of(show(dl, "start")));

         while (!stack.isEmpty()) {
            String nid = stack.pollLast();
            if (reached.add(nid)) {
               if (!nodes.has(nid)) {
                  this.err(w, "dangling node " + nid);
               } else {
                  JsonObject n = obj(nodes, nid);
                  String nw = w + " " + nid;
                  if (!this.known("npcs", str(n, "speaker"))) {
                     this.err(nw, "unknown speaker " + show(n, "speaker"));
                  }

                  this.keyText(nw, n, "text");
                  this.alts(nw, n);
                  if (n.has("next")) {
                     stack.add(show(n, "next"));
                  }

                  for (JsonObject r : list(n, "replies")) {
                     this.keyText(nw, r, "text");
                     if (r.has("next")) {
                        stack.add(show(r, "next"));
                     }

                     this.conditions(nw, r, "if");

                     for (JsonObject a : list(r, "do")) {
                        String type = show(a, "type");
                        if (!ACTIONS.contains(type)) {
                           this.err(nw, "unknown action " + type);
                        }

                        JsonObject dq = byId(list(this.d, "quests"), str(a, "quest"));
                        if (type.equals("discover") && (dq == null || !"hidden".equals(str(dq, "kind")))) {
                           this.err(nw, "discover: " + show(a, "quest") + " is not a hidden quest");
                        }

                        if (type.equals("giveItem") && !this.known("items", str(a, "item"))) {
                           this.err(nw, "giveItem: unknown item " + show(a, "item"));
                        }

                        if (type.equals("trust") && !this.known("npcs", str(a, "npc"))) {
                           this.err(nw, "trust: unknown npc " + show(a, "npc"));
                        }
                     }
                  }
               }
            }
         }

         nodes.keySet().stream().filter(nx -> !reached.contains(nx)).forEach(nx -> this.err(w, "node " + nx + " is unreachable"));
      }
   }
}
