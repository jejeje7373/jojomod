package com.blockclover.economy;

import com.blockclover.BlockClover;
import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearanceRules;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

public record OutfitShop(
   List<Map<String, Integer>> slotWeights, List<OutfitShop.Item> items, Map<String, String> retiredKinds, Set<String> capeless, Set<String> heldBack
) {
   public static final String RESOURCE = "/blockclover/outfit_shop.json";
   @Nullable
   private static OutfitShop loaded;

   public OutfitShop(List<Map<String, Integer>> slotWeights, List<OutfitShop.Item> items) {
      this(slotWeights, items, Map.of(), Set.of(), Set.of());
   }

   public OutfitShop(
      List<Map<String, Integer>> slotWeights, List<OutfitShop.Item> items, Map<String, String> retiredKinds, Set<String> capeless, Set<String> heldBack
   ) {
      slotWeights = slotWeights.stream().map(Map::copyOf).toList();

      for (Map<String, Integer> slot : slotWeights) {
         long total = slot.values().stream().mapToLong(Integer::longValue).sum();
         if (!RotationRules.TIERS.containsAll(slot.keySet()) || slot.values().stream().anyMatch(w -> w < 0) || total <= 0L || total > 2147483647L) {
            throw new IllegalArgumentException("Invalid outfit slot weights: " + slot);
         }
      }

      items = List.copyOf(items);
      retiredKinds = Map.copyOf(retiredKinds);
      capeless = Set.copyOf(capeless);
      heldBack = Set.copyOf(heldBack);
      this.slotWeights = slotWeights;
      this.items = items;
      this.retiredKinds = retiredKinds;
      this.capeless = capeless;
      this.heldBack = heldBack;
   }

   public int slots() {
      return this.slotWeights.size();
   }

   public static synchronized OutfitShop get() {
      if (loaded == null) {
         try (InputStream in = OutfitShop.class.getResourceAsStream("/blockclover/outfit_shop.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/outfit_shop.json");
            }

            loaded = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         } catch (IOException var5) {
            throw new IllegalStateException("Cannot read /blockclover/outfit_shop.json", var5);
         }
      }

      return loaded;
   }

   public static boolean capeOff(String id) {
      return get().capeless.contains(id);
   }

   static OutfitShop parse(JsonObject json) {
      JsonObject prices = json.getAsJsonObject("prices");
      List<OutfitShop.Item> items = new ArrayList<>();
      Set<String> capeless = new HashSet<>();
      Set<String> heldBack = new HashSet<>();
      boolean capesEnabled = json.has("capesEnabled") && json.get("capesEnabled").getAsBoolean();
      json.getAsJsonArray("items").forEach(e -> {
         try {
            JsonObject entry = e.getAsJsonObject();
            OutfitShop.Item item = item(entry, prices);
            if (entry.has("offered") && !entry.get("offered").getAsBoolean()) {
               heldBack.add(item.id());
            }

            if (!capesEnabled && item.kind().equals("outfit") && entry.has("hasCape") && entry.get("hasCape").getAsBoolean()) {
               capeless.add(item.id());
            }

            items.add(item);
         } catch (RuntimeException var8) {
            BlockClover.LOGGER.error("Outfit shop: left out {}: {}", e, var8.getMessage());
         }
      });
      Map<String, String> retired = new LinkedHashMap<>();
      if (json.has("retired") && json.get("retired").isJsonArray()) {
         json.getAsJsonArray("retired").forEach(e -> {
            try {
               JsonObject o = e.getAsJsonObject();
               retired.put(o.get("id").getAsString(), o.get("kind").getAsString());
            } catch (RuntimeException var3x) {
               BlockClover.LOGGER.error("Outfit shop: left out retired {}: {}", e, var3x.getMessage());
            }
         });
      }

      List<Map<String, Integer>> slots = new ArrayList<>();

      for (JsonElement row : json.getAsJsonArray("slotWeights")) {
         Map<String, Integer> weights = new LinkedHashMap<>();
         row.getAsJsonObject().entrySet().forEach(e -> weights.put((String)e.getKey(), ((JsonElement)e.getValue()).getAsBigDecimal().intValueExact()));
         slots.add(weights);
      }

      return new OutfitShop(slots, items, retired, capeless, heldBack);
   }

   private static OutfitShop.Item item(JsonObject o, JsonObject prices) {
      String rarity = o.get("rarity").getAsString();
      if (prices.has(rarity) && RotationRules.TIERS.contains(rarity)) {
         OutfitShop.Item item = new OutfitShop.Item(o.get("id").getAsString(), o.get("kind").getAsString(), rarity, prices.get(rarity).getAsInt());
         if (item.price() <= 0) {
            throw new IllegalArgumentException("price " + item.price());
         } else {
            AppearanceCatalog.Field field = AppearanceCatalog.get().field(item.kind());
            if (field != null && field.hasOption(item.id())) {
               return item;
            } else {
               throw new IllegalArgumentException("not in the appearance catalog");
            }
         }
      } else {
         throw new IllegalArgumentException("unknown rarity");
      }
   }

   public List<String> ids() {
      return this.items.stream().map(OutfitShop.Item::id).filter(id -> !this.heldBack.contains(id)).toList();
   }

   @Nullable
   public OutfitShop.Item item(String id) {
      return this.items.stream().filter(i -> i.id().equals(id)).findFirst().orElse(null);
   }

   public List<OutfitShop.Item> offers(List<String> shelf) {
      return shelf.stream().filter(id -> !this.heldBack.contains(id)).map(this::item).filter(Objects::nonNull).toList();
   }

   public List<CloverAppearanceRules.Choice> wearable(List<String> owned) {
      return owned.stream()
         .map(
            id -> {
               OutfitShop.Item item = this.item(id);
               if (item != null) {
                  return new CloverAppearanceRules.Choice(item.kind(), id);
               } else {
                  String retired = this.retiredKinds.get(id);
                  if (retired != null) {
                     return new CloverAppearanceRules.Choice(retired, id);
                  } else {
                     int sep = id.indexOf(58);
                     return sep > 0 && sep + 1 < id.length()
                        ? new CloverAppearanceRules.Choice(id.substring(0, sep), id.substring(sep + 1))
                        : new CloverAppearanceRules.Choice("outfit", id);
                  }
               }
            }
         )
         .toList();
   }

   public OutfitShop.Result check(WalletState wallet, List<String> shelf, String id, int seenPrice) {
      OutfitShop.Item item = this.item(id);
      if (item == null) {
         return OutfitShop.Result.UNKNOWN;
      } else if (wallet.owns(id)) {
         return OutfitShop.Result.OWNED;
      } else if (!this.heldBack.contains(id) && shelf.contains(id)) {
         if (item.price() != seenPrice) {
            return OutfitShop.Result.PRICE_CHANGED;
         } else {
            return wallet.premium() < item.price() ? OutfitShop.Result.POOR : OutfitShop.Result.OK;
         }
      } else {
         return OutfitShop.Result.OFF_SHELF;
      }
   }

   public record Item(String id, String kind, String rarity, int price) {
      public static final StreamCodec<ByteBuf, OutfitShop.Item> STREAM_CODEC = StreamCodec.composite(
         ByteBufCodecs.stringUtf8(64),
         OutfitShop.Item::id,
         ByteBufCodecs.stringUtf8(32),
         OutfitShop.Item::kind,
         ByteBufCodecs.stringUtf8(16),
         OutfitShop.Item::rarity,
         ByteBufCodecs.VAR_INT,
         OutfitShop.Item::price,
         OutfitShop.Item::new
      );
   }

   public static enum Result {
      OK,
      BUSY,
      DEAD,
      UNKNOWN,
      OWNED,
      OFF_SHELF,
      PRICE_CHANGED,
      POOR;
   }
}
