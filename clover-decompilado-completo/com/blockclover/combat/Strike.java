package com.blockclover.combat;

import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record Strike(
   float damage, int stunTicks, double knockback, Strike.Kind kind, double lift, @Nullable Vec3 from, double poise, boolean breaksGuard, float cleanBonusHp
) {
   public Strike(float damage, int stunTicks, double knockback, Strike.Kind kind, double lift, @Nullable Vec3 from, double poise, boolean breaksGuard) {
      this(damage, stunTicks, knockback, kind, lift, from, poise, breaksGuard, 0.0F);
   }

   public Strike(float damage, int stunTicks, double knockback, Strike.Kind kind, double lift, @Nullable Vec3 from) {
      this(damage, stunTicks, knockback, kind, lift, from, -1.0, false);
   }

   public static Strike hand(double damage, int stunTicks, double knockback) {
      return new Strike((float)damage, stunTicks, knockback, Strike.Kind.HAND, 0.0, null);
   }

   public static enum Kind {
      HAND,
      MOVE;
   }
}
