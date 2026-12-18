package com.blockclover.economy;

import com.blockclover.rerolls.RerollState;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import org.jspecify.annotations.Nullable;

record StoreOrder(String id, UUID player, long placed, String pack, StoreGrant contents, int replacement, long revoked) {
   static final Codec<StoreOrder> CODEC = RecordCodecBuilder.create(
      b -> b.group(
            Codec.STRING.fieldOf("id").forGetter(StoreOrder::id),
            UUIDUtil.CODEC.fieldOf("player").forGetter(StoreOrder::player),
            Codec.LONG.fieldOf("placed").forGetter(StoreOrder::placed),
            Codec.STRING.fieldOf("pack").forGetter(StoreOrder::pack),
            StoreGrant.CODEC.fieldOf("contents").forGetter(StoreOrder::contents),
            Codec.INT.fieldOf("replacement").forGetter(StoreOrder::replacement),
            Codec.LONG.optionalFieldOf("revoked", 0L).forGetter(StoreOrder::revoked)
         )
         .apply(b, StoreOrder::new)
   );
   private static final String RESOURCE = "/blockclover/store_packs.json";
   private static final Map<String, StoreGrant> PACKS = load();

   static Set<String> packIds() {
      return PACKS.keySet();
   }

   private static Map<String, StoreGrant> load() {
      try {
         Map var3;
         try (InputStream stream = StoreOrder.class.getResourceAsStream("/blockclover/store_packs.json")) {
            if (stream == null) {
               throw new IllegalStateException("Missing /blockclover/store_packs.json");
            }

            JsonElement json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            Map<String, StoreGrant> packs = (Map<String, StoreGrant>)Codec.unboundedMap(Codec.STRING, StoreGrant.CODEC)
               .parse(JsonOps.INSTANCE, json)
               .getOrThrow();
            if (!packs.keySet().equals(Set.of("mage", "royal_knight", "devil", "wizard_king"))
               || packs.values().stream().anyMatch(p -> p.essence() != 0L || p.equals(StoreGrant.EMPTY))) {
               throw new IllegalStateException("Invalid pack list in /blockclover/store_packs.json");
            }

            var3 = Map.copyOf(packs);
         }

         return var3;
      } catch (IOException var6) {
         throw new IllegalStateException("Cannot load /blockclover/store_packs.json", var6);
      }
   }

   @Nullable
   static StoreOrder quote(String id, UUID player, long time, String pack, long amount) {
      if (pack.isEmpty()) {
         return amount > 0L && amount <= 1000000000L ? new StoreOrder(id, player, time, "", StoreGrant.essence(amount), 0, 0L) : null;
      } else {
         StoreGrant grant = PACKS.get(pack);
         if (grant == null) {
            return null;
         } else {
            int replacement = 0;
            if (!grant.outfit().isEmpty()) {
               OutfitShop.Item item = OutfitShop.get().item(grant.outfit());
               if (item == null || !item.kind().equals("outfit") || item.price() <= 0) {
                  return null;
               }

               replacement = item.price();
            }

            return new StoreOrder(id, player, time, pack, grant, replacement, 0L);
         }
      }
   }

   StoreOrder revoke(long time) {
      return new StoreOrder(this.id, this.player, this.placed, this.pack, this.contents, this.replacement, time);
   }

   String reference() {
      return "store/" + this.id;
   }

   String reversal() {
      return "store/refund/" + this.id;
   }

   boolean settled(WalletState wallet) {
      return wallet.applied(this.revoked == 0L ? this.reference() : this.reversal());
   }

   @Nullable
   StoreOrder.Delivery apply(WalletState wallet, RerollState stock, long now) {
      if (this.settled(wallet)) {
         return null;
      } else {
         boolean refund = this.revoked != 0L;
         boolean cancelled = refund && !wallet.applied(this.reference());
         StoreGrant actual = refund ? wallet.remaining(this.id).recoverable(wallet, stock) : this.contents.resolve(wallet, this.replacement);
         return !refund && !actual.fits(wallet, stock)
            ? null
            : new StoreOrder.Delivery(wallet.record(this, actual, now), actual.change(stock, refund ? -1 : 1), actual, cancelled);
      }
   }

   record Delivery(WalletState wallet, RerollState stock, StoreGrant actual, boolean cancelled) {
   }
}
