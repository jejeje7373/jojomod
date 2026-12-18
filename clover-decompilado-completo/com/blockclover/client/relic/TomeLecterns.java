package com.blockclover.client.relic;

import com.blockclover.relic.place.DungeonPropLayout;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class TomeLecterns {
   @Nullable
   private static DungeonPropLayout layout;

   private TomeLecterns() {
   }

   static DungeonPropLayout layout() {
      DungeonPropLayout l = layout;
      if (l == null) {
         layout = l = DungeonPropLayout.load();
      }

      return l;
   }

   @Nullable
   public static Vec3 anchor(String tomeId) {
      double[] a = layout().anchor(tomeId);
      return a == null ? null : new Vec3(a[0], a[1], a[2]);
   }

   public static boolean taken(String tomeId) {
      return RelicClientState.ownedTomes().containsKey(tomeId);
   }
}
