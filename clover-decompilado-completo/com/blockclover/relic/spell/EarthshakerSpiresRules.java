package com.blockclover.relic.spell;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;

public final class EarthshakerSpiresRules {
   public static final String MOVE = "scroll_earthshaker_spires";
   public static final double NEAR = 1.0;
   public static final double SECTION = 2.0;
   public static final double HALF_WIDTH = 0.75;
   public static final int SECTIONS = 7;
   public static final int WARN = 12;
   public static final int LEAD = 10;
   public static final int STEP = 2;
   public static final int STAND = 40;
   public static final double CLIMB = 1.0;
   public static final double DROP = 3.0;
   public static final double PROBE_UP = 2.0;
   public static final double WATER = 1.0;
   public static final double BELOW = 1.0;
   public static final double ABOVE = 2.5;
   public static final float DAMAGE = 14.0F;
   public static final double KNOCK_UP = 0.52;
   public static final double KNOCK_SIDE = 0.22;
   public static final int LAST_HIT = 24;

   private EarthshakerSpiresRules() {
   }

   public static EarthshakerSpiresRules.Line line(double fx, double fy, double fz, double gx, double gz) {
      double dx = gx - fx;
      double dz = gz - fz;
      double d = Math.hypot(dx, dz);
      return d > 1.0E-6 ? new EarthshakerSpiresRules.Line(fx, fy, fz, dx / d, dz / d) : new EarthshakerSpiresRules.Line(fx, fy, fz, 0.0, -1.0);
   }

   public static double middle(int k) {
      return 1.0 + 2.0 * (k + 0.5);
   }

   @Nullable
   public static EarthshakerSpiresRules.Ground groundAt(EarthshakerSpiresRules.Cells cell, double x, double y, double z) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int top = (int)Math.floor(y) + 2;

      for (int by = top; by >= (int)Math.floor(y) - 3 - 1; by--) {
         if (cell.at(bx, by, bz) == EarthshakerSpiresRules.Fill.SOLID
            && cell.at(bx, by + 1, bz) != EarthshakerSpiresRules.Fill.SOLID
            && cell.at(bx, by + 2, bz) != EarthshakerSpiresRules.Fill.SOLID) {
            int water = 0;

            while (water < 8 && cell.at(bx, by + 1 + water, bz) == EarthshakerSpiresRules.Fill.WATER) {
               water++;
            }

            return new EarthshakerSpiresRules.Ground(by + 1, water);
         }
      }

      return null;
   }

   public static List<EarthshakerSpiresRules.Section> plan(EarthshakerSpiresRules.Cells cell, EarthshakerSpiresRules.Line ln, int tick) {
      List<EarthshakerSpiresRules.Section> out = new ArrayList<>();
      double prev = ln.fy();

      for (int k = 0; k < 7; k++) {
         double m = middle(k);
         double x = ln.fx() + ln.dx() * m;
         double z = ln.fz() + ln.dz() * m;
         EarthshakerSpiresRules.Ground g = groundAt(cell, x, prev, z);
         if (g == null || g.y() - prev > 1.000001 || prev - g.y() > 3.000001 || g.water() > 1.0) {
            break;
         }

         int hit = tick + 12 + 2 * k;
         out.add(new EarthshakerSpiresRules.Section(k, m - 1.0, m + 1.0, x, g.y(), z, tick + 2 * k, hit - 10, hit));
         prev = g.y();
      }

      return out;
   }

   public static boolean onSection(EarthshakerSpiresRules.Line ln, EarthshakerSpiresRules.Section sec, double x, double y, double z, double radius) {
      double dx = x - ln.fx();
      double dz = z - ln.fz();
      double along = dx * ln.dx() + dz * ln.dz();
      double across = dz * ln.dx() - dx * ln.dz();
      double dy = y - sec.y();
      return along >= sec.from() - radius && along <= sec.to() + radius && Math.abs(across) <= 0.75 + radius && dy >= -1.0 && dy <= 2.5;
   }

   public static <T> List<EarthshakerSpiresRules.Blow<T>> hits(
      EarthshakerSpiresRules.Line ln,
      List<EarthshakerSpiresRules.Section> sections,
      int tick,
      List<EarthshakerSpiresRules.Body<T>> bodies,
      Predicate<EarthshakerSpiresRules.Body<T>> canHarm,
      Set<T> struck
   ) {
      List<EarthshakerSpiresRules.Blow<T>> out = new ArrayList<>();

      for (EarthshakerSpiresRules.Section sec : sections) {
         if (sec.hit() == tick) {
            for (EarthshakerSpiresRules.Body<T> b : bodies) {
               if (!struck.contains(b.id()) && canHarm.test(b) && onSection(ln, sec, b.x(), b.y(), b.z(), b.radius())) {
                  struck.add(b.id());
                  double across = (b.z() - ln.fz()) * ln.dx() - (b.x() - ln.fx()) * ln.dz();
                  int side = across < 0.0 ? -1 : 1;
                  out.add(new EarthshakerSpiresRules.Blow<>(b.id(), sec.k(), 14.0F, -ln.dz() * side * 0.22, 0.52, ln.dx() * side * 0.22));
               }
            }
         }
      }

      return out;
   }

   public record Blow<T>(T id, int section, float damage, double kx, double ky, double kz) {
   }

   public record Body<T>(T id, double x, double y, double z, double radius) {
   }

   @FunctionalInterface
   public interface Cells {
      EarthshakerSpiresRules.Fill at(int var1, int var2, int var3);
   }

   public static enum Fill {
      AIR,
      SOLID,
      WATER;
   }

   public record Ground(double y, int water) {
   }

   public record Line(double fx, double fy, double fz, double dx, double dz) {
   }

   public record Section(int k, double from, double to, double x, double y, double z, int warnFrom, int warned, int hit) {
   }
}
