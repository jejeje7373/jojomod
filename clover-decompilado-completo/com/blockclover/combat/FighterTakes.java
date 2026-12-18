package com.blockclover.combat;

import com.blockclover.magic.CloverComboDef;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class FighterTakes {
   public static final String BRAWL = "fighter_brawl";
   public static final String KICK = "fighter_kick";
   public static final String LUNGE = "fighter_lunge";
   public static final String COUNTER = "fighter_counter";
   public static final String SWORD = "fighter_greatsword";
   public static final String SWORD_RUN = "fighter_greatsword_run";
   private static final double BLOCKS_PER_PX = 0.05859375;
   private static final int RUN_ATTACK_HIT = 9;

   private FighterTakes() {
   }

   public static boolean astaSword(String kit, String combo) {
      return "fighter_greatsword".equals(combo) && ("asta".equals(kit) || "asta_ally".equals(kit) || "hage_may_asta".equals(kit));
   }

   @Nullable
   public static CloverComboDef combo(String id) {
      return switch (id) {
         case "fighter_brawl" -> {
            ArrayList<CloverComboDef.Step> steps = new ArrayList<>();

            for (int i = 0; i < 5; i++) {
               steps.add(
                  melee(MeleeComboChain.clip(i), MeleeComboChain.durationFrames(i), MeleeComboChain.contactFrame(i), MeleeComboChain.chainFrames(i), i, true)
               );
            }

            yield new CloverComboDef(id, List.copyOf(steps));
         }
         case "fighter_kick" -> fighterStrike(id, "ue_melee_s2_attack_04", 3, true);
         case "fighter_lunge" -> fighterStrike(id, "ue_melee_s2_attack_02", 1, false);
         case "fighter_counter" -> fighterStrike(id, "ue_melee_s2_parry_counter", 2, true);
         case "fighter_greatsword" -> {
            ArrayList<CloverComboDef.Step> steps = new ArrayList<>();

            for (int i = 0; i < ComboOneChain.COUNT; i++) {
               int strike = i;
               int start = ComboOneChain.startFrame(i);
               int hit = ceilTicks(ComboOneChain.contactFrame(i) - start);
               int length = ComboOneChain.durationTicks(i);
               double[] path = path(length, t -> ComboOneMotion.strikeTravel(strike, t / 20.0, new Vector3f()).z * -0.9375);
               steps.add(
                  new CloverComboDef.Step(
                     length,
                     new int[]{hit},
                     Math.min(length, ComboOneChain.chainTicks(i)),
                     0.0,
                     path[hit],
                     null,
                     null,
                     null,
                     new CloverComboDef.Native("ue_great_sword_s2_combo_attack_01_all", start, true, i, path)
                  )
               );
            }

            yield new CloverComboDef(id, List.copyOf(steps));
         }
         case "fighter_greatsword_run" -> {
            int length = GreatswordTravel.ticks("ue_great_sword_s2_run_attack_02");
            yield new CloverComboDef(
               id,
               List.of(
                  new CloverComboDef.Step(
                     length,
                     new int[]{9},
                     length,
                     0.0,
                     0.0,
                     null,
                     null,
                     null,
                     new CloverComboDef.Native("ue_great_sword_s2_run_attack_02", 0, true, ComboOneChain.COUNT, new double[length + 1])
                  )
               )
            );
         }
         default -> null;
      };
   }

   private static CloverComboDef fighterStrike(String id, String clip, int soundStrike, boolean travels) {
      int frames = ComboOneMotion.attackFrames(clip);
      return new CloverComboDef(id, List.of(melee(clip, frames, ComboOneMotion.fighterContactFrame(clip), frames, soundStrike, travels)));
   }

   private static CloverComboDef.Step melee(String clip, int lengthFrames, int contactFrame, int chainFrames, int soundStrike, boolean travels) {
      int length = ceilTicks(lengthFrames);
      int hit = ceilTicks(contactFrame);
      double[] path = travels
         ? path(length, t -> -ComboOneMotion.locomotionTravel(clip, t * 3.0 / 60.0, new Vector3f()).z * 0.05859375)
         : new double[length + 1];
      return new CloverComboDef.Step(
         length,
         new int[]{hit},
         Math.min(length, ceilTicks(chainFrames)),
         0.0,
         path[hit],
         null,
         null,
         null,
         new CloverComboDef.Native(clip, 0, false, soundStrike, path)
      );
   }

   private static double[] path(int length, DoubleFunction<Double> at) {
      double[] path = new double[length + 1];

      for (int t = 0; t <= length; t++) {
         path[t] = at.apply(t);
      }

      return path;
   }

   static int ceilTicks(int frames) {
      return (frames + 2) / 3;
   }
}
