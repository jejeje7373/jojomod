package com.jojo.mod.stand;

import com.jojo.mod.vampire.VampireData;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;

public final class StandArrowAcquisition {
   private static final List<StandArrowAcquisition.PoolEntry> POOL = List.of(
      new StandArrowAcquisition.PoolEntry(StandType.THE_WORLD, 0.5F, VampireData::isVampire)
   );

   private StandArrowAcquisition() {
   }

   public static StandArrowAcquisition.Result tryAwaken(ServerPlayer player) {
      if (player == null) {
         return new StandArrowAcquisition.Result(StandArrowAcquisition.Status.INELIGIBLE, null);
      } else if (StandManager.ownsAnyStand(player)) {
         return new StandArrowAcquisition.Result(StandArrowAcquisition.Status.ALREADY_OWNED, StandManager.getStandType(player).orElse(null));
      } else {
         float roll = player.getRandom().nextFloat();
         float cursor = 0.0F;
         boolean hadEligibleEntry = false;

         for (StandArrowAcquisition.PoolEntry entry : POOL) {
            if (entry.eligibility().test(player)) {
               hadEligibleEntry = true;
               cursor = Math.min(1.0F, cursor + Math.max(0.0F, entry.chance()));
               if (roll < cursor) {
                  boolean granted = StandManager.grantStand(player, entry.type());
                  return granted
                     ? new StandArrowAcquisition.Result(StandArrowAcquisition.Status.AWAKENED, entry.type())
                     : new StandArrowAcquisition.Result(StandArrowAcquisition.Status.ALREADY_OWNED, StandManager.getStandType(player).orElse(null));
               }
            }
         }

         return new StandArrowAcquisition.Result(hadEligibleEntry ? StandArrowAcquisition.Status.NO_AWAKENING : StandArrowAcquisition.Status.INELIGIBLE, null);
      }
   }

   private static record PoolEntry(StandType type, float chance, Predicate<ServerPlayer> eligibility) {
   }

   public static record Result(StandArrowAcquisition.Status status, StandType standType) {
   }

   public static enum Status {
      AWAKENED,
      NO_AWAKENING,
      INELIGIBLE,
      ALREADY_OWNED;
   }
}
