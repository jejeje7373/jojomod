package net.samuel.softandwet.util;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class BarricadeDamageBudget {
   private final Map<UUID, Float> spent = new HashMap<>();

   public float spend(UUID target, float requested) {
      if (Float.isFinite(requested) && !(requested <= 0.0F)) {
         float previous = this.spent.getOrDefault(target, 0.0F);
         float allowed = Math.min(requested, Math.max(0.0F, 8.0F - previous));
         this.spent.put(target, previous + allowed);
         return allowed;
      } else {
         return 0.0F;
      }
   }

   public Map<UUID, Float> snapshot() {
      return Map.copyOf(this.spent);
   }

   public void restore(UUID target, float damage) {
      if (Float.isFinite(damage) && damage > 0.0F) {
         this.spent.put(target, Math.min(8.0F, damage));
      }
   }
}
