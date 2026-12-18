package com.blockclover.ceremony;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

public final class GrimoirePoolRules {
   public static final String PATH = "/blockclover/grimoire_pool.json";
   public static final List<String> RARITIES = List.of("common", "uncommon", "rare", "epic", "legendary", "mythical");
   private static final List<GrimoirePoolRules.Entry> POOL;
   private static final List<List<GrimoirePoolRules.Entry>> BY_TIER;
   private static final Set<String> EXCLUDED;
   private static final int[] DEFAULT_RARITIES = new int[RARITIES.size()];

   private GrimoirePoolRules() {
   }

   public static List<GrimoirePoolRules.Entry> pool() {
      return POOL;
   }

   public static Set<String> excluded() {
      return EXCLUDED;
   }

   @Nullable
   public static GrimoirePoolRules.Entry entry(String id) {
      for (GrimoirePoolRules.Entry e : POOL) {
         if (e.id().equals(id)) {
            return e;
         }
      }

      return null;
   }

   public static int[] defaultRarityWeights() {
      return (int[])DEFAULT_RARITIES.clone();
   }

   public static GrimoirePoolRules.Entry roll(IntUnaryOperator nextInt, int[] rarityWeights) {
      return new GrimoirePoolRules.Distribution(rarityWeights, BY_TIER).roll(nextInt);
   }

   public static GrimoirePoolRules.Entry rollLeaf(IntUnaryOperator nextInt, int leaf, int[] rarityWeights) {
      if (!CeremonyProgress.validLeaf(leaf)) {
         throw new IllegalArgumentException("Invalid grimoire leaf count");
      } else {
         List<List<GrimoirePoolRules.Entry>> eligible = BY_TIER.stream().map(t -> t.stream().filter(b -> b.leaf() == leaf).toList()).toList();
         return new GrimoirePoolRules.Distribution(rarityWeights, eligible).roll(nextInt);
      }
   }

   public static double tierChance(String rarity, int[] rarityWeights) {
      int tier = RARITIES.indexOf(rarity);
      return tier < 0 ? 0.0 : new GrimoirePoolRules.Distribution(rarityWeights, BY_TIER).chance(tier);
   }

   public static double tierChanceForBook(String bookId, int[] rarityWeights) {
      GrimoirePoolRules.Entry book = entry(bookId);
      return book == null ? 0.0 : tierChance(book.rarity(), rarityWeights);
   }

   static {
      JsonObject json;
      try (InputStreamReader in = new InputStreamReader(
            Objects.requireNonNull(GrimoirePoolRules.class.getResourceAsStream("/blockclover/grimoire_pool.json"), "/blockclover/grimoire_pool.json"),
            StandardCharsets.UTF_8
         )) {
         json = JsonParser.parseReader(in).getAsJsonObject();
      } catch (IOException var10) {
         throw new UncheckedIOException(var10);
      }

      JsonObject tiers = json.getAsJsonObject("rarityWeights");
      if (!tiers.keySet().equals(Set.copyOf(RARITIES))) {
         throw new IllegalStateException("Unknown or missing grimoire rarity");
      } else {
         for (int i = 0; i < RARITIES.size(); i++) {
            DEFAULT_RARITIES[i] = tiers.get(RARITIES.get(i)).getAsBigDecimal().intValueExact();
            if (DEFAULT_RARITIES[i] <= 0) {
               throw new IllegalStateException("Invalid rarity weight for " + RARITIES.get(i));
            }
         }

         ArrayList<GrimoirePoolRules.Entry> books = new ArrayList<>();
         HashSet<String> ids = new HashSet<>();

         for (JsonElement e : json.getAsJsonArray("books")) {
            JsonObject o = e.getAsJsonObject();
            GrimoirePoolRules.Entry entry = new GrimoirePoolRules.Entry(
               o.get("id").getAsString(), o.get("item").getAsString(), o.get("leaf").getAsInt(), o.get("rarity").getAsString()
            );
            if (!ids.add(entry.id()) || !CeremonyProgress.validLeaf(entry.leaf()) || entry.tier() < 0 || o.has("weight")) {
               throw new IllegalStateException("Invalid grimoire pool entry " + entry);
            }

            books.add(entry);
         }

         POOL = List.copyOf(books);
         BY_TIER = RARITIES.stream().map(tier -> POOL.stream().filter(b -> b.rarity().equals(tier)).toList()).toList();
         EXCLUDED = json.getAsJsonArray("excluded").asList().stream().map(e -> e.getAsString()).collect(Collectors.toUnmodifiableSet());

         for (GrimoirePoolRules.Entry entry : POOL) {
            if (EXCLUDED.contains(entry.id())) {
               throw new IllegalStateException("Excluded book in pool " + entry.id());
            }
         }
      }
   }

   private static final class Distribution {
      private final List<List<GrimoirePoolRules.Entry>> books;
      private final int[] shares = new int[GrimoirePoolRules.RARITIES.size()];
      private final int total;

      Distribution(int[] weights, List<List<GrimoirePoolRules.Entry>> books) {
         if (weights.length != GrimoirePoolRules.RARITIES.size()) {
            throw new IllegalArgumentException("Expected one weight per rarity");
         } else {
            this.books = books;
            int sum = this.assign(weights);
            this.total = sum > 0 ? sum : this.assign(GrimoirePoolRules.DEFAULT_RARITIES);
            if (this.total == 0) {
               throw new IllegalArgumentException("No eligible grimoire");
            }
         }
      }

      private int assign(int[] weights) {
         int sum = 0;

         for (int i = 0; i < this.shares.length; i++) {
            this.shares[i] = this.books.get(i).isEmpty() ? 0 : Math.max(0, weights[i]);
            sum += this.shares[i];
         }

         return sum;
      }

      GrimoirePoolRules.Entry roll(IntUnaryOperator nextInt) {
         int draw = nextInt.applyAsInt(this.total);

         for (int tier = 0; tier < this.shares.length; tier++) {
            if (draw < this.shares[tier]) {
               List<GrimoirePoolRules.Entry> choices = this.books.get(tier);
               return choices.get(nextInt.applyAsInt(choices.size()));
            }

            draw -= this.shares[tier];
         }

         throw new IllegalStateException("Rarity draw out of range");
      }

      double chance(int tier) {
         return (double)this.shares[tier] / this.total;
      }
   }

   public record Entry(String id, String item, int leaf, String rarity) {
      private int tier() {
         return GrimoirePoolRules.RARITIES.indexOf(this.rarity);
      }
   }
}
