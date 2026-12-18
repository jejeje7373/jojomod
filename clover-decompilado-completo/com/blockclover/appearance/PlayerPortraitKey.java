package com.blockclover.appearance;

import com.blockclover.squad.PlayerSquad;
import com.blockclover.squad.Squads;
import com.blockclover.stats.CloverStats;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

public record PlayerPortraitKey(long lo, long hi) {
   private static final BigInteger CHUNK_MASK = BigInteger.ONE.shiftLeft(63).subtract(BigInteger.ONE);
   @Nullable
   private static volatile PlayerPortraitKey cachedDefault;

   public boolean isValid() {
      return this.lo >= 0L && this.hi >= 0L;
   }

   public static PlayerPortraitKey pack(CloverAppearance look) {
      AppearanceCatalog catalog = AppearanceCatalog.get();
      CloverAppearance effective = CloverAppearanceRules.effective(look);
      List<AppearanceCatalog.Field> fields = catalog.fields();
      BigInteger value = BigInteger.ZERO;

      for (int i = fields.size() - 1; i >= 0; i--) {
         AppearanceCatalog.Field field = fields.get(i);
         int size = field.options().size();
         if (size > 1) {
            int idx = Math.max(0, field.optionIds().indexOf(effective.get(field.id())));
            value = value.multiply(BigInteger.valueOf(size)).add(BigInteger.valueOf(idx));
         }
      }

      long lo = value.and(CHUNK_MASK).longValueExact();
      BigInteger upper = value.shiftRight(63);
      if (upper.bitLength() > 63) {
         throw new IllegalStateException("AppearanceCatalog exceeds 126-bit PlayerPortraitKey capacity");
      } else {
         long hi = upper.longValueExact();
         return new PlayerPortraitKey(lo, hi);
      }
   }

   public static CloverAppearance unpack(@Nullable PlayerPortraitKey key) {
      if (key != null && key.isValid()) {
         AppearanceCatalog catalog = AppearanceCatalog.get();
         Map<String, String> choices = new LinkedHashMap<>();
         BigInteger rem = BigInteger.valueOf(key.hi()).shiftLeft(63).or(BigInteger.valueOf(key.lo()));

         for (AppearanceCatalog.Field field : catalog.fields()) {
            int size = field.options().size();
            if (size != 0) {
               int idx;
               if (size == 1) {
                  idx = 0;
               } else {
                  BigInteger[] div = rem.divideAndRemainder(BigInteger.valueOf(size));
                  rem = div[0];
                  idx = div[1].intValueExact();
               }

               choices.put(field.id(), field.options().get(idx).id());
            }
         }

         return rem.signum() != 0 ? CloverAppearanceRules.defaults() : CloverAppearance.of(1, choices);
      } else {
         return CloverAppearanceRules.defaults();
      }
   }

   public static PlayerPortraitKey defaultKey() {
      PlayerPortraitKey d = cachedDefault;
      if (d == null) {
         d = pack(CloverAppearanceRules.defaults());
         cachedDefault = d;
      }

      return d;
   }

   public static PlayerPortraitKey of(CloverAppearance stored, String race, UUID playerId, PlayerSquad squad) {
      return pack(CloverAppearanceRules.worn(stored, race == null ? "" : race, playerId, squad == null ? PlayerSquad.NONE : squad));
   }

   public static PlayerPortraitKey of(ServerPlayer player) {
      String race = CloverStats.stats(player).race();
      return of(CloverAppearances.stored(player), race == null ? "" : race, player.getUUID(), Squads.get(player));
   }
}
