package com.blockclover.magic;

import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class CloverComboRig implements CloverMoveCore.Env {
   private final CloverComboDef.Step step;
   @Nullable
   private CloverCastRigCore.View view;

   public CloverComboRig(CloverComboDef.Step step) {
      this.step = step;
   }

   public void view(@Nullable CloverCastRigCore.View view) {
      this.view = view;
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double tick) {
      if (this.view == null || this.step.fpArm() == null || !name.equals("right_hand") && (!name.equals("left_hand") || !this.step.hasOffArm())) {
         Map<String, CloverClipCore.BonePose> pose = this.step.pose(tick);
         CloverMoveCore.Frame f = CloverCastRigCore.casterFrame(CloverCastTable.get().anchors(), name, pose);
         f.at()[2] -= this.step.travel(tick);
         return f;
      } else {
         return CloverCastRigCore.fpHand(this.view, this.step.fpArm(), Math.min(Math.max(0.0, tick), (double)this.step.length()), name.equals("left_hand"));
      }
   }

   @Override
   public double[][] bookRim(double tick) {
      return new double[0][];
   }

   @Override
   public long castSeed() {
      return 0L;
   }
}
