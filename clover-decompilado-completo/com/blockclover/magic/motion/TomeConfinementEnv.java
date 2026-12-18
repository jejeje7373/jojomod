package com.blockclover.magic.motion;

import java.util.List;
import org.jspecify.annotations.Nullable;

public interface TomeConfinementEnv {
   boolean liveConfinement();

   @Nullable
   TomeConfinementEnv.Arena confinementArena();

   public record Arena(
      double[] centre, double[] mouth, int riseTick, int riseEndTick, int holdEndTick, int fadeTicks, double maxHealth, List<TomeConfinementEnv.Seg> segments
   ) {
   }

   public record Seg(
      int seg, boolean gap, double[] a, double[] b, double[] mid, double[] normal, double health, double maxHealth, int hitTick, double hitLost, int brokenTick
   ) {
   }
}
