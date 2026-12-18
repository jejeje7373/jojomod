package com.blockclover.combat;

public final class ComboOneChain {
   private static final int[] START = new int[]{0, 36, 81, 117, 144};
   private static final int[] PLANT = new int[]{18, 55, 100, 138, 166};
   private static final int[] CHAIN = new int[]{36, 81, 117, 144, 231};
   static final int FOURTH_LANDING_FRAME = 174;
   static final int LAST_FRAME = 250;
   private static final int[] DURATION = new int[]{130, 124, 81, CHAIN[3] - START[3] + 250 - 174, 106};
   public static final int COUNT = START.length;
   public static final int LATE_CHAIN_TICKS = 7;
   private static final int BLEND_TICKS = 3;

   private ComboOneChain() {
   }

   public static int startFrame(int strike) {
      return START[strike];
   }

   public static int plantFrame(int strike) {
      return PLANT[strike];
   }

   public static int contactFrame(int strike) {
      return GreatswordCues.strike(strike).hit().frame();
   }

   public static int chainFrame(int strike) {
      return CHAIN[strike];
   }

   public static int durationFrames(int strike) {
      return DURATION[strike];
   }

   public static int chainTicks(int strike) {
      return (CHAIN[strike] - START[strike]) / 3;
   }

   public static int durationTicks(int strike) {
      return (DURATION[strike] + 2) / 3;
   }

   public static int next(int strike) {
      return (strike + 1) % COUNT;
   }

   public static int releaseTick(int strike) {
      int start = START[strike];
      int hit = (contactFrame(strike) - start + 2) / 3;
      int cutEnd = (plantFrame(strike) - start + 2) / 3 + CombatSwings.greatswordCutTail(strike);
      GreatswordCues.Cue ground = GreatswordCues.strike(strike).ground();
      int floor = ground == null ? 0 : (ground.frame() - start + 2) / 3;
      return 1 + Math.max(hit, Math.max(cutEnd, floor));
   }

   public static float firstWindupWeight(double localTicks, double lastMovementTick) {
      return windupWeight(0, localTicks, lastMovementTick);
   }

   public static float windupWeight(int strike, double localTicks, double lastMovementTick) {
      double plant = (plantFrame(strike) - START[strike]) / 3.0;
      if (!(lastMovementTick < -4.0) && !(lastMovementTick >= plant) && !(localTicks >= plant)) {
         double from = Math.max(0.0, lastMovementTick);
         float t = (float)Math.clamp((localTicks - from) / (plant - from), 0.0, 1.0);
         return t * t * (3.0F - 2.0F * t);
      } else {
         return 1.0F;
      }
   }

   public static boolean canContinue(int strike, double ageTicks) {
      return ageTicks < Math.min(durationTicks(strike), chainTicks(strike) + 7);
   }

   public static ComboOneChain.Phase phaseAt(int strike, double localSeconds) {
      return phaseAt(strike, localSeconds, -1, 0.0);
   }

   public static ComboOneChain.Phase phaseAt(int strike, double localSeconds, int previous, double previousLocalAtCut) {
      double local = Math.clamp(localSeconds, 0.0, DURATION[strike] / 60.0);
      double source = START[strike] / 60.0 + local;
      double recovery = 0.0;
      if (strike < COUNT - 1) {
         double cut = CHAIN[strike] / 60.0;
         recovery = Math.max(0.0, source - cut);
         source = Math.min(source, cut);
      }

      if (previous >= 0 && !(local * 20.0 >= 3.0)) {
         double u = local * 20.0 / 3.0;
         return new ComboOneChain.Phase(
            strike, local, source, recovery, previous, Math.min(previousLocalAtCut + local, DURATION[previous] / 60.0), u * u * (3.0 - 2.0 * u)
         );
      } else {
         return new ComboOneChain.Phase(strike, local, source, recovery, -1, 0.0, 1.0);
      }
   }

   public record Phase(
      int strike, double localSeconds, double sourceSeconds, double recoverySeconds, int previousStrike, double previousLocalSeconds, double blendWeight
   ) {
   }
}
