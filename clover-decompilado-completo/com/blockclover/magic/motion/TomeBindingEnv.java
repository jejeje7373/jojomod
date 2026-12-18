package com.blockclover.magic.motion;

import java.util.List;
import org.jspecify.annotations.Nullable;

public interface TomeBindingEnv {
   int PHASE_FLY = 0;
   int PHASE_DRAG = 1;
   int PHASE_ROOT = 2;
   int PHASE_MISSED = 3;
   int PHASE_DONE = 4;

   boolean liveBinding();

   @Nullable
   TomeBindingEnv.Anchor bindingAnchor();

   public record Anchor(double[] pos, @Nullable double[] mouth, int leaveTick, int slamTick, int finishedAt, List<TomeBindingEnv.Chain> chains) {
   }

   public record Chain(
      int index,
      int phase,
      int launchTick,
      int arriveTick,
      int dragStartTick,
      int dragEndTick,
      int rootUntilTick,
      int endedAtTick,
      boolean blocked,
      double[] from,
      double[] to,
      double[] dragFrom,
      double[] dragTo,
      double[] bodyFeet
   ) {
   }
}
