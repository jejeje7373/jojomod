package com.blockclover.combat.ai;

import java.util.Set;
import java.util.function.DoublePredicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

public record Situation(
   long now,
   double distance,
   double angle,
   double facing,
   double backing,
   Snapshot.Cast cast,
   boolean swinging,
   double targetHealth,
   double selfHealth,
   boolean targetHeld,
   boolean targetAirborne,
   boolean targetMelee,
   int pack,
   boolean opening,
   long sinceAttack,
   long sinceHit,
   long sinceMiss,
   int interruptedCasts,
   long sinceHurt,
   double closingSpeed,
   Set<String> phases,
   DoublePredicate wall,
   ToDoubleFunction<FighterDef.Answer> habit,
   Supplier<Situation.Allies> lazyAllies,
   long camping
) {
   public static final double CAMP_RANGE = 8.0;

   public Situation(
      long now,
      double distance,
      double angle,
      double facing,
      double backing,
      Snapshot.Cast cast,
      boolean swinging,
      double targetHealth,
      double selfHealth,
      boolean targetHeld,
      boolean targetAirborne,
      boolean targetMelee,
      int pack,
      boolean opening,
      long sinceAttack,
      long sinceHit,
      long sinceMiss,
      int interruptedCasts,
      long sinceHurt,
      double closingSpeed,
      Set<String> phases,
      DoublePredicate wall,
      ToDoubleFunction<FighterDef.Answer> habit,
      Supplier<Situation.Allies> lazyAllies
   ) {
      this(
         now,
         distance,
         angle,
         facing,
         backing,
         cast,
         swinging,
         targetHealth,
         selfHealth,
         targetHeld,
         targetAirborne,
         targetMelee,
         pack,
         opening,
         sinceAttack,
         sinceHit,
         sinceMiss,
         interruptedCasts,
         sinceHurt,
         closingSpeed,
         phases,
         wall,
         habit,
         lazyAllies,
         0L
      );
   }

   public Situation(
      long now,
      double distance,
      double angle,
      double facing,
      double backing,
      Snapshot.Cast cast,
      boolean swinging,
      double targetHealth,
      double selfHealth,
      boolean targetHeld,
      boolean targetAirborne,
      int pack,
      boolean opening,
      long sinceAttack,
      long sinceHit,
      long sinceMiss,
      int interruptedCasts,
      long sinceHurt,
      double closingSpeed,
      Set<String> phases,
      DoublePredicate wall,
      ToDoubleFunction<FighterDef.Answer> habit,
      Supplier<Situation.Allies> lazyAllies
   ) {
      this(
         now,
         distance,
         angle,
         facing,
         backing,
         cast,
         swinging,
         targetHealth,
         selfHealth,
         targetHeld,
         targetAirborne,
         false,
         pack,
         opening,
         sinceAttack,
         sinceHit,
         sinceMiss,
         interruptedCasts,
         sinceHurt,
         closingSpeed,
         phases,
         wall,
         habit,
         lazyAllies
      );
   }

   public Situation(
      long now,
      double distance,
      double angle,
      double facing,
      double backing,
      Snapshot.Cast cast,
      boolean swinging,
      double targetHealth,
      double selfHealth,
      boolean targetHeld,
      boolean targetAirborne,
      int pack,
      boolean opening,
      long sinceAttack,
      long sinceHit,
      long sinceMiss,
      int interruptedCasts,
      Set<String> phases,
      DoublePredicate wall,
      ToDoubleFunction<FighterDef.Answer> habit,
      Supplier<Situation.Allies> lazyAllies
   ) {
      this(
         now,
         distance,
         angle,
         facing,
         backing,
         cast,
         swinging,
         targetHealth,
         selfHealth,
         targetHeld,
         targetAirborne,
         false,
         pack,
         opening,
         sinceAttack,
         sinceHit,
         sinceMiss,
         interruptedCasts,
         4611686018427387903L,
         0.0,
         phases,
         wall,
         habit,
         lazyAllies
      );
   }

   public Situation(
      long now,
      double distance,
      double angle,
      double facing,
      double backing,
      Snapshot.Cast cast,
      boolean swinging,
      double targetHealth,
      double selfHealth,
      boolean targetHeld,
      boolean targetAirborne,
      int pack,
      boolean opening,
      long sinceAttack,
      long sinceHit,
      long sinceMiss,
      Set<String> phases,
      DoublePredicate wall,
      ToDoubleFunction<FighterDef.Answer> habit,
      Situation.Allies allies
   ) {
      this(
         now,
         distance,
         angle,
         facing,
         backing,
         cast,
         swinging,
         targetHealth,
         selfHealth,
         targetHeld,
         targetAirborne,
         false,
         pack,
         opening,
         sinceAttack,
         sinceHit,
         sinceMiss,
         0,
         4611686018427387903L,
         0.0,
         phases,
         wall,
         habit,
         () -> allies
      );
   }

   public Situation.Allies allies() {
      return this.lazyAllies.get();
   }

   static Supplier<Situation.Allies> once(final Supplier<Situation.Allies> make) {
      return new Supplier<Situation.Allies>() {
         private Situation.Allies made;

         public Situation.Allies get() {
            if (this.made == null) {
               this.made = make.get();
            }

            return this.made;
         }
      };
   }

   public record Allies(
      String role,
      boolean engaged,
      boolean recovering,
      int down,
      DoublePredicate clear,
      long sinceKnocked,
      double wardGap,
      boolean targetBound,
      boolean waitOnBind
   ) {
      public static final Situation.Allies NONE = new Situation.Allies("", false, false, 0, d -> true, 4611686018427387903L, -1.0, false, false);
   }
}
