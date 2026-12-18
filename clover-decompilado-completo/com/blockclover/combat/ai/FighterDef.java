package com.blockclover.combat.ai;

import com.blockclover.combat.TellShape;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.Map.Entry;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record FighterDef(
   String id,
   @Nullable String clips,
   double scale,
   String mode,
   FighterDef.Senses senses,
   FighterDef.Home home,
   FighterDef.Group group,
   Map<String, Double> speeds,
   FighterDef.Patience patience,
   String breakout,
   List<FighterDef.Band> bands,
   List<FighterDef.Option> options,
   List<FighterDef.Answer> answers,
   List<FighterDef.Phase> phases,
   Map<String, FighterDef.Role> roles,
   FighterDef.Focus focus
) {
   public FighterDef(
      String id,
      @Nullable String clips,
      double scale,
      String mode,
      FighterDef.Senses senses,
      FighterDef.Home home,
      FighterDef.Group group,
      Map<String, Double> speeds,
      FighterDef.Patience patience,
      String breakout,
      List<FighterDef.Band> bands,
      List<FighterDef.Option> options,
      List<FighterDef.Answer> answers,
      List<FighterDef.Phase> phases
   ) {
      this(id, clips, scale, mode, senses, home, group, speeds, patience, breakout, bands, options, answers, phases, Map.of(), FighterDef.Focus.NONE);
   }

   @Nullable
   public FighterDef.Role role(String name) {
      return this.roles.get(name);
   }

   public FighterDef withOptions(List<FighterDef.Option> next) {
      return new FighterDef(
         this.id,
         this.clips,
         this.scale,
         this.mode,
         this.senses,
         this.home,
         this.group,
         this.speeds,
         this.patience,
         this.breakout,
         this.bands,
         List.copyOf(next),
         this.answers,
         this.phases,
         this.roles,
         this.focus
      );
   }

   @Nullable
   public FighterDef.Option option(String option) {
      for (FighterDef.Option o : this.options) {
         if (o.id.equals(option)) {
            return o;
         }
      }

      return null;
   }

   public double speed(String gait, double fallback) {
      return this.speeds.getOrDefault(gait, fallback);
   }

   static FighterDef parse(String id, JsonObject j, List<String> errors) {
      JsonObject s = object(j, "senses");
      JsonObject h = object(j, "home");
      JsonObject g = object(j, "group");
      JsonObject p = object(j, "patience");
      List<FighterDef.Band> bands = bands(j, errors, id);
      List<FighterDef.Option> options = new ArrayList<>();

      for (JsonObject o : objects(j, "options")) {
         options.add(option(o, errors, id + "." + text(o, "id", "?")));
      }

      List<FighterDef.Answer> answers = new ArrayList<>();

      for (JsonObject o : objects(j, "answers")) {
         answers.add(
            new FighterDef.Answer(
               pick(PlayerHabits.Habit.class, text(o, "habit", ""), errors, id + " answer"),
               Math.max(0.1, num(o, "learn", 4.0)),
               Math.max(0.1, num(o, "forget", 10.0)),
               Math.max(1.0, num(o, "cap", 2.0)),
               numbers(o, "times")
            )
         );
      }

      List<FighterDef.Phase> phases = new ArrayList<>();

      for (JsonObject o : objects(j, "phases")) {
         List<Condition> when = new ArrayList<>();

         for (JsonObject c : objects(o, "when")) {
            when.add(Condition.parse(c, errors, id + " phase " + text(o, "name", "?")));
         }

         phases.add(
            new FighterDef.Phase(
               text(o, "name", "?"),
               num(o, "below", when.isEmpty() ? 0.5 : 1.01),
               texts(o, "enable"),
               texts(o, "disable"),
               numbers(o, "weights"),
               numbers(o, "minRange"),
               num(o, "speed", 1.0),
               num(o, "windup", 1.0),
               text(o, "intro", ""),
               text(o, "afterQuiet", ""),
               num(o, "poise", 0.0),
               num(o, "damage", 1.0),
               List.copyOf(when),
               (int)num(o, "quiet", 0.0),
               range(o, "gap", 0),
               range(o, "gap", 1),
               text(o, "stance", ""),
               text(o, "mode", ""),
               o.has("arena") ? arena(o.getAsJsonObject("arena")) : null
            )
         );
      }

      Map<String, FighterDef.Role> roles = new LinkedHashMap<>();
      object(j, "roles")
         .entrySet()
         .forEach(
            e -> {
               JsonObject r = ((JsonElement)e.getValue()).getAsJsonObject();
               roles.put(
                  (String)e.getKey(),
                  new FighterDef.Role(
                     (String)e.getKey(),
                     bands(r, errors, id + " role " + (String)e.getKey()),
                     numbers(r, "weights"),
                     r.has("focus") ? focus(r.getAsJsonObject("focus")) : null
                  )
               );
            }
         );
      return new FighterDef(
         id,
         j.has("clips") ? text(j, "clips", "") : null,
         num(j, "scale", 1.0),
         text(j, "mode", ""),
         new FighterDef.Senses(
            num(s, "notice", 18.0),
            num(s, "cone", 100.0),
            num(s, "hearing", 7.0),
            (int)num(s, "lose", 140.0),
            byLevel(s, "reaction"),
            num(s, "ownerPriority", 12.0)
         ),
         new FighterDef.Home(
            num(h, "leash", 32.0),
            num(h, "heal", 0.05),
            num(h, "stroll", 5.0),
            num(h, "follow", 0.0),
            num(h, "contestRadius", 0.0),
            num(h, "contestReach", 0.0),
            byLevel(h, "footworkRadius")
         ),
         new FighterDef.Group(
            (int)num(g, "attackers", 1.0),
            (int)num(g, "tells", 1.0),
            (int)num(g, "beat", 10.0),
            num(g, "call", 14.0),
            (int)num(g, "wardAttackers", 1.0),
            flag(g, "waitOnBind", false)
         ),
         numbers(j, "speeds"),
         new FighterDef.Patience(num(p, "threshold", 0.0), (int)num(p, "relax", 100.0), (int)num(p, "feintGap", 0.0), range(p, "gap", 0), range(p, "gap", 1)),
         text(j, "breakout", ""),
         bands,
         List.copyOf(options),
         List.copyOf(answers),
         List.copyOf(phases),
         Map.copyOf(roles),
         j.has("focus") ? focus(j.getAsJsonObject("focus")) : FighterDef.Focus.NONE
      );
   }

   private static List<FighterDef.Band> bands(JsonObject j, List<String> errors, String where) {
      List<FighterDef.Band> bands = new ArrayList<>();

      for (JsonObject o : objects(j, "bands")) {
         double min = num(o, "min", 0.0);
         double max = num(o, "max", 999.0);
         bands.add(
            new FighterDef.Band(
               text(o, "name", "?"),
               min,
               max,
               pick(FighterDef.Stance.class, text(o, "stance", "hold"), errors, where + " band"),
               num(o, "speed", 3.0),
               num(o, "radius", (min + Math.min(max, min + 6.0)) / 2.0),
               flag(o, "strafe", false),
               num(o, "angle", 150.0)
            )
         );
      }

      return List.copyOf(bands);
   }

   private static FighterDef.Arena arena(JsonObject o) {
      return new FighterDef.Arena(
         (int)num(o, "swords", 12.0), num(o, "radius", 18.0), text(o, "sword", "knight_awakening"), num(o, "dim", 0.4), (int)num(o, "delay", 70.0)
      );
   }

   private static FighterDef.Focus focus(JsonObject o) {
      return new FighterDef.Focus(text(o, "on", "nearest"), num(o, "share", 1.0), num(o, "exposed", 0.0));
   }

   static FighterDef.Option option(JsonObject o, List<String> errors, String where) {
      List<Condition> when = new ArrayList<>();

      for (JsonObject c : objects(o, "when")) {
         when.add(Condition.parse(c, errors, where));
      }

      List<FighterDef.Boost> boosts = new ArrayList<>();

      for (JsonObject b : objects(o, "boosts")) {
         boosts.add(new FighterDef.Boost(Condition.parse(b, errors, where), num(b, "times", 1.0)));
      }

      FighterDef.Shape shape = null;
      if (o.has("shape")) {
         JsonObject t = o.getAsJsonObject("shape");
         shape = new FighterDef.Shape(
            pick(TellShape.Kind.class, text(t, "kind", "circle"), errors, where),
            num(t, "length", 0.0),
            num(t, "radius", 0.0),
            num(t, "angle", 45.0),
            flag(t, "show", false)
         );
      }

      List<Integer> beats = new ArrayList<>();
      if (o.has("beats")) {
         o.getAsJsonArray("beats").forEach(e -> beats.add(e.getAsInt()));
      }

      FighterDef.PlantedOpening opening = null;
      if (o.has("plantedOpening")) {
         JsonObject window = o.getAsJsonObject("plantedOpening");
         opening = new FighterDef.PlantedOpening(
            window.get("fromLevel").getAsInt(), window.get("plantTicks").getAsInt(), window.get("recoveryTicks").getAsInt()
         );
      }

      return new FighterDef.Option(
         text(o, "id", "?"),
         text(o, "kind", ""),
         pick(FighterDef.Use.class, text(o, "use", "attack"), errors, where),
         text(o, "clip", ""),
         (int)num(o, "clipAt", 0.0),
         flag(o, "root", false),
         text(o, "combo", ""),
         text(o, "move", ""),
         num(o, "min", 0.0),
         num(o, "max", 999.0),
         num(o, "facing", 180.0),
         num(o, "weight", 1.0),
         (int)num(o, "cooldown", 0.0),
         flag(o, "enabled", true),
         (int)num(o, "prep", 0.0),
         (int)num(o, "windup", 0.0),
         (int)num(o, "active", 0.0),
         (int)num(o, "recovery", 0.0),
         List.copyOf(beats),
         shape,
         num(o, "turn", 12.0),
         byLevel(o, "lead"),
         byLevel(o, "error"),
         pick(FighterDef.Token.class, text(o, "token", "none"), errors, where),
         pick(FighterDef.Armour.class, text(o, "armour", "none"), errors, where),
         num(o, "damage", 1.0),
         (int)num(o, "stun", 0.0),
         num(o, "knockback", 0.3),
         num(o, "lift", 0.0),
         List.copyOf(when),
         List.copyOf(boosts),
         chains(o, "onHit"),
         chains(o, "onMiss"),
         chains(o, "then"),
         opening,
         o
      );
   }

   private static List<FighterDef.Chain> chains(JsonObject o, String key) {
      List<FighterDef.Chain> out = new ArrayList<>();
      if (o.has(key)) {
         for (JsonElement e : o.getAsJsonArray(key)) {
            out.add(
               e.isJsonObject()
                  ? new FighterDef.Chain(
                     text(e.getAsJsonObject(), "option", "?"), (int)num(e.getAsJsonObject(), "delay", 0.0), num(e.getAsJsonObject(), "chance", 1.0)
                  )
                  : new FighterDef.Chain(e.getAsString(), 0)
            );
         }
      }

      return List.copyOf(out);
   }

   private static <E extends Enum<E>> E pick(Class<E> type, String word, List<String> errors, String where) {
      for (E e : (Enum[])type.getEnumConstants()) {
         if (e.name().equals(word.toUpperCase(Locale.ROOT))) {
            return e;
         }
      }

      errors.add(where + ": unknown " + type.getSimpleName().toLowerCase(Locale.ROOT) + " '" + word + "'");
      return type.getEnumConstants()[0];
   }

   private static FighterDef.ByLevel byLevel(JsonObject o, String key) {
      TreeMap<Integer, Double> rows = new TreeMap<>();
      if (o.has(key)) {
         if (o.get(key).isJsonObject()) {
            o.getAsJsonObject(key).entrySet().forEach(e -> rows.put(Integer.valueOf((String)e.getKey()), ((JsonElement)e.getValue()).getAsDouble()));
         } else {
            rows.put(0, o.get(key).getAsDouble());
         }
      }

      return new FighterDef.ByLevel(rows);
   }

   private static JsonObject object(JsonObject o, String key) {
      return o.has(key) ? o.getAsJsonObject(key) : new JsonObject();
   }

   private static List<JsonObject> objects(JsonObject o, String key) {
      List<JsonObject> out = new ArrayList<>();
      (o.has(key) ? o.getAsJsonArray(key) : new JsonArray()).forEach(e -> out.add(e.getAsJsonObject()));
      return out;
   }

   private static List<String> texts(JsonObject o, String key) {
      List<String> out = new ArrayList<>();
      (o.has(key) ? o.getAsJsonArray(key) : new JsonArray()).forEach(e -> out.add(e.getAsString()));
      return List.copyOf(out);
   }

   private static Map<String, Double> numbers(JsonObject o, String key) {
      Map<String, Double> out = new LinkedHashMap<>();
      object(o, key).entrySet().forEach(e -> out.put((String)e.getKey(), ((JsonElement)e.getValue()).getAsDouble()));
      return out;
   }

   private static int range(JsonObject o, String key, int i) {
      if (!o.has(key)) {
         return 0;
      } else {
         JsonElement e = o.get(key);
         return e.isJsonArray() ? e.getAsJsonArray().get(Math.min(i, e.getAsJsonArray().size() - 1)).getAsInt() : e.getAsInt();
      }
   }

   private static double num(JsonObject o, String key, double fallback) {
      return o.has(key) ? o.get(key).getAsDouble() : fallback;
   }

   private static String text(JsonObject o, String key, String fallback) {
      return o.has(key) ? o.get(key).getAsString() : fallback;
   }

   private static boolean flag(JsonObject o, String key, boolean fallback) {
      return o.has(key) ? o.get(key).getAsBoolean() : fallback;
   }

   public record Answer(PlayerHabits.Habit habit, double learn, double forget, double cap, Map<String, Double> times) {
   }

   public record Arena(int swords, double radius, String sword, double dim, int delay) {
   }

   public static enum Armour {
      NONE,
      WINDUP,
      ACTIVE,
      LOCKED,
      ALL;
   }

   public record Band(String name, double min, double max, FighterDef.Stance stance, double speed, double radius, boolean strafe, double angle) {
      public Band(String name, double min, double max, FighterDef.Stance stance, double speed, double radius, boolean strafe) {
         this(name, min, max, stance, speed, radius, strafe, 150.0);
      }
   }

   public record Boost(Condition when, double times) {
   }

   public record ByLevel(TreeMap<Integer, Double> rows) {
      public double at(int level, double fallback) {
         Entry<Integer, Double> e = this.rows.floorEntry(level);
         return e != null ? e.getValue() : (this.rows.isEmpty() ? fallback : this.rows.firstEntry().getValue());
      }
   }

   public record Chain(String option, int delay, double chance) {
      public Chain(String option, int delay) {
         this(option, delay, 1.0);
      }
   }

   public record Focus(String on, double share, double exposed) {
      public static final FighterDef.Focus NONE = new FighterDef.Focus("nearest", 1.0, 0.0);

      public boolean any() {
         return !this.on.equals("nearest");
      }
   }

   public record Group(int attackers, int tells, int beat, double call, int wardAttackers, boolean waitOnBind) {
      public Group(int attackers, int tells, int beat, double call) {
         this(attackers, tells, beat, call, 1, false);
      }
   }

   public record Home(double leash, double heal, double stroll, double follow, double contestRadius, double contestReach, FighterDef.ByLevel footworkRadius) {
   }

   public record Option(
      String id,
      String kind,
      FighterDef.Use use,
      String clip,
      int clipAt,
      boolean root,
      String combo,
      String move,
      double min,
      double max,
      double facing,
      double weight,
      int cooldown,
      boolean enabled,
      int prep,
      int windup,
      int active,
      int recovery,
      List<Integer> beats,
      @Nullable FighterDef.Shape shape,
      double turn,
      FighterDef.ByLevel lead,
      FighterDef.ByLevel error,
      FighterDef.Token token,
      FighterDef.Armour armour,
      double damage,
      int stun,
      double knockback,
      double lift,
      List<Condition> when,
      List<FighterDef.Boost> boosts,
      List<FighterDef.Chain> onHit,
      List<FighterDef.Chain> onMiss,
      List<FighterDef.Chain> then,
      @Nullable FighterDef.PlantedOpening plantedOpening,
      JsonObject json
   ) {
      public double num(String key, double fallback) {
         return this.json.has(key) ? this.json.get(key).getAsDouble() : fallback;
      }

      public String text(String key, String fallback) {
         return this.json.has(key) ? this.json.get(key).getAsString() : fallback;
      }

      public boolean flag(String key) {
         return this.json.has(key) && this.json.get(key).getAsBoolean();
      }

      public List<Integer> windups() {
         List<Integer> out = new ArrayList<>();
         if (this.json.has("windups")) {
            this.json.getAsJsonArray("windups").forEach(e -> out.add(e.getAsInt()));
         }

         return out;
      }

      public boolean held() {
         return this.kind.equals("guard") && this.flag("hold");
      }
   }

   public record Patience(double threshold, int relax, int feintGap, int gapMin, int gapMax) {
      public Patience(double threshold, int relax) {
         this(threshold, relax, 0, 0, 0);
      }
   }

   public record Phase(
      String name,
      double below,
      List<String> enable,
      List<String> disable,
      Map<String, Double> weights,
      Map<String, Double> minRange,
      double speed,
      double windup,
      String intro,
      String afterQuiet,
      double poise,
      double outgoingDamage,
      List<Condition> when,
      int quiet,
      int gapMin,
      int gapMax,
      String stance,
      String mode,
      @Nullable FighterDef.Arena arena
   ) {
   }

   public record PlantedOpening(int fromLevel, int plantTicks, int recoveryTicks) {
      public PlantedOpening(int fromLevel, int plantTicks, int recoveryTicks) {
         if (fromLevel >= 0 && plantTicks > 0 && recoveryTicks >= plantTicks) {
            this.fromLevel = fromLevel;
            this.plantTicks = plantTicks;
            this.recoveryTicks = recoveryTicks;
         } else {
            throw new IllegalArgumentException("plantedOpening needs a nonnegative level and 0 < plantTicks <= recoveryTicks");
         }
      }
   }

   public record Role(String name, List<FighterDef.Band> bands, Map<String, Double> weights, @Nullable FighterDef.Focus focus) {
   }

   public record Senses(double notice, double cone, double hearing, int lose, FighterDef.ByLevel reaction, double ownerPriority) {
   }

   public record Shape(TellShape.Kind kind, double length, double radius, double angle, boolean show) {
      TellShape at(Vec3 pos, float yaw) {
         return switch (this.kind) {
            case CIRCLE -> TellShape.circle(pos, this.radius);
            case LINE -> TellShape.line(pos, yaw, this.length, this.radius);
            case CONE -> TellShape.cone(pos, yaw, this.length, this.angle);
         };
      }

      double reach() {
         return this.length + this.radius;
      }
   }

   public static enum Stance {
      APPROACH,
      HOLD,
      CIRCLE,
      KEEP_AWAY,
      FLANK,
      PINCER,
      COVER;
   }

   public static enum Token {
      NONE,
      ATTACK,
      TELL;
   }

   public static enum Use {
      ATTACK,
      OPENER,
      FOLLOW_UP,
      COUNTER,
      ESCAPE,
      PUNISH,
      SUPPORT;
   }
}
