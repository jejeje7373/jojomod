package com.blockclover.economy;

import com.blockclover.rerolls.RerollState;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

public record StoreGrant(long essence, int grimoire, int race, int status, String outfit) {
   static final StoreGrant EMPTY = new StoreGrant(0L, 0, 0, 0, "");
   private static final Codec<Integer> COUNT = Codec.intRange(0, 999);
   static final Codec<StoreGrant> CODEC = RecordCodecBuilder.create(
      b -> b.group(
            Codec.intRange(0, Math.toIntExact(1000000000L))
               .xmap(Integer::longValue, Math::toIntExact)
               .optionalFieldOf("essence", 0L)
               .forGetter(StoreGrant::essence),
            COUNT.fieldOf("grimoire").forGetter(StoreGrant::grimoire),
            COUNT.fieldOf("race").forGetter(StoreGrant::race),
            COUNT.fieldOf("status").forGetter(StoreGrant::status),
            Codec.STRING.optionalFieldOf("outfit", "").forGetter(StoreGrant::outfit)
         )
         .apply(b, StoreGrant::new)
   );

   static StoreGrant essence(long amount) {
      return new StoreGrant(amount, 0, 0, 0, "");
   }

   StoreGrant resolve(WalletState wallet, int replacement) {
      return this.outfit.isEmpty() || !wallet.owns(this.outfit) && !wallet.owns("outfit:" + this.outfit)
         ? this
         : new StoreGrant(replacement, this.grimoire, this.race, this.status, "");
   }

   boolean fits(WalletState wallet, RerollState stock) {
      return this.essence <= Long.MAX_VALUE - wallet.premium()
         && this.grimoire <= 999 - stock.grimoire()
         && this.race <= 999 - stock.race()
         && this.status <= 999 - stock.status()
         && (this.outfit.isEmpty() || wallet.owned().size() < 1024);
   }

   StoreGrant recoverable(WalletState wallet, RerollState stock) {
      return new StoreGrant(
         Math.min(this.essence, wallet.premium()),
         Math.min(this.grimoire, stock.grimoire()),
         Math.min(this.race, stock.race()),
         Math.min(this.status, stock.status()),
         wallet.owns(this.outfit) ? this.outfit : ""
      );
   }

   RerollState change(RerollState stock, int sign) {
      return new RerollState(
         stock.grimoire() + sign * this.grimoire,
         stock.race() + sign * this.race,
         stock.status() + sign * this.status,
         stock.bag(),
         stock.slots(),
         stock.stored(),
         stock.pending()
      );
   }

   static List<StoreGrant.Credit> spent(List<StoreGrant.Credit> credits, long money, int grim, int races, int statuses) {
      if (!credits.isEmpty() && (money | grim | races | statuses) != 0L) {
         List<StoreGrant.Credit> result = new ArrayList<>(credits.size());

         for (StoreGrant.Credit credit : credits) {
            StoreGrant held = credit.left();
            long e = Math.min(held.essence, money);
            int g = Math.min(held.grimoire, grim);
            int r = Math.min(held.race, races);
            int s = Math.min(held.status, statuses);
            if ((e | g | r | s) == 0L) {
               result.add(credit);
            } else {
               StoreGrant next = new StoreGrant(held.essence - e, held.grimoire - g, held.race - r, held.status - s, held.outfit);
               if (!next.equals(EMPTY)) {
                  result.add(new StoreGrant.Credit(credit.order(), next));
               }

               money -= e;
               grim -= g;
               races -= r;
               statuses -= s;
            }
         }

         return result;
      } else {
         return credits;
      }
   }

   public record Credit(String order, StoreGrant left) {
      static final Codec<StoreGrant.Credit> CODEC = RecordCodecBuilder.create(
         b -> b.group(Codec.STRING.fieldOf("order").forGetter(StoreGrant.Credit::order), StoreGrant.CODEC.fieldOf("left").forGetter(StoreGrant.Credit::left))
            .apply(b, StoreGrant.Credit::new)
      );
   }
}
