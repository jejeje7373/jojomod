package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverRevchiKit;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.world.phys.Vec3;

public final class RevchiEncounterChains {
   private RevchiEncounterChains() {
   }

   public static double launch(String move, int strand) {
      return binding(move) ? CloverRevchiKit.binding().encounterCommit() + 1.5 * strand : CloverRevchiKit.page(move).commit() + strand;
   }

   public static double rakeEnd(String move, int strand) {
      return binding(move) ? CloverRevchiKit.binding().encounterImpact() + 1.5 * strand + 2.0 : CloverRevchiKit.viper().rakes().get(strand) + 1;
   }

   public static double returnStart(int strand) {
      CloverRevchiKit.MoveSpec page = CloverRevchiKit.viper();
      int rake = page.rakes().get(strand);
      return rake + 0.62 * (page.finalAt() - rake);
   }

   public static boolean outbound(String move, int strand, double age) {
      return age >= launch(move, strand) && age <= rakeEnd(move, strand);
   }

   public static boolean converging(int strand, double age) {
      return age >= returnStart(strand) && age <= CloverRevchiKit.viper().finalAt();
   }

   public static Vec3 limitAim(String move, Vec3 casterFeet, Vec3 target) {
      double dx = target.x - casterFeet.x;
      double dz = target.z - casterFeet.z;
      double distance = Math.hypot(dx, dz);
      double range = CloverRevchiKit.page(move).range();
      if (distance <= range) {
         return target;
      } else {
         double scale = range / distance;
         return new Vec3(casterFeet.x + dx * scale, target.y, casterFeet.z + dz * scale);
      }
   }

   private static boolean binding(String move) {
      return "revchi_iron_chain_binding".equals(move);
   }

   public static RevchiEncounterChains.Strand strand(CloverMoveMotion.Context ctx, int index) {
      return binding(ctx.def().id()) ? RevchiIronChainMotion.encounterStrand(ctx, index) : RevchiPitlessViperMotion.encounterStrand(ctx, index);
   }

   public record Pieces(double head, double pitch, int count, double birthFraction, int initial) {
      public double birth(int piece) {
         return this.head + (piece - 1 + this.birthFraction) * this.pitch;
      }

      public double length(double issued) {
         int shown = (int)Math.floor((issued - this.head) / this.pitch + 1.0 - this.birthFraction + 1.0E-10);
         return this.head + Math.clamp((long)shown, this.initial, this.count) * this.pitch;
      }
   }

   public record Strand(DoubleFunction<double[]> at, DoubleUnaryOperator head, double end, RevchiEncounterChains.Pieces pieces) {
   }
}
