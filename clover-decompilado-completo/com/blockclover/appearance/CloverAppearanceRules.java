package com.blockclover.appearance;

import com.blockclover.squad.PlayerSquad;
import com.blockclover.squad.SquadRobeRules;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

public final class CloverAppearanceRules {
   public static final int RECORD_VERSION = 1;
   public static final int MIN_TICKS_BETWEEN_REQUESTS = 10;
   public static final int MAX_CHOICES = 16;
   public static final long NEVER = Long.MIN_VALUE;
   public static final List<CloverAppearanceRules.Migration> MIGRATIONS = List.of();

   public static CloverAppearance worn(CloverAppearance record, String race, UUID player, PlayerSquad squad) {
      CloverAppearance base = record.equals(CloverAppearance.UNSET) ? defaults() : record;
      String mark = RaceLookRules.mark(RaceLookRules.get(), race, player, base.hatColor(), base.hornColor());
      CloverAppearance marked = effective(RaceLookRules.withMark(base, OutfitHeadwear.displayedMark(base, mark)));
      return effective(SquadRobeRules.withRobe(marked, SquadRobeRules.get(), squad.squad(), squad.showRobe()));
   }

   private CloverAppearanceRules() {
   }

   public static Map<String, String> defaults(List<AppearanceCatalog.Field> fields) {
      Map<String, String> record = new LinkedHashMap<>();

      for (AppearanceCatalog.Field f : fields) {
         if (!f.options().isEmpty()) {
            record.put(f.id(), f.options().get(0).id());
         }
      }

      return record;
   }

   public static Map<String, String> validate(@Nullable Map<String, ?> record, List<AppearanceCatalog.Field> fields) {
      Map<String, ?> input = record == null ? Map.of() : record;
      Map<String, String> out = new LinkedHashMap<>();

      for (AppearanceCatalog.Field f : fields) {
         if (!f.options().isEmpty()) {
            Object want = input.get(f.id());
            out.put(f.id(), want instanceof String s && f.hasOption(s) ? s : f.options().get(0).id());
         }
      }

      return out;
   }

   public static Map<String, String> withChoice(Map<String, String> record, List<AppearanceCatalog.Field> fields, String fieldId, String optionId) {
      Map<String, String> changed = new LinkedHashMap<>(record);
      changed.put(fieldId, optionId);
      return validate(changed, fields);
   }

   public static String encode(@Nullable Map<String, ?> record, List<AppearanceCatalog.Field> fields) {
      JsonObject json = new JsonObject();
      json.addProperty("v", 1);
      validate(record, fields).forEach(json::addProperty);
      return json.toString();
   }

   public static Map<String, String> decode(String text, List<AppearanceCatalog.Field> fields) {
      Map<String, Object> parsed = new LinkedHashMap<>();

      try {
         JsonElement json = JsonParser.parseString(text);
         if (json.isJsonObject()) {
            for (Entry<String, JsonElement> e : json.getAsJsonObject().entrySet()) {
               JsonElement value = e.getValue();
               parsed.put(e.getKey(), value instanceof JsonPrimitive p && p.isString() ? p.getAsString() : value);
            }
         }
      } catch (RuntimeException var8) {
         parsed.clear();
      }

      return validate(parsed, fields);
   }

   public static int hash32(int seed, int n) {
      int h = seed * -1640531535 + n * -2048144777;
      h ^= h >>> 16;
      h *= -2048144789;
      h ^= h >>> 13;
      h *= -1028477387;
      return h ^ h >>> 16;
   }

   public static Map<String, String> roll(List<AppearanceCatalog.Field> fields, int seed) {
      Map<String, String> out = new LinkedHashMap<>();

      for (int i = 0; i < fields.size(); i++) {
         AppearanceCatalog.Field f = fields.get(i);
         if (!f.options().isEmpty()) {
            out.put(f.id(), f.options().get(Integer.remainderUnsigned(hash32(seed, i), f.options().size())).id());
         }
      }

      return out;
   }

   private static List<AppearanceCatalog.Field> catalogFields() {
      return AppearanceCatalog.get().fields();
   }

   public static CloverAppearance defaults() {
      return AppearanceCatalog.get().defaultAppearance();
   }

   public static CloverAppearance effective(CloverAppearance stored) {
      return stored.equals(CloverAppearance.UNSET) ? defaults() : effective(stored, catalogFields());
   }

   public static CloverAppearance effective(CloverAppearance stored, List<AppearanceCatalog.Field> fields) {
      return CloverAppearance.of(1, validate(stored.choices(), fields));
   }

   public static CloverAppearance onLoad(CloverAppearance stored) {
      return migrate(stored, MIGRATIONS, 1);
   }

   public static CloverAppearance migrate(CloverAppearance stored, List<CloverAppearanceRules.Migration> steps, int target) {
      if (stored.v() >= target) {
         return stored;
      } else {
         CloverAppearance out = stored.v() < 1 ? stored.withVersion(1) : stored;

         for (CloverAppearanceRules.Migration migration : steps) {
            if (out.v() >= target) {
               break;
            }

            if (migration.from() == out.v()) {
               out = migration.step().apply(out).withVersion(migration.from() + 1);
            }
         }

         return out.v() < target ? out.withVersion(target) : out;
      }
   }

   public static CloverAppearanceRules.Result check(List<AppearanceCatalog.Field> fields, List<CloverAppearanceRules.Choice> choices) {
      if (choices.isEmpty()) {
         return CloverAppearanceRules.Result.EMPTY;
      } else if (choices.size() > 16) {
         return CloverAppearanceRules.Result.TOO_MANY;
      } else {
         Set<String> seen = new HashSet<>();

         for (CloverAppearanceRules.Choice choice : choices) {
            AppearanceCatalog.Field field = null;

            for (AppearanceCatalog.Field f : fields) {
               if (f.id().equals(choice.field())) {
                  field = f;
                  break;
               }
            }

            if (field == null) {
               return CloverAppearanceRules.Result.UNKNOWN_FIELD;
            }

            if (!field.hasOption(choice.option())) {
               return CloverAppearanceRules.Result.UNKNOWN_OPTION;
            }

            if (!seen.add(field.id())) {
               return CloverAppearanceRules.Result.DUPLICATE_FIELD;
            }
         }

         return CloverAppearanceRules.Result.OK;
      }
   }

   public static CloverAppearanceRules.Result check(List<CloverAppearanceRules.Choice> choices) {
      return check(catalogFields(), choices);
   }

   public static CloverAppearance apply(CloverAppearance current, List<CloverAppearanceRules.Choice> choices, List<AppearanceCatalog.Field> fields) {
      Map<String, String> record = validate(current.choices(), fields);

      for (CloverAppearanceRules.Choice choice : choices) {
         record = withChoice(record, fields, choice.field(), choice.option());
      }

      return CloverAppearance.of(1, record);
   }

   public static CloverAppearance apply(CloverAppearance current, List<CloverAppearanceRules.Choice> choices) {
      return apply(current, choices, catalogFields());
   }

   public static boolean rateLimited(long lastTick, long now) {
      return lastTick != Long.MIN_VALUE && now >= lastTick && now - lastTick < 10L;
   }

   public record Choice(String field, String option) {
      public Choice(String field, String option) {
         field = field == null ? "" : field;
         option = option == null ? "" : option;
         this.field = field;
         this.option = option;
      }
   }

   public record Migration(int from, UnaryOperator<CloverAppearance> step) {
   }

   public static enum Result {
      OK,
      EMPTY,
      TOO_MANY,
      UNKNOWN_FIELD,
      UNKNOWN_OPTION,
      DUPLICATE_FIELD;
   }
}
