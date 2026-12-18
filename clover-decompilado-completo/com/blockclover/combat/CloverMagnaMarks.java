package com.blockclover.combat;

import java.util.ArrayList;
import java.util.List;

public final class CloverMagnaMarks {
   public static final int BURN_1 = 0;
   public static final int SCORCHED = 1;
   public static final int SLOW_HALF = 2;
   public static final int CAGED = 3;
   public static final int BURN_2 = 4;
   public static final int BURN_3 = 5;
   public static final int SLOW_FULL = 6;
   public static final int SLOW_IMMUNE = 7;
   public static final int BIND_IMMUNE = 8;
   public static final int EXHAUSTED = 9;
   public static final int ROWS = 10;

   private CloverMagnaMarks() {
   }

   public static List<CloverMagnaMarks.Mark> of(CloverMagnaStatus s, long exhaustedUntil, long now, CloverMagnaMarks.Spans spans) {
      ArrayList<CloverMagnaMarks.Mark> out = new ArrayList<>(4);
      if (exhaustedUntil > now) {
         out.add(new CloverMagnaMarks.Mark(9, exhaustedUntil - now, spans.exhaust()));
      }

      if (s.cageUntil() > now) {
         out.add(new CloverMagnaMarks.Mark(3, s.cageUntil() - now, spans.cage()));
      } else if (s.bindImmuneUntil() > now) {
         out.add(new CloverMagnaMarks.Mark(8, s.bindImmuneUntil() - now, spans.bindImmune()));
      }

      if (s.slowUntil() > now) {
         out.add(new CloverMagnaMarks.Mark(s.slowStacks() == 1 ? 2 : 6, s.slowUntil() - now, s.slowTicks()));
      } else if (s.slowImmuneUntil() > now) {
         out.add(new CloverMagnaMarks.Mark(7, s.slowImmuneUntil() - now, spans.slowReset()));
      }

      if (s.scorched()) {
         out.add(new CloverMagnaMarks.Mark(1, 1L, 1));
      }

      if (s.burnStacks() > 0 && s.burnUntil() > now) {
         int stacks = Math.clamp((long)s.burnStacks(), 1, 3);
         out.add(new CloverMagnaMarks.Mark(stacks == 1 ? 0 : (stacks == 2 ? 4 : 5), s.burnUntil() - now, spans.burn()));
      }

      return out;
   }

   public record Mark(int row, long left, int span) {
      public double timer() {
         return Math.clamp((double)this.left / Math.max(1, this.span), 0.0, 1.0);
      }
   }

   public record Spans(int burn, int cage, int bindImmune, int slowReset, int exhaust) {
   }
}
