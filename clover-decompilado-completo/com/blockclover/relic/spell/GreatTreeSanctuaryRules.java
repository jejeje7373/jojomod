package com.blockclover.relic.spell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public final class GreatTreeSanctuaryRules {
   private GreatTreeSanctuaryRules() {
   }

   public static ScrollPlanting.Planting plant(GreatTreeSanctuaryRules.Params spell, ScrollPlanting.World world, double[] eye, double[] dir) {
      return ScrollPlanting.plant(spell.aim(), world, eye, dir);
   }

   public static boolean inField(GreatTreeSanctuaryRules.Params spell, double[] root, double[] p) {
      double dx = p[0] - root[0];
      double dy = p[1] - root[1];
      double dz = p[2] - root[2];
      return dx * dx + dz * dz <= spell.radiusBlocks() * spell.radiusBlocks() && dy >= -spell.heightBelowBlocks() && dy <= spell.heightAboveBlocks();
   }

   public static List<GreatTreeSanctuaryRules.Effect> tickField(
      GreatTreeSanctuaryRules.Params spell,
      GreatTreeSanctuaryRules.Field field,
      int age,
      List<GreatTreeSanctuaryRules.Body> bodies,
      Predicate<GreatTreeSanctuaryRules.Body> isAlly
   ) {
      List<GreatTreeSanctuaryRules.Effect> out = new ArrayList<>();
      field.inside().clear();
      if (age >= 1 && age <= spell.durationTicks()) {
         boolean beat = age % spell.healEveryTicks() == 0;

         for (GreatTreeSanctuaryRules.Body b : bodies) {
            if ((b.id().equals(field.casterId()) || isAlly.test(b)) && inField(spell, field.root(), b.pos())) {
               field.inside().add(b.id());
               boolean cleanse = !field.cleansed().contains(b.id());
               if (cleanse) {
                  field.cleansed().add(b.id());
               }

               if (cleanse || beat) {
                  out.add(new GreatTreeSanctuaryRules.Effect(b.id(), beat ? spell.healHp() : 0.0F, cleanse));
               }
            }
         }

         return out;
      } else {
         return out;
      }
   }

   public static double reduce(GreatTreeSanctuaryRules.Params spell, double damage, boolean insideNow) {
      return insideNow ? damage * (1.0 - spell.damageReduction()) : damage;
   }

   public record Body(String id, double[] pos) {
   }

   public record Effect(String id, float heal, boolean cleanse) {
   }

   public record Field(double[] root, String casterId, Set<String> cleansed, Set<String> inside) {
      public Field(double[] root, String casterId) {
         this(root, casterId, new HashSet<>(), new HashSet<>());
      }
   }

   public record Params(
      double rangeBlocks,
      double stepBlocks,
      int maxDropBlocks,
      double radiusBlocks,
      double heightBelowBlocks,
      double heightAboveBlocks,
      int durationTicks,
      int healEveryTicks,
      float healHp,
      double damageReduction,
      List<String> cleanse
   ) {
      public static final Codec<GreatTreeSanctuaryRules.Params> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.DOUBLE.fieldOf("rangeBlocks").forGetter(GreatTreeSanctuaryRules.Params::rangeBlocks),
               Codec.DOUBLE.fieldOf("stepBlocks").forGetter(GreatTreeSanctuaryRules.Params::stepBlocks),
               Codec.INT.fieldOf("maxDropBlocks").forGetter(GreatTreeSanctuaryRules.Params::maxDropBlocks),
               Codec.DOUBLE.fieldOf("radiusBlocks").forGetter(GreatTreeSanctuaryRules.Params::radiusBlocks),
               Codec.DOUBLE.fieldOf("heightBelowBlocks").forGetter(GreatTreeSanctuaryRules.Params::heightBelowBlocks),
               Codec.DOUBLE.fieldOf("heightAboveBlocks").forGetter(GreatTreeSanctuaryRules.Params::heightAboveBlocks),
               Codec.INT.fieldOf("durationTicks").forGetter(GreatTreeSanctuaryRules.Params::durationTicks),
               Codec.INT.fieldOf("healEveryTicks").forGetter(GreatTreeSanctuaryRules.Params::healEveryTicks),
               Codec.FLOAT.fieldOf("healHp").forGetter(GreatTreeSanctuaryRules.Params::healHp),
               Codec.DOUBLE.fieldOf("damageReduction").forGetter(GreatTreeSanctuaryRules.Params::damageReduction),
               Codec.STRING.listOf().fieldOf("cleanse").forGetter(GreatTreeSanctuaryRules.Params::cleanse)
            )
            .apply(i, GreatTreeSanctuaryRules.Params::new)
      );

      public ScrollPlanting.Aim aim() {
         return new ScrollPlanting.Aim(this.rangeBlocks, this.stepBlocks, this.maxDropBlocks);
      }
   }
}
