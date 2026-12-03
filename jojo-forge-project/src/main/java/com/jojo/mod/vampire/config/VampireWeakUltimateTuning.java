package com.jojo.mod.vampire.config;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class VampireWeakUltimateTuning {
   public static final int READY_RUSH_TICKS = 60;
   public static final int SEQUENCE_TOTAL_TICKS = 420;
   public static final int ANIMATION_END_TICK = 400;
   public static final int TARGET_RELEASE_TICK = 420;
   public static final int ANIMATION_SYNC_LEAD_TICKS = 1;
   public static final int INITIAL_FREEZE_TICK = 18;
   public static final int INITIAL_ICE_SHATTER_TICK = 53;
   public static final int REFREEZE_TICK = 65;
   public static final int VISUAL_ICE_SHATTER_TICK = 345;
   public static final int FINAL_ICE_SHATTER_TICK = 345;
   public static final int VERTICAL_KNOCKBACK_1_TICK = 75;
   public static final int VERTICAL_KNOCKBACK_2_TICK = 150;
   public static final int VERTICAL_KNOCKBACK_3_TICK = 310;
   public static final double VERTICAL_KNOCKBACK_1_SPEED = 0.55;
   public static final double VERTICAL_KNOCKBACK_2_SPEED = 0.62;
   public static final double VERTICAL_KNOCKBACK_3_SPEED = 0.78;
   public static final int OWNER_TURN_START_TICK = 320;
   public static final int OWNER_TURN_END_TICK = 333;
   public static final float OWNER_TURN_DEGREES = 180.0F;
   public static final int DAMAGE_2_50_TICK = 50;
   public static final int DAMAGE_3_75_TICK = 75;
   public static final int BARRAGE_1_START_TICK = 85;
   public static final int BARRAGE_1_END_TICK = 145;
   public static final int DAMAGE_7_50_TICK = 150;
   public static final int BARRAGE_2_START_TICK = 163;
   public static final int BARRAGE_2_END_TICK = 222;
   public static final int DAMAGE_12_00_TICK = 240;
   public static final int DAMAGE_12_58_TICK = 252;
   public static final int DAMAGE_15_50_TICK = 310;
   public static final float DAMAGE_2_50 = 4.0F;
   public static final float DAMAGE_3_75 = 4.0F;
   public static final float BARRAGE_DAMAGE_PER_HIT = 0.8F;
   public static final float DAMAGE_7_50 = 4.5F;
   public static final float DAMAGE_12_00 = 5.0F;
   public static final float DAMAGE_12_58 = 5.0F;
   public static final float DAMAGE_15_50 = 8.0F;
   public static final float NONLETHAL_HEALTH_THRESHOLD = 1.0F;
   public static final float NONLETHAL_CHIP_DAMAGE = 0.001F;
   public static final float NONLETHAL_MIN_HEALTH = 0.001F;
   public static final float FINAL_ICE_SHATTER_TRUE_DAMAGE = 1.0F;
   private static final int[] MAJOR_HIT_TICKS = new int[]{50, 75, 150, 240, 252, 310};
   public static final double GRAB_REACH = 2.15;
   public static final double GRAB_HALF_WIDTH = 0.92;
   public static final double GRAB_HALF_HEIGHT = 1.05;
   public static final double OWNER_DISTANCE_FROM_TARGET = 1.5;
   public static final float CAMERA_CUT_1_END_TICK = 25.0F;
   public static final float CAMERA_1_TO_2_END_TICK = 30.0F;
   public static final float CAMERA_CUT_2_END_TICK = 153.4F;
   public static final float CAMERA_2_TO_3_END_TICK = 160.0F;
   public static final float CAMERA_CUT_3_END_TICK = 220.0F;
   public static final float CAMERA_3_TO_4_END_TICK = 241.6F;
   public static final float CAMERA_CUT_4_END_TICK = 280.0F;
   public static final float CAMERA_4_TO_5_END_TICK = 284.0F;
   public static final float CAMERA_CUT_5_END_TICK = 303.4F;
   public static final float CAMERA_5_TO_6_END_TICK = 307.6F;
   public static final float CAMERA_CUT_6_END_TICK = 320.0F;
   public static final float CAMERA_6_TO_7_END_TICK = 335.0F;
   public static final float CAMERA_CUT_7_END_TICK = 400.0F;
   public static final float CAMERA_RESTORE_START_TICK = 400.0F;
   public static final float CAMERA_RESTORE_END_TICK = 420.0F;
   public static final float CINEMATIC_BAR_ENTER_END_TICK = 8.0F;
   public static final float CINEMATIC_BAR_EXIT_START_TICK = 400.0F;
   public static final float CINEMATIC_BAR_EXIT_END_TICK = 420.0F;
   public static final float CINEMATIC_BAR_HEIGHT_RATIO = 0.14F;

   private VampireWeakUltimateTuning() {
   }

   public static int[] buildPunchSchedule(long ignoredSeed) {
      Set<Integer> unique = new LinkedHashSet<>();
      appendSixHitsPerSecond(unique, 85, 145);
      appendSixHitsPerSecond(unique, 163, 222);
      List<Integer> sorted = new ArrayList<>(unique);
      sorted.sort(Integer::compareTo);
      int[] result = new int[sorted.size()];

      for (int i = 0; i < sorted.size(); i++) {
         result[i] = sorted.get(i);
      }

      return result;
   }

   public static int[] majorHitTicks() {
      return (int[])MAJOR_HIT_TICKS.clone();
   }

   private static void appendSixHitsPerSecond(Set<Integer> output, int startTick, int endTick) {
      int tick = startTick;

      for (int phase = 0; tick <= endTick; phase++) {
         output.add(tick);
         tick += phase % 3 == 2 ? 4 : 3;
      }

      output.add(endTick);
   }
}
