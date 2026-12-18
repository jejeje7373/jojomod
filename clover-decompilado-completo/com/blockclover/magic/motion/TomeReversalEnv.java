package com.blockclover.magic.motion;

import java.util.List;
import org.jspecify.annotations.Nullable;

public interface TomeReversalEnv {
   int KIND_MISSILE = 0;
   int KIND_VOLLEY = 1;
   int KIND_UNIT = 2;
   int KIND_LANE = 3;

   boolean liveReversal();

   @Nullable
   TomeReversalEnv.Seal reversalSeal(double var1);

   public record Piece(
      int slot, int caughtAt, int elementIdx, int pieceKind, double[] caughtAtPos, double[] camePos, double[] launchFrom, double[] launchDir, double speed
   ) {
   }

   public record Seal(
      double[] pos,
      double[] normal,
      double[] right,
      double width,
      double form,
      double open,
      double until,
      int held,
      int releasedAt,
      boolean emptyPulse,
      @Nullable double[] mouth,
      double lastCatch,
      double[] relPos,
      double[] relDir,
      List<TomeReversalEnv.Piece> pieces
   ) {
   }
}
