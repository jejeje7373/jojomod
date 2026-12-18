package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.network.CastStartPayload;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

record MoveEnv(
   @Nullable CloverCastRigCore core, CloverCastRigCore.Situation situation, CloverMoveSpace space, double feetY, CloverCastRigCore.Target target, long castSeed
) implements CloverMoveCore.Env {
   private static final double CHEST = 1.2;
   private static final double[] RIGHT = new double[]{1.0, 0.0, 0.0};
   private static final double[] UP = new double[]{0.0, 1.0, 0.0};
   private static final double[] BACK = new double[]{0.0, 0.0, 1.0};
   private static final double[] AHEAD = new double[]{0.0, 0.0, -1.0};
   private static final Set<String> FAILED = new HashSet<>();

   @Nullable
   private static CloverCastRigCore rig(String moveId) {
      if (!FAILED.contains(moveId) && !CloverGrimoires.hideoutSpell(moveId)) {
         try {
            return CloverCastRigCore.forMove(moveId);
         } catch (RuntimeException var2) {
            FAILED.add(moveId);
            BlockClover.LOGGER.warn("Combat: move {} has no rig, its paths use a standing hand", moveId, var2);
            return null;
         }
      } else {
         return null;
      }
   }

   static MoveEnv of(String moveId, CastStartPayload locked) {
      return of(locked, rig(moveId));
   }

   static MoveEnv of(CastStartPayload locked, @Nullable CloverCastRigCore rig) {
      CloverMoveSpace space = new CloverMoveSpace(locked.origin().x, locked.groundY(), locked.origin().z, locked.yaw());
      double[] aim = space.toLab(new double[]{locked.aim().x, locked.aim().y, locked.aim().z});
      double feetY = locked.origin().y - locked.groundY();
      CloverCastRigCore.Target target = CloverCastRigCore.target(rig != null && rig.aimPoint(), aim);
      return new MoveEnv(
         rig,
         new CloverCastRigCore.Situation(target.distance(), target.height(), feetY, null, 0.0, locked.startTick(), 1, target.x(), null),
         space,
         feetY,
         target,
         locked.seed() & 4294967295L
      );
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double tick) {
      if (this.core == null || !name.equals("right_hand") && !name.equals("left_hand") && !name.equals("book")) {
         return switch (name) {
            case "right_hand" -> new CloverMoveCore.Frame(new double[]{0.36, this.feetY + 1.35, -0.6}, RIGHT, BACK, UP);
            case "left_hand" -> new CloverMoveCore.Frame(new double[]{-0.36, this.feetY + 1.35, -0.6}, RIGHT, BACK, UP);
            case "book" -> new CloverMoveCore.Frame(new double[]{-0.45, this.feetY + 1.2, -0.7}, RIGHT, UP, BACK);
            case "target_feet" -> this.target(0.0);
            case "target_chest" -> this.target(1.2);
            case "target_head" -> this.target(1.7);
            case "head", "eye" -> new CloverMoveCore.Frame(new double[]{0.0, this.feetY + 1.62, 0.0}, RIGHT, UP, AHEAD);
            default -> new CloverMoveCore.Frame(new double[]{0.0, this.feetY + 1.2, 0.0}, RIGHT, UP, AHEAD);
         };
      } else {
         return this.core.frame(name, tick, this.situation);
      }
   }

   private CloverMoveCore.Frame target(double up) {
      return new CloverMoveCore.Frame(new double[]{this.target.x(), this.target.height() + up, -this.target.distance()}, RIGHT, UP, AHEAD);
   }

   @Override
   public double[][] bookRim(double tick) {
      return new double[0][];
   }

   Vec3 world(double[] lab) {
      double[] w = this.space.toWorld(lab);
      return new Vec3(w[0], w[1], w[2]);
   }

   Vec3 at(String castName) {
      return this.world(this.frame(CloverMoveCore.rigName(castName), 0.0).at());
   }
}
