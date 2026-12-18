package com.blockclover.combat.magic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public record BanditMagicData(
   Map<String, BanditMagicData.Element> elements,
   Map<String, Map<String, List<Set<String>>>> kits,
   Map<String, BanditMagicData.Tuning> tuning,
   List<String> covers
) {
   public static final String RESOURCE = "/blockclover/bandit_magic.json";

   public static BanditMagicData get() {
      return BanditMagicData.Holder.ALL;
   }

   @Nullable
   public BanditMagicData.Spell spell(String id) {
      for (BanditMagicData.Element e : this.elements.values()) {
         for (BanditMagicData.Spell s : e.spells()) {
            if (s.id().equals(id)) {
               return s;
            }
         }
      }

      return null;
   }

   public BanditMagicData only(Predicate<String> has) {
      Map<String, BanditMagicData.Element> left = new LinkedHashMap<>();
      this.elements.forEach((id, e) -> {
         List<BanditMagicData.Spell> spells = e.spells().stream().filter(s -> has.test(s.id())).toList();
         if (spells.stream().anyMatch(s -> s.job().equals("shot"))) {
            left.put(id, new BanditMagicData.Element(id, e.weight(), spells));
         }
      });
      return new BanditMagicData(Collections.unmodifiableMap(left), this.kits, this.tuning, this.covers);
   }

   public List<BanditMagicData.Spell> spells() {
      List<BanditMagicData.Spell> out = new ArrayList<>();
      this.elements.values().forEach(e -> out.addAll(e.spells()));
      return out;
   }

   public List<Set<String>> slots(String kit, String role) {
      Map<String, List<Set<String>>> byRole = this.kits.get(kit);
      if (byRole == null) {
         return List.of();
      } else {
         List<Set<String>> own = byRole.get(role == null ? "" : role);
         return own != null ? own : byRole.getOrDefault("default", List.of());
      }
   }

   public double damageScale(String kit, String move) {
      BanditMagicData.Tuning value = this.tuning.get(kit);
      if (value == null) {
         return 1.0;
      } else {
         BanditMagicData.Spell spell = this.spell(move);
         return spell == null ? 1.0 : value.elementDamageScale().getOrDefault(spell.element(), value.damageScale());
      }
   }

   private static BanditMagicData load() {
      try {
         BanditMagicData var1;
         try (InputStream in = BanditMagicData.class.getResourceAsStream("/blockclover/bandit_magic.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/bandit_magic.json");
            }

            var1 = parse(JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject());
         }

         return var1;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   public static BanditMagicData parse(JsonObject j) {
      Map<String, BanditMagicData.Element> elements = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : j.getAsJsonObject("elements").entrySet()) {
         JsonObject el = e.getValue().getAsJsonObject();
         List<BanditMagicData.Spell> spells = new ArrayList<>();

         for (Entry<String, JsonElement> s : el.getAsJsonObject("spells").entrySet()) {
            JsonObject spell = s.getValue().getAsJsonObject();
            spells.add(new BanditMagicData.Spell(s.getKey(), e.getKey(), spell.get("job").getAsString(), spell.getAsJsonObject("option").deepCopy()));
         }

         elements.put(e.getKey(), new BanditMagicData.Element(e.getKey(), el.has("weight") ? el.get("weight").getAsDouble() : 1.0, List.copyOf(spells)));
      }

      Map<String, Map<String, List<Set<String>>>> kits = new LinkedHashMap<>();

      for (Entry<String, JsonElement> k : j.getAsJsonObject("kits").entrySet()) {
         Map<String, List<Set<String>>> byRole = new LinkedHashMap<>();

         for (Entry<String, JsonElement> r : k.getValue().getAsJsonObject().entrySet()) {
            List<Set<String>> slots = new ArrayList<>();
            r.getValue()
               .getAsJsonArray()
               .forEach(slot -> slots.add(Set.copyOf(slot.getAsJsonArray().asList().stream().map(JsonElement::getAsString).toList())));
            byRole.put(r.getKey(), List.copyOf(slots));
         }

         kits.put(k.getKey(), Map.copyOf(byRole));
      }

      Map<String, BanditMagicData.Tuning> tuning = new LinkedHashMap<>();
      if (j.has("tuning")) {
         j.getAsJsonObject("tuning")
            .entrySet()
            .forEach(
               e -> {
                  JsonObject row = ((JsonElement)e.getValue()).getAsJsonObject();
                  Map<String, Double> byElement = new LinkedHashMap<>();
                  if (row.has("elementDamageScale")) {
                     row.getAsJsonObject("elementDamageScale").asMap().forEach((id, scale) -> {
                        if (!elements.containsKey(id)) {
                           throw new IllegalArgumentException("Unknown bandit element " + id);
                        } else {
                           byElement.put(id, scale.getAsDouble());
                        }
                     });
                  }

                  tuning.put(
                     (String)e.getKey(),
                     new BanditMagicData.Tuning(
                        row.has("damageScale") ? row.get("damageScale").getAsDouble() : 1.0,
                        row.has("interruptibleShots") && row.get("interruptibleShots").getAsBoolean(),
                        Map.copyOf(byElement)
                     )
                  );
               }
            );
      }

      List<String> covers = j.getAsJsonArray("covers").asList().stream().<String>map(JsonElement::getAsString).toList();
      return new BanditMagicData(Collections.unmodifiableMap(elements), Map.copyOf(kits), Map.copyOf(tuning), covers);
   }

   public record Element(String id, double weight, List<BanditMagicData.Spell> spells) {
      public List<BanditMagicData.Spell> withJob(Set<String> jobs) {
         return this.spells.stream().filter(s -> jobs.contains(s.job())).toList();
      }
   }

   private static final class Holder {
      static final BanditMagicData ALL = BanditMagicData.load();
   }

   public record Spell(String id, String element, String job, JsonObject option) {
   }

   public record Tuning(double damageScale, boolean interruptibleShots, Map<String, Double> elementDamageScale) {
      public static final BanditMagicData.Tuning DEFAULT = new BanditMagicData.Tuning(1.0, false, Map.of());
   }
}
