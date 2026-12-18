package com.blockclover.relic.spell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public final class AbyssalWhirlpoolRules {
   private AbyssalWhirlpoolRules() {
   }

   public static ScrollPlanting.Planting plant(AbyssalWhirlpoolRules.Params spell, ScrollPlanting.World world, double[] eye, double[] dir) {
      return ScrollPlanting.plant(spell.aim(), world, eye, dir);
   }

   public static AbyssalWhirlpoolRules.Phases phases(AbyssalWhirlpoolRules.Params spell) {
      return new AbyssalWhirlpoolRules.Phases(spell.warnTicks() - spell.lockTicks(), spell.warnTicks(), spell.warnTicks() + spell.openTicks());
   }

   public static double[] centreAt(AbyssalWhirlpoolRules.Params spell, int age, List<double[]> spots) {
      double[] c = null;

      for (int i = 0; i <= Math.min(age, phases(spell).lockAge()) && i < spots.size(); i++) {
         if (spots.get(i) != null) {
            c = spots.get(i);
         }
      }

      return c;
   }

   public static AbyssalWhirlpoolRules.Circle warning(AbyssalWhirlpoolRules.Params spell, int age, List<double[]> spots) {
      return age >= 0 && age < spell.warnTicks()
         ? new AbyssalWhirlpoolRules.Circle(centreAt(spell, age, spots), spell.radiusBlocks(), age >= phases(spell).lockAge())
         : null;
   }

   public static boolean inPool(AbyssalWhirlpoolRules.Params spell, double[] centre, double[] p) {
      double dx = p[0] - centre[0];
      double dy = p[1] - centre[1];
      double dz = p[2] - centre[2];
      return dx * dx + dz * dz <= spell.radiusBlocks() * spell.radiusBlocks() && dy >= -spell.heightBelowBlocks() && dy <= spell.heightAboveBlocks();
   }

   public static double[] pull(AbyssalWhirlpoolRules.Params spell, double[] centre, double[] p, BiPredicate<double[], double[]> blocked) {
      double dx = centre[0] - p[0];
      double dz = centre[2] - p[2];
      double d = Math.hypot(dx, dz);
      if (d < 1.0E-9) {
         return new double[]{0.0, 0.0, 0.0};
      } else {
         double k = Math.min(spell.pullPerTick(), d) / d;
         double mx = dx * k;
         double mz = dz * k;
         if (mx != 0.0 && blocked.test(p, new double[]{p[0] + mx, p[1], p[2]})) {
            mx = 0.0;
         }

         if (mz != 0.0 && blocked.test(new double[]{p[0] + mx, p[1], p[2]}, new double[]{p[0] + mx, p[1], p[2] + mz})) {
            mz = 0.0;
         }

         return new double[]{mx, 0.0, mz};
      }
   }

   public static List<AbyssalWhirlpoolRules.Effect> tickPool(
      AbyssalWhirlpoolRules.Params spell,
      AbyssalWhirlpoolRules.Pool pool,
      int age,
      List<AbyssalWhirlpoolRules.Body> bodies,
      Predicate<AbyssalWhirlpoolRules.Body> isAlly,
      BiPredicate<double[], double[]> blocked
   ) {
      List<AbyssalWhirlpoolRules.Effect> out = new ArrayList<>();
      pool.inside().clear();
      AbyssalWhirlpoolRules.Phases ph = phases(spell);
      if (age >= ph.openAge() && age < ph.closeAge()) {
         boolean beat = (age - ph.openAge()) % spell.damageEveryTicks() == 0;

         for (AbyssalWhirlpoolRules.Body b : bodies) {
            if (!b.id().equals(pool.casterId()) && !isAlly.test(b) && inPool(spell, pool.centre(), b.pos())) {
               pool.inside().add(b.id());
               out.add(new AbyssalWhirlpoolRules.Effect(b.id(), spell.slow(), pull(spell, pool.centre(), b.pos(), blocked), beat ? spell.damageHp() : 0.0F));
            }
         }

         return out;
      } else {
         return out;
      }
   }

   public record Body(String id, double[] pos) {
   }

   public record Circle(double[] centre, double radius, boolean locked) {
   }

   public record Effect(String id, double slow, double[] pull, float damage) {
   }

   public record Params(
      double rangeBlocks,
      double stepBlocks,
      int maxDropBlocks,
      double radiusBlocks,
      double heightBelowBlocks,
      double heightAboveBlocks,
      int warnTicks,
      int lockTicks,
      int openTicks,
      double slow,
      double pullPerTick,
      int damageEveryTicks,
      float damageHp
   ) {
      public static final Codec<AbyssalWhirlpoolRules.Params> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.DOUBLE.fieldOf("rangeBlocks").forGetter(AbyssalWhirlpoolRules.Params::rangeBlocks),
               Codec.DOUBLE.fieldOf("stepBlocks").forGetter(AbyssalWhirlpoolRules.Params::stepBlocks),
               Codec.INT.fieldOf("maxDropBlocks").forGetter(AbyssalWhirlpoolRules.Params::maxDropBlocks),
               Codec.DOUBLE.fieldOf("radiusBlocks").forGetter(AbyssalWhirlpoolRules.Params::radiusBlocks),
               Codec.DOUBLE.fieldOf("heightBelowBlocks").forGetter(AbyssalWhirlpoolRules.Params::heightBelowBlocks),
               Codec.DOUBLE.fieldOf("heightAboveBlocks").forGetter(AbyssalWhirlpoolRules.Params::heightAboveBlocks),
               Codec.INT.fieldOf("warnTicks").forGetter(AbyssalWhirlpoolRules.Params::warnTicks),
               Codec.INT.fieldOf("lockTicks").forGetter(AbyssalWhirlpoolRules.Params::lockTicks),
               Codec.INT.fieldOf("openTicks").forGetter(AbyssalWhirlpoolRules.Params::openTicks),
               Codec.DOUBLE.fieldOf("slow").forGetter(AbyssalWhirlpoolRules.Params::slow),
               Codec.DOUBLE.fieldOf("pullPerTick").forGetter(AbyssalWhirlpoolRules.Params::pullPerTick),
               Codec.INT.fieldOf("damageEveryTicks").forGetter(AbyssalWhirlpoolRules.Params::damageEveryTicks),
               Codec.FLOAT.fieldOf("damageHp").forGetter(AbyssalWhirlpoolRules.Params::damageHp)
            )
            .apply(i, AbyssalWhirlpoolRules.Params::new)
      );

      public ScrollPlanting.Aim aim() {
         return new ScrollPlanting.Aim(this.rangeBlocks, this.stepBlocks, this.maxDropBlocks);
      }
   }

   public record Phases(int lockAge, int openAge, int closeAge) {
   }

   public record Pool(double[] centre, String casterId, Set<String> inside) {
      public Pool(double[] centre, String casterId) {
         this(centre, casterId, new HashSet<>());
      }
   }
}
