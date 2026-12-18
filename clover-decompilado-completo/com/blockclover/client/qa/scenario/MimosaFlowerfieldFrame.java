package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxSource;
import java.util.HashSet;
import java.util.Set;

final class MimosaFlowerfieldFrame implements CloverVfxSource.Sink {
   final Set<String> flowers = new HashSet<>();
   int petals;
   int leaves;
   double highest;

   static MimosaFlowerfieldFrame sample(int caster, long start, int age) {
      MimosaFlowerfieldFrame result = new MimosaFlowerfieldFrame();
      CloverActiveCasts.Cast cast = CloverActiveCasts.get(caster, start, "mimosa_flowerbud_shot");
      if (cast != null) {
         cast.source().evaluate(age, result);
      }

      return result;
   }

   @Override
   public void model(
      int layer,
      double x,
      double y,
      double z,
      double rx,
      double ry,
      double rz,
      boolean facing,
      double yaw,
      double pitch,
      double roll,
      double scale,
      String clip,
      double time,
      int frame,
      String a,
      String b,
      double mix,
      int shift,
      double dissolve
   ) {
      if (!(scale < 0.04) && !(dissolve >= 0.98)) {
         String id = CloverMoveVfxRenderer.def("mimosa_flowerbud_shot").layers().get(layer).id();
         if (id.startsWith("rising_petal_")) {
            this.petals++;
            this.highest = Math.max(this.highest, y);
         } else if (id.startsWith("field_garden_")) {
            String kind = id.substring("field_garden_".length(), id.lastIndexOf(95));
            if (!kind.startsWith("fern") && !kind.startsWith("clover") && !kind.equals("curl") && !kind.equals("fall")) {
               this.flowers.add(kind);
            } else {
               this.leaves++;
            }
         }
      }
   }

   @Override
   public void particle(
      int layer,
      double x,
      double y,
      double z,
      int size,
      int frame,
      String a,
      String b,
      double mix,
      int shift,
      double dissolve,
      int seed,
      int rot,
      double[] span
   ) {
   }

   @Override
   public void sprite(
      int layer,
      double x,
      double y,
      double z,
      int width,
      int height,
      int frame,
      String a,
      String b,
      double mix,
      int shift,
      double dissolve,
      boolean span,
      double sx,
      double sy,
      double sz,
      double reveal
   ) {
   }

   @Override
   public void screen(int layer, double x, double y, double z, String mode, double power, double near, double far, double rays) {
   }
}
