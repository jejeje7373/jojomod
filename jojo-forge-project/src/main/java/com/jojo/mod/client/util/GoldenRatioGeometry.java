package com.jojo.mod.client.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class GoldenRatioGeometry {
   public static final double PHI = (1.0 + Math.sqrt(5.0)) * 0.5;
   public static final double EYE_OFFSET_RATIO = Math.sqrt(5.0) / 10.0;

   private GoldenRatioGeometry() {
   }

   public static GoldenRatioGeometry.Construction build(double width, double height, int requestedDepth) {
      if (width > 0.0 && height > 0.0 && requestedDepth > 0) {
         int depth = Math.max(1, requestedDepth);
         List<GoldenRatioGeometry.Line> divisions = new ArrayList<>(depth);
         List<GoldenRatioGeometry.Arc> arcs = new ArrayList<>(depth);
         double x0 = -width * 0.5;
         double x1 = width * 0.5;
         double y0 = -height * 0.5;
         double y1 = height * 0.5;
         GoldenRatioGeometry.Side side = width >= height ? GoldenRatioGeometry.Side.LEFT : GoldenRatioGeometry.Side.TOP;

         for (int step = 0; step < depth; step++) {
            double rectangleWidth = x1 - x0;
            double rectangleHeight = y1 - y0;
            if (rectangleWidth <= 1.0E-7 || rectangleHeight <= 1.0E-7) {
               break;
            }

            switch (side) {
               case LEFT:
                  if (rectangleHeight > rectangleWidth + 1.0E-7) {
                     return immutable(divisions, arcs);
                  }

                  double cut = x0 + rectangleHeight;
                  divisions.add(new GoldenRatioGeometry.Line(cut, y0, cut, y1));
                  arcs.add(new GoldenRatioGeometry.Arc(cut, y0, rectangleHeight, 3.141592653589793, 1.5707963267948966));
                  x0 = cut;
                  side = GoldenRatioGeometry.Side.TOP;
                  break;
               case TOP:
                  if (rectangleWidth > rectangleHeight + 1.0E-7) {
                     return immutable(divisions, arcs);
                  }

                  double cutTop = y1 - rectangleWidth;
                  divisions.add(new GoldenRatioGeometry.Line(x0, cutTop, x1, cutTop));
                  arcs.add(new GoldenRatioGeometry.Arc(x0, cutTop, rectangleWidth, 1.5707963267948966, 0.0));
                  y1 = cutTop;
                  side = GoldenRatioGeometry.Side.RIGHT;
                  break;
               case RIGHT:
                  if (rectangleHeight > rectangleWidth + 1.0E-7) {
                     return immutable(divisions, arcs);
                  }

                  double cutRight = x1 - rectangleHeight;
                  divisions.add(new GoldenRatioGeometry.Line(cutRight, y0, cutRight, y1));
                  arcs.add(new GoldenRatioGeometry.Arc(cutRight, y1, rectangleHeight, 0.0, -1.5707963267948966));
                  x1 = cutRight;
                  side = GoldenRatioGeometry.Side.BOTTOM;
                  break;
               case BOTTOM:
                  if (rectangleWidth > rectangleHeight + 1.0E-7) {
                     return immutable(divisions, arcs);
                  }

                  double cutBottom = y0 + rectangleWidth;
                  divisions.add(new GoldenRatioGeometry.Line(x0, cutBottom, x1, cutBottom));
                  arcs.add(new GoldenRatioGeometry.Arc(x1, cutBottom, rectangleWidth, -1.5707963267948966, -3.141592653589793));
                  y0 = cutBottom;
                  side = GoldenRatioGeometry.Side.LEFT;
            }
         }

         return immutable(divisions, arcs);
      } else {
         return new GoldenRatioGeometry.Construction(List.of(), List.of());
      }
   }

   private static GoldenRatioGeometry.Construction immutable(List<GoldenRatioGeometry.Line> divisions, List<GoldenRatioGeometry.Arc> arcs) {
      return new GoldenRatioGeometry.Construction(Collections.unmodifiableList(new ArrayList<>(divisions)), Collections.unmodifiableList(new ArrayList<>(arcs)));
   }

   public static record Arc(double centerX, double centerY, double radius, double startRadians, double endRadians) {
   }

   public static record Construction(List<GoldenRatioGeometry.Line> divisions, List<GoldenRatioGeometry.Arc> arcs) {
   }

   public static record Line(double x0, double y0, double x1, double y1) {
   }

   private static enum Side {
      LEFT,
      TOP,
      RIGHT,
      BOTTOM;
   }
}
